package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Запрос на сохранение операций бланка (правки человека или ИИ). */
@Schema(description = "Запрос на сохранение операций бланка (правки человека или ИИ).")
public record SaveOperationsRequest(
        @Schema(description = "Ожидаемая версия бланка для оптимистичной блокировки; "
                + "при несовпадении с текущей возвращается 409 VERSION_CONFLICT.",
                nullable = true)
        Long version,
        @Schema(description = "Полная последовательность операций бланка.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 500) List<@Valid BlankOperationRequest> operations) {
}
