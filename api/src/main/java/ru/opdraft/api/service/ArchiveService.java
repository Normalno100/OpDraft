package ru.opdraft.api.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import ru.opdraft.api.dto.ArchiveItemDto;
import ru.opdraft.api.entity.BlankEntity;
import ru.opdraft.api.entity.Substation;
import ru.opdraft.api.entity.TaskEntity;
import ru.opdraft.api.repository.BlankRepository;
import ru.opdraft.api.repository.SubstationRepository;
import ru.opdraft.api.repository.TaskRepository;
import ru.opdraft.core.model.BlankStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Поиск по архиву завершённых бланков (GET /archive?q=). */
@Service
@Transactional(readOnly = true)
public class ArchiveService {

    private final BlankRepository blankRepository;
    private final TaskRepository taskRepository;
    private final SubstationRepository substationRepository;

    public ArchiveService(BlankRepository blankRepository,
                          TaskRepository taskRepository,
                          SubstationRepository substationRepository) {
        this.blankRepository = blankRepository;
        this.taskRepository = taskRepository;
        this.substationRepository = substationRepository;
    }

    public List<ArchiveItemDto> search(String query) {
        String needle = StringUtils.hasText(query) ? query.trim().toLowerCase(Locale.ROOT) : null;
        List<ArchiveItemDto> result = new ArrayList<>();
        for (BlankEntity blank : blankRepository.findByStatusOrderByCompletedAtDesc(BlankStatus.COMPLETED.name())) {
            TaskEntity task = taskRepository.findById(blank.getTaskId()).orElse(null);
            String title = task == null ? "Бланк #" + blank.getId() : task.getText();
            String substationName = substationRepository.findById(blank.getSubstationId())
                    .map(Substation::getName)
                    .orElse("");
            if (needle != null) {
                boolean matches = contains(title, needle)
                        || contains(substationName, needle)
                        || contains(blank.getCreatedBy(), needle)
                        || contains(blank.getApprovedBy(), needle);
                if (!matches) {
                    continue;
                }
            }
            result.add(new ArchiveItemDto(
                    blank.getId(),
                    blank.getSubstationId(),
                    substationName,
                    title,
                    BlankStatus.valueOf(blank.getStatus()),
                    blank.getCreatedBy(),
                    blank.getCompletedAt(),
                    snippet(title, needle)));
        }
        return result;
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    private static String snippet(String title, String needle) {
        if (title == null || needle == null) {
            return null;
        }
        String lower = title.toLowerCase(Locale.ROOT);
        int index = lower.indexOf(needle);
        if (index < 0) {
            return null;
        }
        int start = Math.max(0, index - 40);
        int end = Math.min(title.length(), index + needle.length() + 80);
        return title.substring(start, end);
    }
}
