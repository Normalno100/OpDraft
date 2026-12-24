package ru.opdraft.core.model;

import java.util.Set;

/** Аппарат первичной схемы; ссылается на присоединение через bayId. */
public record Device(
        String id,
        String bayId,
        String name,
        DeviceType type,
        DeviceState state,
        Set<ControlPlace> controlPlaces,
        Set<String> aliases) {

    public Device {
        id = Validation.requireNonBlank(id, "id");
        bayId = Validation.requireNonBlank(bayId, "bayId");
        name = Validation.requireNonBlank(name, "name");
        type = Validation.requireNonNull(type, "type");
        state = Validation.requireNonNull(state, "state");
        controlPlaces = Validation.immutableSet(controlPlaces, "controlPlaces");
        aliases = Validation.immutableNormalizedNames(aliases, "aliases");
    }

    public Device(String id, String bayId, String name, DeviceType type, DeviceState state,
                  Set<ControlPlace> controlPlaces) {
        this(id, bayId, name, type, state, controlPlaces, Set.of());
    }

    /** Возвращает новый аппарат с заданным положением, не изменяя текущий. */
    public Device withState(DeviceState newState) {
        return new Device(id, bayId, name, type, newState, controlPlaces, aliases);
    }
}
