package ru.opdraft.core.verifier;

import ru.opdraft.core.model.Device;
import ru.opdraft.core.model.DeviceState;
import ru.opdraft.core.model.DeviceType;
import ru.opdraft.core.model.Grounding;
import ru.opdraft.core.model.NetworkModel;
import ru.opdraft.core.model.Operation;

import java.util.ArrayList;
import java.util.List;

/**
 * Детерминированный верификатор бланка переключений.
 *
 * <p>Чистая функция: последовательно применяет операции к неизменяемой копии
 * модели сети (сам снимок не мутируется) и накапливает замечания. Не обращается
 * к БД, сети, файлам, системному времени и LLM.
 */
public final class SwitchingVerifier {

    /** Проверка последовательности без декларативных правил блокировки. */
    public VerificationReport verify(NetworkModel snapshot, List<Operation> sequence) {
        return verify(snapshot, sequence, List.of());
    }

    /**
     * Проверяет последовательность операций относительно снимка модели сети
     * с применением правил блокировки, загруженных из таблицы {@code blocking_rules}.
     *
     * <p>Механически неприменимые операции (неизвестный аппарат, чужое/неизвестное
     * заземление, недоступное место управления) не изменяют модели-копии и не
     * проверяются декларативными правилами. Операции, нарушающие доменные правила
     * или правила блокировки, фиксируются замечанием и применяются к копии, чтобы
     * последующие шаги проверялись относительно запланированного состояния.
     */
    public VerificationReport verify(NetworkModel snapshot, List<Operation> sequence,
                                     List<BlockingRule> rules) {
        if (snapshot == null) {
            throw new IllegalArgumentException("snapshot не может быть null");
        }
        if (sequence == null) {
            throw new IllegalArgumentException("sequence не может быть null");
        }
        if (rules == null) {
            throw new IllegalArgumentException("rules не может быть null");
        }
        List<BlockingRule> effectiveRules = new ArrayList<>(rules.size());
        for (BlockingRule rule : rules) {
            if (rule == null) {
                throw new IllegalArgumentException("rules не может содержать null");
            }
            effectiveRules.add(rule);
        }

        List<VerificationIssue> issues = new ArrayList<>();
        List<Operation> priorApplied = new ArrayList<>();
        NetworkModel current = snapshot;

        for (Operation operation : sequence) {
            if (operation == null) {
                throw new IllegalArgumentException("sequence не может содержать null");
            }
            Device target = current.deviceById(operation.targetDeviceId()).orElse(null);
            if (target == null) {
                issues.add(issue(
                        VerificationIssueType.UNKNOWN_DEVICE,
                        operation,
                        operation.targetDeviceId(),
                        "Неизвестный аппарат '" + operation.targetDeviceId()
                                + "' в операции '" + operation.id() + "' (" + operation.type() + ")"));
                continue;
            }
            if (operation.controlPlace() != null
                    && !target.controlPlaces().contains(operation.controlPlace())) {
                issues.add(issue(
                        VerificationIssueType.ORDER_VIOLATION,
                        operation,
                        target.id(),
                        "Место управления " + operation.controlPlace()
                                + " недоступно для аппарата '" + target.name() + "'"));
                continue;
            }

            NetworkModel next = switch (operation.type()) {
                case CONNECT -> applyConnect(current, target, operation, effectiveRules, priorApplied, issues);
                case DISCONNECT -> applyDisconnect(current, target, operation, effectiveRules, priorApplied, issues);
                case GROUND -> applyGround(current, target, operation, effectiveRules, priorApplied, issues);
                case UNGROUND -> applyUnground(current, target, operation, effectiveRules, priorApplied, issues);
                case CHECK_ABSENT_VOLTAGE, CHECK_LOCKOUT, HANG_SIGN, NOTIFY_DISPATCHER, CHECK_POSITION -> {
                    BlockingRuleEngine.evaluate(effectiveRules, current, target, operation, priorApplied, issues);
                    yield current.apply(operation);
                }
            };
            if (next != current) {
                priorApplied.add(operation);
            }
            current = next;
        }
        return new VerificationReport(issues);
    }

    private NetworkModel applyConnect(NetworkModel current, Device target, Operation operation,
                                      List<BlockingRule> rules, List<Operation> priorApplied,
                                      List<VerificationIssue> issues) {
        if (!target.type().isSwitching()) {
            issues.add(orderViolation(operation, target,
                    "Аппарат '" + target.name() + "' типа " + target.type()
                            + " не имеет коммутационного положения"));
            return current;
        }
        if (target.state() == DeviceState.CLOSED) {
            issues.add(orderViolation(operation, target,
                    "Аппарат '" + target.name() + "' уже включён"));
            return current;
        }
        if (NetworkStateQueries.hasAppliedGrounding(current, target.id())) {
            issues.add(orderViolation(operation, target,
                    "Включение аппарата '" + target.name() + "' с наложенным заземлением запрещено"));
        }
        BlockingRuleEngine.evaluate(rules, current, target, operation, priorApplied, issues);
        return current.apply(operation);
    }

