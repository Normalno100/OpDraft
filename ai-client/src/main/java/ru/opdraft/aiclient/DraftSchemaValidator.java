package ru.opdraft.aiclient;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.InputFormat;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;

import java.util.Comparator;
import java.util.List;

/**
 * Детерминированная проверка ответа ИИ-контура по JSON Schema draft-07
 * {@code SwitchingBlankDraft}.
 *
 * <p>Класс не обращается к LLM, сети или БД: схема передаётся в конструктор
 * (в приложении — тот же ресурс, что используется для guided decoding vLLM),
 * вход — строка JSON или {@link JsonNode}. Результат — список нарушений схемы;
 * пустой список означает, что черновик прошёл проверку по схеме без замечаний.
 */
public final class DraftSchemaValidator {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final JsonSchema schema;

    public DraftSchemaValidator(String schemaJson) {
        this.schema = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7)
                .getSchema(schemaJson, InputFormat.JSON);
    }

    /** Проверяет JSON-текст черновика по схеме; пустой список — замечаний по схеме нет. */
    public List<SchemaViolation> validate(String draftJson) {
        if (draftJson == null || draftJson.isBlank()) {
            return List.of(new SchemaViolation("", "Пустой JSON черновика"));
        }
        try {
            return validate(objectMapper.readTree(draftJson));
        } catch (JsonProcessingException e) {
            return List.of(new SchemaViolation("", "Некорректный JSON: " + e.getOriginalMessage()));
        }
    }

    /** Проверяет разобранное JSON-дерево черновика по схеме. */
    public List<SchemaViolation> validate(JsonNode draftNode) {
        if (draftNode == null) {
            return List.of(new SchemaViolation("", "Отсутствует JSON черновика"));
        }
        return schema.validate(draftNode).stream()
                .map(DraftSchemaValidator::toViolation)
                .sorted(Comparator.comparing(SchemaViolation::pointer)
                        .thenComparing(SchemaViolation::message))
                .toList();
    }

    private static SchemaViolation toViolation(ValidationMessage message) {
        String pointer = message.getInstanceLocation() == null
                ? "" : message.getInstanceLocation().toString();
        return new SchemaViolation(pointer, message.getMessage());
    }

    /** Нарушение JSON-схемы черновика с путём до поля. */
    public record SchemaViolation(String pointer, String message) {
    }
}
