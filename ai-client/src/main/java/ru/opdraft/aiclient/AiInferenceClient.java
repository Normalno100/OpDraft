package ru.opdraft.aiclient;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.ResponseFormat;
import org.springframework.core.io.Resource;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Единственная точка вызова LLM в системе: Spring AI клиент к vLLM
 * (OpenAI-compatible API) с guided decoding по JSON-схеме контракта
 * {@code SwitchingBlankDraft}, circuit breaker Resilience4j и без ретраев.
 *
 * <p>Не зависит от БД и верификатора. Все ошибки инференса (недоступность,
 * таймаут, разомкнутый circuit breaker, невалидный ответ) транслируются в
 * {@link AiUnavailableException}, который REST-слой превращает в 503
 * {@code AI_UNAVAILABLE}.
 */
public class AiInferenceClient {

    private static final Logger LOG = LoggerFactory.getLogger(AiInferenceClient.class);

    private static final String SYSTEM_MARKER = "---system---";
    private static final String USER_MARKER = "---user---";

    private final AiClientProperties properties;
    private final OpenAiChatModel chatModel;
    private final CircuitBreaker circuitBreaker;
    private final ObjectMapper objectMapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);
    private final Map<String, Object> schema;
    private final DraftSchemaValidator schemaValidator;
    private final String systemPrompt;
    private final String userTemplate;
    private final String promptVersion;

    public AiInferenceClient(AiClientProperties properties,
                             OpenAiChatModel chatModel,
                             CircuitBreaker circuitBreaker,
                             Resource promptResource,
                             Resource schemaResource) {
        this.properties = properties;
        this.chatModel = chatModel;
        this.circuitBreaker = circuitBreaker;
        String schemaJson = readResource(schemaResource, "JSON-схема switching-blank-draft");
        this.schema = parseSchema(schemaJson);
        this.schemaValidator = new DraftSchemaValidator(schemaJson);
        PromptParts prompt = readPrompt(promptResource);
        this.systemPrompt = prompt.system();
        this.userTemplate = prompt.user();
        this.promptVersion = promptResource.getFilename() == null
                ? "prompt" : promptResource.getFilename().replaceFirst("\\.md$", "");
    }

    /** Включён ли ИИ-контур конфигурацией (false — ручной режим). */
    public boolean isEnabled() {
        return properties.isAvailable();
    }

    /** Имя модели инференса (для журнала аудита). */
    public String model() {
        return properties.getModel();
    }

    /**
     * Доступен ли ИИ-контур для {@code GET /config}: включён конфигурацией и
     * circuit breaker не разомкнут.
     */
    public boolean isAvailable() {
        if (!properties.isAvailable()) {
            return false;
        }
        CircuitBreaker.State state = circuitBreaker.getState();
        return state != CircuitBreaker.State.OPEN && state != CircuitBreaker.State.FORCED_OPEN;
    }

    /** Версия промпта (имя файла в prompts/) для журнала аудита. */
    public String promptVersion() {
        return promptVersion;
    }

    /**
     * Генерирует черновик бланка. Выполняет ровно один HTTP-вызов к инференсу
     * (ретраи отключены); при ошибке/таймауте/открытом circuit breaker бросает
     * {@link AiUnavailableException}.
     */
    public DraftGenerationResult generateDraft(DraftGenerationRequest request) {
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .model(properties.getModel())
                .temperature(properties.getTemperature())
                .topP(properties.getTopP())
                .maxTokens(properties.getMaxTokens())
                .responseFormat(buildResponseFormat())
                .build();
        Prompt prompt = new Prompt(List.of(
                new SystemMessage(systemPrompt),
                new UserMessage(renderUserTemplate(request))), options);

        Supplier<InvocationResult> guarded = CircuitBreaker.decorateSupplier(
                circuitBreaker, () -> invokeOnce(prompt));
        long startNanos = System.nanoTime();
        try {
            InvocationResult result = guarded.get();
            return new DraftGenerationResult(result.draft(), result.rawResponse(),
                    Duration.ofNanos(System.nanoTime() - startNanos));
        } catch (CallNotPermittedException e) {
            LOG.warn("Вызов ИИ-контура отклонён circuit breaker: состояние={}", circuitBreaker.getState());
            throw new AiUnavailableException(
                    "ИИ-контур временно отключён предохранителем (состояние "
                            + circuitBreaker.getState() + ")", e);
        } catch (AiUnavailableException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new AiUnavailableException(describeFailure(e), e);
        }
    }

    private InvocationResult invokeOnce(Prompt prompt) {
        ChatResponse response;
        try {
            response = chatModel.call(prompt);
        } catch (RuntimeException e) {
            throw new AiUnavailableException(describeFailure(e), e);
        }
        String content = extractContent(response);
        if (!StringUtils.hasText(content)) {
            throw new AiUnavailableException("ИИ-контур вернул пустой ответ");
        }
        GeneratedDraft draft = parseDraft(content);
        return new InvocationResult(draft, content);
    }

    private String extractContent(ChatResponse response) {
        if (response == null || response.getResult() == null
                || response.getResult().getOutput() == null) {
            return null;
        }
        return response.getResult().getOutput().getText();
    }

    private GeneratedDraft parseDraft(String content) {
        String json = extractJson(content);
        JsonNode draftNode;
        SwitchingBlankDraft payload;
        try {
            draftNode = objectMapper.readTree(json);
            payload = objectMapper.treeToValue(draftNode, SwitchingBlankDraft.class);
        } catch (JsonProcessingException e) {
            throw new AiUnavailableException(
                    "Ответ ИИ-контура не соответствует контракту SwitchingBlankDraft: "
                            + e.getOriginalMessage(), e);
        }
        if (payload.operations() == null || payload.operations().isEmpty()) {
            throw new AiUnavailableException("Ответ ИИ-контура не содержит операций");
        }
        List<DraftSchemaValidator.SchemaViolation> violations = schemaValidator.validate(draftNode);
        if (!violations.isEmpty()) {
            String details = violations.stream()
                    .limit(5)
                    .map(v -> (v.pointer().isBlank() ? "" : v.pointer() + ": ") + v.message())
                    .collect(Collectors.joining("; "));
            throw new AiUnavailableException(
                    "Ответ ИИ-контура не соответствует JSON-схеме SwitchingBlankDraft: " + details);
        }
        if (payload.confidence() == null || payload.confidence() < 0 || payload.confidence() > 1) {
            throw new AiUnavailableException("Ответ ИИ-контура содержит некорректный confidence");
        }
        if (payload.ambiguousEntities() == null) {
            throw new AiUnavailableException("В ответе ИИ-контура отсутствует ambiguous_entities");
        }
        Set<String> operationIds = new HashSet<>();
        for (GeneratedOperation op : payload.operations()) {
            if (op == null) {
                throw new AiUnavailableException("Ответ ИИ-контура содержит пустую операцию");
            }
            if (!StringUtils.hasText(op.id()) || !StringUtils.hasText(op.targetDeviceId())
                    || op.type() == null) {
                throw new AiUnavailableException("Операция черновика содержит незаполненные обязательные поля");
            }
            if (!operationIds.add(op.id())) {
                throw new AiUnavailableException(
                        "Ответ ИИ-контура содержит повторяющийся идентификатор операции: " + op.id());
            }
            if (!GeneratedOperation.SOURCE_AI.equals(op.source())) {
                throw new AiUnavailableException(
                        "Операция черновика должна иметь source=AI, получено: " + op.source());
            }
            if (op.confidence() == null || op.confidence() < 0 || op.confidence() > 1) {
                throw new AiUnavailableException("Операция черновика содержит некорректный confidence");
            }
        }
        boolean requiresManualEdit = payload.confidence() < properties.getConfidenceThreshold()
                || !payload.ambiguousEntities().isEmpty();
        return new GeneratedDraft(
                payload.operations(), payload.confidence(), payload.ambiguousEntities(), requiresManualEdit);
    }

    private ResponseFormat buildResponseFormat() {
        return ResponseFormat.builder()
                .type(ResponseFormat.Type.JSON_SCHEMA)
                .jsonSchema(ResponseFormat.JsonSchema.builder()
                        .name("switching_blank_draft")
                        .schema(schema)
                        .strict(true)
                        .build())
                .build();
    }

    private String renderUserTemplate(DraftGenerationRequest request) {
        return userTemplate
                .replace("{{substationName}}", request.substationName())
                .replace("{{networkContext}}", request.networkContext())
                .replace("{{taskText}}", request.taskText());
    }

    private static String extractJson(String content) {
        String text = content.trim();
        if (text.startsWith("```")) {
            int firstLineEnd = text.indexOf('\n');
            text = firstLineEnd >= 0 ? text.substring(firstLineEnd + 1) : text;
            int closingFence = text.lastIndexOf("```");
            if (closingFence >= 0) {
                text = text.substring(0, closingFence);
            }
            text = text.trim();
        }
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return text.substring(start, end + 1);
        }
        return text;
    }

    private static String describeFailure(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        if (root instanceof java.net.http.HttpTimeoutException
                || root instanceof java.net.SocketTimeoutException
                || root instanceof java.util.concurrent.TimeoutException) {
            return "Таймаут запроса к ИИ-контуру";
        }
        String message = error.getMessage();
        return message == null || message.isBlank()
                ? "ИИ-контур недоступен (" + root.getClass().getSimpleName() + ")"
                : "ИИ-контур недоступен: " + message;
    }

    private Map<String, Object> parseSchema(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Некорректная JSON-схема ответа LLM", e);
        }
    }

    private PromptParts readPrompt(Resource promptResource) {
        String content = readResource(promptResource, "промпт draft-generation");
        int systemIdx = content.indexOf(SYSTEM_MARKER);
        int userIdx = content.indexOf(USER_MARKER);
        if (systemIdx < 0 || userIdx < 0 || userIdx <= systemIdx) {
            throw new IllegalStateException("Промпт " + promptResource.getFilename()
                    + " должен содержать секции " + SYSTEM_MARKER + " и " + USER_MARKER);
        }
        String system = content.substring(systemIdx + SYSTEM_MARKER.length(), userIdx).trim();
        String user = content.substring(userIdx + USER_MARKER.length()).trim();
        if (system.isEmpty() || user.isEmpty()) {
            throw new IllegalStateException("Секции промпта " + promptResource.getFilename()
                    + " не должны быть пустыми");
        }
        return new PromptParts(system, user);
    }

    private static String readResource(Resource resource, String description) {
        if (resource == null || !resource.exists()) {
            throw new IllegalStateException("Не найден ресурс: " + description);
        }
        try (InputStream in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Не удалось прочитать ресурс: " + description, e);
        }
    }

    private record PromptParts(String system, String user) {
    }

    private record InvocationResult(GeneratedDraft draft, String rawResponse) {
    }
}
