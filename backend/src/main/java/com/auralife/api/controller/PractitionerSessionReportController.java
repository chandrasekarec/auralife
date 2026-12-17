package com.auralife.api.controller;

import com.auralife.api.service.SessionReportService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class PractitionerSessionReportController {
    private final SessionReportService reports;

    public PractitionerSessionReportController(SessionReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/lead/session-reports")
    @PreAuthorize("hasRole('LEAD_PRACTITIONER')")
    public List<Map<String, Object>> leadList(
        @RequestParam(required = false) String search,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String format,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID episodeId,
        @RequestParam(required = false) UUID healerId,
        @RequestParam(required = false) Integer sessionNumber,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return reports.listForRole(search, status, format, from, to, customerId, episodeId,
            healerId, sessionNumber, "LEAD_PRACTITIONER", actor(jwt));
    }

    @GetMapping("/lead/session-reports/{sessionId}")
    @PreAuthorize("hasRole('LEAD_PRACTITIONER')")
    public Map<String, Object> leadDetail(@PathVariable UUID sessionId,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.detailForRole(sessionId, "LEAD_PRACTITIONER", actor(jwt));
    }

    @GetMapping("/healer/session-reports")
    @PreAuthorize("hasRole('HEALER')")
    public List<Map<String, Object>> healerList(
        @RequestParam(required = false) String search,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String format,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID episodeId,
        @RequestParam(required = false) UUID healerId,
        @RequestParam(required = false) Integer sessionNumber,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return reports.listForRole(search, status, format, from, to, customerId, episodeId,
            healerId, sessionNumber, "HEALER", actor(jwt));
    }

    @GetMapping("/healer/session-reports/{sessionId}")
    @PreAuthorize("hasRole('HEALER')")
    public Map<String, Object> healerDetail(@PathVariable UUID sessionId,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.detailForRole(sessionId, "HEALER", actor(jwt));
    }

    private UUID actor(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
