package ru.opdraft.api.dto;

/** Ребро графа проводимостей через последовательный коммутационный аппарат. */
public record TopologyEdgeDto(
        String deviceId,
        String fromConductorId,
        String toConductorId,
        boolean conducting) {
}
