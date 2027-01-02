package ru.opdraft.api.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import ru.opdraft.api.dto.ApproveBlankRequest;
import ru.opdraft.api.dto.BlankDto;
import ru.opdraft.api.dto.BlankHistoryDto;
import ru.opdraft.api.dto.BlankListItemDto;
import ru.opdraft.api.dto.BlankOperationDto;
import ru.opdraft.api.dto.BlankOperationRequest;
import ru.opdraft.api.dto.BlankStatusHistoryDto;
import ru.opdraft.api.dto.BlankVerificationHistoryDto;
import ru.opdraft.api.dto.CancelBlankRequest;
import ru.opdraft.api.dto.DeviceStateChangeDto;
import ru.opdraft.api.dto.ExecutionUpdateRequest;
import ru.opdraft.api.dto.GuardrailResultDto;
import ru.opdraft.api.dto.RejectBlankRequest;
import ru.opdraft.api.dto.SaveOperationsRequest;
import ru.opdraft.api.dto.SubmitBlankRequest;
import ru.opdraft.api.dto.VerificationIssueDto;
import ru.opdraft.api.dto.VerificationReportDto;
import ru.opdraft.api.entity.BlankEntity;
import ru.opdraft.api.entity.BlankOperationEntity;
import ru.opdraft.api.entity.BlankStatusHistoryEntity;
import ru.opdraft.api.entity.BlankVerificationHistoryEntity;
import ru.opdraft.api.entity.Substation;
import ru.opdraft.api.entity.TaskEntity;
import ru.opdraft.api.exception.DomainException;
import ru.opdraft.api.exception.ResourceNotFoundException;
import ru.opdraft.api.repository.BlankOperationRepository;
import ru.opdraft.api.repository.BlankRepository;
import ru.opdraft.api.repository.BlankStatusHistoryRepository;
import ru.opdraft.api.repository.BlankVerificationHistoryRepository;
import ru.opdraft.api.repository.SubstationRepository;
import ru.opdraft.api.repository.TaskRepository;
import ru.opdraft.api.security.CurrentActor;
import ru.opdraft.api.verifier.BlockingRuleLoader;
import ru.opdraft.core.lifecycle.BlankAction;
import ru.opdraft.core.model.BlankStatus;
import ru.opdraft.core.model.ControlPlace;
import ru.opdraft.core.model.Device;
import ru.opdraft.core.model.DeviceState;
import ru.opdraft.core.model.NetworkModel;
import ru.opdraft.core.model.Operation;
import ru.opdraft.core.model.OperationType;
import ru.opdraft.core.verifier.RuleSeverity;
import ru.opdraft.core.verifier.SwitchingVerifier;
import ru.opdraft.core.verifier.VerificationIssue;
import ru.opdraft.core.verifier.VerificationReport;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Жизненный цикл бланка: черновик, правки, верификация, согласование, исполнение. */
@Service
@Transactional(readOnly = true)
public class BlankService {

    private final BlankRepository blankRepository;
    private final BlankOperationRepository operationRepository;
    private final SubstationRepository substationRepository;
    private final TaskRepository taskRepository;
    private final NetworkModelService networkModelService;
    private final BlockingRuleLoader blockingRuleLoader;
    private final AuditPublisher auditPublisher;
    private final BlankLifecycleService lifecycleService;
    private final BlankStatusHistoryRepository statusHistoryRepository;
    private final BlankVerificationHistoryRepository verificationHistoryRepository;
    private final ObjectMapper objectMapper;
    private final SwitchingVerifier verifier = new SwitchingVerifier();

