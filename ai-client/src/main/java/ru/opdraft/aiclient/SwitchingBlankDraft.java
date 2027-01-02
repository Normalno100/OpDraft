package ru.opdraft.aiclient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Java/Jackson-модель единственного JSON-контракта ИИ-контура — схемы
 * {@code docs/contract/switching-blank-draft.schema.json}.
 *
 * <p>Поля, типы, обязательность и значения enum синхронизированы со схемой;
 * неизвестные свойства запрещены ({@code additionalProperties: false}),
 * а проверка синхронности выполняется тестом {@code SwitchingBlankDraftContractTest}
 * в CI.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record SwitchingBlankDraft(
        List<GeneratedOperation> operations,
        Double confidence,
        @JsonProperty("ambiguous_entities") List<AmbiguousEntity> ambiguousEntities) {
}
