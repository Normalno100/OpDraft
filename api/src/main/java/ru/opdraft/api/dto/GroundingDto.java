package ru.opdraft.api.dto;

/** Наложенное заземление аппарата (только applied = true). */
public record GroundingDto(
        String id,
        String deviceId,
        String name,
        String type) {
}
