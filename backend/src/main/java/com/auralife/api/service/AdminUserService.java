package com.auralife.api.service;

import com.auralife.api.dto.AdminUserResponse;
import com.auralife.api.entity.Role;
import com.auralife.api.repository.RoleRepository;
import com.auralife.api.entity.UserAccount;
import com.auralife.api.entity.UserStatus;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.UserAccountRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminUserService {
    private final UserAccountRepository userAccountRepository;
    private final RoleRepository roleRepository;
    private final AuditTrailService audit;

    public AdminUserService(UserAccountRepository userAccountRepository, RoleRepository roleRepository,
        AuditTrailService audit) {
        this.userAccountRepository = userAccountRepository;
        this.roleRepository = roleRepository;
        this.audit = audit;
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
        UserStatus previous = user.getStatus();
        user.setStatus(status);
        if (status == UserStatus.ACTIVE && user.getEmailVerifiedAt() == null) {
            user.setEmailVerifiedAt(Instant.now());
        }
        if (previous != status) {
            audit.record(null, "USER_STATUS_CHANGED", "USER", userId,
                Map.of("status", previous.name()), Map.of("status", status.name()), null,
                "SUCCESS", null, null, null);
        }
        return AdminUserResponse.from(user);
    }

    @Transactional
    public AdminUserResponse setLeadPractitioner(UUID userId,boolean enabled,UUID actorId) {
        UserAccount user=userAccountRepository.findById(userId)
            .orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"USER_NOT_FOUND","User was not found."));
        Role role=roleRepository.findByCode("LEAD_PRACTITIONER")
            .orElseThrow(()->new ApiException(HttpStatus.CONFLICT,"ROLE_NOT_CONFIGURED","Lead Practitioner role migration has not been applied."));
        boolean wasEnabled=user.getRoles().stream().anyMatch(existing->existing.getCode().equals("LEAD_PRACTITIONER"));
        if(enabled) user.getRoles().add(role); else user.getRoles().remove(role);
        if(wasEnabled!=enabled) audit.record(actorId, "LEAD_PRACTITIONER_ROLE_UPDATED", "USER",
            userId, Map.of("leadPractitioner", wasEnabled),
            Map.of("leadPractitioner", enabled), null, "SUCCESS", null, null, null);
        return AdminUserResponse.from(user);
    }
}
