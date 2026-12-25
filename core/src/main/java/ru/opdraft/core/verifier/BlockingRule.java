package ru.opdraft.core.verifier;

import ru.opdraft.core.model.OperationType;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Правило блокировки как данные (строка таблицы {@code blocking_rules}).
 *
 * <p>Правило не содержит кода проверки: оно состоит из режима, набора типов
 * операций и декларативного предиката над фактами модели сети и последовательности.
 */
public record BlockingRule(
        String ruleId,
        String description,
        RuleSeverity severity,
        String normativeRef,
        BlockingRuleMode mode,
        Set<OperationType> operationTypes,
        RulePredicate condition) {

    public BlockingRule {
        ruleId = RuleValidation.requireNonBlank(ruleId, "ruleId");
        description = RuleValidation.requireNonBlank(description, "description");
        severity = RuleValidation.requireNonNull(severity, "severity");
        normativeRef = RuleValidation.requireNonBlank(normativeRef, "normativeRef");
        mode = RuleValidation.requireNonNull(mode, "mode");
        operationTypes = immutableTypes(operationTypes);
        condition = RuleValidation.requireNonNull(condition, "condition");
    }

    /** Пустой набор типов означает, что правило применимо к любому типу операции. */
    public boolean appliesTo(OperationType operationType) {
        return operationTypes.isEmpty() || operationTypes.contains(operationType);
    }

    private static Set<OperationType> immutableTypes(Set<OperationType> values) {
        RuleValidation.requireNonNull(values, "operationTypes");
        Set<OperationType> copy = new LinkedHashSet<>();
        for (OperationType type : values) {
            copy.add(RuleValidation.requireNonNull(type, "operationTypes[]"));
        }
        return java.util.Collections.unmodifiableSet(copy);
    }
}
