package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(name = "Device", description = "Аппарат подстанции из справочника.")
public record DeviceDto(
        Long id,
        Long bayId,
        Long substationId,
        String name,
        String type,
        String state,
        List<String> controlPlaces) {
}
