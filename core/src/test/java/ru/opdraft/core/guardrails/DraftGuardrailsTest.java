package ru.opdraft.core.guardrails;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.opdraft.core.model.Bay;
import ru.opdraft.core.model.BlankRole;
import ru.opdraft.core.model.ControlPlace;
import ru.opdraft.core.model.Device;
import ru.opdraft.core.model.DeviceState;
import ru.opdraft.core.model.DeviceType;
import ru.opdraft.core.model.Grounding;
import ru.opdraft.core.model.GroundingType;
import ru.opdraft.core.model.NetworkModel;
import ru.opdraft.core.model.OperationType;
import ru.opdraft.core.verifier.RuleSeverity;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DraftGuardrailsTest {

    private static final Bay BAY = new Bay("bay:1", "Секция 1", 10.0);

    private DraftGuardrails guardrails;
    private NetworkModel model;
    private Device breaker;
    private Device disconnector;
    private Grounding grounding;

    @BeforeEach
    void setUp() {
        guardrails = new DraftGuardrails(loadSchema());
        breaker = new Device("dev:Ввод 1", BAY.id(), "Ввод 1", DeviceType.BREAKER,
                DeviceState.CLOSED, Set.of(ControlPlace.LOCAL, ControlPlace.REMOTE),
                Set.of("q1", "ввод 1 т-1"));
        disconnector = new Device("dev:Л-10-1", BAY.id(), "Л-10-1", DeviceType.DISCONNECTOR,
                DeviceState.OPEN, Set.of(ControlPlace.LOCAL), Set.of("qs-10-1"));
        grounding = new Grounding("gr:Ввод 1:ЗН-1:BUILT_IN", breaker.id(), "ЗН-1", GroundingType.BUILT_IN);
        model = new NetworkModel(
                "ps:ПС-10", "ПС-10 «Пилотная»", Set.of(BAY), Set.of(breaker, disconnector),
                Set.of(), Set.of(grounding), Set.of());
    }

    @Test
    void acceptsAndResolvesValidDraft() {
        String raw = draft(
                String.join(",",
                        op("op-1", "CHECK_ABSENT_VOLTAGE", "q1", null, "LOCAL", 0.95),
                        op("op-2", "GROUND", "Ввод 1", "ЗН-1", null, 0.9)),
                0.92,
                "");

        GuardrailResult result = guardrails.process(raw, model, Set.of(BlankRole.OPERATOR));

        assertThat(result.accepted()).isTrue();
        assertThat(result.requiresManualEdit()).isFalse();
        assertThat(result.issues()).isEmpty();
        assertThat(result.draft()).isNotNull();
        assertThat(result.draft().confidence()).isEqualTo(0.92);
        assertThat(result.draft().operations())
                .extracting(ResolvedOperation::id,
                        ResolvedOperation::targetDeviceId,
                        ResolvedOperation::groundingId)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("op-1", "dev:Ввод 1", null),
                        org.assertj.core.groups.Tuple.tuple("op-2", "dev:Ввод 1", grounding.id()));
    }

    @Test
    void acceptsMarkdownFencedJsonAndTwoArgOverload() {
        String raw = "```json\n" + draft(
                op("op-1", "CHECK_POSITION", "Вод 1", null, "REMOTE", 0.9), 0.9, "") + "\n```";

        GuardrailResult result = guardrails.process(raw, model);

        assertThat(result.accepted()).isTrue();
        assertThat(result.requiresManualEdit()).isFalse();
        assertThat(result.draft().operations().get(0).targetDeviceId()).isEqualTo("dev:Ввод 1");
    }

    @Test
    void rejectsInvalidSchemaAndJsonWithDetails() {
        List<String> invalidOutputs = List.of(
                "",
                "not json",
                "[]",
                draft(op("op-1", "CHECK_POSITION", "Ввод 1", null, null, 0.9), 0.9, "")
                        .replace("\"confidence\":0.9", "\"confidence\":0.9,\"extra\":1"),
                draft("", 0.9, ""),
                draft(op("op-1", "FLY", "Ввод 1", null, null, 0.9), 0.9, ""),
                "{\"operations\":[{\"id\":\"op-1\"}]}"
        );
        for (String raw : invalidOutputs) {
            GuardrailResult result = guardrails.process(raw, model);
            assertThat(result.accepted()).as(raw).isFalse();
            assertThat(result.requiresManualEdit()).isTrue();
            assertThat(result.draft()).isNull();
            assertThat(result.issues()).isNotEmpty();
            assertThat(result.issues()).allMatch(issue ->
                    issue.type() == GuardrailIssueType.SCHEMA_VIOLATION
                            && "GUARDRAIL_SCHEMA".equals(issue.ruleId())
                            && issue.severity() == RuleSeverity.ERROR
                            && issue.normativeRef() != null);
        }
    }

    @Test
    void rejectsNullAndBlankOutputAndInvalidArguments() {
        assertThat(guardrails.process(null, model).accepted()).isFalse();
        assertThat(guardrails.process("   ", model).accepted()).isFalse();
        assertThatThrownBy(() -> guardrails.process("{}", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> guardrails.process("{}", model, Set.of(), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DraftGuardrails(" "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DraftGuardrails("{}", null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsUnknownDeviceWithoutGuessing() {
        String raw = draft(op("op-1", "CHECK_POSITION", "Ввод 2", null, null, 0.9), 0.9, "");

        GuardrailResult result = guardrails.process(raw, model);

        assertThat(result.accepted()).isFalse();
        assertThat(result.draft()).isNull();
        assertThat(result.issues()).singleElement().satisfies(issue -> {
            assertThat(issue.type()).isEqualTo(GuardrailIssueType.UNKNOWN_DEVICE);
            assertThat(issue.operationId()).isEqualTo("op-1");
            assertThat(issue.deviceId()).isEqualTo("Ввод 2");
            assertThat(issue.ruleId()).isEqualTo("GUARDRAIL_UNKNOWN_DEVICE");
            assertThat(issue.message()).contains("Ввод 2");
            assertThat(issue.normativeRef()).isNotBlank();
            assertThat(issue.severity()).isEqualTo(RuleSeverity.ERROR);
        });
    }

    @Test
    void rejectsAmbiguousDevice() {
        Device first = new Device("dev:A", BAY.id(), "Аппарат А", DeviceType.BREAKER,
                DeviceState.CLOSED, Set.of(ControlPlace.LOCAL), Set.of("q1"));
        Device second = new Device("dev:B", BAY.id(), "Аппарат Б", DeviceType.BREAKER,
                DeviceState.CLOSED, Set.of(ControlPlace.LOCAL), Set.of("q1"));
        NetworkModel ambiguousModel = new NetworkModel("ps:test", "ПС-тест", Set.of(BAY),
                Set.of(first, second), Set.of(), Set.of(), Set.of());
        String raw = draft(op("op-1", "CHECK_POSITION", "Q1", null, null, 0.9), 0.9, "");

        GuardrailResult result = guardrails.process(raw, ambiguousModel);

        assertThat(result.accepted()).isFalse();
        assertThat(result.issues()).singleElement().satisfies(issue -> {
            assertThat(issue.type()).isEqualTo(GuardrailIssueType.AMBIGUOUS_DEVICE);
            assertThat(issue.message()).contains("dev:A", "dev:B");
        });
    }

    @Test
    void validatesGroundingForGroundOperations() {
        GuardrailResult missing = guardrails.process(
                draft(op("op-1", "GROUND", "Ввод 1", null, null, 0.9), 0.9, ""), model);
        assertThat(missing.issues()).extracting(GuardrailIssue::type)
                .contains(GuardrailIssueType.MISSING_GROUNDING, GuardrailIssueType.MISSING_REQUIRED_OPERATION);

        GuardrailResult unknown = guardrails.process(
                draft(op("op-1", "GROUND", "Ввод 1", "ЗН-999", null, 0.9), 0.9, ""), model);
        assertThat(unknown.issues()).extracting(GuardrailIssue::type)
                .contains(GuardrailIssueType.UNKNOWN_GROUNDING, GuardrailIssueType.MISSING_REQUIRED_OPERATION);

        Grounding second = new Grounding("gr:2", breaker.id(), "ЗН-1", GroundingType.PORTABLE);
        NetworkModel ambiguousGroundingModel = new NetworkModel("ps:ПС-10", "ПС-10 «Пилотная»",
                Set.of(BAY), Set.of(breaker), Set.of(), Set.of(grounding, second), Set.of());
        GuardrailResult ambiguous = guardrails.process(
                draft(op("op-1", "GROUND", "Ввод 1", "ЗН-1", null, 0.9), 0.9, ""), ambiguousGroundingModel);
        assertThat(ambiguous.issues()).extracting(GuardrailIssue::type)
                .contains(GuardrailIssueType.AMBIGUOUS_GROUNDING, GuardrailIssueType.MISSING_REQUIRED_OPERATION);

        GuardrailResult fuzzy = guardrails.process(draft(
                String.join(",",
                        op("op-1", "CHECK_ABSENT_VOLTAGE", "Ввод 1", null, null, 0.9),
                        op("op-2", "GROUND", "Ввод 1", "ЗН1", null, 0.9)),
                0.9, ""), model);
        assertThat(fuzzy.accepted()).isTrue();
        assertThat(fuzzy.draft().operations().get(1).groundingId()).isEqualTo(grounding.id());
    }

    @Test
    void checksControlPlaceAgainstDeviceAndRole() {
        String deviceViolation = draft(op("op-1", "CHECK_POSITION", "Л-10-1", null, "REMOTE", 0.9), 0.9, "");
        GuardrailResult deviceResult = guardrails.process(deviceViolation, model, Set.of(BlankRole.OPERATOR));
        assertThat(deviceResult.issues()).extracting(GuardrailIssue::type)
                .containsExactly(GuardrailIssueType.CONTROL_PLACE_NOT_ALLOWED_FOR_DEVICE);

        GuardrailPolicy dispatcherOnly = new GuardrailPolicy(
                0.6, Map.of(BlankRole.DISPATCHER, Set.of(ControlPlace.REMOTE)), List.of());
        String roleViolation = draft(op("op-1", "CHECK_POSITION", "Ввод 1", null, "LOCAL", 0.9), 0.9, "");
        GuardrailResult roleResult = guardrails.process(
                roleViolation, model, Set.of(BlankRole.DISPATCHER), dispatcherOnly);
        assertThat(roleResult.accepted()).isFalse();
        assertThat(roleResult.issues()).extracting(GuardrailIssue::type)
                .containsExactly(GuardrailIssueType.CONTROL_PLACE_NOT_ALLOWED_FOR_ROLE);

        GuardrailResult noRoles = guardrails.process(roleViolation, model, Set.of(), dispatcherOnly);
        assertThat(noRoles.issues()).extracting(GuardrailIssue::type)
                .containsExactly(GuardrailIssueType.CONTROL_PLACE_NOT_ALLOWED_FOR_ROLE);

        String remoteAllowed = draft(op("op-1", "CHECK_POSITION", "Ввод 1", null, "REMOTE", 0.9), 0.9, "");
        GuardrailResult allowed = guardrails.process(
                remoteAllowed, model, Set.of(BlankRole.DISPATCHER), dispatcherOnly);
        assertThat(allowed.accepted()).isTrue();
    }

    @Test
    void requiresConfiguredOperationsBeforeTargetOperation() {
        String groundOnly = draft(op("op-1", "GROUND", "Ввод 1", "ЗН-1", null, 0.9), 0.9, "");
        GuardrailResult missing = guardrails.process(groundOnly, model);
        assertThat(missing.accepted()).isFalse();
        assertThat(missing.issues()).singleElement().satisfies(issue -> {
            assertThat(issue.type()).isEqualTo(GuardrailIssueType.MISSING_REQUIRED_OPERATION);
            assertThat(issue.operationId()).isEqualTo("op-1");
            assertThat(issue.ruleId()).isEqualTo("GUARDRAIL-CHECK-ABSENT-VOLTAGE-BEFORE-GROUND");
            assertThat(issue.normativeRef()).contains("903н");
        });

        String checkOnOtherDevice = draft(String.join(",",
                op("op-1", "CHECK_ABSENT_VOLTAGE", "Л-10-1", null, null, 0.9),
                op("op-2", "GROUND", "Ввод 1", "ЗН-1", null, 0.9)), 0.9, "");
        GuardrailResult sameDevice = guardrails.process(checkOnOtherDevice, model);
        assertThat(sameDevice.accepted()).isFalse();
        assertThat(sameDevice.issues()).extracting(GuardrailIssue::type)
                .containsExactly(GuardrailIssueType.MISSING_REQUIRED_OPERATION);

        RequiredOperationRule anyScopeRule = new RequiredOperationRule(
                "R-ANY", "Проверить напряжение", OperationType.CHECK_ABSENT_VOLTAGE,
                OperationType.GROUND, RequiredOperationScope.ANY, "ПТЭЭП");
        GuardrailPolicy anyPolicy = new GuardrailPolicy(0.6, GuardrailPolicy.defaults().allowedControlPlacesByRole(),
                List.of(anyScopeRule));
        GuardrailResult anyScope = guardrails.process(checkOnOtherDevice, model, Set.of(BlankRole.OPERATOR), anyPolicy);
        assertThat(anyScope.accepted()).isTrue();

        RequiredOperationRule warningRule = new RequiredOperationRule(
                "R-WARN", "Проверить напряжение", OperationType.CHECK_ABSENT_VOLTAGE,
                OperationType.GROUND, RequiredOperationScope.SAME_DEVICE, RuleSeverity.WARNING, "ПТЭЭП");
        GuardrailPolicy warningPolicy = new GuardrailPolicy(0.6,
                GuardrailPolicy.defaults().allowedControlPlacesByRole(), List.of(warningRule));
        GuardrailResult warning = guardrails.process(groundOnly, model, Set.of(BlankRole.OPERATOR), warningPolicy);
        assertThat(warning.accepted()).isTrue();
        assertThat(warning.requiresManualEdit()).isTrue();
        assertThat(warning.issues()).singleElement().satisfies(issue ->
                assertThat(issue.severity()).isEqualTo(RuleSeverity.WARNING));
    }

    @Test
    void lowConfidenceAndAmbiguousEntitiesMarkManualEdit() {
        String raw = draft(
                op("op-1", "CHECK_POSITION", "Ввод 1", null, null, 0.4),
                0.5,
                "{\"text\":\"Ввод\",\"operationId\":\"op-1\",\"reason\":\"несколько совпадений\"}"
                        + ",{\"text\":\"Секция\",\"operationId\":null,\"reason\":\"неясно\"}");

        GuardrailResult result = guardrails.process(raw, model);

        assertThat(result.accepted()).isTrue();
        assertThat(result.requiresManualEdit()).isTrue();
        assertThat(result.draft()).isNotNull();
        assertThat(result.draft().operations()).hasSize(1);
        assertThat(result.ambiguousEntities()).hasSize(2);
        assertThat(result.issues()).extracting(GuardrailIssue::type)
                .containsExactly(
                        GuardrailIssueType.AMBIGUOUS_ENTITIES,
                        GuardrailIssueType.AMBIGUOUS_ENTITIES,
                        GuardrailIssueType.LOW_CONFIDENCE,
                        GuardrailIssueType.LOW_CONFIDENCE);
        assertThat(result.issues()).allMatch(issue -> issue.severity() == RuleSeverity.WARNING);
    }

    @Test
    void rejectsDuplicateOperationIds() {
        String raw = draft(String.join(",",
                op("op-1", "CHECK_POSITION", "Ввод 1", null, null, 0.9),
                op("op-1", "CHECK_LOCKOUT", "Ввод 1", null, null, 0.9)), 0.9, "");

        GuardrailResult result = guardrails.process(raw, model);

        assertThat(result.accepted()).isFalse();
        assertThat(result.issues()).extracting(GuardrailIssue::type)
                .containsExactly(GuardrailIssueType.DUPLICATE_OPERATION_ID);
    }

    @Test
    void validatesPolicyAndRecordInvariants() {
        assertThatThrownBy(() -> new GuardrailPolicy(1.5, Map.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GuardrailPolicy(Double.NaN, Map.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        java.util.Set<ControlPlace> nullPlace = new java.util.HashSet<>();
        nullPlace.add(null);
        assertThatThrownBy(() -> new GuardrailPolicy(0.5,
                Map.of(BlankRole.OPERATOR, nullPlace), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GuardrailPolicy(0.5, Map.of(),
                java.util.Collections.singletonList(null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RequiredOperationRule(" ", "d", OperationType.CHECK_POSITION,
                OperationType.GROUND, RequiredOperationScope.SAME_DEVICE, "ref"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RequiredOperationRule("r", "d", null,
                OperationType.GROUND, RequiredOperationScope.SAME_DEVICE, "ref"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GuardrailIssue(null, null, null, "m", "r", "ref"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GuardrailIssue(GuardrailIssueType.LOW_CONFIDENCE,
                null, null, " ", "r", "ref"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ResolvedOperation("op", null, "dev", null, null,
                null, null, "AI", null, 0.9))
                .isInstanceOf(IllegalArgumentException.class);
        GuardrailResult low = new GuardrailResult(true, false, 0.9, null, List.of(),
                List.of());
        assertThat(low.hasErrors()).isFalse();
        GuardrailPolicy empty = new GuardrailPolicy(0.5, null, null);
        assertThat(empty.allowedControlPlacesByRole()).isEmpty();
        assertThat(empty.requiredOperations()).isEmpty();
        assertThat(empty.allowsRole(Set.of(BlankRole.OPERATOR), null)).isTrue();
    }

    private static String loadSchema() {
        try (InputStream in = DraftGuardrailsTest.class
                .getResourceAsStream("/contract/switching-blank-draft.schema.json")) {
            if (in == null) {
                throw new IllegalStateException("Не найдена JSON-схема контракта в classpath");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String op(String id, String type, String target, String groundingId,
                             String controlPlace, double confidence) {
        return ("{\"id\":\"%s\",\"type\":\"%s\",\"targetDeviceId\":\"%s\",\"groundingId\":%s,"
                + "\"controlPlace\":%s,\"groupName\":\"Группа\",\"state\":null,\"source\":\"AI\","
                + "\"note\":null,\"confidence\":%s}")
                .formatted(id, type, target, quoteOrNull(groundingId), quoteOrNull(controlPlace),
                        Double.toString(confidence));
    }

    private static String draft(String operations, double confidence, String ambiguousEntities) {
        return "{\"operations\":[" + operations + "],\"confidence\":" + confidence
                + ",\"ambiguous_entities\":[" + ambiguousEntities + "]}";
    }

    private static String quoteOrNull(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }
}
