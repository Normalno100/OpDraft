package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Запрос на отметку исполнения одной операции бланка. */
@Schema(description = "Запрос на отметку исполнения одной операции бланка.")
public record ExecutionUpdateRequest(
        @Schema(description = "Идентификатор операции в бланке.", example = "op-1",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 64) String operationId,
        @Schema(description = "Новая отметка исполнения операции.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull Boolean executed,
        @Schema(description = "Комментарий к отметке исполнения.")
        @Size(max = 1000) String comment) {
}
