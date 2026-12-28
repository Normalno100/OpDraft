package ru.opdraft.api.service;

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

import java.util.Map;

/** Создание задач на переключение и запуск генерации черновика бланка. */
@Service
@Transactional(readOnly = true)
public class TaskService {

    private final TaskRepository taskRepository;
    private final SubstationRepository substationRepository;
    private final BlankService blankService;
    private final AuditService auditService;

    public TaskService(TaskRepository taskRepository,
                       SubstationRepository substationRepository,
                       BlankService blankService,
                       AuditService auditService) {
        this.taskRepository = taskRepository;
        this.substationRepository = substationRepository;
        this.blankService = blankService;
        this.auditService = auditService;
    }

    @Transactional
    public TaskDto create(CreateTaskRequest request) {
        if (!substationRepository.existsById(request.substationId())) {
            throw new ResourceNotFoundException("Substation", request.substationId());
        }
        TaskEntity task = new TaskEntity(request.substationId(), request.text());
        task.setCreatedBy(CurrentActor.name());
        TaskEntity saved = taskRepository.save(task);
        auditService.record("TASK_CREATED", "TASK", saved.getId(), CurrentActor.name(),
                Map.of("substationId", request.substationId()));
        return toDto(saved);
    }

    @Transactional
    public BlankDto createDraft(Long taskId) {
        TaskEntity task = load(taskId);
        BlankDto draft = blankService.createDraftForTask(task.getId(), task.getSubstationId());
        task.setBlankId(draft.id());
        taskRepository.save(task);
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
