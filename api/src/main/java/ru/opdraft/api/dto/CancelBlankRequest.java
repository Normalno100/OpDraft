package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/** Запрос на отмену (отзыв) бланка заявителем. */
@Schema(description = "Запрос на отмену (отзыв) бланка заявителем.")
public record CancelBlankRequest(
        @Schema(description = "Комментарий к отмене бланка.")
        @Size(max = 2000) String comment) {
}
