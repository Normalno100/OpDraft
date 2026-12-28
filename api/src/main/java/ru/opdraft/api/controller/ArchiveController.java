package ru.opdraft.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.opdraft.api.dto.ArchiveItemDto;
import ru.opdraft.api.service.ArchiveService;

import java.util.List;

/** Поиск по архиву завершённых бланков. */
@RestController
@RequestMapping("/archive")
@Tag(name = "Archive", description = "Поиск по архиву завершённых бланков переключений.")
public class ArchiveController {

    private final ArchiveService service;

    public ArchiveController(ArchiveService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('OPERATOR', 'DISPATCHER', 'ENGINEER', 'ADMIN')")
    @Operation(operationId = "searchArchive",
            summary = "Поиск по архиву",
            description = "Возвращает завершённые бланки, отфильтрованные по строке q "
                    + "(наименование подстанции, текст задачи, автор).")
    public List<ArchiveItemDto> search(@RequestParam(name = "q", required = false) String q) {
        return service.search(q);
    }
}
