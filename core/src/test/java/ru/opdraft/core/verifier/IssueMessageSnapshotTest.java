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

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Снапшот-тесты человекочитаемых сообщений замечаний.
 *
 * <p>Для каждого эталонного случая точный текст сообщения сверяется с файлом
 * {@code core/src/test/resources/verifier-message-snapshots/<case>.txt}.
 */
class IssueMessageSnapshotTest {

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

    private static BlockingRule breakerDisconnectRule() {
        RulePredicate condition = new RulePredicate.All(List.of(
                new RulePredicate.Equals("target.type", Map.of(), "BREAKER"),
                new RulePredicate.Equals("target.state", Map.of(), "CLOSED")));
        return new BlockingRule(
                "TEST-BR-001",
                "Отключение выключателя требует подтверждения диспетчера",
                RuleSeverity.ERROR,
                "Инструкция по переключениям, п. 4.2",
                BlockingRuleMode.FORBID,
                Set.of(OperationType.DISCONNECT),
                condition);
    }

    private static BlockingRule absentVoltageCheckRule() {
        RulePredicate condition = new RulePredicate.Equals(
                "priorOperationExists",
                Map.of("operationTypes", List.of("CHECK_ABSENT_VOLTAGE"), "sameTarget", true),
                true);
        return new BlockingRule(
                "TEST-PR-001",
                "Перед наложением заземления необходимо проверить отсутствие напряжения",
                RuleSeverity.ERROR,
                "ПОТЭЭ, приказ Минтруда России № 903н, п. 6.2",
                BlockingRuleMode.REQUIRE,
                Set.of(OperationType.GROUND),
                condition);
    }

    private void assertMessagesSnapshot(String caseName, VerificationReport report) {
        assertThat(report.issues()).as("Замечания в случае " + caseName).isNotEmpty();
        for (VerificationIssue issue : report.issues()) {
            assertThat(issue.message())
                    .as("Сообщение должно содержать действие для исправления")
                    .contains("Что исправить:");
            assertThat(issue.message())
                    .as("Сообщение должно содержать номер операции")
                    .contains(issue.operationId());
            assertThat(issue.message())
                    .as("Сообщение должно содержать normativeRef")
                    .contains(issue.normativeRef());
        }

        String actual = report.issues().stream()
                .map(VerificationIssue::message)
                .reduce((left, right) -> left + "\n" + right)
                .orElseThrow();
        String expected = loadSnapshot(caseName).stripTrailing();
        assertThat(actual)
                .as("Снапшот сообщений для случая " + caseName)
                .isEqualTo(expected);
    }

