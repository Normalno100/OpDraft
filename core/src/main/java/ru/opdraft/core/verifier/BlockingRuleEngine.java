package ru.opdraft.core.verifier;

import ru.opdraft.core.model.Device;
import ru.opdraft.core.model.Grounding;
import ru.opdraft.core.model.NetworkModel;
import ru.opdraft.core.model.Operation;
import ru.opdraft.core.model.OperationType;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Детерминированный движок вычисления декларативных правил блокировки. */
final class BlockingRuleEngine {

    private BlockingRuleEngine() {
    }

    static void evaluate(List<BlockingRule> rules, NetworkModel model, Device target,
                         Operation operation, List<Operation> priorApplied,
                         List<VerificationIssue> issues) {
        for (BlockingRule rule : rules) {
            if (!rule.appliesTo(operation.type())) {
                continue;
            }
            boolean matched = evaluate(rule.condition(), model, target, operation, priorApplied);
            if (rule.mode() == BlockingRuleMode.FORBID && matched) {
                issues.add(ruleIssue(rule, target, operation));
            } else if (rule.mode() == BlockingRuleMode.REQUIRE && !matched) {
                issues.add(ruleIssue(rule, target, operation));
            }
        }
    }

    private static VerificationIssue ruleIssue(BlockingRule rule, Device target, Operation operation) {
        boolean forbidden = rule.mode() == BlockingRuleMode.FORBID;
        VerificationIssueType type = forbidden
                ? VerificationIssueType.BLOCKING_RULE_VIOLATION
                : VerificationIssueType.MISSED_PREREQUISITE;
        String template = forbidden
                ? IssueMessageTemplates.BLOCKING_RULE_VIOLATION
                : IssueMessageTemplates.MISSED_PREREQUISITE;
        Map<String, String> values = new LinkedHashMap<>();
        values.put("operation", operation.id());
        values.put("device", target.name());
        values.put("normativeRef", rule.normativeRef());
        values.put("ruleId", rule.ruleId());
        values.put("ruleDescription", rule.description());
        String message = IssueMessageTemplates.render(template, values);
        return new VerificationIssue(
                type,
                operation.id(),
                target.id(),
                message,
                rule.ruleId(),
                rule.normativeRef(),
                rule.severity());
    }

    private static boolean evaluate(RulePredicate predicate, NetworkModel model, Device target,
                                    Operation operation, List<Operation> priorApplied) {
        return switch (predicate) {
            case RulePredicate.All all -> all.conditions().stream()
                    .allMatch(condition -> evaluate(condition, model, target, operation, priorApplied));
            case RulePredicate.Any any -> any.conditions().stream()
                    .anyMatch(condition -> evaluate(condition, model, target, operation, priorApplied));
            case RulePredicate.Not not -> !evaluate(not.condition(), model, target, operation, priorApplied);
            case RulePredicate.Equals eq -> valuesEqual(
                    resolveFact(eq.fact(), eq.parameters(), model, target, operation, priorApplied),
                    eq.expected());
            case RulePredicate.In in -> {
                Object actual = resolveFact(in.fact(), in.parameters(), model, target, operation, priorApplied);
                yield in.allowedValues().stream().anyMatch(value -> valuesEqual(actual, value));
            }
        };
    }

    private static Object resolveFact(String factName, Map<String, Object> parameters,
                                      NetworkModel model, Device target,
                                      Operation operation, List<Operation> priorApplied) {
        RuleFact fact = RuleFact.fromJsonName(factName);
        return switch (fact) {
            case TARGET_ID -> target.id();
            case TARGET_NAME -> target.name();
            case TARGET_TYPE -> target.type().name();
            case TARGET_STATE -> target.state().name();
            case TARGET_ENERGIZED -> NetworkStateQueries.isDeviceEnergized(model, target.id());
            case TARGET_HAS_APPLIED_GROUNDING -> NetworkStateQueries.hasAppliedGrounding(model, target.id());
            case OPERATION_TYPE -> operation.type().name();
            case GROUNDING_ID -> grounding(model, operation).map(Grounding::id).orElse(null);
            case GROUNDING_TYPE -> grounding(model, operation).map(grounding -> grounding.type().name()).orElse(null);
            case GROUNDING_APPLIED -> grounding(model, operation).map(Grounding::applied).orElse(null);
            case PRIOR_OPERATION_EXISTS -> priorOperationExists(parameters, operation, priorApplied);
        };
    }

    private static java.util.Optional<Grounding> grounding(NetworkModel model, Operation operation) {
        if (operation.groundingId() == null) {
            return java.util.Optional.empty();
        }
        return model.groundingById(operation.groundingId());
    }

    private static boolean priorOperationExists(Map<String, Object> parameters, Operation current,
                                                List<Operation> priorApplied) {
        Set<String> types = parseOperationTypes(parameters.get("operationTypes"));
        boolean sameTarget = parseBoolean(parameters.get("sameTarget"), false);
        for (Operation prior : priorApplied) {
            boolean typeMatches = types.isEmpty() || types.contains(prior.type().name());
            boolean targetMatches = !sameTarget || prior.targetDeviceId().equals(current.targetDeviceId());
            if (typeMatches && targetMatches) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> parseOperationTypes(Object raw) {
        Set<String> result = new HashSet<>();
        if (raw == null) {
            return result;
        }
        if (raw instanceof String value) {
            result.add(validateOperationType(value));
            return result;
        }
        if (raw instanceof Collection<?> values) {
            for (Object value : values) {
                if (!(value instanceof String text)) {
                    throw new IllegalArgumentException("operationTypes должен содержать строки");
                }
                result.add(validateOperationType(text));
            }
            return result;
        }
        throw new IllegalArgumentException("operationTypes должен быть строкой или массивом строк");
    }

    private static String validateOperationType(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("operationTypes не может содержать пустые значения");
        }
        return OperationType.valueOf(value.trim()).name();
    }

    private static boolean parseBoolean(Object raw, boolean defaultValue) {
        if (raw == null) {
            return defaultValue;
        }
        if (raw instanceof Boolean value) {
            return value;
        }
        if (raw instanceof String text) {
            return Boolean.parseBoolean(text.trim());
        }
        throw new IllegalArgumentException("sameTarget должен быть boolean");
    }

    private static boolean valuesEqual(Object actual, Object expected) {
        if (actual instanceof Number left && expected instanceof Number right) {
            return new BigDecimal(left.toString()).compareTo(new BigDecimal(right.toString())) == 0;
        }
        return Objects.equals(actual, expected);
    }
}
