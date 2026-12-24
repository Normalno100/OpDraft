package ru.opdraft.api.dto;

import java.util.List;

/** Снимок модели сети подстанции для фронтенда (контракт GET /network/{substationId}). */
public record NetworkViewDto(
        String substationId,
        String substationName,
        List<NetworkNodeDto> nodes,
        List<DeviceStateDto> devices,
        List<GroundingDto> activeGroundings,
        List<TopologyEdgeDto> topologyEdges,
        List<String> energizedSourceIds) {
}