    private static String loadSnapshot(String caseName) {
        String path = "/verifier-message-snapshots/" + caseName + ".txt";
        try (InputStream stream = IssueMessageSnapshotTest.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new AssertionError("Не найден снапшот сообщений: " + path);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void energizedGroundingMessageSnapshot() {
        Operation operation = new Operation(
                "op-1", OperationType.GROUND, "dev-br", "gr-br", ControlPlace.LOCAL);

        assertMessagesSnapshot("energized-grounding",
                verifier.verify(model(false), List.of(operation)));
    }

    @Test
    void loadBreakMessageSnapshot() {
        Operation operation = new Operation(
                "op-1", OperationType.DISCONNECT, "dev-ds", ControlPlace.REMOTE);

        assertMessagesSnapshot("load-break",
                verifier.verify(model(false), List.of(operation)));
    }

    @Test
    void unknownDeviceMessageSnapshot() {
        Operation operation = new Operation("op-1", OperationType.DISCONNECT, "dev-missing");

        assertMessagesSnapshot("unknown-device",
                verifier.verify(model(false), List.of(operation)));
    }

    @Test
    void unknownGroundingMessageSnapshot() {
        Operation operation = new Operation(
                "op-1", OperationType.GROUND, "dev-ds", "gr-missing", ControlPlace.LOCAL);

        assertMessagesSnapshot("orphan-grounding-unknown",
                verifier.verify(model(false), List.of(operation)));
    }

    @Test
    void foreignGroundingMessageSnapshot() {
        Operation operation = new Operation(
                "op-1", OperationType.GROUND, "dev-ds", "gr-pg", ControlPlace.LOCAL);

        assertMessagesSnapshot("orphan-grounding-foreign",
                verifier.verify(model(false), List.of(operation)));
    }

    @Test
    void unavailableControlPlaceMessageSnapshot() {
        Operation operation = new Operation(
                "op-1", OperationType.CHECK_POSITION, "dev-sw", ControlPlace.REMOTE);

        assertMessagesSnapshot("order-control-place",
                verifier.verify(model(false), List.of(operation)));
    }

    @Test
    void nonSwitchingDeviceMessageSnapshot() {
        Operation operation = new Operation(
                "op-1", OperationType.CONNECT, "dev-pg", ControlPlace.LOCAL);

        assertMessagesSnapshot("order-not-switching",
                verifier.verify(model(false), List.of(operation)));
    }

    @Test
    void alreadyClosedMessageSnapshot() {
        Operation operation = new Operation(
                "op-1", OperationType.CONNECT, "dev-br", ControlPlace.REMOTE);

        assertMessagesSnapshot("order-already-closed",
                verifier.verify(model(false), List.of(operation)));
    }

    @Test
    void alreadyOpenMessageSnapshot() {
        Operation operation = new Operation(
                "op-1", OperationType.DISCONNECT, "dev-sw", ControlPlace.LOCAL);

        assertMessagesSnapshot("order-already-open",
                verifier.verify(model(false), List.of(operation)));
    }

    @Test
    void connectGroundedDeviceMessageSnapshot() {
        List<Operation> sequence = List.of(
                new Operation("op-1", OperationType.GROUND, "dev-sw", "gr-sw", ControlPlace.LOCAL),
                new Operation("op-2", OperationType.CONNECT, "dev-sw", ControlPlace.LOCAL));

        assertMessagesSnapshot("order-connect-grounded",
                verifier.verify(model(false), sequence));
    }

    @Test
    void groundAlreadyAppliedMessageSnapshot() {
        List<Operation> sequence = List.of(
                new Operation("op-1", OperationType.GROUND, "dev-sw", "gr-sw", ControlPlace.LOCAL),
                new Operation("op-2", OperationType.GROUND, "dev-sw", "gr-sw", ControlPlace.LOCAL));

        assertMessagesSnapshot("order-ground-already-applied",
                verifier.verify(model(false), sequence));
    }

    @Test
    void ungroundNotAppliedMessageSnapshot() {
        Operation operation = new Operation(
                "op-1", OperationType.UNGROUND, "dev-sw", "gr-sw", ControlPlace.LOCAL);

        assertMessagesSnapshot("order-unground-not-applied",
                verifier.verify(model(false), List.of(operation)));
    }

    @Test
    void ungroundEnergizedDeviceMessageSnapshot() {
        Operation operation = new Operation(
                "op-1", OperationType.UNGROUND, "dev-br", "gr-br", ControlPlace.LOCAL);

        assertMessagesSnapshot("order-unground-energized",
                verifier.verify(model(true), List.of(operation)));
    }

    @Test
    void blockingRuleViolationMessageSnapshot() {
        Operation operation = new Operation(
                "op-1", OperationType.DISCONNECT, "dev-br", ControlPlace.REMOTE);

        assertMessagesSnapshot("blocking-rule-violation",
                verifier.verify(model(false), List.of(operation), List.of(breakerDisconnectRule())));
    }

    @Test
    void missedPrerequisiteMessageSnapshot() {
        Operation operation = new Operation(
                "op-1", OperationType.GROUND, "dev-sw", "gr-sw", ControlPlace.LOCAL);

        assertMessagesSnapshot("missed-prerequisite",
                verifier.verify(model(false), List.of(operation), List.of(absentVoltageCheckRule())));
    }

    @Test
    void templateRendererRejectsMissingPlaceholderValue() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("device", "Ввод 1");
        values.put("operation", "op-1");

        assertThatThrownBy(() -> IssueMessageTemplates.render(
                "Операция {operation} на аппарате «{device}». Норматив: {normativeRef}.",
                values))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("normativeRef");
    }
}
