package ru.opdraft.aiclient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Неоднозначная сущность, которую модель не стала угадывать. */
@JsonIgnoreProperties(ignoreUnknown = false)
public record AmbiguousEntity(
        String text,
        String operationId,
        String reason) {
}
