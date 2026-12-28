package ru.opdraft.api.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import ru.opdraft.api.security.TestJwtConfiguration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет синхронность зафиксированной спецификации
 * {@code docs/openapi/opdraft-api.yaml} и фактического REST-контракта,
 * генерируемого springdoc по контроллерам и DTO.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "opdraft.seed.enabled=false")
@Testcontainers
@org.springframework.context.annotation.Import(TestJwtConfiguration.class)
class OpenApiContractSyncTest {

    /** Схемы ошибок документируются вручную и не выводятся springdoc из сигнатур. */
    private static final Set<String> YAML_ONLY_SCHEMAS = Set.of("Problem", "ProblemFieldError");

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private TestRestTemplate rest;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void generatedContractMatchesDocumentedSpecification() throws Exception {
        ResponseEntity<String> response = rest.getForEntity("/v3/api-docs", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode generated = objectMapper.readTree(response.getBody());

        Path specPath = resolveSpecPath();
        ObjectMapper yamlMapper = new ObjectMapper(new YAMLFactory());
        JsonNode documented = yamlMapper.readTree(Files.readString(specPath));

        assertThat(generated.path("openapi").asText()).startsWith("3.0.");
        assertThat(documented.path("openapi").asText()).startsWith("3.0.");
        assertThat(generated.path("info").path("title").asText())
                .isEqualTo(documented.path("info").path("title").asText());
        assertThat(generated.path("info").path("version").asText())
                .isEqualTo(documented.path("info").path("version").asText());
        assertThat(canonicalSecuritySchemes(generated))
                .isEqualTo(canonicalSecuritySchemes(documented));
        assertThat(canonicalGlobalSecurity(generated))
                .isEqualTo(canonicalGlobalSecurity(documented));

        Map<String, String> generatedOperations = canonicalOperations(generated);
        Map<String, String> documentedOperations = canonicalOperations(documented);
        assertThat(documentedOperations.keySet())
                .as("Набор эндпоинтов/методов в docs/openapi/opdraft-api.yaml и в коде")
                .isEqualTo(generatedOperations.keySet());
        for (Map.Entry<String, String> entry : generatedOperations.entrySet()) {
            assertThat(documentedOperations.get(entry.getKey()))
                    .as("Контракт операции " + entry.getKey())
                    .isEqualTo(entry.getValue());
        }

        Map<String, ObjSchema> generatedSchemas = canonicalSchemas(generated);
        Map<String, ObjSchema> documentedSchemas = canonicalSchemas(documented);
        Set<String> missingInDocs = new TreeSet<>(generatedSchemas.keySet());
        missingInDocs.removeAll(documentedSchemas.keySet());
        assertThat(missingInDocs)
                .as("Схемы, генерируемые springdoc, отсутствуют в docs/openapi/opdraft-api.yaml")
                .isEmpty();
        Set<String> missingInCode = new TreeSet<>(documentedSchemas.keySet());
        missingInCode.removeAll(generatedSchemas.keySet());
        missingInCode.removeAll(YAML_ONLY_SCHEMAS);
        assertThat(missingInCode)
                .as("Схемы из docs/openapi/opdraft-api.yaml отсутствуют в коде")
                .isEmpty();
        for (Map.Entry<String, ObjSchema> entry : generatedSchemas.entrySet()) {
            assertThat(documentedSchemas.get(entry.getKey()))
                    .as("Схема " + entry.getKey() + " в docs/openapi/opdraft-api.yaml")
                    .isEqualTo(entry.getValue());
        }
    }

    private static Path resolveSpecPath() {
        Path fromModule = Path.of("..", "docs", "openapi", "opdraft-api.yaml");
        if (Files.exists(fromModule)) {
            return fromModule.normalize();
        }
        Path fromRoot = Path.of("docs", "openapi", "opdraft-api.yaml");
        if (Files.exists(fromRoot)) {
            return fromRoot;
        }
        throw new IllegalStateException("Не найден docs/openapi/opdraft-api.yaml");
    }

    private static Map<String, String> canonicalOperations(JsonNode spec) {
        Map<String, String> result = new TreeMap<>();
        JsonNode paths = spec.path("paths");
        for (Iterator<String> pathNames = paths.fieldNames(); pathNames.hasNext(); ) {
            String path = pathNames.next();
            JsonNode pathItem = paths.get(path);
            for (Iterator<String> methods = pathItem.fieldNames(); methods.hasNext(); ) {
                String method = methods.next();
                if (!Set.of("get", "post", "put", "patch", "delete").contains(method)) {
                    continue;
                }
                JsonNode operation = pathItem.get(method);
                String key = method.toUpperCase() + " " + path;
                result.put(key, canonicalOperation(spec, operation));
            }
        }
        return result;
    }

    private static String canonicalOperation(JsonNode spec, JsonNode op) {
        StringBuilder sb = new StringBuilder();
        sb.append("operationId=").append(op.path("operationId").asText()).append('\n');
        List<String> tags = new ArrayList<>();
        op.path("tags").forEach(tag -> tags.add(tag.asText()));
        tags.sort(String::compareTo);
        sb.append("tags=").append(tags).append('\n');

        List<String> params = new ArrayList<>();
        for (JsonNode rawParam : op.path("parameters")) {
            JsonNode param = resolveRef(spec, rawParam);
            params.add(param.path("in").asText() + ":" + param.path("name").asText()
                    + ":required=" + param.path("required").asBoolean(false)
                    + ":schema=" + canonicalSchema(param.path("schema")));
        }
        params.sort(String::compareTo);
        sb.append("params=").append(params).append('\n');

        JsonNode requestBody = op.path("requestBody");
        if (!requestBody.isMissingNode() && !requestBody.isNull()) {
            requestBody = resolveRef(spec, requestBody);
            sb.append("requestBody=required:").append(requestBody.path("required").asBoolean(false))
                    .append(":content=").append(canonicalContent(requestBody.path("content")))
                    .append('\n');
        } else {
            sb.append("requestBody=none\n");
        }

        // Сравниваем только успешные ответы: блоки ошибок (4xx) документируются
        // в YAML и могут быть шире, чем автоматически выводимые springdoc.
        Map<String, String> success = new TreeMap<>();
        JsonNode responses = op.path("responses");
        for (Iterator<String> codes = responses.fieldNames(); codes.hasNext(); ) {
            String code = codes.next();
            if (code.startsWith("2")) {
                JsonNode response = resolveRef(spec, responses.get(code));
                success.put(code, canonicalContent(response.path("content")));
            }
        }
        sb.append("success=").append(success).append('\n');
        return sb.toString();
    }

    private static String canonicalContent(JsonNode content) {
        JsonNode json = content.path("application/json");
        if (json.isMissingNode()) {
            return "none";
        }
        return canonicalSchema(json.path("schema"));
    }

    private static String canonicalSchema(JsonNode schema) {
        if (schema == null || schema.isMissingNode() || schema.isNull()) {
            return "none";
        }
        if (schema.has("$ref")) {
            return "ref:" + schema.get("$ref").asText();
        }
        StringBuilder sb = new StringBuilder();
        sb.append("type=").append(schema.path("type").asText(""));
        if (schema.has("format")) {
            sb.append(";format=").append(schema.get("format").asText());
        }
        if (schema.has("enum")) {
            List<String> values = new ArrayList<>();
            schema.get("enum").forEach(v -> values.add(v.asText()));
            sb.append(";enum=").append(values);
        }
        if (schema.has("items")) {
            sb.append(";items={").append(canonicalSchema(schema.get("items"))).append('}');
        }
        if (schema.has("properties")) {
            Map<String, String> properties = new TreeMap<>();
            for (Iterator<String> names = schema.get("properties").fieldNames(); names.hasNext(); ) {
                String name = names.next();
                properties.put(name, canonicalSchema(schema.get("properties").get(name)));
            }
            sb.append(";properties=").append(properties);
        }
        if (schema.has("required")) {
            List<String> required = new ArrayList<>();
            schema.get("required").forEach(v -> required.add(v.asText()));
            required.sort(String::compareTo);
            sb.append(";required=").append(required);
        }
        return sb.toString();
    }

    private static Map<String, ObjSchema> canonicalSchemas(JsonNode spec) {
        Map<String, ObjSchema> result = new TreeMap<>();
        JsonNode schemas = spec.path("components").path("schemas");
        for (Iterator<String> names = schemas.fieldNames(); names.hasNext(); ) {
            String name = names.next();
            result.put(name, canonicalObjectSchema(schemas.get(name)));
        }
        return result;
    }

    private static ObjSchema canonicalObjectSchema(JsonNode schema) {
        Map<String, String> properties = new TreeMap<>();
        JsonNode props = schema.path("properties");
        for (Iterator<String> names = props.fieldNames(); names.hasNext(); ) {
            String name = names.next();
            properties.put(name, canonicalSchema(props.get(name)));
        }
        List<String> required = new ArrayList<>();
        schema.path("required").forEach(v -> required.add(v.asText()));
        required.sort(String::compareTo);
        String enumValues = schema.has("enum") ? schema.get("enum").toString() : null;
        return new ObjSchema(properties, required, enumValues);
    }

    private static Map<String, String> canonicalSecuritySchemes(JsonNode spec) {
        Map<String, String> result = new TreeMap<>();
        JsonNode schemes = spec.path("components").path("securitySchemes");
        for (Iterator<String> names = schemes.fieldNames(); names.hasNext(); ) {
            String name = names.next();
            JsonNode scheme = schemes.get(name);
            result.put(name, scheme.path("type").asText() + ":" + scheme.path("scheme").asText()
                    + ":" + scheme.path("bearerFormat").asText());
        }
        return result;
    }

    private static List<String> canonicalGlobalSecurity(JsonNode spec) {
        List<String> result = new ArrayList<>();
        for (JsonNode item : spec.path("security")) {
            List<String> names = new ArrayList<>();
            item.fieldNames().forEachRemaining(names::add);
            names.sort(String::compareTo);
            result.add(names.toString());
        }
        return result;
    }

    private static JsonNode resolveRef(JsonNode spec, JsonNode node) {
        if (node == null || !node.has("$ref")) {
            return node;
        }
        String ref = node.get("$ref").asText();
        if (!ref.startsWith("#/")) {
            throw new IllegalArgumentException("Неподдерживаемая ссылка: " + ref);
        }
        JsonNode current = spec;
        for (String part : ref.substring(2).split("/")) {
            current = current.path(part);
        }
        if (current.isMissingNode()) {
            throw new IllegalArgumentException("Не разрешена ссылка: " + ref);
        }
        return current;
    }

    private record ObjSchema(Map<String, String> properties, List<String> required, String enumValues) {
        ObjSchema {
            properties = new LinkedHashMap<>(properties);
        }
    }
}
