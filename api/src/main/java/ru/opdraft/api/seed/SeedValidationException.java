package ru.opdraft.api.seed;

import java.util.List;

/** Ошибка чтения или валидации файла сида с перечнем понятных сообщений. */
public class SeedValidationException extends RuntimeException {

    private final List<String> errors;

    public SeedValidationException(String error) {
        this(List.of(error));
    }

    public SeedValidationException(List<String> errors) {
        super(buildMessage(errors));
        this.errors = List.copyOf(errors);
    }

    public List<String> getErrors() {
        return errors;
    }

    private static String buildMessage(List<String> errors) {
        if (errors == null || errors.isEmpty()) {
            return "Ошибка валидации файла сида";
        }
        if (errors.size() == 1) {
            return "Ошибка валидации файла сида: " + errors.get(0);
        }
        return "Ошибки валидации файла сида:\n - " + String.join("\n - ", errors);
    }
}
