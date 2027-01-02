package ru.opdraft.aiclient;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Настройки клиента ИИ-контура (vLLM, OpenAI-compatible API).
 *
 * <p>Секреты (API-ключ) передаются только через переменные окружения;
 * значения по умолчанию не содержат секретов.
 */
@ConfigurationProperties(prefix = "opdraft.ai")
public class AiClientProperties {

    /** Включён ли ИИ-контур (false — ручной режим, draft создаёт пустой бланк). */
    private boolean available = false;

    /** Базовый URL OpenAI-compatible API vLLM, включая суффикс /v1. */
    private String baseUrl = "http://localhost:8001/v1";

    /** Имя модели в API (VLLM_SERVED_MODEL_NAME). */
    private String model = "opdraft-llm";

    /** API-ключ (VLLM_API_KEY); передаётся только из окружения. */
    private String apiKey = "";

    /** Таймаут чтения ответа инференса (ТЗ: 60 с). */
    private Duration timeout = Duration.ofSeconds(60);

    /** Таймаут установления соединения с vLLM. */
    private Duration connectTimeout = Duration.ofSeconds(5);

    /** Температура генерации (низкая для детерминированного черновика). */
    private double temperature = 0.1;

    /** Top-p сэмплирования. */
    private double topP = 0.95;

    /** Максимальное число токенов ответа. */
    private int maxTokens = 4096;

    /** Порог уверенности, ниже которого черновик требует ручной правки. */
    private double confidenceThreshold = 0.6;

    private CircuitBreakerSettings circuitBreaker = new CircuitBreakerSettings();

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public Duration getTimeout() {
        return timeout;
    }

    public void setTimeout(Duration timeout) {
        this.timeout = timeout;
    }

    public Duration getConnectTimeout() {
        return connectTimeout;
    }

    public void setConnectTimeout(Duration connectTimeout) {
        this.connectTimeout = connectTimeout;
    }

    public double getTemperature() {
        return temperature;
    }

    public void setTemperature(double temperature) {
        this.temperature = temperature;
    }

    public double getTopP() {
        return topP;
    }

    public void setTopP(double topP) {
        this.topP = topP;
    }

    public int getMaxTokens() {
        return maxTokens;
    }

    public void setMaxTokens(int maxTokens) {
        this.maxTokens = maxTokens;
    }

    public double getConfidenceThreshold() {
        return confidenceThreshold;
    }

    public void setConfidenceThreshold(double confidenceThreshold) {
        this.confidenceThreshold = confidenceThreshold;
    }

    public CircuitBreakerSettings getCircuitBreaker() {
        return circuitBreaker;
    }

    public void setCircuitBreaker(CircuitBreakerSettings circuitBreaker) {
        this.circuitBreaker = circuitBreaker;
    }

    /** Параметры circuit breaker Resilience4j для вызовов инференса. */
    public static class CircuitBreakerSettings {

        private int slidingWindowSize = 10;
        private int minimumNumberOfCalls = 5;
        private float failureRateThreshold = 50f;
        private Duration waitDurationInOpenState = Duration.ofSeconds(30);
        private int permittedNumberOfCallsInHalfOpenState = 2;

        public int getSlidingWindowSize() {
            return slidingWindowSize;
        }

        public void setSlidingWindowSize(int slidingWindowSize) {
            this.slidingWindowSize = slidingWindowSize;
        }

        public int getMinimumNumberOfCalls() {
            return minimumNumberOfCalls;
        }

        public void setMinimumNumberOfCalls(int minimumNumberOfCalls) {
            this.minimumNumberOfCalls = minimumNumberOfCalls;
        }

        public float getFailureRateThreshold() {
            return failureRateThreshold;
        }

        public void setFailureRateThreshold(float failureRateThreshold) {
            this.failureRateThreshold = failureRateThreshold;
        }

        public Duration getWaitDurationInOpenState() {
            return waitDurationInOpenState;
        }

        public void setWaitDurationInOpenState(Duration waitDurationInOpenState) {
            this.waitDurationInOpenState = waitDurationInOpenState;
        }

        public int getPermittedNumberOfCallsInHalfOpenState() {
            return permittedNumberOfCallsInHalfOpenState;
        }

        public void setPermittedNumberOfCallsInHalfOpenState(int permittedNumberOfCallsInHalfOpenState) {
            this.permittedNumberOfCallsInHalfOpenState = permittedNumberOfCallsInHalfOpenState;
        }
    }
}
