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
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Модульные тесты каркаса верификатора: по тесту на каждый тип замечания. */
class SwitchingVerifierTest {

    private static final Set<ControlPlace> LOCAL_REMOTE = Set.of(ControlPlace.LOCAL, ControlPlace.REMOTE);
    private static final Set<ControlPlace> LOCAL = Set.of(ControlPlace.LOCAL);

    private static final Bay BAY_1 = new Bay("bay-1", "Секция 1 шин 10 кВ", VoltageClass.KV_10);
    private static final Bay BAY_2 = new Bay("bay-2", "Секция 2 шин 10 кВ", VoltageClass.KV_10);

    private static final Device BREAKER = new Device(
            "dev-br", "bay-1", "Ввод 1", DeviceType.BREAKER, DeviceState.CLOSED, LOCAL_REMOTE);
    private static final Device DISCONNECTOR = new Device(
            "dev-ds", "bay-2", "Л-10-1", DeviceType.DISCONNECTOR, DeviceState.CLOSED, LOCAL_REMOTE);
    private static final Device DEAD_SWITCH = new Device(
            "dev-sw", "bay-2", "Л-10-2", DeviceType.DISCONNECTOR, DeviceState.OPEN, LOCAL);
    private static final Device PORTABLE = new Device(
            "dev-pg", "bay-2", "ПЗ-10-2", DeviceType.PORTABLE_GROUNDING, DeviceState.UNKNOWN, LOCAL);

    private static final Grounding BREAKER_GROUNDING =
            new Grounding("gr-br", "dev-br", "ЗН-1", GroundingType.BUILT_IN);
    private static final Grounding SWITCH_GROUNDING =
            new Grounding("gr-sw", "dev-sw", "ЗН-2", GroundingType.BUILT_IN);
    private static final Grounding PORTABLE_GROUNDING =
            new Grounding("gr-pg", "dev-pg", "Переносное заземление №1", GroundingType.PORTABLE);

    private static final Conductor SOURCE_CONDUCTOR =
            new Conductor("c-src", "Ввод 1", "dev-br", "bay-1", VoltageClass.KV_10);
    private static final Conductor LOAD_CONDUCTOR =
            new Conductor("c-load", "Л-10-1", "dev-ds", "bay-2", VoltageClass.KV_10);

    private final SwitchingVerifier verifier = new SwitchingVerifier();

    private static NetworkModel model(boolean breakerGroundingApplied) {
        return new NetworkModel(
                "ps-1", "ПС-10 «Пилотная»",
                Set.of(BAY_1, BAY_2),
                Set.of(BREAKER, DISCONNECTOR, DEAD_SWITCH, PORTABLE),
                Set.of(SOURCE_CONDUCTOR, LOAD_CONDUCTOR),
                Set.of(
                        breakerGroundingApplied ? BREAKER_GROUNDING.withApplied(true) : BREAKER_GROUNDING,
                        SWITCH_GROUNDING,
                        PORTABLE_GROUNDING),
                Set.of("c-src"),
                Set.of(new TopologyEdge("dev-ds", "c-src", "c-load")));
    }

    private static void assertIssue(VerificationIssue issue, VerificationIssueType expectedType,
                                    String expectedOperationId, String expectedDeviceId) {
        assertThat(issue.type()).isEqualTo(expectedType);
        assertThat(issue.operationId()).isEqualTo(expectedOperationId);
        assertThat(issue.deviceId()).isEqualTo(expectedDeviceId);
        assertThat(issue.message()).isNotBlank();
        assertThat(issue.ruleId()).isNotBlank();
        assertThat(issue.normativeRef()).isNotBlank();
    }

    @Test
    void energizedGroundingIsReportedAndSnapshotIsNotMutated() {
        NetworkModel snapshot = model(false);
        Operation operation = new Operation("op-1", OperationType.GROUND, "dev-br", "gr-br", ControlPlace.LOCAL);

        VerificationReport report = verifier.verify(snapshot, List.of(operation));

        assertThat(report.isValid()).isFalse();
        assertThat(report.issues()).hasSize(1);
        assertIssue(report.issues().getFirst(), VerificationIssueType.ENERGIZED_GROUNDING, "op-1", "dev-br");
        assertThat(report.issues().getFirst().message()).contains("под напряжением");
        assertThat(report.issuesOfType(VerificationIssueType.ENERGIZED_GROUNDING)).hasSize(1);
        assertThat(snapshot.groundingById("gr-br").orElseThrow().applied()).isFalse();
    }

    @Test
    void loadBreakIsReportedWhenDisconnectorOpensEnergizedCircuit() {
        Operation operation = new Operation("op-1", OperationType.DISCONNECT, "dev-ds", ControlPlace.REMOTE);

        VerificationReport report = verifier.verify(model(false), List.of(operation));

        assertThat(report.issues()).hasSize(1);
        assertIssue(report.issues().getFirst(), VerificationIssueType.LOAD_BREAK, "op-1", "dev-ds");
    }

    @Test
    void breakerMayOpenEnergizedCircuitWithoutLoadBreak() {
        Operation operation = new Operation("op-1", OperationType.DISCONNECT, "dev-br", ControlPlace.REMOTE);

        VerificationReport report = verifier.verify(model(false), List.of(operation));

        assertThat(report.isValid()).isTrue();
        assertThat(report.issues()).isEmpty();
    }

