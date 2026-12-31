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
import ru.opdraft.api.verifier.BlockingRuleLoader;

import java.net.URI;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Интеграционный тест жизненного цикла задачи и бланка переключений:
 * создание задачи, ручной черновик, правка операций, детерминированная
 * верификация, согласование с ЭП, исполнение, архив, RBAC и RFC 7807.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "opdraft.seed.enabled=false")
@Testcontainers
@Import(TestJwtConfiguration.class)
class BlankLifecycleIntegrationTest {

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
    @Autowired
    private BlockingRuleLoader blockingRuleLoader;

    private Long pilotSubstationId;

    @BeforeEach
    void loadPilotSeed() {
        // JDK HttpURLConnection не поддерживает PATCH — используем java.net.http.HttpClient.
        rest.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        seedLoader.load(resourceLoader.getResource(SEED_LOCATION), "test-engineer");
        pilotSubstationId = substationRepository.findFirstByName(PILOT_SUBSTATION).orElseThrow().getId();
    }

    @Test
    void fullLifecycleFromTaskToArchive() throws Exception {
        JsonNode task = body(exchange(HttpMethod.POST, URI.create("/tasks"), "operator", """
                {"substationId": %d, "text": "Вывести в ремонт ввод 1"}
                """.formatted(pilotSubstationId)), HttpStatus.CREATED);
        long taskId = task.get("id").asLong();
        assertThat(task.get("substationId").asLong()).isEqualTo(pilotSubstationId);
        assertThat(task.get("createdBy").asText()).isEqualTo("operator");

        JsonNode draft = body(exchange(HttpMethod.POST,
                URI.create("/tasks/" + taskId + "/draft"), "operator", null), HttpStatus.CREATED);
        long blankId = draft.get("id").asLong();
        assertThat(draft.get("status").asText()).isEqualTo("DRAFT");
        assertThat(draft.get("requiresManualEdit").asBoolean()).isTrue();
        assertThat(draft.get("operations")).isEmpty();
        assertThat(draft.get("version").asLong()).isZero();

        JsonNode saved = body(exchange(HttpMethod.PUT,
                URI.create("/blanks/" + blankId + "/operations"), "operator", """
                        {
                          "operations": [
                            {
                              "id": "op-1",
                              "type": "NOTIFY_DISPATCHER",
                              "targetDeviceId": "dev:Ввод 1",
                              "source": "HUMAN",
                              "note": "Уведомить диспетчера"
                            }
                          ]
                        }
                        """), HttpStatus.OK);
        assertThat(saved.get("operations")).hasSize(1);
        assertThat(saved.get("operations").get(0).get("source").asText()).isEqualTo("HUMAN");
        assertThat(saved.get("operations").get(0).get("executed").asBoolean()).isFalse();
        assertThat(saved.get("version").asLong()).isEqualTo(1);

        JsonNode report = body(exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/verify"), "engineer", null), HttpStatus.OK);
        assertThat(report.get("valid").asBoolean()).isTrue();
        assertThat(report.get("issues")).isEmpty();

        JsonNode loaded = body(exchange(HttpMethod.GET,
                URI.create("/blanks/" + blankId), "dispatcher", null), HttpStatus.OK);
        assertThat(loaded.get("status").asText()).isEqualTo("UNDER_VERIFICATION");
        assertThat(loaded.get("verification").get("valid").asBoolean()).isTrue();

        JsonNode submitted = body(exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/submit"), "operator", """
                        {"comment": "На согласование"}
                        """), HttpStatus.OK);
        assertThat(submitted.get("status").asText()).isEqualTo("ON_APPROVAL");

        JsonNode approved = body(exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/approve"), "dispatcher", """
                        {"comment": "Согласовано", "signature": "test-signature"}
                        """), HttpStatus.OK);
        assertThat(approved.get("status").asText()).isEqualTo("APPROVED");
        var approvalRow = jdbcTemplate.queryForMap(
                "SELECT signature, approved_by, approved_at FROM blanks WHERE id = ?", blankId);
        assertThat(approvalRow.get("signature")).isEqualTo("test-signature");
        assertThat(approvalRow.get("approved_by")).isEqualTo("dispatcher");
        assertThat(approvalRow.get("approved_at")).isNotNull();

        JsonNode completed = body(exchange(HttpMethod.PATCH,
                URI.create("/blanks/" + blankId + "/execution"), "operator", """
                        {"operationId": "op-1", "executed": true, "comment": "Выполнено"}
                        """), HttpStatus.OK);
        assertThat(completed.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(completed.get("operations").get(0).get("executed").asBoolean()).isTrue();
        assertThat(completed.get("operations").get(0).get("executedBy").asText()).isEqualTo("operator");

        JsonNode blankHistory = body(exchange(HttpMethod.GET,
                URI.create("/blanks/" + blankId + "/history"), "dispatcher", null), HttpStatus.OK);
        assertThat(blankHistory.get("statusHistory")).hasSize(5);
        assertThat(blankHistory.get("statusHistory").get(0).get("fromStatus").asText())
                .isEqualTo("DRAFT");
        assertThat(blankHistory.get("statusHistory").get(0).get("toStatus").asText())
                .isEqualTo("UNDER_VERIFICATION");
        assertThat(blankHistory.get("statusHistory").get(0).get("transition").asText())
                .isEqualTo("VERIFY_PASSED");
        assertThat(blankHistory.get("statusHistory").get(0).get("changedBy").asText())
                .isEqualTo("engineer");
        assertThat(blankHistory.get("statusHistory").get(0).get("changedAt").asText()).isNotBlank();
        assertThat(blankHistory.get("statusHistory").get(2).get("transition").asText())
                .isEqualTo("APPROVE");
        assertThat(blankHistory.get("statusHistory").get(2).get("changedBy").asText())
                .isEqualTo("dispatcher");
        assertThat(blankHistory.get("statusHistory").get(2).get("comment").asText())
                .isEqualTo("Согласовано");
        assertThat(blankHistory.get("verificationHistory")).hasSize(2);
        assertThat(blankHistory.get("verificationHistory").get(0).get("verifiedBy").asText())
                .isEqualTo("engineer");
        assertThat(blankHistory.get("verificationHistory").get(0).get("verifiedAt").asText())
                .isNotBlank();
        assertThat(blankHistory.get("verificationHistory").get(0).get("report").get("valid")
                .asBoolean()).isTrue();
        assertThat(blankHistory.get("verificationHistory").get(1).get("verifiedBy").asText())
                .isEqualTo("operator");

        URI archiveUri = UriComponentsBuilder.fromPath("/archive")
                .queryParam("q", "Пилотная")
                .build().encode().toUri();
        JsonNode archive = body(exchange(HttpMethod.GET, archiveUri, "engineer", null), HttpStatus.OK);
        assertThat(archive.isArray()).isTrue();
        assertThat(archive.findValuesAsText("id")).contains(String.valueOf(blankId));

        assertThat(completed.get("version").asLong()).isGreaterThan(saved.get("version").asLong());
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
        assertThat(history)
                .extracting(BlankStatusHistoryEntity::getChangedBy)
                .containsExactly("engineer", "operator", "dispatcher", "operator", "operator");
    }

    @Test
    void saveOperationsDistinguishesAuthorshipAndRejectsStaleVersion() throws Exception {
        JsonNode task = body(exchange(HttpMethod.POST, URI.create("/tasks"), "operator", """
                {"substationId": %d, "text": "Правки с авторством AI и HUMAN"}
                """.formatted(pilotSubstationId)), HttpStatus.CREATED);
        JsonNode draft = body(exchange(HttpMethod.POST,
                URI.create("/tasks/" + task.get("id").asLong() + "/draft"), "operator", null),
                HttpStatus.CREATED);
        long blankId = draft.get("id").asLong();
        assertThat(draft.get("version").asLong()).isZero();

        JsonNode saved = body(exchange(HttpMethod.PUT,
                URI.create("/blanks/" + blankId + "/operations"), "operator", """
                        {
                          "version": 0,
                          "operations": [
                            {
                              "id": "op-ai",
                              "type": "NOTIFY_DISPATCHER",
                              "targetDeviceId": "dev:Ввод 1",
                              "groupName": "Подготовка",
                              "state": "OPEN",
                              "source": "AI",
                              "note": "Черновик ИИ"
                            },
                            {
                              "id": "op-human",
                              "type": "NOTIFY_DISPATCHER",
                              "targetDeviceId": "dev:Ввод 1",
                              "source": "HUMAN",
                              "note": "Правка оператора"
                            }
                          ]
                        }
                        """), HttpStatus.OK);
        assertThat(saved.get("version").asLong()).isEqualTo(1);
        assertThat(saved.get("operations")).hasSize(2);
        assertThat(saved.get("operations").get(0).get("source").asText()).isEqualTo("AI");
        assertThat(saved.get("operations").get(0).get("groupName").asText()).isEqualTo("Подготовка");
        assertThat(saved.get("operations").get(0).get("state").asText()).isEqualTo("OPEN");
        assertThat(saved.get("operations").get(0).get("note").asText()).isEqualTo("Черновик ИИ");
        assertThat(saved.get("operations").get(1).get("source").asText()).isEqualTo("HUMAN");
        assertThat(saved.get("operations").get(1).get("note").asText()).isEqualTo("Правка оператора");

        List<JsonNode> operationJson = jdbcTemplate.queryForList(
                        "SELECT operation_json::text FROM blank_operations " +
                                "WHERE blank_id = ? AND deleted_at IS NULL ORDER BY sequence_no",
                        String.class, blankId)
                .stream()
                .map(text -> {
                    try {
                        return objectMapper.readTree(text);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                })
                .toList();
        assertThat(operationJson).hasSize(2);
        assertThat(operationJson.get(0).get("id").asText()).isEqualTo("op-ai");
        assertThat(operationJson.get(0).get("type").asText()).isEqualTo("NOTIFY_DISPATCHER");
        assertThat(operationJson.get(0).get("targetDeviceId").asText()).isEqualTo("dev:Ввод 1");
        assertThat(operationJson.get(0).has("groundingId")).isTrue();
        assertThat(operationJson.get(0).has("controlPlace")).isTrue();

        ResponseEntity<String> stale = exchange(HttpMethod.PUT,
                URI.create("/blanks/" + blankId + "/operations"), "operator", """
                        {
                          "version": 0,
                          "operations": [
                            {
                              "id": "op-stale",
                              "type": "NOTIFY_DISPATCHER",
                              "targetDeviceId": "dev:Ввод 1",
                              "source": "HUMAN"
                            }
                          ]
                        }
                        """);
        assertThat(stale.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(stale.getHeaders().getContentType())
                .matches(type -> type.isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        JsonNode problem = objectMapper.readTree(stale.getBody());
        assertThat(problem.get("status").asInt()).isEqualTo(409);
        assertThat(problem.get("code").asText()).isEqualTo("VERSION_CONFLICT");

        JsonNode unchanged = body(exchange(HttpMethod.GET,
                URI.create("/blanks/" + blankId), "operator", null), HttpStatus.OK);
        assertThat(unchanged.get("version").asLong()).isEqualTo(1);
        assertThat(unchanged.get("operations")).hasSize(2);

        JsonNode resaved = body(exchange(HttpMethod.PUT,
                URI.create("/blanks/" + blankId + "/operations"), "operator", """
                        {
                          "version": 1,
                          "operations": [
                            {
                              "id": "op-human-2",
                              "type": "NOTIFY_DISPATCHER",
                              "targetDeviceId": "dev:Ввод 1",
                              "source": "HUMAN"
                            }
                          ]
                        }
                        """), HttpStatus.OK);
        assertThat(resaved.get("version").asLong()).isEqualTo(2);
        assertThat(resaved.get("operations")).hasSize(1);
    }

    @Test
    void submitWithVerifierErrorsReturnsProblemAndNeedsCorrection() throws Exception {
        JsonNode task = body(exchange(HttpMethod.POST, URI.create("/tasks"), "operator", """
                {"substationId": %d, "text": "Некорректная последовательность"}
                """.formatted(pilotSubstationId)), HttpStatus.CREATED);
        JsonNode draft = body(exchange(HttpMethod.POST,
                URI.create("/tasks/" + task.get("id").asLong() + "/draft"), "operator", null),
                HttpStatus.CREATED);
        long blankId = draft.get("id").asLong();

        exchange(HttpMethod.PUT, URI.create("/blanks/" + blankId + "/operations"), "operator", """
                {
                  "operations": [
                    {
                      "id": "op-bad",
                      "type": "CHECK_POSITION",
                      "targetDeviceId": "dev:Нет такого аппарата",
                      "source": "HUMAN"
                    }
                  ]
                }
                """);

        JsonNode report = body(exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/verify"), "operator", null), HttpStatus.OK);
        assertThat(report.get("valid").asBoolean()).isFalse();
        assertThat(report.get("issues").get(0).get("type").asText()).isEqualTo("UNKNOWN_DEVICE");

        ResponseEntity<String> submitResponse = exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/submit"), "operator", "{}");
        assertThat(submitResponse.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(submitResponse.getHeaders().getContentType())
                .matches(type -> type.isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        JsonNode problem = objectMapper.readTree(submitResponse.getBody());
        assertThat(problem.get("code").asText()).isEqualTo("VERIFICATION_FAILED");
        assertThat(problem.get("errors")).hasSize(1);
        assertThat(problem.get("errors").get(0).get("field").asText()).isEqualTo("op-bad");

        JsonNode after = body(exchange(HttpMethod.GET,
                URI.create("/blanks/" + blankId), "operator", null), HttpStatus.OK);
        assertThat(after.get("status").asText()).isEqualTo("NEEDS_CORRECTION");
    }

    @Test
    void rejectReturnsBlankToCorrectionAndAllowsResubmission() throws Exception {
        JsonNode task = body(exchange(HttpMethod.POST, URI.create("/tasks"), "operator", """
                {"substationId": %d, "text": "Отклонение и повторная отправка"}
                """.formatted(pilotSubstationId)), HttpStatus.CREATED);
        JsonNode draft = body(exchange(HttpMethod.POST,
                URI.create("/tasks/" + task.get("id").asLong() + "/draft"), "operator", null),
                HttpStatus.CREATED);
        long blankId = draft.get("id").asLong();

        body(exchange(HttpMethod.PUT,
                URI.create("/blanks/" + blankId + "/operations"), "operator", """
                        {
                          "operations": [
                            {
                              "id": "reject-op-1",
                              "type": "NOTIFY_DISPATCHER",
                              "targetDeviceId": "dev:Ввод 1",
                              "source": "HUMAN"
                            }
                          ]
                        }
                        """), HttpStatus.OK);
        JsonNode submitted = body(exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/submit"), "operator", "{}"), HttpStatus.OK);
        assertThat(submitted.get("status").asText()).isEqualTo("ON_APPROVAL");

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
                .extracting(h -> h.getFromStatus() + "->" + h.getToStatus() + ":" + h.getTransition())
                .contains("DRAFT->ON_APPROVAL:SUBMIT", "ON_APPROVAL->NEEDS_CORRECTION:REJECT");
        assertThat(history)
                .filteredOn(h -> "REJECT".equals(h.getTransition()))
                .singleElement()
                .satisfies(h -> {
                    assertThat(h.getChangedBy()).isEqualTo("dispatcher");
                    assertThat(h.getComment()).isEqualTo("Не указана проверка отсутствия напряжения");
                });

        body(exchange(HttpMethod.PUT, URI.create("/blanks/" + blankId + "/operations"), "operator", """
                {
                  "operations": [
                    {
                      "id": "reject-op-1",
                      "type": "NOTIFY_DISPATCHER",
                      "targetDeviceId": "dev:Ввод 1",
                      "source": "HUMAN",
                      "note": "Исправлено после отклонения"
                    }
                  ]
                }
                """), HttpStatus.OK);
        JsonNode resubmitted = body(exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/submit"), "operator", "{}"), HttpStatus.OK);
        assertThat(resubmitted.get("status").asText()).isEqualTo("ON_APPROVAL");
        JsonNode reapproved = body(exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/approve"), "dispatcher", """
                        {"comment": "Согласовано повторно", "signature": "test-signature-2"}
                        """), HttpStatus.OK);
        assertThat(reapproved.get("status").asText()).isEqualTo("APPROVED");

        assertThat(auditEventRepository.findByEntityTypeAndEntityIdOrderByTimestampAsc("BLANK", blankId))
                .extracting(AuditEvent::getAction)
                .contains("BLANK_SUBMITTED", "BLANK_REJECTED", "BLANK_APPROVED");
    }

    @Test
    void approveRequiresElectronicSignature() throws Exception {
        JsonNode task = body(exchange(HttpMethod.POST, URI.create("/tasks"), "operator", """
                {"substationId": %d, "text": "Утверждение без ЭП"}
                """.formatted(pilotSubstationId)), HttpStatus.CREATED);
        JsonNode draft = body(exchange(HttpMethod.POST,
                URI.create("/tasks/" + task.get("id").asLong() + "/draft"), "operator", null),
                HttpStatus.CREATED);
        long blankId = draft.get("id").asLong();
        exchange(HttpMethod.PUT, URI.create("/blanks/" + blankId + "/operations"), "operator", """
                {
                  "operations": [
                    {
                      "id": "sign-op-1",
                      "type": "NOTIFY_DISPATCHER",
                      "targetDeviceId": "dev:Ввод 1",
                      "source": "HUMAN"
                    }
                  ]
                }
                """);
        body(exchange(HttpMethod.POST, URI.create("/blanks/" + blankId + "/submit"), "operator", "{}"),
                HttpStatus.OK);

        for (String payload : List.of("{}", "{\"signature\": \"   \"}")) {
            ResponseEntity<String> response = exchange(HttpMethod.POST,
                    URI.create("/blanks/" + blankId + "/approve"), "dispatcher", payload);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertProblem(response, "VALIDATION_ERROR");
        }
        JsonNode unchanged = body(exchange(HttpMethod.GET,
                URI.create("/blanks/" + blankId), "dispatcher", null), HttpStatus.OK);
        assertThat(unchanged.get("status").asText()).isEqualTo("ON_APPROVAL");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT signature FROM blanks WHERE id = ?", String.class, blankId)).isNull();
    }

    @Test
    void submitAllowsWarningIssuesButBlocksErrors() throws Exception {
        String ruleCode = "TEST-WARN-SUBMIT-001";
        jdbcTemplate.update("""
                INSERT INTO blocking_rules
                    (code, description, predicate_json, severity, normative_ref, created_by)
                VALUES (?, ?, ?::jsonb, 'WARNING', ?, 'test')
                ON CONFLICT (code) DO UPDATE SET
                    predicate_json = EXCLUDED.predicate_json,
                    severity = EXCLUDED.severity,
                    enabled = true,
                    deleted_at = NULL,
                    updated_at = now()
                """,
                ruleCode,
                "Предупреждение для проверки submit",
                """
                {"schemaVersion": 1, "mode": "FORBID",
                 "operationTypes": ["NOTIFY_DISPATCHER"],
                 "condition": {"fact": "target.id", "equals": "dev:Ввод 1"}}
                """,
                "Тестовый норматив");
        blockingRuleLoader.invalidate();
        try {
            JsonNode task = body(exchange(HttpMethod.POST, URI.create("/tasks"), "operator", """
                    {"substationId": %d, "text": "Отправка с предупреждением"}
                    """.formatted(pilotSubstationId)), HttpStatus.CREATED);
            JsonNode draft = body(exchange(HttpMethod.POST,
                    URI.create("/tasks/" + task.get("id").asLong() + "/draft"), "operator", null),
                    HttpStatus.CREATED);
            long blankId = draft.get("id").asLong();
            exchange(HttpMethod.PUT, URI.create("/blanks/" + blankId + "/operations"), "operator", """
                    {
                      "operations": [
                        {
                          "id": "warn-op-1",
                          "type": "NOTIFY_DISPATCHER",
                          "targetDeviceId": "dev:Ввод 1",
                          "source": "HUMAN"
                        }
                      ]
                    }
                    """);

            ResponseEntity<String> withoutExplanation = exchange(HttpMethod.POST,
                    URI.create("/blanks/" + blankId + "/submit"), "operator", "{}");
            assertThat(withoutExplanation.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertProblem(withoutExplanation, "WARNING_EXPLANATION_REQUIRED");

            String explanation = "Предупреждение принято под ответственность оператора";
            JsonNode submitted = body(exchange(HttpMethod.POST,
                    URI.create("/blanks/" + blankId + "/submit"), "operator",
                    "{\"comment\": \"" + explanation + "\"}"), HttpStatus.OK);
            assertThat(submitted.get("status").asText()).isEqualTo("ON_APPROVAL");
            JsonNode loaded = body(exchange(HttpMethod.GET,
                    URI.create("/blanks/" + blankId), "operator", null), HttpStatus.OK);
            assertThat(loaded.get("verification").get("issues")).hasSize(1);
            assertThat(loaded.get("verification").get("issues").get(0).get("severity").asText())
                    .isEqualTo("WARNING");
            assertThat(loaded.get("verification").get("issues").get(0).get("ruleId").asText())
                    .isEqualTo(ruleCode);
            List<BlankStatusHistoryEntity> history =
                    statusHistoryRepository.findByBlankIdOrderByChangedAtAscIdAsc(blankId);
            assertThat(history)
                    .filteredOn(h -> "SUBMIT".equals(h.getTransition()))
                    .singleElement()
                    .satisfies(h -> assertThat(h.getComment()).isEqualTo(explanation));
        } finally {
            jdbcTemplate.update(
                    "UPDATE blocking_rules SET enabled = false, deleted_at = now(), updated_at = now() " +
                            "WHERE code = ?", ruleCode);
            blockingRuleLoader.invalidate();
        }
    }

    @Test
    void blankMutationsLeaveAuditRecordsWithBeforeAndAfter() throws Exception {
        JsonNode task = body(exchange(HttpMethod.POST, URI.create("/tasks"), "operator", """
                {"substationId": %d, "text": "Аудит мутаций бланка"}
                """.formatted(pilotSubstationId)), HttpStatus.CREATED);
        JsonNode draft = body(exchange(HttpMethod.POST,
                URI.create("/tasks/" + task.get("id").asLong() + "/draft"), "operator", null),
                HttpStatus.CREATED);
        long blankId = draft.get("id").asLong();

        exchange(HttpMethod.PUT, URI.create("/blanks/" + blankId + "/operations"), "operator", """
                {
                  "operations": [
                    {
                      "id": "audit-op-1",
                      "type": "NOTIFY_DISPATCHER",
                      "targetDeviceId": "dev:Ввод 1",
                      "source": "HUMAN"
                    }
                  ]
                }
                """);
        exchange(HttpMethod.POST, URI.create("/blanks/" + blankId + "/verify"), "operator", null);
        exchange(HttpMethod.POST, URI.create("/blanks/" + blankId + "/submit"), "operator", "{}");
        exchange(HttpMethod.POST, URI.create("/blanks/" + blankId + "/approve"), "dispatcher",
                "{\"signature\":\"test-signature\"}");
        exchange(HttpMethod.PATCH, URI.create("/blanks/" + blankId + "/execution"), "operator",
                "{\"operationId\":\"audit-op-1\",\"executed\":true}");

        List<AuditEvent> events = auditEventRepository
                .findByEntityTypeAndEntityIdOrderByTimestampAsc("BLANK", blankId);
        assertThat(events).extracting(AuditEvent::getAction)
                .contains("BLANK_CREATED",
                        "BLANK_OPERATIONS_SAVED",
                        "BLANK_VERIFIED",
                        "BLANK_SUBMITTED",
                        "BLANK_APPROVED",
                        "BLANK_EXECUTION_UPDATED",
                        "BLANK_STATUS_CHANGED");
        assertThat(events).allSatisfy(event -> {
            assertThat(event.getActor()).isNotBlank();
            assertThat(event.getTimestamp()).isNotNull();
            assertThat(event.getAfterJson()).isNotNull();
            if (!"BLANK_CREATED".equals(event.getAction())) {
                assertThat(event.getBeforeJson()).isNotNull();
            }
        });

        AuditEvent created = events.stream()
                .filter(event -> "BLANK_CREATED".equals(event.getAction()))
                .findFirst().orElseThrow();
        assertThat(created.getActor()).isEqualTo("operator");
        assertThat(created.getBeforeJson()).isNull();
        assertThat(created.getAfterJson().path("status").asText()).isEqualTo("DRAFT");
        assertThat(created.getAfterJson().path("id").asLong()).isEqualTo(blankId);

        AuditEvent operationsSaved = events.stream()
                .filter(event -> "BLANK_OPERATIONS_SAVED".equals(event.getAction()))
                .findFirst().orElseThrow();
        assertThat(operationsSaved.getBeforeJson().path("operations")).isEmpty();
        assertThat(operationsSaved.getAfterJson().path("operations")).hasSize(1);
        assertThat(operationsSaved.getAfterJson().path("operations").get(0).path("id").asText())
                .isEqualTo("audit-op-1");
    }

    @Test
    void approveInDraftReturnsStatusConflictProblem() throws Exception {
        JsonNode task = body(exchange(HttpMethod.POST, URI.create("/tasks"), "operator", """
                {"substationId": %d, "text": "Согласовать черновик"}
                """.formatted(pilotSubstationId)), HttpStatus.CREATED);
        JsonNode draft = body(exchange(HttpMethod.POST,
                URI.create("/tasks/" + task.get("id").asLong() + "/draft"), "operator", null),
                HttpStatus.CREATED);
        long blankId = draft.get("id").asLong();

        ResponseEntity<String> response = exchange(HttpMethod.POST,
                URI.create("/blanks/" + blankId + "/approve"), "dispatcher", """
                        {"signature": "test-signature"}
                        """);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getHeaders().getContentType())
                .matches(type -> type.isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        JsonNode problem = objectMapper.readTree(response.getBody());
        assertThat(problem.get("status").asInt()).isEqualTo(409);
        assertThat(problem.get("code").asText()).isEqualTo("INVALID_STATUS");
        assertThat(problem.get("detail").asText()).contains("DRAFT");
    }

    @Test
    void rbacAndConfigFlagsEnforced() throws Exception {
        ResponseEntity<String> unauthenticated = rest.exchange(
                "/config", HttpMethod.GET, HttpEntity.EMPTY, String.class);
        assertThat(unauthenticated.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertProblem(unauthenticated, "UNAUTHORIZED");

        ResponseEntity<String> config = rest.exchange(
                "/config", HttpMethod.GET, new HttpEntity<>(headers("operator")), String.class);
        assertThat(config.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode configBody = objectMapper.readTree(config.getBody());
        assertThat(configBody.get("aiAvailable").asBoolean()).isFalse();
        assertThat(configBody.get("manualMode").asBoolean()).isTrue();

        ResponseEntity<String> forbidden = exchange(HttpMethod.POST,
                URI.create("/blanks/1/approve"), "operator", """
                        {"signature": "test-signature"}
                        """);
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertProblem(forbidden, "ACCESS_DENIED");

        ResponseEntity<String> dispatcherSubmit = exchange(HttpMethod.POST,
                URI.create("/blanks/1/submit"), "dispatcher", "{}");
        assertThat(dispatcherSubmit.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertProblem(dispatcherSubmit, "ACCESS_DENIED");

        ResponseEntity<String> operatorReject = exchange(HttpMethod.POST,
                URI.create("/blanks/1/reject"), "operator", "{\"reason\":\"Запрещено\"}");
        assertThat(operatorReject.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertProblem(operatorReject, "ACCESS_DENIED");

        ResponseEntity<String> engineerApprove = exchange(HttpMethod.POST,
                URI.create("/blanks/1/approve"), "engineer", "{\"signature\":\"sig\"}");
        assertThat(engineerApprove.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertProblem(engineerApprove, "ACCESS_DENIED");

        ResponseEntity<String> forbiddenTask = exchange(HttpMethod.POST,
                URI.create("/tasks"), "guest", """
                        {"substationId": %d, "text": "Запрещено"}
                        """.formatted(pilotSubstationId));
        assertThat(forbiddenTask.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertProblem(forbiddenTask, "ACCESS_DENIED");
    }

    @Test
    void dashboardListsFilterTasksBlanksAndBuildNotifications() throws Exception {
        String title = "Дашборд: вывод линии 110 кВ";
        JsonNode task = body(exchange(HttpMethod.POST, URI.create("/tasks"), "operator", """
                {"substationId": %d, "text": "%s"}
                """.formatted(pilotSubstationId, title)), HttpStatus.CREATED);
        long taskId = task.get("id").asLong();
        JsonNode draft = body(exchange(HttpMethod.POST,
                URI.create("/tasks/" + taskId + "/draft"), "operator", null), HttpStatus.CREATED);
        long blankId = draft.get("id").asLong();

        URI mineTasks = URI.create("/tasks?mine=true&substationId=" + pilotSubstationId);
        JsonNode operatorTasks = body(exchange(HttpMethod.GET, mineTasks, "operator", null), HttpStatus.OK);
        assertThat(ids(operatorTasks)).contains(taskId);
        assertThat(findLongId(operatorTasks, taskId).get("blankId").asLong()).isEqualTo(blankId);
        JsonNode dispatcherTasks = body(exchange(HttpMethod.GET, mineTasks, "dispatcher", null), HttpStatus.OK);
        assertThat(ids(dispatcherTasks)).doesNotContain(taskId);

        String draftFilter = "/blanks?substationId=" + pilotSubstationId + "&status=DRAFT";
        JsonNode operatorBlanks = body(exchange(HttpMethod.GET,
                URI.create(draftFilter + "&mine=true"), "operator", null), HttpStatus.OK);
        JsonNode listed = findLongId(operatorBlanks, blankId);
        assertThat(listed.get("title").asText()).isEqualTo(title);
        assertThat(listed.get("substationId").asLong()).isEqualTo(pilotSubstationId);
        assertThat(listed.get("substationName").asText()).isEqualTo(PILOT_SUBSTATION);
        assertThat(listed.get("status").asText()).isEqualTo("DRAFT");
        assertThat(listed.get("requiresManualEdit").asBoolean()).isTrue();
        assertThat(listed.get("createdBy").asText()).isEqualTo("operator");
        JsonNode dispatcherBlanks = body(exchange(HttpMethod.GET,
                URI.create(draftFilter + "&mine=true"), "dispatcher", null), HttpStatus.OK);
        assertThat(ids(dispatcherBlanks)).doesNotContain(blankId);

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        JsonNode todayBlanks = body(exchange(HttpMethod.GET,
                URI.create("/blanks?substationId=" + pilotSubstationId
                        + "&dateFrom=" + today + "&dateTo=" + today), "operator", null), HttpStatus.OK);
        assertThat(ids(todayBlanks)).contains(blankId);
        JsonNode futureBlanks = body(exchange(HttpMethod.GET,
                URI.create("/blanks?substationId=" + pilotSubstationId
                        + "&dateFrom=" + today.plusDays(1)), "operator", null), HttpStatus.OK);
        assertThat(ids(futureBlanks)).doesNotContain(blankId);
        JsonNode completedBlanks = body(exchange(HttpMethod.GET,
                URI.create("/blanks?status=COMPLETED"), "operator", null), HttpStatus.OK);
        assertThat(ids(completedBlanks)).doesNotContain(blankId);

        JsonNode operatorNotifications = body(exchange(HttpMethod.GET,
                URI.create("/notifications"), "operator", null), HttpStatus.OK);
        JsonNode draftNotification = findStringId(operatorNotifications, "draft:" + blankId);
        assertThat(draftNotification.get("type").asText()).isEqualTo("DRAFT_READY");
        assertThat(draftNotification.get("title").asText()).isEqualTo("Черновик OpDraft готов");
        assertThat(draftNotification.get("blankId").asLong()).isEqualTo(blankId);
        assertThat(draftNotification.get("taskId").asLong()).isEqualTo(taskId);

        JsonNode dispatcherNotifications = body(exchange(HttpMethod.GET,
                URI.create("/notifications"), "dispatcher", null), HttpStatus.OK);
        assertThat(hasStringId(dispatcherNotifications, "draft:" + blankId)).isFalse();

        body(exchange(HttpMethod.PUT, URI.create("/blanks/" + blankId + "/operations"), "operator", """
                {
                  "operations": [
                    {
                      "id": "dash-op-1",
                      "type": "NOTIFY_DISPATCHER",
                      "targetDeviceId": "dev:Ввод 1",
                      "source": "HUMAN"
                    }
                  ]
                }
                """), HttpStatus.OK);
        body(exchange(HttpMethod.POST, URI.create("/blanks/" + blankId + "/submit"), "operator", "{}"),
                HttpStatus.OK);

        JsonNode dispatcherAfterSubmit = body(exchange(HttpMethod.GET,
                URI.create("/notifications"), "dispatcher", null), HttpStatus.OK);
        JsonNode approvalNotification = findStringId(dispatcherAfterSubmit, "approval:" + blankId);
        assertThat(approvalNotification.get("type").asText()).isEqualTo("APPROVAL_REQUIRED");
        assertThat(approvalNotification.get("title").asText()).isEqualTo("Бланк ждёт утверждения");
        assertThat(approvalNotification.get("message").asText()).contains("№" + blankId);
        JsonNode engineerNotifications = body(exchange(HttpMethod.GET,
                URI.create("/notifications"), "engineer", null), HttpStatus.OK);
        assertThat(hasStringId(engineerNotifications, "approval:" + blankId)).isFalse();
    }

    private static List<Long> ids(JsonNode array) {
        List<Long> ids = new ArrayList<>();
        array.forEach(node -> ids.add(node.get("id").asLong()));
        return ids;
    }

    private static JsonNode findLongId(JsonNode array, long id) {
        for (JsonNode node : array) {
            if (node.path("id").asLong() == id) {
                return node;
            }
        }
        throw new AssertionError("Не найден элемент с id=" + id);
    }

    private static JsonNode findStringId(JsonNode array, String id) {
        for (JsonNode node : array) {
            if (id.equals(node.path("id").asText())) {
                return node;
            }
        }
        throw new AssertionError("Не найден элемент с id=" + id);
    }

    private static boolean hasStringId(JsonNode array, String id) {
        for (JsonNode node : array) {
            if (id.equals(node.path("id").asText())) {
                return true;
            }
        }
        return false;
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

    private static void assertProblem(ResponseEntity<String> response, String expectedCode) {
        assertThat(response.getHeaders().getContentType())
                .isNotNull()
                .matches(type -> type.isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(response.getBody()).contains("\"code\":\"" + expectedCode + "\"");
    }
}
