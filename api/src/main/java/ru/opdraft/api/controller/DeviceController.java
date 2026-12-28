package ru.opdraft.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ru.opdraft.api.dto.DeviceDto;
import ru.opdraft.api.dto.DeviceRequest;
import ru.opdraft.api.service.DeviceService;

import java.net.URI;

@RestController
@RequestMapping("/devices")
@Validated
@Tag(name = "Reference data")
public class DeviceController {

    private final DeviceService service;

    public DeviceController(DeviceService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(operationId = "listDevices", summary = "Список аппаратов")
    public Page<DeviceDto> list(
            @RequestParam(name = "page", defaultValue = "0") @Min(0) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(name = "substationId", required = false) Long substationId,
            @RequestParam(name = "bayId", required = false) Long bayId,
            @RequestParam(name = "name", required = false) String name) {
        return service.findAll(page, size, substationId, bayId, name);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ENGINEER', 'ADMIN')")
    @Operation(operationId = "createDevice", summary = "Создать аппарат")
    public ResponseEntity<DeviceDto> create(@Valid @RequestBody DeviceRequest request) {
        DeviceDto created = service.create(request);
        return ResponseEntity.created(URI.create("/devices/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ENGINEER', 'ADMIN')")
    @ResponseStatus(HttpStatus.OK)
    @Operation(operationId = "updateDevice", summary = "Обновить аппарат")
    public DeviceDto update(@PathVariable("id") Long id,
                            @Valid @RequestBody DeviceRequest request) {
        return service.update(id, request);
    }
}
