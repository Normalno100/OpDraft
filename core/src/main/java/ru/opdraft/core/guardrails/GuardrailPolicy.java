package ru.opdraft.core.guardrails;

import ru.opdraft.core.model.BlankRole;
import ru.opdraft.core.model.ControlPlace;
import ru.opdraft.core.model.OperationType;
import ru.opdraft.core.verifier.RuleSeverity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Конфигурация детерминированных guardrails: порог уверенности,
 * допустимые места управления по ролям и список обязательных операций.
 * Передаётся данными, чтобы правила не были зашиты в код проверки.
 */
public record GuardrailPolicy(
        double confidenceThreshold,
        Map<BlankRole, Set<ControlPlace>> allowedControlPlacesByRole,
        List<RequiredOperationRule> requiredOperations) {

    public GuardrailPolicy {
        if (Double.isNaN(confidenceThreshold) || Double.isInfinite(confidenceThreshold)
                || confidenceThreshold < 0 || confidenceThreshold > 1) {
            throw new IllegalArgumentException(
                    "confidenceThreshold должен быть в диапазоне 0..1: " + confidenceThreshold);
        }
        Map<BlankRole, Set<ControlPlace>> roles = new EnumMap<>(BlankRole.class);
        if (allowedControlPlacesByRole != null) {
            for (Map.Entry<BlankRole, Set<ControlPlace>> entry : allowedControlPlacesByRole.entrySet()) {
                if (entry.getKey() == null) {
                    throw new IllegalArgumentException("allowedControlPlacesByRole не может содержать null-роль");
                }
                Set<ControlPlace> places = entry.getValue() == null ? Set.of() : entry.getValue();
                Set<ControlPlace> copy = new LinkedHashSet<>();
                for (ControlPlace place : places) {
                    if (place == null) {
                        throw new IllegalArgumentException(
                                "allowedControlPlacesByRole не может содержать null-место управления");
                    }
                    copy.add(place);
                }
                roles.put(entry.getKey(), Collections.unmodifiableSet(copy));
            }
        }
        allowedControlPlacesByRole = Collections.unmodifiableMap(roles);
        List<RequiredOperationRule> rules = new ArrayList<>();
        if (requiredOperations != null) {
            for (RequiredOperationRule rule : requiredOperations) {
                if (rule == null) {
                    throw new IllegalArgumentException("requiredOperations не может содержать null");
                }
                rules.add(rule);
            }
        }
        requiredOperations = List.copyOf(rules);
    }

    /** Допустимо ли место управления хотя бы для одной из ролей пользователя. */
    public boolean allowsRole(Set<BlankRole> roles, ControlPlace controlPlace) {
        if (controlPlace == null) {
            return true;
        }
        if (roles == null || roles.isEmpty()) {
            return false;
        }
        for (BlankRole role : roles) {
            Set<ControlPlace> allowed = allowedControlPlacesByRole.get(role);
            if (allowed != null && allowed.contains(controlPlace)) {
                return true;
            }
        }
        return false;
    }

    /** Политика пилотной подстанции по ТЗ §4. */
    public static GuardrailPolicy defaults() {
        Map<BlankRole, Set<ControlPlace>> allowed = new EnumMap<>(BlankRole.class);
        allowed.put(BlankRole.OPERATOR, Set.of(ControlPlace.LOCAL, ControlPlace.REMOTE));
        allowed.put(BlankRole.DISPATCHER, Set.of(ControlPlace.REMOTE));
        allowed.put(BlankRole.ENGINEER, Set.of(ControlPlace.LOCAL, ControlPlace.REMOTE));
        allowed.put(BlankRole.ADMIN, Set.of(ControlPlace.LOCAL, ControlPlace.REMOTE));
        List<RequiredOperationRule> rules = List.of(new RequiredOperationRule(
                "GUARDRAIL-CHECK-ABSENT-VOLTAGE-BEFORE-GROUND",
                "Перед наложением заземления необходимо проверить отсутствие напряжения",
                OperationType.CHECK_ABSENT_VOLTAGE,
                OperationType.GROUND,
                RequiredOperationScope.SAME_DEVICE,
                RuleSeverity.ERROR,
                "ПОТЭЭ, приказ Минтруда России № 903н, п. 6.2 — перед наложением заземления "
                        + "проверяют отсутствие напряжения"));
        return new GuardrailPolicy(0.6, allowed, rules);
    }
}
