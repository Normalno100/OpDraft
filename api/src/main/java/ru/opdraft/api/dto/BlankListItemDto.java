package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ru.opdraft.core.model.BlankStatus;

import java.time.Instant;

/** Краткая карточка бланка для дашборда и списков. */
@Schema(description = "Краткая карточка бланка переключений для дашборда.")
public record BlankListItemDto(
        @Schema(description = "Идентификатор бланка.", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Идентификатор задачи, по которой создан бланк.", requiredMode = Schema.RequiredMode.REQUIRED)
        Long taskId,
        @Schema(description = "Идентификатор подстанции.", requiredMode = Schema.RequiredMode.REQUIRED)
        Long substationId,
        @Schema(description = "Наименование подстанции.", requiredMode = Schema.RequiredMode.REQUIRED)
        String substationName,
        @Schema(description = "Заголовок бланка (текст задачи).", requiredMode = Schema.RequiredMode.REQUIRED)
        String title,
        @Schema(description = "Статус бланка.", requiredMode = Schema.RequiredMode.REQUIRED)
        BlankStatus status,
        @Schema(description = "Требуется ручная доработка черновика.", requiredMode = Schema.RequiredMode.REQUIRED)
        boolean requiresManualEdit,
        @Schema(description = "Автор бланка.", requiredMode = Schema.RequiredMode.REQUIRED)
        String createdBy,
        @Schema(description = "Время создания бланка.", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt,
        @Schema(description = "Время последнего изменения бланка.", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant updatedAt) {
}
