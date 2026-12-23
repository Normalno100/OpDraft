package ru.opdraft.api.seed;

import jakarta.validation.Validator;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SubstationSeedParserTest {

    private static ValidatorFactory validatorFactory;
    private static SubstationSeedParser parser;

    @BeforeAll
    static void setUp() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        parser = new SubstationSeedParser(validatorFactory.getValidator());
    }

    @AfterAll
    static void tearDown() {
        validatorFactory.close();
    }

    @Test
    void parsesValidYaml() {
        String yaml = """
                schemaVersion: 1
                substation:
                  name: "ПС-10 Тестовая"
                  voltageKv: 10.0
                  scheme: TWO_SECTIONS
                bays:
                  - name: "Секция 1"
                    voltageKv: 10.0
                    devices:
                      - name: "Ввод 1"
                        type: BREAKER
                        state: CLOSED
                        controlPlaces: [LOCAL, REMOTE]
                        aliases:
                          - alias: "Q1"
                        groundings:
                          - name: "ЗН-1"
                            type: BUILT_IN
                """;

        SubstationSeed seed = parser.parse(input(yaml), SeedFormat.YAML);

        assertThat(seed.schemaVersion()).isEqualTo(1);
        assertThat(seed.substation().name()).isEqualTo("ПС-10 Тестовая");
        assertThat(seed.substation().scheme()).isEqualTo(SubstationSeed.Scheme.TWO_SECTIONS);
        assertThat(seed.bays()).hasSize(1);
        assertThat(seed.bays().get(0).devices()).hasSize(1);
        assertThat(seed.bays().get(0).devices().get(0).aliases().get(0).alias()).isEqualTo("Q1");
        assertThat(seed.bays().get(0).devices().get(0).groundings().get(0).type())
                .isEqualTo(ru.opdraft.api.entity.GroundingType.BUILT_IN);
    }

    @Test
    void parsesValidJson() {
        String json = """
                {
                  "schemaVersion": 1,
                  "substation": {
                    "name": "ПС-10 Тестовая",
                    "scheme": "BRIDGE"
                  },
                  "bays": [
                    {
                      "name": "Мостик",
                      "devices": [
                        {"name": "В-10", "type": "BREAKER"}
                      ]
                    }
                  ]
                }
                """;

        SubstationSeed seed = parser.parse(input(json), SeedFormat.JSON);

        assertThat(seed.substation().scheme()).isEqualTo(SubstationSeed.Scheme.BRIDGE);
        assertThat(seed.bays().get(0).devices().get(0).name()).isEqualTo("В-10");
    }

    @Test
    void reportsAllSchemaViolationsWithPaths() {
        String yaml = """
                schemaVersion: 2
                substation:
                  name: " "
                bays:
                  - name: "Секция 1"
                    devices:
                      - name: "Ввод 1"
                        type: ""
                      - name: "ввод 1"
                        type: BREAKER
                        aliases:
                          - alias: "Q1"
                          - alias: "q1"
                  - name: "Секция 1"
                """;

        assertThatThrownBy(() -> parser.parse(input(yaml), SeedFormat.YAML))
                .isInstanceOf(SeedValidationException.class)
                .satisfies(ex -> {
                    SeedValidationException validation = (SeedValidationException) ex;
                    assertThat(validation.getErrors())
                            .anySatisfy(error -> assertThat(error)
                                    .contains("schemaVersion").contains("только версия 1"))
                            .anySatisfy(error -> assertThat(error)
                                    .contains("substation.name").contains("обязательно"))
                            .anySatisfy(error -> assertThat(error)
                                    .contains("bays[0].devices[0].type").contains("обязателен"))
                            .anySatisfy(error -> assertThat(error)
                                    .contains("bays[0].devices[1].name")
                                    .contains("дубликат наименования аппарата"))
                            .anySatisfy(error -> assertThat(error)
                                    .contains("bays[0].devices[1].aliases[1].alias")
                                    .contains("дубликат синонима"))
                            .anySatisfy(error -> assertThat(error)
                                    .contains("bays[1].name")
                                    .contains("дубликат наименования присоединения"));
                    assertThat(validation.getMessage()).contains("Ошибки валидации файла сида");
                });
    }

    @Test
    void reportsUnknownPropertyWithLineNumber() {
        String yaml = """
                schemaVersion: 1
                substation:
                  name: "ПС-10 Тестовая"
                bays:
                  - name: "Секция 1"
                    unknownField: true
                """;

        assertThatThrownBy(() -> parser.parse(input(yaml), SeedFormat.YAML))
                .isInstanceOf(SeedValidationException.class)
                .satisfies(ex -> assertThat(ex.getMessage())
                        .contains("неизвестное поле 'unknownField'")
                        .contains("строке"));
    }

    @Test
    void reportsInvalidEnumValue() {
        String yaml = """
                schemaVersion: 1
                substation:
                  name: "ПС-10 Тестовая"
                  scheme: RING
                bays:
                  - name: "Секция 1"
                """;

        assertThatThrownBy(() -> parser.parse(input(yaml), SeedFormat.YAML))
                .isInstanceOf(SeedValidationException.class)
                .satisfies(ex -> assertThat(ex.getMessage())
                        .contains("Ошибка разбора файла сида")
                        .contains("scheme"));
    }

    private static ByteArrayInputStream input(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }
}
