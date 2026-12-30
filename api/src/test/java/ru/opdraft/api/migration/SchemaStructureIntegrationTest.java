package ru.opdraft.api.migration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Прогон миграций Flyway на чистой PostgreSQL в Testcontainers и проверка
 * структуры справочников (ТЗ 04, раздел 6).
 */
@SpringBootTest
@Testcontainers
class SchemaStructureIntegrationTest {

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbc;

    private static final List<String> REFERENCE_TABLES = List.of(
            "substations", "bays", "devices", "device_aliases", "groundings", "blocking_rules");

    private static final List<String> AUDIT_COLUMNS = List.of(
            "created_by", "created_at", "updated_at", "deleted_at");

    @Test
    void blankEntitiesHaveVersionJsonbOperationsAndStatusHistory() {
        List<String> tables = jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables " +
                        "WHERE table_schema = current_schema() AND table_type = 'BASE TABLE'",
                String.class);
        assertThat(tables).contains("blanks", "blank_operations", "blank_status_history");

        Map<String, Map<String, Object>> blankColumns = columnsOf("blanks");
        assertThat(blankColumns.get("version")).isNotNull();
        assertThat(blankColumns.get("version").get("data_type")).isEqualTo("bigint");
        assertThat(blankColumns.get("version").get("is_nullable")).isEqualTo("NO");

        Map<String, Map<String, Object>> operationColumns = columnsOf("blank_operations");
        assertThat(operationColumns.get("operation_json")).isNotNull();
        assertThat(operationColumns.get("operation_json").get("data_type")).isEqualTo("jsonb");
        assertThat(operationColumns.get("operation_json").get("is_nullable")).isEqualTo("NO");
        assertThat(operationColumns.get("source").get("is_nullable")).isEqualTo("NO");

        Map<String, Map<String, Object>> historyColumns = columnsOf("blank_status_history");
        assertThat(historyColumns.keySet()).containsAll(AUDIT_COLUMNS);
        assertThat(historyColumns.keySet()).contains(
                "blank_id", "from_status", "to_status", "transition",
                "comment", "changed_by", "changed_at");

