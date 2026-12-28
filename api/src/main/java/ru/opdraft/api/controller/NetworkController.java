package ru.opdraft.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.opdraft.api.dto.NetworkViewDto;
import ru.opdraft.api.service.NetworkViewService;

/**
 * Чтение модели сети подстанции (см. docs/openapi/opdraft-api.yaml).
 * Доступ — роль OPERATOR и выше (OPERATOR, DISPATCHER, ENGINEER, ADMIN).
 */
@RestController
@RequestMapping("/network")
@Tag(name = "Network", description = "Чтение формальной модели сети подстанции для фронтенда и верификатора.")
public class NetworkController {

    private final NetworkViewService service;

    public NetworkController(NetworkViewService service) {
        this.service = service;
    }

    @GetMapping("/{substationId}")
    @PreAuthorize("hasAnyRole('OPERATOR', 'DISPATCHER', 'ENGINEER', 'ADMIN')")
    @Operation(operationId = "getNetworkModel",
            summary = "Модель сети подстанции",
            description = "Возвращает неизменяемый снимок модели сети: узлы схемы, аппараты, "
                    + "активные заземления, рёбра проводимостей и источники питания.")
    public NetworkViewDto get(@PathVariable("substationId") String substationId) {
        return service.get(substationId);
    }
}
