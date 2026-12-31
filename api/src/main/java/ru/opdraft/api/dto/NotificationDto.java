package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** Уведомление блока уведомлений дашборда. */
@Schema(description = "Уведомление дашборда о бланке или черновике.")
public record NotificationDto(
        @Schema(description = "Стабильный идентификатор уведомления.", requiredMode = Schema.RequiredMode.REQUIRED)
        String id,
        @Schema(description = "Тип уведомления.", requiredMode = Schema.RequiredMode.REQUIRED)
        NotificationType type,
        @Schema(description = "Заголовок уведомления.", requiredMode = Schema.RequiredMode.REQUIRED)
        String title,
        @Schema(description = "Текст уведомления.", requiredMode = Schema.RequiredMode.REQUIRED)
        String message,
        @Schema(description = "Идентификатор связанного бланка.", requiredMode = Schema.RequiredMode.REQUIRED)
        Long blankId,
        @Schema(description = "Идентификатор связанной задачи.", nullable = true)
        Long taskId,
        @Schema(description = "Время события уведомления.", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt) {
}
