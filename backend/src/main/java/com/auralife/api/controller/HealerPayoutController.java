package com.auralife.api.controller;

import com.auralife.api.service.HealerPayoutService;
import com.auralife.api.service.HealerPayoutStatementExportService;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/healer/payouts")
@PreAuthorize("hasRole('HEALER')")
public class HealerPayoutController {
    private final HealerPayoutService service;
    private final HealerPayoutStatementExportService statements;
    public HealerPayoutController(
        HealerPayoutService service,
        HealerPayoutStatementExportService statements
    ) {
        this.service=service;
        this.statements=statements;
    }

    @GetMapping("/performance")
    public Map<String,Object> performance(
        @RequestParam(required=false) LocalDate from,
        @RequestParam(required=false) LocalDate to,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.ownPerformance(UUID.fromString(jwt.getSubject()), from, to);
    }

    @GetMapping
    public Map<String,Object> list(
        @RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="0") int sessionPage,
        @RequestParam(defaultValue="50") int size,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.ownPayouts(UUID.fromString(jwt.getSubject()), page, sessionPage, size);
    }
    @GetMapping("/clarifications")
    public Object clarifications(@AuthenticationPrincipal Jwt jwt) {
        return service.ownClarifications(UUID.fromString(jwt.getSubject()));
    }
    @PostMapping("/{payoutId}/clarifications")
    public Map<String,Object> raiseClarification(
        @PathVariable UUID payoutId,
        @RequestBody Map<String,String> body,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.raiseClarification(payoutId, body.get("message"), UUID.fromString(jwt.getSubject()));
    }
    @GetMapping("/{payoutId}")
    public Map<String,Object> detail(@PathVariable UUID payoutId,@AuthenticationPrincipal Jwt jwt) { return service.ownDetail(payoutId,UUID.fromString(jwt.getSubject())); }

    @GetMapping("/{payoutId}/statement")
    public ResponseEntity<byte[]> statement(
        @PathVariable UUID payoutId,
        @RequestParam(defaultValue="PDF") String format,
        @AuthenticationPrincipal Jwt jwt
    ) {
        HealerPayoutStatementExportService.StatementFile file =
            statements.export(payoutId, UUID.fromString(jwt.getSubject()), format);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.filename() + "\"")
            .contentType(MediaType.parseMediaType(file.mediaType()))
            .body(file.bytes());
    }
}
