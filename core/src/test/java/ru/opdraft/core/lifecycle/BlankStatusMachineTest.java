package ru.opdraft.core.lifecycle;

import org.junit.jupiter.api.Test;
import ru.opdraft.core.model.BlankRole;
import ru.opdraft.core.model.BlankStatus;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Исчерпывающая проверка таблицы переходов {@link BlankStatusMachine}:
 * каждая комбинация «статус × событие × роль» — допустимая или запрещённая.
 */
class BlankStatusMachineTest {

    private static final BlankStatusMachine MACHINE = BlankStatusMachine.defaultMachine();

    private static final Set<BlankRole> EDITORS = EnumSet.of(
            BlankRole.OPERATOR, BlankRole.ENGINEER, BlankRole.ADMIN);
    private static final Set<BlankRole> ALL = EnumSet.allOf(BlankRole.class);
    private static final Set<BlankRole> APPROVERS = EnumSet.of(
            BlankRole.DISPATCHER, BlankRole.ADMIN);
    private static final Set<BlankRole> EXECUTORS = EnumSet.of(
            BlankRole.OPERATOR, BlankRole.ADMIN);

    private static final List<Edge> EXPECTED = List.of(
            edge(BlankStatus.UNDER_VERIFICATION, BlankAction.SAVE_OPERATIONS, BlankStatus.DRAFT, EDITORS),
            edge(BlankStatus.NEEDS_CORRECTION, BlankAction.SAVE_OPERATIONS, BlankStatus.DRAFT, EDITORS),
            edge(BlankStatus.DRAFT, BlankAction.VERIFY_PASSED, BlankStatus.UNDER_VERIFICATION, ALL),
            edge(BlankStatus.NEEDS_CORRECTION, BlankAction.VERIFY_PASSED, BlankStatus.UNDER_VERIFICATION, ALL),
            edge(BlankStatus.DRAFT, BlankAction.VERIFY_FAILED, BlankStatus.NEEDS_CORRECTION, ALL),
            edge(BlankStatus.UNDER_VERIFICATION, BlankAction.VERIFY_FAILED, BlankStatus.NEEDS_CORRECTION, ALL),
            edge(BlankStatus.DRAFT, BlankAction.SUBMIT, BlankStatus.ON_APPROVAL, EDITORS),
            edge(BlankStatus.NEEDS_CORRECTION, BlankAction.SUBMIT, BlankStatus.ON_APPROVAL, EDITORS),
            edge(BlankStatus.UNDER_VERIFICATION, BlankAction.SUBMIT, BlankStatus.ON_APPROVAL, EDITORS),
            edge(BlankStatus.DRAFT, BlankAction.SUBMIT_FAILED, BlankStatus.NEEDS_CORRECTION, EDITORS),
            edge(BlankStatus.UNDER_VERIFICATION, BlankAction.SUBMIT_FAILED, BlankStatus.NEEDS_CORRECTION, EDITORS),
            edge(BlankStatus.ON_APPROVAL, BlankAction.APPROVE, BlankStatus.APPROVED, APPROVERS),
            edge(BlankStatus.ON_APPROVAL, BlankAction.REJECT, BlankStatus.NEEDS_CORRECTION, APPROVERS),
            edge(BlankStatus.ON_APPROVAL, BlankAction.CANCEL, BlankStatus.DRAFT, EDITORS),
            edge(BlankStatus.APPROVED, BlankAction.START_EXECUTION, BlankStatus.IN_EXECUTION, EXECUTORS),
            edge(BlankStatus.IN_EXECUTION, BlankAction.COMPLETE, BlankStatus.COMPLETED, EXECUTORS)
    );

