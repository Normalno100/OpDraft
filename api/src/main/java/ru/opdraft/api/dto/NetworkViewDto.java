package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Снимок модели сети подстанции для фронтенда (контракт GET /network/{substationId}). */
@Schema(name = "NetworkView", description = "Снимок модели сети подстанции.")
public record NetworkViewDto(
        String substationId,
        String substationName,
        List<NetworkNodeDto> nodes,
        List<DeviceStateDto> devices,
        List<GroundingDto> activeGroundings,
        List<TopologyEdgeDto> topologyEdges,
        List<String> energizedSourceIds) {
}
