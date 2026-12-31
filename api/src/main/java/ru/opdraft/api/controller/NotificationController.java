package ru.opdraft.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.opdraft.api.dto.NotificationDto;
import ru.opdraft.api.service.NotificationService;

import java.util.List;

/** Уведомления дашборда: бланки на утверждении и готовые черновики. */
@RestController
@RequestMapping("/notifications")
@Tag(name = "Notifications", description = "Уведомления дашборда о бланках и черновиках.")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('OPERATOR', 'DISPATCHER', 'ENGINEER', 'ADMIN')")
    @Operation(operationId = "listNotifications",
            summary = "Уведомления дашборда",
            description = "Возвращает уведомления «бланк ждёт утверждения» для согласующих "
                    + "и «черновик готов» для авторов задач. Доступ — любой аутентифицированный пользователь.")
    public List<NotificationDto> list() {
        return service.list();
    }
}
