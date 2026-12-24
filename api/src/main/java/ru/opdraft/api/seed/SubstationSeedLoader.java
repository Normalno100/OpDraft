package ru.opdraft.api.seed;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import ru.opdraft.api.entity.AliasSource;
import ru.opdraft.api.entity.Bay;
import ru.opdraft.api.entity.Device;
import ru.opdraft.api.entity.DeviceAlias;
import ru.opdraft.api.entity.Grounding;
import ru.opdraft.api.entity.GroundingType;
import ru.opdraft.api.entity.Substation;
import ru.opdraft.api.repository.BayRepository;
import ru.opdraft.api.repository.DeviceAliasRepository;
import ru.opdraft.api.repository.DeviceRepository;
import ru.opdraft.api.repository.GroundingRepository;
import ru.opdraft.api.repository.SubstationRepository;
import ru.opdraft.api.seed.SubstationSeed.AliasSpec;
import ru.opdraft.api.seed.SubstationSeed.BaySpec;
import ru.opdraft.api.seed.SubstationSeed.DeviceSpec;
import ru.opdraft.api.seed.SubstationSeed.GroundingSpec;
import ru.opdraft.api.seed.SubstationSeed.SubstationSpec;
import ru.opdraft.api.service.NetworkModelService;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Идемпотентный загрузчик структуры подстанции из JSON/YAML в справочные
 * таблицы.
 *
 * <p>Естественные ключи: {@code substations.name},
 * {@code bays(substation_id, name)}, {@code devices(bay_id, name)},
 * {@code device_aliases(device_id, alias)},
 * {@code groundings(device_id, name, type)}. Повторная загрузка того же
 * файла не создаёт дублей и обновляет изменившиеся поля.
 */
@Service
public class SubstationSeedLoader {

