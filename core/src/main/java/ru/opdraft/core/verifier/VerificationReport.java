package ru.opdraft.core.verifier;

import java.util.List;

/**
 * Результат детерминированной верификации последовательности переключений.
 *
 * <p>Контракт между {@code core} (верификатор), {@code api} (DTO/RFC 7807)
 * и {@code ai-client} (guardrails сверяют извлечённую LLM операцию с этим
 * отчётом). Верификатор вызывается ДО любого доверия к выводу ИИ.
 */
public record VerificationReport(boolean passed, List<String> violations) {

    public VerificationReport {
        violations = List.copyOf(violations);
    }

    public static VerificationReport ok() {
        return new VerificationReport(true, List.of());
    }

    public static VerificationReport failed(List<String> violations) {
        return new VerificationReport(false, violations);
    }
}
