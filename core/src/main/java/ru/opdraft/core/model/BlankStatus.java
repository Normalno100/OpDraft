package ru.opdraft.core.model;

/**
 * Статус бланка переключений в конечном автомате жизненного цикла
 * (см. 01_Архитектура_системы.md, раздел 3.2).
 */
public enum BlankStatus {
    DRAFT,
    UNDER_VERIFICATION,
    NEEDS_CORRECTION,
    ON_APPROVAL,
    APPROVED,
    IN_EXECUTION,
    COMPLETED
}
