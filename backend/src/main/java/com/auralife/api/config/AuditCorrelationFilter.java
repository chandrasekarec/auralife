package com.auralife.api.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.springframework.web.filter.OncePerRequestFilter;

final class AuditCorrelationFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
        FilterChain filterChain) throws ServletException, IOException {
        if (request.getRequestURI().startsWith("/api/v1/")) {
            String requestId = cleanRequestId(request.getHeader("X-Request-Id"));
            if (requestId == null) requestId = UUID.randomUUID().toString();
            request.setAttribute(AuditTrailWebConfiguration.REQUEST_ID_ATTRIBUTE, requestId);
            response.setHeader("X-Request-Id", requestId);
        }
        filterChain.doFilter(request, response);
    }

    private String cleanRequestId(String value) {
        if (value == null) return null;
        String cleaned = value.replaceAll("[^a-zA-Z0-9._:-]", "");
        if (cleaned.isBlank()) return null;
        return cleaned.length() > 80 ? cleaned.substring(0, 80) : cleaned;
    }
}
