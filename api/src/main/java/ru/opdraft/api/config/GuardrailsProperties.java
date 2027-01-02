package ru.opdraft.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import ru.opdraft.core.guardrails.GuardrailPolicy;
import ru.opdraft.core.guardrails.RequiredOperationRule;
import ru.opdraft.core.guardrails.RequiredOperationScope;
import ru.opdraft.core.model.BlankRole;
import ru.opdraft.core.model.ControlPlace;
import ru.opdraft.core.model.OperationType;
import ru.opdraft.core.verifier.RuleSeverity;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Конфигурация детерминированных guardrails (ТЗ §4): порог уверенности,
 * допустимые места управления по ролям и список обязательных операций.
 *
 * <p>Правила задаются данными в {@code application.yml} и передаются в ядро
 * как {@link GuardrailPolicy}; при отсутствии настроек используются значения
 * по умолчанию {@link GuardrailPolicy#defaults()}.
 */
@ConfigurationProperties(prefix = "opdraft.guardrails")
public class GuardrailsProperties {

    /** Порог уверенности, ниже которого черновик требует ручной правки. */
    private double confidenceThreshold = 0.6;

    /** Допустимые места управления по ролям; null — политика ядра по умолчанию. */
    private Map<BlankRole, List<ControlPlace>> allowedControlPlacesByRole;

    /** Обязательные операции; null — правила ядра по умолчанию, пустой список — отключены. */
    private List<RequiredOperationProperties> requiredOperations;

    public double getConfidenceThreshold() {
        return confidenceThreshold;
    }

    public void setConfidenceThreshold(double confidenceThreshold) {
        this.confidenceThreshold = confidenceThreshold;
    }

    public Map<BlankRole, List<ControlPlace>> getAllowedControlPlacesByRole() {
        return allowedControlPlacesByRole;
    }

    public void setAllowedControlPlacesByRole(Map<BlankRole, List<ControlPlace>> allowedControlPlacesByRole) {
        this.allowedControlPlacesByRole = allowedControlPlacesByRole;
    }

    public List<RequiredOperationProperties> getRequiredOperations() {
        return requiredOperations;
    }

    public void setRequiredOperations(List<RequiredOperationProperties> requiredOperations) {
        this.requiredOperations = requiredOperations;
    }

    /** Преобразует свойства Spring в доменную политику ядра (данные, не ветвления в коде). */
    public GuardrailPolicy toPolicy() {
        GuardrailPolicy defaults = GuardrailPolicy.defaults();

        Map<BlankRole, Set<ControlPlace>> roles = new EnumMap<>(BlankRole.class);
        if (allowedControlPlacesByRole == null) {
            for (Map.Entry<BlankRole, Set<ControlPlace>> entry
                    : defaults.allowedControlPlacesByRole().entrySet()) {
                roles.put(entry.getKey(), new LinkedHashSet<>(entry.getValue()));
            }
        } else {
            for (Map.Entry<BlankRole, List<ControlPlace>> entry : allowedControlPlacesByRole.entrySet()) {
                Set<ControlPlace> places = new LinkedHashSet<>();
                if (entry.getValue() != null) {
                    places.addAll(entry.getValue());
                }
                roles.put(entry.getKey(), places);
            }
        }

        List<RequiredOperationRule> rules = new ArrayList<>();
        if (requiredOperations == null) {
            rules.addAll(defaults.requiredOperations());
        } else {
            for (RequiredOperationProperties rule : requiredOperations) {
                rules.add(rule.toRule());
            }
        }
        return new GuardrailPolicy(confidenceThreshold, roles, rules);
    }

    /** Описание одного правила обязательной операции в конфигурации. */
    public static class RequiredOperationProperties {

        private String ruleId;
        private String description;
        private OperationType requiredType;
        private OperationType targetType;
        private RequiredOperationScope scope = RequiredOperationScope.SAME_DEVICE;
        private RuleSeverity severity = RuleSeverity.ERROR;
        private String normativeRef;

        public String getRuleId() {
            return ruleId;
        }

        public void setRuleId(String ruleId) {
            this.ruleId = ruleId;
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }

        public OperationType getRequiredType() {
            return requiredType;
        }

        public void setRequiredType(OperationType requiredType) {
            this.requiredType = requiredType;
        }

        public OperationType getTargetType() {
            return targetType;
        }

        public void setTargetType(OperationType targetType) {
            this.targetType = targetType;
        }

        public RequiredOperationScope getScope() {
            return scope;
        }

        public void setScope(RequiredOperationScope scope) {
            this.scope = scope;
        }

        public RuleSeverity getSeverity() {
            return severity;
        }

        public void setSeverity(RuleSeverity severity) {
            this.severity = severity;
        }

        public String getNormativeRef() {
            return normativeRef;
        }

        public void setNormativeRef(String normativeRef) {
            this.normativeRef = normativeRef;
        }

        RequiredOperationRule toRule() {
            return new RequiredOperationRule(
                    ruleId,
                    description,
                    requiredType,
                    targetType,
                    scope == null ? RequiredOperationScope.SAME_DEVICE : scope,
                    severity == null ? RuleSeverity.ERROR : severity,
                    normativeRef);
        }
    }
}
