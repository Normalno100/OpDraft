package ru.opdraft.core.verifier;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ru.opdraft.core.model.Bay;
import ru.opdraft.core.model.Conductor;
import ru.opdraft.core.model.ControlPlace;
import ru.opdraft.core.model.Device;
import ru.opdraft.core.model.DeviceState;
import ru.opdraft.core.model.DeviceType;
import ru.opdraft.core.model.Grounding;
import ru.opdraft.core.model.GroundingType;
import ru.opdraft.core.model.NetworkModel;
import ru.opdraft.core.model.Operation;
import ru.opdraft.core.model.OperationType;
import ru.opdraft.core.model.TopologyEdge;
import ru.opdraft.core.model.VoltageClass;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Загрузчик ресурсов регрессионного корпуса верификатора.
 *
 * <p>Корпус хранится в {@code core/src/test/resources/verifier-corpus/}:
 * общая модель сети {@code model/pilot-substation.json}, правила блокировки
 * {@code model/pilot-rules.json} и JSON-фикстуры последовательностей в
 * {@code sequences/}. Парсер тестовый и не является частью продакшн-кода ядра.
 */
final class VerifierCorpusFixtures {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String BASE = "/verifier-corpus/";

    private VerifierCorpusFixtures() {
    }

    record ExpectedIssue(
            VerificationIssueType type,
            String operationId,
            String deviceId,
            String ruleId) {
    }

    record CorpusCase(
            String id,
            String description,
            List<Operation> operations,
            List<ExpectedIssue> expectedIssues) {

        boolean expectedValid() {
            return expectedIssues.isEmpty();
        }
    }

