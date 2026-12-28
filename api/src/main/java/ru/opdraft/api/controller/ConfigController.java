package ru.opdraft.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.opdraft.api.dto.ConfigDto;
import ru.opdraft.api.service.ConfigService;

/** Флаги доступности ИИ-контура и SCADA-интеграции для фронтенда. */
@RestController
@RequestMapping("/config")
@Tag(name = "Config", description = "Конфигурация доступности ИИ-контура и SCADA-интеграции.")
public class ConfigController {

    private final ConfigService service;

    public ConfigController(ConfigService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(operationId = "getConfig",
            summary = "Флаги доступности контуров",
            description = "Сообщает фронтенду о доступности ИИ-контура, SCADA-интеграции "
                    + "и о работе в ручном режиме.")
    public ConfigDto get() {
        return service.get();
    }
}
