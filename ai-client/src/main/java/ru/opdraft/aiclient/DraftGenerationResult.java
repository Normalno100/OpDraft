package ru.opdraft.aiclient;

import java.time.Duration;

/**
 * Результат вызова инференса вместе с сырым ответом и длительностью
 * (для журнала аудита вызовов LLM).
 */
public record DraftGenerationResult(
        GeneratedDraft draft,
        String rawResponse,
        Duration duration) {
}
