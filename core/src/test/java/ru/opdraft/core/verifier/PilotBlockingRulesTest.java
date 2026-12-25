package ru.opdraft.core.verifier;

import org.junit.jupiter.api.Test;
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

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Тесты движка правил блокировки: по тесту на каждое правило пилотной ПС. */
class PilotBlockingRulesTest {

    private static final Set<ControlPlace> LOCAL_REMOTE = Set.of(ControlPlace.LOCAL, ControlPlace.REMOTE);
    private static final Set<ControlPlace> LOCAL = Set.of(ControlPlace.LOCAL);

    private static final Bay BAY_1 = new Bay("bay-1", "Секция 1 шин 10 кВ", VoltageClass.KV_10);
    private static final Bay BAY_2 = new Bay("bay-2", "Секция 2 шин 10 кВ", VoltageClass.KV_10);

    private static final Device BREAKER = new Device(
            "dev-br", "bay-1", "Ввод 1", DeviceType.BREAKER, DeviceState.CLOSED, LOCAL_REMOTE);
    private static final Device DISCONNECTOR = new Device(
            "dev-ds", "bay-2", "Л-10-1", DeviceType.DISCONNECTOR, DeviceState.CLOSED, LOCAL_REMOTE);
    private static final Device GROUNDING_SWITCH = new Device(
            "dev-gs", "bay-2", "ЗН-10-1", DeviceType.GROUNDING_SWITCH, DeviceState.OPEN, LOCAL);
    private static final Device DEAD_SWITCH = new Device(
            "dev-sw", "bay-2", "Л-10-2", DeviceType.DISCONNECTOR, DeviceState.OPEN, LOCAL);
    private static final Device UNKNOWN_SWITCH = new Device(
            "dev-unk", "bay-2", "Л-10-3", DeviceType.BREAKER, DeviceState.UNKNOWN, LOCAL);

    private static final Grounding BREAKER_GROUNDING =
            new Grounding("gr-br", "dev-br", "ЗН-1", GroundingType.BUILT_IN);
    private static final Grounding SWITCH_GROUNDING =
            new Grounding("gr-sw", "dev-sw", "ЗН-2", GroundingType.BUILT_IN);

    private static final Conductor SOURCE_CONDUCTOR =
            new Conductor("c-src", "Ввод 1", "dev-br", "bay-1", VoltageClass.KV_10);
    private static final Conductor SWITCH_CONDUCTOR =
            new Conductor("c-gs", "Шина ЗН", "dev-ds", "dev-gs", VoltageClass.KV_10);
    private static final Conductor LOAD_CONDUCTOR =
            new Conductor("c-load", "Л-10-1", "dev-ds", "bay-2", VoltageClass.KV_10);

    private final SwitchingVerifier verifier = new SwitchingVerifier();

    private static NetworkModel model(boolean breakerGroundingApplied, boolean switchGroundingApplied) {
        return new NetworkModel(
                "ps-1", "ПС-10 «Пилотная»",
                Set.of(BAY_1, BAY_2),
                Set.of(BREAKER, DISCONNECTOR, GROUNDING_SWITCH, DEAD_SWITCH, UNKNOWN_SWITCH),
                Set.of(SOURCE_CONDUCTOR, SWITCH_CONDUCTOR, LOAD_CONDUCTOR),
                Set.of(
                        breakerGroundingApplied ? BREAKER_GROUNDING.withApplied(true) : BREAKER_GROUNDING,
                        switchGroundingApplied ? SWITCH_GROUNDING.withApplied(true) : SWITCH_GROUNDING),
                Set.of("c-src"),
                Set.of(
                        new TopologyEdge("dev-br", "c-src", "c-gs"),
                        new TopologyEdge("dev-ds", "c-gs", "c-load")));
    }

    private static NetworkModel model() {
        return model(false, false);
    }

    private static RulePredicate factEquals(String fact, Object value) {
        return new RulePredicate.Equals(fact, Map.of(), value);
    }

    private static RulePredicate all(RulePredicate... conditions) {
        return new RulePredicate.All(List.of(conditions));
    }

    private static BlockingRule forbid(String code, Set<OperationType> types, RulePredicate condition) {
        return new BlockingRule(code, "Описание " + code, RuleSeverity.ERROR, "Норматив " + code,
                BlockingRuleMode.FORBID, types, condition);
    }

