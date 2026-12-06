package com.auralife.api.security;

import com.auralife.api.entity.UserAccount;
import com.auralife.api.repository.UserAccountRepository;
import java.util.Locale;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class DatabaseUserDetailsService implements UserDetailsService {
    private final UserAccountRepository userAccountRepository;

    public DatabaseUserDetailsService(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        UserAccount account = userAccountRepository.findByEmailNormalized(email.trim().toLowerCase(Locale.ROOT))
            .orElseThrow(() -> new UsernameNotFoundException("Invalid email or password."));
        String[] authorities = account.getRoles().stream()
            .map(role -> "ROLE_" + role.getCode())
            .toArray(String[]::new);

        return User.withUsername(account.getEmailNormalized())
            .password(account.getPasswordHash())
            .authorities(authorities)
            .disabled(account.getStatus() != com.auralife.api.entity.UserStatus.ACTIVE)
            .build();
    }
}
