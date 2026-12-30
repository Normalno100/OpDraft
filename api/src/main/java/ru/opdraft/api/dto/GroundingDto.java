package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Наложенное заземление аппарата (только applied = true). */
@Schema(name = "Grounding", description = "Наложенное заземление аппарата.")
public record GroundingDto(
        String id,
        String deviceId,
        String name,
        String type) {
}