    @Test
    void transitionMapContainsEveryStatusAndIsImmutable() {
        Map<BlankStatus, Set<Transition>> transitions = MACHINE.transitions();

        assertThat(transitions.keySet()).containsExactlyInAnyOrder(BlankStatus.values());
        assertThat(transitions).hasSize(BlankStatus.values().length);
        assertThat(transitions.get(BlankStatus.COMPLETED)).isEmpty();
        assertThat(transitions.values().stream().flatMap(Set::stream).count())
                .isEqualTo(EXPECTED.size());

        assertThatThrownBy(() -> transitions.put(BlankStatus.DRAFT, Set.of()))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> transitions.get(BlankStatus.DRAFT).clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void everyTransitionIsAllowedOnlyForItsConfiguredRoles() {
        for (Edge edge : EXPECTED) {
            Transition transition = MACHINE.find(edge.from(), edge.action()).orElseThrow();

            assertThat(transition.from()).isEqualTo(edge.from());
            assertThat(transition.to()).isEqualTo(edge.to());
            assertThat(transition.action()).isEqualTo(edge.action());
            assertThat(transition.allowedRoles()).containsExactlyInAnyOrderElementsOf(edge.roles());

            for (BlankRole role : BlankRole.values()) {
                boolean expectedAllowed = edge.roles().contains(role);
                assertThat(MACHINE.isAllowed(edge.from(), edge.action(), role))
                        .as("%s --%s--> %s для роли %s",
                                edge.from(), edge.action(), edge.to(), role)
                        .isEqualTo(expectedAllowed);
                assertThat(transition.allows(role)).isEqualTo(expectedAllowed);
                assertThat(transition.allowsAny(Set.of(role))).isEqualTo(expectedAllowed);
            }
        }
    }

    @Test
    void allNonTransitionsAreRejectedForEveryRole() {
        Map<BlankStatus, Map<BlankAction, Edge>> expectedByStatus = new EnumMap<>(BlankStatus.class);
        for (BlankStatus status : BlankStatus.values()) {
            expectedByStatus.put(status, new EnumMap<>(BlankAction.class));
        }
        for (Edge edge : EXPECTED) {
            expectedByStatus.get(edge.from()).put(edge.action(), edge);
        }

        for (BlankStatus from : BlankStatus.values()) {
            for (BlankAction action : BlankAction.values()) {
                Edge expected = expectedByStatus.get(from).get(action);
                if (expected != null) {
                    continue;
                }
                assertThat(MACHINE.find(from, action))
                        .as("Неожиданный переход %s --%s-->", from, action)
                        .isEmpty();
                for (BlankRole role : BlankRole.values()) {
                    assertThat(MACHINE.isAllowed(from, action, role))
                            .as("Запрещённый переход %s --%s--> для роли %s", from, action, role)
                            .isFalse();
                }
            }
        }
    }

    @Test
    void transitionAcceptsAnyOfMultipleActorRoles() {
        Transition transition = MACHINE.find(BlankStatus.ON_APPROVAL, BlankAction.APPROVE).orElseThrow();

        assertThat(transition.allowsAny(Set.of(BlankRole.OPERATOR, BlankRole.DISPATCHER))).isTrue();
        assertThat(transition.allowsAny(Set.of(BlankRole.OPERATOR, BlankRole.ENGINEER))).isFalse();
        assertThat(transition.allowsAny(Set.of())).isFalse();
        assertThat(transition.allowsAny(null)).isFalse();
    }

    @Test
    void transitionValidatesConstructorArguments() {
        assertThatThrownBy(() -> new Transition(null, BlankStatus.DRAFT,
                BlankAction.SAVE_OPERATIONS, Set.of(BlankRole.OPERATOR)))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Transition(BlankStatus.DRAFT, BlankStatus.DRAFT,
                BlankAction.SAVE_OPERATIONS, Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Edge edge(BlankStatus from, BlankAction action, BlankStatus to, Set<BlankRole> roles) {
        return new Edge(from, action, to, roles);
    }

    private record Edge(BlankStatus from, BlankAction action, BlankStatus to, Set<BlankRole> roles) {
    }
}
