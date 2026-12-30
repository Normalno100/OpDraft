package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(name = "Bay", description = "Присоединение подстанции.")
public record BayDto(
        Long id,
        Long substationId,
        String name,
        BigDecimal voltageKv) {
}
