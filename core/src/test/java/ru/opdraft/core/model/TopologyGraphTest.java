package ru.opdraft.core.model;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Тесты графа проводимостей на типовых схемах: две секции и мостик. */
class TopologyGraphTest {

    private static final VoltageClass KV_10 = VoltageClass.KV_10;
    private static final Set<ControlPlace> LOCAL_REMOTE = Set.of(ControlPlace.LOCAL, ControlPlace.REMOTE);

    private final Bay bay1 = new Bay("bay-1", "Секция 1 шин 10 кВ", KV_10);
    private final Bay bay2 = new Bay("bay-2", "Секция 2 шин 10 кВ", KV_10);
    private final Bay bayCoupler = new Bay("bay-cb", "Секционный выключатель", KV_10);

    private final Device incomer1 = new Device(
            "dev-in1", "bay-1", "Ввод 1", DeviceType.BREAKER, DeviceState.CLOSED, LOCAL_REMOTE);
    private final Device incomer2 = new Device(
            "dev-in2", "bay-2", "Ввод 2", DeviceType.BREAKER, DeviceState.OPEN, LOCAL_REMOTE);
    private final Device sectionalBreaker = new Device(
            "dev-sv", "bay-cb", "СВ-10", DeviceType.BREAKER, DeviceState.OPEN, LOCAL_REMOTE);

    private final Conductor bus1 = new Conductor("c-bus1", "Шина секции 1", "dev-in1", "bay-1", KV_10);
    private final Conductor bus2 = new Conductor("c-bus2", "Шина секции 2", "dev-in2", "bay-2", KV_10);
    private final Conductor bus3 = new Conductor("c-bus3", "Резервная шина", "dev-sv", "bay-cb", KV_10);

    private NetworkModel twoSections(Set<TopologyEdge> edges, Set<String> sources) {
        return new NetworkModel(
                "ps-1", "ПС-10 «Пилотная»",
                Set.of(bay1, bay2, bayCoupler),
                Set.of(incomer1, incomer2, sectionalBreaker),
                Set.of(bus1, bus2, bus3),
                Set.of(),
                sources,
                edges);
    }

    @Test
    void twoSectionsWithOpenSectionalBreakerAreIsolated() {
        NetworkModel model = twoSections(
                Set.of(new TopologyEdge("dev-sv", "c-bus1", "c-bus2")),
                Set.of("dev-in1")); // источник задан узлом, к которому примыкает c-bus1

        assertThat(model.isEnergized("c-bus1")).isTrue();
        assertThat(model.isEnergized("c-bus2")).isFalse();
        assertThat(model.deEnergizedPath("c-bus1", "c-bus2")).isEmpty();
        assertThat(model.deEnergizedPath("c-bus1", "c-bus1")).isEmpty();
    }

    @Test
    void closingSectionalBreakerEnergizesSecondSectionAndDefinesDeEnergizingPath() {
        NetworkModel model = twoSections(
                Set.of(new TopologyEdge("dev-sv", "c-bus1", "c-bus2")),
                Set.of("c-bus1"));
        NetworkModel closed = model.apply(new Operation("op-1", OperationType.CONNECT, "dev-sv"));

        assertThat(closed.isEnergized("c-bus2")).isTrue();
        assertThat(closed.deEnergizedPath("c-bus1", "c-bus2")).containsExactly("dev-sv");
        assertThat(closed.deEnergizedPath("c-bus2", "c-bus1")).containsExactly("dev-sv");
        assertThat(model.isEnergized("c-bus2")).isFalse();

        NetworkModel deEnergized = closed.apply(new Operation("op-2", OperationType.DISCONNECT, "dev-sv"));
        assertThat(deEnergized.isEnergized("c-bus2")).isFalse();
        assertThat(deEnergized).isEqualTo(model);
    }

