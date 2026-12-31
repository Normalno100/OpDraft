package ru.opdraft.api.service;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.opdraft.api.dto.BlankDto;
import ru.opdraft.api.dto.CreateTaskRequest;
import ru.opdraft.api.dto.TaskDto;
import ru.opdraft.api.entity.TaskEntity;
import ru.opdraft.api.exception.ResourceNotFoundException;
import ru.opdraft.api.repository.SubstationRepository;
import ru.opdraft.api.repository.TaskRepository;
import ru.opdraft.api.security.CurrentActor;

import java.util.List;

/** Создание задач на переключение и запуск генерации черновика бланка. */
@Service
@Transactional(readOnly = true)
public class TaskService {

    private final TaskRepository taskRepository;
    private final SubstationRepository substationRepository;
    private final BlankService blankService;
    private final AuditPublisher auditPublisher;

    public TaskService(TaskRepository taskRepository,
                       SubstationRepository substationRepository,
                       BlankService blankService,
                       AuditPublisher auditPublisher) {
        this.taskRepository = taskRepository;
        this.substationRepository = substationRepository;
        this.blankService = blankService;
        this.auditPublisher = auditPublisher;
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

    @Transactional
    public BlankDto createDraft(Long taskId) {
        TaskEntity task = load(taskId);
        TaskDto before = toDto(task);
        BlankDto draft = blankService.createDraftForTask(task.getId(), task.getSubstationId());
        task.setBlankId(draft.id());
        TaskEntity saved = taskRepository.save(task);
        auditPublisher.publish("TASK_DRAFT_CREATED", "TASK", saved.getId(), before, toDto(saved));
        return draft;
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
