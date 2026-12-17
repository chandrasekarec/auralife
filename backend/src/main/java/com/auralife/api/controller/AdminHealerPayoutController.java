package com.auralife.api.controller;

import com.auralife.api.service.HealerPayoutService;
import com.auralife.api.service.HealerPayoutStatementExportService;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.access.prepost.PreAuthorize;
import com.auralife.api.exception.ApiException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/healer-payouts")
@PreAuthorize("hasRole('ADMIN')")
public class AdminHealerPayoutController {
    private final HealerPayoutService service;
    private final HealerPayoutStatementExportService statements;
    public AdminHealerPayoutController(
        HealerPayoutService service,
        HealerPayoutStatementExportService statements
    ) {
        this.service = service;
        this.statements = statements;
    }

    @GetMapping("/dashboard")
    public Map<String,Object> dashboard(
        @RequestParam(required=false) LocalDate from,
        @RequestParam(required=false) LocalDate to,
        @RequestParam(required=false) UUID healerId,
        @RequestParam(required=false) String sessionType,
        @RequestParam(required=false) String sessionStatus
    ) {
        return service.dashboard(from, to, healerId, sessionType, sessionStatus);
    }
    @GetMapping("/healers/{healerId}/performance")
    public Map<String,Object> performance(
        @PathVariable UUID healerId,
        @RequestParam(required=false) LocalDate from,
        @RequestParam(required=false) LocalDate to
    ) {
        return service.performance(healerId, from, to);
    }
    @GetMapping("/rates")
    public Object rates(@RequestParam(required=false) UUID healerId) { return service.rates(healerId); }
    @PostMapping("/rates")
    public Map<String,Object> rate(@RequestBody Map<String,Object> body,@AuthenticationPrincipal Jwt jwt) { return service.createRate(body,UUID.fromString(jwt.getSubject())); }
    @GetMapping
    public Map<String,Object> list(
        @RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="50") int size
    ) {
        return service.list(page, size);
    }
    @GetMapping("/clarifications")
    public Object clarifications(@RequestParam(required=false) String status) {
        return service.clarifications(status);
    }
    @PatchMapping("/clarifications/{requestId}")
    public Map<String,Object> updateClarification(
        @PathVariable UUID requestId,
        @RequestBody Map<String,String> body,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.updateClarification(
            requestId, body.get("status"), body.get("response"), UUID.fromString(jwt.getSubject()));
    }
    @PostMapping("/generate")
    public Map<String,Object> generate(@RequestBody Map<String,String> body,@AuthenticationPrincipal Jwt jwt) {
        return service.generate(parseUuid(body.get("healerId"), "Select a healer."),
            parseDate(body.get("from")), parseDate(body.get("to")), UUID.fromString(jwt.getSubject()));
    }
    @GetMapping("/{payoutId}")
    public Map<String,Object> detail(@PathVariable UUID payoutId) { return service.detail(payoutId); }
    @PatchMapping("/{payoutId}/status")
    public Map<String,Object> status(@PathVariable UUID payoutId,@RequestBody Map<String,String> body,@AuthenticationPrincipal Jwt jwt) {
        return service.transition(payoutId,body.get("status"),body.get("reason"),body.get("paymentReference"),UUID.fromString(jwt.getSubject()));
    }
    @PostMapping("/{payoutId}/adjustments")
    public Map<String,Object> adjustment(@PathVariable UUID payoutId,@RequestBody Map<String,Object> body,@AuthenticationPrincipal Jwt jwt) {
        return service.addAdjustment(payoutId, parseAmount(body.get("amount")),
            body.get("type") == null ? null : body.get("type").toString(),
            body.get("reason") == null ? null : body.get("reason").toString(),
            body.get("notes") == null ? null : body.get("notes").toString(),
            UUID.fromString(jwt.getSubject()));
    }
    @GetMapping("/{payoutId}/statement")
    public ResponseEntity<byte[]> statement(
        @PathVariable UUID payoutId,
        @RequestParam(defaultValue="CSV") String format
    ) {
        HealerPayoutStatementExportService.StatementFile file =
            statements.export(payoutId, null, format);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.filename() + "\"")
            .contentType(MediaType.parseMediaType(file.mediaType()))
            .body(file.bytes());
    }

    private UUID parseUuid(String value, String message) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REQUEST_VALUE_INVALID", message);
        }
    }

    private LocalDate parseDate(String value) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeException | NullPointerException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAYOUT_PERIOD_REQUIRED",
                "Provide valid payout period start and end dates.");
        }
    }

    private BigDecimal parseAmount(Object value) {
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ADJUSTMENT_INVALID",
                "Provide a valid adjustment amount.");
        }
    }
}