    @Test
    void bridgeSchemeDeEnergizesTargetByOpeningDevicesAlongBfsPath() {
        Bay bayIn = new Bay("bay-in", "Вводы", KV_10);
        Bay bayBridge = new Bay("bay-bridge", "Мостик", KV_10);
        Bay bayOut = new Bay("bay-out", "Отходящие линии", KV_10);

        Device q1 = sw("dev-q1", "bay-in", "Ввод 1", DeviceState.CLOSED);
        Device q2 = sw("dev-q2", "bay-in", "Ввод 2", DeviceState.OPEN);
        Device bridge = sw("dev-qb", "bay-bridge", "Выключатель мостика", DeviceState.CLOSED);
        Device q3 = sw("dev-q3", "bay-out", "Л-10-1", DeviceState.CLOSED);
        Device q4 = sw("dev-q4", "bay-out", "Л-10-2", DeviceState.CLOSED);

        Conductor feeder1 = conductor("c-f1", "Ввод 1", "dev-q1", "bay-in");
        Conductor feeder2 = conductor("c-f2", "Ввод 2", "dev-q2", "bay-in");
        Conductor bridgeLeft = conductor("c-b1", "Шина мостика 1", "dev-qb", "bay-bridge");
        Conductor bridgeRight = conductor("c-b2", "Шина мостика 2", "dev-qb", "bay-bridge");
        Conductor load1 = conductor("c-l1", "Л-10-1", "dev-q3", "bay-out");
        Conductor load2 = conductor("c-l2", "Л-10-2", "dev-q4", "bay-out");

        NetworkModel model = new NetworkModel(
                "ps-bridge", "ПС-10 «Мостик»",
                Set.of(bayIn, bayBridge, bayOut),
                Set.of(q1, q2, bridge, q3, q4),
                Set.of(feeder1, feeder2, bridgeLeft, bridgeRight, load1, load2),
                Set.of(),
                Set.of("c-f1", "c-f2"),
                Set.of(
                        new TopologyEdge("dev-q1", "c-f1", "c-b1"),
                        new TopologyEdge("dev-q2", "c-f2", "c-b2"),
                        new TopologyEdge("dev-qb", "c-b1", "c-b2"),
                        new TopologyEdge("dev-q3", "c-b1", "c-l1"),
                        new TopologyEdge("dev-q4", "c-b2", "c-l2")));

        assertThat(model.isEnergized("c-f1")).isTrue();
        assertThat(model.isEnergized("c-f2")).isTrue();
        assertThat(model.isEnergized("c-b1")).isTrue();
        assertThat(model.isEnergized("c-b2")).isTrue();
        assertThat(model.isEnergized("c-l1")).isTrue();
        assertThat(model.isEnergized("c-l2")).isTrue();

        // Единственная связь с c-l2 от c-f1 идёт через Ввод 1, мостик и Л-10-2.
        List<String> path = model.deEnergizedPath("c-f1", "c-l2");
        assertThat(path).containsExactly("dev-q1", "dev-qb", "dev-q4");

        NetworkModel current = model;
        int step = 0;
        for (String deviceId : path) {
            current = current.apply(new Operation("op-" + ++step, OperationType.DISCONNECT, deviceId));
        }
        assertThat(current.isEnergized("c-l2")).isFalse();
        assertThat(current.isEnergized("c-l1")).isFalse();
        assertThat(model.isEnergized("c-l2")).isTrue(); // исходный снимок не изменён

        // Восстановление Л-10-2 и включение Ввода 2 запитывает c-l2 по более короткому пути.
        NetworkModel q4Restored = current.apply(new Operation("op-4", OperationType.CONNECT, "dev-q4"));
        NetworkModel fedFromSecond = q4Restored.apply(new Operation("op-5", OperationType.CONNECT, "dev-q2"));
        assertThat(fedFromSecond.isEnergized("c-l2")).isTrue();
        assertThat(fedFromSecond.deEnergizedPath("c-f2", "c-l2")).containsExactly("dev-q2", "dev-q4");
    }

