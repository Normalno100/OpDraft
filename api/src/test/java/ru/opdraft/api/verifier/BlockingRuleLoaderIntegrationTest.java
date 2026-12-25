package ru.opdraft.api.verifier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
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
import ru.opdraft.core.verifier.BlockingRule;
import ru.opdraft.core.verifier.SwitchingVerifier;
import ru.opdraft.core.verifier.VerificationIssue;
import ru.opdraft.core.verifier.VerificationIssueType;
import ru.opdraft.core.verifier.VerificationReport;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Проверка загрузки сидов blocking_rules и применения каждого правила к модели сети. */
@SpringBootTest
@Testcontainers
class BlockingRuleLoaderIntegrationTest {

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private BlockingRuleLoader loader;

    private final SwitchingVerifier verifier = new SwitchingVerifier();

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

    private static VerificationIssue issueWithRule(VerificationReport report,
                                                   VerificationIssueType type, String ruleId) {
        return report.issues().stream()
                .filter(issue -> issue.type() == type && issue.ruleId().equals(ruleId))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Нет замечания " + type + " правила " + ruleId));
    }

    @Test
    void loadsPilotBlockingRulesFromDatabase() {
        List<BlockingRule> rules = loader.loadActiveRules();

        assertThat(rules).hasSizeGreaterThanOrEqualTo(5);
        assertThat(rules).extracting(BlockingRule::ruleId)
                .contains("PILOT-BR-001", "PILOT-BR-002", "PILOT-BR-003",
                        "PILOT-BR-004", "PILOT-BR-005", "PILOT-PR-001");
        assertThat(rules).allSatisfy(rule -> {
            assertThat(rule.description()).isNotBlank();
            assertThat(rule.normativeRef()).isNotBlank();
            assertThat(rule.severity()).isNotNull();
            assertThat(rule.condition()).isNotNull();
        });
    }

    @Test
    void pilotRule1ForbidsEnergizingGroundingSwitchUnderVoltage() {
        Operation connect = new Operation("op-1", OperationType.CONNECT, "dev-gs", ControlPlace.LOCAL);

        VerificationReport report = verifier.verify(
                model(), List.of(connect), loader.loadActiveRules());

        issueWithRule(report, VerificationIssueType.BLOCKING_RULE_VIOLATION, "PILOT-BR-001");
    }

    @Test
    void pilotRule2ForbidsDisconnectingDisconnectorUnderLoad() {
        Operation disconnect = new Operation("op-1", OperationType.DISCONNECT, "dev-ds", ControlPlace.REMOTE);

        VerificationReport report = verifier.verify(
                model(), List.of(disconnect), loader.loadActiveRules());

        issueWithRule(report, VerificationIssueType.BLOCKING_RULE_VIOLATION, "PILOT-BR-002");
    }

    @Test
    void pilotRule3ForbidsConnectingDeviceWithAppliedGrounding() {
        Operation connect = new Operation("op-1", OperationType.CONNECT, "dev-sw", ControlPlace.LOCAL);

        VerificationReport report = verifier.verify(
                model(false, true), List.of(connect), loader.loadActiveRules());

        issueWithRule(report, VerificationIssueType.BLOCKING_RULE_VIOLATION, "PILOT-BR-003");
    }

    @Test
    void pilotRule4ForbidsUngroundingEnergizedDevice() {
        Operation unground = new Operation("op-1", OperationType.UNGROUND, "dev-br", "gr-br", ControlPlace.LOCAL);

        VerificationReport report = verifier.verify(
                model(true, false), List.of(unground), loader.loadActiveRules());

        issueWithRule(report, VerificationIssueType.BLOCKING_RULE_VIOLATION, "PILOT-BR-004");
    }

    @Test
    void pilotRule5ForbidsSwitchingDeviceWithUnknownState() {
        Operation connect = new Operation("op-1", OperationType.CONNECT, "dev-unk", ControlPlace.LOCAL);

        VerificationReport report = verifier.verify(
                model(), List.of(connect), loader.loadActiveRules());

        issueWithRule(report, VerificationIssueType.BLOCKING_RULE_VIOLATION, "PILOT-BR-005");
    }

    @Test
    void pilotPrerequisiteRuleRequiresAbsentVoltageCheckBeforeGrounding() {
        Operation ground = new Operation("op-ground", OperationType.GROUND, "dev-sw", "gr-sw", ControlPlace.LOCAL);

        VerificationReport missing = verifier.verify(
                model(), List.of(ground), loader.loadActiveRules());
        issueWithRule(missing, VerificationIssueType.MISSED_PREREQUISITE, "PILOT-PR-001");

        Operation check = new Operation("op-check", OperationType.CHECK_ABSENT_VOLTAGE, "dev-sw", ControlPlace.LOCAL);
        VerificationReport fulfilled = verifier.verify(
                model(), List.of(check, ground), loader.loadActiveRules());
        assertThat(fulfilled.isValid()).isTrue();
    }
}
