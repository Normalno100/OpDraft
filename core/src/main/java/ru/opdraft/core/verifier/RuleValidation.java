package ru.opdraft.core.verifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Внутренние проверки инвариантов правил блокировки (без внешних зависимостей). */
final class RuleValidation {

    private RuleValidation() {
    }

    static String requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " не может быть пустым");
        }
        return value.trim();
    }

    static <T> T requireNonNull(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " не может быть null");
        }
        return value;
    }

    static <T> List<T> immutableList(List<T> values, String field) {
        requireNonNull(values, field);
        List<T> copy = new ArrayList<>(values.size());
        for (T value : values) {
            copy.add(requireNonNull(value, field + "[]"));
        }
        return Collections.unmodifiableList(copy);
    }

    static Map<String, Object> immutableMap(Map<String, Object> values, String field) {
        requireNonNull(values, field);
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            copy.put(requireNonBlank(entry.getKey(), field + " key"), entry.getValue());
        }
        return Collections.unmodifiableMap(copy);
    }
}
