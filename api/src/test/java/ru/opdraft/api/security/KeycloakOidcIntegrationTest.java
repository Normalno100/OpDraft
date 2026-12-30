package ru.opdraft.api.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import dasniko.testcontainers.keycloak.KeycloakContainer;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.CredentialRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Интеграционный тест OIDC-интеграции с реальным Keycloak в Testcontainers:
 * realm {@code opdraft} импортируется из {@code keycloak/realm-export.json},
 * тестовые пользователи получают access token по OIDC и обращаются к
 * защищённым эндпоинтам; realm-роли маппятся в Spring Security authorities,
 * при чужой роли возвращается 403 (RFC 7807).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "opdraft.seed.enabled=false")
@Testcontainers
class KeycloakOidcIntegrationTest {

    private static final String REALM = "opdraft";
    private static final String CLIENT_ID = "opdraft-api";
    private static final String USER_PASSWORD = "test-password";

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Container
    static KeycloakContainer keycloak = new KeycloakContainer("quay.io/keycloak/keycloak:26.8")
            .withRealmImportFile("/keycloak/realm-export.json")
            // Keycloak 26 в dev-режиме пересобирает Quarkus при старте;
            // на нагруженном CI-раннере 120 секунд по умолчанию недостаточно.
            .withStartupTimeout(Duration.ofSeconds(240));

    private static String clientSecret;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri",
                () -> keycloak.getIssuerUrl(REALM));
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> keycloak.getJwksUri(REALM));
    }

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeAll
    static void provisionKeycloakTestUsers() {
        try (Keycloak admin = keycloak.getKeycloakAdminClient()) {
            RealmResource realm = admin.realm(REALM);

            ClientRepresentation client = realm.clients().findByClientId(CLIENT_ID).stream()
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Клиент " + CLIENT_ID + " не найден в realm " + REALM));
            clientSecret = "test-secret-" + UUID.randomUUID();
            client.setSecret(clientSecret);
            client.setDirectAccessGrantsEnabled(true);
            realm.clients().get(client.getId()).update(client);

            for (String role : List.of("OPERATOR", "DISPATCHER", "ENGINEER", "ADMIN")) {
                createUserWithRoles(realm, role.toLowerCase(Locale.ROOT), role);
            }

            RoleRepresentation guestRole = new RoleRepresentation();
            guestRole.setName("GUEST");
            guestRole.setDescription("Чужая роль для проверки 403");
            realm.roles().create(guestRole);
            createUserWithRoles(realm, "guest", "GUEST");
        }
    }

    @Test
    void testUserGetsTokenAndAccessesProtectedEndpoint() {
        String engineerToken = tokenFor("engineer");

        ResponseEntity<String> response = rest.exchange(
                "/substations", HttpMethod.GET, bearer(engineerToken), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getContentType())
                .isNotNull()
                .matches(type -> type.isCompatibleWith(MediaType.APPLICATION_JSON));
    }

    @Test
    void engineerRoleCanWriteReferenceData() throws Exception {
        String engineerToken = tokenFor("engineer");

        ResponseEntity<String> response = rest.exchange(
                "/substations", HttpMethod.POST,
                bearer(engineerToken, "{\"name\":\"ПС-110 Keycloak Engineer\"}"),
                String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(objectMapper.readTree(response.getBody()).get("name").asText())
                .isEqualTo("ПС-110 Keycloak Engineer");
    }

    @Test
    void operatorRoleGets403OnEngineerWriteEndpoint() {
        String operatorToken = tokenFor("operator");

        ResponseEntity<String> response = rest.exchange(
                "/substations", HttpMethod.POST,
                bearer(operatorToken, "{\"name\":\"ПС-110 Запрещённая\"}"),
                String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertProblem(response, "ACCESS_DENIED");
    }

    @Test
    void userWithForeignRoleGets403OnNetworkEndpoint() throws Exception {
        long substationId = createSubstation("ПС-110 Keycloak Foreign Role");
        String guestToken = tokenFor("guest");

        ResponseEntity<String> response = rest.exchange(
                "/network/" + substationId, HttpMethod.GET, bearer(guestToken), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertProblem(response, "ACCESS_DENIED");
    }

    @Test
    void allFourRealmRolesAreMappedAndAllowedToReadNetwork() throws Exception {
        long substationId = createSubstation("ПС-110 Keycloak All Roles");

        for (String role : List.of("OPERATOR", "DISPATCHER", "ENGINEER", "ADMIN")) {
            String token = tokenFor(role.toLowerCase(Locale.ROOT));
            ResponseEntity<String> response = rest.exchange(
                    "/network/" + substationId, HttpMethod.GET, bearer(token), String.class);

            assertThat(response.getStatusCode())
                    .as("realm-роль %s должна маппиться в ROLE_%s", role, role)
                    .isEqualTo(HttpStatus.OK);
        }
    }

    @Test
    void requestWithoutTokenGets401Problem() {
        ResponseEntity<String> response = rest.exchange(
                "/substations", HttpMethod.GET, HttpEntity.EMPTY, String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertProblem(response, "UNAUTHORIZED");
    }

    private long createSubstation(String name) throws Exception {
        String engineerToken = tokenFor("engineer");
        ResponseEntity<String> response = rest.exchange(
                "/substations", HttpMethod.POST,
                bearer(engineerToken, "{\"name\":\"" + name + "\"}"),
                String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        return objectMapper.readTree(response.getBody()).get("id").asLong();
    }

    private static String tokenFor(String username) {
        return keycloak.getAccessToken(REALM, CLIENT_ID, clientSecret, username, USER_PASSWORD);
    }

    private static void createUserWithRoles(RealmResource realm, String username, String... roles) {
        UserRepresentation user = new UserRepresentation();
        user.setUsername(username);
        user.setEnabled(true);
        user.setEmail(username + "@opdraft.test");
        user.setFirstName(username);
        user.setLastName("Test");
        user.setEmailVerified(true);

        CredentialRepresentation credential = new CredentialRepresentation();
        credential.setType(CredentialRepresentation.PASSWORD);
        credential.setValue(USER_PASSWORD);
        credential.setTemporary(false);
        user.setCredentials(List.of(credential));

        try (Response creation = realm.users().create(user)) {
            assertThat(creation.getStatus())
                    .as("создание тестового пользователя %s", username)
                    .isEqualTo(201);
        }

        String userId = realm.users().search(username, true).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Пользователь " + username + " не найден"))
                .getId();
        for (String role : roles) {
            RoleRepresentation roleRepresentation = realm.roles().get(role).toRepresentation();
            realm.users().get(userId).roles().realmLevel().add(List.of(roleRepresentation));
        }
    }

    private static HttpEntity<String> bearer(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return new HttpEntity<>(headers);
    }

    private static HttpEntity<String> bearer(String token, String json) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(json, headers);
    }

    private static void assertProblem(ResponseEntity<String> response, String expectedCode) {
        assertThat(response.getHeaders().getContentType())
                .isNotNull()
                .matches(type -> type.isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(response.getBody()).contains("\"code\":\"" + expectedCode + "\"");
    }
}
