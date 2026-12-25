package ru.opdraft.api.verifier;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import ru.opdraft.core.model.OperationType;
import ru.opdraft.core.verifier.BlockingRule;
import ru.opdraft.core.verifier.BlockingRuleMode;
import ru.opdraft.core.verifier.RuleFact;
import ru.opdraft.core.verifier.RulePredicate;
import ru.opdraft.core.verifier.RuleSeverity;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Разбирает строку таблицы {@code blocking_rules} в неизменяемое правило ядра.
 * Формат {@code predicate_json} описан в {@code docs/blocking-rules.md}.
 */
@Component
public class BlockingRuleJsonParser {

    private static final int SUPPORTED_SCHEMA_VERSION = 1;
    private static final Set<String> ROOT_FIELDS = Set.of(
            "schemaVersion", "mode", "operationTypes", "condition");

    private final ObjectMapper objectMapper;

    public BlockingRuleJsonParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public BlockingRule parse(String code, String description, String predicateJson,
                              String severity, String normativeRef) {
        if (predicateJson == null || predicateJson.isBlank()) {
            throw new IllegalArgumentException("predicate_json не может быть пустым");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(predicateJson);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Некорректный JSON predicate_json: " + e.getOriginalMessage(), e);
        }
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("predicate_json должен быть JSON-объектом");
        }
        assertOnlyFields(root, ROOT_FIELDS, "predicate_json");

        JsonNode versionNode = root.get("schemaVersion");
        if (versionNode == null || !versionNode.isInt()) {
            throw new IllegalArgumentException("schemaVersion обязателен и должен быть целым числом");
        }
        int schemaVersion = versionNode.intValue();
        if (schemaVersion != SUPPORTED_SCHEMA_VERSION) {
            throw new IllegalArgumentException(
                    "Неподдерживаемая версия schemaVersion: " + schemaVersion + " (ожидается 1)");
        }

        BlockingRuleMode mode = parseMode(root.get("mode"));
        Set<OperationType> operationTypes = parseOperationTypes(root.get("operationTypes"));
        JsonNode conditionNode = root.get("condition");
        if (conditionNode == null || !conditionNode.isObject()) {
            throw new IllegalArgumentException("condition обязателен и должен быть JSON-объектом");
        }
        RulePredicate condition = parsePredicate(conditionNode);
        RuleSeverity parsedSeverity = parseSeverity(severity);

        return new BlockingRule(code, description, parsedSeverity, normativeRef,
                mode, operationTypes, condition);
    }

    private static BlockingRuleMode parseMode(JsonNode node) {
        if (node == null || !node.isTextual()) {
            throw new IllegalArgumentException("mode обязателен и должен быть строкой (FORBID или REQUIRE)");
        }
        try {
            return BlockingRuleMode.valueOf(node.textValue().trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Неизвестный mode: '" + node.textValue() + "'");
        }
    }

    private static RuleSeverity parseSeverity(String severity) {
        if (severity == null || severity.isBlank()) {
            throw new IllegalArgumentException("severity не может быть пустым");
        }
        try {
            return RuleSeverity.valueOf(severity.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Неизвестный severity: '" + severity + "'");
        }
    }

    private static Set<OperationType> parseOperationTypes(JsonNode node) {
        Set<OperationType> result = new LinkedHashSet<>();
        if (node == null || node.isNull()) {
            return result;
        }
        if (!node.isArray()) {
            throw new IllegalArgumentException("operationTypes должен быть массивом строк");
        }
        for (JsonNode item : node) {
            if (!item.isTextual()) {
                throw new IllegalArgumentException("operationTypes должен содержать только строки");
            }
            try {
                result.add(OperationType.valueOf(item.textValue().trim()));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Неизвестный тип операции: '" + item.textValue() + "'");
            }
        }
        return result;
    }

    private static RulePredicate parsePredicate(JsonNode node) {
        if (!node.isObject()) {
            throw new IllegalArgumentException("Узел предиката должен быть JSON-объектом");
        }
        if (node.has("all")) {
            assertOnlyFields(node, Set.of("all"), "all");
            return new RulePredicate.All(parseConditionArray(node.get("all"), "all"));
        }
        if (node.has("any")) {
            assertOnlyFields(node, Set.of("any"), "any");
            return new RulePredicate.Any(parseConditionArray(node.get("any"), "any"));
        }
        if (node.has("not")) {
            assertOnlyFields(node, Set.of("not"), "not");
            JsonNode nested = node.get("not");
            if (!nested.isObject()) {
                throw new IllegalArgumentException("not должен содержать объект-предикат");
            }
            return new RulePredicate.Not(parsePredicate(nested));
        }
        if (node.has("fact")) {
            return parseFactPredicate(node);
        }
        throw new IllegalArgumentException("Узел предиката должен содержать all, any, not или fact");
    }

    private static List<RulePredicate> parseConditionArray(JsonNode node, String field) {
        if (!node.isArray() || node.isEmpty()) {
            throw new IllegalArgumentException(field + " должен быть непустым массивом предикатов");
        }
        List<RulePredicate> result = new ArrayList<>();
        for (JsonNode item : node) {
            if (!item.isObject()) {
                throw new IllegalArgumentException(field + " должен содержать объекты-предикаты");
            }
            result.add(parsePredicate(item));
        }
        return result;
    }

    private static RulePredicate parseFactPredicate(JsonNode node) {
        JsonNode factNode = node.get("fact");
        if (factNode == null || !factNode.isTextual() || factNode.textValue().isBlank()) {
            throw new IllegalArgumentException("fact должен быть непустой строкой");
        }
        String factName = factNode.textValue().trim();
        RuleFact.fromJsonName(factName);

        boolean hasEquals = node.has("equals");
        boolean hasIn = node.has("in");
        if (hasEquals == hasIn) {
            throw new IllegalArgumentException(
                    "Узел fact '" + factName + "' должен содержать ровно одно из полей equals или in");
        }

        Map<String, Object> parameters = new LinkedHashMap<>();
        node.fields().forEachRemaining(entry -> {
            String key = entry.getKey();
            if (!key.equals("fact") && !key.equals("equals") && !key.equals("in")) {
                parameters.put(key, toJavaValue(entry.getValue(), key));
            }
        });

        if (hasEquals) {
            Object expected = toJavaValue(node.get("equals"), "equals");
            return new RulePredicate.Equals(factName, parameters, expected);
        }
        JsonNode allowedNode = node.get("in");
        if (!allowedNode.isArray() || allowedNode.isEmpty()) {
            throw new IllegalArgumentException("in должен быть непустым массивом значений");
        }
        List<Object> allowedValues = new ArrayList<>();
        for (JsonNode item : allowedNode) {
            allowedValues.add(toJavaValue(item, "in"));
        }
        return new RulePredicate.In(factName, parameters, allowedValues);
    }

    private static Object toJavaValue(JsonNode node, String field) {
        if (node.isNull()) {
            return null;
        }
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        if (node.isTextual()) {
            return node.textValue();
        }
        if (node.isNumber()) {
            return node.decimalValue();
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

    private static void assertOnlyFields(JsonNode node, Set<String> allowed, String context) {
        node.fieldNames().forEachRemaining(field -> {
            if (!allowed.contains(field)) {
                throw new IllegalArgumentException("Неизвестное поле '" + field + "' в " + context);
            }
        });
    }
}
