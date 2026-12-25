package ru.opdraft.core.verifier;

/** Факты контекста операции, доступные предикату правила блокировки. */
public enum RuleFact {
    TARGET_ID("target.id"),
    TARGET_NAME("target.name"),
    TARGET_TYPE("target.type"),
    TARGET_STATE("target.state"),
    TARGET_ENERGIZED("target.energized"),
    TARGET_HAS_APPLIED_GROUNDING("target.hasAppliedGrounding"),
    OPERATION_TYPE("operation.type"),
    GROUNDING_ID("grounding.id"),
    GROUNDING_TYPE("grounding.type"),
    GROUNDING_APPLIED("grounding.applied"),
    PRIOR_OPERATION_EXISTS("priorOperationExists");

    private final String jsonName;

    RuleFact(String jsonName) {
        this.jsonName = jsonName;
    }

    public String jsonName() {
        return jsonName;
    }

    public static RuleFact fromJsonName(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Имя факта не может быть пустым");
        }
        for (RuleFact fact : values()) {
            if (fact.jsonName.equals(value.trim())) {
                return fact;
            }
        }
        throw new IllegalArgumentException("Неизвестный факт предиката: '" + value + "'");
    }
}
