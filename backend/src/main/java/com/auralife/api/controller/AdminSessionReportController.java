package com.auralife.api.controller;

import com.auralife.api.service.SessionReportService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/session-reports")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSessionReportController {
    private final SessionReportService reportService;

    public AdminSessionReportController(SessionReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping
    public List<Map<String, Object>> list(
        @RequestParam(required = false) String search,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String format,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID episodeId,
        @RequestParam(required = false) UUID healerId,
        @RequestParam(required = false) Integer sessionNumber
    ) {
        return reportService.listForRole(search, status, format, from, to, customerId,
            episodeId, healerId, sessionNumber, "ADMIN", null);
    }

    @GetMapping("/{sessionId}")
    public Map<String, Object> detail(@PathVariable UUID sessionId) {
        return reportService.detail(sessionId);
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
        @RequestParam(defaultValue = "SESSION_HISTORY") String reportType,
        @RequestParam(defaultValue = "EXCEL") String format,
        @RequestParam(required = false) UUID sessionId,
        @RequestParam(required = false) String search,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID episodeId,
        @RequestParam(required = false) UUID healerId,
        @RequestParam(required = false) Integer sessionNumber
    ) {
        var file = reportService.export(reportType, format, sessionId, search, from, to,
            customerId, episodeId, healerId, sessionNumber, "ADMIN", null);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.filename() + "\"")
            .contentType(MediaType.parseMediaType(file.mediaType()))
            .body(file.bytes());
    }

    @PutMapping("/{sessionId}")
    public Map<String, Object> save(
        @PathVariable UUID sessionId,
        @RequestBody Map<String, Object> body,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return reportService.save(sessionId, UUID.fromString(jwt.getSubject()), body);
    }

    @PostMapping("/{sessionId}/submit")
    public Map<String, Object> submit(
        @PathVariable UUID sessionId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return reportService.submit(sessionId, UUID.fromString(jwt.getSubject()));
    }
}
