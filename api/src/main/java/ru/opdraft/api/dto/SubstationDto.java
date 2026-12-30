package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(name = "Substation", description = "Подстанция из справочника.")
public record SubstationDto(
        Long id,
        String name,
        BigDecimal voltageKv,
        String description) {
}
