package ru.opdraft.api.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.opdraft.aiclient.AiInferenceClient;
import ru.opdraft.aiclient.AiUnavailableException;
import ru.opdraft.aiclient.DraftGenerationRequest;
import ru.opdraft.aiclient.DraftGenerationResult;
import ru.opdraft.api.dto.BlankDto;
import ru.opdraft.api.dto.BlankOperationRequest;
import ru.opdraft.api.dto.CreateTaskRequest;
import ru.opdraft.api.dto.GuardrailResultDto;
import ru.opdraft.api.dto.NetworkViewDto;
import ru.opdraft.api.dto.OperationSource;
import ru.opdraft.api.dto.TaskDto;
import ru.opdraft.api.entity.TaskEntity;
import ru.opdraft.api.exception.DomainException;
import ru.opdraft.api.exception.ResourceNotFoundException;
import ru.opdraft.api.repository.SubstationRepository;
import ru.opdraft.api.repository.TaskRepository;
import ru.opdraft.api.security.CurrentActor;
import ru.opdraft.core.guardrails.DraftGuardrails;
import ru.opdraft.core.guardrails.GuardrailIssue;
import ru.opdraft.core.guardrails.GuardrailResult;
import ru.opdraft.core.guardrails.ResolvedOperation;
import ru.opdraft.core.model.NetworkModel;
import ru.opdraft.core.verifier.RuleSeverity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Создание задач на переключение и запуск генерации черновика бланка. */
@Service
@Transactional(readOnly = true)
public class TaskService {

    private final TaskRepository taskRepository;
    private final SubstationRepository substationRepository;
    private final BlankService blankService;
    private final AuditPublisher auditPublisher;
    private final AiInferenceClient aiInferenceClient;
    private final NetworkViewService networkViewService;
    private final NetworkModelService networkModelService;
    private final DraftGuardrails draftGuardrails;
    private final ObjectMapper objectMapper;

    public TaskService(TaskRepository taskRepository,
                       SubstationRepository substationRepository,
                       BlankService blankService,
                       AuditPublisher auditPublisher,
                       AiInferenceClient aiInferenceClient,
                       NetworkViewService networkViewService,
                       NetworkModelService networkModelService,
                       DraftGuardrails draftGuardrails,
                       ObjectMapper objectMapper) {
        this.taskRepository = taskRepository;
        this.substationRepository = substationRepository;
        this.blankService = blankService;
        this.auditPublisher = auditPublisher;
        this.aiInferenceClient = aiInferenceClient;
        this.networkViewService = networkViewService;
        this.networkModelService = networkModelService;
        this.draftGuardrails = draftGuardrails;
        this.objectMapper = objectMapper;
    }

