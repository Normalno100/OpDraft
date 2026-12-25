package ru.opdraft.core.verifier;

import ru.opdraft.core.model.Conductor;
import ru.opdraft.core.model.Device;
import ru.opdraft.core.model.DeviceState;
import ru.opdraft.core.model.DeviceType;
import ru.opdraft.core.model.Grounding;
import ru.opdraft.core.model.NetworkModel;
import ru.opdraft.core.model.Operation;
import ru.opdraft.core.model.OperationType;
import ru.opdraft.core.model.TopologyEdge;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Детерминированный верификатор бланка переключений.
 *
 * <p>Чистая функция: последовательно применяет операции к неизменяемой копии
 * модели сети (сам снимок не мутируется) и накапливает замечания. Не обращается
 * к БД, сети, файлам, системному времени и LLM.
 */
public final class SwitchingVerifier {

    /**
     * Проверяет последовательность операций относительно снимка модели сети.
     *
     * <p>Механически неприменимые операции (неизвестный аппарат, чужое/неизвестное
     * заземление) не изменяют модели-копии. Операции, нарушающие доменные правила
     * (заземление под напряжением, разрыв нагрузки разъединителем и т. п.),
     * фиксируются замечанием и применяются к копии, чтобы последующие шаги
     * проверялись относительно фактически запланированного состояния.
     */
    public VerificationReport verify(NetworkModel snapshot, List<Operation> sequence) {
        if (snapshot == null) {
            throw new IllegalArgumentException("snapshot не может быть null");
        }
        if (sequence == null) {
            throw new IllegalArgumentException("sequence не может быть null");
        }

        List<VerificationIssue> issues = new ArrayList<>();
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

            switch (operation.type()) {
                case CONNECT -> current = applyConnect(current, target, operation, issues);
                case DISCONNECT -> current = applyDisconnect(current, target, operation, issues);
                case GROUND -> current = applyGround(current, target, operation, issues);
                case UNGROUND -> current = applyUnground(current, target, operation, issues);
                case CHECK_ABSENT_VOLTAGE, CHECK_LOCKOUT, HANG_SIGN, NOTIFY_DISPATCHER, CHECK_POSITION ->
                        current = current.apply(operation);
            }
        }
        return new VerificationReport(issues);
    }

    private NetworkModel applyConnect(NetworkModel current, Device target,
                                      Operation operation, List<VerificationIssue> issues) {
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
        if (hasAppliedGrounding(current, target.id())) {
            issues.add(orderViolation(operation, target,
                    "Включение аппарата '" + target.name() + "' с наложенным заземлением запрещено"));
        }
        return current.apply(operation);
    }

    private NetworkModel applyDisconnect(NetworkModel current, Device target,
                                         Operation operation, List<VerificationIssue> issues) {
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
        if (target.type() != DeviceType.BREAKER && isDeviceEnergized(current, target.id())) {
            issues.add(issue(
                    VerificationIssueType.LOAD_BREAK,
                    operation,
                    target.id(),
                    "Отключение аппарата '" + target.name() + "' типа " + target.type()
                            + " под нагрузкой: разъединяющий аппарат не предназначен для разрыва тока нагрузки"));
        }
        return current.apply(operation);
    }

    private NetworkModel applyGround(NetworkModel current, Device target,
                                     Operation operation, List<VerificationIssue> issues) {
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
        if (isDeviceEnergized(current, target.id())) {
            issues.add(issue(
                    VerificationIssueType.ENERGIZED_GROUNDING,
                    operation,
                    target.id(),
                    "Наложение заземления '" + grounding.name() + "' на аппарат '"
                            + target.name() + "' под напряжением"));
        }
        return current.apply(operation);
    }

    private NetworkModel applyUnground(NetworkModel current, Device target,
                                       Operation operation, List<VerificationIssue> issues) {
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
        if (isDeviceEnergized(current, target.id())) {
            issues.add(orderViolation(operation, target,
                    "Снятие заземления '" + grounding.name() + "' с аппарата '"
                            + target.name() + "' под напряжением"));
        }
        return current.apply(operation);
    }

    private static boolean hasAppliedGrounding(NetworkModel model, String deviceId) {
        return model.groundingsOfDevice(deviceId).stream().anyMatch(Grounding::applied);
    }

    /**
     * Аппарат считается находящимся под напряжением, если хотя бы один связанный
     * с ним проводник достижим от активного источника питания через замкнутые
     * последовательные аппараты.
     */
    private static boolean isDeviceEnergized(NetworkModel model, String deviceId) {
        Set<String> conductorIds = new TreeSet<>();
        for (Conductor conductor : model.conductors()) {
            if (conductor.nodeIds().contains(deviceId)) {
                conductorIds.add(conductor.id());
            }
        }
        for (TopologyEdge edge : model.topologyEdges()) {
            if (edge.deviceId().equals(deviceId)) {
                conductorIds.add(edge.fromConductorId());
                conductorIds.add(edge.toConductorId());
            }
        }
        for (String conductorId : conductorIds) {
            if (model.isEnergized(conductorId)) {
                return true;
            }
        }
        return false;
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
        };
    }
}
