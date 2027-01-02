package ru.opdraft.core.guardrails;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.InputFormat;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import ru.opdraft.core.model.BlankRole;
import ru.opdraft.core.model.ControlPlace;
import ru.opdraft.core.model.Device;
import ru.opdraft.core.model.DeviceState;
import ru.opdraft.core.model.Grounding;
import ru.opdraft.core.model.NetworkModel;
import ru.opdraft.core.model.OperationType;
import ru.opdraft.core.normalizer.EntityResolution;
import ru.opdraft.core.normalizer.NameNormalizer;
import ru.opdraft.core.normalizer.ResolutionStatus;
import ru.opdraft.core.verifier.RuleSeverity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;

/**
 * Единая точка входа выхода LLM в ядро (ТЗ §4).
 *
 * <p>Детерминированная чистая функция: не обращается к БД, сети, системному
 * времени и LLM. Выполняет пять проверок:
 * <ol>
 *   <li>JSON-схема контракта {@code SwitchingBlankDraft} с Jackson
 *       fail-on-unknown-properties;</li>
 *   <li>резолвинг сущностей через {@link NameNormalizer} без угадывания;</li>
 *   <li>допустимость {@code controlPlace} для роли пользователя и аппарата;</li>
 *   <li>конфигурируемые обязательные операции из {@link GuardrailPolicy};</li>
 *   <li>порог уверенности и неоднозначные сущности — черновик помечается
 *       «требует ручной правки».</li>
 * </ol>
 * Результат {@link GuardrailResult} содержит детализацию для UI и аудита.
 */
public final class DraftGuardrails {

    private static final String SCHEMA_RULE_ID = "GUARDRAIL_SCHEMA";
    private static final String SCHEMA_NORMATIVE_REF =
            "ТЗ OpDraft §4 п.1 — валидация JSON-схемы ответа ИИ-контура";
    private static final String CONFIDENCE_RULE_ID = "GUARDRAIL_CONFIDENCE_THRESHOLD";
    private static final String CONFIDENCE_NORMATIVE_REF =
            "ТЗ OpDraft §4 п.5 — черновик с уверенностью ниже порога требует ручной правки";
    private static final String AMBIGUOUS_ENTITIES_RULE_ID = "GUARDRAIL_AMBIGUOUS_ENTITIES";
    private static final String AMBIGUOUS_ENTITIES_NORMATIVE_REF =
            "ТЗ OpDraft §5 — неоднозначная сущность требует уточнения оператором";

    private final ObjectMapper objectMapper;
    private final JsonSchema schema;
    private final GuardrailPolicy defaultPolicy;

    public DraftGuardrails(String schemaJson) {
        this(schemaJson, GuardrailPolicy.defaults());
    }

