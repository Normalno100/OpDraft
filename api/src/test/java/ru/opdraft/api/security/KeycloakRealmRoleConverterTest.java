package ru.opdraft.api.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakRealmRoleConverterTest {

    private final KeycloakRealmRoleConverter converter = new KeycloakRealmRoleConverter();

    @Test
    void mapsAllFourRealmRolesToSpringAuthorities() {
        Jwt jwt = jwtWithRoles(List.of("OPERATOR", "DISPATCHER", "ENGINEER", "ADMIN"));

        assertThat(converter.convert(jwt))
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder(
                        "ROLE_OPERATOR", "ROLE_DISPATCHER", "ROLE_ENGINEER", "ROLE_ADMIN");
    }

    @Test
    void ignoresServiceRealmRolesAndForeignRoles() {
        Jwt jwt = jwtWithRoles(List.of("OPERATOR", "offline_access", "uma_authorization", "GUEST"));

        assertThat(converter.convert(jwt))
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_OPERATOR");
    }

    @Test
    void returnsNoAuthoritiesWithoutRealmAccessClaim() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .claim("sub", "user-1")
                .build();

        assertThat(converter.convert(jwt)).isEmpty();
    }

    @Test
    void returnsNoAuthoritiesWhenRolesClaimIsNotACollection() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .claim("realm_access", Map.of("roles", "OPERATOR"))
                .build();

        assertThat(converter.convert(jwt)).isEmpty();
    }

    private static Jwt jwtWithRoles(Collection<String> roles) {
        return Jwt.withTokenValue("token")
                .header("alg", "none")
                .claim("realm_access", Map.of("roles", roles))
                .build();
    }
}
