package ru.opdraft.core.verifier;

import java.util.List;
import java.util.Objects;

/** Результат проверки последовательности операций бланка переключений. */
public record VerificationReport(List<VerificationIssue> issues) {

    public VerificationReport {
        Objects.requireNonNull(issues, "issues не может быть null");
        issues = List.copyOf(issues);
    }

    public static VerificationReport empty() {
        return new VerificationReport(List.of());
    }

    public boolean isValid() {
        return issues.isEmpty();
    }

    public boolean valid() {
        return isValid();
    }

    public boolean hasIssues() {
        return !issues.isEmpty();
    }

    public List<VerificationIssue> issuesOfType(VerificationIssueType type) {
        if (type == null) {
            throw new IllegalArgumentException("type не может быть null");
        }
        return issues.stream().filter(issue -> issue.type() == type).toList();
    }
}
