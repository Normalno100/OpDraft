package ru.opdraft.core.guardrails;

import ru.opdraft.core.model.ControlPlace;
import ru.opdraft.core.model.DeviceState;
import ru.opdraft.core.model.OperationType;

/** Операция черновика после резолвинга сущностей нормализатором. */
public record ResolvedOperation(
        String id,
        OperationType type,
        String targetDeviceId,
        String groundingId,
        ControlPlace controlPlace,
        String groupName,
        DeviceState state,
        String source,
        String note,
        Double confidence) {

    public ResolvedOperation {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id не может быть пустым");
        }
        if (type == null) {
            throw new IllegalArgumentException("type не может быть null");
        }
        if (targetDeviceId == null || targetDeviceId.isBlank()) {
            throw new IllegalArgumentException("targetDeviceId не может быть пустым");
        }
        if (confidence != null && (Double.isNaN(confidence) || confidence < 0 || confidence > 1)) {
            throw new IllegalArgumentException("confidence операции должен быть в диапазоне 0..1");
        }
    }
}
