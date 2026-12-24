package ru.opdraft.core.model;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NetworkModelApplyTest {

    private static final Bay BAY_1 = new Bay("bay-1", "Секция 1 шин 10 кВ", VoltageClass.KV_10);
    private static final Bay BAY_2 = new Bay("bay-2", "Секция 2 шин 10 кВ", VoltageClass.KV_10);
    private static final Device INCOMING = new Device(
            "dev-1", "bay-1", "Ввод 1", DeviceType.BREAKER, DeviceState.CLOSED,
            Set.of(ControlPlace.LOCAL, ControlPlace.REMOTE), Set.of("Q1"));
    private static final Device LINE = new Device(
            "dev-2", "bay-2", "Л-10-1", DeviceType.DISCONNECTOR, DeviceState.OPEN,
            Set.of(ControlPlace.LOCAL));
    private static final Device PORTABLE = new Device(
            "dev-3", "bay-2", "ПЗ-10-2", DeviceType.PORTABLE_GROUNDING, DeviceState.UNKNOWN,
            Set.of(ControlPlace.LOCAL));
    private static final Grounding BUILT_IN_GROUNDING =
            new Grounding("gr-1", "dev-1", "ЗН-1", GroundingType.BUILT_IN);
    private static final Grounding PORTABLE_GROUNDING =
            new Grounding("gr-2", "dev-3", "Переносное заземление №1", GroundingType.PORTABLE);
    private static final Conductor CONDUCTOR =
            new Conductor("cond-1", "Связь секций", "dev-1", "dev-2", VoltageClass.KV_10);

    private static NetworkModel model() {
        return new NetworkModel(
                "ps-1", "ПС-10 «Пилотная»",
                Set.of(BAY_1, BAY_2),
                Set.of(INCOMING, LINE, PORTABLE),
                Set.of(CONDUCTOR),
                Set.of(BUILT_IN_GROUNDING, PORTABLE_GROUNDING),
                Set.of("bay-1"));
    }

    @Test
    void modelRejectsNullAndBlankConstructorArguments() {
        assertThatThrownBy(() -> new NetworkModel(null, "ПС-1", Set.of(), Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new NetworkModel("ps-1", " ", Set.of(), Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new NetworkModel("ps-1", "ПС-1", null, Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new NetworkModel("ps-1", "ПС-1", Set.of(), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new NetworkModel("ps-1", "ПС-1", Set.of(BAY_1), Set.of(INCOMING),
                null, Set.of(), Set.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new NetworkModel("ps-1", "ПС-1", Set.of(BAY_1), Set.of(INCOMING),
                Set.of(), null, Set.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new NetworkModel("ps-1", "ПС-1", Set.of(BAY_1), Set.of(INCOMING),
                Set.of(), Set.of(), null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void modelRejectsDuplicateIds() {
        assertThatThrownBy(() -> new NetworkModel("ps-1", "ПС-1",
                Set.of(BAY_1, new Bay("bay-1", "Дубль", VoltageClass.KV_10)), Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new NetworkModel("ps-1", "ПС-1", Set.of(BAY_1),
                Set.of(INCOMING, new Device("dev-1", "bay-1", "Дубль", DeviceType.BREAKER,
                        DeviceState.OPEN, Set.of()))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new NetworkModel("ps-1", "ПС-1", Set.of(BAY_1), Set.of(INCOMING),
                Set.of(CONDUCTOR, new Conductor("cond-1", "Дубль", "dev-1", "bay-1", VoltageClass.KV_10)),
                Set.of(), Set.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new NetworkModel("ps-1", "ПС-1", Set.of(BAY_1), Set.of(INCOMING),
                Set.of(), Set.of(BUILT_IN_GROUNDING,
                        new Grounding("gr-1", "dev-1", "Дубль", GroundingType.PORTABLE)), Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void modelEnforcesReferentialIntegrity() {
        Device orphanDevice = new Device("dev-x", "bay-x", "Орфан", DeviceType.BREAKER,
                DeviceState.OPEN, Set.of());
        assertThatThrownBy(() -> new NetworkModel("ps-1", "ПС-1", Set.of(BAY_1), Set.of(orphanDevice)))
                .isInstanceOf(IllegalArgumentException.class);

        Grounding orphanGrounding = new Grounding("gr-x", "dev-x", "ЗН-X", GroundingType.BUILT_IN);
        assertThatThrownBy(() -> new NetworkModel("ps-1", "ПС-1", Set.of(BAY_1), Set.of(INCOMING),
                Set.of(), Set.of(orphanGrounding), Set.of()))
                .isInstanceOf(IllegalArgumentException.class);

        Conductor deadEndConductor = new Conductor("cond-x", "Обрыв", "dev-1", "dev-x", VoltageClass.KV_10);
        assertThatThrownBy(() -> new NetworkModel("ps-1", "ПС-1", Set.of(BAY_1), Set.of(INCOMING),
                Set.of(deadEndConductor), Set.of(), Set.of()))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new NetworkModel("ps-1", "ПС-1", Set.of(BAY_1), Set.of(INCOMING),
                Set.of(), Set.of(), Set.of("bay-x")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void modelDefensivelyCopiesInputCollections() {
        Set<Bay> bays = new HashSet<>(Set.of(BAY_1, BAY_2));
        Set<Device> devices = new HashSet<>(Set.of(INCOMING, LINE, PORTABLE));
        Set<Conductor> conductors = new HashSet<>(Set.of(CONDUCTOR));
        Set<Grounding> groundings = new HashSet<>(Set.of(BUILT_IN_GROUNDING, PORTABLE_GROUNDING));
        Set<String> sources = new HashSet<>(Set.of("bay-1"));
        NetworkModel model = new NetworkModel("ps-1", "ПС-1", bays, devices, conductors, groundings, sources);

        bays.clear();
        devices.clear();
        conductors.clear();
        groundings.clear();
        sources.clear();

        assertThat(model.bays()).containsExactlyInAnyOrder(BAY_1, BAY_2);
        assertThat(model.devices()).containsExactlyInAnyOrder(INCOMING, LINE, PORTABLE);
        assertThat(model.conductors()).containsExactly(CONDUCTOR);
        assertThat(model.groundings()).containsExactlyInAnyOrder(BUILT_IN_GROUNDING, PORTABLE_GROUNDING);
        assertThat(model.energizedSourceIds()).containsExactly("bay-1");
        assertThatThrownBy(() -> model.devices().add(LINE)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> model.energizedSourceIds().add("bay-2"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void applyDisconnectReturnsNewModelAndDoesNotMutateOriginal() {
        NetworkModel original = model();
        NetworkModel updated = original.apply(
                new Operation("op-1", OperationType.DISCONNECT, "dev-1", ControlPlace.REMOTE));

        assertThat(updated).isNotSameAs(original);
        assertThat(original.deviceById("dev-1").orElseThrow().state()).isEqualTo(DeviceState.CLOSED);
        assertThat(updated.deviceById("dev-1").orElseThrow().state()).isEqualTo(DeviceState.OPEN);
        assertThat(updated.deviceById("dev-2")).contains(LINE);
        assertThat(updated.bays()).isEqualTo(original.bays());
        assertThat(updated.conductors()).isEqualTo(original.conductors());
        assertThat(updated.energizedSourceIds()).isEqualTo(original.energizedSourceIds());

        NetworkModel reclosed = updated.apply(new Operation("op-2", OperationType.CONNECT, "dev-1"));
        assertThat(reclosed.deviceById("dev-1").orElseThrow().state()).isEqualTo(DeviceState.CLOSED);
        assertThat(updated.deviceById("dev-1").orElseThrow().state()).isEqualTo(DeviceState.OPEN);
    }

    @Test
    void applyGroundAndUngroundUpdateGroundingStateOnly() {
        NetworkModel original = model();
        NetworkModel grounded = original.apply(
                new Operation("op-1", OperationType.GROUND, "dev-1", "gr-1", ControlPlace.LOCAL));

        assertThat(grounded).isNotSameAs(original);
        assertThat(original.groundingById("gr-1").orElseThrow().applied()).isFalse();
        assertThat(grounded.groundingById("gr-1").orElseThrow().applied()).isTrue();
        assertThat(grounded.groundingById("gr-2")).contains(PORTABLE_GROUNDING);
        assertThat(grounded.devices()).isEqualTo(original.devices());

        NetworkModel ungrounded = grounded.apply(
                new Operation("op-2", OperationType.UNGROUND, "dev-1", "gr-1", ControlPlace.LOCAL));
        assertThat(ungrounded.groundingById("gr-1").orElseThrow().applied()).isFalse();
        assertThat(grounded.groundingById("gr-1").orElseThrow().applied()).isTrue();
    }

    @Test
    void applyCheckOperationsReturnNewEqualModel() {
        NetworkModel original = model();
        List<Operation> checks = List.of(
                new Operation("op-1", OperationType.CHECK_ABSENT_VOLTAGE, "dev-1"),
                new Operation("op-2", OperationType.CHECK_LOCKOUT, "dev-1"),
                new Operation("op-3", OperationType.HANG_SIGN, "dev-1"),
                new Operation("op-4", OperationType.NOTIFY_DISPATCHER, "dev-1"),
                new Operation("op-5", OperationType.CHECK_POSITION, "dev-1", ControlPlace.LOCAL));

        for (Operation check : checks) {
            NetworkModel result = original.apply(check);
            assertThat(result).isNotSameAs(original).isEqualTo(original);
        }
    }

    @Test
    void invalidOperationsAreRejectedAndOriginalModelRemainsUnchanged() {
        NetworkModel original = model();
        NetworkModel snapshot = new NetworkModel(
                original.substationId(), original.substationName(), original.bays(), original.devices(),
                original.conductors(), original.groundings(), original.energizedSourceIds());

        List<Operation> invalid = List.of(
                new Operation("op-1", OperationType.DISCONNECT, "dev-unknown"),
                new Operation("op-2", OperationType.CONNECT, "dev-1"),       // уже CLOSED
                new Operation("op-3", OperationType.DISCONNECT, "dev-2"),    // уже OPEN
                new Operation("op-4", OperationType.CONNECT, "dev-3"),       // некоммутационный аппарат
                new Operation("op-5", OperationType.CONNECT, "dev-2", ControlPlace.REMOTE), // недоступно
                new Operation("op-6", OperationType.GROUND, "dev-1", "gr-unknown", null),
                new Operation("op-7", OperationType.GROUND, "dev-2", "gr-1", null),         // чужое заземление
                new Operation("op-8", OperationType.UNGROUND, "dev-1", "gr-1", null));      // не наложено

        assertThatThrownBy(() -> original.apply(null)).isInstanceOf(IllegalArgumentException.class);
        for (Operation operation : invalid) {
            assertThatThrownBy(() -> original.apply(operation))
                    .as("операция %s", operation.id())
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(original).isEqualTo(snapshot);

        // Наложенное заземление нельзя наложить повторно или снять с другого аппарата
        NetworkModel withPortableApplied = original.apply(
                new Operation("op-prep", OperationType.GROUND, "dev-3", "gr-2", ControlPlace.LOCAL));
        assertThatThrownBy(() -> withPortableApplied.apply(
                new Operation("op-9", OperationType.GROUND, "dev-3", "gr-2", ControlPlace.LOCAL)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> withPortableApplied.apply(
                new Operation("op-10", OperationType.UNGROUND, "dev-1", "gr-2", null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(original).isEqualTo(snapshot);
    }

    @Test
    void sequentialOperationsArePureWithRespectToInitialSnapshot() {
        NetworkModel initial = model();
        NetworkModel snapshot = new NetworkModel(
                initial.substationId(), initial.substationName(), initial.bays(), initial.devices(),
                initial.conductors(), initial.groundings(), initial.energizedSourceIds());

        NetworkModel current = initial;
        current = current.apply(new Operation("1", OperationType.DISCONNECT, "dev-1", ControlPlace.REMOTE));
        current = current.apply(new Operation("2", OperationType.GROUND, "dev-1", "gr-1", ControlPlace.LOCAL));
        current = current.apply(new Operation("3", OperationType.UNGROUND, "dev-1", "gr-1", ControlPlace.LOCAL));
        current = current.apply(new Operation("4", OperationType.CONNECT, "dev-1", ControlPlace.REMOTE));

        assertThat(current).isEqualTo(initial);
        assertThat(initial).isEqualTo(snapshot);
        assertThat(current).isNotSameAs(initial);
    }
}
