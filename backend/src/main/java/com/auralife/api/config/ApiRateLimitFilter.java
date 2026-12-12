package com.auralife.api.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(1)
public class ApiRateLimitFilter extends OncePerRequestFilter {
    private static final long WINDOW_SECONDS = 900;

    private final Map<String, Deque<Long>> requests = new ConcurrentHashMap<>();
    private final String allowedOrigins;

    public ApiRateLimitFilter(@Value("${app.cors.allowed-origins}") String allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!"POST".equalsIgnoreCase(request.getMethod()) || !isLimitedPath(path)) {
            filterChain.doFilter(request, response);
            return;
        }
        if (path.endsWith("/auth/refresh") || path.endsWith("/auth/logout")) {
            String origin = request.getHeader("Origin");
            if (origin != null && !allowedOrigin(origin)) {
                response.setStatus(403);
                response.setContentType("application/json");
                response.getWriter().write("{\"status\":403,\"code\":\"ORIGIN_NOT_ALLOWED\",\"message\":\"Request origin is not allowed.\"}");
                return;
            }
        }

        int limit = limitFor(path);
        String key = clientKey(request) + "|" + path;
        long now = Instant.now().getEpochSecond();
        Deque<Long> timestamps = requests.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= now - WINDOW_SECONDS) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= limit) {
                long retryAfter = WINDOW_SECONDS - (now - timestamps.peekFirst());
                response.setHeader("Retry-After", Long.toString(Math.max(1, retryAfter)));
                response.setStatus(429);
                response.setContentType("application/json");
                response.getWriter().write("{\"status\":429,\"code\":\"RATE_LIMITED\",\"message\":\"Too many requests. Please try again later.\"}");
                return;
            }
            timestamps.addLast(now);
        }
        filterChain.doFilter(request, response);
    }

    private boolean isLimitedPath(String path) {
        return path.startsWith("/api/v1/auth/")
            || path.equals("/api/v1/contact")
            || path.equals("/api/v1/testimonials")
            || path.startsWith("/api/v1/appointments");
    }

    private int limitFor(String path) {
        if (path.endsWith("/auth/login")) return 10;
        if (path.endsWith("/auth/register")) return 5;
        if (path.endsWith("/auth/refresh") || path.endsWith("/auth/logout")) return 30;
        if (path.contains("/voice-")) return 10;
        if (path.equals("/api/v1/contact") || path.equals("/api/v1/testimonials")) return 10;
        return 20;
    }

    private String clientKey(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private boolean allowedOrigin(String origin) {
        for (String allowed : allowedOrigins.split(",")) {
            if (allowed.trim().equalsIgnoreCase(origin.trim())) return true;
        }
        return false;
    }
}
