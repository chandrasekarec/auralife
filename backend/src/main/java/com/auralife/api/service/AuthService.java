package com.auralife.api.service;

import com.auralife.api.dto.AuthResponse;
import com.auralife.api.dto.LoginRequest;
import com.auralife.api.dto.RegisterRequest;
import com.auralife.api.dto.RegistrationResponse;
import com.auralife.api.entity.Customer;
import com.auralife.api.entity.RefreshToken;
import com.auralife.api.entity.Role;
import com.auralife.api.entity.UserAccount;
import com.auralife.api.entity.UserStatus;
import com.auralife.api.exception.ApiException;
import com.auralife.api.phone.PhoneNumberSupport;
import com.auralife.api.repository.CustomerRepository;
import com.auralife.api.repository.RefreshTokenRepository;
import com.auralife.api.repository.RoleRepository;
import com.auralife.api.repository.UserAccountRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AuthenticationManager authenticationManager;
    private final PasswordEncoder passwordEncoder;
    private final UserAccountRepository userAccountRepository;
    private final RoleRepository roleRepository;
    private final CustomerRepository customerRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtEncoder jwtEncoder;
    private final Duration accessTokenTtl;
    private final Duration refreshTokenTtl;

    public AuthService(
        AuthenticationManager authenticationManager,
        PasswordEncoder passwordEncoder,
        UserAccountRepository userAccountRepository,
        RoleRepository roleRepository,
        CustomerRepository customerRepository,
        RefreshTokenRepository refreshTokenRepository,
        JwtEncoder jwtEncoder,
        @Value("${app.security.access-token-ttl}") Duration accessTokenTtl,
        @Value("${app.security.refresh-token-ttl}") Duration refreshTokenTtl
    ) {
        this.authenticationManager = authenticationManager;
        this.passwordEncoder = passwordEncoder;
        this.userAccountRepository = userAccountRepository;
        this.roleRepository = roleRepository;
        this.customerRepository = customerRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtEncoder = jwtEncoder;
        this.accessTokenTtl = accessTokenTtl;
        this.refreshTokenTtl = refreshTokenTtl;
    }

    @Transactional
    public RegistrationResponse register(RegisterRequest request) {
        String phoneE164 = PhoneNumberSupport.normalizeE164(request.phoneE164());
        String normalizedEmail = normalizeEmail(request.email());
        if (customerRepository.findByPhoneE164(phoneE164).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_CUSTOMER",
                "A customer profile already exists for this mobile number.");
        }
        if (userAccountRepository.existsByEmailNormalized(normalizedEmail)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_REGISTERED", "An account with this email already exists.");
        }
        ensureBcryptCompatible(request.password());
        Role customerRole = roleRepository.findByCode("CUSTOMER")
            .orElseThrow(() -> new IllegalStateException("The CUSTOMER role is missing from the database."));

        UserAccount account = new UserAccount(
            request.email().trim(),
            normalizedEmail,
            passwordEncoder.encode(request.password())
        );
        account.getRoles().add(customerRole);
        userAccountRepository.save(account);
        customerRepository.save(new Customer(account, request.fullName().trim(), phoneE164, request.email().trim()));
        return new RegistrationResponse(
            account.getId(),
            account.getStatus().name(),
            "Account created. Administrator activation is required before sign-in."
        );
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        ensureBcryptCompatible(request.password());
        String normalizedEmail = loginEmail(request.email());
        authenticationManager.authenticate(
            UsernamePasswordAuthenticationToken.unauthenticated(normalizedEmail, request.password())
        );
        UserAccount account = userAccountRepository.findByEmailNormalized(normalizedEmail)
            .orElseThrow(() -> new IllegalStateException("Authenticated account could not be loaded."));
        account.setLastLoginAt(Instant.now());
        return createResponse(account, null);
    }

    private String loginEmail(String identifier) {
        String normalized = normalizeEmail(identifier);
        if (identifier.indexOf('@') >= 0) {
            return normalized;
        }
        try {
            String phoneE164 = PhoneNumberSupport.normalizeE164(identifier);
            return customerRepository.findByPhoneE164(phoneE164)
                .map(customer -> customer == null ? null : customer.getUser())
                .filter(java.util.Objects::nonNull)
                .map(user -> user == null ? null : user.getEmailNormalized())
                .orElse(normalized);
        } catch (ApiException invalidPhone) {
            return normalized;
        }
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse refresh(String presentedToken) {
        RefreshToken current = refreshTokenRepository.findByTokenHashForUpdate(hashToken(presentedToken))
            .orElseThrow(this::invalidRefreshToken);
        if (current.getRevokedAt() != null) {
            revokeReplacementChain(current);
            throw invalidRefreshToken();
        }
        if (!current.getExpiresAt().isAfter(Instant.now())) {
            current.revoke();
            throw invalidRefreshToken();
        }
        UserAccount account = current.getUser();
        if (account.getStatus() != UserStatus.ACTIVE) {
            current.revoke();
            throw invalidRefreshToken();
        }
        current.revoke();
        return createResponse(account, current);
    }

    @Transactional
    public java.util.UUID logout(String presentedToken) {
        return refreshTokenRepository.findByTokenHash(hashToken(presentedToken))
            .filter(token -> token.getRevokedAt() == null)
            .map(token -> { java.util.UUID userId=token.getUser().getId(); token.revoke(); return userId; })
            .orElse(null);
    }

    private AuthResponse createResponse(UserAccount account, RefreshToken replacedToken) {
        Instant now = Instant.now();
        Instant accessExpiresAt = now.plus(accessTokenTtl);
        List<String> roles = account.getRoles().stream()
            .map(role -> role.getCode())
            .sorted()
            .toList();
        String accessToken = jwtEncoder.encode(JwtEncoderParameters.from(
            JwsHeader.with(MacAlgorithm.HS256).build(),
            JwtClaimsSet.builder()
                .issuer("auralife-api")
                .subject(account.getId().toString())
                .issuedAt(now)
                .expiresAt(accessExpiresAt)
                .claim("email", account.getEmail())
                .claim("roles", roles)
                .build()
        )).getTokenValue();

        String refreshTokenValue = generateRefreshToken();
        RefreshToken replacement = refreshTokenRepository.save(new RefreshToken(
            account,
            hashToken(refreshTokenValue),
            now.plus(refreshTokenTtl)
        ));
        if (replacedToken != null) {
            replacedToken.setReplacedBy(replacement);
            refreshTokenRepository.save(replacedToken);
        }
        return new AuthResponse(
            accessToken,
            refreshTokenValue,
            "Bearer",
            accessTokenTtl.toSeconds(),
            account.getId(),
            account.getEmail(),
            roles
        );
    }

    private String generateRefreshToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private void revokeReplacementChain(RefreshToken revokedToken) {
        RefreshToken replacement = revokedToken.getReplacedBy();
        while (replacement != null) {
            if (replacement.getRevokedAt() == null) {
                replacement.revoke();
            }
            replacement = replacement.getReplacedBy();
        }
    }

    private String hashToken(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by this runtime.", exception);
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private void ensureBcryptCompatible(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "PASSWORD_TOO_LONG",
                "Password must not exceed 72 UTF-8 bytes."
            );
        }
    }

    private ApiException invalidRefreshToken() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "The refresh token is invalid or expired.");
    }
}
