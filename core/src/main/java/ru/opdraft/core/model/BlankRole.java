package ru.opdraft.core.model;

/**
 * Роли RBAC, участвующие в жизненном цикле бланка переключений.
 * Соответствуют realm-ролям Keycloak {@code OPERATOR}, {@code DISPATCHER},
 * {@code ENGINEER}, {@code ADMIN}.
 */
public enum BlankRole {
    OPERATOR,
    DISPATCHER,
    ENGINEER,
    ADMIN
}
