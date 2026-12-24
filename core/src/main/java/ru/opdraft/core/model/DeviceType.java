package ru.opdraft.core.model;

/** Тип аппарата первичной схемы (см. docs/model-schema.md, ТЗ бэкенд §2). */
public enum DeviceType {
    BREAKER,
    DISCONNECTOR,
    GROUNDING_SWITCH,
    PORTABLE_GROUNDING;

    /** Способен ли аппарат изменять коммутационное положение (OPEN/CLOSED). */
    public boolean isSwitching() {
        return this != PORTABLE_GROUNDING;
    }

    /** Способен ли аппарат последовательно соединять два проводника (не заземляющий). */
    public boolean isSeriesSwitching() {
        return this == BREAKER || this == DISCONNECTOR;
    }
}
