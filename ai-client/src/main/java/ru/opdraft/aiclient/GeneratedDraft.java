package ru.opdraft.aiclient;

import java.util.List;

/**
 * Черновик бланка, сгенерированный ИИ-контуром и прошедший проверку
 * JSON-контракта SwitchingBlankDraft.
 *
 * <p>{@code requiresManualEdit} выставляется по порогу уверенности и наличию
 * неоднозначных сущностей; углублённые guardrails (резолвинг сущностей,
 * обязательные операции) остаются детерминированным этапом ядра.
 */
public record GeneratedDraft(
        List<GeneratedOperation> operations,
        double confidence,
        List<AmbiguousEntity> ambiguousEntities,
        boolean requiresManualEdit) {

    public GeneratedDraft {
        operations = List.copyOf(operations);
        ambiguousEntities = List.copyOf(ambiguousEntities);
    }
}
