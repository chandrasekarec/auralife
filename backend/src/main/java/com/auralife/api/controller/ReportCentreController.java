package com.auralife.api.controller;

import com.auralife.api.dto.CustomReportGenerateRequest;
import com.auralife.api.dto.CustomReportConfigurationRequest;
import com.auralife.api.dto.CustomReportRequest;
import com.auralife.api.dto.ReportFilters;
import com.auralife.api.dto.ReportGenerateRequest;
import com.auralife.api.dto.ReportScheduleRequest;
import com.auralife.api.dto.ReportScheduleUpdateRequest;
import com.auralife.api.service.ReportCentreService;
import com.auralife.api.service.ReportExportService.ReportFile;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/api/v1")
public class ReportCentreController {
    private final ReportCentreService reports;

    public ReportCentreController(ReportCentreService reports) {
        this.reports = reports;
    }

    @GetMapping("/admin/reports/catalogue")
    public java.util.List<java.util.Map<String, Object>> adminCatalogue(
        @AuthenticationPrincipal Jwt jwt) {
        return reports.catalogue("ADMIN", userId(jwt));
    }

    @GetMapping("/admin/reports/preview")
    public java.util.Map<String, Object> adminPreview(
        @RequestParam String reportKey,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID episodeId,
        @RequestParam(required = false) UUID healerId,
        @RequestParam(required = false) String customerName,
        @RequestParam(required = false) String sessionStatus,
        @RequestParam(required = false) String bookingStatus,
        @RequestParam(required = false) String packageType,
        @RequestParam(required = false) String communicationChannel,
        @RequestParam(required = false) String paymentStatus,
        @RequestParam(required = false) String status,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.preview("ADMIN", userId(jwt), reportKey,
            filters(from, to, customerId, episodeId, healerId, customerName,
                sessionStatus, bookingStatus, packageType, communicationChannel,
                paymentStatus, status), page, size);
    }

    @PostMapping("/admin/reports/generate")
    public java.util.Map<String, Object> adminGenerate(
        @Valid @RequestBody ReportGenerateRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.generate("ADMIN", userId(jwt), request);
    }

    @GetMapping("/admin/reports/custom/fields")
    public java.util.Map<String, Object> adminCustomFields(
        @AuthenticationPrincipal Jwt jwt) {
        return reports.customFields("ADMIN");
    }

    @PostMapping("/admin/reports/custom/preview")
    public java.util.Map<String, Object> adminCustomPreview(
        @Valid @RequestBody CustomReportRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.customPreview("ADMIN", userId(jwt), request);
    }

    @PostMapping("/admin/reports/custom/generate")
    public java.util.Map<String, Object> adminCustomGenerate(
        @Valid @RequestBody CustomReportGenerateRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.customGenerate("ADMIN", userId(jwt), request);
    }

    @GetMapping("/admin/reports/custom/configurations")
    public java.util.List<java.util.Map<String, Object>> adminCustomConfigurations(
        @AuthenticationPrincipal Jwt jwt) {
        return reports.customConfigurations(userId(jwt));
    }

    @PostMapping("/admin/reports/custom/configurations")
    public java.util.Map<String, Object> adminSaveCustomConfiguration(
        @Valid @RequestBody CustomReportConfigurationRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.saveCustomConfiguration(userId(jwt), request);
    }

    @org.springframework.web.bind.annotation.DeleteMapping(
        "/admin/reports/custom/configurations/{configId}")
    public java.util.Map<String, Object> adminDeleteCustomConfiguration(
        @PathVariable UUID configId,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.deleteCustomConfiguration(userId(jwt), configId);
    }

    @GetMapping("/admin/reports/history")
    public java.util.Map<String, Object> adminHistory(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.history("ADMIN", userId(jwt), page, size);
    }

    @GetMapping("/admin/reports/history/{historyId}")
    public java.util.Map<String, Object> adminHistoryDetail(
        @PathVariable UUID historyId,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.historyDetail("ADMIN", userId(jwt), historyId);
    }

    @GetMapping("/admin/reports/history/{historyId}/download")
    public ResponseEntity<byte[]> adminDownload(
        @PathVariable UUID historyId,
        @AuthenticationPrincipal Jwt jwt) {
        return download(reports.download("ADMIN", userId(jwt), historyId));
    }

