package ru.opdraft.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ru.opdraft.api.dto.BlankDto;
import ru.opdraft.api.dto.CreateTaskRequest;
import ru.opdraft.api.dto.TaskDto;
import ru.opdraft.api.service.TaskService;

import java.net.URI;
import java.util.List;

/** Создание задач на переключение и генерация черновика бланка. */
@RestController
@RequestMapping("/tasks")
@Tag(name = "Tasks", description = "Задачи на переключение и генерация черновика бланка.")
public class TaskController {

    private final TaskService service;

    public TaskController(TaskService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('OPERATOR', 'DISPATCHER', 'ENGINEER', 'ADMIN')")
    @Operation(operationId = "listTasks",
            summary = "Список задач на переключение",
            description = "Возвращает задачи на переключение, отсортированные по убыванию времени создания. "
                    + "Доступ — любой аутентифицированный пользователь.")
    public List<TaskDto> list(
            @RequestParam(name = "mine", defaultValue = "false") boolean mine,
            @RequestParam(name = "substationId", required = false) Long substationId) {
        return service.list(mine, substationId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OPERATOR', 'DISPATCHER', 'ENGINEER', 'ADMIN')")
    @Operation(operationId = "createTask",
            summary = "Создать задачу на переключение",
            description = "Создаёт задачу по свободному тексту или заявке для выбранной подстанции.")
    public ResponseEntity<TaskDto> create(@Valid @RequestBody CreateTaskRequest request) {
        TaskDto created = service.create(request);
        return ResponseEntity.created(URI.create("/tasks/" + created.id())).body(created);
    }

    @PostMapping("/{id}/draft")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OPERATOR', 'DISPATCHER', 'ENGINEER', 'ADMIN')")
    @Operation(operationId = "generateDraft",
            summary = "Сгенерировать черновик бланка",
            description = "Создаёт черновик бланка для задачи. При выключенном ИИ-контуре "
                    + "создаётся пустой черновик для ручного режима (requiresManualEdit=true). "
                    + "При включённом и недоступном ИИ-контуре возвращается 503 AI_UNAVAILABLE.")
    public ResponseEntity<BlankDto> draft(@PathVariable("id") Long id) {
        BlankDto draft = service.createDraft(id);
        return ResponseEntity.created(URI.create("/blanks/" + draft.id())).body(draft);
    }
}
