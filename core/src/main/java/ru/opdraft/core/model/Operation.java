package ru.opdraft.core.model;

/** Одна операция бланка переключений (JSON-контракт на уровне ядра). */
public record Operation(
        String id,
        OperationType type,
        String targetDeviceId,
        String groundingId,
        ControlPlace controlPlace) {

    public Operation {
        id = Validation.requireNonBlank(id, "id");
        type = Validation.requireNonNull(type, "type");
        targetDeviceId = Validation.requireNonBlank(targetDeviceId, "targetDeviceId");
        if (groundingId != null) {
            groundingId = Validation.requireNonBlank(groundingId, "groundingId");
        }
        if ((type == OperationType.GROUND || type == OperationType.UNGROUND) && groundingId == null) {
            throw new IllegalArgumentException("groundingId обязателен для операции " + type);
        }
    }

    public Operation(String id, OperationType type, String targetDeviceId) {
        this(id, type, targetDeviceId, null, null);
    }

    public Operation(String id, OperationType type, String targetDeviceId, ControlPlace controlPlace) {
        this(id, type, targetDeviceId, null, controlPlace);
    }
}
