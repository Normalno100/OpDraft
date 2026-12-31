package ru.opdraft.api.service;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.opdraft.api.dto.NotificationDto;
import ru.opdraft.api.dto.NotificationType;
import ru.opdraft.api.entity.BlankEntity;
import ru.opdraft.api.entity.TaskEntity;
import ru.opdraft.api.repository.BlankRepository;
import ru.opdraft.api.repository.TaskRepository;
import ru.opdraft.api.security.CurrentActor;
import ru.opdraft.core.model.BlankRole;
import ru.opdraft.core.model.BlankStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Формирует уведомления дашборда по текущим бланкам и задачам пользователя. */
@Service
@Transactional(readOnly = true)
public class NotificationService {

    private final BlankRepository blankRepository;
    private final TaskRepository taskRepository;

    public NotificationService(BlankRepository blankRepository, TaskRepository taskRepository) {
        this.blankRepository = blankRepository;
        this.taskRepository = taskRepository;
    }

    public List<NotificationDto> list() {
        String actor = CurrentActor.name();
        Set<BlankRole> roles = CurrentActor.roles();
        boolean canApprove = roles.contains(BlankRole.DISPATCHER) || roles.contains(BlankRole.ADMIN);
        List<BlankEntity> blanks = blankRepository.findAll(Sort.by(Sort.Direction.DESC, "updatedAt"));
        List<NotificationDto> result = new ArrayList<>();

        for (BlankEntity blank : blanks) {
            String status = blank.getStatus();
            TaskEntity task = blank.getTaskId() == null
                    ? null
                    : taskRepository.findById(blank.getTaskId()).orElse(null);

            if (canApprove && BlankStatus.ON_APPROVAL.name().equals(status)) {
                result.add(new NotificationDto(
                        "approval:" + blank.getId(),
                        NotificationType.APPROVAL_REQUIRED,
                        "Бланк ждёт утверждения",
                        "Бланк №" + blank.getId() + " ждёт вашего утверждения",
                        blank.getId(),
                        blank.getTaskId(),
                        blank.getUpdatedAt()));
            }

            boolean isOwnTask = task != null
                    ? actor.equals(task.getCreatedBy())
                    : actor.equals(blank.getCreatedBy());
            if (isOwnTask && BlankStatus.DRAFT.name().equals(status)) {
                String taskTitle = task == null ? "задаче №" + blank.getTaskId() : "«" + task.getText() + "»";
                result.add(new NotificationDto(
                        "draft:" + blank.getId(),
                        NotificationType.DRAFT_READY,
                        "Черновик OpDraft готов",
                        "Черновик бланка №" + blank.getId() + " по " + taskTitle + " готов к редактированию",
                        blank.getId(),
                        blank.getTaskId(),
                        blank.getCreatedAt()));
            }
        }
        return result;
    }
}