    public BlankService(BlankRepository blankRepository,
                        BlankOperationRepository operationRepository,
                        SubstationRepository substationRepository,
                        TaskRepository taskRepository,
                        NetworkModelService networkModelService,
                        BlockingRuleLoader blockingRuleLoader,
                        AuditPublisher auditPublisher,
                        BlankLifecycleService lifecycleService,
                        BlankStatusHistoryRepository statusHistoryRepository,
                        BlankVerificationHistoryRepository verificationHistoryRepository,
                        ObjectMapper objectMapper) {
        this.blankRepository = blankRepository;
        this.operationRepository = operationRepository;
        this.substationRepository = substationRepository;
        this.taskRepository = taskRepository;
        this.networkModelService = networkModelService;
        this.blockingRuleLoader = blockingRuleLoader;
        this.auditPublisher = auditPublisher;
        this.lifecycleService = lifecycleService;
        this.statusHistoryRepository = statusHistoryRepository;
        this.verificationHistoryRepository = verificationHistoryRepository;
        this.objectMapper = objectMapper;
    }

    /** Создаёт пустой черновик для задачи (ручной режим / заготовка под ИИ-контур). */
    @Transactional
    public BlankDto createDraftForTask(Long taskId, Long substationId) {
        return createDraft(taskId, substationId, List.of(), true, null);
    }

    /**
     * Создаёт черновик для задачи с операциями, сгенерированными ИИ-контуром
     * (все операции сохраняются с авторством {@code source=AI}).
     */
    @Transactional
    public BlankDto createDraftForTask(Long taskId,
                                       Long substationId,
                                       List<BlankOperationRequest> operations,
                                       boolean requiresManualEdit) {
        return createDraft(taskId, substationId, operations, requiresManualEdit, null);
    }

    /**
     * Создаёт черновик для задачи с операциями ИИ-контура и детализацией
     * результата детерминированных guardrails (сохраняется для UI и аудита).
     */
    @Transactional
    public BlankDto createDraftForTask(Long taskId,
                                       Long substationId,
                                       List<BlankOperationRequest> operations,
                                       boolean requiresManualEdit,
                                       GuardrailResultDto guardrailResult) {
        return createDraft(taskId, substationId, operations, requiresManualEdit, guardrailResult);
    }

    /** Проверяет отсутствие бланка для задачи до вызова ИИ-контура. */
    public void rejectIfBlankExists(Long taskId) {
        if (blankRepository.findByTaskId(taskId).isPresent()) {
            throw DomainException.conflict("BLANK_ALREADY_EXISTS",
                    "Для задачи " + taskId + " уже создан бланк");
        }
    }

    private BlankDto createDraft(Long taskId,
                                 Long substationId,
                                 List<BlankOperationRequest> operations,
                                 boolean requiresManualEdit,
                                 GuardrailResultDto guardrailResult) {
        rejectIfBlankExists(taskId);
        BlankEntity blank = new BlankEntity(taskId, substationId, BlankStatus.DRAFT.name());
        blank.setRequiresManualEdit(requiresManualEdit);
        if (guardrailResult != null) {
            blank.setGuardrailResultJson(objectMapper.valueToTree(guardrailResult));
        }
        blank.setCreatedBy(CurrentActor.name());
        BlankEntity saved = blankRepository.saveAndFlush(blank);
        String actor = CurrentActor.name();
        int sequence = 0;
        for (BlankOperationRequest op : operations) {
            BlankOperationEntity entity = new BlankOperationEntity(
                    saved.getId(),
                    sequence++,
                    op.id(),
                    op.type().name(),
                    op.targetDeviceId(),
                    op.groundingId(),
                    op.controlPlace() == null ? null : op.controlPlace().name(),
                    op.source().name(),
                    op.note(),
                    op.groupName(),
                    op.state() == null ? null : op.state().name());
            entity.setCreatedBy(actor);
            operationRepository.save(entity);
        }
        if (!operations.isEmpty()) {
            operationRepository.flush();
        }
        BlankDto after = toDto(saved);
        auditPublisher.publish("BLANK_CREATED", "BLANK", saved.getId(), null, after);
        return after;
    }

    public BlankDto get(Long id) {
        return toDto(load(id));
    }

