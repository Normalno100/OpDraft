package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ru.opdraft.core.model.BlankStatus;

import java.time.Instant;

/** Запись архива выполненных бланков. */
@Schema(description = "Запись архива выполненных бланков.")
public record ArchiveItemDto(
        @Schema(description = "Идентификатор бланка.", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Идентификатор подстанции.", requiredMode = Schema.RequiredMode.REQUIRED)
        Long substationId,
        @Schema(description = "Наименование подстанции.", requiredMode = Schema.RequiredMode.REQUIRED)
        String substationName,
        @Schema(description = "Краткое описание задачи/бланка.", requiredMode = Schema.RequiredMode.REQUIRED)
        String title,
        @Schema(description = "Статус бланка.", requiredMode = Schema.RequiredMode.REQUIRED)
        BlankStatus status,
        @Schema(description = "Автор бланка.", requiredMode = Schema.RequiredMode.REQUIRED)
        String createdBy,
        @Schema(description = "Время завершения/архивации бланка.", format = "date-time")
        Instant completedAt,
        @Schema(description = "Фрагмент содержимого бланка, совпавший с поисковым запросом.")
        String snippet) {
}
