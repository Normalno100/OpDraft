package ru.opdraft.api.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ResourceLoader;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import ru.opdraft.api.entity.AuditEvent;
import ru.opdraft.api.repository.AuditEventRepository;
import ru.opdraft.api.repository.SubstationRepository;
import ru.opdraft.api.security.TestJwtConfiguration;
import ru.opdraft.api.security.TestJwtSupport;
import ru.opdraft.api.seed.SubstationSeedLoader;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Интеграционные тесты задачи 7.2: Spring AI клиент к vLLM через WireMock
 * внутри REST-сценария генерации черновика (успех, 503 AI_UNAVAILABLE,
 * circuit breaker и флаг доступности в GET /config).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "opdraft.seed.enabled=false",
                "opdraft.ai.available=true",
                "opdraft.ai.timeout=5s",
                "opdraft.ai.connect-timeout=1s",
                "opdraft.ai.circuit-breaker.sliding-window-size=2",
                "opdraft.ai.circuit-breaker.minimum-number-of-calls=2",
                "opdraft.ai.circuit-breaker.failure-rate-threshold=50",
                "opdraft.ai.circuit-breaker.wait-duration-in-open-state=60s"
        })
@Testcontainers
@Import(TestJwtConfiguration.class)
class AiDraftIntegrationTest {

    private static final String SEED_LOCATION = "classpath:seeds/pilot-substation.yaml";
    private static final String PILOT_SUBSTATION = "ПС-10 «Пилотная»";
    private static final String CHAT_PATH = "/v1/chat/completions";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final WireMockServer VLLM = new WireMockServer(options().dynamicPort());