    /** История бланка: лента переходов статуса и проверки верификатора. */
    public BlankHistoryDto getHistory(Long id) {
        load(id);
        List<BlankStatusHistoryDto> statuses = statusHistoryRepository
                .findByBlankIdOrderByChangedAtAscIdAsc(id).stream()
                .map(BlankService::toStatusHistoryDto)
                .toList();
        List<BlankVerificationHistoryDto> verifications = verificationHistoryRepository
                .findByBlankIdOrderByVerifiedAtAscIdAsc(id).stream()
                .map(this::toVerificationHistoryDto)
                .toList();
        return new BlankHistoryDto(statuses, verifications);
    }

    /** Краткий список бланков для дашборда с фильтрами по автору, ПС, статусу и дате создания. */
    public List<BlankListItemDto> list(boolean mine,
                                       Long substationId,
                                       BlankStatus status,
                                       LocalDate dateFrom,
                                       LocalDate dateTo) {
        String actor = CurrentActor.name();
        List<BlankEntity> blanks = blankRepository.findAll(Sort.by(Sort.Direction.DESC, "updatedAt"));
        List<BlankListItemDto> result = new ArrayList<>();
        for (BlankEntity blank : blanks) {
            if (substationId != null && !substationId.equals(blank.getSubstationId())) {
                continue;
            }
            if (status != null && !status.name().equals(blank.getStatus())) {
                continue;
            }
            LocalDate createdDate = blank.getCreatedAt() == null
                    ? null
                    : blank.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
            if (dateFrom != null && (createdDate == null || createdDate.isBefore(dateFrom))) {
                continue;
            }
            if (dateTo != null && (createdDate == null || createdDate.isAfter(dateTo))) {
                continue;
            }
            TaskEntity task = blank.getTaskId() == null
                    ? null
                    : taskRepository.findById(blank.getTaskId()).orElse(null);
            if (mine && !actor.equals(blank.getCreatedBy())
                    && (task == null || !actor.equals(task.getCreatedBy()))) {
                continue;
            }
            String substationName = substationRepository.findById(blank.getSubstationId())
                    .map(Substation::getName)
                    .orElse("ПС №" + blank.getSubstationId());
            String title = task == null ? "Бланк №" + blank.getId() : task.getText();
            result.add(new BlankListItemDto(
                    blank.getId(),
                    blank.getTaskId(),
                    blank.getSubstationId(),
                    substationName,
                    title,
                    BlankStatus.valueOf(blank.getStatus()),
                    blank.isRequiresManualEdit(),
                    blank.getCreatedBy(),
                    blank.getCreatedAt(),
                    blank.getUpdatedAt()));
        }
        return result;
    }

    @Transactional
    public List<BlankOperationEntity> listOperations(Long blankId) {
        return operationRepository.findByBlankIdOrderBySequenceNoAsc(blankId);
    }

    @Transactional
    public BlankDto saveOperations(Long id, SaveOperationsRequest request) {
        BlankEntity blank = load(id);
        if (request.version() != null && request.version() != blank.getVersion()) {
            throw DomainException.conflict("VERSION_CONFLICT",
                    "Версия бланка устарела: ожидалась " + request.version()
                            + ", текущая " + blank.getVersion());
        }
        requireStatusIn(blank, "BLANK_NOT_EDITABLE",
                BlankStatus.DRAFT, BlankStatus.NEEDS_CORRECTION, BlankStatus.UNDER_VERIFICATION);
        BlankDto before = toDto(blank);

        List<BlankOperationRequest> incoming = request.operations();
        Set<String> seen = new HashSet<>();
        for (BlankOperationRequest op : incoming) {
            if (!seen.add(op.id())) {
                throw DomainException.badRequest("DUPLICATE_OPERATION_ID",
                        "Идентификатор операции повторяется: " + op.id());
            }
            if ((op.type() == OperationType.GROUND || op.type() == OperationType.UNGROUND)
                    && !StringUtils.hasText(op.groundingId())) {
                throw DomainException.badRequest("VALIDATION_ERROR",
                        "groundingId обязателен для операции " + op.id() + " типа " + op.type());
            }
        }

        Instant now = Instant.now();
        for (BlankOperationEntity existing : operationRepository.findByBlankIdOrderBySequenceNoAsc(id)) {
            existing.setDeletedAt(now);
            operationRepository.save(existing);
        }
        operationRepository.flush();

        int sequence = 0;
        for (BlankOperationRequest op : incoming) {
            BlankOperationEntity entity = new BlankOperationEntity(
                    id,
                    sequence++,
                    op.id(),
                    op.type().name(),
                    op.targetDeviceId(),
                    op.groundingId(),
                    op.controlPlace() == null ? null : op.controlPlace().name(),
                    op.source().name(),
                    op.note(),
                    op.groupName(),
                    op.state() == null ? null : op.state().name());
            entity.setCreatedBy(CurrentActor.name());
            operationRepository.save(entity);
        }

        blank.setVerificationReportJson(null);
        blank.setRequiresManualEdit(false);
        if (!BlankStatus.DRAFT.name().equals(blank.getStatus())) {
            lifecycleService.transition(blank, BlankAction.SAVE_OPERATIONS, "Операции бланка сохранены");
        }
        // Явное обновление updated_at гарантирует increment @Version даже при
        // повторном сохранении неизменного состава операций в статусе DRAFT.
        blank.setUpdatedAt(Instant.now());
        blankRepository.saveAndFlush(blank);
        BlankDto after = toDto(blank);
        auditPublisher.publish("BLANK_OPERATIONS_SAVED", "BLANK", id, before, after);
        return after;
    }

