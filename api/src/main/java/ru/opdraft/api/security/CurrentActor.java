package ru.opdraft.api.security;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import ru.opdraft.core.model.BlankRole;

import java.util.EnumSet;
import java.util.Set;

/**
 * Определяет имя и доменные роли текущего пользователя для аудит-поля
 * {@code created_by} и проверки прав на переходы статусов бланка.
 */
public final class CurrentActor {

    private static final String ROLE_PREFIX = "ROLE_";

    private CurrentActor() {
    }

    public static String name() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return "system";
        }
        return authentication.getName();
    }

    public static Set<BlankRole> roles() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return Set.of();
        }
        Set<BlankRole> roles = EnumSet.noneOf(BlankRole.class);
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String value = authority == null ? null : authority.getAuthority();
            if (value == null || !value.startsWith(ROLE_PREFIX)) {
                continue;
            }
            String roleName = value.substring(ROLE_PREFIX.length());
            for (BlankRole role : BlankRole.values()) {
                if (role.name().equals(roleName)) {
                    roles.add(role);
                    break;
                }
            }
        }
        return roles.isEmpty() ? Set.of() : Set.copyOf(roles);
    }
}
