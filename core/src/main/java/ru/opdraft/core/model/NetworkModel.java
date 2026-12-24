package ru.opdraft.core.model;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Неизменяемая формальная модель сети подстанции.
 * Любая допустимая операция возвращает новую модель, не мутируя текущую;
 * недопустимая операция отклоняется IllegalArgumentException.
 *
 * <p>Топологический граф проводимостей: вершины — {@link Conductor},
 * рёбра — {@link TopologyEdge} через замкнутые последовательные аппараты.
 * Граф не кэшируется в полях записи и перестраивается детерминированно
 * при каждом запросе из текущих состояний аппаратов.
 */
public record NetworkModel(
        String substationId,
        String substationName,
        Set<Bay> bays,
        Set<Device> devices,
        Set<Conductor> conductors,
        Set<Grounding> groundings,
        Set<String> energizedSourceIds,
        Set<TopologyEdge> topologyEdges) {

    public NetworkModel {
        substationId = Validation.requireNonBlank(substationId, "substationId");
        substationName = Validation.requireNonBlank(substationName, "substationName");
        bays = Validation.immutableSet(bays, "bays");
        devices = Validation.immutableSet(devices, "devices");
        conductors = Validation.immutableSet(conductors, "conductors");
        groundings = Validation.immutableSet(groundings, "groundings");
        energizedSourceIds = Validation.immutableNormalizedNames(energizedSourceIds, "energizedSourceIds");
        topologyEdges = Validation.immutableSet(topologyEdges, "topologyEdges");

        Set<String> bayIds = uniqueIds(bays, Bay::id, "присоединения");
        Set<String> deviceIds = uniqueIds(devices, Device::id, "аппарата");
        Set<String> conductorIds = uniqueIds(conductors, Conductor::id, "проводника");
        uniqueIds(groundings, Grounding::id, "заземления");

        Set<String> nodeIds = new HashSet<>(bayIds);
        nodeIds.addAll(deviceIds);

        Map<String, Device> devicesById = new HashMap<>();
        for (Device device : devices) {
            if (!bayIds.contains(device.bayId())) {
                throw new IllegalArgumentException(
                        "Аппарат '" + device.id() + "' ссылается на несуществующее присоединение '" + device.bayId() + "'");
            }
            devicesById.put(device.id(), device);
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
        // Источник питания задаётся идентификатором проводника либо узлом (присоединением/аппаратом),
        // к которому примыкают проводники.
        for (String sourceId : energizedSourceIds) {
            if (!nodeIds.contains(sourceId) && !conductorIds.contains(sourceId)) {
                throw new IllegalArgumentException("Источник питания '" + sourceId + "' отсутствует в модели сети");
            }
        }
        Set<String> edgeDevices = new HashSet<>();
        for (TopologyEdge edge : topologyEdges) {
            Device device = devicesById.get(edge.deviceId());
            if (device == null) {
                throw new IllegalArgumentException(
                        "Ребро топологии ссылается на несуществующий аппарат '" + edge.deviceId() + "'");
            }
            if (!device.type().isSeriesSwitching()) {
                throw new IllegalArgumentException(
                        "Аппарат '" + device.id() + "' типа " + device.type() + " не может соединять проводники");
            }
            if (!edgeDevices.add(edge.deviceId())) {
                throw new IllegalArgumentException("Аппарат '" + edge.deviceId() + "' задан в нескольких рёбрах топологии");
            }
            for (String conductorId : List.of(edge.fromConductorId(), edge.toConductorId())) {
                if (!conductorIds.contains(conductorId)) {
                    throw new IllegalArgumentException(
                            "Ребро топологии '" + edge.deviceId() + "' ссылается на несуществующий проводник '"
                                    + conductorId + "'");
                }
            }
        }
    }

    public NetworkModel(String substationId, String substationName, Set<Bay> bays, Set<Device> devices) {
        this(substationId, substationName, bays, devices, Set.of(), Set.of(), Set.of(), Set.of());
    }

    public NetworkModel(String substationId, String substationName, Set<Bay> bays, Set<Device> devices,
                        Set<Conductor> conductors, Set<Grounding> groundings, Set<String> energizedSourceIds) {
        this(substationId, substationName, bays, devices, conductors, groundings, energizedSourceIds, Set.of());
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
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public Set<Grounding> groundingsOfDevice(String deviceId) {
        return groundings.stream().filter(grounding -> grounding.deviceId().equals(deviceId))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public Set<Conductor> conductorsOf(String nodeId) {
        return conductors.stream()
                .filter(conductor -> conductor.fromNodeId().equals(nodeId) || conductor.toNodeId().equals(nodeId))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Истина, если проводник запитан от любого активного источника через замкнутые аппараты (BFS). */
    public boolean isEnergized(String conductorId) {
        requireKnownConductor(conductorId);
        return TopologyGraph.of(this).isEnergized(conductorId, energizedConductorIds());
    }

    /**
     * Возвращает идентификаторы аппаратов на кратчайшем пути проводимости
     * от {@code from} к {@code to} (BFS). Отключение этих аппаратов снимает
     * напряжение с {@code to} со стороны {@code from}; пустой список означает,
     * что путь проводимости отсутствует.
     */
    public List<String> deEnergizedPath(String from, String to) {
        requireKnownConductor(from);
        requireKnownConductor(to);
        return TopologyGraph.of(this).deEnergizedPath(from, to);
    }

    private void requireKnownConductor(String conductorId) {
        if (conductorId == null || !conductorById(conductorId).isPresent()) {
            throw new IllegalArgumentException("Неизвестный проводник: " + conductorId);
        }
    }

    private Set<String> energizedConductorIds() {
        Set<String> conductorIds = conductors.stream().map(Conductor::id).collect(Collectors.toSet());
        Set<String> result = new LinkedHashSet<>();
        for (String source : energizedSourceIds) {
            if (conductorIds.contains(source)) {
                result.add(source);
            } else {
                for (Conductor conductor : conductors) {
                    if (conductor.nodeIds().contains(source)) {
                        result.add(conductor.id());
                    }
                }
            }
        }
        return result;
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
                substationId, substationName, bays, devices, conductors, groundings, energizedSourceIds, topologyEdges);
    }

    private NetworkModel withDevices(Set<Device> newDevices) {
        return new NetworkModel(
                substationId, substationName, bays, newDevices, conductors, groundings, energizedSourceIds, topologyEdges);
    }

    private NetworkModel withGroundings(Set<Grounding> newGroundings) {
        return new NetworkModel(
                substationId, substationName, bays, devices, conductors, newGroundings, energizedSourceIds, topologyEdges);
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
