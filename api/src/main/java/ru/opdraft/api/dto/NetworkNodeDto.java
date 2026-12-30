package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Узел схемы: присоединение, аппарат (концевой узел проводника) или проводник. */
@Schema(name = "NetworkNode", description = "Узел схемы подстанции.")
public record NetworkNodeDto(
        String id,
        String name,
        NetworkNodeKind kind,
        String voltageClass,
        Double nominalKv,
        String fromNodeId,
        String toNodeId,
        Boolean energized) {
}
