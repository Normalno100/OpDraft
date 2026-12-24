package ru.opdraft.core.model;

/** Присоединение/секция шин подстанции. */
public record Bay(String id, String name, VoltageClass voltageClass) {

    public Bay {
        id = Validation.requireNonBlank(id, "id");
        name = Validation.requireNonBlank(name, "name");
        voltageClass = Validation.requireNonNull(voltageClass, "voltageClass");
    }

    public Bay(String id, String name, double voltageKv) {
        this(id, name, VoltageClass.fromKv(voltageKv));
    }
}