    @Transactional(noRollbackFor = DomainException.class)
    public VerificationReportDto verify(Long id) {
        BlankEntity blank = load(id);
        BlankDto before = toDto(blank);
        List<BlankOperationEntity> operations = operationRepository.findByBlankIdOrderBySequenceNoAsc(id);
        VerificationOutcome outcome = runVerification(blank, operations);
        recordVerificationHistory(id, outcome.json());

        BlankStatus newStatus = outcome.report().valid()
                ? BlankStatus.UNDER_VERIFICATION
                : BlankStatus.NEEDS_CORRECTION;
        if (!newStatus.name().equals(blank.getStatus())) {
            BlankAction action = outcome.report().valid()
                    ? BlankAction.VERIFY_PASSED
                    : BlankAction.VERIFY_FAILED;
            lifecycleService.transition(blank, action, "Верификация выполнена");
        }
        blank.setVerificationReportJson(outcome.json());
        blankRepository.saveAndFlush(blank);
        auditPublisher.publish("BLANK_VERIFIED", "BLANK", id, before, toDto(blank));
        return outcome.report();
    }

    @Transactional(noRollbackFor = DomainException.class)
    public BlankDto submit(Long id, SubmitBlankRequest request) {
        BlankEntity blank = load(id);
        requireStatusIn(blank, "INVALID_STATUS",
                BlankStatus.DRAFT, BlankStatus.NEEDS_CORRECTION, BlankStatus.UNDER_VERIFICATION);
        BlankDto before = toDto(blank);

        List<BlankOperationEntity> operations = operationRepository.findByBlankIdOrderBySequenceNoAsc(id);
        if (operations.isEmpty()) {
            throw DomainException.verificationFailed("Бланк не содержит операций",
                    List.of(Map.of("field", "operations", "message", "Добавьте хотя бы одну операцию")));
        }
        VerificationOutcome outcome = runVerification(blank, operations);
        recordVerificationHistory(id, outcome.json());
        List<VerificationIssueDto> blockingErrors = outcome.report().issues().stream()
                .filter(issue -> issue.severity() == RuleSeverity.ERROR)
                .toList();
        if (!blockingErrors.isEmpty()) {
            if (!BlankStatus.NEEDS_CORRECTION.name().equals(blank.getStatus())) {
                lifecycleService.transition(blank, BlankAction.SUBMIT_FAILED,
                        "Верификация не пройдена при отправке");
            }
            blank.setVerificationReportJson(outcome.json());
            blankRepository.saveAndFlush(blank);
            auditPublisher.publish("BLANK_SUBMIT_FAILED", "BLANK", id, before, toDto(blank));
            List<Map<String, Object>> errors = blockingErrors.stream()
                    .map(issue -> Map.<String, Object>of(
                            "field", issue.operationId(),
                            "message", issue.message()))
                    .toList();
            throw DomainException.verificationFailed("Бланк содержит замечания верификатора", errors);
        }
        List<VerificationIssueDto> warningIssues = outcome.report().issues().stream()
                .filter(issue -> issue.severity() == RuleSeverity.WARNING)
                .toList();
        if (!warningIssues.isEmpty()
                && (request == null || !StringUtils.hasText(request.comment()))) {
            blank.setVerificationReportJson(outcome.json());
            blankRepository.saveAndFlush(blank);
            throw DomainException.badRequest("WARNING_EXPLANATION_REQUIRED",
                    "При наличии замечаний WARNING необходимо указать пояснение");
        }
        blank.setVerificationReportJson(outcome.json());
        blank.setSubmittedAt(Instant.now());
        lifecycleService.transition(blank, BlankAction.SUBMIT,
                request == null ? null : request.comment());
        blankRepository.saveAndFlush(blank);
        BlankDto after = toDto(blank);
        auditPublisher.publish("BLANK_SUBMITTED", "BLANK", id, before, after);
        return after;
    }

