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
import ru.opdraft.api.dto.BayDto;
import ru.opdraft.api.dto.BayRequest;
import ru.opdraft.api.service.BayService;

import java.net.URI;

@RestController
@RequestMapping("/bays")
@Validated
@Tag(name = "Reference data")
public class BayController {

    private final BayService service;

    public BayController(BayService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(operationId = "listBays", summary = "Список присоединений")
    public Page<BayDto> list(
            @RequestParam(name = "page", defaultValue = "0") @Min(0) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(name = "substationId", required = false) Long substationId,
            @RequestParam(name = "name", required = false) String name) {
        return service.findAll(page, size, substationId, name);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ENGINEER', 'ADMIN')")
    @Operation(operationId = "createBay", summary = "Создать присоединение")
    public ResponseEntity<BayDto> create(@Valid @RequestBody BayRequest request) {
        BayDto created = service.create(request);
        return ResponseEntity.created(URI.create("/bays/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ENGINEER', 'ADMIN')")
    @ResponseStatus(HttpStatus.OK)
    @Operation(operationId = "updateBay", summary = "Обновить присоединение")
    public BayDto update(@PathVariable("id") Long id,
                         @Valid @RequestBody BayRequest request) {
        return service.update(id, request);
    }
}
