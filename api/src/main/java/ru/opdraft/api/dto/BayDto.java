package ru.opdraft.api.dto;

import java.math.BigDecimal;

public record BayDto(
        Long id,
        Long substationId,
        String name,
        BigDecimal voltageKv) {
}