    private static final String DEFAULT_ACTOR = "seed-loader";
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };

    private final SubstationSeedParser parser;
    private final SubstationRepository substationRepository;
    private final BayRepository bayRepository;
    private final DeviceRepository deviceRepository;
    private final DeviceAliasRepository deviceAliasRepository;
    private final GroundingRepository groundingRepository;
    private final ObjectMapper objectMapper;

    public SubstationSeedLoader(SubstationSeedParser parser,
                                SubstationRepository substationRepository,
                                BayRepository bayRepository,
                                DeviceRepository deviceRepository,
                                DeviceAliasRepository deviceAliasRepository,
                                GroundingRepository groundingRepository,
                                ObjectMapper objectMapper) {
        this.parser = parser;
        this.substationRepository = substationRepository;
        this.bayRepository = bayRepository;
        this.deviceRepository = deviceRepository;
        this.deviceAliasRepository = deviceAliasRepository;
        this.groundingRepository = groundingRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    @CacheEvict(cacheNames = NetworkModelService.CACHE, allEntries = true)
    public SeedLoadResult load(Resource resource, String actor) {
        String filename = resource.getFilename();
        SeedFormat format = SeedFormat.fromFilename(filename);
        try (InputStream input = resource.getInputStream()) {
            return load(input, format, actor);
        } catch (IOException e) {
            throw new SeedValidationException(
                    "Не удалось прочитать файл сида '%s': %s".formatted(filename, e.getMessage()));
        }
    }

    @Transactional
    @CacheEvict(cacheNames = NetworkModelService.CACHE, allEntries = true)
    public SeedLoadResult load(InputStream input, SeedFormat format, String actor) {
        SubstationSeed seed = parser.parse(input, format);
        String effectiveActor = StringUtils.hasText(actor) ? actor.trim() : DEFAULT_ACTOR;

        Counters counters = new Counters();
        Substation substation = upsertSubstation(seed.substation(), effectiveActor, counters);
        List<BaySpec> bays = seed.bays() == null ? List.of() : seed.bays();
        for (BaySpec baySpec : bays) {
            Bay bay = upsertBay(substation, baySpec, effectiveActor, counters);
            List<DeviceSpec> devices = baySpec.devices() == null ? List.of() : baySpec.devices();
            for (DeviceSpec deviceSpec : devices) {
                Device device = upsertDevice(bay, deviceSpec, effectiveActor, counters);
                upsertAliases(device, deviceSpec.aliases(), effectiveActor, counters);
                upsertGroundings(device, deviceSpec.groundings(), effectiveActor, counters);
            }
        }

        return new SeedLoadResult(
                substation.getId(),
                counters.substationsCreated, counters.substationsUpdated,
                counters.baysCreated, counters.baysUpdated,
                counters.devicesCreated, counters.devicesUpdated,
                counters.aliasesCreated, counters.aliasesUpdated,
                counters.groundingsCreated, counters.groundingsUpdated);
    }

    private Substation upsertSubstation(SubstationSpec spec,
                                        String actor,
                                        Counters counters) {
        Optional<Substation> existing = substationRepository.findFirstByName(spec.name().trim());
        if (existing.isPresent()) {
            Substation substation = existing.get();
            boolean changed = false;
            if (!Objects.equals(substation.getVoltageKv(), spec.voltageKv())) {
                substation.setVoltageKv(spec.voltageKv());
                changed = true;
            }
            if (!Objects.equals(substation.getDescription(), spec.description())) {
                substation.setDescription(spec.description());
                changed = true;
            }
            if (changed) {
                substationRepository.save(substation);
                counters.substationsUpdated++;
            }
            return substation;
        }

        Substation substation = new Substation(spec.name().trim(), spec.voltageKv(), spec.description());
        substation.setCreatedBy(actor);
        counters.substationsCreated++;
        return substationRepository.save(substation);
    }

    private Bay upsertBay(Substation substation,
                          BaySpec spec,
                          String actor,
                          Counters counters) {
        Optional<Bay> existing = bayRepository.findFirstBySubstationIdAndName(
                substation.getId(), spec.name().trim());
        if (existing.isPresent()) {
            Bay bay = existing.get();
            if (!Objects.equals(bay.getVoltageKv(), spec.voltageKv())) {
                bay.setVoltageKv(spec.voltageKv());
                bayRepository.save(bay);
                counters.baysUpdated++;
            }
            return bay;
        }

        Bay bay = new Bay(substation, spec.name().trim(), spec.voltageKv());
        bay.setCreatedBy(actor);
        counters.baysCreated++;
        return bayRepository.save(bay);
    }

    private Device upsertDevice(Bay bay,
                                DeviceSpec spec,
                                String actor,
                                Counters counters) {
        String state = StringUtils.hasText(spec.state()) ? spec.state().trim() : "UNKNOWN";
        List<String> controlPlaces = normalizedControlPlaces(spec.controlPlaces());

        Optional<Device> existing = deviceRepository.findFirstByBayIdAndName(bay.getId(), spec.name().trim());
        if (existing.isPresent()) {
            Device device = existing.get();
            boolean changed = false;
            if (!Objects.equals(device.getType(), spec.type().trim())) {
                device.setType(spec.type().trim());
                changed = true;
            }
            if (!Objects.equals(device.getState(), state)) {
                device.setState(state);
                changed = true;
            }
            if (!controlPlacesEqual(device.getControlPlaces(), controlPlaces)) {
                device.setControlPlaces(toJson(controlPlaces));
                changed = true;
            }
            if (changed) {
                deviceRepository.save(device);
                counters.devicesUpdated++;
            }
            return device;
        }

        Device device = new Device(bay, spec.name().trim(), spec.type().trim());
        device.setState(state);
        device.setControlPlaces(toJson(controlPlaces));
        device.setCreatedBy(actor);
        counters.devicesCreated++;
        return deviceRepository.save(device);
    }

    private void upsertAliases(Device device,
                               List<AliasSpec> aliasSpecs,
                               String actor,
                               Counters counters) {
        if (aliasSpecs == null) {
            return;
        }
        for (AliasSpec spec : aliasSpecs) {
            String alias = spec.alias().trim();
            String normalized = normalizeAlias(alias);
            AliasSource source = spec.source() == null ? AliasSource.MANUAL : spec.source();
            Optional<DeviceAlias> existing = deviceAliasRepository
                    .findFirstByDeviceIdAndAlias(device.getId(), alias);
            if (existing.isPresent()) {
                DeviceAlias deviceAlias = existing.get();
                boolean changed = false;
                if (!Objects.equals(deviceAlias.getNormalizedAlias(), normalized)) {
                    deviceAlias.setNormalizedAlias(normalized);
                    changed = true;
                }
                if (deviceAlias.getSource() != source) {
                    deviceAlias.setSource(source);
                    changed = true;
                }
                if (changed) {
                    deviceAliasRepository.save(deviceAlias);
                    counters.aliasesUpdated++;
                }
            } else {
                DeviceAlias deviceAlias = new DeviceAlias(device, alias, normalized, source);
                deviceAlias.setCreatedBy(actor);
                counters.aliasesCreated++;
                deviceAliasRepository.save(deviceAlias);
            }
        }
    }

    private void upsertGroundings(Device device,
                                  List<GroundingSpec> groundingSpecs,
                                  String actor,
                                  Counters counters) {
        if (groundingSpecs == null) {
            return;
        }
        for (GroundingSpec spec : groundingSpecs) {
            String name = spec.name().trim();
            GroundingType type = spec.type();
            Optional<Grounding> existing = groundingRepository
                    .findFirstByDeviceIdAndNameAndType(device.getId(), name, type);
            if (existing.isEmpty()) {
                Grounding grounding = new Grounding(device, name, type);
                grounding.setCreatedBy(actor);
                counters.groundingsCreated++;
                groundingRepository.save(grounding);
            }
        }
    }

    private static List<String> normalizedControlPlaces(List<String> controlPlaces) {
        return controlPlaces == null
                ? List.of()
                : controlPlaces.stream().map(String::trim).toList();
    }

    private boolean controlPlacesEqual(String storedJson, List<String> desired) {
        if (!StringUtils.hasText(storedJson)) {
            return desired.isEmpty();
        }
        try {
            List<String> stored = objectMapper.readValue(storedJson, STRING_LIST);
            return stored.equals(desired);
        } catch (JsonProcessingException e) {
            return false;
        }
    }

    private String toJson(List<String> controlPlaces) {
        try {
            return objectMapper.writeValueAsString(controlPlaces);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Не удалось сериализовать controlPlaces", e);
        }
    }

    /**
     * Базовая нормализация синонима: trim, нижний регистр, замена ё→е,
     * схлопывание пробелов. Полный нормализатор появится в отдельной задаче.
     */
    static String normalizeAlias(String alias) {
        return alias.trim()
                .toLowerCase(Locale.ROOT)
                .replace('ё', 'е')
                .replaceAll("\\s+", " ");
    }

    private static final class Counters {
        int substationsCreated;
        int substationsUpdated;
        int baysCreated;
        int baysUpdated;
        int devicesCreated;
        int devicesUpdated;
        int aliasesCreated;
        int aliasesUpdated;
        int groundingsCreated;
        int groundingsUpdated;
    }
}
