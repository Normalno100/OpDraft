package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ru.opdraft.core.model.ControlPlace;
import ru.opdraft.core.model.DeviceState;
import ru.opdraft.core.model.OperationType;

/** Операция бланка в запросе на сохранение правок. */
@Schema(description = "Операция бланка в запросе на сохранение правок.")
public record BlankOperationRequest(
        @Schema(description = "Идентификатор операции в бланке.", example = "op-1",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 64) String id,
        @Schema(description = "Тип операции.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull OperationType type,
        @Schema(description = "Идентификатор аппарата или узла модели сети.", example = "dev:Ввод 1",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 255) String targetDeviceId,
        @Schema(description = "Идентификатор заземления; обязателен для GROUND и UNGROUND.")
        @Size(max = 255) String groundingId,
        @Schema(description = "Место управления операцией.")
        ControlPlace controlPlace,
        @Schema(description = "Группа операций для дерева редактора.", example = "Основные операции")
        @Size(max = 255) String groupName,
        @Schema(description = "Состояние аппарата после выполнения операции.")
        DeviceState state,
        @Schema(description = "Авторство операции: AI или HUMAN.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull OperationSource source,
        @Schema(description = "Примечание к операции.")
        @Size(max = 2000) String note) {
}
