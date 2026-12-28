package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Запрос на создание задачи на переключение (свободный текст или заявка). */
@Schema(description = "Запрос на создание задачи на переключение (свободный текст или заявка).")
public record CreateTaskRequest(
        @Schema(description = "Идентификатор подстанции из справочника.", example = "1",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1) Long substationId,
        @Schema(description = "Текст задачи или содержание заявки.", example = "Вывести в ремонт Т-1",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 4000) String text) {
}
