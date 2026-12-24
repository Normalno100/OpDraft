package ru.opdraft.core.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Граф проводимостей: вершины — проводники, рёбра — замкнутые последовательные
 * коммутационные аппараты. Простая реализация на BFS без внешних граф-библиотек.
 *
 * <p>Строится за O(V + E) из неизменяемого снимка {@link NetworkModel};
 * состояние графа полностью определяется текущими положениями аппаратов.
 */
final class TopologyGraph {

    private record Edge(String deviceId, String toConductorId) {
    }

    private record Step(String previousConductorId, String deviceId) {
    }

    private final Map<String, List<Edge>> adjacency;

    private TopologyGraph(Map<String, List<Edge>> adjacency) {
        this.adjacency = adjacency;
    }

    static TopologyGraph of(NetworkModel model) {
        Map<String, Device> devicesById = new HashMap<>();
        for (Device device : model.devices()) {
            devicesById.put(device.id(), device);
        }
        Map<String, List<Edge>> adjacency = new HashMap<>();
        for (Conductor conductor : model.conductors()) {
            adjacency.put(conductor.id(), new ArrayList<>());
        }
        for (TopologyEdge link : model.topologyEdges()) {
            Device device = devicesById.get(link.deviceId());
            if (device == null || !device.type().isSeriesSwitching()
                    || device.state() != DeviceState.CLOSED) {
                continue;
            }
            adjacency.get(link.fromConductorId())
                    .add(new Edge(link.deviceId(), link.toConductorId()));
            adjacency.get(link.toConductorId())
                    .add(new Edge(link.deviceId(), link.fromConductorId()));
        }
        // Детерминированный порядок обхода соседей при равной длине пути.
        for (List<Edge> edges : adjacency.values()) {
            edges.sort(Comparator.comparing(Edge::toConductorId).thenComparing(Edge::deviceId));
        }
        return new TopologyGraph(adjacency);
    }

    /** Истина, если проводник достижим из любого активного источника по замкнутым аппаратам. */
    boolean isEnergized(String conductorId, Set<String> sourceConductorIds) {
        return bfs(sourceConductorIds).containsKey(conductorId);
    }

    /**
     * Возвращает идентификаторы аппаратов на кратчайшем пути проводимости
     * от {@code from} к {@code to}; их отключение разрывает этот путь.
     * Пустой список, если путь отсутствует или {@code from.equals(to)}.
     */
    List<String> deEnergizedPath(String from, String to) {
        Map<String, Step> visited = bfs(Set.of(from));
        if (!visited.containsKey(to)) {
            return List.of();
        }
        List<String> deviceIds = new ArrayList<>();
        String current = to;
        while (!current.equals(from)) {
            Step step = visited.get(current);
            deviceIds.add(step.deviceId());
            current = step.previousConductorId();
        }
        Collections.reverse(deviceIds);
        return List.copyOf(deviceIds);
    }

    private Map<String, Step> bfs(Set<String> starts) {
        Map<String, Step> visited = new LinkedHashMap<>();
        ArrayDeque<String> queue = new ArrayDeque<>();
        for (String start : starts) {
            if (adjacency.containsKey(start) && !visited.containsKey(start)) {
                visited.put(start, null);
                queue.addLast(start);
            }
        }
        while (!queue.isEmpty()) {
            String current = queue.removeFirst();
            for (Edge edge : adjacency.getOrDefault(current, List.of())) {
                if (!visited.containsKey(edge.toConductorId())) {
                    visited.put(edge.toConductorId(), new Step(current, edge.deviceId()));
                    queue.addLast(edge.toConductorId());
                }
            }
        }
        return visited;
    }
}
