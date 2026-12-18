package com.auralife.api;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.auralife.api.controller.AuthController;
import com.auralife.api.dto.AuthResponse;
import com.auralife.api.dto.LoginRequest;
import com.auralife.api.exception.ApiException;
import com.auralife.api.service.AuthService;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class AuthControllerTests {
    private final AuthService authService = mock(AuthService.class);

    @Test
    void loginSetsConfiguredRefreshCookieForLocalHttp() {
        when(authService.login(any())).thenReturn(authResponse("refresh-value"));
        AuthController controller = new AuthController(authService, Duration.ofDays(14));
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller.login(new LoginRequest("person@example.test", "password"), request, response);

        String cookie = response.getHeader("Set-Cookie");
        assertTrue(cookie.contains("Path=/api/v1/auth"));
        assertTrue(cookie.contains("HttpOnly"));
        assertTrue(cookie.contains("SameSite=Lax"));
        assertTrue(cookie.contains("Max-Age=1209600"));
        assertFalse(cookie.contains("; Secure"));
    }

    @Test
    void loginSetsSecureCrossSiteRefreshCookieForHttps() {
        when(authService.login(any())).thenReturn(authResponse("refresh-value"));
        AuthController controller = new AuthController(authService, Duration.ofDays(30));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setSecure(true);
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller.login(new LoginRequest("person@example.test", "password"), request, response);

        String cookie = response.getHeader("Set-Cookie");
        assertTrue(cookie.contains("SameSite=None"));
        assertTrue(cookie.contains("; Secure"));
        assertTrue(cookie.contains("Max-Age=2592000"));
    }

    @Test
    void invalidRefreshClearsTheRefreshCookie() {
        when(authService.refresh("invalid-value")).thenThrow(new ApiException(
            HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "The refresh token is invalid or expired."));
        AuthController controller = new AuthController(authService, Duration.ofDays(30));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("auralife_refresh", "invalid-value"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThrows(ApiException.class, () -> controller.refresh(null, request, response));

        String cookie = response.getHeader("Set-Cookie");
        assertTrue(cookie.contains("Max-Age=0"));
        assertTrue(cookie.contains("HttpOnly"));
    }

    private AuthResponse authResponse(String refreshToken) {
        return new AuthResponse("access-token", refreshToken, "Bearer", 900,
            UUID.randomUUID(), "person@example.test", List.of("CUSTOMER"));
    }
}
