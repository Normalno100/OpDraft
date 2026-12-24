package ru.opdraft.api.seed;

import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.exc.StreamReadException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;
import ru.opdraft.api.seed.SubstationSeed.AliasSpec;
import ru.opdraft.api.seed.SubstationSeed.BaySpec;
import ru.opdraft.api.seed.SubstationSeed.DeviceSpec;
import ru.opdraft.api.seed.SubstationSeed.GroundingSpec;
import ru.opdraft.api.seed.SubstationSeed.SubstationSpec;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Читает JSON/YAML-файл сида, проверяет схему и семантику и возвращает
 * типизированную модель. Все ошибки собираются в {@link SeedValidationException}
 * с путём до поля.
 */
@Component
public class SubstationSeedParser {

    public static final int SUPPORTED_SCHEMA_VERSION = 1;

    private final ObjectMapper jsonMapper;
    private final ObjectMapper yamlMapper;
    private final Validator validator;

    public SubstationSeedParser(Validator validator) {
        this.validator = validator;
        this.jsonMapper = configure(new ObjectMapper());
        this.yamlMapper = configure(new YAMLMapper());
    }

    public SubstationSeed parse(InputStream input, SeedFormat format) {
        ObjectMapper mapper = format == SeedFormat.JSON ? jsonMapper : yamlMapper;
        SubstationSeed seed;
        try {
            seed = mapper.readValue(input, SubstationSeed.class);
        } catch (JsonProcessingException e) {
            throw new SeedValidationException(describeParseError(e, format));
        } catch (IOException e) {
            throw new SeedValidationException(
                    "Не удалось прочитать файл сида: " + safeMessage(e));
        }

        if (seed == null) {
            throw new SeedValidationException("Файл сида пуст");
        }

        List<String> errors = new ArrayList<>();
        collectBeanValidationErrors(seed, errors);
        collectSemanticErrors(seed, errors);
        if (!errors.isEmpty()) {
            throw new SeedValidationException(errors);
        }
        return seed;
    }