    public DraftGuardrails(String schemaJson, GuardrailPolicy defaultPolicy) {
        if (schemaJson == null || schemaJson.isBlank()) {
            throw new IllegalArgumentException("JSON-схема черновика обязательна");
        }
        if (defaultPolicy == null) {
            throw new IllegalArgumentException("defaultPolicy не может быть null");
        }
        this.objectMapper = new ObjectMapper()
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);
        this.schema = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7)
                .getSchema(schemaJson, InputFormat.JSON);
        this.defaultPolicy = defaultPolicy;
    }

    /** Обработка с политикой по умолчанию и всеми ролями (для вызова из ядра/тестов). */
    public GuardrailResult process(String rawOutput, NetworkModel network) {
        return process(rawOutput, network, EnumSet.allOf(BlankRole.class), defaultPolicy);
    }

    /** Обработка с политикой по умолчанию и ролями текущего пользователя. */
    public GuardrailResult process(String rawOutput, NetworkModel network, Set<BlankRole> roles) {
        return process(rawOutput, network, roles, defaultPolicy);
    }

    /** Полная обработка сырого ответа LLM относительно модели сети и политики guardrails. */
    public GuardrailResult process(String rawOutput,
                                   NetworkModel network,
                                   Set<BlankRole> roles,
                                   GuardrailPolicy policy) {
        if (network == null) {
            throw new IllegalArgumentException("network не может быть null");
        }
        if (policy == null) {
            throw new IllegalArgumentException("policy не может быть null");
        }
        Set<BlankRole> effectiveRoles = roles == null ? Set.of() : Set.copyOf(roles);
        List<GuardrailIssue> issues = new ArrayList<>();

        if (rawOutput == null || rawOutput.isBlank()) {
            issues.add(schemaIssue("", "Пустой ответ ИИ-контура"));
            return rejected(null, issues, List.of());
        }

        String json = extractJson(rawOutput);
        JsonNode node;
        try {
            node = objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            issues.add(schemaIssue("", "Некорректный JSON: " + e.getOriginalMessage()));
            return rejected(null, issues, List.of());
        }
        if (node == null || !node.isObject()) {
            issues.add(schemaIssue("", "Ожидался JSON-объект черновика"));
            return rejected(null, issues, List.of());
        }

        RawDraft rawDraft;
        try {
            rawDraft = objectMapper.treeToValue(node, RawDraft.class);
        } catch (JsonProcessingException e) {
            // Jackson strict: неизвестные свойства, неверные типы и enum отклоняются здесь.
            issues.add(schemaIssue("", "Ответ не соответствует JSON-контракту: " + e.getOriginalMessage()));
            return rejected(null, issues, List.of());
        }

        List<ValidationMessage> violations = schema.validate(node).stream()
                .sorted(Comparator
                        .comparing((ValidationMessage m) -> m.getInstanceLocation() == null
                                ? "" : m.getInstanceLocation().toString())
                        .thenComparing(ValidationMessage::getMessage))
                .toList();
        if (!violations.isEmpty()) {
            for (ValidationMessage violation : violations) {
                String pointer = violation.getInstanceLocation() == null
                        ? "" : violation.getInstanceLocation().toString();
                String prefix = pointer.isBlank() ? "" : pointer + ": ";
                issues.add(schemaIssue(pointer, prefix + violation.getMessage()));
            }
            return rejected(rawDraft.confidence(), issues, List.of());
        }

        if (rawDraft.operations() == null || rawDraft.operations().isEmpty()
                || rawDraft.confidence() == null || rawDraft.ambiguousEntities() == null) {
            issues.add(schemaIssue("", "Черновик не содержит обязательных полей контракта"));
            return rejected(rawDraft.confidence(), issues, List.of());
        }

        List<GuardrailAmbiguousEntity> ambiguousEntities = new ArrayList<>();
        for (RawAmbiguousEntity entity : rawDraft.ambiguousEntities()) {
            if (entity == null) {
                issues.add(schemaIssue("$.ambiguous_entities", "Неоднозначная сущность не может быть null"));
                continue;
            }
            GuardrailAmbiguousEntity mapped = new GuardrailAmbiguousEntity(
                    entity.text(), entity.operationId(), entity.reason());
            ambiguousEntities.add(mapped);
            issues.add(new GuardrailIssue(
                    GuardrailIssueType.AMBIGUOUS_ENTITIES,
                    mapped.operationId(),
                    null,
                    "Неоднозначная сущность '" + mapped.text() + "': " + mapped.reason(),
                    AMBIGUOUS_ENTITIES_RULE_ID,
                    AMBIGUOUS_ENTITIES_NORMATIVE_REF,
                    RuleSeverity.WARNING));
        }

        double confidence = rawDraft.confidence();
        if (confidence < policy.confidenceThreshold()) {
            issues.add(new GuardrailIssue(
                    GuardrailIssueType.LOW_CONFIDENCE,
                    null,
                    null,
                    "Уверенность черновика " + formatConfidence(confidence)
                            + " ниже порога " + formatConfidence(policy.confidenceThreshold())
                            + " — требуется ручная правка",
                    CONFIDENCE_RULE_ID,
                    CONFIDENCE_NORMATIVE_REF,
                    RuleSeverity.WARNING));
        }

        Set<String> seenOperationIds = new HashSet<>();
        List<PendingOperation> pendingOperations = new ArrayList<>();
        List<ResolvedOperation> resolvedOperations = new ArrayList<>();
        for (RawOperation op : rawDraft.operations()) {
            if (op == null) {
                issues.add(schemaIssue("$.operations", "Операция черновика не может быть null"));
                continue;
            }
            if (!seenOperationIds.add(op.id())) {
                issues.add(new GuardrailIssue(
                        GuardrailIssueType.DUPLICATE_OPERATION_ID,
                        op.id(),
                        op.targetDeviceId(),
                        "Идентификатор операции '" + op.id() + "' повторяется в черновике",
                        "GUARDRAIL_DUPLICATE_OPERATION_ID",
                        "ТЗ OpDraft §4 — операции черновика должны быть однозначно идентифицированы"));
            }
            if (op.confidence() != null && op.confidence() < policy.confidenceThreshold()) {
                issues.add(new GuardrailIssue(
                        GuardrailIssueType.LOW_CONFIDENCE,
                        op.id(),
                        op.targetDeviceId(),
                        "Уверенность операции " + formatConfidence(op.confidence())
                                + " ниже порога " + formatConfidence(policy.confidenceThreshold())
                                + " — требуется ручная правка",
                        "GUARDRAIL_OPERATION_CONFIDENCE_THRESHOLD",
                        CONFIDENCE_NORMATIVE_REF,
                        RuleSeverity.WARNING));
            }

            Device resolvedDevice = null;
            String resolvedGroundingId = null;
            boolean deviceResolved = false;
            String rawTarget = op.targetDeviceId() == null ? "" : op.targetDeviceId().trim();
            EntityResolution<Device> deviceResolution = NameNormalizer.resolveDevice(rawTarget, network);
            if (deviceResolution.status() == ResolutionStatus.RESOLVED) {
                resolvedDevice = deviceResolution.value();
                deviceResolved = true;
            } else if (deviceResolution.status() == ResolutionStatus.AMBIGUOUS) {
                issues.add(new GuardrailIssue(
                        GuardrailIssueType.AMBIGUOUS_DEVICE,
                        op.id(),
                        rawTarget,
                        "Наименование аппарата '" + rawTarget + "' неоднозначно: "
                                + String.join(", ", deviceResolution.candidates())
                                + ". Уточните наименование",
                        "GUARDRAIL_AMBIGUOUS_DEVICE",
                        "ТЗ OpDraft §5 — неоднозначность нормализации требует уточнения оператором"));
            } else {
                issues.add(new GuardrailIssue(
                        GuardrailIssueType.UNKNOWN_DEVICE,
                        op.id(),
                        rawTarget,
                        "Аппарат '" + rawTarget + "' не найден в модели сети подстанции '"
                                + network.substationName() + "'; уточните наименование",
                        "GUARDRAIL_UNKNOWN_DEVICE",
                        "ТЗ OpDraft §4 п.2 — неизвестный аппарат отклоняется без угадывания"));
            }

            if (deviceResolved && (op.type() == OperationType.GROUND || op.type() == OperationType.UNGROUND)) {
                if (op.groundingId() == null || op.groundingId().isBlank()) {
                    issues.add(new GuardrailIssue(
                            GuardrailIssueType.MISSING_GROUNDING,
                            op.id(),
                            resolvedDevice.id(),
                            "Для операции " + op.type() + " не указан groundingId заземления",
                            "GUARDRAIL_MISSING_GROUNDING",
                            "ТЗ OpDraft §4 — заземление обязательно для операций GROUND и UNGROUND"));
                } else {
                    EntityResolution<Grounding> groundingResolution = NameNormalizer.resolveGrounding(
                            op.groundingId(), resolvedDevice.id(), network);
                    if (groundingResolution.status() == ResolutionStatus.RESOLVED) {
                        resolvedGroundingId = groundingResolution.value().id();
                    } else if (groundingResolution.status() == ResolutionStatus.AMBIGUOUS) {
                        issues.add(new GuardrailIssue(
                                GuardrailIssueType.AMBIGUOUS_GROUNDING,
                                op.id(),
                                resolvedDevice.id(),
                                "Заземление '" + op.groundingId() + "' неоднозначно: "
                                        + String.join(", ", groundingResolution.candidates()),
                                "GUARDRAIL_AMBIGUOUS_GROUNDING",
                                "ТЗ OpDraft §5 — неоднозначность нормализации требует уточнения оператором"));
                    } else {
                        issues.add(new GuardrailIssue(
                                GuardrailIssueType.UNKNOWN_GROUNDING,
                                op.id(),
                                resolvedDevice.id(),
                                "Заземление '" + op.groundingId() + "' не найдено у аппарата '"
                                        + resolvedDevice.name() + "'",
                                "GUARDRAIL_UNKNOWN_GROUNDING",
                                "ТЗ OpDraft §4 п.2 — неизвестное заземление отклоняется без угадывания"));
                    }
                }
            } else if (!(op.type() == OperationType.GROUND || op.type() == OperationType.UNGROUND)) {
                resolvedGroundingId = op.groundingId() == null || op.groundingId().isBlank()
                        ? null : op.groundingId().trim();
            }

            if (deviceResolved && op.controlPlace() != null) {
                if (!resolvedDevice.controlPlaces().contains(op.controlPlace())) {
                    issues.add(new GuardrailIssue(
                            GuardrailIssueType.CONTROL_PLACE_NOT_ALLOWED_FOR_DEVICE,
                            op.id(),
                            resolvedDevice.id(),
                            "Место управления " + op.controlPlace() + " недоступно для аппарата '"
                                    + resolvedDevice.name() + "' (доступны: "
                                    + allowedPlaces(resolvedDevice) + ")",
                            "GUARDRAIL_CONTROL_PLACE_DEVICE",
                            "ТЗ OpDraft §4 п.3 — допустимость места управления для аппарата"));
                }
                if (!policy.allowsRole(effectiveRoles, op.controlPlace())) {
                    issues.add(new GuardrailIssue(
                            GuardrailIssueType.CONTROL_PLACE_NOT_ALLOWED_FOR_ROLE,
                            op.id(),
                            resolvedDevice.id(),
                            "Место управления " + op.controlPlace() + " недопустимо для роли "
                                    + roleNames(effectiveRoles),
                            "GUARDRAIL_CONTROL_PLACE_ROLE",
                            "ТЗ OpDraft §4 п.3 — допустимость места управления для роли"));
                }
            }

            if (deviceResolved) {
                resolvedOperations.add(new ResolvedOperation(
                        op.id(),
                        op.type(),
                        resolvedDevice.id(),
                        resolvedGroundingId,
                        op.controlPlace(),
                        op.groupName(),
                        op.state(),
                        op.source(),
                        op.note(),
                        op.confidence()));
            }
            pendingOperations.add(new PendingOperation(
                    op.id(),
                    op.type(),
                    rawTarget,
                    deviceResolved ? resolvedDevice.id() : null,
                    deviceResolved ? resolvedDevice.name() : null));
        }

        checkRequiredOperations(pendingOperations, policy.requiredOperations(), issues);

        List<GuardrailAmbiguousEntity> immutableAmbiguous = List.copyOf(ambiguousEntities);
        boolean accepted = issues.stream().noneMatch(issue -> issue.severity() == RuleSeverity.ERROR);
        boolean requiresManualEdit = !accepted || !issues.isEmpty();
        ResolvedDraft resolvedDraft = accepted
                ? new ResolvedDraft(resolvedOperations, confidence, immutableAmbiguous)
                : null;
        return new GuardrailResult(
                accepted,
                requiresManualEdit,
                confidence,
                resolvedDraft,
                List.copyOf(issues),
                immutableAmbiguous);
    }

    private static void checkRequiredOperations(List<PendingOperation> pendingOperations,
                                                List<RequiredOperationRule> rules,
                                                List<GuardrailIssue> issues) {
        if (rules.isEmpty()) {
            return;
        }
        for (int i = 0; i < pendingOperations.size(); i++) {
            PendingOperation current = pendingOperations.get(i);
            if (current.resolvedDeviceId() == null) {
                continue;
            }
            for (RequiredOperationRule rule : rules) {
                if (!rule.appliesTo(current.type())) {
                    continue;
                }
                boolean satisfied = false;
                for (int j = 0; j < i; j++) {
                    PendingOperation previous = pendingOperations.get(j);
                    if (previous.type() != rule.requiredType() || previous.resolvedDeviceId() == null) {
                        continue;
                    }
                    if (rule.scope() == RequiredOperationScope.ANY
                            || Objects.equals(previous.resolvedDeviceId(), current.resolvedDeviceId())) {
                        satisfied = true;
                        break;
                    }
                }
                if (!satisfied) {
                    String message = rule.description() + " — аппарат '" + current.deviceName() + "'";
                    issues.add(new GuardrailIssue(
                            GuardrailIssueType.MISSING_REQUIRED_OPERATION,
                            current.id(),
                            current.resolvedDeviceId(),
                            message,
                            rule.ruleId(),
                            rule.normativeRef(),
                            rule.severity()));
                }
            }
        }
    }

    private static GuardrailResult rejected(Double confidence,
                                            List<GuardrailIssue> issues,
                                            List<GuardrailAmbiguousEntity> ambiguousEntities) {
        return new GuardrailResult(
                false,
                true,
                confidence,
                null,
                List.copyOf(issues),
                List.copyOf(ambiguousEntities));
    }

    private static GuardrailIssue schemaIssue(String pointer, String message) {
        String fullMessage = pointer == null || pointer.isBlank() ? message : pointer + ": " + message;
        return new GuardrailIssue(
                GuardrailIssueType.SCHEMA_VIOLATION,
                null,
                null,
                fullMessage,
                SCHEMA_RULE_ID,
                SCHEMA_NORMATIVE_REF,
                RuleSeverity.ERROR);
    }

    private static String allowedPlaces(Device device) {
        if (device.controlPlaces().isEmpty()) {
            return "не заданы";
        }
        StringJoiner joiner = new StringJoiner(", ");
        for (ControlPlace place : ControlPlace.values()) {
            if (device.controlPlaces().contains(place)) {
                joiner.add(place.name());
            }
        }
        return joiner.toString();
    }

    private static String roleNames(Set<BlankRole> roles) {
        if (roles == null || roles.isEmpty()) {
            return "не задана";
        }
        StringJoiner joiner = new StringJoiner(", ");
        for (BlankRole role : BlankRole.values()) {
            if (roles.contains(role)) {
                joiner.add(role.name());
            }
        }
        return joiner.toString();
    }

    private static String formatConfidence(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String extractJson(String content) {
        String text = content.trim();
        if (text.startsWith("```")) {
            int firstLineEnd = text.indexOf('\n');
            text = firstLineEnd >= 0 ? text.substring(firstLineEnd + 1) : text;
            int closingFence = text.lastIndexOf("```");
            if (closingFence >= 0) {
                text = text.substring(0, closingFence);
            }
            text = text.trim();
        }
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return text.substring(start, end + 1);
        }
        return text;
    }

    private record PendingOperation(
            String id,
            OperationType type,
            String rawTarget,
            String resolvedDeviceId,
            String deviceName) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    private record RawDraft(
            List<RawOperation> operations,
            Double confidence,
            @JsonProperty("ambiguous_entities") List<RawAmbiguousEntity> ambiguousEntities) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    private record RawOperation(
            String id,
            OperationType type,
            String targetDeviceId,
            String groundingId,
            ControlPlace controlPlace,
            String groupName,
            DeviceState state,
            String source,
            String note,
            Double confidence) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    private record RawAmbiguousEntity(
            String text,
            String operationId,
            String reason) {
    }
}
