package com.auralife.api.controller;

import com.auralife.api.dto.CustomerPortalRequestStatus;
import com.auralife.api.service.CustomerPortalService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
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
@RequestMapping("/api/v1/admin/customer-portal")
public class AdminCustomerPortalController {
    private final CustomerPortalService portal;

    public AdminCustomerPortalController(CustomerPortalService portal) {
        this.portal = portal;
    }

    @GetMapping("/support")
    public List<Map<String, Object>> supportRequests(@RequestParam(required = false) String status) {
        return portal.adminSupportRequests(status);
    }

    @PatchMapping("/support/{requestId}")
    public Map<String, Object> updateSupportStatus(
        @PathVariable UUID requestId,
        @Valid @RequestBody CustomerPortalRequestStatus request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return portal.updateSupportStatus(requestId, request, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/profile-change-requests")
    public List<Map<String, Object>> profileChangeRequests(@RequestParam(required = false) String status) {
        return portal.adminProfileChangeRequests(status);
    }

    @PatchMapping("/profile-change-requests/{requestId}")
    public Map<String, Object> updateProfileChangeStatus(
        @PathVariable UUID requestId,
        @Valid @RequestBody CustomerPortalRequestStatus request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return portal.updateProfileChangeStatus(requestId, request, UUID.fromString(jwt.getSubject()));
    }
}
