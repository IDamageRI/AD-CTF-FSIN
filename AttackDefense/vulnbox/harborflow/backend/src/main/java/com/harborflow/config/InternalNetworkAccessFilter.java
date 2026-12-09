package com.harborflow.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.InetAddress;

@Component
public class InternalNetworkAccessFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (path.equals("/actuator/health") || path.startsWith("/actuator/health/")) {
            filterChain.doFilter(request, response);
            return;
        }
        if ((path.startsWith("/internal/") || path.startsWith("/actuator/")) && !isAllowedInternalClient(request)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Internal network access required");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean isAllowedInternalClient(HttpServletRequest request) {
        String address = firstNonBlank(request.getHeader("X-Real-IP"), request.getRemoteAddr());
        try {
            InetAddress inetAddress = InetAddress.getByName(address);
            return inetAddress.isLoopbackAddress()
                    || inetAddress.isSiteLocalAddress()
                    || inetAddress.isLinkLocalAddress();
        } catch (Exception ex) {
            return false;
        }
    }

    private String firstNonBlank(String preferred, String fallback) {
        if (preferred != null && !preferred.isBlank()) {
            return preferred.trim();
        }
        return fallback == null ? "" : fallback.trim();
    }
}
