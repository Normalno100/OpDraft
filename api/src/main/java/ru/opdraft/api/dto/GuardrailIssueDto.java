package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ru.opdraft.core.guardrails.GuardrailIssueType;
import ru.opdraft.core.verifier.RuleSeverity;

/** Замечание детерминированных guardrails черновика ИИ-контура. */
@Schema(description = "Замечание детерминированных guardrails черновика ИИ-контура.")
public record GuardrailIssueDto(
        @Schema(description = "Тип замечания.", requiredMode = Schema.RequiredMode.REQUIRED)
        GuardrailIssueType type,
        @Schema(description = "Идентификатор операции черновика, если замечание к ней относится.")
        String operationId,
        @Schema(description = "Идентификатор аппарата, если замечание к нему относится.")
        String deviceId,
        @Schema(description = "Человекочитаемое описание замечания с указанием, что исправить.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String message,
        @Schema(description = "Идентификатор правила guardrails.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String ruleId,
        @Schema(description = "Ссылка на нормативный пункт или требование ТЗ.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String normativeRef,
        @Schema(description = "Серьёзность замечания.", requiredMode = Schema.RequiredMode.REQUIRED)
        RuleSeverity severity) {
}
