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
            "+14155552671"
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

        authService.logout(refreshed.refreshToken());
        assertThrows(ApiException.class, () -> authService.refresh(refreshed.refreshToken()));
    }
}
