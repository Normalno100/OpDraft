package ru.opdraft.api.dto;

import java.util.List;

public record DeviceDto(
        Long id,
        Long bayId,
        Long substationId,
        String name,
        String type,
        String state,
        List<String> controlPlaces) {
}
