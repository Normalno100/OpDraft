package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ru.opdraft.core.model.ControlPlace;
import ru.opdraft.core.model.DeviceState;
import ru.opdraft.core.model.OperationType;

import java.time.Instant;

/** Операция бланка с отметкой авторства и исполнения. */
@Schema(description = "Операция бланка с отметкой авторства и исполнения.")
public record BlankOperationDto(
        @Schema(description = "Идентификатор операции в бланке.", requiredMode = Schema.RequiredMode.REQUIRED)
        String id,
        @Schema(description = "Тип операции.", requiredMode = Schema.RequiredMode.REQUIRED)
        OperationType type,
        @Schema(description = "Идентификатор аппарата или узла модели сети.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String targetDeviceId,
        @Schema(description = "Идентификатор заземления для GROUND и UNGROUND.")
        String groundingId,
        @Schema(description = "Место управления операцией.")
        ControlPlace controlPlace,
        @Schema(description = "Группа операций для дерева редактора.")
        String groupName,
        @Schema(description = "Состояние аппарата после выполнения операции.")
        DeviceState state,
        @Schema(description = "Авторство операции: AI или HUMAN.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        OperationSource source,
        @Schema(description = "Примечание к операции.")
        String note,
        @Schema(description = "Признак выполнения операции при исполнении.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        boolean executed,
        @Schema(description = "Время отметки исполнения.", format = "date-time")
        Instant executedAt,
        @Schema(description = "Пользователь, отметивший исполнение.")
        String executedBy) {
}
