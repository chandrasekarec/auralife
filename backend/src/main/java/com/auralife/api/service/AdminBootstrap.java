package com.auralife.api.service;

import com.auralife.api.entity.Role;
import com.auralife.api.entity.UserAccount;
import com.auralife.api.entity.UserStatus;
import com.auralife.api.repository.RoleRepository;
import com.auralife.api.repository.UserAccountRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AdminBootstrap implements ApplicationRunner {
    private final String email;
    private final String password;
    private final PasswordEncoder passwordEncoder;
    private final UserAccountRepository userAccountRepository;
    private final RoleRepository roleRepository;

    public AdminBootstrap(
        @Value("${app.bootstrap-admin.email:}") String email,
        @Value("${app.bootstrap-admin.password:}") String password,
        PasswordEncoder passwordEncoder,
        UserAccountRepository userAccountRepository,
        RoleRepository roleRepository
    ) {
        this.email = email;
        this.password = password;
        this.passwordEncoder = passwordEncoder;
        this.userAccountRepository = userAccountRepository;
        this.roleRepository = roleRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email.isBlank() && password.isBlank()) {
            return;
        }
        if (email.isBlank() || password.isBlank()) {
            throw new IllegalStateException("Set both BOOTSTRAP_ADMIN_EMAIL and BOOTSTRAP_ADMIN_PASSWORD, or neither.");
        }
        if (password.length() < 12 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("Bootstrap admin password must be at least 12 characters and at most 72 UTF-8 bytes.");
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (userAccountRepository.existsByEmailNormalized(normalizedEmail)) {
            return;
        }
        Role adminRole = roleRepository.findByCode("ADMIN")
            .orElseThrow(() -> new IllegalStateException("The ADMIN role is missing from the database."));
        UserAccount admin = new UserAccount(email.trim(), normalizedEmail, passwordEncoder.encode(password));
        admin.getRoles().add(adminRole);
        admin.setStatus(UserStatus.ACTIVE);
        admin.setEmailVerifiedAt(Instant.now());
        userAccountRepository.save(admin);
    }
}
