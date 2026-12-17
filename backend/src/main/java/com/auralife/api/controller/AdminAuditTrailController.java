package com.auralife.api.controller;

import com.auralife.api.service.AuditTrailService;
import com.auralife.api.service.ReportExportService;
import com.auralife.api.service.ReportExportService.ReportColumn;
import com.auralife.api.service.ReportExportService.ReportDocument;
import com.auralife.api.service.ReportExportService.ReportFile;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/audit-logs")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAuditTrailController {
    private static final int EXPORT_PAGE_SIZE = 100;
    private static final int MAX_EXPORT_RECORDS = 50_000;
    private static final List<ReportColumn> EXPORT_COLUMNS = List.of(
        new ReportColumn("createdAt", "Timestamp (Asia/Kolkata)", true, false),
        new ReportColumn("id", "Audit ID", false, false),
        new ReportColumn("actorName", "User", false, false),
        new ReportColumn("actorRole", "User role", false, false),
        new ReportColumn("actionType", "Action type", false, false),
        new ReportColumn("action", "Action", false, false),
        new ReportColumn("module", "Module", false, false),
        new ReportColumn("recordId", "Entity ID", false, false),
        new ReportColumn("customerId", "Customer ID", false, false),
        new ReportColumn("caseEpisodeId", "Case / episode ID", false, false),
        new ReportColumn("sessionId", "Session ID", false, false),
        new ReportColumn("bookingId", "Booking ID", false, false),
        new ReportColumn("result", "Result", false, false),
        new ReportColumn("previousValue", "Previous values", false, false),
        new ReportColumn("newValue", "Updated values", false, false),
        new ReportColumn("reason", "Reason", false, false),
        new ReportColumn("correlationId", "Correlation ID", false, false)
    );

    private final AuditTrailService auditTrailService;
    private final ReportExportService reportExportService;

    public AdminAuditTrailController(AuditTrailService auditTrailService,
        ReportExportService reportExportService) {
        this.auditTrailService = auditTrailService;
        this.reportExportService = reportExportService;
    }

    @GetMapping("/summary")
    public Map<String,Object> summary(HttpServletRequest request, @AuthenticationPrincipal Jwt jwt) {
        UUID actorId = UUID.fromString(jwt.getSubject());
        try {
            Map<String, Object> response = auditTrailService.summary();
            auditTrailService.record(actorId, "AUDIT_SUMMARY_VIEWED", "AUDIT_LOG", null,
                null, Map.of("view", "summary"), null, "SUCCESS",
                request.getHeader("X-Request-Id"), request.getRemoteAddr(),
                request.getHeader("User-Agent"));
            return response;
        } catch (RuntimeException ex) {
            recordFailure(actorId, "AUDIT_SUMMARY_VIEW_FAILED", request, ex);
            throw ex;
        }
    }

    @GetMapping
    public Map<String, Object> list(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String module,
        @RequestParam(required = false) String action,
        @RequestParam(required = false) String role,
        @RequestParam(required = false) String result,
        @RequestParam(required = false) String search,
        @RequestParam(required = false) String actionType,
        @RequestParam(required = false) String userName,
        @RequestParam(required = false) UUID auditId,
        @RequestParam(required = false) UUID entityId,
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID caseEpisodeId,
        @RequestParam(required = false) UUID sessionId,
        @RequestParam(required = false) UUID bookingId,
        @RequestParam(defaultValue = "createdAt") String sortBy,
        @RequestParam(defaultValue = "DESC") String sortDirection,
        HttpServletRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        UUID actorId = UUID.fromString(jwt.getSubject());
        try {
            Map<String, Object> response = auditTrailService.page(page, size, from, to, module, action, role, result,
                search, actionType, userName, auditId, entityId, customerId, caseEpisodeId,
                sessionId, bookingId, sortBy, sortDirection);
            auditTrailService.record(actorId, "AUDIT_TRAIL_VIEWED", "AUDIT_LOG", null, null,
                Map.of("page", page, "size", size), null, "SUCCESS",
                request.getHeader("X-Request-Id"), request.getRemoteAddr(),
                request.getHeader("User-Agent"));
            return response;
        } catch (RuntimeException ex) {
            recordFailure(actorId, "AUDIT_TRAIL_VIEW_FAILED", request, ex);
            throw ex;
        }
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String module,
        @RequestParam(required = false) String action,
        @RequestParam(required = false) String role,
        @RequestParam(required = false) String result,
        @RequestParam(required = false) String search,
        @RequestParam(required = false) String actionType,
        @RequestParam(required = false) String userName,
        @RequestParam(required = false) UUID auditId,
        @RequestParam(required = false) UUID entityId,
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID caseEpisodeId,
        @RequestParam(required = false) UUID sessionId,
        @RequestParam(required = false) UUID bookingId,
        @RequestParam(defaultValue = "createdAt") String sortBy,
        @RequestParam(defaultValue = "DESC") String sortDirection,
        @RequestParam(defaultValue = "CSV") String format,
        HttpServletRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        UUID actorId = UUID.fromString(jwt.getSubject());
        try {
            List<Map<String, Object>> records = new ArrayList<>();
            int pageIndex = 0;
            int totalPages;
            do {
                Map<String, Object> page = auditTrailService.page(pageIndex, EXPORT_PAGE_SIZE,
                    from, to, module, action, role, result, search, actionType, userName, auditId,
                    entityId, customerId, caseEpisodeId, sessionId, bookingId, sortBy,
                    sortDirection);
                long totalRecords = ((Number) page.get("totalElements")).longValue();
                if (totalRecords > MAX_EXPORT_RECORDS) {
                    throw new IllegalArgumentException(
                        "Narrow the date range or filters to export no more than 50,000 audit records.");
                }
                totalPages = (int) page.get("totalPages");
                for (Object row : (List<?>) page.get("content")) {
                    Map<?, ?> item = (Map<?, ?>) row;
                    Map<String, Object> record = new LinkedHashMap<>();
                    for (ReportColumn column : EXPORT_COLUMNS) {
                        record.put(column.key(), item.get(column.key()));
                    }
                    records.add(record);
                }
                pageIndex++;
            } while (pageIndex < totalPages);

            Map<String, Object> filters = exportFilters(from, to, module, action, role, result,
                search, actionType, userName, auditId, entityId, customerId, caseEpisodeId,
                sessionId, bookingId, sortBy, sortDirection);
            ReportDocument document = new ReportDocument("Audit History", EXPORT_COLUMNS,
                records, filters, Map.of("Records", records.size()),
                OffsetDateTime.now(java.time.ZoneOffset.UTC));
            ReportFile file = reportExportService.export(document, format);
            auditTrailService.record(actorId, "AUDIT_TRAIL_EXPORTED", "AUDIT_LOG", null, null,
                Map.of("format", format.toUpperCase(java.util.Locale.ROOT),
                    "recordCount", records.size()), null, "SUCCESS",
                request.getHeader("X-Request-Id"), request.getRemoteAddr(),
                request.getHeader("User-Agent"));
            return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                    "attachment; filename=\"" + file.filename() + "\"")
                .contentType(MediaType.parseMediaType(file.mediaType()))
                .body(file.bytes());
        } catch (RuntimeException ex) {
            recordFailure(actorId, "AUDIT_TRAIL_EXPORT_FAILED", request, ex);
            throw ex;
        }
    }

    private Map<String, Object> exportFilters(LocalDate from, LocalDate to, String module,
        String action, String role, String result, String search, String actionType,
        String userName, UUID auditId, UUID entityId, UUID customerId, UUID caseEpisodeId,
        UUID sessionId, UUID bookingId, String sortBy, String sortDirection) {
        Map<String, Object> filters = new LinkedHashMap<>();
        putFilter(filters, "from", from);
        putFilter(filters, "to", to);
        putFilter(filters, "module", module);
        putFilter(filters, "action", action);
        putFilter(filters, "role", role);
        putFilter(filters, "result", result);
        putFilter(filters, "search", search);
        putFilter(filters, "actionType", actionType);
        putFilter(filters, "userName", userName);
        putFilter(filters, "auditId", auditId);
        putFilter(filters, "entityId", entityId);
        putFilter(filters, "customerId", customerId);
        putFilter(filters, "caseEpisodeId", caseEpisodeId);
        putFilter(filters, "sessionId", sessionId);
        putFilter(filters, "bookingId", bookingId);
        putFilter(filters, "sortBy", sortBy);
        putFilter(filters, "sortDirection", sortDirection);
        return filters;
    }

    private void putFilter(Map<String, Object> filters, String name, Object value) {
        if (value != null && !value.toString().isBlank()) filters.put(name, value);
    }

    private void recordFailure(UUID actorId, String action, HttpServletRequest request,
        RuntimeException cause) {
        try {
            auditTrailService.record(actorId, action, "AUDIT_LOG", null, null,
                Map.of("errorCode", "AUDIT_OPERATION_FAILED"), null, "FAILURE",
                request.getHeader("X-Request-Id"), request.getRemoteAddr(),
                request.getHeader("User-Agent"));
        } catch (RuntimeException auditFailure) {
            cause.addSuppressed(auditFailure);
        }
    }
}
