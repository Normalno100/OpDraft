package ru.opdraft.api.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import ru.opdraft.api.dto.DeviceStateDto;
import ru.opdraft.api.dto.GroundingDto;
import ru.opdraft.api.dto.NetworkNodeDto;
import ru.opdraft.api.dto.NetworkNodeKind;
import ru.opdraft.api.dto.NetworkViewDto;
import ru.opdraft.api.dto.TopologyEdgeDto;
import ru.opdraft.api.exception.ResourceNotFoundException;
import ru.opdraft.api.repository.SubstationRepository;
import ru.opdraft.core.model.Bay;
import ru.opdraft.core.model.Conductor;
import ru.opdraft.core.model.Device;
import ru.opdraft.core.model.DeviceState;
import ru.opdraft.core.model.Grounding;
import ru.opdraft.core.model.NetworkModel;
import ru.opdraft.core.model.TopologyEdge;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Проекция неизменяемой {@link NetworkModel} в REST-контракт
 * {@code GET /network/{substationId}}.
 *
 * <p>Принимает числовой идентификатор подстанции из справочника, строковый
 * идентификатор модели {@code ps:<имя>} либо наименование подстанции;
 * сборка модели делегируется {@link NetworkModelService} (кэш по имени).
 */
@Service
@Transactional(readOnly = true)
public class NetworkViewService {

    private static final String MODEL_ID_PREFIX = "ps:";

    private final SubstationRepository substationRepository;
    private final NetworkModelService modelService;

    public NetworkViewService(SubstationRepository substationRepository,
                              NetworkModelService modelService) {
        this.substationRepository = substationRepository;
        this.modelService = modelService;
    }

    public NetworkViewDto get(String substationId) {
        NetworkModel model = modelService.get(resolveSubstationName(substationId));
        return toDto(model);
    }

    private String resolveSubstationName(String substationId) {
        if (!StringUtils.hasText(substationId)) {
            throw new IllegalArgumentException("Идентификатор подстанции обязателен");
        }
        String raw = substationId.trim();
        if (raw.startsWith(MODEL_ID_PREFIX)) {
            return raw.substring(MODEL_ID_PREFIX.length());
        }
        try {
            Long dbId = Long.valueOf(raw);
            return substationRepository.findById(dbId)
                    .orElseThrow(() -> new ResourceNotFoundException("Substation", dbId))
                    .getName();
        } catch (NumberFormatException ignored) {
            // Наименование подстанции; существование проверяет NetworkModelService.get.
            return raw;
        }
    }

    private static NetworkViewDto toDto(NetworkModel model) {
        Map<String, NetworkNodeDto> nodes = new LinkedHashMap<>();
        for (Bay bay : model.bays().stream().sorted(Comparator.comparing(Bay::id)).toList()) {
            nodes.putIfAbsent(bay.id(), new NetworkNodeDto(
                    bay.id(), bay.name(), NetworkNodeKind.BAY,
                    bay.voltageClass().name(), bay.voltageClass().nominalKv(),
                    null, null, null));
        }
        for (Device device : model.devices().stream().sorted(Comparator.comparing(Device::id)).toList()) {
            nodes.putIfAbsent(device.id(), new NetworkNodeDto(
                    device.id(), device.name(), NetworkNodeKind.DEVICE,
                    null, null, null, null, null));
        }
        for (Conductor conductor : model.conductors().stream()
                .sorted(Comparator.comparing(Conductor::id)).toList()) {
            nodes.putIfAbsent(conductor.id(), new NetworkNodeDto(
                    conductor.id(), conductor.name(), NetworkNodeKind.CONDUCTOR,
                    conductor.voltageClass().name(), conductor.voltageClass().nominalKv(),
                    conductor.fromNodeId(), conductor.toNodeId(),
                    model.isEnergized(conductor.id())));
        }

        List<DeviceStateDto> devices = model.devices().stream()
                .sorted(Comparator.comparing(Device::id))
                .map(device -> new DeviceStateDto(
                        device.id(),
                        device.bayId(),
                        device.name(),
                        device.type().name(),
                        device.state().name(),
                        device.controlPlaces().stream().sorted().map(Enum::name).toList(),
                        List.copyOf(device.aliases())))
                .toList();

        List<GroundingDto> activeGroundings = model.groundings().stream()
                .filter(Grounding::applied)
                .sorted(Comparator.comparing(Grounding::id))
                .map(grounding -> new GroundingDto(
                        grounding.id(), grounding.deviceId(), grounding.name(), grounding.type().name()))
                .toList();

        List<TopologyEdgeDto> topologyEdges = model.topologyEdges().stream()
                .sorted(Comparator.comparing(TopologyEdge::deviceId))
                .map(edge -> new TopologyEdgeDto(
                        edge.deviceId(),
                        edge.fromConductorId(),
                        edge.toConductorId(),
                        model.deviceById(edge.deviceId()).orElseThrow().state() == DeviceState.CLOSED))
                .toList();

        return new NetworkViewDto(
                model.substationId(),
                model.substationName(),
                List.copyOf(nodes.values()),
                devices,
                activeGroundings,
                topologyEdges,
                model.energizedSourceIds().stream().sorted().toList());
    }
}
