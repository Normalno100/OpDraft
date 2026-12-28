package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Детализация ошибки по полю запроса или операции. */
@Schema(description = "Детализация ошибки по полю запроса или операции.")
public record ProblemFieldError(
        @Schema(description = "Имя поля или идентификатор операции.", requiredMode = Schema.RequiredMode.REQUIRED)
        String field,
        @Schema(description = "Человекочитаемое описание ошибки.", requiredMode = Schema.RequiredMode.REQUIRED)
        String message) {
}
