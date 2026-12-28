package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Запрос на утверждение бланка с электронной подписью. */
@Schema(description = "Запрос на утверждение бланка с электронной подписью.")
public record ApproveBlankRequest(
        @Schema(description = "Комментарий утверждающего.")
        @Size(max = 2000) String comment,
        @Schema(description = "Отпечаток/данные электронной подписи от провайдера ЭП.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 8192) String signature) {
}
