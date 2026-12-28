package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Запрос на отклонение бланка с указанием причины. */
@Schema(description = "Запрос на отклонение бланка с указанием причины.")
public record RejectBlankRequest(
        @Schema(description = "Причина отклонения бланка.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 2000) String reason) {
}
