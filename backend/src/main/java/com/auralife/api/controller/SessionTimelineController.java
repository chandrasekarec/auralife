package com.auralife.api.controller;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.auralife.api.service.SessionTimelineService;

@RestController
@RequestMapping("/api/v1/timeline/cases/{caseId}")
public class SessionTimelineController {
    private final SessionTimelineService timelines;

    public SessionTimelineController(SessionTimelineService timelines) {
        this.timelines = timelines;
    }

    @GetMapping
    public Map<String, Object> timeline(
        @PathVariable UUID caseId,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "50") int size,
        @RequestParam(defaultValue = "ALL") String category,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) Integer sessionNumber,
        @RequestParam(required = false) String search,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return timelines.timeline(
            caseId,
            UUID.fromString(jwt.getSubject()),
            jwt.getClaimAsStringList("roles"),
            page,
            size,
            category,
            status,
            from,
            to,
            sessionNumber,
            search
        );
    }

    @GetMapping(value = "/report.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> report(
        @PathVariable UUID caseId,
        @RequestParam(defaultValue = "en") String locale,
        @AuthenticationPrincipal Jwt jwt
    ) {
        byte[] report = timelines.reportPdf(
            caseId,
            UUID.fromString(jwt.getSubject()),
            jwt.getClaimAsStringList("roles"),
            locale
        );
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"auralife-session-timeline-" + caseId + "-" + locale + ".pdf\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(report);
    }
}
