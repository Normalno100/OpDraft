package ru.opdraft.api.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import ru.opdraft.api.exception.ResourceNotFoundException;
import ru.opdraft.api.repository.BayRepository;
import ru.opdraft.api.repository.DeviceAliasRepository;
import ru.opdraft.api.repository.DeviceRepository;
import ru.opdraft.api.repository.GroundingRepository;
import ru.opdraft.api.repository.SubstationRepository;
import ru.opdraft.core.model.Bay;
import ru.opdraft.core.model.ControlPlace;
import ru.opdraft.core.model.Device;
import ru.opdraft.core.model.DeviceState;
import ru.opdraft.core.model.DeviceType;
import ru.opdraft.core.model.Grounding;
import ru.opdraft.core.model.GroundingType;
import ru.opdraft.core.model.NetworkModel;
import ru.opdraft.core.model.VoltageClass;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Сборка неизменяемой {@link NetworkModel} из справочных таблиц БД
 * (подстанции, присоединения, аппараты, синонимы, заземления).
 *
 * <p>Идентификаторы ядра формируются по естественным ключам справочника
 * ({@code bay:<имя>}, {@code dev:<имя>}, {@code gr:<аппарат>:<заземление>:<тип>}),
 * поэтому модель детерминирована и не зависит от порядка BIGSERIAL в БД.
 * Активные (не soft-deleted) записи заземлений из справочника имеют
 * {@code applied=false}: факт наложения заземления приходит из исполнения
 * бланка/SCADA, а не из справочных таблиц.
 *
 * <p>Готовая модель кэшируется по наименованию подстанции; все сервисы и
 * загрузчик, изменяющие справочники, инвалидируют кэш через
 * {@link #invalidate()}.
 */
@Service
@Transactional(readOnly = true)
public class NetworkModelService {

    public static final String CACHE = "networkModels";

    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };

    private final SubstationRepository substationRepository;
    private final BayRepository bayRepository;
    private final DeviceRepository deviceRepository;
    private final DeviceAliasRepository deviceAliasRepository;
    private final GroundingRepository groundingRepository;
    private final ObjectMapper objectMapper;

    public NetworkModelService(SubstationRepository substationRepository,
                               BayRepository bayRepository,
                               DeviceRepository deviceRepository,
                               DeviceAliasRepository deviceAliasRepository,
                               GroundingRepository groundingRepository,
                               ObjectMapper objectMapper) {
        this.substationRepository = substationRepository;
        this.bayRepository = bayRepository;
        this.deviceRepository = deviceRepository;
        this.deviceAliasRepository = deviceAliasRepository;
        this.groundingRepository = groundingRepository;
        this.objectMapper = objectMapper;
    }

    /** Возвращает модель сети подстанции из кэша, собирая её при промахе. */
    @Cacheable(cacheNames = CACHE, key = "#substationName")
    public NetworkModel get(String substationName) {
        if (!StringUtils.hasText(substationName)) {
            throw new IllegalArgumentException("Наименование подстанции обязательно");
        }
        String name = substationName.trim();
        ru.opdraft.api.entity.Substation substation = substationRepository.findFirstByName(name)
                .orElseThrow(() -> new ResourceNotFoundException("Substation", name));
        Long substationId = substation.getId();

        Map<Long, String> coreBayIdByDbId = new HashMap<>();
        Set<Bay> bays = new LinkedHashSet<>();
        List<ru.opdraft.api.entity.Bay> bayEntities = bayRepository.findBySubstationId(substationId).stream()
                .sorted(Comparator.comparing(ru.opdraft.api.entity.Bay::getName))
                .toList();
        for (ru.opdraft.api.entity.Bay entity : bayEntities) {
            String coreId = bayId(entity.getName());
            coreBayIdByDbId.put(entity.getId(), coreId);
            bays.add(new Bay(coreId, entity.getName(), voltageClassOf(entity, substation)));
        }

        Map<Long, String> coreDeviceIdByDbId = new HashMap<>();
        Map<Long, String> deviceNameByDbId = new HashMap<>();
        Map<Long, Set<String>> aliasesByDeviceDbId = groupAliases(substationId);
        List<ru.opdraft.api.entity.Device> deviceEntities = deviceRepository
                .findByBaySubstationId(substationId).stream()
                .sorted(Comparator.comparing(ru.opdraft.api.entity.Device::getName))
                .toList();
        Set<Device> devices = new LinkedHashSet<>();
        for (ru.opdraft.api.entity.Device entity : deviceEntities) {
            String coreId = deviceId(entity.getName());
            String coreBayId = coreBayIdByDbId.get(entity.getBay().getId());
            if (coreBayId == null) {
                throw new IllegalStateException(
                        "Аппарат '" + entity.getName() + "' ссылается на присоединение вне подстанции '" + name + "'");
            }
            coreDeviceIdByDbId.put(entity.getId(), coreId);
            deviceNameByDbId.put(entity.getId(), entity.getName());
            devices.add(new Device(
                    coreId,
                    coreBayId,
                    entity.getName(),
                    DeviceType.valueOf(entity.getType().trim()),
                    DeviceState.valueOf(entity.getState().trim()),
                    parseControlPlaces(entity.getControlPlaces()),
                    aliasesByDeviceDbId.getOrDefault(entity.getId(), Set.of())));
        }

        Set<Grounding> groundings = new LinkedHashSet<>();
        List<ru.opdraft.api.entity.Grounding> groundingEntities = groundingRepository
                .findByDeviceBaySubstationId(substationId).stream()
                .sorted(Comparator.comparing(ru.opdraft.api.entity.Grounding::getName)
                        .thenComparing(g -> g.getType().name()))
                .toList();
        for (ru.opdraft.api.entity.Grounding entity : groundingEntities) {
            Long deviceDbId = entity.getDevice().getId();
            String deviceName = deviceNameByDbId.get(deviceDbId);
            if (deviceName == null) {
                throw new IllegalStateException(
                        "Заземление '" + entity.getName() + "' ссылается на аппарат вне подстанции '" + name + "'");
            }
            GroundingType type = GroundingType.valueOf(entity.getType().name());
            groundings.add(new Grounding(
                    groundingId(deviceName, entity.getName(), type),
                    coreDeviceIdByDbId.get(deviceDbId),
                    entity.getName(),
                    type,
                    false));
        }

        return new NetworkModel(
                "ps:" + substation.getName(),
                substation.getName(),
                bays,
                devices,
                Set.of(),     // электрические связи появятся с таблицей проводников
                groundings,
                Set.of());    // источники питания задаются схемой/СCADA, не справочником
    }

    /** Инвалидирует кэш моделей после изменения справочных данных. */
    @CacheEvict(cacheNames = CACHE, allEntries = true)
    public void invalidate() {
        // аннотация выполняет инвалидацию
    }

    private Map<Long, Set<String>> groupAliases(Long substationId) {
        Map<Long, Set<String>> result = new HashMap<>();
        List<ru.opdraft.api.entity.DeviceAlias> aliases = deviceAliasRepository
                .findByDeviceBaySubstationId(substationId).stream()
                .sorted(Comparator.comparing(ru.opdraft.api.entity.DeviceAlias::getNormalizedAlias))
                .toList();
        for (ru.opdraft.api.entity.DeviceAlias alias : aliases) {
            result.computeIfAbsent(alias.getDevice().getId(), ignored -> new LinkedHashSet<>())
                    .add(alias.getNormalizedAlias());
        }
        return result;
    }

    private Set<ControlPlace> parseControlPlaces(String json) {
        if (!StringUtils.hasText(json)) {
            return Set.of();
        }
        try {
            List<String> places = objectMapper.readValue(json, STRING_LIST);
            Set<ControlPlace> result = new LinkedHashSet<>();
            for (String place : places) {
                result.add(ControlPlace.valueOf(place.trim()));
            }
            return result;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Некорректный формат controlPlaces: " + json, e);
        }
    }

    private static VoltageClass voltageClassOf(ru.opdraft.api.entity.Bay bay,
                                               ru.opdraft.api.entity.Substation substation) {
        BigDecimal kv = bay.getVoltageKv() != null ? bay.getVoltageKv() : substation.getVoltageKv();
        if (kv == null) {
            throw new IllegalStateException("Не задан класс напряжения для присоединения '" + bay.getName() + "'");
        }
        return VoltageClass.fromKv(kv.doubleValue());
    }

    private static String bayId(String name) {
        return "bay:" + name;
    }

    private static String deviceId(String name) {
        return "dev:" + name;
    }

    private static String groundingId(String deviceName, String groundingName, GroundingType type) {
        return "gr:" + deviceName + ":" + groundingName + ":" + type;
    }
}
