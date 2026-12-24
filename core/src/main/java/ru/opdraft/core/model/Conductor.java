package ru.opdraft.core.model;

import java.util.Set;

/** Электрическая связь (проводник) между двумя узлами модели сети. */
public record Conductor(
        String id,
        String name,
        String fromNodeId,
        String toNodeId,
        VoltageClass voltageClass) {

    public Conductor {
        id = Validation.requireNonBlank(id, "id");
        name = Validation.requireNonBlank(name, "name");
        fromNodeId = Validation.requireNonBlank(fromNodeId, "fromNodeId");
        toNodeId = Validation.requireNonBlank(toNodeId, "toNodeId");
        voltageClass = Validation.requireNonNull(voltageClass, "voltageClass");
        if (fromNodeId.equals(toNodeId)) {
            throw new IllegalArgumentException("Проводник '" + id + "' не может соединять узел с самим собой");
        }
    }

    public Set<String> nodeIds() {
        return Set.of(fromNodeId, toNodeId);
    }
}
