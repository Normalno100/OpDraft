package ru.opdraft.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record DeviceRequest(
        @NotNull Long bayId,
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Size(max = 64) String type,
        @Size(max = 64) String state,
        List<String> controlPlaces) {
}
