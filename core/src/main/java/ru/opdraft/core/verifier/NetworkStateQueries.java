package ru.opdraft.core.verifier;

import ru.opdraft.core.model.Conductor;
import ru.opdraft.core.model.Grounding;
import ru.opdraft.core.model.NetworkModel;
import ru.opdraft.core.model.TopologyEdge;

import java.util.Set;
import java.util.TreeSet;

/** Запросы к снимку модели сети, используемые верификатором и движком правил. */
final class NetworkStateQueries {

    private NetworkStateQueries() {
    }

    static boolean hasAppliedGrounding(NetworkModel model, String deviceId) {
        return model.groundingsOfDevice(deviceId).stream().anyMatch(Grounding::applied);
    }

    /**
     * Аппарат считается находящимся под напряжением, если хотя бы один связанный
     * с ним проводник достижим от активного источника питания через замкнутые
     * последовательные аппараты.
     */
    static boolean isDeviceEnergized(NetworkModel model, String deviceId) {
        Set<String> conductorIds = new TreeSet<>();
        for (Conductor conductor : model.conductors()) {
            if (conductor.nodeIds().contains(deviceId)) {
                conductorIds.add(conductor.id());
            }
        }
        for (TopologyEdge edge : model.topologyEdges()) {
            if (edge.deviceId().equals(deviceId)) {
                conductorIds.add(edge.fromConductorId());
                conductorIds.add(edge.toConductorId());
            }
        }
        for (String conductorId : conductorIds) {
            if (model.isEnergized(conductorId)) {
                return true;
            }
        }
        return false;
    }
}