    @Transactional
    public BlankDto approve(Long id, ApproveBlankRequest request) {
        // Заглушка ЭП до интеграции с провайдером (S11): принимаем непустую
        // строку подписи и сохраняем её вместе с реквизитами утверждения.
        if (request == null || request.signature() == null || request.signature().isBlank()) {
            throw DomainException.badRequest("SIGNATURE_REQUIRED",
                    "Электронная подпись обязательна для утверждения бланка");
        }
        BlankEntity blank = load(id);
        BlankDto before = toDto(blank);
        lifecycleService.transition(blank, BlankAction.APPROVE,
                request.comment() == null || request.comment().isBlank()
                        ? "Бланк утверждён с ЭП"
                        : request.comment());
        blank.setSignature(request.signature());
        blank.setApprovedBy(CurrentActor.name());
        blank.setApprovedAt(Instant.now());
        blank.setRejectionReason(null);
        blankRepository.saveAndFlush(blank);
        BlankDto after = toDto(blank);
        auditPublisher.publish("BLANK_APPROVED", "BLANK", id, before, after);
        return after;
    }

    @Transactional
    public BlankDto reject(Long id, RejectBlankRequest request) {
        BlankEntity blank = load(id);
        BlankDto before = toDto(blank);
        lifecycleService.transition(blank, BlankAction.REJECT, request.reason());
        blank.setRejectionReason(request.reason());
        blank.setSignature(null);
        blank.setApprovedBy(null);
        blank.setApprovedAt(null);
        blankRepository.saveAndFlush(blank);
        BlankDto after = toDto(blank);
        auditPublisher.publish("BLANK_REJECTED", "BLANK", id, before, after);
        return after;
    }

    @Transactional
    public BlankDto cancel(Long id, CancelBlankRequest request) {
        BlankEntity blank = load(id);
        BlankDto before = toDto(blank);
        String comment = request == null || request.comment() == null || request.comment().isBlank()
                ? "Бланк отменён заявителем"
                : request.comment();
        lifecycleService.transition(blank, BlankAction.CANCEL, comment);
        blank.setSubmittedAt(null);
        blank.setRejectionReason(null);
        blankRepository.saveAndFlush(blank);
        BlankDto after = toDto(blank);
        auditPublisher.publish("BLANK_CANCELLED", "BLANK", id, before, after);
        return after;
    }

