package ru.opdraft.core.verifier;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ru.opdraft.core.model.ControlPlace;
import ru.opdraft.core.model.NetworkModel;
import ru.opdraft.core.model.Operation;
import ru.opdraft.core.model.OperationType;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Бенчмарк-гейт производительности верификатора (AGENTS.md §3.3, ТЗ бэкенд §3):
 * проверка последовательности из 100 операций должна занимать не более 100 мс.
 */
@Tag("verifier-regression")
class VerifierBenchmarkTest {

    private static final int OPERATION_COUNT = 100;
    private static final long MAX_DURATION_MILLIS = 100;
    private static final int WARMUP_RUNS = 20;
    private static final int MEASURED_RUNS = 5;

    @Test
    void verifiesHundredOperationSequenceWithin100Ms() {
        NetworkModel model = VerifierCorpusFixtures.loadModel();
        List<BlockingRule> rules = VerifierCorpusFixtures.loadRules();
        List<Operation> sequence = hundredOperationSequence();
        SwitchingVerifier verifier = new SwitchingVerifier();

        for (int i = 0; i < WARMUP_RUNS; i++) {
            VerificationReport warmup = verifier.verify(model, sequence, rules);
            assertThat(warmup.isValid()).as("Эталонная последовательность бенчмарка должна быть корректной").isTrue();
        }

        long bestNanos = Long.MAX_VALUE;
        for (int i = 0; i < MEASURED_RUNS; i++) {
            long start = System.nanoTime();
            VerificationReport report = verifier.verify(model, sequence, rules);
            long elapsedNanos = System.nanoTime() - start;
            assertThat(report.isValid()).as("Эталонная последовательность бенчмарка должна быть корректной").isTrue();
            bestNanos = Math.min(bestNanos, elapsedNanos);
        }

        long bestMillis = TimeUnit.NANOSECONDS.toMillis(bestNanos);
        assertThat(bestNanos)
                .as("Проверка %d операций должна занимать не более %d мс "
                                + "(лучшее время из %d прогонов: %d мс)",
                        OPERATION_COUNT, MAX_DURATION_MILLIS, MEASURED_RUNS, bestMillis)
                .isLessThanOrEqualTo(TimeUnit.MILLISECONDS.toNanos(MAX_DURATION_MILLIS));
    }

    static List<Operation> hundredOperationSequence() {
        List<Operation> operations = new ArrayList<>(OPERATION_COUNT);
        for (int i = 0; i < OPERATION_COUNT; i++) {
            OperationType type = i % 2 == 0 ? OperationType.DISCONNECT : OperationType.CONNECT;
            operations.add(new Operation(
                    "op-" + (i + 1), type, "dev-br", ControlPlace.REMOTE));
        }
        return List.copyOf(operations);
    }
}