    private static ObjectMapper configure(ObjectMapper mapper) {
        return mapper
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES);
    }

    private void collectBeanValidationErrors(SubstationSeed seed, List<String> errors) {
        Set<ConstraintViolation<SubstationSeed>> violations = validator.validate(seed);
        violations.stream()
                .sorted(Comparator.comparing(v -> v.getPropertyPath().toString()))
                .forEach(v -> errors.add(pathOf(v.getPropertyPath().toString()) + ": " + v.getMessage()));
    }

    private void collectSemanticErrors(SubstationSeed seed, List<String> errors) {
        if (seed.schemaVersion() != null
                && seed.schemaVersion() != SUPPORTED_SCHEMA_VERSION) {
            errors.add("schemaVersion: поддерживается только версия %d, получено %d"
                    .formatted(SUPPORTED_SCHEMA_VERSION, seed.schemaVersion()));
        }

        List<BaySpec> bays = seed.bays() == null ? List.of() : seed.bays();

        Set<String> bayNames = new HashSet<>();
        Set<String> deviceNames = new HashSet<>();
        for (int i = 0; i < bays.size(); i++) {
            BaySpec bay = bays.get(i);
            if (bay == null) {
                errors.add("bays[%d]: элемент не может быть null".formatted(i));
                continue;
            }
            String bayPath = "bays[%d]".formatted(i);
            if (isNotBlank(bay.name()) && !bayNames.add(key(bay.name()))) {
                errors.add("%s.name: дубликат наименования присоединения '%s'"
                        .formatted(bayPath, bay.name().trim()));
            }
            List<DeviceSpec> devices = bay.devices() == null ? List.of() : bay.devices();
            for (int j = 0; j < devices.size(); j++) {
                DeviceSpec device = devices.get(j);
                String devicePath = "%s.devices[%d]".formatted(bayPath, j);
                if (device == null) {
                    errors.add("%s: элемент не может быть null".formatted(devicePath));
                    continue;
                }
                if (isNotBlank(device.name()) && !deviceNames.add(key(device.name()))) {
                    errors.add("%s.name: дубликат наименования аппарата '%s' в пределах подстанции"
                            .formatted(devicePath, device.name().trim()));
                }
                validateAliases(device, devicePath, errors);
                validateGroundings(device, devicePath, errors);
            }
        }
    }

    private static void validateAliases(DeviceSpec device, String devicePath, List<String> errors) {
        List<AliasSpec> aliases = device.aliases() == null ? List.of() : device.aliases();
        Set<String> seen = new HashSet<>();
        for (int k = 0; k < aliases.size(); k++) {
            AliasSpec alias = aliases.get(k);
            String aliasPath = "%s.aliases[%d]".formatted(devicePath, k);
            if (alias == null) {
                errors.add("%s: элемент не может быть null".formatted(aliasPath));
                continue;
            }
            if (isNotBlank(alias.alias()) && !seen.add(key(alias.alias()))) {
                errors.add("%s.alias: дубликат синонима '%s' у аппарата '%s'"
                        .formatted(aliasPath, alias.alias().trim(), device.name()));
            }
        }
    }

    private static void validateGroundings(DeviceSpec device, String devicePath, List<String> errors) {
        List<GroundingSpec> groundings = device.groundings() == null ? List.of() : device.groundings();
        Set<String> seen = new HashSet<>();
        for (int k = 0; k < groundings.size(); k++) {
            GroundingSpec grounding = groundings.get(k);
            String groundingPath = "%s.groundings[%d]".formatted(devicePath, k);
            if (grounding == null) {
                errors.add("%s: элемент не может быть null".formatted(groundingPath));
                continue;
            }
            if (isNotBlank(grounding.name()) && grounding.type() != null) {
                String key = key(grounding.name()) + "|" + grounding.type().name();
                if (!seen.add(key)) {
                    errors.add("%s: дубликат заземления '%s' (%s) у аппарата '%s'"
                            .formatted(groundingPath, grounding.name().trim(),
                                    grounding.type(), device.name()));
                }
            }
        }
    }

    private static String describeParseError(JsonProcessingException e, SeedFormat format) {
        StringBuilder message = new StringBuilder();
        message.append("Ошибка разбора файла сида (").append(format).append(')');
        JsonLocation location = e.getLocation();
        if (location != null && location.getLineNr() > 0) {
            message.append(" в строке ").append(location.getLineNr());
            if (location.getColumnNr() > 0) {
                message.append(", столбец ").append(location.getColumnNr());
            }
        }
        message.append(": ");

        List<String> path = pathOf(e);
        if (!path.isEmpty()) {
            message.append(path.stream().map(SubstationSeedParser::pathOf).reduce((a, b) -> a + "." + b).orElse(""))
                    .append(": ");
        }

        if (e instanceof UnrecognizedPropertyException unrecognized) {
            message.append("неизвестное поле '").append(unrecognized.getPropertyName())
                    .append("'");
        } else if (e instanceof StreamReadException) {
            message.append("некорректный синтаксис: ").append(safeMessage(e));
        } else {
            message.append(safeMessage(e));
        }
        return message.toString();
    }

    private static List<String> pathOf(JsonProcessingException e) {
        if (!(e instanceof JsonMappingException mapping)) {
            return List.of();
        }
        List<String> path = new ArrayList<>();
        for (JsonMappingException.Reference reference : mapping.getPath()) {
            if (reference.getFieldName() != null) {
                path.add(reference.getFieldName());
            } else if (reference.getIndex() >= 0) {
                if (!path.isEmpty()) {
                    int last = path.size() - 1;
                    path.set(last, path.get(last) + "[" + reference.getIndex() + "]");
                } else {
                    path.add("[" + reference.getIndex() + "]");
                }
            }
        }
        return path;
    }

    private static String pathOf(String path) {
        // Bean Validation для списка отдаёт путь вида bays[0].devices[1].name;
        // для record-полей достаточно оставить как есть.
        return path;
    }

    private static boolean isNotBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static String key(String value) {
        return value.trim().toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    private static String safeMessage(Throwable e) {
        String message = e.getMessage();
        return message == null || message.isBlank() ? e.getClass().getSimpleName() : message;
    }
}
