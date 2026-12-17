package com.auralife.api.controller;

import com.auralife.api.service.ExpenseService;
import com.auralife.api.service.FinancialAnalyticsService;
import com.auralife.api.service.FinancialReportService;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/financial-analytics")
@PreAuthorize("hasRole('ADMIN')")
public class AdminFinancialAnalyticsController {
    private final FinancialAnalyticsService analytics;
    private final ExpenseService expenses;
    private final FinancialReportService reports;

    public AdminFinancialAnalyticsController(
        FinancialAnalyticsService analytics,
        ExpenseService expenses,
        FinancialReportService reports
    ) {
        this.analytics = analytics;
        this.expenses = expenses;
        this.reports = reports;
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to
    ) {
        return analytics.dashboard(from, to);
    }

    @GetMapping("/transactions")
    public Object transactions(
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String method,
        @RequestParam(required = false) String search,
        @RequestParam(defaultValue = "250") int limit
    ) {
        return analytics.transactions(from, to, status, method, search, limit);
    }

    @GetMapping("/outstanding")
    public Map<String, Object> outstanding(
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID packageId,
        @RequestParam(required = false) String status
    ) {
        return analytics.outstanding(from, to, customerId, packageId, status);
    }

    @PatchMapping("/outstanding/{invoiceId}/follow-up")
    public Map<String, Object> followUp(
        @PathVariable UUID invoiceId,
        @RequestBody Map<String, Object> body,
        @AuthenticationPrincipal Jwt jwt
    ) {
        String next = body.get("nextFollowUpAt") == null ? null : body.get("nextFollowUpAt").toString();
        return analytics.updateFollowUp(
            invoiceId,
            String.valueOf(body.get("followUpStatus")),
            next == null ? null : OffsetDateTime.parse(next),
            body.get("notes") == null ? null : body.get("notes").toString(),
            UUID.fromString(jwt.getSubject())
        );
    }

    @GetMapping("/packages")
    public Object packages(
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to
    ) {
        return analytics.activePackages(from, to);
    }

    @GetMapping("/refunds")
    public Map<String, Object> refunds(
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to
    ) {
        return analytics.refundAnalytics(from, to);
    }

    @GetMapping("/expenses")
    public Object expenseList(
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String category,
        @RequestParam(required = false) String status
    ) {
        return expenses.list(from, to, category, status);
    }

    @PostMapping("/expenses")
    public Map<String, Object> createExpense(
        @RequestBody Map<String, Object> body,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return expenses.create(body, UUID.fromString(jwt.getSubject()));
    }

    @PatchMapping("/expenses/{expenseId}/status")
    public Map<String, Object> expenseStatus(
        @PathVariable UUID expenseId,
        @RequestBody Map<String, String> body,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return expenses.transition(
            expenseId,
            body.get("status"),
            body.get("reason"),
            UUID.fromString(jwt.getSubject())
        );
    }

    @GetMapping("/reports/{reportType}")
    public ResponseEntity<byte[]> report(
        @PathVariable String reportType,
        @RequestParam(defaultValue = "CSV") String format,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to
    ) {
        FinancialReportService.ReportFile file = reports.export(reportType, format, from, to);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.filename() + "\"")
            .contentType(MediaType.parseMediaType(file.mediaType()))
            .body(file.bytes());
    }
}
