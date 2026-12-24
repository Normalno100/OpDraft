package ru.opdraft.core.model;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/** Общие проверки инвариантов доменной модели (без зависимостей от Spring). */
final class Validation {

    private Validation() {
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

    static <T> Set<T> immutableSet(Collection<T> values, String field) {
        requireNonNull(values, field);
        var copy = new LinkedHashSet<T>();
        for (T value : values) {
            if (value == null) {
                throw new IllegalArgumentException(field + " не может содержать null");
            }
            copy.add(value);
        }
        return Collections.unmodifiableSet(copy);
    }

    static Set<String> immutableNormalizedNames(Collection<String> values, String field) {
        requireNonNull(values, field);
        var copy = new LinkedHashSet<String>();
        for (String value : values) {
            copy.add(requireNonBlank(value, field + "[]"));
        }
        return Collections.unmodifiableSet(copy);
    }
}
