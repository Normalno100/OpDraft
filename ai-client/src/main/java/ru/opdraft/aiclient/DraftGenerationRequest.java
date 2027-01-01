package ru.opdraft.aiclient;

/**
 * Запрос на генерацию черновика бланка переключений.
 *
 * @param taskText       текст задачи оператора
 * @param substationName наименование подстанции
 * @param networkContext нормализованный фрагмент модели сети (JSON)
 */
public record DraftGenerationRequest(
        String taskText,
        String substationName,
        String networkContext) {

    public DraftGenerationRequest {
        if (taskText == null || taskText.isBlank()) {
            throw new IllegalArgumentException("taskText обязателен");
        }
        if (substationName == null || substationName.isBlank()) {
            throw new IllegalArgumentException("substationName обязателен");
        }
        if (networkContext == null) {
            networkContext = "{}";
        }
    }
}
