package ru.opdraft.core;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Плейсхолдер: собирает каркас тестов core и гарантирует «зелёный» гейт CI
 * на пустом проекте. Реальные тесты модели сети и верификатора добавляются
 * вместе с кодом (см. AGENTS.md, цикл разработки).
 */
class CorePlaceholderTest {

    @Test
    void moduleIsWired() {
        assertThat(CorePlaceholderTest.class.getPackageName()).isEqualTo("ru.opdraft.core");
    }

    /**
     * Каркас обязательного CI-гейта: регрессивный корпус верификатора запускается
     * командой `mvn test -pl core -Dgroups=verifier-regression` (см. AGENTS.md).
     * Эталонные последовательности из ТЗ (50+) добавляются в package
     * ru.opdraft.core.verifier.corpus отдельными PR.
     */
    @Test
    @Tag("verifier-regression")
    void regressionCorpusGateIsWired() {
        // smoke-тест тега: метод гейта размечен группой verifier-regression
        var m = Arrays.stream(getClass().getDeclaredMethods())
                .filter(x -> x.getName().equals("regressionCorpusGateIsWired"))
                .findFirst()
                .orElseThrow();
        assertThat(m.isAnnotationPresent(Tag.class)).isTrue();
    }
}