    private static BlockingRule pilotRule1() {
        return forbid("PILOT-BR-001", Set.of(OperationType.CONNECT), all(
                factEquals("target.type", "GROUNDING_SWITCH"),
                factEquals("target.energized", true)));
    }

    private static BlockingRule pilotRule2() {
        return forbid("PILOT-BR-002", Set.of(OperationType.DISCONNECT), all(
                factEquals("target.type", "DISCONNECTOR"),
                factEquals("target.energized", true)));
    }

    private static BlockingRule pilotRule3() {
        return forbid("PILOT-BR-003", Set.of(OperationType.CONNECT),
                factEquals("target.hasAppliedGrounding", true));
    }

    private static BlockingRule pilotRule4() {
        return forbid("PILOT-BR-004", Set.of(OperationType.UNGROUND),
                factEquals("target.energized", true));
    }

    private static BlockingRule pilotRule5() {
        return forbid("PILOT-BR-005", Set.of(OperationType.CONNECT, OperationType.DISCONNECT),
                factEquals("target.state", "UNKNOWN"));
    }

    private static BlockingRule pilotPrerequisiteRule() {
        RulePredicate priorCheck = new RulePredicate.Equals(
                "priorOperationExists",
                Map.of("operationTypes", List.of("CHECK_ABSENT_VOLTAGE"), "sameTarget", true),
                true);
        return new BlockingRule(
                "PILOT-PR-001",
                "Перед наложением заземления необходимо проверить отсутствие напряжения",
                RuleSeverity.ERROR,
                "ПОТЭЭ, п. 6.2",
                BlockingRuleMode.REQUIRE,
                Set.of(OperationType.GROUND),
                priorCheck);
    }

    private VerificationIssue singleIssueWithRule(VerificationReport report, String ruleCode) {
        return report.issues().stream()
                .filter(issue -> issue.ruleId().equals(ruleCode))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Нет замечания правила " + ruleCode));
    }

    @Test
    void pilotRule1ForbidsEnergizingGroundingSwitchUnderVoltage() {
        Operation connect = new Operation("op-1", OperationType.CONNECT, "dev-gs", ControlPlace.LOCAL);

        VerificationReport report = verifier.verify(model(), List.of(connect), List.of(pilotRule1()));

        VerificationIssue issue = singleIssueWithRule(report, "PILOT-BR-001");
        assertThat(issue.type()).isEqualTo(VerificationIssueType.BLOCKING_RULE_VIOLATION);
        assertThat(issue.operationId()).isEqualTo("op-1");
        assertThat(issue.deviceId()).isEqualTo("dev-gs");
        assertThat(issue.severity()).isEqualTo(RuleSeverity.ERROR);
        assertThat(issue.normativeRef()).isEqualTo("Норматив PILOT-BR-001");
    }

    @Test
    void pilotRule2ForbidsDisconnectingDisconnectorUnderLoad() {
        Operation disconnect = new Operation("op-1", OperationType.DISCONNECT, "dev-ds", ControlPlace.REMOTE);

        VerificationReport report = verifier.verify(model(), List.of(disconnect), List.of(pilotRule2()));

        VerificationIssue issue = singleIssueWithRule(report, "PILOT-BR-002");
        assertThat(issue.type()).isEqualTo(VerificationIssueType.BLOCKING_RULE_VIOLATION);
        assertThat(report.issuesOfType(VerificationIssueType.LOAD_BREAK)).hasSize(1);
    }

    @Test
    void pilotRule3ForbidsConnectingDeviceWithAppliedGrounding() {
        Operation connect = new Operation("op-1", OperationType.CONNECT, "dev-sw", ControlPlace.LOCAL);

        VerificationReport report = verifier.verify(
                model(false, true), List.of(connect), List.of(pilotRule3()));

        VerificationIssue issue = singleIssueWithRule(report, "PILOT-BR-003");
        assertThat(issue.type()).isEqualTo(VerificationIssueType.BLOCKING_RULE_VIOLATION);
        assertThat(issue.deviceId()).isEqualTo("dev-sw");
    }

