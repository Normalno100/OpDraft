package ru.opdraft.aiclient;

/**
 * Управляемый отказ ИИ-контура: недоступность vLLM, таймаут, ошибка HTTP,
 * разомкнутый circuit breaker или ответ, не соответствующий контракту.
 */
public class AiUnavailableException extends RuntimeException {

    public AiUnavailableException(String message) {
        super(message);
    }

    public AiUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
