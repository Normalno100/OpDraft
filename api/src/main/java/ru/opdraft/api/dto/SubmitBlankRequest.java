package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/** Запрос на отправку бланка на согласование. */
@Schema(description = "Запрос на отправку бланка на согласование.")
public record SubmitBlankRequest(
        @Schema(description = "Комментарий к отправке на согласование.")
        @Size(max = 2000) String comment) {
}
