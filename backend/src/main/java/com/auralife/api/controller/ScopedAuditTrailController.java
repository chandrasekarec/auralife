package com.auralife.api.controller;

import com.auralife.api.service.AuditTrailService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ScopedAuditTrailController {
    private final AuditTrailService auditTrailService;

    public ScopedAuditTrailController(AuditTrailService auditTrailService) {
        this.auditTrailService = auditTrailService;
    }

    @GetMapping("/lead/audit-logs")
    @PreAuthorize("hasRole('LEAD_PRACTITIONER')")
    public Map<String, Object> leadHistory(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String module,
        @RequestParam(required = false) String action,
        @RequestParam(required = false) String result,
        @RequestParam(required = false) String search,
        HttpServletRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        UUID actorId = UUID.fromString(jwt.getSubject());
        Map<String, Object> response;
        try {
            response = auditTrailService.leadOperationalPage(
                page, size, from, to, module, action, result, search);
        } catch (RuntimeException ex) {
            recordFailure(actorId, page, size, request, ex);
            throw ex;
        }
        recordView(actorId, page, size, request, "SUCCESS");
        return response;
    }

    @GetMapping("/api/v1/healer/audit-logs")
    @PreAuthorize("hasRole('HEALER')")
    public Map<String, Object> healerHistory(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String module,
        @RequestParam(required = false) String action,
        @RequestParam(required = false) String result,
        @RequestParam(required = false) String search,
        HttpServletRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        UUID actorId = UUID.fromString(jwt.getSubject());
        Map<String, Object> response;
        try {
            response = auditTrailService.healerOperationalPage(actorId, page, size,
                from, to, module, action, result, search);
        } catch (RuntimeException ex) {
            recordFailure(actorId, page, size, request, ex);
            throw ex;
        }
        recordView(actorId, page, size, request, "SUCCESS");
        return response;
    }

    private void recordView(UUID actorId, int page, int size, HttpServletRequest request,
        String result) {
        auditTrailService.record(actorId,
            "FAILURE".equals(result) ? "AUDIT_TRAIL_VIEW_FAILED" : "AUDIT_TRAIL_VIEWED",
            "AUDIT_LOG", null, null, Map.of("page", page, "size", size), null, result,
            request.getHeader("X-Request-Id"), request.getRemoteAddr(),
            request.getHeader("User-Agent"));
    }

    private void recordFailure(UUID actorId, int page, int size, HttpServletRequest request,
        RuntimeException cause) {
        try {
            recordView(actorId, page, size, request, "FAILURE");
        } catch (RuntimeException auditFailure) {
            cause.addSuppressed(auditFailure);
        }
    }
}
