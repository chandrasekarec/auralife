package com.auralife.api.service;

import com.auralife.api.dto.AdminUserResponse;
import com.auralife.api.entity.UserAccount;
import com.auralife.api.entity.UserStatus;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.UserAccountRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminUserService {
    private final UserAccountRepository userAccountRepository;

    public AdminUserService(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @Transactional(readOnly = true)
    public List<AdminUserResponse> listAll() {
        return userAccountRepository.findAllByOrderByCreatedAtDesc().stream()
            .map(AdminUserResponse::from)
            .toList();
    }

    @Transactional
    public AdminUserResponse updateStatus(UUID userId, UserStatus status) {
        if (status == UserStatus.PENDING_ACTIVATION) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_USER_STATUS", "Users cannot be returned to pending activation.");
        }
        UserAccount user = userAccountRepository.findById(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User was not found."));
        user.setStatus(status);
        if (status == UserStatus.ACTIVE && user.getEmailVerifiedAt() == null) {
            user.setEmailVerifiedAt(Instant.now());
        }
        return AdminUserResponse.from(user);
    }
}
