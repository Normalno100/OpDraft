package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(name = "SubstationRequest", description = "Запрос на создание или изменение подстанции.")
public record SubstationRequest(
        @NotBlank @Size(max = 255) String name,
        @DecimalMin("0.0") BigDecimal voltageKv,
        @Size(max = 4000) String description) {
}