    private NetworkModel applyDisconnect(NetworkModel current, Device target, Operation operation,
                                         List<BlockingRule> rules, List<Operation> priorApplied,
                                         List<VerificationIssue> issues) {
        if (!target.type().isSwitching()) {
            issues.add(orderViolation(operation, target,
                    "Аппарат '" + target.name() + "' типа " + target.type()
                            + " не имеет коммутационного положения"));
            return current;
        }
        if (target.state() == DeviceState.OPEN) {
            issues.add(orderViolation(operation, target,
                    "Аппарат '" + target.name() + "' уже отключён"));
            return current;
        }
        if (target.type() != DeviceType.BREAKER
                && NetworkStateQueries.isDeviceEnergized(current, target.id())) {
            issues.add(issue(
                    VerificationIssueType.LOAD_BREAK,
                    operation,
                    target.id(),
                    "Отключение аппарата '" + target.name() + "' типа " + target.type()
                            + " под нагрузкой: разъединяющий аппарат не предназначен для разрыва тока нагрузки"));
        }
        BlockingRuleEngine.evaluate(rules, current, target, operation, priorApplied, issues);
        return current.apply(operation);
    }

    private NetworkModel applyGround(NetworkModel current, Device target, Operation operation,
                                     List<BlockingRule> rules, List<Operation> priorApplied,
                                     List<VerificationIssue> issues) {
        Grounding grounding = current.groundingById(operation.groundingId()).orElse(null);
        if (grounding == null) {
            addOrphanGrounding(operation, target, issues,
                    "Заземление '" + operation.groundingId() + "' отсутствует в модели сети");
            return current;
        }
        if (!grounding.deviceId().equals(target.id())) {
            addOrphanGrounding(operation, target, issues,
                    "Заземление '" + grounding.name() + "' принадлежит другому аппарату ('"
                            + grounding.deviceId() + "')");
            return current;
        }
        if (grounding.applied()) {
            issues.add(orderViolation(operation, target,
                    "Заземление '" + grounding.name() + "' уже наложено"));
            return current;
        }
        if (NetworkStateQueries.isDeviceEnergized(current, target.id())) {
            issues.add(issue(
                    VerificationIssueType.ENERGIZED_GROUNDING,
                    operation,
                    target.id(),
                    "Наложение заземления '" + grounding.name() + "' на аппарат '"
                            + target.name() + "' под напряжением"));
        }
        BlockingRuleEngine.evaluate(rules, current, target, operation, priorApplied, issues);
        return current.apply(operation);
    }

    private NetworkModel applyUnground(NetworkModel current, Device target, Operation operation,
                                       List<BlockingRule> rules, List<Operation> priorApplied,
                                       List<VerificationIssue> issues) {
        Grounding grounding = current.groundingById(operation.groundingId()).orElse(null);
        if (grounding == null) {
            addOrphanGrounding(operation, target, issues,
                    "Заземление '" + operation.groundingId() + "' отсутствует в модели сети");
            return current;
        }
        if (!grounding.deviceId().equals(target.id())) {
            addOrphanGrounding(operation, target, issues,
                    "Заземление '" + grounding.name() + "' принадлежит другому аппарату ('"
                            + grounding.deviceId() + "')");
            return current;
        }
        if (!grounding.applied()) {
            issues.add(orderViolation(operation, target,
                    "Снятие незаложенного заземления '" + grounding.name() + "'"));
            return current;
        }
        if (NetworkStateQueries.isDeviceEnergized(current, target.id())) {
            issues.add(orderViolation(operation, target,
                    "Снятие заземления '" + grounding.name() + "' с аппарата '"
                            + target.name() + "' под напряжением"));
        }
        BlockingRuleEngine.evaluate(rules, current, target, operation, priorApplied, issues);
        return current.apply(operation);
    }

    private static void addOrphanGrounding(Operation operation, Device target,
                                           List<VerificationIssue> issues, String detail) {
        issues.add(issue(
                VerificationIssueType.ORPHAN_GROUNDING,
                operation,
                target.id(),
                "Операция '" + operation.id() + "' с заземлением не привязанным к аппарату '"
                        + target.name() + "': " + detail));
    }

    private static VerificationIssue orderViolation(Operation operation, Device target, String detail) {
        return issue(
                VerificationIssueType.ORDER_VIOLATION,
                operation,
                target.id(),
                "Нарушение порядка операций на аппарате '" + target.name() + "': " + detail);
    }

    private static VerificationIssue issue(VerificationIssueType type, Operation operation,
                                           String deviceId, String message) {
        return new VerificationIssue(
                type,
                operation.id(),
                deviceId,
                message,
                type.name(),
                normativeRef(type));
    }

    private static String normativeRef(VerificationIssueType type) {
        return switch (type) {
            case ENERGIZED_GROUNDING ->
                    "ПОТЭЭ, приказ Минтруда России № 903н, п. 6.2 — заземление токоведущих частей под напряжением запрещено";
            case LOAD_BREAK ->
                    "ПТЭЭП, приказ Минэнерго России № 811, п. 2.2.6 — разъединители не предназначены для отключения тока нагрузки";
            case UNKNOWN_DEVICE ->
                    "Регламент верификации OpDraft, §3 — операция должна ссылаться на аппарат модели сети";
            case ORPHAN_GROUNDING ->
                    "Регламент верификации OpDraft, §3 — заземление должно принадлежать целевому аппарату";
            case ORDER_VIOLATION ->
                    "ПОТЭЭ, приказ Минтруда России № 903н, п. 6.1 — установленный порядок выполнения переключений";
            case BLOCKING_RULE_VIOLATION, MISSED_PREREQUISITE ->
                    "Нормативная ссылка задаётся правилом в таблице blocking_rules";
        };
    }
}