    @Transactional
    public BlankDto updateExecution(Long id, ExecutionUpdateRequest request) {
        BlankEntity blank = load(id);
        requireStatusIn(blank, "INVALID_STATUS", BlankStatus.APPROVED, BlankStatus.IN_EXECUTION);
        BlankDto before = toDto(blank);

        List<BlankOperationEntity> operations = operationRepository.findByBlankIdOrderBySequenceNoAsc(id);
        BlankOperationEntity target = operations.stream()
                .filter(op -> op.getOperationId().equals(request.operationId()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Blank operation", request.operationId()));

        String actor = CurrentActor.name();
        target.setExecuted(request.executed());
        if (request.executed()) {
            target.setExecutedAt(Instant.now());
            target.setExecutedBy(actor);
        } else {
            target.setExecutedAt(null);
            target.setExecutedBy(null);
        }
        target.setExecutionComment(request.comment());
        operationRepository.save(target);
        operationRepository.flush();

        List<BlankOperationEntity> updated = operationRepository.findByBlankIdOrderBySequenceNoAsc(id);
        boolean allExecuted = !updated.isEmpty() && updated.stream().allMatch(BlankOperationEntity::isExecuted);
        boolean wasApproved = BlankStatus.APPROVED.name().equals(blank.getStatus());
        if (wasApproved) {
            lifecycleService.transition(blank, BlankAction.START_EXECUTION, "Начато исполнение бланка");
        }
        if (allExecuted) {
            blank.setCompletedAt(Instant.now());
            lifecycleService.transition(blank, BlankAction.COMPLETE, "Все операции бланка выполнены");
        }
        blankRepository.saveAndFlush(blank);
        BlankDto after = toDto(blank);
        auditPublisher.publish("BLANK_EXECUTION_UPDATED", "BLANK", id, before, after);
        return after;
    }

    private void recordVerificationHistory(Long blankId, JsonNode reportJson) {
        String actor = CurrentActor.name();
        BlankVerificationHistoryEntity entity = new BlankVerificationHistoryEntity(
                blankId, reportJson, actor, Instant.now());
        entity.setCreatedBy(actor);
        verificationHistoryRepository.save(entity);
    }

    private static BlankStatusHistoryDto toStatusHistoryDto(BlankStatusHistoryEntity entity) {
        return new BlankStatusHistoryDto(
                entity.getId(),
                entity.getFromStatus() == null ? null : BlankStatus.valueOf(entity.getFromStatus()),
                BlankStatus.valueOf(entity.getToStatus()),
                entity.getTransition(),
                entity.getComment(),
                entity.getChangedBy(),
                entity.getChangedAt());
    }

    private BlankVerificationHistoryDto toVerificationHistoryDto(
            BlankVerificationHistoryEntity entity) {
        VerificationReportDto report;
        try {
            report = objectMapper.treeToValue(entity.getReportJson(), VerificationReportDto.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(
                    "Повреждён отчёт верификатора в истории бланка " + entity.getBlankId(), e);
        }
        return new BlankVerificationHistoryDto(
                entity.getId(),
                entity.getVerifiedBy(),
                entity.getVerifiedAt(),
                report);
    }

    private VerificationOutcome runVerification(BlankEntity blank, List<BlankOperationEntity> operations) {
        Substation substation = substationRepository.findById(blank.getSubstationId())
                .orElseThrow(() -> new ResourceNotFoundException("Substation", blank.getSubstationId()));
        NetworkModel snapshot = networkModelService.get(substation.getName());

        List<Operation> coreOperations = new ArrayList<>(operations.size());
        for (BlankOperationEntity op : operations) {
            ControlPlace controlPlace = op.getControlPlace() == null
                    ? null : ControlPlace.valueOf(op.getControlPlace());
            coreOperations.add(new Operation(
                    op.getOperationId(),
                    OperationType.valueOf(op.getType()),
                    op.getTargetDeviceId(),
                    op.getGroundingId(),
                    controlPlace));
        }

        VerificationReport report = verifier.verify(
                snapshot, coreOperations, blockingRuleLoader.loadActiveRules());
        List<VerificationIssueDto> issues = report.issues().stream()
                .map(BlankService::toIssueDto)
                .toList();
        List<DeviceStateChangeDto> predicted = predictStateChanges(snapshot, coreOperations);
        VerificationReportDto dto = new VerificationReportDto(report.isValid(), issues, predicted);
        return new VerificationOutcome(dto, objectMapper.valueToTree(dto));
    }

    private static VerificationIssueDto toIssueDto(VerificationIssue issue) {
        return new VerificationIssueDto(
                issue.type(),
                issue.operationId(),
                issue.deviceId(),
                issue.message(),
                issue.ruleId(),
                issue.normativeRef(),
                issue.severity());
    }

    private static List<DeviceStateChangeDto> predictStateChanges(NetworkModel snapshot,
                                                                  List<Operation> operations) {
        Map<String, DeviceState> before = new HashMap<>();
        for (Device device : snapshot.devices()) {
            before.put(device.id(), device.state());
        }
        NetworkModel current = snapshot;
        for (Operation operation : operations) {
            try {
                current = current.apply(operation);
            } catch (IllegalArgumentException ignored) {
                // механически неприменимая операция не меняет прогноз состояния
            }
        }
        Map<String, DeviceState> after = new HashMap<>();
        for (Device device : current.devices()) {
            after.put(device.id(), device.state());
        }
        List<DeviceStateChangeDto> changes = new ArrayList<>();
        before.keySet().stream().sorted().forEach(deviceId -> {
            DeviceState newState = after.get(deviceId);
            if (newState != null && newState != before.get(deviceId)) {
                changes.add(new DeviceStateChangeDto(deviceId, newState));
            }
        });
        return changes;
    }

    private BlankEntity load(Long id) {
        return blankRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Blank", id));
    }

    private void requireStatusIn(BlankEntity blank, String code, BlankStatus... allowed) {
        for (BlankStatus status : allowed) {
            if (status.name().equals(blank.getStatus())) {
                return;
            }
        }
        throw new DomainException(HttpStatus.CONFLICT, code, "Conflict",
                "Операция недоступна для бланка в статусе " + blank.getStatus());
    }

    private BlankDto toDto(BlankEntity blank) {
        List<BlankOperationDto> operations = operationRepository
                .findByBlankIdOrderBySequenceNoAsc(blank.getId()).stream()
                .sorted(Comparator.comparingInt(BlankOperationEntity::getSequenceNo))
                .map(BlankService::toOperationDto)
                .toList();
        VerificationReportDto verification = null;
        if (blank.getVerificationReportJson() != null
                && !blank.getVerificationReportJson().isNull()) {
            try {
                verification = objectMapper.treeToValue(
                        blank.getVerificationReportJson(), VerificationReportDto.class);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Повреждён отчёт верификатора бланка " + blank.getId(), e);
            }
        }
        GuardrailResultDto guardrail = null;
        if (blank.getGuardrailResultJson() != null && !blank.getGuardrailResultJson().isNull()) {
            try {
                guardrail = objectMapper.treeToValue(
                        blank.getGuardrailResultJson(), GuardrailResultDto.class);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException(
                        "Повреждён результат guardrails бланка " + blank.getId(), e);
            }
        }
        return new BlankDto(
                blank.getId(),
                blank.getTaskId(),
                blank.getSubstationId(),
                BlankStatus.valueOf(blank.getStatus()),
                blank.getVersion(),
                operations,
                verification,
                guardrail,
                blank.isRequiresManualEdit(),
                blank.getCreatedBy(),
                blank.getCreatedAt(),
                blank.getUpdatedAt());
    }

    private static BlankOperationDto toOperationDto(BlankOperationEntity op) {
        return new BlankOperationDto(
                op.getOperationId(),
                OperationType.valueOf(op.getType()),
                op.getTargetDeviceId(),
                op.getGroundingId(),
                op.getControlPlace() == null ? null : ControlPlace.valueOf(op.getControlPlace()),
                op.getGroupName(),
                op.getTargetState() == null ? null : DeviceState.valueOf(op.getTargetState()),
                ru.opdraft.api.dto.OperationSource.valueOf(op.getSource()),
                op.getNote(),
                op.isExecuted(),
                op.getExecutedAt(),
                op.getExecutedBy());
    }

    private record VerificationOutcome(VerificationReportDto report, JsonNode json) {
    }
}
