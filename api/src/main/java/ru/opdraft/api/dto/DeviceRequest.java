package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(name = "DeviceRequest", description = "Запрос на создание или изменение аппарата.")
public record DeviceRequest(
        @NotNull Long bayId,
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Size(max = 64) String type,
        @Size(max = 64) String state,
        List<String> controlPlaces) {
}
