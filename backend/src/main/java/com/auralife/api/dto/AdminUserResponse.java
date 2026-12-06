package com.auralife.api.dto;

import com.auralife.api.entity.UserAccount;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AdminUserResponse(
    UUID id,
    String email,
    String status,
    Instant createdAt,
    List<String> roles
) {
    public static AdminUserResponse from(UserAccount user) {
        return new AdminUserResponse(
            user.getId(),
            user.getEmail(),
            user.getStatus().name(),
            user.getCreatedAt(),
            user.getRoles().stream().map(role -> role.getCode()).sorted().toList()
        );
    }
}
