package ru.opdraft.api.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/** Конфигурация springdoc: метаданные контракта и JWT-аутентификация Keycloak. */
@Configuration
public class OpenApiConfig {

    public static final String BEARER_AUTH = "bearerAuth";

    @Bean
    public OpenAPI opdraftOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("OpDraft API")
                        .version("0.1.0")
                        .description("""
                                REST-контракт системы поддержки разработки бланков переключений.
                                Источник истины для REST-слоя: сначала спецификация, затем контроллеры и DTO.
                                """)
                        .contact(new Contact().name("OpDraft"))
                        .license(new License()
                                .name("Proprietary")
                                .url("https://opdraft.example/license")))
                .servers(List.of(new Server().url("/")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH))
                .components(new Components().addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("""
                                Access token OIDC-провайдера Keycloak (realm `opdraft`).
                                Realm-роли `OPERATOR`, `DISPATCHER`, `ENGINEER`, `ADMIN` передаются
                                в claim `realm_access.roles` и маппятся в Spring Security authorities
                                `ROLE_OPERATOR`, `ROLE_DISPATCHER`, `ROLE_ENGINEER`, `ROLE_ADMIN`.
                                Заголовок: `Authorization: Bearer <access_token>`.
                                """)));
    }
}
