package ru.opdraft.core.guardrails;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Резолвленный guardrails черновик, готовый к сохранению и верификации. */
public record ResolvedDraft(
        List<ResolvedOperation> operations,
        double confidence,
        List<GuardrailAmbiguousEntity> ambiguousEntities) {

    public ResolvedDraft {
        List<ResolvedOperation> ops = new ArrayList<>();
        if (operations != null) {
            for (ResolvedOperation operation : operations) {
                if (operation == null) {
                    throw new IllegalArgumentException("operations не может содержать null");
                }
                ops.add(operation);
            }
        }
        operations = Collections.unmodifiableList(ops);
        if (Double.isNaN(confidence) || confidence < 0 || confidence > 1) {
            throw new IllegalArgumentException("confidence должен быть в диапазоне 0..1");
        }
        List<GuardrailAmbiguousEntity> entities = new ArrayList<>();
        if (ambiguousEntities != null) {
            for (GuardrailAmbiguousEntity entity : ambiguousEntities) {
                if (entity == null) {
                    throw new IllegalArgumentException("ambiguousEntities не может содержать null");
                }
                entities.add(entity);
            }
        }
        ambiguousEntities = Collections.unmodifiableList(entities);
    }
}
