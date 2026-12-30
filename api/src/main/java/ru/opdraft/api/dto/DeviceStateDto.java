package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Аппарат первичной схемы с текущим коммутационным положением. */
@Schema(name = "DeviceState", description = "Аппарат первичной схемы и его текущее состояние.")
public record DeviceStateDto(
        String id,
        String bayId,
        String name,
        String type,
        String state,
        List<String> controlPlaces,
        List<String> aliases) {
}
