package ru.opdraft.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Точка входа REST-сервиса OpDraft.
 *
 * <p>Внешние контуры (БД, Keycloak, SCADA, LLM) настраиваются только через
 * переменные окружения (см. .env.example, SECURITY.md). Секреты не хранятся
 * в коде и не попадают в контекст ИИ-агента.
 */
@SpringBootApplication
public class OpDraftApplication {

    public static void main(String[] args) {
        SpringApplication.run(OpDraftApplication.class, args);
    }
}
