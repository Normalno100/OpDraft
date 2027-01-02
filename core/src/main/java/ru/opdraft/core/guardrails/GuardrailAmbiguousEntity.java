package ru.opdraft.core.guardrails;

/** Неоднозначная сущность из ответа LLM ({@code ambiguous_entities}). */
public record GuardrailAmbiguousEntity(
        String text,
        String operationId,
        String reason) {

    public GuardrailAmbiguousEntity {
        text = requireNonBlank(text, "text");
        reason = requireNonBlank(reason, "reason");
        if (operationId != null) {
            operationId = operationId.trim();
            if (operationId.isEmpty()) {
                operationId = null;
            }
        }
    }

    private static String requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " не может быть пустым");
        }
        return value.trim();
    }
}
