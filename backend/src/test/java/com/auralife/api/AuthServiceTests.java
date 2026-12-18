package com.auralife.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.auralife.api.dto.AuthResponse;
import com.auralife.api.dto.LoginRequest;
import com.auralife.api.dto.RegisterRequest;
import com.auralife.api.entity.Role;
import com.auralife.api.entity.UserStatus;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.RoleRepository;
import com.auralife.api.repository.UserAccountRepository;
import com.auralife.api.service.AuthService;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class AuthServiceTests {
    @Autowired
    private AuthService authService;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Test
    void registrationRequiresActivationAndRefreshTokensRotateOnce() {
        roleRepository.findByCode("CUSTOMER")
            .orElseGet(() -> roleRepository.save(new Role("CUSTOMER", "Customer")));
        String email = "client-" + UUID.randomUUID() + "@example.test";
        RegisterRequest registration = new RegisterRequest(
            "Test Client",
            email,
            "StrongTestPassword123",
            "+12025550123"
        );

        var result = authService.register(registration);
        assertEquals("PENDING_ACTIVATION", result.status());

        var account = userAccountRepository.findByEmailNormalized(email.toLowerCase(Locale.ROOT)).orElseThrow();
        assertThrows(org.springframework.security.core.AuthenticationException.class, () ->
            authService.login(new LoginRequest(email, registration.password()))
        );

        account.setStatus(UserStatus.ACTIVE);
        userAccountRepository.saveAndFlush(account);
        AuthResponse firstLogin = authService.login(new LoginRequest(email, registration.password()));
        AuthResponse refreshed = authService.refresh(firstLogin.refreshToken());

        assertNotEquals(firstLogin.refreshToken(), refreshed.refreshToken());
        assertThrows(ApiException.class, () -> authService.refresh(firstLogin.refreshToken()));
        assertThrows(ApiException.class, () -> authService.refresh(refreshed.refreshToken()));

        AuthResponse logoutSession = authService.login(new LoginRequest(email, registration.password()));
        authService.logout(logoutSession.refreshToken());
        assertThrows(ApiException.class, () -> authService.refresh(logoutSession.refreshToken()));
    }

    @Test
    void registrationRejectsDuplicateNormalizedMobileNumber() {
        roleRepository.findByCode("CUSTOMER")
            .orElseGet(() -> roleRepository.save(new Role("CUSTOMER", "Customer")));
        String phone = "+13055550123";
        String firstEmail = "first-" + UUID.randomUUID() + "@example.test";
        String secondEmail = "second-" + UUID.randomUUID() + "@example.test";

        authService.register(new RegisterRequest(
            "First Customer", firstEmail, "StrongTestPassword123", phone));

        ApiException duplicate = assertThrows(ApiException.class, () ->
            authService.register(new RegisterRequest(
                "Second Customer", secondEmail, "StrongTestPassword123", phone)));
        assertEquals("DUPLICATE_CUSTOMER", duplicate.getCode());
    }

    @Test
    void customerCanSignInWithRegisteredMobileAndExistingPassword() {
        roleRepository.findByCode("CUSTOMER")
            .orElseGet(() -> roleRepository.save(new Role("CUSTOMER", "Customer")));
        String email = "mobile-login-" + UUID.randomUUID() + "@example.test";
        String phone = "+919876543210";
        String password = "StrongTestPassword123";

        authService.register(new RegisterRequest("Mobile Customer", email, password, phone));
        var account = userAccountRepository.findByEmailNormalized(email.toLowerCase(Locale.ROOT)).orElseThrow();
        account.setStatus(UserStatus.ACTIVE);
        userAccountRepository.saveAndFlush(account);

        AuthResponse response = authService.login(new LoginRequest(phone, password));

        assertEquals(email, response.email());
        assertEquals(java.util.List.of("CUSTOMER"), response.roles());
    }
}
