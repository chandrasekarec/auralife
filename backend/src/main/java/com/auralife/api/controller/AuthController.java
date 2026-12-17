package com.auralife.api.controller;

import com.auralife.api.dto.AuthResponse;
import com.auralife.api.dto.LoginRequest;
import com.auralife.api.dto.RefreshRequest;
import com.auralife.api.dto.RegisterRequest;
import com.auralife.api.dto.RegistrationResponse;
import com.auralife.api.exception.ApiException;
import com.auralife.api.service.AuthService;
import jakarta.validation.Valid;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public RegistrationResponse register(
        @Valid @RequestBody RegisterRequest request,
        HttpServletRequest httpRequest
    ) {
        RegistrationResponse response = authService.register(request);
        httpRequest.setAttribute("auditActorId", response.userId());
        return response;
    }

    @PostMapping("/login")
    public AuthResponse login(
        @Valid @RequestBody LoginRequest request,
        HttpServletRequest httpRequest,
        HttpServletResponse httpResponse
    ) {
        AuthResponse response = authService.login(request);
        httpRequest.setAttribute("auditActorId",response.userId());
        setRefreshCookie(httpRequest, httpResponse, response.refreshToken(), 30 * 24 * 60 * 60);
        return withoutRefreshToken(response);
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(
        @Valid @RequestBody(required = false) RefreshRequest request,
        jakarta.servlet.http.HttpServletRequest httpRequest,
        HttpServletResponse httpResponse
    ) {
        String presented = request == null ? null : request.refreshToken();
        if (presented == null) presented = getRefreshCookie(httpRequest);
        if (presented == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Refresh session is missing.");
        }
        AuthResponse response = authService.refresh(presented);
        httpRequest.setAttribute("auditActorId", response.userId());
        setRefreshCookie(httpRequest, httpResponse, response.refreshToken(), 30 * 24 * 60 * 60);
        return withoutRefreshToken(response);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(
        @Valid @RequestBody(required = false) RefreshRequest request,
        jakarta.servlet.http.HttpServletRequest httpRequest,
        HttpServletResponse httpResponse
    ) {
        String presented = request == null ? null : request.refreshToken();
        if (presented == null) presented = getRefreshCookie(httpRequest);
        if (presented != null) {
            UUID actor=authService.logout(presented);
            if(actor!=null) httpRequest.setAttribute("auditActorId",actor);
        }
        setRefreshCookie(httpRequest, httpResponse, "", 0);
    }

    private String getRefreshCookie(jakarta.servlet.http.HttpServletRequest request) {
        if (request.getCookies() == null) return null;
        for (Cookie cookie : request.getCookies()) {
            if ("auralife_refresh".equals(cookie.getName()) && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private void setRefreshCookie(
        HttpServletRequest request,
        HttpServletResponse response,
        String value,
        int maxAge
    ) {
        boolean secure = request.isSecure()
            || "https".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto"));
        String cookie = "auralife_refresh=" + value
            + "; Path=/api/v1/auth"
            + "; HttpOnly"
            + "; SameSite=None"
            + (secure ? "; Secure" : "")
            + "; Max-Age=" + maxAge;
        response.setHeader("Set-Cookie", cookie);
    }

    private AuthResponse withoutRefreshToken(AuthResponse response) {
        return new AuthResponse(
            response.accessToken(),
            null,
            response.tokenType(),
            response.expiresInSeconds(),
            response.userId(),
            response.email(),
            response.roles()
        );
    }
}
