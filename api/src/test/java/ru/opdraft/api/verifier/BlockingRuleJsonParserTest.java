package ru.opdraft.api.verifier;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import ru.opdraft.core.model.OperationType;
import ru.opdraft.core.verifier.BlockingRule;
import ru.opdraft.core.verifier.BlockingRuleMode;
import ru.opdraft.core.verifier.RuleSeverity;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BlockingRuleJsonParserTest {

    private final BlockingRuleJsonParser parser = new BlockingRuleJsonParser(new ObjectMapper());

    @Test
    void parsesValidRuleWithAllPredicateNodes() {
        String json = """
                {
                  "schemaVersion": 1,
                  "mode": "REQUIRE",
                  "operationTypes": ["GROUND", "CONNECT"],
                  "condition": {
                    "all": [
                      {"fact": "target.energized", "in": [true, false]},
                      {"any": [
                        {"fact": "target.type", "equals": "GROUNDING_SWITCH"},
                        {"not": {"fact": "target.state", "equals": "UNKNOWN"}}
                      ]},
                      {
                        "fact": "priorOperationExists",
                        "operationTypes": ["CHECK_ABSENT_VOLTAGE"],
                        "sameTarget": true,
                        "equals": true
                      }
                    ]
                  }
                }
                """;

        BlockingRule rule = parser.parse("PILOT-TEST", "Описание", json, "WARNING", "Норматив");

        assertThat(rule.ruleId()).isEqualTo("PILOT-TEST");
        assertThat(rule.description()).isEqualTo("Описание");
        assertThat(rule.normativeRef()).isEqualTo("Норматив");
        assertThat(rule.severity()).isEqualTo(RuleSeverity.WARNING);
        assertThat(rule.mode()).isEqualTo(BlockingRuleMode.REQUIRE);
        assertThat(rule.operationTypes()).containsExactly(OperationType.GROUND, OperationType.CONNECT);
        assertThat(rule.condition()).isInstanceOf(ru.opdraft.core.verifier.RulePredicate.All.class);
    }

    @Test
    void absentOperationTypesMeansAnyOperation() {
        String json = """
                {
                  "schemaVersion": 1,
                  "mode": "FORBID",
                  "condition": {"fact": "target.state", "equals": "UNKNOWN"}
                }
                """;

        BlockingRule rule = parser.parse("ANY-OP", "Любая операция", json, "ERROR", "Норматив");

        assertThat(rule.operationTypes()).isEqualTo(Set.of());
        assertThat(rule.appliesTo(OperationType.HANG_SIGN)).isTrue();
    }

    @Test
    void rejectsInvalidSchemaVersionAndUnknownFields() {
        assertThatThrownBy(() -> parser.parse("R", "D", """
                {"schemaVersion": 2, "mode": "FORBID",
                 "condition": {"fact": "target.energized", "equals": true}}
                """, "ERROR", "N"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("schemaVersion");

        assertThatThrownBy(() -> parser.parse("R", "D", """
                {"schemaVersion": 1, "mode": "FORBID", "extra": true,
                 "condition": {"fact": "target.energized", "equals": true}}
                """, "ERROR", "N"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("extra");
    }

    @Test
    void rejectsUnknownFactAndUnknownOperationType() {
        assertThatThrownBy(() -> parser.parse("R", "D", """
                {"schemaVersion": 1, "mode": "FORBID",
                 "condition": {"fact": "target.unknownFact", "equals": true}}
                """, "ERROR", "N"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Неизвестный факт");

        assertThatThrownBy(() -> parser.parse("R", "D", """
                {"schemaVersion": 1, "mode": "FORBID", "operationTypes": ["NO_SUCH_OP"],
                 "condition": {"fact": "target.energized", "equals": true}}
                """, "ERROR", "N"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Неизвестный тип операции");
    }

    @Test
    void rejectsInvalidModeSeverityAndFactShape() {
        assertThatThrownBy(() -> parser.parse("R", "D", """
                {"schemaVersion": 1, "mode": "DENY",
                 "condition": {"fact": "target.energized", "equals": true}}
                """, "ERROR", "N"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mode");

        assertThatThrownBy(() -> parser.parse("R", "D", """
                {"schemaVersion": 1, "mode": "FORBID",
                 "condition": {"fact": "target.energized", "equals": true}}
                """, "FATAL", "N"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("severity");

        assertThatThrownBy(() -> parser.parse("R", "D", """
                {"schemaVersion": 1, "mode": "FORBID",
                 "condition": {"fact": "target.energized", "equals": true, "in": [true]}}
                """, "ERROR", "N"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ровно одно");

        assertThatThrownBy(() -> parser.parse("R", "D", """
                {"schemaVersion": 1, "mode": "FORBID",
                 "condition": {"all": []}}
                """, "ERROR", "N"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("непустым");
    }

    @Test
    void rejectsInvalidJsonAndIncompatibleNestedList() {
        assertThatThrownBy(() -> parser.parse("R", "D", "{not json", "ERROR", "N"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("JSON");

        assertThatThrownBy(() -> parser.parse("R", "D", """
                {"schemaVersion": 1, "mode": "FORBID",
                 "condition": {"fact": "target.energized", "in": []}}
                """, "ERROR", "N"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("in");
    }
}
