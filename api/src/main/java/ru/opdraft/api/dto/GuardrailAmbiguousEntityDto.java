package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Неоднозначная сущность, которую LLM не стала угадывать. */
@Schema(description = "Неоднозначная сущность черновика ИИ-контура.")
public record GuardrailAmbiguousEntityDto(
        @Schema(description = "Фрагмент текста или наименование оборудования.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String text,
        @Schema(description = "Идентификатор связанной операции черновика, если есть.")
        String operationId,
        @Schema(description = "Причина неоднозначности для оператора.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String reason) {
}
