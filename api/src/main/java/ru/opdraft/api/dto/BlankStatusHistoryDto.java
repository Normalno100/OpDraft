package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ru.opdraft.core.model.BlankStatus;

import java.time.Instant;

/** Запись ленты истории статусов бланка переключений. */
@Schema(description = "Запись ленты истории статусов бланка переключений.")
public record BlankStatusHistoryDto(
        @Schema(description = "Идентификатор записи истории.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Исходный статус бланка.")
        BlankStatus fromStatus,
        @Schema(description = "Новый статус бланка.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        BlankStatus toStatus,
        @Schema(description = "Выполненный переход.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String transition,
        @Schema(description = "Комментарий к переходу.")
        String comment,
        @Schema(description = "Автор перехода.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String changedBy,
        @Schema(description = "Время перехода.", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant changedAt) {
}
