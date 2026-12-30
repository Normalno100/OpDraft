package ru.opdraft.api.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.criteria.Join;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import ru.opdraft.api.dto.DeviceDto;
import ru.opdraft.api.dto.DeviceRequest;
import ru.opdraft.api.entity.Bay;
import ru.opdraft.api.entity.Device;
import ru.opdraft.api.entity.Substation;
import ru.opdraft.api.exception.ResourceNotFoundException;
import ru.opdraft.api.repository.BayRepository;
import ru.opdraft.api.repository.DeviceRepository;
import ru.opdraft.api.security.CurrentActor;

import java.util.List;
import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class DeviceService {

    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };

    private final DeviceRepository deviceRepository;
    private final BayRepository bayRepository;
    private final ObjectMapper objectMapper;
    private final AuditPublisher auditPublisher;

    public DeviceService(DeviceRepository deviceRepository,
                         BayRepository bayRepository,
                         ObjectMapper objectMapper,
                         AuditPublisher auditPublisher) {
        this.deviceRepository = deviceRepository;
        this.bayRepository = bayRepository;
        this.objectMapper = objectMapper;
        this.auditPublisher = auditPublisher;
    }

    public Page<DeviceDto> findAll(int page, int size, Long substationId, Long bayId, String name) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "name"));
        Specification<Device> spec = (root, query, cb) -> cb.conjunction();
        if (bayId != null) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get("bay").get("id"), bayId));
        }
        if (substationId != null) {
            spec = spec.and((root, query, cb) -> {
                Join<Device, Bay> bay = root.join("bay");
                Join<Bay, Substation> substation = bay.join("substation");
                return cb.equal(substation.get("id"), substationId);
            });
        }
        if (StringUtils.hasText(name)) {
            String pattern = "%" + name.trim().toLowerCase(Locale.ROOT) + "%";
            spec = spec.and((root, query, cb) ->
                    cb.like(cb.lower(root.<String>get("name")), pattern));
        }
        return deviceRepository.findAll(spec, pageable).map(this::toDto);
    }

    @Transactional
    @CacheEvict(cacheNames = NetworkModelService.CACHE, allEntries = true)
    public DeviceDto create(DeviceRequest request) {
        Bay bay = bayRepository.findById(request.bayId())
                .orElseThrow(() -> new ResourceNotFoundException("Bay", request.bayId()));
        Device device = new Device(bay, request.name(), request.type());
        applyEditableFields(device, request);
        device.setCreatedBy(CurrentActor.name());
        DeviceDto after = toDto(deviceRepository.save(device));
        auditPublisher.publish("DEVICE_CREATED", "DEVICE", after.id(), null, after);
        return after;
    }

    @Transactional
    @CacheEvict(cacheNames = NetworkModelService.CACHE, allEntries = true)
    public DeviceDto update(Long id, DeviceRequest request) {
        Device device = deviceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Device", id));
        DeviceDto before = toDto(device);
        Bay bay = bayRepository.findById(request.bayId())
                .orElseThrow(() -> new ResourceNotFoundException("Bay", request.bayId()));
        device.setBay(bay);
        device.setName(request.name());
        device.setType(request.type());
        applyEditableFields(device, request);
        DeviceDto after = toDto(deviceRepository.save(device));
        auditPublisher.publish("DEVICE_UPDATED", "DEVICE", id, before, after);
        return after;
    }

    private void applyEditableFields(Device device, DeviceRequest request) {
        if (StringUtils.hasText(request.state())) {
            device.setState(request.state());
        }
        List<String> places = request.controlPlaces() == null ? List.of() : request.controlPlaces();
        try {
            device.setControlPlaces(objectMapper.writeValueAsString(places));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Некорректный формат controlPlaces", e);
        }
    }

    private DeviceDto toDto(Device device) {
        return new DeviceDto(
                device.getId(),
                device.getBay().getId(),
                device.getBay().getSubstation().getId(),
                device.getName(),
                device.getType(),
                device.getState(),
                parseControlPlaces(device.getControlPlaces()));
    }

    private List<String> parseControlPlaces(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, STRING_LIST);
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }
}
