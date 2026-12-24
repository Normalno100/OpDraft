package ru.opdraft.core.model;

/** Тип операции бланка переключений (ТЗ бэкенд §2). */
public enum OperationType {
    DISCONNECT,
    CONNECT,
    GROUND,
    UNGROUND,
    CHECK_ABSENT_VOLTAGE,
    CHECK_LOCKOUT,
    HANG_SIGN,
    NOTIFY_DISPATCHER,
    CHECK_POSITION
}
