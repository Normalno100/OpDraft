package ru.opdraft.api.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import ru.opdraft.core.guardrails.DraftGuardrails;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Конфигурация детерминированных guardrails черновика ИИ-контура.
 * Единственная точка входа ответа LLM в ядро — {@link DraftGuardrails};
 * схема контракта и политика передаются данными, без вызовов LLM.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(GuardrailsProperties.class)
public class GuardrailsConfiguration {

    public static final String SCHEMA_RESOURCE = "classpath:contract/switching-blank-draft.schema.json";

    @Bean
    public DraftGuardrails draftGuardrails(GuardrailsProperties properties, ResourceLoader resourceLoader) {
        Resource schema = resourceLoader.getResource(SCHEMA_RESOURCE);
        if (!schema.exists()) {
            throw new IllegalStateException("Не найден ресурс JSON-схемы черновика: " + SCHEMA_RESOURCE);
        }
        try (InputStream in = schema.getInputStream()) {
            String schemaJson = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return new DraftGuardrails(schemaJson, properties.toPolicy());
        } catch (IOException e) {
            throw new IllegalStateException("Не удалось прочитать JSON-схему черновика: " + SCHEMA_RESOURCE, e);
        }
    }
}
