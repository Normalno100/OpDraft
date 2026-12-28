package ru.opdraft.api.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import ru.opdraft.api.security.CurrentActor;
import ru.opdraft.api.security.KeycloakRealmRoleConverter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * RBAC через OIDC (Keycloak, realm {@code opdraft}) и OAuth2 Resource Server:
 * access token проверяется по JWKS, realm-роли {@code OPERATOR},
 * {@code DISPATCHER}, {@code ENGINEER}, {@code ADMIN} из claim
 * {@code realm_access.roles} маппятся в Spring Security authorities
 * {@code ROLE_*}.
 *
 * <p>Чтение справочников доступно любому аутентифицированному пользователю,
 * чтение модели сети — ролям OPERATOR и выше, запись и правка справочников —
 * только ENGINEER и ADMIN.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final Logger LOG = LoggerFactory.getLogger(SecurityConfig.class);

    private static final String ACTUATOR_HEALTH = "/actuator/health";
    private static final String ACTUATOR_INFO = "/actuator/info";
    private static final String[] OPENAPI_PATHS = {
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html"
    };
    private static final String[] REFERENCE_PATHS = {
            "/substations/**",
            "/bays/**",
            "/devices/**",
            "/device-aliases/**",
            "/groundings/**"
    };
    /** Иерархия ролей: OPERATOR < DISPATCHER < ENGINEER < ADMIN. */
    private static final String[] NETWORK_READ_ROLES = {
            "OPERATOR", "DISPATCHER", "ENGINEER", "ADMIN"
    };

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRealmRoleConverter());
        converter.setPrincipalClaimName("preferred_username");
        return converter;
    }

    @Bean
    public SecurityFilterChain apiSecurityFilterChain(HttpSecurity http,
                                                      ObjectMapper objectMapper,
                                                      JwtAuthenticationConverter jwtAuthenticationConverter) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
                        .authenticationEntryPoint((request, response, authException) ->
                                writeProblem(objectMapper, request, response,
                                        HttpServletResponse.SC_UNAUTHORIZED,
                                        "Unauthorized",
                                        "Требуется аутентификация",
                                        "UNAUTHORIZED"))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                writeProblem(objectMapper, request, response,
                                        HttpServletResponse.SC_FORBIDDEN,
                                        "Forbidden",
                                        "Недостаточно прав для выполнения операции",
                                        "ACCESS_DENIED")))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(ACTUATOR_HEALTH, ACTUATOR_INFO).permitAll()
                        .requestMatchers(OPENAPI_PATHS).permitAll()
                        .requestMatchers(HttpMethod.GET, "/network/**").hasAnyRole(NETWORK_READ_ROLES)
                        .requestMatchers(HttpMethod.GET, REFERENCE_PATHS).authenticated()
                        .requestMatchers(HttpMethod.POST, REFERENCE_PATHS)
                        .hasAnyRole("ENGINEER", "ADMIN")
                        .requestMatchers(HttpMethod.PUT, REFERENCE_PATHS)
                        .hasAnyRole("ENGINEER", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, REFERENCE_PATHS)
                        .hasAnyRole("ENGINEER", "ADMIN")
                        .requestMatchers(HttpMethod.DELETE, REFERENCE_PATHS)
                        .hasAnyRole("ENGINEER", "ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) ->
                                writeProblem(objectMapper, request, response,
                                        HttpServletResponse.SC_UNAUTHORIZED,
                                        "Unauthorized",
                                        "Требуется аутентификация",
                                        "UNAUTHORIZED"))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                writeProblem(objectMapper, request, response,
                                        HttpServletResponse.SC_FORBIDDEN,
                                        "Forbidden",
                                        "Недостаточно прав для выполнения операции",
                                        "ACCESS_DENIED")));

        return http.build();
    }

    private static void writeProblem(ObjectMapper objectMapper,
                                     HttpServletRequest request,
                                     HttpServletResponse response,
                                     int status,
                                     String title,
                                     String detail,
                                     String code) throws IOException {
        String user = CurrentActor.name();
        if (status >= 500) {
            LOG.error("HTTP {} {} -> {} code={} user={}",
                    request.getMethod(), request.getRequestURI(), status, code, user);
        } else {
            LOG.warn("HTTP {} {} -> {} code={} user={}",
                    request.getMethod(), request.getRequestURI(), status, code, user);
        }
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "about:blank");
        body.put("title", title);
        body.put("status", status);
        body.put("detail", detail);
        body.put("instance", request.getRequestURI());
        body.put("code", code);
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
