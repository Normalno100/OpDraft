package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Ребро графа проводимостей через последовательный коммутационный аппарат. */
@Schema(name = "TopologyEdge", description = "Связь двух проводников через последовательный коммутационный аппарат.")
public record TopologyEdgeDto(
        String deviceId,
        String fromConductorId,
        String toConductorId,
        boolean conducting) {
}
