package ru.opdraft.api.security;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/**
 * Тестовая замена JwtDecoder для интеграционных тестов, которым не нужен
 * реальный Keycloak (проверяют логику API и RBAC на подписанных тестовых JWT).
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestJwtConfiguration {

    @Bean
    public JwtDecoder testJwtDecoder() {
        return TestJwtSupport.decoder();
    }
}
