package com.harborflow.authorization;

import jakarta.servlet.http.HttpServletRequest;
import com.harborflow.auth.security.JwtAuthenticationFilter;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;

import java.util.Set;
import java.util.UUID;

@Component
@RequestScope
public class CurrentPrincipal {
    private static final UUID SYSTEM_USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private final HttpServletRequest request;

    public CurrentPrincipal(HttpServletRequest request) {
        this.request = request;
    }

    public UUID userId() {
        Object jwtUserId = request.getAttribute(JwtAuthenticationFilter.USER_ID_ATTRIBUTE);
        String raw = jwtUserId == null ? null : jwtUserId.toString();
        return raw == null || raw.isBlank() ? SYSTEM_USER_ID : UUID.fromString(raw);
    }

    public Set<String> orgRoles() {
        return Set.of();
    }
}
