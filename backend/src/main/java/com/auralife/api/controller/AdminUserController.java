package com.auralife.api.controller;

import com.auralife.api.dto.AdminUserResponse;
import com.auralife.api.dto.UserStatusUpdateRequest;
import com.auralife.api.dto.LeadPractitionerRoleRequest;
import com.auralife.api.service.AdminUserService;
import jakarta.validation.Valid;
import java.util.UUID;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {
    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @org.springframework.web.bind.annotation.GetMapping
    public List<AdminUserResponse> list() {
        return adminUserService.listAll();
    }

    @PatchMapping("/{userId}/status")
    public AdminUserResponse updateStatus(
        @PathVariable UUID userId,
        @Valid @RequestBody UserStatusUpdateRequest request
    ) {
        return adminUserService.updateStatus(userId, request.status());
    }

    @PatchMapping("/{userId}/lead-practitioner")
    public AdminUserResponse updateLeadPractitioner(@PathVariable UUID userId,
        @Valid @RequestBody LeadPractitionerRoleRequest request,@AuthenticationPrincipal Jwt jwt) {
        return adminUserService.setLeadPractitioner(userId,request.enabled(),UUID.fromString(jwt.getSubject()));
    }
}
