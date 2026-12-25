package ru.opdraft.core.verifier;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import ru.opdraft.core.model.NetworkModel;
import ru.opdraft.core.verifier.VerifierCorpusFixtures.CorpusCase;
import ru.opdraft.core.verifier.VerifierCorpusFixtures.ExpectedIssue;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Параметризованный прогон регрессионного корпуса верификатора v1.
 *
 * <p>Все 20 JSON-фикстур из {@code core/src/test/resources/verifier-corpus/sequences/}
 * проверяются на общей модели пилотной подстанции с правилами блокировки.
 * Корпус входит в обязательный CI-гейт {@code verifier-regression}.
 */
@Tag("verifier-regression")
class VerifierCorpusTest {

    private static final NetworkModel MODEL = VerifierCorpusFixtures.loadModel();
    private static final List<BlockingRule> RULES = VerifierCorpusFixtures.loadRules();
    private static final List<CorpusCase> CASES = VerifierCorpusFixtures.loadCases();

    private final SwitchingVerifier verifier = new SwitchingVerifier();

    static Stream<Arguments> corpusCases() {
        return CASES.stream().map(fixture -> Arguments.of(fixture.id(), fixture));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("corpusCases")
    void verifiesFixtureAgainstExpectedIssues(String caseId, CorpusCase fixture) {
        VerificationReport report = verifier.verify(MODEL, fixture.operations(), RULES);

        List<ExpectedIssue> actual = report.issues().stream()
                .map(issue -> new ExpectedIssue(
                        issue.type(), issue.operationId(), issue.deviceId(), issue.ruleId()))
                .toList();

        assertThat(actual)
                .as("Замечания фикстуры %s (%s)", fixture.id(), fixture.description())
                .containsExactlyElementsOf(fixture.expectedIssues());
        assertThat(report.isValid())
                .as("Валидность отчёта фикстуры %s", fixture.id())
                .isEqualTo(fixture.expectedValid());
    }

    @Test
    void corpusContainsTwentyDistinctFixturesTenValidAndTenWithErrors() {
        List<CorpusCase> valid = CASES.stream().filter(CorpusCase::expectedValid).toList();
        List<CorpusCase> errors = CASES.stream().filter(fixture -> !fixture.expectedValid()).toList();

        assertThat(CASES).hasSize(20);
        assertThat(valid).hasSize(10);
        assertThat(errors).hasSize(10);
        assertThat(CASES).extracting(CorpusCase::id).doesNotHaveDuplicates();
        assertThat(valid).allMatch(fixture -> fixture.id().startsWith("valid-"));
        assertThat(errors).allMatch(fixture -> fixture.id().startsWith("error-"));
    }

    @Test
    void allErrorFixturesTogetherCoverEveryIssueType() {
        Set<VerificationIssueType> coveredTypes = CASES.stream()
                .filter(fixture -> !fixture.expectedValid())
                .flatMap(fixture -> fixture.expectedIssues().stream())
                .map(ExpectedIssue::type)
                .collect(Collectors.toSet());

        assertThat(coveredTypes)
                .containsExactlyInAnyOrder(VerificationIssueType.values());
    }
}