    static {
        VLLM.start();
    }

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void externalProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("opdraft.ai.base-url", () -> "http://localhost:" + VLLM.port() + "/v1");
        registry.add("opdraft.ai.model", () -> "opdraft-llm");
        registry.add("opdraft.ai.api-key", () -> "test-key");
    }

    @AfterAll
    static void stopVllm() {
        VLLM.stop();
    }

    @Autowired
    private TestRestTemplate rest;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private SubstationSeedLoader seedLoader;
    @Autowired
    private ResourceLoader resourceLoader;
    @Autowired
    private SubstationRepository substationRepository;
    @Autowired
    private AuditEventRepository auditEventRepository;
    @Autowired
    private CircuitBreaker aiCircuitBreaker;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long pilotSubstationId;

    @BeforeEach
    void setUp() {
        rest.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        seedLoader.load(resourceLoader.getResource(SEED_LOCATION), "test-engineer");
        pilotSubstationId = substationRepository.findFirstByName(PILOT_SUBSTATION).orElseThrow().getId();
        aiCircuitBreaker.reset();
        VLLM.resetAll();
    }

    @Test
    void aiDraftIsGeneratedAndSavedWithAiSource() throws Exception {
        String draftJson = """
                {
                  "operations": [
                    {
                      "id": "op-ai-1",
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
                      "id": "op-ai-2",
                      "type": "DISCONNECT",
                      "targetDeviceId": "dev:Ввод 1",
                      "groundingId": null,
                      "controlPlace": "REMOTE",
                      "groupName": "Основные операции",
                      "state": "OPEN",
                      "source": "AI",
                      "note": null,
                      "confidence": 0.9
                    }
                  ],
                  "confidence": 0.92,
                  "ambiguous_entities": []
                }
                """;
        VLLM.stubFor(post(urlEqualTo(CHAT_PATH))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(completionBody(draftJson))));

        JsonNode configBefore = body(exchange(HttpMethod.GET, URI.create("/config"), "operator", null),
                HttpStatus.OK);
        assertThat(configBefore.get("aiAvailable").asBoolean()).isTrue();
        assertThat(configBefore.get("manualMode").asBoolean()).isFalse();

        long taskId = createTask("Вывести в ремонт ввод 1");
        JsonNode draft = body(exchange(HttpMethod.POST,
                URI.create("/tasks/" + taskId + "/draft"), "operator", null), HttpStatus.CREATED);

        assertThat(draft.get("status").asText()).isEqualTo("DRAFT");
        assertThat(draft.get("requiresManualEdit").asBoolean()).isFalse();
        JsonNode operations = draft.get("operations");
        assertThat(operations).hasSize(2);
        assertThat(operations.get(0).path("id").asText()).isEqualTo("op-ai-1");
        assertThat(operations.get(0).path("type").asText()).isEqualTo("CHECK_POSITION");
        assertThat(operations.get(0).path("source").asText()).isEqualTo("AI");
        assertThat(operations.get(1).path("id").asText()).isEqualTo("op-ai-2");
        assertThat(operations.get(1).path("state").asText()).isEqualTo("OPEN");
        assertThat(operations.get(1).path("groupName").asText()).isEqualTo("Основные операции");
        JsonNode guardrail = draft.get("guardrail");
        assertThat(guardrail.path("accepted").asBoolean()).isTrue();
        assertThat(guardrail.path("requiresManualEdit").asBoolean()).isFalse();
        assertThat(guardrail.path("confidence").asDouble()).isEqualTo(0.92);
        assertThat(guardrail.path("issues")).isEmpty();
        assertThat(guardrail.path("ambiguousEntities")).isEmpty();

        Long taskBlankId = jdbcTemplate.queryForObject(
                "SELECT blank_id FROM tasks WHERE id = ?", Long.class, taskId);
        assertThat(taskBlankId).isEqualTo(draft.get("id").asLong());

        List<AuditEvent> taskEvents =
                auditEventRepository.findByEntityTypeAndEntityIdOrderByTimestampAsc("TASK", taskId);
        assertThat(taskEvents)
                .extracting(AuditEvent::getAction)
                .contains("AI_DRAFT_GENERATED", "TASK_DRAFT_CREATED");
        AuditEvent llmEvent = taskEvents.stream()
                .filter(event -> "AI_DRAFT_GENERATED".equals(event.getAction()))
                .findFirst()
                .orElseThrow();
        assertThat(llmEvent.getActor()).isEqualTo("operator");
        assertThat(llmEvent.getBeforeJson().path("model").asText()).isEqualTo("opdraft-llm");
        assertThat(llmEvent.getBeforeJson().path("promptVersion").asText())
                .isEqualTo("draft-generation_v1");
        assertThat(llmEvent.getBeforeJson().path("taskText").asText())
                .isEqualTo("Вывести в ремонт ввод 1");
        assertThat(llmEvent.getAfterJson().path("rawResponse").asText()).contains("op-ai-1");
        assertThat(llmEvent.getAfterJson().path("operationsCount").asInt()).isEqualTo(2);
        assertThat(llmEvent.getAfterJson().has("durationMs")).isTrue();
        assertThat(llmEvent.getAfterJson().path("guardrailResult").path("accepted").asBoolean()).isTrue();
        assertThat(llmEvent.getAfterJson().path("guardrailResult").path("issues")).isEmpty();

        VLLM.verify(1, postRequestedFor(urlEqualTo(CHAT_PATH)));
        assertThat(VLLM.getAllServeEvents().get(0).getRequest().getBodyAsString())
                .contains("\"model\":\"opdraft-llm\"")
                .contains("\"response_format\"")
                .contains("\"switching_blank_draft\"")
                .contains("\"json_schema\"");
    }

    @Test
    void lowConfidenceDraftIsCreatedWithManualEditAndGuardrailDetails() throws Exception {
        String draftJson = """
                {
                  "operations": [
                    {
                      "id": "op-ai-1",
                      "type": "CHECK_POSITION",
                      "targetDeviceId": "Ввод 1",
                      "groundingId": null,
                      "controlPlace": null,
                      "groupName": null,
                      "state": null,
                      "source": "AI",
                      "note": null,
                      "confidence": 0.4
                    }
                  ],
                  "confidence": 0.5,
                  "ambiguous_entities": [
                    {"text": "Секция", "operationId": null, "reason": "несколько совпадений"}
                  ]
                }
                """;
        VLLM.stubFor(post(urlEqualTo(CHAT_PATH))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(completionBody(draftJson))));

        long taskId = createTask("Проверить положение ввода 1");
        JsonNode draft = body(exchange(HttpMethod.POST,
                URI.create("/tasks/" + taskId + "/draft"), "operator", null), HttpStatus.CREATED);

        assertThat(draft.get("requiresManualEdit").asBoolean()).isTrue();
        assertThat(draft.at("/operations/0/targetDeviceId").asText()).isEqualTo("dev:Ввод 1");

        JsonNode guardrail = draft.get("guardrail");
        assertThat(guardrail.path("accepted").asBoolean()).isTrue();
        assertThat(guardrail.path("requiresManualEdit").asBoolean()).isTrue();
        assertThat(guardrail.path("confidence").asDouble()).isEqualTo(0.5);
        assertThat(guardrail.path("issues")).isNotEmpty();
        List<String> ruleIds = new java.util.ArrayList<>();
        guardrail.path("issues").forEach(issue -> ruleIds.add(issue.path("ruleId").asText()));
        assertThat(ruleIds).contains(
                "GUARDRAIL_AMBIGUOUS_ENTITIES",
                "GUARDRAIL_CONFIDENCE_THRESHOLD",
                "GUARDRAIL_OPERATION_CONFIDENCE_THRESHOLD");
        guardrail.path("issues").forEach(issue -> {
            assertThat(issue.path("message").asText()).isNotBlank();
            assertThat(issue.path("normativeRef").asText()).isNotBlank();
            assertThat(issue.path("severity").asText()).isEqualTo("WARNING");
        });
        assertThat(guardrail.path("ambiguousEntities")).hasSize(1);
        assertThat(guardrail.at("/ambiguousEntities/0/text").asText()).isEqualTo("Секция");

        long blankId = draft.get("id").asLong();
        JsonNode stored = body(exchange(HttpMethod.GET, URI.create("/blanks/" + blankId),
                "operator", null), HttpStatus.OK);
        assertThat(stored.at("/guardrail/requiresManualEdit").asBoolean()).isTrue();
        assertThat(stored.at("/guardrail/confidence").asDouble()).isEqualTo(0.5);

        List<AuditEvent> taskEvents =
                auditEventRepository.findByEntityTypeAndEntityIdOrderByTimestampAsc("TASK", taskId);
        AuditEvent llmEvent = taskEvents.stream()
                .filter(event -> "AI_DRAFT_GENERATED".equals(event.getAction()))
                .findFirst()
                .orElseThrow();
        assertThat(llmEvent.getAfterJson().at("/guardrailResult/requiresManualEdit").asBoolean()).isTrue();
        assertThat(llmEvent.getAfterJson().at("/guardrailResult/issues").size()).isEqualTo(3);
        assertThat(taskEvents).extracting(AuditEvent::getAction)
                .contains("AI_DRAFT_GENERATED", "TASK_DRAFT_CREATED")
                .doesNotContain("AI_DRAFT_REJECTED");
    }

    @Test
    void unknownDeviceDraftIsRejectedWithProblemDetailsAndAudit() throws Exception {
        String draftJson = """
                {
                  "operations": [
                    {
                      "id": "op-ai-1",
                      "type": "CHECK_POSITION",
                      "targetDeviceId": "Несуществующий аппарат",
                      "groundingId": null,
                      "controlPlace": null,
                      "groupName": null,
                      "state": null,
                      "source": "AI",
                      "note": null,
                      "confidence": 0.9
                    }
                  ],
                  "confidence": 0.9,
                  "ambiguous_entities": []
                }
                """;
        VLLM.stubFor(post(urlEqualTo(CHAT_PATH))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(completionBody(draftJson))));

        long taskId = createTask("Проверить положение несуществующего аппарата");
        ResponseEntity<String> response = exchange(HttpMethod.POST,
                URI.create("/tasks/" + taskId + "/draft"), "operator", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(response.getHeaders().getContentType())
                .matches(type -> type.isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        JsonNode problem = objectMapper.readTree(response.getBody());
        assertThat(problem.get("status").asInt()).isEqualTo(422);
        assertThat(problem.get("code").asText()).isEqualTo("AI_DRAFT_REJECTED");
        assertThat(problem.get("detail").asText()).contains("Несуществующий аппарат");
        JsonNode error = problem.path("errors").get(0);
        assertThat(error.path("message").asText()).contains("Несуществующий аппарат");
        assertThat(error.path("ruleId").asText()).isEqualTo("GUARDRAIL_UNKNOWN_DEVICE");
        assertThat(error.path("normativeRef").asText()).isNotBlank();
        assertThat(error.path("type").asText()).isEqualTo("UNKNOWN_DEVICE");

        assertThat(jdbcTemplate.queryForObject(
                "SELECT blank_id FROM tasks WHERE id = ?", Long.class, taskId)).isNull();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM blanks WHERE task_id = ?", Long.class, taskId)).isZero();

        List<AuditEvent> taskEvents =
                auditEventRepository.findByEntityTypeAndEntityIdOrderByTimestampAsc("TASK", taskId);
        assertThat(taskEvents).extracting(AuditEvent::getAction)
                .contains("AI_DRAFT_REJECTED")
                .doesNotContain("AI_DRAFT_GENERATED", "TASK_DRAFT_CREATED");
        AuditEvent rejectedEvent = taskEvents.stream()
                .filter(event -> "AI_DRAFT_REJECTED".equals(event.getAction()))
                .findFirst()
                .orElseThrow();
        assertThat(rejectedEvent.getAfterJson().at("/guardrailResult/accepted").asBoolean()).isFalse();
        assertThat(rejectedEvent.getAfterJson().at("/guardrailResult/issues/0/ruleId").asText())
                .isEqualTo("GUARDRAIL_UNKNOWN_DEVICE");
    }

    @Test
    void missingRequiredOperationAndControlPlaceViolationAreRejected() throws Exception {
        String draftJson = """
                {
                  "operations": [
                    {
                      "id": "op-ai-1",
                      "type": "GROUND",
                      "targetDeviceId": "dev:Ввод 1",
                      "groundingId": "ЗН-1",
                      "controlPlace": "REMOTE",
                      "groupName": "Заземление",
                      "state": null,
                      "source": "AI",
                      "note": null,
                      "confidence": 0.95
                    },
                    {
                      "id": "op-ai-2",
                      "type": "DISCONNECT",
                      "targetDeviceId": "dev:Л-10-1",
                      "groundingId": null,
                      "controlPlace": "REMOTE",
                      "groupName": "Отключение",
                      "state": "OPEN",
                      "source": "AI",
                      "note": null,
                      "confidence": 0.95
                    }
                  ],
                  "confidence": 0.95,
                  "ambiguous_entities": []
                }
                """;
        VLLM.stubFor(post(urlEqualTo(CHAT_PATH))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(completionBody(draftJson))));

        long taskId = createTask("Заземлить ввод 1 и отключить Л-10-1");
        ResponseEntity<String> response = exchange(HttpMethod.POST,
                URI.create("/tasks/" + taskId + "/draft"), "operator", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        JsonNode problem = objectMapper.readTree(response.getBody());
        assertThat(problem.get("code").asText()).isEqualTo("AI_DRAFT_REJECTED");
        JsonNode errors = problem.path("errors");
        assertThat(errors.isArray()).isTrue();
        assertThat(errors.size()).isEqualTo(2);
        java.util.Map<String, JsonNode> byRule = new java.util.LinkedHashMap<>();
        errors.forEach(error -> byRule.put(error.path("ruleId").asText(), error));
        assertThat(byRule).containsKeys(
                "GUARDRAIL-CHECK-ABSENT-VOLTAGE-BEFORE-GROUND",
                "GUARDRAIL_CONTROL_PLACE_DEVICE");
        JsonNode requiredOperation = byRule.get("GUARDRAIL-CHECK-ABSENT-VOLTAGE-BEFORE-GROUND");
        assertThat(requiredOperation.path("message").asText()).contains("отсутствие напряжения");
        assertThat(requiredOperation.path("normativeRef").asText()).contains("903н");
        JsonNode controlPlace = byRule.get("GUARDRAIL_CONTROL_PLACE_DEVICE");
        assertThat(controlPlace.path("message").asText()).contains("REMOTE");
        assertThat(controlPlace.path("normativeRef").asText()).isNotBlank();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM blanks WHERE task_id = ?", Long.class, taskId)).isZero();
    }

    @Test
    void unavailableAiReturns503ProblemAndDoesNotCreateBlank() throws Exception {
        VLLM.stubFor(post(urlEqualTo(CHAT_PATH))
                .willReturn(aResponse().withStatus(503)));

        long taskId = createTask("Вывести в ремонт ввод 2");
        ResponseEntity<String> response = exchange(HttpMethod.POST,
                URI.create("/tasks/" + taskId + "/draft"), "operator", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getContentType())
                .matches(type -> type.isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        JsonNode problem = objectMapper.readTree(response.getBody());
        assertThat(problem.get("status").asInt()).isEqualTo(503);
        assertThat(problem.get("code").asText()).isEqualTo("AI_UNAVAILABLE");
        assertThat(problem.get("title").asText()).isEqualTo("Service unavailable");
        assertThat(problem.get("detail").asText()).isNotBlank();
        assertThat(problem.has("type")).isTrue();

        assertThat(jdbcTemplate.queryForObject(
                "SELECT blank_id FROM tasks WHERE id = ?", Long.class, taskId)).isNull();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM blanks WHERE task_id = ?", Long.class, taskId)).isZero();

        List<AuditEvent> taskEvents =
                auditEventRepository.findByEntityTypeAndEntityIdOrderByTimestampAsc("TASK", taskId);
        assertThat(taskEvents)
                .extracting(AuditEvent::getAction)
                .contains("AI_DRAFT_FAILED")
                .doesNotContain("TASK_DRAFT_CREATED");
        assertThat(taskEvents.stream()
                .filter(event -> "AI_DRAFT_FAILED".equals(event.getAction()))
                .findFirst()
                .orElseThrow()
                .getBeforeJson().path("promptVersion").asText())
                .isEqualTo("draft-generation_v1");

        // Ретраи запрещены: несмотря на 503 от vLLM, выполнен ровно один HTTP-вызов.
        VLLM.verify(1, postRequestedFor(urlEqualTo(CHAT_PATH)));
        assertThat(VLLM.getAllServeEvents()).hasSize(1);
    }

    @Test
    void circuitBreakerOpensAndConfigReportsUnavailable() throws Exception {
        VLLM.stubFor(post(urlEqualTo(CHAT_PATH))
                .willReturn(aResponse().withStatus(500)));

        for (int i = 0; i < 2; i++) {
            long taskId = createTask("Сбой генерации " + i);
            ResponseEntity<String> response = exchange(HttpMethod.POST,
                    URI.create("/tasks/" + taskId + "/draft"), "operator", null);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(response.getBody()).contains("\"code\":\"AI_UNAVAILABLE\"");
        }

        assertThat(aiCircuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
        JsonNode config = body(exchange(HttpMethod.GET, URI.create("/config"), "operator", null),
                HttpStatus.OK);
        assertThat(config.get("aiAvailable").asBoolean()).isFalse();
        assertThat(config.get("manualMode").asBoolean()).isTrue();

        long thirdTaskId = createTask("Вызов при разомкнутом предохранителе");
        ResponseEntity<String> third = exchange(HttpMethod.POST,
                URI.create("/tasks/" + thirdTaskId + "/draft"), "operator", null);
        assertThat(third.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(third.getBody()).contains("\"code\":\"AI_UNAVAILABLE\"");
        assertThat(third.getBody()).contains("предохранителем");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM blanks WHERE task_id = ?", Long.class, thirdTaskId)).isZero();

        // Третий вызов отклонён circuit breaker без обращения к vLLM.
        assertThat(VLLM.getAllServeEvents()).hasSize(2);
        VLLM.verify(2, postRequestedFor(urlEqualTo(CHAT_PATH)));
    }

    private long createTask(String text) throws Exception {
        JsonNode task = body(exchange(HttpMethod.POST, URI.create("/tasks"), "operator", """
                {"substationId": %d, "text": "%s"}
                """.formatted(pilotSubstationId, text)), HttpStatus.CREATED);
        return task.get("id").asLong();
    }

    private ResponseEntity<String> exchange(HttpMethod method, URI uri, String user, String json) {
        HttpHeaders headers = headers(user);
        HttpEntity<String> entity;
        if (json != null) {
            headers.setContentType(MediaType.APPLICATION_JSON);
            entity = new HttpEntity<>(json, headers);
        } else {
            entity = new HttpEntity<>(headers);
        }
        return rest.exchange(uri, method, entity, String.class);
    }

    private JsonNode body(ResponseEntity<String> response, HttpStatus expected) throws Exception {
        assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(expected);
        assertThat(response.getBody()).isNotNull();
        return objectMapper.readTree(response.getBody());
    }

    private static HttpHeaders headers(String user) {
        String role = user.equals("guest") ? "GUEST" : user.toUpperCase(Locale.ROOT);
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(TestJwtSupport.token(user, role));
        return headers;
    }

    private static String completionBody(String content) {
        try {
            Map<String, Object> message = new LinkedHashMap<>();
            message.put("role", "assistant");
            message.put("content", content);
            Map<String, Object> choice = new LinkedHashMap<>();
            choice.put("index", 0);
            choice.put("message", message);
            choice.put("finish_reason", "stop");
            Map<String, Object> usage = new LinkedHashMap<>();
            usage.put("prompt_tokens", 100);
            usage.put("completion_tokens", 50);
            usage.put("total_tokens", 150);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("id", "chatcmpl-1");
            body.put("object", "chat.completion");
            body.put("created", 1700000000L);
            body.put("model", "opdraft-llm");
            body.put("choices", List.of(choice));
            body.put("usage", usage);
            return MAPPER.writeValueAsString(body);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
