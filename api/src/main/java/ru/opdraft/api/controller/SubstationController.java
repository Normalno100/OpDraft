package ru.opdraft.api.controller;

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
public class SubstationController {

    private final SubstationService service;

    public SubstationController(SubstationService service) {
        this.service = service;
    }

    @GetMapping
    public Page<SubstationDto> list(
            @RequestParam(name = "page", defaultValue = "0") @Min(0) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(name = "name", required = false) String name) {
        return service.findAll(page, size, name);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ENGINEER', 'ADMIN')")
    public ResponseEntity<SubstationDto> create(@Valid @RequestBody SubstationRequest request) {
        SubstationDto created = service.create(request);
        return ResponseEntity.created(URI.create("/substations/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ENGINEER', 'ADMIN')")
    @ResponseStatus(HttpStatus.OK)
    public SubstationDto update(@PathVariable("id") Long id,
                                @Valid @RequestBody SubstationRequest request) {
        return service.update(id, request);
    }
}
