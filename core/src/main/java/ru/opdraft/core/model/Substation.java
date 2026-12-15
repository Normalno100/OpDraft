package ru.opdraft.core.model;

/**
 * Модель электрической сети подстанции (вершина графа).
 *
 * <p>Заготовка контракта: поля и поведение добавляются малыми PR
 * по плану (см. AGENTS.md, раздел «Цикл разработки»).
 *
 * <p>Модуль {@code core} не имеет зависимостей от Spring, ai-client,
 * api и integration — это техническое выражение границы доверия ИИ:
 * верификация выполняется детерминированным кодом без LLM-вызовов.
 */
public final class Substation {

    private final String id;
    private final String name;

    public Substation(String id, String name) {
        this.id = java.util.Objects.requireNonNull(id, "id");
        this.name = java.util.Objects.requireNonNull(name, "name");
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }
}
