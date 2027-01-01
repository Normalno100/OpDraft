package ru.opdraft.aiclient;

/** Неоднозначная сущность, которую модель не стала угадывать. */
public record AmbiguousEntity(
        String text,
        String operationId,
        String reason) {
}
