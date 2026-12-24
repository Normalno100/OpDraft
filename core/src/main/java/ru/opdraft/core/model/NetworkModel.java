package ru.opdraft.core.model;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Неизменяемая формальная модель сети подстанции.
 * Любая допустимая операция возвращает новую модель, не мутируя текущую;
 * недопустимая операция отклоняется IllegalArgumentException.
 */
public record NetworkModel(
        String substationId,
        String substationName,
        Set<Bay> bays,
        Set<Device> devices,
        Set<Conductor> conductors,
        Set<Grounding> groundings,
        Set<String> energizedSourceIds) {

    public NetworkModel {
        substationId = Validation.requireNonBlank(substationId, "substationId");
        substationName = Validation.requireNonBlank(substationName, "substationName");
        bays = Validation.immutableSet(bays, "bays");
        devices = Validation.immutableSet(devices, "devices");
        conductors = Validation.immutableSet(conductors, "conductors");
        groundings = Validation.immutableSet(groundings, "groundings");
        energizedSourceIds = Validation.immutableNormalizedNames(energizedSourceIds, "energizedSourceIds");

        Set<String> bayIds = uniqueIds(bays, Bay::id, "присоединения");
        Set<String> deviceIds = uniqueIds(devices, Device::id, "аппарата");
        uniqueIds(conductors, Conductor::id, "проводника");
        uniqueIds(groundings, Grounding::id, "заземления");

        Set<String> nodeIds = new HashSet<>(bayIds);
        nodeIds.addAll(deviceIds);

        for (Device device : devices) {
            if (!bayIds.contains(device.bayId())) {
                throw new IllegalArgumentException(
                        "Аппарат '" + device.id() + "' ссылается на несуществующее присоединение '" + device.bayId() + "'");
            }
        }
        for (Grounding grounding : groundings) {
            if (!deviceIds.contains(grounding.deviceId())) {
                throw new IllegalArgumentException(
                        "Заземление '" + grounding.id() + "' ссылается на несуществующий аппарат '" + grounding.deviceId() + "'");
            }
        }
        for (Conductor conductor : conductors) {
            for (String nodeId : conductor.nodeIds()) {
                if (!nodeIds.contains(nodeId)) {
                    throw new IllegalArgumentException(
                            "Проводник '" + conductor.id() + "' ссылается на несуществующий узел '" + nodeId + "'");
                }
            }
        }
        for (String sourceId : energizedSourceIds) {
            if (!nodeIds.contains(sourceId)) {
                throw new IllegalArgumentException("Источник питания '" + sourceId + "' отсутствует в модели сети");
            }
        }
    }

    public NetworkModel(String substationId, String substationName, Set<Bay> bays, Set<Device> devices) {
        this(substationId, substationName, bays, devices, Set.of(), Set.of(), Set.of());
    }

    public Optional<Bay> bayById(String id) {
        return bays.stream().filter(bay -> bay.id().equals(id)).findFirst();
    }

    public Optional<Device> deviceById(String id) {
        return devices.stream().filter(device -> device.id().equals(id)).findFirst();
    }

    public Optional<Conductor> conductorById(String id) {
        return conductors.stream().filter(conductor -> conductor.id().equals(id)).findFirst();
    }

    public Optional<Grounding> groundingById(String id) {
        return groundings.stream().filter(grounding -> grounding.id().equals(id)).findFirst();
    }

    public Set<Device> devicesOfBay(String bayId) {
        return devices.stream().filter(device -> device.bayId().equals(bayId))
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    public Set<Grounding> groundingsOfDevice(String deviceId) {
        return groundings.stream().filter(grounding -> grounding.deviceId().equals(deviceId))
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    public Set<Conductor> conductorsOf(String nodeId) {
        return conductors.stream()
                .filter(conductor -> conductor.fromNodeId().equals(nodeId) || conductor.toNodeId().equals(nodeId))
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    /** Применяет одну операцию к модели и возвращает новую модель. */
    public NetworkModel apply(Operation operation) {
        if (operation == null) {
            throw new IllegalArgumentException("operation не может быть null");
        }
        Device target = deviceById(operation.targetDeviceId())
                .orElseThrow(() -> new IllegalArgumentException("Неизвестный аппарат: " + operation.targetDeviceId()));
        if (operation.controlPlace() != null && !target.controlPlaces().contains(operation.controlPlace())) {
            throw new IllegalArgumentException(
                    "Место управления " + operation.controlPlace() + " недоступно для аппарата '" + target.id() + "'");
        }
        return switch (operation.type()) {
            case CONNECT -> changeState(target, DeviceState.CLOSED);
            case DISCONNECT -> changeState(target, DeviceState.OPEN);
            case GROUND -> changeGrounding(target, operation.groundingId(), true);
            case UNGROUND -> changeGrounding(target, operation.groundingId(), false);
            case CHECK_ABSENT_VOLTAGE, CHECK_LOCKOUT, HANG_SIGN, NOTIFY_DISPATCHER, CHECK_POSITION -> copy();
        };
    }

    private NetworkModel changeState(Device target, DeviceState newState) {
        if (!target.type().isSwitching()) {
            throw new IllegalArgumentException(
                    "Аппарат '" + target.id() + "' типа " + target.type() + " не имеет коммутационного положения");
        }
        if (target.state() == newState) {
            throw new IllegalArgumentException("Аппарат '" + target.id() + "' уже в положении " + newState);
        }
        return withDevices(replace(devices, target.withState(newState), Device::id));
    }

    private NetworkModel changeGrounding(Device target, String groundingId, boolean applied) {
        Grounding grounding = groundingById(groundingId)
                .orElseThrow(() -> new IllegalArgumentException("Неизвестное заземление: " + groundingId));
        if (!grounding.deviceId().equals(target.id())) {
            throw new IllegalArgumentException(
                    "Заземление '" + groundingId + "' не принадлежит аппарату '" + target.id() + "'");
        }
        if (grounding.applied() == applied) {
            throw new IllegalArgumentException(
                    "Заземление '" + groundingId + "' уже " + (applied ? "наложено" : "снято"));
        }
        return withGroundings(replace(groundings, grounding.withApplied(applied), Grounding::id));
    }

    private NetworkModel copy() {
        return new NetworkModel(
                substationId, substationName, bays, devices, conductors, groundings, energizedSourceIds);
    }

    private NetworkModel withDevices(Set<Device> newDevices) {
        return new NetworkModel(
                substationId, substationName, bays, newDevices, conductors, groundings, energizedSourceIds);
    }

    private NetworkModel withGroundings(Set<Grounding> newGroundings) {
        return new NetworkModel(
                substationId, substationName, bays, devices, conductors, newGroundings, energizedSourceIds);
    }

    private static <T> Set<T> replace(Set<T> items, T updated, Function<T, String> idExtractor) {
        String id = idExtractor.apply(updated);
        Set<T> result = new LinkedHashSet<>();
        boolean found = false;
        for (T item : items) {
            if (idExtractor.apply(item).equals(id)) {
                result.add(updated);
                found = true;
            } else {
                result.add(item);
            }
        }
        if (!found) {
            throw new IllegalArgumentException("Элемент '" + id + "' отсутствует в модели");
        }
        return result;
    }

    private static <T> Set<String> uniqueIds(Collection<T> items, Function<T, String> idExtractor, String kind) {
        Set<String> ids = new HashSet<>();
        for (T item : items) {
            String id = idExtractor.apply(item);
            if (!ids.add(id)) {
                throw new IllegalArgumentException("Дублирующийся идентификатор " + kind + ": '" + id + "'");
            }
        }
        return ids;
    }
}
