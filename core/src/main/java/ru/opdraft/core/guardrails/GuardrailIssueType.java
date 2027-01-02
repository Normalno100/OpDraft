package ru.opdraft.core.guardrails;

/** Тип замечания детерминированных guardrails черновика ИИ-контура. */
public enum GuardrailIssueType {
    SCHEMA_VIOLATION,
    DUPLICATE_OPERATION_ID,
    UNKNOWN_DEVICE,
    AMBIGUOUS_DEVICE,
    UNKNOWN_GROUNDING,
    AMBIGUOUS_GROUNDING,
    MISSING_GROUNDING,
    CONTROL_PLACE_NOT_ALLOWED_FOR_DEVICE,
    CONTROL_PLACE_NOT_ALLOWED_FOR_ROLE,
    MISSING_REQUIRED_OPERATION,
    LOW_CONFIDENCE,
    AMBIGUOUS_ENTITIES
}