    public List<TaskDto> list(boolean mine, Long substationId) {
        String actor = CurrentActor.name();
        return taskRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).stream()
                .filter(task -> !mine || actor.equals(task.getCreatedBy()))
                .filter(task -> substationId == null || substationId.equals(task.getSubstationId()))
                .map(TaskService::toDto)
                .toList();
    }

    @Transactional
    public TaskDto create(CreateTaskRequest request) {
        if (!substationRepository.existsById(request.substationId())) {
            throw new ResourceNotFoundException("Substation", request.substationId());
        }
        TaskEntity task = new TaskEntity(request.substationId(), request.text());
        task.setCreatedBy(CurrentActor.name());
        TaskEntity saved = taskRepository.save(task);
        TaskDto after = toDto(saved);
        auditPublisher.publish("TASK_CREATED", "TASK", saved.getId(), null, after);
        return after;
    }

    /**
     * Генерирует черновик бланка для задачи.
     *
     * <p>При выключенном ИИ-контуре ({@code opdraft.ai.available=false}) создаётся
     * пустой черновик для ручного режима. При включённом контуре вызывается
     * {@link AiInferenceClient}; недоступность/таймаут/разомкнутый circuit breaker
     * возвращают 503 {@code AI_UNAVAILABLE} без создания бланка. События вызова LLM
     * (вход, выход, длительность, пользователь) пишутся в аудит-журнал.
     */
    @Transactional(noRollbackFor = DomainException.class)
    public BlankDto createDraft(Long taskId) {
        TaskEntity task = load(taskId);
        TaskDto before = toDto(task);
        blankService.rejectIfBlankExists(taskId);

        BlankDto draft;
        if (aiInferenceClient.isEnabled()) {
            draft = createAiDraft(task);
        } else {
            draft = blankService.createDraftForTask(task.getId(), task.getSubstationId());
        }

        task.setBlankId(draft.id());
        TaskEntity saved = taskRepository.save(task);
        auditPublisher.publish("TASK_DRAFT_CREATED", "TASK", saved.getId(), before, toDto(saved));
        return draft;
    }

    private BlankDto createAiDraft(TaskEntity task) {
        NetworkViewDto networkView = networkViewService.get(String.valueOf(task.getSubstationId()));
        String networkContext;
        try {
            networkContext = objectMapper.writeValueAsString(networkView);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Не удалось сериализовать модель сети для ИИ-контура", e);
        }
        DraftGenerationRequest request = new DraftGenerationRequest(
                task.getText(), networkView.substationName(), networkContext);

        Map<String, Object> llmInput = new LinkedHashMap<>();
        llmInput.put("taskId", task.getId());
        llmInput.put("substationId", task.getSubstationId());
        llmInput.put("substationName", networkView.substationName());
        llmInput.put("model", aiInferenceClient.model());
        llmInput.put("promptVersion", aiInferenceClient.promptVersion());
        llmInput.put("taskText", task.getText());
        llmInput.put("networkContext", networkContext);

        DraftGenerationResult result;
        try {
            result = aiInferenceClient.generateDraft(request);
        } catch (AiUnavailableException e) {
            Map<String, Object> failure = new LinkedHashMap<>();
            failure.put("error", e.getMessage());
            auditPublisher.publish("AI_DRAFT_FAILED", "TASK", task.getId(), llmInput, failure);
            throw DomainException.serviceUnavailable("AI_UNAVAILABLE", e.getMessage());
        }

        // Единственная точка входа ответа LLM в ядро (ТЗ §4): детерминированная
        // проверка JSON-схемы, резолвинг сущностей, контроль места управления,
        // обязательных операций и порога уверенности. Без вызовов LLM.
        NetworkModel network = networkModelService.get(networkView.substationName());
        GuardrailResult guardrailResult = draftGuardrails.process(
                result.rawResponse(), network, CurrentActor.roles());
        GuardrailResultDto guardrailDto = GuardrailResultMapper.toDto(guardrailResult);

        Map<String, Object> llmOutput = new LinkedHashMap<>();
        llmOutput.put("rawResponse", result.rawResponse());
        llmOutput.put("confidence", guardrailResult.confidence());
        llmOutput.put("requiresManualEdit", guardrailResult.requiresManualEdit());
        llmOutput.put("operationsCount", guardrailResult.draft() == null
                ? 0 : guardrailResult.draft().operations().size());
        llmOutput.put("durationMs", result.duration().toMillis());
        llmOutput.put("guardrailResult", guardrailDto);

        if (!guardrailResult.accepted()) {
            auditPublisher.publish("AI_DRAFT_REJECTED", "TASK", task.getId(), llmInput, llmOutput);
            GuardrailIssue primary = guardrailResult.issues().stream()
                    .filter(issue -> issue.severity() == RuleSeverity.ERROR)
                    .findFirst()
                    .orElse(guardrailResult.issues().isEmpty() ? null : guardrailResult.issues().get(0));
            String detail = primary == null
                    ? "Черновик не прошёл детерминированные guardrails"
                    : "Черновик не прошёл детерминированные guardrails: " + primary.message();
            throw new DomainException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "AI_DRAFT_REJECTED",
                    "AI draft rejected",
                    detail,
                    GuardrailResultMapper.toProblemErrors(guardrailResult.issues()));
        }

        auditPublisher.publish("AI_DRAFT_GENERATED", "TASK", task.getId(), llmInput, llmOutput);

        List<BlankOperationRequest> operations = guardrailResult.draft().operations().stream()
                .map(TaskService::toBlankOperationRequest)
                .toList();
        return blankService.createDraftForTask(task.getId(), task.getSubstationId(),
                operations, guardrailResult.requiresManualEdit(), guardrailDto);
    }

    private static BlankOperationRequest toBlankOperationRequest(ResolvedOperation op) {
        return new BlankOperationRequest(
                op.id(),
                op.type(),
                op.targetDeviceId(),
                op.groundingId(),
                op.controlPlace(),
                op.groupName(),
                op.state(),
                OperationSource.AI,
                op.note());
    }

    public TaskEntity load(Long id) {
        return taskRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Task", id));
    }

    public TaskDto get(Long id) {
        return toDto(load(id));
    }

    private static TaskDto toDto(TaskEntity task) {
        return new TaskDto(
                task.getId(),
                task.getSubstationId(),
                task.getText(),
                task.getBlankId(),
                task.getCreatedBy(),
                task.getCreatedAt());
    }
}
