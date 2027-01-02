package ru.opdraft.core.guardrails;

import ru.opdraft.core.verifier.RuleSeverity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Результат работы guardrails: либо резолвленный черновик ({@code accepted=true}),
 * либо детализация отбраковки в {@code issues}. {@code requiresManualEdit}
 * выставляется при низкой уверенности, неоднозначных сущностях или отбраковке.
 */
public record GuardrailResult(
        boolean accepted,
        boolean requiresManualEdit,
        Double confidence,
        ResolvedDraft draft,
        List<GuardrailIssue> issues,
        List<GuardrailAmbiguousEntity> ambiguousEntities) {

    public GuardrailResult {
        List<GuardrailIssue> copiedIssues = new ArrayList<>();
        if (issues != null) {
            for (GuardrailIssue issue : issues) {
                if (issue == null) {
                    throw new IllegalArgumentException("issues не может содержать null");
                }
                copiedIssues.add(issue);
            }
        }
        issues = Collections.unmodifiableList(copiedIssues);
        List<GuardrailAmbiguousEntity> copiedEntities = new ArrayList<>();
        if (ambiguousEntities != null) {
            for (GuardrailAmbiguousEntity entity : ambiguousEntities) {
                if (entity == null) {
                    throw new IllegalArgumentException("ambiguousEntities не может содержать null");
                }
                copiedEntities.add(entity);
            }
        }
        ambiguousEntities = Collections.unmodifiableList(copiedEntities);
    }

    public boolean hasErrors() {
        return issues.stream().anyMatch(issue -> issue.severity() == RuleSeverity.ERROR);
    }
}