    @PostMapping("/admin/reports/history/{historyId}/retry")
    public java.util.Map<String, Object> adminRetry(
        @PathVariable UUID historyId,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.retry("ADMIN", userId(jwt), historyId);
    }

    @GetMapping("/admin/reports/schedules")
    public java.util.List<java.util.Map<String, Object>> adminSchedules() {
        return reports.scheduleList();
    }

    @PostMapping("/admin/reports/schedules")
    public java.util.Map<String, Object> adminScheduleCreate(
        @Valid @RequestBody ReportScheduleRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.scheduleCreate(userId(jwt), request);
    }

    @PatchMapping("/admin/reports/schedules/{scheduleId}")
    public java.util.Map<String, Object> adminScheduleUpdate(
        @PathVariable UUID scheduleId,
        @Valid @RequestBody ReportScheduleUpdateRequest request) {
        return reports.scheduleUpdate(scheduleId, request);
    }

    @GetMapping("/admin/reports/schedules/{scheduleId}/deliveries")
    public java.util.List<java.util.Map<String, Object>> adminScheduleDeliveries(
        @PathVariable UUID scheduleId) {
        return reports.scheduleDeliveries(scheduleId);
    }

    @GetMapping("/lead/reports/catalogue")
    public java.util.List<java.util.Map<String, Object>> leadCatalogue(
        @AuthenticationPrincipal Jwt jwt) {
        return reports.catalogue("LEAD_PRACTITIONER", userId(jwt));
    }

    @GetMapping("/lead/reports/preview")
    public java.util.Map<String, Object> leadPreview(
        @RequestParam String reportKey,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID episodeId,
        @RequestParam(required = false) UUID healerId,
        @RequestParam(required = false) String customerName,
        @RequestParam(required = false) String sessionStatus,
        @RequestParam(required = false) String bookingStatus,
        @RequestParam(required = false) String packageType,
        @RequestParam(required = false) String communicationChannel,
        @RequestParam(required = false) String status,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.preview("LEAD_PRACTITIONER", userId(jwt), reportKey,
            filters(from, to, customerId, episodeId, healerId, customerName,
                sessionStatus, bookingStatus, packageType, communicationChannel,
                null, status), page, size);
    }

    @PostMapping("/lead/reports/generate")
    public java.util.Map<String, Object> leadGenerate(
        @Valid @RequestBody ReportGenerateRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.generate("LEAD_PRACTITIONER", userId(jwt), request);
    }

    @GetMapping("/lead/reports/history")
    public java.util.Map<String, Object> leadHistory(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.history("LEAD_PRACTITIONER", userId(jwt), page, size);
    }

    @GetMapping("/lead/reports/history/{historyId}")
    public java.util.Map<String, Object> leadHistoryDetail(
        @PathVariable UUID historyId,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.historyDetail("LEAD_PRACTITIONER", userId(jwt), historyId);
    }

    @GetMapping("/lead/reports/history/{historyId}/download")
    public ResponseEntity<byte[]> leadDownload(
        @PathVariable UUID historyId,
        @AuthenticationPrincipal Jwt jwt) {
        return download(reports.download("LEAD_PRACTITIONER", userId(jwt), historyId));
    }

    @PostMapping("/lead/reports/history/{historyId}/retry")
    public java.util.Map<String, Object> leadRetry(
        @PathVariable UUID historyId,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.retry("LEAD_PRACTITIONER", userId(jwt), historyId);
    }

    @GetMapping("/healer/reports/catalogue")
    public java.util.List<java.util.Map<String, Object>> healerCatalogue(
        @AuthenticationPrincipal Jwt jwt) {
        return reports.catalogue("HEALER", userId(jwt));
    }

    @GetMapping("/healer/reports/preview")
    public java.util.Map<String, Object> healerPreview(
        @RequestParam String reportKey,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID episodeId,
        @RequestParam(required = false) UUID healerId,
        @RequestParam(required = false) String customerName,
        @RequestParam(required = false) String sessionStatus,
        @RequestParam(required = false) String bookingStatus,
        @RequestParam(required = false) String packageType,
        @RequestParam(required = false) String communicationChannel,
        @RequestParam(required = false) String status,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.preview("HEALER", userId(jwt), reportKey,
            filters(from, to, customerId, episodeId, healerId, customerName,
                sessionStatus, bookingStatus, packageType, communicationChannel,
                null, status), page, size);
    }

