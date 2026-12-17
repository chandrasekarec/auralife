package com.auralife.api.config;

import com.auralife.api.service.AuditTrailService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class AuditTrailWebConfiguration implements WebMvcConfigurer {
    public static final String REQUEST_ID_ATTRIBUTE = "auditRequestId";
    private static final Logger LOGGER = LoggerFactory.getLogger(AuditTrailWebConfiguration.class);
    private final AuditTrailService audit;
    public AuditTrailWebConfiguration(AuditTrailService audit) { this.audit=audit; }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                Object handler) {
                String requestId = request.getAttribute(REQUEST_ID_ATTRIBUTE) instanceof String value
                    ? value : cleanRequestId(request.getHeader("X-Request-Id"));
                if (requestId == null) requestId = UUID.randomUUID().toString();
                request.setAttribute(REQUEST_ID_ATTRIBUTE, requestId);
                response.setHeader("X-Request-Id", requestId);
                return true;
            }

            @Override
            public void afterCompletion(HttpServletRequest request,HttpServletResponse response,Object handler,Exception ex) {
                recordCompletedRequest(request, response, ex);
            }
        }).addPathPatterns("/api/v1/**");
    }

    private void recordCompletedRequest(HttpServletRequest request, HttpServletResponse response,
        Exception completionException) {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/v1/")) return;
        if (isAuthenticationPath(path)) {
            recordAuthenticationEvent(request, response, path);
            return;
        }
        int status = response.getStatus();
        if (status == 401 || status == 403 || isAuditTrailPath(path)) return;
        if (status < 400 && completionException == null) {
            if (isExportPath(path)) {
                recordSuccessfulExport(request, response, path);
            }
            return;
        }
        String[] parts = path.split("/");
        boolean roleScopedPath = parts.length > 4 && java.util.Set.of(
            "admin", "lead", "healer", "customer").contains(parts[3]);
        int moduleIndex = roleScopedPath ? 4 : 3;
        String module = parts.length > moduleIndex
            ? parts[moduleIndex].replaceAll("[^A-Za-z0-9_-]", "").toUpperCase(java.util.Locale.ROOT)
            : "API";
        UUID entityId = findEntityId(parts, moduleIndex + 1);
        Map<String, Object> details = Map.of(
            "method", request.getMethod(),
            "path", path,
            "status", status);
        record(request, module + "_OPERATION_FAILED", module, entityId, details, "FAILURE");
    }

    private void recordSuccessfulExport(HttpServletRequest request, HttpServletResponse response,
        String path) {
        String[] parts = path.split("/");
        boolean roleScopedPath = parts.length > 4 && java.util.Set.of(
            "admin", "lead", "healer", "customer").contains(parts[3]);
        int moduleIndex = roleScopedPath ? 4 : 3;
        String module = parts.length > moduleIndex
            ? parts[moduleIndex].replaceAll("[^A-Za-z0-9_-]", "").toUpperCase(java.util.Locale.ROOT)
            : "API";
        UUID entityId = findEntityId(parts, moduleIndex + 1);
        record(request, module + "_EXPORTED", module, entityId,
            Map.of("method", request.getMethod(), "path", path, "status", response.getStatus()),
            "SUCCESS");
    }

    private boolean isAuditTrailPath(String path) {
        return path.startsWith("/api/v1/admin/audit-logs")
            || path.startsWith("/api/v1/lead/audit-logs")
            || path.startsWith("/api/v1/healer/audit-logs");
    }

    private boolean isExportPath(String path) {
        String normalized = path.toLowerCase(java.util.Locale.ROOT);
        return normalized.contains("/export") || normalized.endsWith(".pdf")
            || normalized.endsWith("/statement") || normalized.contains("/download");
    }

    private void recordAuthenticationEvent(HttpServletRequest request, HttpServletResponse response,
        String path) {
        boolean failed = response.getStatus() >= 400;
        String action;
        if (path.endsWith("/login")) action = failed ? "LOGIN_FAILED" : "LOGIN_SUCCESS";
        else if (path.endsWith("/logout")) action = failed ? "LOGOUT_FAILED" : "LOGOUT_SUCCESS";
        else if (path.endsWith("/register")) action = failed ? "REGISTRATION_FAILED" : "USER_REGISTERED";
        else action = failed ? "TOKEN_REFRESH_FAILED" : "TOKEN_REFRESHED";
        UUID actor = actorId(request);
        record(request, action, "AUTHENTICATION", actor,
            Map.of("status", response.getStatus()), failed ? "FAILURE" : "SUCCESS");
    }

    private void record(HttpServletRequest request, String action, String module, UUID entityId,
        Map<String, ?> details, String result) {
        try {
            audit.record(actorId(request), action, module, entityId, null, details, null, result,
                request.getAttribute(REQUEST_ID_ATTRIBUTE) instanceof String requestId
                    ? requestId : UUID.randomUUID().toString(),
                request.getRemoteAddr(), request.getHeader("User-Agent"));
        } catch (RuntimeException auditFailure) {
            LOGGER.error("Could not record audit event for request {}", request.getRequestURI(),
                auditFailure);
        }
    }

    private UUID actorId(HttpServletRequest request) {
        if (request.getAttribute("auditActorId") instanceof UUID id) return id;
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) return null;
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private boolean isAuthenticationPath(String path) {
        return path.equals("/api/v1/auth/login") || path.equals("/api/v1/auth/logout")
            || path.equals("/api/v1/auth/register") || path.equals("/api/v1/auth/refresh");
    }

    private UUID findEntityId(String[] pathParts, int startIndex) {
        for (int i = startIndex; i < pathParts.length; i++) {
            try {
                return UUID.fromString(pathParts[i]);
            } catch (IllegalArgumentException ignored) {
            }
        }
        return null;
    }

    private String cleanRequestId(String value) {
        if (value == null) return null;
        String cleaned = value.replaceAll("[^a-zA-Z0-9._:-]", "");
        if (cleaned.isBlank()) return null;
        return cleaned.length() > 80 ? cleaned.substring(0, 80) : cleaned;
    }
}
