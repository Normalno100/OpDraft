package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Ответ об ошибке в формате RFC 7807 (application/problem+json). */
@Schema(name = "Problem", description = "Ошибка в формате RFC 7807 (application/problem+json).")
public record ProblemDto(
        @Schema(description = "URI-reference типа ошибки.", format = "uri-reference",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String type,
        @Schema(description = "Краткое название ошибки.", requiredMode = Schema.RequiredMode.REQUIRED)
        String title,
        @Schema(description = "HTTP-статус ответа.", type = "integer", format = "int32",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Integer status,
        @Schema(description = "Человекочитаемое описание ошибки.", requiredMode = Schema.RequiredMode.REQUIRED)
        String detail,
        @Schema(description = "URI запроса, вызвавшего ошибку.", format = "uri-reference")
        String instance,
        @Schema(description = "Код ошибки домена.")
        String code,
        @Schema(description = "Детализация по полям/операциям.")
        List<ProblemFieldError> errors) {
}
