package ru.opdraft.core.model;

/**
 * Ребро топологического графа проводимостей: коммутационный аппарат
 * соединяет два проводника (узлы графа) в замкнутом положении.
 *
 * <p>Само ребро задаёт возможную связь; проводимость возникает только когда
 * устройство находится в состоянии {@link DeviceState#CLOSED}.
 */
public record TopologyEdge(
        String deviceId,
        String fromConductorId,
        String toConductorId) {

    public TopologyEdge {
        deviceId = Validation.requireNonBlank(deviceId, "deviceId");
        fromConductorId = Validation.requireNonBlank(fromConductorId, "fromConductorId");
        toConductorId = Validation.requireNonBlank(toConductorId, "toConductorId");
        if (fromConductorId.equals(toConductorId)) {
            throw new IllegalArgumentException(
                    "Ребро '" + deviceId + "' не может соединять проводник с самим собой");
        }
    }
}
