package ru.opdraft.api.dto;

import java.util.List;

/** Аппарат первичной схемы с текущим коммутационным положением. */
public record DeviceStateDto(
        String id,
        String bayId,
        String name,
        String type,
        String state,
        List<String> controlPlaces,
        List<String> aliases) {
}
