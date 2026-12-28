package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(name = "BayRequest", description = "Запрос на создание или изменение присоединения.")
public record BayRequest(
        @NotNull Long substationId,
        @NotBlank @Size(max = 255) String name,
        @DecimalMin("0.0") BigDecimal voltageKv) {
}
