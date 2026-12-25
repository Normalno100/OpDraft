package ru.opdraft.core.verifier;

/**
 * Одно замечание верификатора. Содержит человекочитаемое сообщение,
 * идентификатор сработавшего правила и ссылку на нормативный пункт.
 */
public record VerificationIssue(
        VerificationIssueType type,
        String operationId,
        String deviceId,
        String message,
        String ruleId,
        String normativeRef) {

    public VerificationIssue {
        if (type == null) {
            throw new IllegalArgumentException("type не может быть null");
        }
        operationId = requireNonBlank(operationId, "operationId");
        deviceId = requireNonBlank(deviceId, "deviceId");
        message = requireNonBlank(message, "message");
        ruleId = requireNonBlank(ruleId, "ruleId");
        normativeRef = requireNonBlank(normativeRef, "normativeRef");
    }

    private static String requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " не может быть пустым");
        }
        return value;
    }
}
