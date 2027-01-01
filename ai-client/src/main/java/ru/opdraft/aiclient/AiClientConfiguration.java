package ru.opdraft.aiclient;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.retry.backoff.NoBackOffPolicy;
import org.springframework.retry.policy.NeverRetryPolicy;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.web.client.DefaultResponseErrorHandler;
import org.springframework.web.client.RestClient;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

/**
 * Конфигурация Spring AI клиента к vLLM: OpenAI-compatible endpoint,
 * таймаут 60 с без ретраев, circuit breaker Resilience4j.
 *
 * <p>Модуль не знает о верификаторе и модели сети ядра; наружу отдаёт
 * только контракты генерации черновика.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AiClientProperties.class)
public class AiClientConfiguration {

    public static final String PROMPT_RESOURCE = "classpath:prompts/blank-extraction/draft-generation_v1.md";
    public static final String SCHEMA_RESOURCE = "classpath:ai/schemas/switching-blank-draft.schema.json";
    public static final String CIRCUIT_BREAKER_NAME = "aiInference";

    @Bean
    public CircuitBreakerRegistry aiCircuitBreakerRegistry(AiClientProperties properties) {
        AiClientProperties.CircuitBreakerSettings cb = properties.getCircuitBreaker();
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(cb.getSlidingWindowSize())
                .minimumNumberOfCalls(cb.getMinimumNumberOfCalls())
                .failureRateThreshold(cb.getFailureRateThreshold())
                .waitDurationInOpenState(cb.getWaitDurationInOpenState())
                .permittedNumberOfCallsInHalfOpenState(cb.getPermittedNumberOfCallsInHalfOpenState())
                .automaticTransitionFromOpenToHalfOpenEnabled(true)
                .build();
        return CircuitBreakerRegistry.of(config);
    }

    @Bean
    public CircuitBreaker aiCircuitBreaker(CircuitBreakerRegistry registry) {
        return registry.circuitBreaker(CIRCUIT_BREAKER_NAME);
    }

    @Bean
    public OpenAiChatModel aiChatModel(AiClientProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.getConnectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.getTimeout());

        RestClient.Builder restClientBuilder = RestClient.builder().requestFactory(requestFactory);
        WebClient.Builder webClientBuilder = WebClient.builder();

        // base-url включает /v1 (как в docs/ai-infra.md), поэтому пути
        // к chat/completions и embeddings заданы относительно /v1.
        OpenAiApi openAiApi = new OpenAiApi(
                properties.getBaseUrl(),
                properties.getApiKey(),
                "/chat/completions",
                "/embeddings",
                restClientBuilder,
                webClientBuilder,
                new DefaultResponseErrorHandler());

        OpenAiChatOptions defaultOptions = OpenAiChatOptions.builder()
                .model(properties.getModel())
                .temperature(properties.getTemperature())
                .topP(properties.getTopP())
                .maxTokens(properties.getMaxTokens())
                .build();

        // Ретраи генерации запрещены (ТЗ бэкенд §7): одна попытка на запрос.
        RetryTemplate noRetryTemplate = new RetryTemplate();
        noRetryTemplate.setRetryPolicy(new NeverRetryPolicy());
        noRetryTemplate.setBackOffPolicy(new NoBackOffPolicy());

        return new OpenAiChatModel(openAiApi, defaultOptions, null, List.of(), noRetryTemplate);
    }

    @Bean
    public AiInferenceClient aiInferenceClient(
            AiClientProperties properties,
            OpenAiChatModel aiChatModel,
            CircuitBreaker aiCircuitBreaker,
            @Value(PROMPT_RESOURCE) Resource promptResource,
            @Value(SCHEMA_RESOURCE) Resource schemaResource) {
        return new AiInferenceClient(properties, aiChatModel, aiCircuitBreaker,
                promptResource, schemaResource);
    }
}
