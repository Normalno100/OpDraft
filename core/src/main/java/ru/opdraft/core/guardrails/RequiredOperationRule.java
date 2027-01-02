package ru.opdraft.core.guardrails;

import ru.opdraft.core.model.OperationType;
import ru.opdraft.core.verifier.RuleSeverity;

/**
 * Конфигурируемое правило обязательных операций (данные, не ветвление в коде).
 * Например: перед {@code GROUND} для того же аппарата должна выполняться
 * {@code CHECK_ABSENT_VOLTAGE}.
 */
public record RequiredOperationRule(
        String ruleId,
        String description,
        OperationType requiredType,
        OperationType targetType,
        RequiredOperationScope scope,
        RuleSeverity severity,
        String normativeRef) {

    public RequiredOperationRule {
        ruleId = requireNonBlank(ruleId, "ruleId");
        description = requireNonBlank(description, "description");
        if (requiredType == null) {
            throw new IllegalArgumentException("requiredType не может быть null");
        }
        if (targetType == null) {
            throw new IllegalArgumentException("targetType не может быть null");
        }
        if (scope == null) {
            throw new IllegalArgumentException("scope не может быть null");
        }
        if (severity == null) {
            throw new IllegalArgumentException("severity не может быть null");
        }
        normativeRef = requireNonBlank(normativeRef, "normativeRef");
    }

    public RequiredOperationRule(String ruleId,
                                 String description,
                                 OperationType requiredType,
                                 OperationType targetType,
                                 RequiredOperationScope scope,
                                 String normativeRef) {
        this(ruleId, description, requiredType, targetType, scope, RuleSeverity.ERROR, normativeRef);
    }

    public boolean appliesTo(OperationType operationType) {
        return targetType == operationType;
    }

    private static String requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " не может быть пустым");
        }
        return value.trim();
    }
}
