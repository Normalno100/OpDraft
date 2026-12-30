package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ru.opdraft.core.verifier.RuleSeverity;
import ru.opdraft.core.verifier.VerificationIssueType;

/** Замечание детерминированного верификатора. */
@Schema(description = "Замечание детерминированного верификатора.")
public record VerificationIssueDto(
        @Schema(description = "Тип замечания.", requiredMode = Schema.RequiredMode.REQUIRED)
        VerificationIssueType type,
        @Schema(description = "Идентификатор операции, к которой относится замечание.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String operationId,
        @Schema(description = "Идентификатор аппарата.", requiredMode = Schema.RequiredMode.REQUIRED)
        String deviceId,
        @Schema(description = "Человекочитаемое описание с указанием, что исправить.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String message,
        @Schema(description = "Идентификатор правила или замечания.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String ruleId,
        @Schema(description = "Ссылка на нормативный пункт.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String normativeRef,
        @Schema(description = "Серьёзность замечания.", requiredMode = Schema.RequiredMode.REQUIRED)
        RuleSeverity severity) {
}
