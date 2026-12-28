package ru.opdraft.api.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Извлекает realm-роли Keycloak из claim {@code realm_access.roles}
 * и преобразует их в Spring Security authorities {@code ROLE_<ROLE>}.
 *
 * <p>Доменными считаются только четыре роли RBAC OpDraft:
 * {@code OPERATOR}, {@code DISPATCHER}, {@code ENGINEER}, {@code ADMIN}.
 * Прочие realm-роли Keycloak (служебные вроде {@code offline_access}) в
 * контекст безопасности не попадают.
 */
public class KeycloakRealmRoleConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    public static final String REALM_ACCESS_CLAIM = "realm_access";
    public static final String ROLES_CLAIM = "roles";
    public static final String ROLE_PREFIX = "ROLE_";

    public static final Set<String> OPDRAFT_ROLES = Set.of(
            "OPERATOR", "DISPATCHER", "ENGINEER", "ADMIN");

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        if (jwt == null) {
            return List.of();
        }
        Map<String, Object> realmAccess = jwt.getClaimAsMap(REALM_ACCESS_CLAIM);
        if (realmAccess == null) {
            return List.of();
        }
        Object roles = realmAccess.get(ROLES_CLAIM);
        if (!(roles instanceof Collection<?> roleNames)) {
            return List.of();
        }
        return roleNames.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .filter(OPDRAFT_ROLES::contains)
                .map(role -> (GrantedAuthority) new SimpleGrantedAuthority(ROLE_PREFIX + role))
                .toList();
    }
}
