package ru.opdraft.api.seed;

import java.util.Locale;

/** Поддерживаемые форматы файла сида. */
public enum SeedFormat {
    JSON,
    YAML;

    public static SeedFormat fromFilename(String filename) {
        String lower = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".json")) {
            return JSON;
        }
        if (lower.endsWith(".yaml") || lower.endsWith(".yml")) {
            return YAML;
        }
        throw new SeedValidationException(
                "Не удалось определить формат файла сида '%s': поддерживаются .json, .yaml, .yml"
                        .formatted(filename));
    }
}
