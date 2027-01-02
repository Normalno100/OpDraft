package ru.opdraft.aiclient;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.core.io.ClassPathResource;

import java.net.ServerSocket;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * WireMock-тесты Spring AI клиента к vLLM: успешная генерация, таймаут,
 * недоступность (5xx / соединение) и circuit breaker Resilience4j без ретраев.
 */
class AiInferenceClientTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String CHAT_PATH = "/v1/chat/completions";

    private WireMockServer wireMock;
    private AiClientProperties properties;
    private CircuitBreakerRegistry circuitBreakerRegistry;
    private CircuitBreaker circuitBreaker;
    private AiInferenceClient client;

    @BeforeEach
    void setUp() {
        wireMock = new WireMockServer(options().dynamicPort());
        wireMock.start();
        properties = new AiClientProperties();
        properties.setAvailable(true);
        properties.setBaseUrl("http://localhost:" + wireMock.port() + "/v1");
        properties.setModel("opdraft-llm");
        properties.setApiKey("test-key");
        properties.setTimeout(Duration.ofSeconds(2));
        properties.setConnectTimeout(Duration.ofSeconds(1));
        properties.setTemperature(0.1);
        properties.setTopP(0.95);
        properties.setMaxTokens(4096);
        buildClient();
    }

    @AfterEach
    void tearDown() {
        if (circuitBreaker != null) {
            circuitBreaker.releasePermission();
        }
        if (wireMock != null) {
            wireMock.stop();
        }
    }

    private void buildClient() {
        AiClientConfiguration configuration = new AiClientConfiguration();
        circuitBreakerRegistry = configuration.aiCircuitBreakerRegistry(properties);
        circuitBreaker = configuration.aiCircuitBreaker(circuitBreakerRegistry);
        OpenAiChatModel chatModel = configuration.aiChatModel(properties);
        client = configuration.aiInferenceClient(
                properties,
                chatModel,
                circuitBreaker,
                new ClassPathResource("prompts/blank-extraction/draft-generation_v1.md"),
                new ClassPathResource("contract/switching-blank-draft.schema.json"));
    }

    @Test
    void successfulResponseIsParsedAndRequestUsesGuidedJsonSchema() throws Exception {
        String draftJson = """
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
                  "confidence": 0.93,
                  "ambiguous_entities": []
                }
                """;
        wireMock.stubFor(post(urlEqualTo(CHAT_PATH))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(completionBody(draftJson))));

        DraftGenerationResult result = client.generateDraft(new DraftGenerationRequest(
                "Вывести в ремонт ввод 1", "ПС-10 «Пилотная»", "{\"devices\":[]}"));

        assertThat(result.draft().operations()).hasSize(2);
        assertThat(result.draft().confidence()).isEqualTo(0.93);
        assertThat(result.draft().ambiguousEntities()).isEmpty();
        assertThat(result.draft().requiresManualEdit()).isFalse();
        assertThat(result.draft().operations().get(0).type().name()).isEqualTo("CHECK_POSITION");
        assertThat(result.draft().operations().get(1).state().name()).isEqualTo("OPEN");
        assertThat(result.rawResponse()).contains("op-1");
        assertThat(result.duration()).isNotNull();
        assertThat(client.isAvailable()).isTrue();

        wireMock.verify(1, postRequestedFor(urlEqualTo(CHAT_PATH))
                .withHeader("Authorization", equalTo("Bearer test-key")));
        JsonNode request = MAPPER.readTree(
                wireMock.getAllServeEvents().get(0).getRequest().getBodyAsString());
        assertThat(request.path("model").asText()).isEqualTo("opdraft-llm");
        assertThat(request.path("temperature").asDouble()).isEqualTo(0.1);
        assertThat(request.path("top_p").asDouble()).isEqualTo(0.95);
        assertThat(request.path("max_tokens").asInt()).isEqualTo(4096);
        assertThat(request.path("stream").asBoolean()).isFalse();

        JsonNode responseFormat = request.path("response_format");
        assertThat(responseFormat.path("type").asText()).isEqualTo("json_schema");
        assertThat(responseFormat.path("json_schema").path("name").asText())
                .isEqualTo("switching_blank_draft");
        assertThat(responseFormat.path("json_schema").path("strict").asBoolean()).isTrue();
        JsonNode expectedSchema = MAPPER.readTree(new ClassPathResource(
                "contract/switching-blank-draft.schema.json").getInputStream());
        assertThat(responseFormat.path("json_schema").path("schema")).isEqualTo(expectedSchema);

        JsonNode messages = request.path("messages");
        assertThat(messages).hasSize(2);
        assertThat(messages.get(0).path("role").asText()).isEqualTo("system");
        assertThat(messages.get(0).path("content").asText())
                .contains("ассистент диспетчера")
                .contains("ambiguous_entities");
        assertThat(messages.get(1).path("role").asText()).isEqualTo("user");
        assertThat(messages.get(1).path("content").asText())
                .contains("Вывести в ремонт ввод 1")
                .contains("ПС-10 «Пилотная»")
                .contains("{\"devices\":[]}");
    }

    @Test
    void lowConfidenceOrAmbiguousEntitiesRequireManualEdit() {
        String draftJson = """
                {
                  "operations": [
                    {
                      "id": "op-1",
                      "type": "NOTIFY_DISPATCHER",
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
                  "confidence": 0.4,
                  "ambiguous_entities": [
                    {"text": "Ввод 1", "operationId": "op-1", "reason": "Несколько совпадений"}
                  ]
                }
                """;
        wireMock.stubFor(post(urlEqualTo(CHAT_PATH))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(completionBody(draftJson))));

        DraftGenerationResult result = client.generateDraft(
                new DraftGenerationRequest("Уведомить диспетчера", "ПС-10", "{}"));

        assertThat(result.draft().requiresManualEdit()).isTrue();
        assertThat(result.draft().ambiguousEntities()).hasSize(1);
        assertThat(result.draft().ambiguousEntities().get(0).reason())
                .isEqualTo("Несколько совпадений");
    }

    @Test
    void timeoutIsReportedAsAiUnavailableWithoutRetries() throws Exception {
        properties.setTimeout(Duration.ofMillis(150));
        buildClient();
        wireMock.stubFor(post(urlEqualTo(CHAT_PATH))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withFixedDelay(600)
                        .withBody(completionBody("{}"))));

        assertThatThrownBy(() -> client.generateDraft(
                new DraftGenerationRequest("Таймаут", "ПС-10", "{}")))
                .isInstanceOf(AiUnavailableException.class)
                .hasMessageContaining("Таймаут");

        // Заброшенный запрос попадает в журнал WireMock после истечения задержки ответа.
        long deadline = System.currentTimeMillis() + 3000;
        while (wireMock.getAllServeEvents().isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        Thread.sleep(300);
        assertThat(wireMock.getAllServeEvents()).hasSize(1);
    }

    @Test
    void serverErrorIsReportedAndNotRetried() {
        wireMock.stubFor(post(urlEqualTo(CHAT_PATH))
                .willReturn(aResponse().withStatus(503)));

        assertThatThrownBy(() -> client.generateDraft(
                new DraftGenerationRequest("Недоступность", "ПС-10", "{}")))
                .isInstanceOf(AiUnavailableException.class)
                .hasMessageContaining("недоступен");

        wireMock.verify(1, postRequestedFor(urlEqualTo(CHAT_PATH)));
    }

    @Test
    void connectionRefusedIsReportedAsAiUnavailable() throws Exception {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        properties.setBaseUrl("http://localhost:" + closedPort + "/v1");
        buildClient();

        assertThatThrownBy(() -> client.generateDraft(
                new DraftGenerationRequest("Нет соединения", "ПС-10", "{}")))
                .isInstanceOf(AiUnavailableException.class);
    }

    @Test
    void invalidContractResponseIsRejected() {
        wireMock.stubFor(post(urlEqualTo(CHAT_PATH))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(completionBody("{\"operations\":[],\"confidence\":0.9,\"ambiguous_entities\":[]}"))));

        assertThatThrownBy(() -> client.generateDraft(
                new DraftGenerationRequest("Пустой черновик", "ПС-10", "{}")))
                .isInstanceOf(AiUnavailableException.class)
                .hasMessageContaining("не содержит операций");
    }

    @Test
    void circuitBreakerOpensAfterFailuresAndSkipsHttpCalls() {
        properties.getCircuitBreaker().setSlidingWindowSize(2);
        properties.getCircuitBreaker().setMinimumNumberOfCalls(2);
        properties.getCircuitBreaker().setFailureRateThreshold(50f);
        properties.getCircuitBreaker().setWaitDurationInOpenState(Duration.ofSeconds(30));
        buildClient();
        wireMock.stubFor(post(urlEqualTo(CHAT_PATH))
                .willReturn(aResponse().withStatus(503)));

        for (int i = 0; i < 2; i++) {
            String taskText = "Сбой " + i;
            assertThatThrownBy(() -> client.generateDraft(
                    new DraftGenerationRequest(taskText, "ПС-10", "{}")))
                    .isInstanceOf(AiUnavailableException.class);
        }

        assertThat(circuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(client.isAvailable()).isFalse();

        assertThatThrownBy(() -> client.generateDraft(
                new DraftGenerationRequest("После размыкания", "ПС-10", "{}")))
                .isInstanceOf(AiUnavailableException.class)
                .hasMessageContaining("предохранителем");

        // Третий вызов отклонён предохранителем до HTTP-запроса.
        wireMock.verify(2, postRequestedFor(urlEqualTo(CHAT_PATH)));

        properties.setAvailable(false);
        assertThat(client.isAvailable()).isFalse();
    }

    @Test
    void unavailableFlagDisablesClient() {
        properties.setAvailable(false);
        buildClient();

        assertThat(client.isEnabled()).isFalse();
        assertThat(client.isAvailable()).isFalse();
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
