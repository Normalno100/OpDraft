package ru.opdraft.core.model;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DomainTypesTest {

    private static final Bay BAY = new Bay("bay-1", "Секция 1 шин 10 кВ", VoltageClass.KV_10);
    private static final Device DEVICE = new Device(
            "dev-1", "bay-1", "Ввод 1", DeviceType.BREAKER, DeviceState.CLOSED,
            Set.of(ControlPlace.LOCAL, ControlPlace.REMOTE), Set.of("Q1"));
    private static final Grounding GROUNDING = new Grounding("gr-1", "dev-1", "ЗН-1", GroundingType.BUILT_IN);
    private static final Conductor CONDUCTOR =
            new Conductor("cond-1", "Шина 1", "dev-1", "bay-1", VoltageClass.KV_10);

    @Test
    void voltageClassResolvesNominalKvAndRejectsInvalidValues() {
        assertThat(VoltageClass.fromKv(10.0)).isEqualTo(VoltageClass.KV_10);
        assertThat(VoltageClass.fromKv(0.4)).isEqualTo(VoltageClass.KV_0_4);
        assertThat(VoltageClass.KV_10.nominalKv()).isEqualTo(10.0);

        assertThatThrownBy(() -> VoltageClass.fromKv(0.0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VoltageClass.fromKv(-10.0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VoltageClass.fromKv(Double.NaN)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VoltageClass.fromKv(Double.POSITIVE_INFINITY))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VoltageClass.fromKv(7.5)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void bayValidatesConstructorArguments() {
        assertThatThrownBy(() -> new Bay(null, "Секция 1", VoltageClass.KV_10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Bay("  ", "Секция 1", VoltageClass.KV_10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Bay("bay-1", null, VoltageClass.KV_10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Bay("bay-1", "Секция 1", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Bay("bay-1", "Секция 1", 7.5))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new Bay(" bay-1 ", " Секция 1 ", 10.0))
                .isEqualTo(new Bay("bay-1", "Секция 1", VoltageClass.KV_10));
    }

    @Test
    void deviceValidatesConstructorArguments() {
        assertThatThrownBy(() -> new Device(null, "bay-1", "Ввод 1", DeviceType.BREAKER,
                DeviceState.CLOSED, Set.of(ControlPlace.LOCAL))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Device("dev-1", "", "Ввод 1", DeviceType.BREAKER,
                DeviceState.CLOSED, Set.of(ControlPlace.LOCAL))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Device("dev-1", "bay-1", " ", DeviceType.BREAKER,
                DeviceState.CLOSED, Set.of(ControlPlace.LOCAL))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Device("dev-1", "bay-1", "Ввод 1", null,
                DeviceState.CLOSED, Set.of(ControlPlace.LOCAL))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Device("dev-1", "bay-1", "Ввод 1", DeviceType.BREAKER,
                null, Set.of(ControlPlace.LOCAL))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Device("dev-1", "bay-1", "Ввод 1", DeviceType.BREAKER,
                DeviceState.CLOSED, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Device("dev-1", "bay-1", "Ввод 1", DeviceType.BREAKER,
                DeviceState.CLOSED, java.util.Collections.singleton(null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Device("dev-1", "bay-1", "Ввод 1", DeviceType.BREAKER,
                DeviceState.CLOSED, Set.of(ControlPlace.LOCAL), Set.of(" ")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deviceCollectionsAreUnmodifiableAndDefensivelyCopied() {
        Set<ControlPlace> places = new HashSet<>(Set.of(ControlPlace.LOCAL));
        Set<String> aliases = new HashSet<>(Set.of("Q1"));
        Device device = new Device("dev-1", "bay-1", "Ввод 1", DeviceType.BREAKER,
                DeviceState.CLOSED, places, aliases);

        places.add(ControlPlace.REMOTE);
        aliases.add("Q2");

        assertThat(device.controlPlaces()).containsExactly(ControlPlace.LOCAL);
        assertThat(device.aliases()).containsExactly("Q1");
        assertThatThrownBy(() -> device.controlPlaces().add(ControlPlace.REMOTE))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> device.aliases().add("Q2"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void withStateProducesNewDeviceAndKeepsOriginal() {
        Device opened = DEVICE.withState(DeviceState.OPEN);

        assertThat(opened).isNotSameAs(DEVICE);
        assertThat(DEVICE.state()).isEqualTo(DeviceState.CLOSED);
        assertThat(opened.state()).isEqualTo(DeviceState.OPEN);
        assertThat(opened.id()).isEqualTo(DEVICE.id());
        assertThat(opened.aliases()).isEqualTo(DEVICE.aliases());
    }

    @Test
    void groundingValidatesArgumentsAndWithAppliedIsImmutable() {
        assertThatThrownBy(() -> new Grounding(null, "dev-1", "ЗН-1", GroundingType.BUILT_IN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Grounding("gr-1", " ", "ЗН-1", GroundingType.BUILT_IN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Grounding("gr-1", "dev-1", "", GroundingType.BUILT_IN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Grounding("gr-1", "dev-1", "ЗН-1", null))
                .isInstanceOf(IllegalArgumentException.class);

        Grounding applied = GROUNDING.withApplied(true);
        assertThat(GROUNDING.applied()).isFalse();
        assertThat(applied).isNotSameAs(GROUNDING);
        assertThat(applied.applied()).isTrue();
        assertThat(applied.id()).isEqualTo(GROUNDING.id());
    }

    @Test
    void conductorValidatesArgumentsAndRejectsSelfLoop() {
        assertThatThrownBy(() -> new Conductor(null, "Шина", "dev-1", "bay-1", VoltageClass.KV_10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Conductor("cond-1", " ", "dev-1", "bay-1", VoltageClass.KV_10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Conductor("cond-1", "Шина", "dev-1", null, VoltageClass.KV_10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Conductor("cond-1", "Шина", "dev-1", "bay-1", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Conductor("cond-1", "Шина", "dev-1", "dev-1", VoltageClass.KV_10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(CONDUCTOR.nodeIds()).containsExactlyInAnyOrder("dev-1", "bay-1");
    }

    @Test
    void operationValidatesArguments() {
        assertThatThrownBy(() -> new Operation(null, OperationType.DISCONNECT, "dev-1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Operation("op-1", null, "dev-1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Operation("op-1", OperationType.DISCONNECT, ""))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Operation("op-1", OperationType.GROUND, "dev-1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Operation("op-1", OperationType.UNGROUND, "dev-1", null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Operation("op-1", OperationType.DISCONNECT, "dev-1", " ", null))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(new Operation(" op-1 ", OperationType.GROUND, " dev-1 ", " gr-1 ", ControlPlace.LOCAL))
                .isEqualTo(new Operation("op-1", OperationType.GROUND, "dev-1", "gr-1", ControlPlace.LOCAL));
    }
}
