package ru.opdraft.api.dto;

import java.math.BigDecimal;

public record SubstationDto(
        Long id,
        String name,
        BigDecimal voltageKv,
        String description) {
}
