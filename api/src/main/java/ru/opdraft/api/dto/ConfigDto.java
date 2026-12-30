package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Флаги доступности ИИ-контура и SCADA-интеграции для фронтенда. */
@Schema(description = "Флаги доступности ИИ-контура и SCADA-интеграции для фронтенда.")
public record ConfigDto(
        @Schema(description = "Доступен ли ИИ-контур генерации черновиков.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        boolean aiAvailable,
        @Schema(description = "Доступна ли SCADA-интеграция.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        boolean scadaAvailable,
        @Schema(description = "Ручной режим: ИИ-контур недоступен, но создание и проверка бланка работают.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        boolean manualMode) {
}
