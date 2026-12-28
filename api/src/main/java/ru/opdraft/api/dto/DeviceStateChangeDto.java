package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ru.opdraft.core.model.DeviceState;

/** Предсказанное состояние аппарата после применения последовательности операций. */
@Schema(description = "Предсказанное состояние аппарата после применения последовательности операций.")
public record DeviceStateChangeDto(
        @Schema(description = "Идентификатор аппарата.", requiredMode = Schema.RequiredMode.REQUIRED)
        String deviceId,
        @Schema(description = "Состояние аппарата.", requiredMode = Schema.RequiredMode.REQUIRED)
        DeviceState state) {
}
