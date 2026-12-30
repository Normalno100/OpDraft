package ru.opdraft.api.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ResourceLoader;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.util.UriComponentsBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import ru.opdraft.api.entity.AuditEvent;
import ru.opdraft.api.entity.BlankStatusHistoryEntity;
import ru.opdraft.api.repository.AuditEventRepository;
import ru.opdraft.api.repository.BlankStatusHistoryRepository;
import ru.opdraft.api.repository.SubstationRepository;
import ru.opdraft.api.security.TestJwtConfiguration;
import ru.opdraft.api.security.TestJwtSupport;
import ru.opdraft.api.seed.SubstationSeedLoader;

import java.net.URI;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Сценарные тесты жизненного цикла бланка через Testcontainers (PostgreSQL 16):
 * полный цикл, ручной режим без ИИ, отклонение утверждающим и отмена заявителем.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "opdraft.seed.enabled=false")
@Testcontainers
@Import(TestJwtConfiguration.class)
class LifecycleScenarioIntegrationTest {

    private static final String SEED_LOCATION = "classpath:seeds/pilot-substation.yaml";
    private static final String PILOT_SUBSTATION = "ПС-10 «Пилотная»";

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private TestRestTemplate rest;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private SubstationSeedLoader seedLoader;
    @Autowired
    private ResourceLoader resourceLoader;
    @Autowired
    private SubstationRepository substationRepository;
    @Autowired
    private AuditEventRepository auditEventRepository;
    @Autowired
    private BlankStatusHistoryRepository statusHistoryRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long pilotSubstationId;

    @BeforeEach
    void setUp() {
        rest.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        seedLoader.load(resourceLoader.getResource(SEED_LOCATION), "test-engineer");
        pilotSubstationId = substationRepository.findFirstByName(PILOT_SUBSTATION).orElseThrow().getId();
    }