        assertForeignKeys("blank_status_history", Map.of("blank_id", "blanks"));
        List<String> historyIndexes = jdbc.queryForList(
                "SELECT indexdef FROM pg_indexes WHERE schemaname = current_schema() " +
                        "AND tablename = 'blank_status_history' " +
                        "AND indexname = 'idx_blank_status_history_blank_id'",
                String.class);
        assertThat(historyIndexes).hasSize(1);
        assertThat(historyIndexes.get(0)).contains("blank_id", "changed_at");
    }

    @Test
    void flywayMigrationAppliesOnCleanDatabase() {
        Integer successful = jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE success = true", Integer.class);
        assertThat(successful).isGreaterThanOrEqualTo(1);

        String description = jdbc.queryForObject(
                "SELECT description FROM flyway_schema_history WHERE version = '1'", String.class);
        assertThat(description).isEqualTo("init schema");
    }

    @Test
    void allReferenceTablesExist() {
        List<String> tables = jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables " +
                        "WHERE table_schema = current_schema() AND table_type = 'BASE TABLE'",
                String.class);

        assertThat(tables).containsAll(REFERENCE_TABLES);
    }

    @Test
    void everyTableHasAuditColumnsAndSoftDelete() {
        for (String table : REFERENCE_TABLES) {
            Map<String, Map<String, Object>> columns = columnsOf(table);

            assertThat(columns.keySet())
                    .as("audit columns of %s", table)
                    .containsAll(AUDIT_COLUMNS);

            assertThat(columns.get("created_by").get("is_nullable"))
                    .as("created_by NOT NULL in %s", table)
                    .isEqualTo("NO");
            assertThat(columns.get("updated_at").get("is_nullable"))
                    .as("updated_at NOT NULL in %s", table)
                    .isEqualTo("NO");
            assertThat(columns.get("deleted_at").get("is_nullable"))
                    .as("deleted_at nullable in %s", table)
                    .isEqualTo("YES");
            assertThat(columns.get("deleted_at").get("data_type"))
                    .as("deleted_at type in %s", table)
                    .isEqualTo("timestamp with time zone");
            assertThat(columns.get("updated_at").get("data_type"))
                    .as("updated_at type in %s", table)
                    .isEqualTo("timestamp with time zone");
        }
    }

    @Test
    void foreignKeysAndNameIndexesExist() {
        assertForeignKeys("bays", Map.of("substation_id", "substations"));
        assertForeignKeys("devices", Map.of("bay_id", "bays"));
        assertForeignKeys("device_aliases", Map.of("device_id", "devices"));
        assertForeignKeys("groundings", Map.of("device_id", "devices"));

        assertIndex("idx_substations_name", "substations", "name");
        assertIndex("idx_bays_substation_id", "bays", "substation_id");
        assertIndex("idx_bays_name", "bays", "name");
        assertIndex("idx_devices_bay_id", "devices", "bay_id");
        assertIndex("idx_devices_name", "devices", "name");
        assertIndex("idx_device_aliases_device_id", "device_aliases", "device_id");
        assertIndex("idx_device_aliases_alias", "device_aliases", "alias");
        assertIndex("idx_device_aliases_normalized_alias", "device_aliases", "normalized_alias");
        assertIndex("idx_groundings_device_id", "groundings", "device_id");
        assertIndex("idx_groundings_name", "groundings", "name");
        assertIndex("uq_blocking_rules_code", "blocking_rules", "code");
        assertIndex("idx_blocking_rules_enabled", "blocking_rules", "enabled");
    }

    @Test
    void constraintsRestrictAllowedValues() {
        String sourceConstraint = jdbc.queryForObject(
                "SELECT pg_get_constraintdef(oid) FROM pg_constraint " +
                        "WHERE conrelid = 'device_aliases'::regclass AND contype = 'c'",
                String.class);
        assertThat(sourceConstraint).contains("MANUAL", "AUTO");

        String groundingConstraint = jdbc.queryForObject(
                "SELECT pg_get_constraintdef(oid) FROM pg_constraint " +
                        "WHERE conrelid = 'groundings'::regclass AND contype = 'c'",
                String.class);
        assertThat(groundingConstraint).contains("BUILT_IN", "PORTABLE");

        String severityConstraint = jdbc.queryForObject(
                "SELECT pg_get_constraintdef(oid) FROM pg_constraint " +
                        "WHERE conrelid = 'blocking_rules'::regclass AND contype = 'c' " +
                        "AND pg_get_constraintdef(oid) LIKE '%severity%'",
                String.class);
        assertThat(severityConstraint).contains("ERROR", "WARNING");
    }

    private Map<String, Map<String, Object>> columnsOf(String table) {
        return jdbc.query(
                "SELECT column_name, data_type, is_nullable FROM information_schema.columns " +
                        "WHERE table_schema = current_schema() AND table_name = ?",
                rs -> {
                    Map<String, Map<String, Object>> result = new java.util.HashMap<>();
                    while (rs.next()) {
                        result.put(rs.getString("column_name"), Map.of(
                                "data_type", rs.getString("data_type"),
                                "is_nullable", rs.getString("is_nullable")));
                    }
                    return result;
                },
                table);
    }

    private void assertForeignKeys(String table, Map<String, String> expected) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT kcu.column_name, ccu.table_name AS referenced_table " +
                        "FROM information_schema.table_constraints tc " +
                        "JOIN information_schema.key_column_usage kcu " +
                        "  ON tc.constraint_name = kcu.constraint_name " +
                        " AND tc.table_schema = kcu.table_schema " +
                        "JOIN information_schema.constraint_column_usage ccu " +
                        "  ON ccu.constraint_name = tc.constraint_name " +
                        " AND ccu.table_schema = tc.table_schema " +
                        "WHERE tc.constraint_type = 'FOREIGN KEY' AND tc.table_name = ?",
                table);

        for (Map.Entry<String, String> entry : expected.entrySet()) {
            assertThat(rows)
                    .as("FK %s.%s -> %s", table, entry.getKey(), entry.getValue())
                    .anySatisfy(row -> {
                        assertThat(row.get("column_name")).isEqualTo(entry.getKey());
                        assertThat(row.get("referenced_table")).isEqualTo(entry.getValue());
                    });
        }
    }

    private void assertIndex(String indexName, String table, String column) {
        List<String> definitions = jdbc.queryForList(
                "SELECT indexdef FROM pg_indexes WHERE schemaname = current_schema() " +
                        "AND tablename = ? AND indexname = ?",
                String.class, table, indexName);

        assertThat(definitions)
                .as("index %s on %s(%s)", indexName, table, column)
                .hasSize(1);
        assertThat(definitions.get(0)).contains("(" + column + ")");
    }
}
