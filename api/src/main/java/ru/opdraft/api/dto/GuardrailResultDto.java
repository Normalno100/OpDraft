package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Детализация результата детерминированных guardrails черновика ИИ-контура. */
@Schema(description = "Результат детерминированных guardrails черновика ИИ-контура.")
public record GuardrailResultDto(
        @Schema(description = "Истина, если черновик принят guardrails (ошибок нет).",
                requiredMode = Schema.RequiredMode.REQUIRED)
        boolean accepted,
        @Schema(description = "Признак необходимости ручной правки черновика.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        boolean requiresManualEdit,
        @Schema(description = "Уверенность модели в черновике.")
        Double confidence,
        @Schema(description = "Замечания guardrails.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<GuardrailIssueDto> issues,
        @Schema(description = "Неоднозначные сущности из ответа модели.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<GuardrailAmbiguousEntityDto> ambiguousEntities) {
}
