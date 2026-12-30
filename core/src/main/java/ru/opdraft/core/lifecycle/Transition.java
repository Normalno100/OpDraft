package ru.opdraft.core.lifecycle;

import ru.opdraft.core.model.BlankRole;
import ru.opdraft.core.model.BlankStatus;

import java.util.Collection;
import java.util.Objects;
import java.util.Set;

/**
 * Разрешённый переход конечного автомата бланка: из статуса {@code from}
 * в статус {@code to} по событию {@code action}, доступный только ролям
 * {@code allowedRoles}.
 */
public record Transition(BlankStatus from,
                         BlankStatus to,
                         BlankAction action,
                         Set<BlankRole> allowedRoles) {

    public Transition {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(allowedRoles, "allowedRoles");
        if (allowedRoles.isEmpty()) {
            throw new IllegalArgumentException("У перехода должна быть хотя бы одна допустимая роль");
        }
        if (allowedRoles.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Список допустимых ролей не должен содержать null");
        }
        allowedRoles = Set.copyOf(allowedRoles);
    }

    public boolean allows(BlankRole role) {
        return role != null && allowedRoles.contains(role);
    }

    public boolean allowsAny(Collection<BlankRole> roles) {
        if (roles == null || roles.isEmpty()) {
            return false;
        }
        return roles.stream().anyMatch(this::allows);
    }
}
