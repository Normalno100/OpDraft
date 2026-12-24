package ru.opdraft.core.model;

/** Заземление аппарата (стационарное или переносное) с признаком наложенности. */
public record Grounding(
        String id,
        String deviceId,
        String name,
        GroundingType type,
        boolean applied) {

    public Grounding {
        id = Validation.requireNonBlank(id, "id");
        deviceId = Validation.requireNonBlank(deviceId, "deviceId");
        name = Validation.requireNonBlank(name, "name");
        type = Validation.requireNonNull(type, "type");
    }

    public Grounding(String id, String deviceId, String name, GroundingType type) {
        this(id, deviceId, name, type, false);
    }

    /** Возвращает новое заземление с заданным признаком наложенности. */
    public Grounding withApplied(boolean newApplied) {
        return new Grounding(id, deviceId, name, type, newApplied);
    }
}
