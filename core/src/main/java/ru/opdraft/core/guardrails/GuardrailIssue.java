package ru.opdraft.core.guardrails;

import ru.opdraft.core.verifier.RuleSeverity;

/**
 * Одно замечание guardrails с человекочитаемым сообщением, идентификатором
 * правила и нормативной ссылкой. Уходит в UI (детализация) и аудит-журнал.
 */
public record GuardrailIssue(
        GuardrailIssueType type,
        String operationId,
        String deviceId,
        String message,
        String ruleId,
        String normativeRef,
        RuleSeverity severity) {

    public GuardrailIssue {
        if (type == null) {
            throw new IllegalArgumentException("type не может быть null");
        }
        message = requireNonBlank(message, "message");
        ruleId = requireNonBlank(ruleId, "ruleId");
        normativeRef = requireNonBlank(normativeRef, "normativeRef");
        if (severity == null) {
            throw new IllegalArgumentException("severity не может быть null");
        }
        operationId = trimToNull(operationId);
        deviceId = trimToNull(deviceId);
    }

    /** Конструктор замечания-ошибки (ERROR). */
    public GuardrailIssue(GuardrailIssueType type,
                          String operationId,
                          String deviceId,
                          String message,
                          String ruleId,
                          String normativeRef) {
        this(type, operationId, deviceId, message, ruleId, normativeRef, RuleSeverity.ERROR);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " не может быть пустым");
        }
        return value.trim();
    }
}
