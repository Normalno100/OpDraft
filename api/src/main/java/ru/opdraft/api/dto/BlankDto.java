package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ru.opdraft.core.model.BlankStatus;

import java.time.Instant;
import java.util.List;

/** Бланк переключений с операциями, статусом и отчётом верификатора. */
@Schema(description = "Бланк переключений с операциями, статусом и отчётом верификатора.")
public record BlankDto(
        @Schema(description = "Идентификатор бланка.", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Идентификатор задачи, из которой создан бланк.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long taskId,
        @Schema(description = "Идентификатор подстанции.", requiredMode = Schema.RequiredMode.REQUIRED)
        Long substationId,
        @Schema(description = "Текущий статус бланка.", requiredMode = Schema.RequiredMode.REQUIRED)
        BlankStatus status,
        @Schema(description = "Версия бланка для оптимистичной блокировки.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        long version,
        @Schema(description = "Последовательность операций бланка.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<BlankOperationDto> operations,
        @Schema(description = "Последний отчёт верификатора, если проверка выполнялась.")
        VerificationReportDto verification,
        @Schema(description = "Результат детерминированных guardrails черновика ИИ-контура, если он создавался ИИ.")
        GuardrailResultDto guardrail,
        @Schema(description = "Признак необходимости ручной правки черновика.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        boolean requiresManualEdit,
        @Schema(description = "Пользователь, создавший бланк.", requiredMode = Schema.RequiredMode.REQUIRED)
        String createdBy,
        @Schema(description = "Время создания бланка.", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt,
        @Schema(description = "Время последнего изменения бланка.", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant updatedAt) {
}