    @Test
    void unknownDeviceIsReported() {
        Operation operation = new Operation("op-1", OperationType.DISCONNECT, "dev-missing");

        VerificationReport report = verifier.verify(model(false), List.of(operation));

        assertThat(report.issues()).hasSize(1);
        assertIssue(report.issues().getFirst(), VerificationIssueType.UNKNOWN_DEVICE, "op-1", "dev-missing");
    }

    @Test
    void orphanGroundingIsReportedForForeignOrUnknownGrounding() {
        Operation foreign = new Operation("op-1", OperationType.GROUND, "dev-ds", "gr-pg", ControlPlace.LOCAL);
        Operation unknown = new Operation("op-2", OperationType.GROUND, "dev-ds", "gr-missing", ControlPlace.LOCAL);

        VerificationReport report = verifier.verify(model(false), List.of(foreign, unknown));

        assertThat(report.issues()).hasSize(2);
        assertIssue(report.issues().get(0), VerificationIssueType.ORPHAN_GROUNDING, "op-1", "dev-ds");
        assertIssue(report.issues().get(1), VerificationIssueType.ORPHAN_GROUNDING, "op-2", "dev-ds");
        assertThat(report.issuesOfType(VerificationIssueType.ENERGIZED_GROUNDING)).isEmpty();
    }

    @Test
    void orderViolationIsReportedWhenConnectingGroundedDevice() {
        Operation ground = new Operation("op-1", OperationType.GROUND, "dev-sw", "gr-sw", ControlPlace.LOCAL);
        Operation connect = new Operation("op-2", OperationType.CONNECT, "dev-sw", ControlPlace.LOCAL);

        VerificationReport report = verifier.verify(model(false), List.of(ground, connect));

        assertThat(report.issues()).hasSize(1);
        assertIssue(report.issues().getFirst(), VerificationIssueType.ORDER_VIOLATION, "op-2", "dev-sw");
        assertThat(report.issues().getFirst().message()).contains("заземлением");
    }

    @Test
    void orderViolationIsReportedForRepeatedStateChangesAndGrounding() {
        Operation connectClosed = new Operation("op-1", OperationType.CONNECT, "dev-br", ControlPlace.REMOTE);
        Operation ungroundNotApplied = new Operation("op-2", OperationType.UNGROUND, "dev-sw", "gr-sw", ControlPlace.LOCAL);
        Operation ground = new Operation("op-3", OperationType.GROUND, "dev-sw", "gr-sw", ControlPlace.LOCAL);
        Operation groundAgain = new Operation("op-4", OperationType.GROUND, "dev-sw", "gr-sw", ControlPlace.LOCAL);

        VerificationReport report = verifier.verify(
                model(false), List.of(connectClosed, ungroundNotApplied, ground, groundAgain));

        assertThat(report.issues()).hasSize(3);
        assertThat(report.issues()).allMatch(issue -> issue.type() == VerificationIssueType.ORDER_VIOLATION);
        assertThat(report.issues()).extracting(VerificationIssue::operationId)
                .containsExactly("op-1", "op-2", "op-4");
    }

    @Test
    void orderViolationIsReportedWhenUngroundingEnergizedDevice() {
        Operation unground = new Operation("op-1", OperationType.UNGROUND, "dev-br", "gr-br", ControlPlace.LOCAL);

        VerificationReport report = verifier.verify(model(true), List.of(unground));

        assertThat(report.issues()).hasSize(1);
        assertIssue(report.issues().getFirst(), VerificationIssueType.ORDER_VIOLATION, "op-1", "dev-br");
    }

    @Test
    void validSequenceProducesEmptyReportAndDoesNotMutateSnapshot() {
        NetworkModel snapshot = model(false);
        List<Operation> sequence = List.of(
                new Operation("op-1", OperationType.DISCONNECT, "dev-br", ControlPlace.REMOTE),
                new Operation("op-2", OperationType.GROUND, "dev-sw", "gr-sw", ControlPlace.LOCAL),
                new Operation("op-3", OperationType.CHECK_ABSENT_VOLTAGE, "dev-sw"),
                new Operation("op-4", OperationType.UNGROUND, "dev-sw", "gr-sw", ControlPlace.LOCAL));

        VerificationReport report = verifier.verify(snapshot, sequence);

        assertThat(report.isValid()).isTrue();
        assertThat(report.issues()).isEmpty();
        assertThat(snapshot.deviceById("dev-br").orElseThrow().state()).isEqualTo(DeviceState.CLOSED);
        assertThat(snapshot.groundingById("gr-sw").orElseThrow().applied()).isFalse();
    }

    @Test
    void issuesAccumulateAcrossSequenceAndSimulationContinues() {
        List<Operation> sequence = List.of(
                new Operation("op-1", OperationType.DISCONNECT, "dev-missing"),
                new Operation("op-2", OperationType.DISCONNECT, "dev-ds", ControlPlace.REMOTE),
                new Operation("op-3", OperationType.DISCONNECT, "dev-ds", ControlPlace.REMOTE));

        VerificationReport report = verifier.verify(model(false), sequence);

        assertThat(report.issues()).extracting(VerificationIssue::type)
                .containsExactly(
                        VerificationIssueType.UNKNOWN_DEVICE,
                        VerificationIssueType.LOAD_BREAK,
                        VerificationIssueType.ORDER_VIOLATION);
    }

    @Test
    void nullArgumentsAreRejected() {
        NetworkModel model = model(false);

        assertThatThrownBy(() -> verifier.verify(null, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> verifier.verify(model, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> verifier.verify(model, java.util.Arrays.asList((Operation) null)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