    @PostMapping("/healer/reports/generate")
    public java.util.Map<String, Object> healerGenerate(
        @Valid @RequestBody ReportGenerateRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.generate("HEALER", userId(jwt), request);
    }

    @GetMapping("/healer/reports/history")
    public java.util.Map<String, Object> healerHistory(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.history("HEALER", userId(jwt), page, size);
    }

    @GetMapping("/healer/reports/history/{historyId}")
    public java.util.Map<String, Object> healerHistoryDetail(
        @PathVariable UUID historyId,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.historyDetail("HEALER", userId(jwt), historyId);
    }

    @GetMapping("/healer/reports/history/{historyId}/download")
    public ResponseEntity<byte[]> healerDownload(
        @PathVariable UUID historyId,
        @AuthenticationPrincipal Jwt jwt) {
        return download(reports.download("HEALER", userId(jwt), historyId));
    }

    @PostMapping("/healer/reports/history/{historyId}/retry")
    public java.util.Map<String, Object> healerRetry(
        @PathVariable UUID historyId,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.retry("HEALER", userId(jwt), historyId);
    }

    @GetMapping("/customer/reports/catalogue")
    public java.util.List<java.util.Map<String, Object>> customerCatalogue(
        @AuthenticationPrincipal Jwt jwt) {
        return reports.catalogue("CUSTOMER", userId(jwt));
    }

    @GetMapping("/customer/reports/preview")
    public java.util.Map<String, Object> customerPreview(
        @RequestParam String reportKey,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) UUID episodeId,
        @RequestParam(required = false) String sessionStatus,
        @RequestParam(required = false) String bookingStatus,
        @RequestParam(required = false) String packageType,
        @RequestParam(required = false) String communicationChannel,
        @RequestParam(required = false) String status,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.preview("CUSTOMER", userId(jwt), reportKey,
            filters(from, to, null, episodeId, null, null,
                sessionStatus, bookingStatus, packageType, communicationChannel,
                null, status), page, size);
    }

    @PostMapping("/customer/reports/generate")
    public java.util.Map<String, Object> customerGenerate(
        @Valid @RequestBody ReportGenerateRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.generate("CUSTOMER", userId(jwt), request);
    }

    @GetMapping("/customer/reports/history")
    public java.util.Map<String, Object> customerHistory(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.history("CUSTOMER", userId(jwt), page, size);
    }

    @GetMapping("/customer/reports/history/{historyId}")
    public java.util.Map<String, Object> customerHistoryDetail(
        @PathVariable UUID historyId,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.historyDetail("CUSTOMER", userId(jwt), historyId);
    }

    @GetMapping("/customer/reports/history/{historyId}/download")
    public ResponseEntity<byte[]> customerDownload(
        @PathVariable UUID historyId,
        @AuthenticationPrincipal Jwt jwt) {
        return download(reports.download("CUSTOMER", userId(jwt), historyId));
    }

    @PostMapping("/customer/reports/history/{historyId}/retry")
    public java.util.Map<String, Object> customerRetry(
        @PathVariable UUID historyId,
        @AuthenticationPrincipal Jwt jwt) {
        return reports.retry("CUSTOMER", userId(jwt), historyId);
    }

    private ReportFilters filters(LocalDate from, LocalDate to, UUID customerId,
        UUID episodeId, UUID healerId, String customerName, String sessionStatus,
        String bookingStatus, String packageType, String communicationChannel,
        String paymentStatus, String status) {
        return new ReportFilters(from, to, customerId, episodeId, healerId, customerName,
            sessionStatus, bookingStatus, packageType, communicationChannel,
            paymentStatus, status);
    }

    private UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private ResponseEntity<byte[]> download(ReportFile file) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"" + file.filename() + "\"")
            .contentType(MediaType.parseMediaType(file.mediaType()))
            .body(file.bytes());
    }
}
