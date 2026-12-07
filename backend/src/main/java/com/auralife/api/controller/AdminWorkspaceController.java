package com.auralife.api.controller;

import com.auralife.api.dto.AdminContactMessageResponse;
import com.auralife.api.dto.AdminCustomerResponse;
import com.auralife.api.dto.AdminDashboardResponse;
import com.auralife.api.dto.AdminHealerResponse;
import com.auralife.api.dto.AdminSessionResponse;
import com.auralife.api.dto.ContactMessageStatusUpdateRequest;
import com.auralife.api.dto.PageResponse;
import com.auralife.api.dto.SessionStatusUpdateRequest;
import com.auralife.api.service.AdminWorkspaceService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminWorkspaceController {
    private final AdminWorkspaceService workspaceService;

    public AdminWorkspaceController(AdminWorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
    }

    @GetMapping("/dashboard")
    public AdminDashboardResponse dashboard() {
        return workspaceService.dashboard();
    }

    @GetMapping("/healers")
    public java.util.List<AdminHealerResponse> activeHealers() {
        return workspaceService.activeHealers();
    }

    @GetMapping("/customers")
    public PageResponse<AdminCustomerResponse> customers(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return workspaceService.customers(page, size);
    }

    @GetMapping("/sessions")
    public PageResponse<AdminSessionResponse> sessions(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return workspaceService.sessions(page, size);
    }

    @PatchMapping("/sessions/{sessionId}/status")
    public AdminSessionResponse updateSessionStatus(
        @PathVariable UUID sessionId,
        @Valid @RequestBody SessionStatusUpdateRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.updateSessionStatus(sessionId, request, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/contact-messages")
    public PageResponse<AdminContactMessageResponse> contactMessages(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return workspaceService.contactMessages(page, size);
    }

    @PatchMapping("/contact-messages/{messageId}/status")
    public AdminContactMessageResponse updateContactMessageStatus(
        @PathVariable UUID messageId,
        @Valid @RequestBody ContactMessageStatusUpdateRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.updateContactMessageStatus(messageId, request, UUID.fromString(jwt.getSubject()));
    }
}
