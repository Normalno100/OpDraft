package ru.opdraft.core.verifier;

import java.util.List;
import java.util.Map;

/**
 * Дерево предиката правила блокировки (см. {@code docs/blocking-rules.md}).
 *
 * <p>Узлы соответствуют JSON-представлению {@code predicate_json}:
 * {@code all}, {@code any}, {@code not} и {@code fact}.
 */
public sealed interface RulePredicate
        permits RulePredicate.All, RulePredicate.Any, RulePredicate.Not,
        RulePredicate.Equals, RulePredicate.In {

    record All(List<RulePredicate> conditions) implements RulePredicate {
        public All {
            conditions = RuleValidation.immutableList(conditions, "conditions");
        }
    }

    record Any(List<RulePredicate> conditions) implements RulePredicate {
        public Any {
            conditions = RuleValidation.immutableList(conditions, "conditions");
        }
    }

    record Not(RulePredicate condition) implements RulePredicate {
        public Not {
            condition = RuleValidation.requireNonNull(condition, "condition");
        }
    }

    record Equals(String fact, Map<String, Object> parameters, Object expected) implements RulePredicate {
        public Equals {
            fact = RuleValidation.requireNonBlank(fact, "fact");
            parameters = RuleValidation.immutableMap(parameters, "parameters");
        }
    }

    record In(String fact, Map<String, Object> parameters, List<Object> allowedValues) implements RulePredicate {
        public In {
            fact = RuleValidation.requireNonBlank(fact, "fact");
            parameters = RuleValidation.immutableMap(parameters, "parameters");
            allowedValues = RuleValidation.immutableList(allowedValues, "allowedValues");
        }
    }
}