    static NetworkModel loadModel() {
        try (InputStream in = openResource("model/pilot-substation.json")) {
            JsonNode root = MAPPER.readTree(in);
            requireSchemaVersion(root, "model/pilot-substation.json");

            Set<Bay> bays = new LinkedHashSet<>();
            for (JsonNode node : requireArray(root, "bays")) {
                bays.add(new Bay(
                        text(node, "id"),
                        text(node, "name"),
                        VoltageClass.valueOf(text(node, "voltageClass"))));
            }

            Set<Device> devices = new LinkedHashSet<>();
            for (JsonNode node : requireArray(root, "devices")) {
                devices.add(new Device(
                        text(node, "id"),
                        text(node, "bayId"),
                        text(node, "name"),
                        DeviceType.valueOf(text(node, "type")),
                        DeviceState.valueOf(text(node, "state")),
                        enumSet(requireArray(node, "controlPlaces"), ControlPlace::valueOf),
                        stringSet(requireArray(node, "aliases"))));
            }

            Set<Conductor> conductors = new LinkedHashSet<>();
            for (JsonNode node : requireArray(root, "conductors")) {
                conductors.add(new Conductor(
                        text(node, "id"),
                        text(node, "name"),
                        text(node, "fromNodeId"),
                        text(node, "toNodeId"),
                        VoltageClass.valueOf(text(node, "voltageClass"))));
            }

            Set<Grounding> groundings = new LinkedHashSet<>();
            for (JsonNode node : requireArray(root, "groundings")) {
                boolean applied = false;
                JsonNode appliedNode = node.get("applied");
                if (appliedNode != null && !appliedNode.isNull()) {
                    if (!appliedNode.isBoolean()) {
                        throw new IllegalArgumentException("Поле applied должно быть boolean");
                    }
                    applied = appliedNode.booleanValue();
                }
                groundings.add(new Grounding(
                        text(node, "id"),
                        text(node, "deviceId"),
                        text(node, "name"),
                        GroundingType.valueOf(text(node, "type")),
                        applied));
            }

            Set<TopologyEdge> edges = new LinkedHashSet<>();
            for (JsonNode node : requireArray(root, "topologyEdges")) {
                edges.add(new TopologyEdge(
                        text(node, "deviceId"),
                        text(node, "fromConductorId"),
                        text(node, "toConductorId")));
            }

            return new NetworkModel(
                    text(root, "substationId"),
                    text(root, "substationName"),
                    bays,
                    devices,
                    conductors,
                    groundings,
                    stringSet(requireArray(root, "energizedSourceIds")),
                    edges);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<BlockingRule> loadRules() {
        try (InputStream in = openResource("model/pilot-rules.json")) {
            JsonNode root = MAPPER.readTree(in);
            if (root == null || !root.isArray()) {
                throw new IllegalArgumentException("model/pilot-rules.json должен быть JSON-массивом");
            }
            List<BlockingRule> rules = new ArrayList<>();
            for (JsonNode row : root) {
                JsonNode predicate = row.get("predicate");
                requireSchemaVersion(predicate, "model/pilot-rules.json predicate");
                Set<OperationType> operationTypes = enumSet(
                        optionalArray(predicate, "operationTypes"), OperationType::valueOf);
                rules.add(new BlockingRule(
                        text(row, "code"),
                        text(row, "description"),
                        RuleSeverity.valueOf(text(row, "severity")),
                        text(row, "normativeRef"),
                        BlockingRuleMode.valueOf(text(predicate, "mode")),
                        operationTypes,
                        parsePredicate(predicate.get("condition"))));
            }
            return List.copyOf(rules);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<CorpusCase> loadCases() {
        URL sequencesUrl = VerifierCorpusFixtures.class.getResource(BASE + "sequences");
        if (sequencesUrl == null) {
            throw new IllegalStateException("Не найден каталог фикстур " + BASE + "sequences");
        }
        Path directory;
        try {
            directory = Path.of(sequencesUrl.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Некорректный URI каталога фикстур", e);
        }
        try (Stream<Path> paths = Files.list(directory)) {
            List<Path> files = paths
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .toList();
            List<CorpusCase> cases = new ArrayList<>(files.size());
            for (Path file : files) {
                try (InputStream in = Files.newInputStream(file)) {
                    cases.add(parseCase(MAPPER.readTree(in), file.getFileName().toString()));
                }
            }
            return List.copyOf(cases);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static CorpusCase parseCase(JsonNode root, String fileName) {
        requireSchemaVersion(root, "sequences/" + fileName);
        String id = text(root, "id");
        String expectedFileName = fileName.endsWith(".json")
                ? fileName.substring(0, fileName.length() - ".json".length())
                : fileName;
        if (!id.equals(expectedFileName)) {
            throw new IllegalArgumentException(
                    "id фикстуры '" + id + "' не совпадает с именем файла '" + fileName + "'");
        }

        List<Operation> operations = new ArrayList<>();
        for (JsonNode node : requireArray(root, "operations")) {
            OperationType type = OperationType.valueOf(text(node, "type"));
            String groundingId = optionalText(node, "groundingId");
            String controlPlaceText = optionalText(node, "controlPlace");
            ControlPlace controlPlace = controlPlaceText == null
                    ? null
                    : ControlPlace.valueOf(controlPlaceText);
            operations.add(new Operation(
                    text(node, "id"),
                    type,
                    text(node, "targetDeviceId"),
                    groundingId,
                    controlPlace));
        }

        List<ExpectedIssue> expectedIssues = new ArrayList<>();
        for (JsonNode node : requireArray(root, "expectedIssues")) {
            expectedIssues.add(new ExpectedIssue(
                    VerificationIssueType.valueOf(text(node, "type")),
                    text(node, "operationId"),
                    text(node, "deviceId"),
                    text(node, "ruleId")));
        }

        return new CorpusCase(
                id,
                text(root, "description"),
                List.copyOf(operations),
                List.copyOf(expectedIssues));
    }

    private static RulePredicate parsePredicate(JsonNode node) {
        if (node == null || !node.isObject()) {
            throw new IllegalArgumentException("Узел предиката должен быть JSON-объектом");
        }
        int variants = (node.has("all") ? 1 : 0)
                + (node.has("any") ? 1 : 0)
                + (node.has("not") ? 1 : 0)
                + (node.has("fact") ? 1 : 0);
        if (variants != 1) {
            throw new IllegalArgumentException("Узел предиката должен содержать ровно один вид: all/any/not/fact");
        }
        if (node.has("all")) {
            return new RulePredicate.All(parsePredicateArray(node.get("all"), "all"));
        }
        if (node.has("any")) {
            return new RulePredicate.Any(parsePredicateArray(node.get("any"), "any"));
        }
        if (node.has("not")) {
            return new RulePredicate.Not(parsePredicate(node.get("not")));
        }

        String fact = text(node, "fact");
        RuleFact.fromJsonName(fact);
        boolean hasEquals = node.has("equals");
        boolean hasIn = node.has("in");
        if (hasEquals == hasIn) {
            throw new IllegalArgumentException(
                    "Узел fact '" + fact + "' должен содержать ровно одно из полей equals или in");
        }
        Map<String, Object> parameters = new LinkedHashMap<>();
        node.fields().forEachRemaining(entry -> {
            String key = entry.getKey();
            if (!key.equals("fact") && !key.equals("equals") && !key.equals("in")) {
                parameters.put(key, toJavaValue(entry.getValue(), key));
            }
        });
        if (hasEquals) {
            return new RulePredicate.Equals(fact, parameters, toJavaValue(node.get("equals"), "equals"));
        }
        JsonNode allowedNode = node.get("in");
        if (!allowedNode.isArray() || allowedNode.isEmpty()) {
            throw new IllegalArgumentException("in должен быть непустым массивом значений");
        }
        List<Object> allowedValues = new ArrayList<>();
        for (JsonNode item : allowedNode) {
            allowedValues.add(toJavaValue(item, "in"));
        }
        return new RulePredicate.In(fact, parameters, allowedValues);
    }

    private static List<RulePredicate> parsePredicateArray(JsonNode node, String field) {
        if (!node.isArray() || node.isEmpty()) {
            throw new IllegalArgumentException(field + " должен быть непустым массивом предикатов");
        }
        List<RulePredicate> result = new ArrayList<>();
        for (JsonNode item : node) {
            result.add(parsePredicate(item));
        }
        return result;
    }

    private static Object toJavaValue(JsonNode node, String field) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        if (node.isTextual()) {
            return node.textValue();
        }
        if (node.isNumber()) {
            BigDecimal decimal = node.decimalValue();
            return decimal;
        }
        if (node.isArray()) {
            List<Object> values = new ArrayList<>();
            for (JsonNode item : node) {
                values.add(toJavaValue(item, field));
            }
            return List.copyOf(values);
        }
        throw new IllegalArgumentException("Поле '" + field + "' должно быть скаляром или массивом скаляров");
    }

    private static InputStream openResource(String relativePath) {
        InputStream stream = VerifierCorpusFixtures.class.getResourceAsStream(BASE + relativePath);
        if (stream == null) {
            throw new IllegalStateException("Не найден ресурс корпуса: " + BASE + relativePath);
        }
        return stream;
    }

    private static void requireSchemaVersion(JsonNode root, String context) {
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException(context + ": ожидался JSON-объект");
        }
        JsonNode version = root.get("schemaVersion");
        if (version == null || !version.isInt() || version.intValue() != 1) {
            throw new IllegalArgumentException(context + ": schemaVersion должен быть равен 1");
        }
    }

    private static JsonNode requireArray(JsonNode parent, String field) {
        JsonNode node = parent.get(field);
        if (node == null || !node.isArray()) {
            throw new IllegalArgumentException("Поле '" + field + "' должно быть массивом");
        }
        return node;
    }

    private static JsonNode optionalArray(JsonNode parent, String field) {
        JsonNode node = parent.get(field);
        if (node == null || node.isNull()) {
            return MAPPER.createArrayNode();
        }
        if (!node.isArray()) {
            throw new IllegalArgumentException("Поле '" + field + "' должно быть массивом");
        }
        return node;
    }

    private static String text(JsonNode parent, String field) {
        JsonNode node = parent.get(field);
        if (node == null || !node.isTextual() || node.textValue().isBlank()) {
            throw new IllegalArgumentException("Поле '" + field + "' должно быть непустой строкой");
        }
        return node.textValue();
    }

    private static String optionalText(JsonNode parent, String field) {
        JsonNode node = parent.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isTextual() || node.textValue().isBlank()) {
            throw new IllegalArgumentException("Поле '" + field + "' должно быть непустой строкой");
        }
        return node.textValue();
    }

    private static Set<String> stringSet(JsonNode arrayNode) {
        Set<String> values = new LinkedHashSet<>();
        for (JsonNode item : arrayNode) {
            if (!item.isTextual()) {
                throw new IllegalArgumentException("Ожидался массив строк");
            }
            values.add(item.textValue());
        }
        return values;
    }

    private static <E extends Enum<E>> Set<E> enumSet(JsonNode arrayNode, java.util.function.Function<String, E> parser) {
        Set<E> values = new LinkedHashSet<>();
        for (JsonNode item : arrayNode) {
            if (!item.isTextual()) {
                throw new IllegalArgumentException("Ожидался массив строк для enum-значений");
            }
            values.add(parser.apply(item.textValue()));
        }
        return values;
    }
}
