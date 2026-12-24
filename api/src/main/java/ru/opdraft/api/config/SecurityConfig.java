package ru.opdraft.api.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import ru.opdraft.api.security.StubKeycloakAuthenticationFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Заготовка RBAC. Чтение справочников доступно любому аутентифицированному
 * пользователю, чтение модели сети — роли OPERATOR и выше (OPERATOR,
 * DISPATCHER, ENGINEER, ADMIN), запись и правка — только ролям ENGINEER и ADMIN.
 *
 * <p>Аутентификация пока подменена {@link StubKeycloakAuthenticationFilter};
 * после подключения Keycloak он заменяется на OAuth2 Resource Server.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final String ACTUATOR_HEALTH = "/actuator/health";
    private static final String ACTUATOR_INFO = "/actuator/info";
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
    public SecurityFilterChain apiSecurityFilterChain(HttpSecurity http,
                                                      ObjectMapper objectMapper) throws Exception {
        StubKeycloakAuthenticationFilter stubKeycloakFilter = new StubKeycloakAuthenticationFilter();

        http
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(stubKeycloakFilter, AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(ACTUATOR_HEALTH, ACTUATOR_INFO).permitAll()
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