    @Test
    void pilotRule4ForbidsUngroundingEnergizedDevice() {
        Operation unground = new Operation("op-1", OperationType.UNGROUND, "dev-br", "gr-br", ControlPlace.LOCAL);

        VerificationReport report = verifier.verify(
                model(true, false), List.of(unground), List.of(pilotRule4()));

        VerificationIssue issue = singleIssueWithRule(report, "PILOT-BR-004");
        assertThat(issue.type()).isEqualTo(VerificationIssueType.BLOCKING_RULE_VIOLATION);
        assertThat(issue.deviceId()).isEqualTo("dev-br");
    }

    @Test
    void pilotRule5ForbidsSwitchingDeviceWithUnknownState() {
        Operation connect = new Operation("op-1", OperationType.CONNECT, "dev-unk", ControlPlace.LOCAL);

        VerificationReport report = verifier.verify(model(), List.of(connect), List.of(pilotRule5()));

        VerificationIssue issue = singleIssueWithRule(report, "PILOT-BR-005");
        assertThat(issue.type()).isEqualTo(VerificationIssueType.BLOCKING_RULE_VIOLATION);
        assertThat(issue.deviceId()).isEqualTo("dev-unk");
    }

    @Test
    void pilotPrerequisiteRuleRequiresPriorAbsentVoltageCheckOnSameDevice() {
        BlockingRule rule = pilotPrerequisiteRule();
        Operation ground = new Operation("op-ground", OperationType.GROUND, "dev-sw", "gr-sw", ControlPlace.LOCAL);

        VerificationReport missing = verifier.verify(model(), List.of(ground), List.of(rule));
        assertThat(missing.issues()).hasSize(1);
        VerificationIssue issue = missing.issues().getFirst();
        assertThat(issue.type()).isEqualTo(VerificationIssueType.MISSED_PREREQUISITE);
        assertThat(issue.ruleId()).isEqualTo("PILOT-PR-001");
        assertThat(issue.operationId()).isEqualTo("op-ground");

        Operation check = new Operation("op-check", OperationType.CHECK_ABSENT_VOLTAGE, "dev-sw", ControlPlace.LOCAL);
        VerificationReport fulfilled = verifier.verify(model(), List.of(check, ground), List.of(rule));
        assertThat(fulfilled.isValid()).isTrue();
    }

    @Test
    void predicateSupportsAllAnyNotAndInAndTransfersWarningSeverity() {
        RulePredicate condition = all(
                new RulePredicate.Any(List.of(
                        new RulePredicate.In("target.type", Map.of(), List.of("BREAKER")),
                        factEquals("target.state", "CLOSED"))),
                new RulePredicate.Not(factEquals("target.state", "OPEN")));
        BlockingRule warningRule = new BlockingRule(
                "TEST-WARN-001", "Предупреждающее правило", RuleSeverity.WARNING,
                "Ссылка", BlockingRuleMode.FORBID, Set.of(OperationType.DISCONNECT), condition);
        Operation disconnect = new Operation("op-1", OperationType.DISCONNECT, "dev-ds", ControlPlace.REMOTE);

        VerificationReport report = verifier.verify(model(), List.of(disconnect), List.of(warningRule));

        VerificationIssue issue = singleIssueWithRule(report, "TEST-WARN-001");
        assertThat(issue.type()).isEqualTo(VerificationIssueType.BLOCKING_RULE_VIOLATION);
        assertThat(issue.severity()).isEqualTo(RuleSeverity.WARNING);
    }

    @Test
    void ruleDoesNotApplyToOtherOperationTypesOrUnknownDevices() {
        BlockingRule rule = pilotRule2();
        Operation connect = new Operation("op-1", OperationType.CONNECT, "dev-sw", ControlPlace.LOCAL);
        Operation unknown = new Operation("op-2", OperationType.DISCONNECT, "dev-missing");
        Operation unknownState = new Operation("op-3", OperationType.DISCONNECT, "dev-unk");

        VerificationReport report = verifier.verify(model(), List.of(connect, unknown), List.of(rule));
        assertThat(report.issuesOfType(VerificationIssueType.BLOCKING_RULE_VIOLATION)).isEmpty();
        assertThat(report.issuesOfType(VerificationIssueType.UNKNOWN_DEVICE)).hasSize(1);

        // UNKNOWN-состояние проверяется только правилом 5, а не правилом 2.
        VerificationReport unknownStateReport = verifier.verify(
                model(), List.of(unknownState), List.of(rule, pilotRule5()));
        assertThat(unknownStateReport.issues()).extracting(VerificationIssue::ruleId)
                .containsExactly("PILOT-BR-005");
    }
}
