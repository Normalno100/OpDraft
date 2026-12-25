package ru.opdraft.core.verifier;

/** Тип замечания детерминированного верификатора (ТЗ бэкенд §3). */
public enum VerificationIssueType {
    ENERGIZED_GROUNDING,
    LOAD_BREAK,
    UNKNOWN_DEVICE,
    ORPHAN_GROUNDING,
    ORDER_VIOLATION,
    BLOCKING_RULE_VIOLATION,
    MISSED_PREREQUISITE
}
