package ru.opdraft.api.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/**
 * Временная заглушка аутентификации Keycloak.
 *
 * <p>В dev/тестовом контуре пользователь и роли передаются заголовками
 * {@code X-Opdraft-User} и {@code X-Opdraft-Roles} (через запятую).
 * Заголовок {@code X-Opdraft-Roles: ENGINEER,ADMIN} превращается в
 * authorities {@code ROLE_ENGINEER}, {@code ROLE_ADMIN}. При подключении
 * Keycloak фильтр заменяется на OAuth2 Resource Server (JWT).
 */
public class StubKeycloakAuthenticationFilter extends OncePerRequestFilter {

    public static final String USER_HEADER = "X-Opdraft-User";
    public static final String ROLES_HEADER = "X-Opdraft-Roles";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            String user = request.getHeader(USER_HEADER);
            String rolesHeader = request.getHeader(ROLES_HEADER);
            if (user != null && !user.isBlank() && rolesHeader != null) {
                List<SimpleGrantedAuthority> authorities = Arrays.stream(rolesHeader.split(","))
                        .map(String::trim)
                        .filter(role -> !role.isEmpty())
                        .map(role -> role.startsWith("ROLE_") ? role : "ROLE_" + role)
                        .map(SimpleGrantedAuthority::new)
                        .toList();
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(user, null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }
        filterChain.doFilter(request, response);
    }
}
