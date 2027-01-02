package ru.opdraft.core.normalizer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Результат нормализации и разрешения сущности модели сети.
 * Для статуса {@link ResolutionStatus#RESOLVED} заполнены {@code value} и
 * {@code matchedBy} ({@code exact}, {@code normalized}, {@code fuzzy}); для
 * неоднозначности — отсортированный список кандидатов.
 */
public record EntityResolution<T>(
        ResolutionStatus status,
        T value,
        List<String> candidates,
        String matchedBy) {

    public EntityResolution {
        if (status == null) {
            throw new IllegalArgumentException("status не может быть null");
        }
        candidates = candidates == null
                ? List.of()
                : Collections.unmodifiableList(new ArrayList<>(candidates));
        if (status == ResolutionStatus.RESOLVED && value == null) {
            throw new IllegalArgumentException("Для RESOLVED требуется значение");
        }
    }

    public static <T> EntityResolution<T> resolved(T value, String matchedBy) {
        return new EntityResolution<>(ResolutionStatus.RESOLVED, value, List.of(), matchedBy);
    }

    public static <T> EntityResolution<T> ambiguous(List<String> candidates, String matchedBy) {
        return new EntityResolution<>(ResolutionStatus.AMBIGUOUS, null, candidates, matchedBy);
    }

    public static <T> EntityResolution<T> notFound() {
        return new EntityResolution<>(ResolutionStatus.NOT_FOUND, null, List.of(), "none");
    }

    public boolean isResolved() {
        return status == ResolutionStatus.RESOLVED;
    }
}
