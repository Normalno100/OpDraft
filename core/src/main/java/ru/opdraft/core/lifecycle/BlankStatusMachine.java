package ru.opdraft.core.lifecycle;

import ru.opdraft.core.model.BlankRole;
import ru.opdraft.core.model.BlankStatus;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Конечный автомат статусов бланка переключений:
 * {@code Map<BlankStatus, Set<Transition>>}, где каждая дуга несёт
 * событие-триггер и набор ролей, которым разрешён переход.
 *
 * <p>Чистая детерминированная модель без зависимостей от Spring,
 * БД, времени и внешних сервисов.
 */
public final class BlankStatusMachine {

    private static final Set<BlankRole> EDITORS = Set.of(
            BlankRole.OPERATOR, BlankRole.ENGINEER, BlankRole.ADMIN);
    private static final Set<BlankRole> VERIFIERS = Set.of(
            BlankRole.OPERATOR, BlankRole.DISPATCHER, BlankRole.ENGINEER, BlankRole.ADMIN);
    private static final Set<BlankRole> APPROVERS = Set.of(
            BlankRole.DISPATCHER, BlankRole.ADMIN);
    private static final Set<BlankRole> EXECUTORS = Set.of(
            BlankRole.OPERATOR, BlankRole.ADMIN);

    private static final BlankStatusMachine DEFAULT = new BlankStatusMachine(defaultTransitions());

    private final Map<BlankStatus, Set<Transition>> transitions;

    private BlankStatusMachine(Map<BlankStatus, Set<Transition>> transitions) {
        Map<BlankStatus, Set<Transition>> copy = new EnumMap<>(BlankStatus.class);
        for (BlankStatus status : BlankStatus.values()) {
            Set<Transition> fromStatus = transitions.getOrDefault(status, Set.of());
            copy.put(status, Collections.unmodifiableSet(new LinkedHashSet<>(fromStatus)));
        }
        this.transitions = Collections.unmodifiableMap(copy);
    }

    /** Общий экземпляр автомата с зафиксированной таблицей переходов и ролей. */
    public static BlankStatusMachine defaultMachine() {
        return DEFAULT;
    }

    /** Неизменяемая таблица переходов {@code статус -> множество допустимых переходов}. */
    public Map<BlankStatus, Set<Transition>> transitions() {
        return transitions;
    }

    public Set<Transition> transitionsFrom(BlankStatus from) {
        Objects.requireNonNull(from, "from");
        return transitions.getOrDefault(from, Set.of());
    }

    public Optional<Transition> find(BlankStatus from, BlankAction action) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(action, "action");
        return transitionsFrom(from).stream()
                .filter(transition -> transition.action() == action)
                .findFirst();
    }

    public boolean isAllowed(BlankStatus from, BlankAction action, BlankRole role) {
        return find(from, action)
                .map(transition -> transition.allows(role))
                .orElse(false);
    }

    public boolean isAllowed(BlankStatus from, BlankAction action, Collection<BlankRole> roles) {
        return find(from, action)
                .map(transition -> transition.allowsAny(roles))
                .orElse(false);
    }

    private static Map<BlankStatus, Set<Transition>> defaultTransitions() {
        Map<BlankStatus, List<Transition>> edges = new EnumMap<>(BlankStatus.class);
        for (BlankStatus status : BlankStatus.values()) {
            edges.put(status, new ArrayList<>());
        }

        // Правка операций сбрасывает незавершённое согласование в черновик.
        add(edges, new Transition(BlankStatus.UNDER_VERIFICATION, BlankStatus.DRAFT,
                BlankAction.SAVE_OPERATIONS, EDITORS));
        add(edges, new Transition(BlankStatus.NEEDS_CORRECTION, BlankStatus.DRAFT,
                BlankAction.SAVE_OPERATIONS, EDITORS));

        // Верификация (ручная или при отправке): чисто -> UNDER_VERIFICATION,
        // с замечаниями -> NEEDS_CORRECTION.
        add(edges, new Transition(BlankStatus.DRAFT, BlankStatus.UNDER_VERIFICATION,
                BlankAction.VERIFY_PASSED, VERIFIERS));
        add(edges, new Transition(BlankStatus.NEEDS_CORRECTION, BlankStatus.UNDER_VERIFICATION,
                BlankAction.VERIFY_PASSED, VERIFIERS));
        add(edges, new Transition(BlankStatus.DRAFT, BlankStatus.NEEDS_CORRECTION,
                BlankAction.VERIFY_FAILED, VERIFIERS));
        add(edges, new Transition(BlankStatus.UNDER_VERIFICATION, BlankStatus.NEEDS_CORRECTION,
                BlankAction.VERIFY_FAILED, VERIFIERS));

        // Отправка на согласование.
        add(edges, new Transition(BlankStatus.DRAFT, BlankStatus.ON_APPROVAL,
                BlankAction.SUBMIT, EDITORS));
        add(edges, new Transition(BlankStatus.NEEDS_CORRECTION, BlankStatus.ON_APPROVAL,
                BlankAction.SUBMIT, EDITORS));
        add(edges, new Transition(BlankStatus.UNDER_VERIFICATION, BlankStatus.ON_APPROVAL,
                BlankAction.SUBMIT, EDITORS));
        add(edges, new Transition(BlankStatus.DRAFT, BlankStatus.NEEDS_CORRECTION,
                BlankAction.SUBMIT_FAILED, EDITORS));
        add(edges, new Transition(BlankStatus.UNDER_VERIFICATION, BlankStatus.NEEDS_CORRECTION,
                BlankAction.SUBMIT_FAILED, EDITORS));

        // Согласование диспетчером.
        add(edges, new Transition(BlankStatus.ON_APPROVAL, BlankStatus.APPROVED,
                BlankAction.APPROVE, APPROVERS));
        add(edges, new Transition(BlankStatus.ON_APPROVAL, BlankStatus.NEEDS_CORRECTION,
                BlankAction.REJECT, APPROVERS));

        // Отмена (отзыв) заявителем до утверждения: бланк возвращается в черновик.
        add(edges, new Transition(BlankStatus.ON_APPROVAL, BlankStatus.DRAFT,
                BlankAction.CANCEL, EDITORS));

        // Исполнение утверждённого бланка.
        add(edges, new Transition(BlankStatus.APPROVED, BlankStatus.IN_EXECUTION,
                BlankAction.START_EXECUTION, EXECUTORS));
        add(edges, new Transition(BlankStatus.IN_EXECUTION, BlankStatus.COMPLETED,
                BlankAction.COMPLETE, EXECUTORS));

        Map<BlankStatus, Set<Transition>> result = new EnumMap<>(BlankStatus.class);
        for (Map.Entry<BlankStatus, List<Transition>> entry : edges.entrySet()) {
            result.put(entry.getKey(), new LinkedHashSet<>(entry.getValue()));
        }
        return result;
    }

    private static void add(Map<BlankStatus, List<Transition>> edges, Transition transition) {
        edges.get(transition.from()).add(transition);
    }
}