    @Test
    void fullBlankLifecycleScenario() throws Exception {
        long blankId = createDraftWithOperation("op-full-1", "NOTIFY_DISPATCHER", "HUMAN");

        JsonNode verified = body(exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/verify"), "engineer", null), HttpStatus.OK);
        assertThat(verified.get("valid").asBoolean()).isTrue();
        assertThat(statusOf(blankId, "engineer")).isEqualTo("UNDER_VERIFICATION");

        JsonNode submitted = body(exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/submit"), "operator", """
                        {"comment": "На согласование"}
                        """), HttpStatus.OK);
        assertThat(submitted.get("status").asText()).isEqualTo("ON_APPROVAL");

        JsonNode approved = body(exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/approve"), "dispatcher", """
                        {"comment": "Согласовано", "signature": "scenario-signature"}
                        """), HttpStatus.OK);
        assertThat(approved.get("status").asText()).isEqualTo("APPROVED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT signature FROM blanks WHERE id = ?", String.class, blankId))
                .isEqualTo("scenario-signature");

        JsonNode completed = body(exchange(HttpMethod.PATCH,
                URI.create("/blanks/" + blankId + "/execution"), "operator", """
                        {"operationId": "op-full-1", "executed": true, "comment": "Выполнено"}
                        """), HttpStatus.OK);
        assertThat(completed.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(completed.get("operations").get(0).get("executed").asBoolean()).isTrue();

        List<BlankStatusHistoryEntity> history =
                statusHistoryRepository.findByBlankIdOrderByChangedAtAscIdAsc(blankId);
        assertThat(history)
                .extracting(h -> h.getFromStatus() + "->" + h.getToStatus() + ":" + h.getTransition())
                .containsExactly(
                        "DRAFT->UNDER_VERIFICATION:VERIFY_PASSED",
                        "UNDER_VERIFICATION->ON_APPROVAL:SUBMIT",
                        "ON_APPROVAL->APPROVED:APPROVE",
                        "APPROVED->IN_EXECUTION:START_EXECUTION",
                        "IN_EXECUTION->COMPLETED:COMPLETE");

        URI archiveUri = UriComponentsBuilder.fromPath("/archive")
                .queryParam("q", "Пилотная")
                .build().encode().toUri();
        JsonNode archive = body(exchange(HttpMethod.GET, archiveUri, "engineer", null), HttpStatus.OK);
        assertThat(archive.findValuesAsText("id")).contains(String.valueOf(blankId));
    }

    @Test
    void manualModeWithoutAiScenario() throws Exception {
        JsonNode config = body(exchange(HttpMethod.GET, URI.create("/config"), "operator", null),
                HttpStatus.OK);
        assertThat(config.get("aiAvailable").asBoolean()).isFalse();
        assertThat(config.get("manualMode").asBoolean()).isTrue();

        JsonNode task = body(exchange(HttpMethod.POST, URI.create("/tasks"), "operator", """
                {"substationId": %d, "text": "Ручной режим без ИИ"}
                """.formatted(pilotSubstationId)), HttpStatus.CREATED);
        JsonNode draft = body(exchange(HttpMethod.POST,
                URI.create("/tasks/" + task.get("id").asLong() + "/draft"), "operator", null),
                HttpStatus.CREATED);
        long blankId = draft.get("id").asLong();
        assertThat(draft.get("status").asText()).isEqualTo("DRAFT");
        assertThat(draft.get("requiresManualEdit").asBoolean()).isTrue();
        assertThat(draft.get("operations")).isEmpty();

        JsonNode saved = body(exchange(HttpMethod.PUT,
                URI.create("/blanks/" + blankId + "/operations"), "operator", """
                        {
                          "operations": [
                            {
                              "id": "op-manual-1",
                              "type": "NOTIFY_DISPATCHER",
                              "targetDeviceId": "dev:Ввод 1",
                              "source": "HUMAN",
                              "note": "Составлено вручную"
                            }
                          ]
                        }
                        """), HttpStatus.OK);
        assertThat(saved.get("requiresManualEdit").asBoolean()).isFalse();
        assertThat(saved.get("operations")).allSatisfy(op ->
                assertThat(op.get("source").asText()).isEqualTo("HUMAN"));

        body(exchange(HttpMethod.POST, URI.create("/blanks/" + blankId + "/verify"), "operator", null),
                HttpStatus.OK);
        body(exchange(HttpMethod.POST, URI.create("/blanks/" + blankId + "/submit"), "operator", "{}"),
                HttpStatus.OK);
        body(exchange(HttpMethod.POST, URI.create("/blanks/" + blankId + "/approve"), "dispatcher", """
                {"signature": "manual-mode-signature"}
                """), HttpStatus.OK);
        JsonNode completed = body(exchange(HttpMethod.PATCH,
                URI.create("/blanks/" + blankId + "/execution"), "operator", """
                        {"operationId": "op-manual-1", "executed": true}
                        """), HttpStatus.OK);
        assertThat(completed.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(completed.get("operations")).allSatisfy(op ->
                assertThat(op.get("source").asText()).isEqualTo("HUMAN"));
    }

    @Test
    void approverRejectionScenario() throws Exception {
        long blankId = createDraftWithOperation("op-reject-1", "NOTIFY_DISPATCHER", "HUMAN");
        body(exchange(HttpMethod.POST, URI.create("/blanks/" + blankId + "/submit"), "operator", "{}"),
                HttpStatus.OK);

        JsonNode rejected = body(exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/reject"), "dispatcher", """
                        {"reason": "Не указана проверка отсутствия напряжения"}
                        """), HttpStatus.OK);
        assertThat(rejected.get("status").asText()).isEqualTo("NEEDS_CORRECTION");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT rejection_reason FROM blanks WHERE id = ?", String.class, blankId))
                .isEqualTo("Не указана проверка отсутствия напряжения");

        List<BlankStatusHistoryEntity> history =
                statusHistoryRepository.findByBlankIdOrderByChangedAtAscIdAsc(blankId);
        assertThat(history)
                .filteredOn(h -> "REJECT".equals(h.getTransition()))
                .singleElement()
                .satisfies(h -> {
                    assertThat(h.getFromStatus()).isEqualTo("ON_APPROVAL");
                    assertThat(h.getToStatus()).isEqualTo("NEEDS_CORRECTION");
                    assertThat(h.getChangedBy()).isEqualTo("dispatcher");
                    assertThat(h.getComment()).isEqualTo("Не указана проверка отсутствия напряжения");
                });
        assertThat(auditEventRepository.findByEntityTypeAndEntityIdOrderByTimestampAsc("BLANK", blankId))
                .extracting(AuditEvent::getAction)
                .contains("BLANK_SUBMITTED", "BLANK_REJECTED");
    }

    @Test
    void applicantCancellationScenario() throws Exception {
        long blankId = createDraftWithOperation("op-cancel-1", "NOTIFY_DISPATCHER", "HUMAN");
        body(exchange(HttpMethod.POST, URI.create("/blanks/" + blankId + "/submit"), "operator", "{}"),
                HttpStatus.OK);

        ResponseEntity<String> forbidden = exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/cancel"), "dispatcher", """
                        {"comment": "Не моя заявка"}
                        """);
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(forbidden.getBody()).contains("\"code\":\"ACCESS_DENIED\"");

        JsonNode cancelled = body(exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/cancel"), "operator", """
                        {"comment": "Отзываю до согласования"}
                        """), HttpStatus.OK);
        assertThat(cancelled.get("status").asText()).isEqualTo("DRAFT");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT submitted_at IS NULL FROM blanks WHERE id = ?", Boolean.class, blankId))
                .isTrue();

        List<BlankStatusHistoryEntity> history =
                statusHistoryRepository.findByBlankIdOrderByChangedAtAscIdAsc(blankId);
        assertThat(history)
                .filteredOn(h -> "CANCEL".equals(h.getTransition()))
                .singleElement()
                .satisfies(h -> {
                    assertThat(h.getFromStatus()).isEqualTo("ON_APPROVAL");
                    assertThat(h.getToStatus()).isEqualTo("DRAFT");
                    assertThat(h.getChangedBy()).isEqualTo("operator");
                    assertThat(h.getComment()).isEqualTo("Отзываю до согласования");
                });
        assertThat(auditEventRepository.findByEntityTypeAndEntityIdOrderByTimestampAsc("BLANK", blankId))
                .extracting(AuditEvent::getAction)
                .contains("BLANK_SUBMITTED", "BLANK_CANCELLED");

        // После отмены бланк снова доступен для правки и повторной отправки.
        body(exchange(HttpMethod.POST, URI.create("/blanks/" + blankId + "/submit"), "operator", "{}"),
                HttpStatus.OK);
        ResponseEntity<String> cancelDraft = exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/cancel"), "operator", "{}");
        assertThat(cancelDraft.getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<String> cancelAgain = exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/cancel"), "operator", "{}");
        assertThat(cancelAgain.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(cancelAgain.getBody()).contains("\"code\":\"INVALID_STATUS\"");
    }

    private long createDraftWithOperation(String operationId, String type, String source)
            throws Exception {
        JsonNode task = body(exchange(HttpMethod.POST, URI.create("/tasks"), "operator", """
                {"substationId": %d, "text": "Сценарий: %s"}
                """.formatted(pilotSubstationId, operationId)), HttpStatus.CREATED);
        JsonNode draft = body(exchange(HttpMethod.POST,
                URI.create("/tasks/" + task.get("id").asLong() + "/draft"), "operator", null),
                HttpStatus.CREATED);
        long blankId = draft.get("id").asLong();
        body(exchange(HttpMethod.PUT, URI.create("/blanks/" + blankId + "/operations"), "operator", """
                {
                  "operations": [
                    {
                      "id": "%s",
                      "type": "%s",
                      "targetDeviceId": "dev:Ввод 1",
                      "source": "%s"
                    }
                  ]
                }
                """.formatted(operationId, type, source)), HttpStatus.OK);
        return blankId;
    }

    private String statusOf(long blankId, String user) throws Exception {
        return body(exchange(HttpMethod.GET, URI.create("/blanks/" + blankId), user, null),
                HttpStatus.OK).get("status").asText();
    }

    private ResponseEntity<String> exchange(HttpMethod method, URI uri, String user, String json) {
        HttpEntity<String> entity;
        if (json == null) {
            entity = new HttpEntity<>(headers(user));
        } else {
            HttpHeaders headers = headers(user);
            headers.setContentType(MediaType.APPLICATION_JSON);
            entity = new HttpEntity<>(json, headers);
        }
        return rest.exchange(uri, method, entity, String.class);
    }

    private JsonNode body(ResponseEntity<String> response, HttpStatus expected) throws Exception {
        assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(expected);
        assertThat(response.getBody()).isNotNull();
        return objectMapper.readTree(response.getBody());
    }

    private static HttpHeaders headers(String user) {
        String role = user.equals("guest") ? "GUEST" : user.toUpperCase(Locale.ROOT);
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(TestJwtSupport.token(user, role));
        return headers;
    }
}
