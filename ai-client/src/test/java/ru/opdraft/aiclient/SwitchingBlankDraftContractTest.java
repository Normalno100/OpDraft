package ru.opdraft.aiclient;

import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.fasterxml.jackson.databind.introspect.BeanPropertyDefinition;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import ru.opdraft.core.model.ControlPlace;
import ru.opdraft.core.model.DeviceState;
import ru.opdraft.core.model.OperationType;

import java.io.InputStream;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CI-проверка синхронности единственного артефакта контракта
 * {@code docs/contract/switching-blank-draft.schema.json} с Java/Jackson-моделью
 * и настройкой guided decoding vLLM, а также проверка валидного черновика
 * guardrails-валидатором схемы без замечаний.
 */
class SwitchingBlankDraftContractTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String SCHEMA_FILE = "switching-blank-draft.schema.json";
    private static final String CLASSPATH_SCHEMA = "contract/" + SCHEMA_FILE;

    @Test
    void docsContractContainsSingleJsonSchemaArtifact() throws Exception {
        Path contractDir = projectRoot().resolve("docs").resolve("contract");
        assertThat(contractDir).isDirectory();
        try (Stream<Path> entries = Files.list(contractDir)) {
            List<String> names = entries.map(path -> path.getFileName().toString())
                    .sorted()
                    .toList();
            assertThat(names).containsExactly(SCHEMA_FILE);
        }
        assertThat(projectRoot().resolve("ai").resolve("vllm").resolve("schemas")).doesNotExist();
    }

    @Test
    void classpathSchemaIsByteIdenticalToDocsContract() throws Exception {
        byte[] docsBytes = Files.readAllBytes(contractPath());
        byte[] classpathBytes;
        try (InputStream in = new ClassPathResource(CLASSPATH_SCHEMA).getInputStream()) {
            classpathBytes = in.readAllBytes();
        }
        assertThat(classpathBytes).isEqualTo(docsBytes);
        assertThat(MAPPER.readTree(classpathBytes)).isEqualTo(MAPPER.readTree(docsBytes));
    }

    @Test
    void schemaPropertiesRequiredAndTypesMatchJavaJacksonModel() throws Exception {
        JsonNode schema = MAPPER.readTree(Files.readString(contractPath(), StandardCharsets.UTF_8));
        assertThat(schema.path("$schema").asText()).isEqualTo("http://json-schema.org/draft-07/schema#");
        assertThat(schema.path("title").asText()).isEqualTo("SwitchingBlankDraft");
        assertThat(schema.path("additionalProperties").isBoolean()).isTrue();
        assertThat(schema.path("additionalProperties").asBoolean()).isFalse();

        assertRecordMatchesSchema(schema, SwitchingBlankDraft.class);

        JsonNode definitions = schema.path("definitions");
        assertThat(fieldNames(definitions)).containsExactlyInAnyOrder("Operation", "AmbiguousEntity");
        assertRecordMatchesSchema(definitions.path("Operation"), GeneratedOperation.class);
        assertRecordMatchesSchema(definitions.path("AmbiguousEntity"), AmbiguousEntity.class);
    }

    @Test
    void schemaEnumsMatchJavaDomainEnumsAndAiSource() throws Exception {
        JsonNode schema = MAPPER.readTree(Files.readString(contractPath(), StandardCharsets.UTF_8));
        JsonNode operation = schema.path("definitions").path("Operation").path("properties");

        assertThat(enumValues(operation.path("type")))
                .containsExactlyInAnyOrderElementsOf(names(OperationType.values()));
        assertThat(enumValues(operation.path("controlPlace")))
                .containsExactlyInAnyOrderElementsOf(names(ControlPlace.values()));
        assertThat(enumValues(operation.path("state")))
                .containsExactlyInAnyOrderElementsOf(names(DeviceState.values()));
        assertThat(enumValues(operation.path("source")))
                .containsExactly(GeneratedOperation.SOURCE_AI);

        assertThat(operation.path("controlPlace").path("enum").toString()).contains("null");
        assertThat(operation.path("state").path("enum").toString()).contains("null");
        assertThat(operation.path("type").path("enum").toString()).doesNotContain("null");
    }

    @Test
    void validDraftPassesGuardrailSchemaWithoutIssues() throws Exception {
        String validDraft = validDraftJson();
        DraftSchemaValidator validator = schemaValidator();

        List<DraftSchemaValidator.SchemaViolation> violations = validator.validate(validDraft);
        assertThat(violations).isEmpty();

        SwitchingBlankDraft parsed = MAPPER.readValue(validDraft, SwitchingBlankDraft.class);
        assertThat(parsed.operations()).hasSize(2);
        assertThat(parsed.confidence()).isEqualTo(0.93);
        assertThat(parsed.ambiguousEntities()).isEmpty();

        String serializedByJackson = MAPPER.writeValueAsString(parsed);
        assertThat(validator.validate(serializedByJackson))
                .as("Черновик, сериализованный Jackson, должен проходить проверку по схеме")
                .isEmpty();
    }

    @Test
    void invalidDraftsProduceSchemaViolations() throws Exception {
        DraftSchemaValidator validator = schemaValidator();

        String emptyOperations = """
                {"operations":[],"confidence":0.9,"ambiguous_entities":[]}""";
        assertThat(validator.validate(emptyOperations)).isNotEmpty();

        String unknownProperty = validDraftJson().replaceFirst("\\{", "{\"extra\":true,");
        assertThat(validator.validate(unknownProperty)).isNotEmpty();

        String missingRequired = """
                {"operations":[{"id":"op-1","type":"DISCONNECT","targetDeviceId":"dev:Ввод 1",
                 "groundingId":null,"controlPlace":null,"groupName":null,"state":null,
                 "source":"AI","note":null,"confidence":0.9}]}""";
        assertThat(validator.validate(missingRequired))
                .anyMatch(v -> v.message().toLowerCase().contains("confidence"));

        String invalidEnum = validDraftJson().replace("\"CHECK_POSITION\"", "\"TELEPORT\"");
        assertThat(validator.validate(invalidEnum)).isNotEmpty();

        String confidenceOutOfRange = validDraftJson().replace("\"confidence\": 0.93", "\"confidence\": 1.2");
        assertThat(validator.validate(confidenceOutOfRange)).isNotEmpty();

        String tooLongId = validDraftJson().replace("\"op-1\"", "\"" + "x".repeat(65) + "\"");
        assertThat(validator.validate(tooLongId)).isNotEmpty();
    }

    @Test
    void strictJacksonRejectsUnknownProperties() throws Exception {
        String withUnknown = validDraftJson().replaceFirst("\\{", "{\"extra\":true,");
        assertThatThrownBy(() -> MAPPER.readValue(withUnknown, SwitchingBlankDraft.class))
                .isInstanceOf(UnrecognizedPropertyException.class)
                .hasMessageContaining("extra");
    }

    @Test
    void guidedDecodingConfigUsesDocsContractArtifact() throws Exception {
        Path root = projectRoot();
        assertThat(AiClientConfiguration.SCHEMA_RESOURCE).isEqualTo("classpath:" + CLASSPATH_SCHEMA);

        String compose = Files.readString(root.resolve("docker-compose.yml"), StandardCharsets.UTF_8);
        assertThat(compose).contains("./docs/contract:/schemas:ro");

        String aiInfra = Files.readString(root.resolve("docs").resolve("ai-infra.md"), StandardCharsets.UTF_8);
        assertThat(aiInfra).contains("docs/contract/" + SCHEMA_FILE);
    }

    private static DraftSchemaValidator schemaValidator() throws Exception {
        return new DraftSchemaValidator(Files.readString(contractPath(), StandardCharsets.UTF_8));
    }

    private static String validDraftJson() {
        return """
                {
                  "operations": [
                    {
                      "id": "op-1",
                      "type": "CHECK_POSITION",
                      "targetDeviceId": "dev:Ввод 1",
                      "groundingId": null,
                      "controlPlace": "REMOTE",
                      "groupName": "Подготовка",
                      "state": null,
                      "source": "AI",
                      "note": "Проверить положение",
                      "confidence": 0.95
                    },
                    {
                      "id": "op-2",
                      "type": "GROUND",
                      "targetDeviceId": "dev:Ввод 1",
                      "groundingId": "gnd:ЗН-1",
                      "controlPlace": "LOCAL",
                      "groupName": "Основные операции",
                      "state": "OPEN",
                      "source": "AI",
                      "note": null,
                      "confidence": 0.91
                    }
                  ],
                  "confidence": 0.93,
                  "ambiguous_entities": []
                }
                """;
    }

    private static void assertRecordMatchesSchema(JsonNode schema, Class<?> recordType) {
        assertThat(recordType.isRecord()).as(recordType.getName() + " должен быть record").isTrue();
        assertThat(schema.path("additionalProperties").asBoolean()).isFalse();

        JavaType javaType = MAPPER.constructType(recordType);
        BeanDescription description = MAPPER.getSerializationConfig().introspect(javaType);
        Map<String, BeanPropertyDefinition> jacksonProperties = description.findProperties().stream()
                .collect(Collectors.toMap(BeanPropertyDefinition::getName, p -> p));

        assertThat(jacksonProperties)
                .as("Каждый компонент record должен быть Jackson-свойством")
                .hasSize(recordType.getRecordComponents().length);

        JsonNode properties = schema.path("properties");
        assertThat(fieldNames(properties))
                .containsExactlyInAnyOrderElementsOf(jacksonProperties.keySet());
        assertThat(textArray(schema.path("required")))
                .containsExactlyInAnyOrderElementsOf(jacksonProperties.keySet());

        for (RecordComponent component : recordType.getRecordComponents()) {
            BeanPropertyDefinition property = jacksonProperties.values().stream()
                    .filter(candidate -> candidate.getAccessor() != null
                            && candidate.getAccessor().getName().equals(component.getAccessor().getName()))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError(
                            "Нет Jackson-свойства для компонента " + component.getName()));
            JsonNode propertySchema = properties.path(property.getName());
            assertThat(propertySchema.isObject())
                    .as("Свойство %s отсутствует в схеме", property.getName())
                    .isTrue();
            assertThat(schemaTypes(propertySchema))
                    .as("Тип свойства %s не соответствует Java-типу %s",
                            property.getName(), component.getGenericType())
                    .contains(expectedJsonType(property.getPrimaryType().getRawClass()));
        }
    }

    private static List<String> fieldNames(JsonNode node) {
        List<String> names = new ArrayList<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private static List<String> enumValues(JsonNode propertySchema) {
        assertThat(propertySchema.path("enum").isArray())
                .as("У свойства %s должен быть enum", propertySchema)
                .isTrue();
        List<String> values = new ArrayList<>();
        propertySchema.path("enum").forEach(item -> {
            if (item.isTextual()) {
                values.add(item.asText());
            }
        });
        return values;
    }

    private static List<String> textArray(JsonNode array) {
        assertThat(array.isArray()).isTrue();
        List<String> values = new ArrayList<>();
        array.forEach(item -> values.add(item.asText()));
        return values;
    }

    private static List<String> schemaTypes(JsonNode propertySchema) {
        JsonNode type = propertySchema.path("type");
        if (type.isTextual()) {
            return List.of(type.asText());
        }
        List<String> types = new ArrayList<>();
        if (type.isArray()) {
            type.forEach(item -> types.add(item.asText()));
        }
        return types;
    }

    private static String expectedJsonType(Class<?> javaType) {
        if (List.class.isAssignableFrom(javaType)) {
            return "array";
        }
        if (javaType == String.class || javaType.isEnum()) {
            return "string";
        }
        if (javaType == Double.class || javaType == double.class
                || javaType == Integer.class || javaType == int.class
                || javaType == Long.class || javaType == long.class) {
            return "number";
        }
        if (javaType == Boolean.class || javaType == boolean.class) {
            return "boolean";
        }
        return "object";
    }

    private static List<String> names(Enum<?>[] values) {
        return Arrays.stream(values).map(Enum::name).toList();
    }

    private static Path contractPath() {
        return projectRoot().resolve("docs").resolve("contract").resolve(SCHEMA_FILE);
    }

    private static Path projectRoot() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            if (Files.isDirectory(current.resolve("docs").resolve("contract"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Не найден корень проекта с docs/contract");
    }
}
