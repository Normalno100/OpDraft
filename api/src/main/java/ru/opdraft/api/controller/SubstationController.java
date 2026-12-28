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
import ru.opdraft.api.dto.SubstationDto;
import ru.opdraft.api.dto.SubstationRequest;
import ru.opdraft.api.service.SubstationService;

import java.net.URI;

@RestController
@RequestMapping("/substations")
@Validated
@Tag(name = "Reference data", description = "Справочники подстанций, присоединений и аппаратов.")
public class SubstationController {

    private final SubstationService service;

    public SubstationController(SubstationService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(operationId = "listSubstations", summary = "Список подстанций")
    public Page<SubstationDto> list(
            @RequestParam(name = "page", defaultValue = "0") @Min(0) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(name = "name", required = false) String name) {
        return service.findAll(page, size, name);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ENGINEER', 'ADMIN')")
    @Operation(operationId = "createSubstation", summary = "Создать подстанцию")
    public ResponseEntity<SubstationDto> create(@Valid @RequestBody SubstationRequest request) {
        SubstationDto created = service.create(request);
        return ResponseEntity.created(URI.create("/substations/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ENGINEER', 'ADMIN')")
    @ResponseStatus(HttpStatus.OK)
    @Operation(operationId = "updateSubstation", summary = "Обновить подстанцию")
    public SubstationDto update(@PathVariable("id") Long id,
                                @Valid @RequestBody SubstationRequest request) {
        return service.update(id, request);
    }
}