    @Test
    void bfsPrefersShortestDeEnergizingPathAmongParallelRoutes() {
        Device q1 = sw("dev-q1", "bay-1", "Ввод", DeviceState.CLOSED);
        Device direct = sw("dev-direct", "bay-1", "Прямая связь", DeviceState.CLOSED);
        Device via1 = sw("dev-b1", "bay-2", "Связь 1", DeviceState.CLOSED);
        Device via2 = sw("dev-b2", "bay-2", "Связь 2", DeviceState.CLOSED);

        NetworkModel model = new NetworkModel(
                "ps-parallel", "ПС-параллель",
                Set.of(bay1, bay2),
                Set.of(q1, direct, via1, via2),
                Set.of(
                        conductor("c-src", "Источник", "dev-q1", "bay-1"),
                        conductor("c-mid", "Промежуточная", "dev-b1", "bay-2"),
                        conductor("c-tgt", "Цель", "dev-direct", "bay-1")),
                Set.of(),
                Set.of("c-src"),
                Set.of(
                        new TopologyEdge("dev-q1", "c-src", "c-mid"),
                        new TopologyEdge("dev-b1", "c-mid", "c-tgt"),
                        new TopologyEdge("dev-direct", "c-src", "c-tgt"),
                        new TopologyEdge("dev-b2", "c-mid", "c-tgt")));

        assertThat(model.deEnergizedPath("c-src", "c-tgt")).containsExactly("dev-direct");
    }

    @Test
    void topologyEdgesAreValidated() {
        TopologyEdge edge = new TopologyEdge("dev-sv", "c-bus1", "c-bus2");
        Set<TopologyEdge> edges = Set.of(edge);
        Set<String> sources = Set.of("c-bus1");
        GroundingSwitchFixture fixture = new GroundingSwitchFixture();

        assertThatThrownBy(() -> twoSections(null, sources))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> twoSections(
                Set.of(new TopologyEdge("dev-unknown", "c-bus1", "c-bus2")), sources))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> twoSections(
                Set.of(new TopologyEdge("dev-sv", "c-bus1", "c-unknown")), sources))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> twoSections(
                Set.of(edge, new TopologyEdge("dev-sv", "c-bus1", "c-bus3")), sources))
                .isInstanceOf(IllegalArgumentException.class); // два ребра для одного аппарата
        assertThatThrownBy(() -> new TopologyEdge("dev-sv", "c-bus1", "c-bus1"))
                .isInstanceOf(IllegalArgumentException.class);

        // Заземляющий нож и переносное заземление не являются последовательными коммутациями.
        assertThatThrownBy(() -> new NetworkModel(
                "ps-1", "ПС-1", Set.of(bay1, bay2), Set.of(incomer1, incomer2, sectionalBreaker, fixture.groundingSwitch),
                Set.of(bus1, bus2), Set.of(), sources,
                Set.of(new TopologyEdge(fixture.groundingSwitch.id(), "c-bus1", "c-bus2"))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new NetworkModel(
                "ps-1", "ПС-1", Set.of(bay1, bay2), Set.of(incomer1, incomer2, sectionalBreaker, fixture.portable),
                Set.of(bus1, bus2), Set.of(), sources,
                Set.of(new TopologyEdge(fixture.portable.id(), "c-bus1", "c-bus2"))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unknownConductorIsRejectedByTopologyQueries() {
        NetworkModel model = twoSections(
                Set.of(new TopologyEdge("dev-sv", "c-bus1", "c-bus2")), Set.of("c-bus1"));

        assertThatThrownBy(() -> model.isEnergized("c-unknown"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> model.isEnergized(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> model.deEnergizedPath("c-unknown", "c-bus2"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> model.deEnergizedPath("c-bus1", "c-unknown"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Device sw(String id, String bayId, String name, DeviceState state) {
        return new Device(id, bayId, name, DeviceType.BREAKER, state, LOCAL_REMOTE);
    }

    private static Conductor conductor(String id, String name, String from, String to) {
        return new Conductor(id, name, from, to, KV_10);
    }

    private static final class GroundingSwitchFixture {
        final Device groundingSwitch = new Device(
                "dev-gs", "bay-cb", "ЗН-10", DeviceType.GROUNDING_SWITCH, DeviceState.OPEN, LOCAL_REMOTE);
        final Device portable = new Device(
                "dev-pz", "bay-2", "ПЗ-10", DeviceType.PORTABLE_GROUNDING, DeviceState.UNKNOWN, LOCAL_REMOTE);
    }
}
