package ru.opdraft.core.verifier;

import ru.opdraft.core.model.ControlPlace;
import ru.opdraft.core.model.Device;
import ru.opdraft.core.model.DeviceState;
import ru.opdraft.core.model.DeviceType;
import ru.opdraft.core.model.Grounding;
import ru.opdraft.core.model.NetworkModel;
import ru.opdraft.core.model.Operation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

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
                        operation.targetDeviceId(),
                        IssueMessageTemplates.UNKNOWN_DEVICE,
                        "deviceId", operation.targetDeviceId()));
                continue;
            }
            if (operation.controlPlace() != null
                    && !target.controlPlaces().contains(operation.controlPlace())) {
                issues.add(issue(
                        VerificationIssueType.ORDER_VIOLATION,
                        operation,
                        target,
                        IssueMessageTemplates.ORDER_CONTROL_PLACE,
                        "controlPlace", controlPlaceName(operation.controlPlace()),
                        "allowedControlPlaces", allowedControlPlaces(target)));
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
            issues.add(issue(
                    VerificationIssueType.ORDER_VIOLATION,
                    operation,
                    target,
                    IssueMessageTemplates.ORDER_NOT_SWITCHING,
                    "deviceType", deviceTypeName(target.type())));
            return current;
        }
        if (target.state() == DeviceState.CLOSED) {
            issues.add(issue(
                    VerificationIssueType.ORDER_VIOLATION,
                    operation,
                    target,
                    IssueMessageTemplates.ORDER_ALREADY_CLOSED));
            return current;
        }
        if (NetworkStateQueries.hasAppliedGrounding(current, target.id())) {
            issues.add(issue(
                    VerificationIssueType.ORDER_VIOLATION,
                    operation,
                    target,
                    IssueMessageTemplates.ORDER_CONNECT_GROUNDED));
        }
        BlockingRuleEngine.evaluate(rules, current, target, operation, priorApplied, issues);
        return current.apply(operation);
    }

    private NetworkModel applyDisconnect(NetworkModel current, Device target, Operation operation,
                                         List<BlockingRule> rules, List<Operation> priorApplied,
                                         List<VerificationIssue> issues) {
        if (!target.type().isSwitching()) {
            issues.add(issue(
                    VerificationIssueType.ORDER_VIOLATION,
                    operation,
                    target,
                    IssueMessageTemplates.ORDER_NOT_SWITCHING,
                    "deviceType", deviceTypeName(target.type())));
            return current;
        }
        if (target.state() == DeviceState.OPEN) {
            issues.add(issue(
                    VerificationIssueType.ORDER_VIOLATION,
                    operation,
                    target,
                    IssueMessageTemplates.ORDER_ALREADY_OPEN));
            return current;
        }
        if (target.type() != DeviceType.BREAKER
                && NetworkStateQueries.isDeviceEnergized(current, target.id())) {
            issues.add(issue(
                    VerificationIssueType.LOAD_BREAK,
                    operation,
                    target,
                    IssueMessageTemplates.LOAD_BREAK,
                    "deviceType", deviceTypeName(target.type())));
        }
        BlockingRuleEngine.evaluate(rules, current, target, operation, priorApplied, issues);
        return current.apply(operation);
    }

    private NetworkModel applyGround(NetworkModel current, Device target, Operation operation,
                                     List<BlockingRule> rules, List<Operation> priorApplied,
                                     List<VerificationIssue> issues) {
        Grounding grounding = current.groundingById(operation.groundingId()).orElse(null);
        if (grounding == null) {
            addOrphanGroundingUnknown(operation, target, operation.groundingId(), issues);
            return current;
        }
        if (!grounding.deviceId().equals(target.id())) {
            addOrphanGroundingForeign(operation, target, grounding,
                    deviceName(current, grounding.deviceId()), issues);
            return current;
        }
        if (grounding.applied()) {
            issues.add(issue(
                    VerificationIssueType.ORDER_VIOLATION,
                    operation,
                    target,
                    IssueMessageTemplates.ORDER_GROUND_ALREADY_APPLIED,
                    "grounding", grounding.name()));
            return current;
        }
        if (NetworkStateQueries.isDeviceEnergized(current, target.id())) {
            issues.add(issue(
                    VerificationIssueType.ENERGIZED_GROUNDING,
                    operation,
                    target,
                    IssueMessageTemplates.ENERGIZED_GROUNDING,
                    "grounding", grounding.name()));
        }
        BlockingRuleEngine.evaluate(rules, current, target, operation, priorApplied, issues);
        return current.apply(operation);
    }

    private NetworkModel applyUnground(NetworkModel current, Device target, Operation operation,
                                       List<BlockingRule> rules, List<Operation> priorApplied,
                                       List<VerificationIssue> issues) {
        Grounding grounding = current.groundingById(operation.groundingId()).orElse(null);
        if (grounding == null) {
            addOrphanGroundingUnknown(operation, target, operation.groundingId(), issues);
            return current;
        }
        if (!grounding.deviceId().equals(target.id())) {
            addOrphanGroundingForeign(operation, target, grounding,
                    deviceName(current, grounding.deviceId()), issues);
            return current;
        }
        if (!grounding.applied()) {
            issues.add(issue(
                    VerificationIssueType.ORDER_VIOLATION,
                    operation,
                    target,
                    IssueMessageTemplates.ORDER_GROUND_NOT_APPLIED,
                    "grounding", grounding.name()));
            return current;
        }
        if (NetworkStateQueries.isDeviceEnergized(current, target.id())) {
            issues.add(issue(
                    VerificationIssueType.ORDER_VIOLATION,
                    operation,
                    target,
                    IssueMessageTemplates.ORDER_UNGROUND_ENERGIZED,
                    "grounding", grounding.name()));
        }
        BlockingRuleEngine.evaluate(rules, current, target, operation, priorApplied, issues);
        return current.apply(operation);
    }

    private static void addOrphanGroundingUnknown(Operation operation, Device target,
                                                  String groundingId, List<VerificationIssue> issues) {
        issues.add(issue(
                VerificationIssueType.ORPHAN_GROUNDING,
                operation,
                target,
                IssueMessageTemplates.ORPHAN_GROUNDING_UNKNOWN,
                "grounding", groundingId));
    }

    private static void addOrphanGroundingForeign(Operation operation, Device target,
                                                  Grounding grounding, String ownerName,
                                                  List<VerificationIssue> issues) {
        issues.add(issue(
                VerificationIssueType.ORPHAN_GROUNDING,
                operation,
                target,
                IssueMessageTemplates.ORPHAN_GROUNDING_FOREIGN,
                "grounding", grounding.name(),
                "groundingOwner", ownerName));
    }

    private static VerificationIssue issue(VerificationIssueType type, Operation operation,
                                           Device target, String template, String... keyValues) {
        return issue(type, operation, target.id(), target.name(), template, keyValues);
    }

    private static VerificationIssue issue(VerificationIssueType type, Operation operation,
                                           String deviceId, String deviceName,
                                           String template, String... keyValues) {
        String normativeRef = normativeRef(type);
        Map<String, String> values = new LinkedHashMap<>();
        values.put("operation", operation.id());
        values.put("device", deviceName);
        values.put("normativeRef", normativeRef);
        values.putAll(toMap(keyValues));
        String message = IssueMessageTemplates.render(template, values);
        return new VerificationIssue(
                type,
                operation.id(),
                deviceId,
                message,
                type.name(),
                normativeRef);
    }

    private static Map<String, String> toMap(String... keyValues) {
        if (keyValues.length % 2 != 0) {
            throw new IllegalArgumentException("Ожидались пары ключ-значение для шаблона сообщения");
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            result.put(keyValues[i], keyValues[i + 1]);
        }
        return result;
    }

    private static String deviceName(NetworkModel model, String deviceId) {
        return model.deviceById(deviceId).map(Device::name).orElse(deviceId);
    }

    private static String deviceTypeName(DeviceType type) {
        return switch (type) {
            case BREAKER -> "выключатель";
            case DISCONNECTOR -> "разъединитель";
            case GROUNDING_SWITCH -> "заземляющий нож";
            case PORTABLE_GROUNDING -> "переносное заземление";
        };
    }

    private static String controlPlaceName(ControlPlace place) {
        return switch (place) {
            case LOCAL -> "местное";
            case REMOTE -> "дистанционное";
        };
    }

    private static String allowedControlPlaces(Device target) {
        StringJoiner joiner = new StringJoiner(", ");
        for (ControlPlace place : ControlPlace.values()) {
            if (target.controlPlaces().contains(place)) {
                joiner.add(controlPlaceName(place));
            }
        }
        return joiner.length() == 0 ? "не заданы" : joiner.toString();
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
