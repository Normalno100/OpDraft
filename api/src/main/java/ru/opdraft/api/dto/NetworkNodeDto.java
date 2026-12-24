package ru.opdraft.api.dto;

/** Узел схемы: присоединение, аппарат (концевой узел проводника) или проводник. */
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
