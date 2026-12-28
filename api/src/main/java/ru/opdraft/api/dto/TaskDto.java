package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** Задача на переключение, созданная оператором. */
@Schema(description = "Задача на переключение, созданная оператором.")
public record TaskDto(
        @Schema(description = "Идентификатор задачи.", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Идентификатор подстанции.", requiredMode = Schema.RequiredMode.REQUIRED)
        Long substationId,
        @Schema(description = "Текст задачи или содержание заявки.", requiredMode = Schema.RequiredMode.REQUIRED)
        String text,
        @Schema(description = "Идентификатор созданного черновика бланка, если есть.")
        Long blankId,
        @Schema(description = "Пользователь, создавший задачу.", requiredMode = Schema.RequiredMode.REQUIRED)
        String createdBy,
        @Schema(description = "Время создания задачи.", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt) {
}
