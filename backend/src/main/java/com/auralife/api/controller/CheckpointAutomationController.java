package com.auralife.api.controller;

import com.auralife.api.dto.CheckpointRuleRequest;
import com.auralife.api.dto.CheckpointReviewDecisionRequest;
import com.auralife.api.dto.CheckpointSubmissionRequest;
import com.auralife.api.dto.MaintenanceActivationRequest;
import com.auralife.api.dto.MaintenanceDecisionRequest;
import com.auralife.api.dto.MaintenanceSessionRequest;
import com.auralife.api.service.CheckpointAutomationService;
import com.auralife.api.service.CheckpointReportExportService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CheckpointAutomationController {
    private final CheckpointAutomationService service;
    private final CheckpointReportExportService exports;

    public CheckpointAutomationController(CheckpointAutomationService service,
        CheckpointReportExportService exports) {
        this.service = service;
        this.exports = exports;
    }

    @GetMapping("/admin/automation/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String,Object> adminDashboard() {
        return service.adminDashboard();
    }

    @GetMapping("/admin/automation/rules")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Map<String,Object>> rules() {
        return service.rules();
    }

    @PostMapping("/api/v1/admin/automation/rules")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String,Object> createRule(@Valid @RequestBody CheckpointRuleRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.upsertRule(null,request,UUID.fromString(jwt.getSubject()));
    }

    @PutMapping("/api/v1/admin/automation/rules/{ruleId}")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String,Object> updateRule(@PathVariable UUID ruleId,
        @Valid @RequestBody CheckpointRuleRequest request,@AuthenticationPrincipal Jwt jwt) {
        return service.upsertRule(ruleId,request,UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/api/v1/admin/automation/generate/{caseId}")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String,Object> generate(@PathVariable UUID caseId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.generateForCase(caseId,UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/api/v1/admin/automation/maintenance/{caseId}/evaluate")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String,Object> evaluate(@PathVariable UUID caseId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.evaluateMaintenance(caseId,UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/api/v1/admin/automation/maintenance/recommendations/{id}/decision")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String,Object> decide(@PathVariable UUID id,
        @Valid @RequestBody MaintenanceDecisionRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.decideMaintenance(id,request,UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/api/v1/admin/automation/maintenance/packages/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String,Object> activate(@PathVariable UUID id,
        @Valid @RequestBody MaintenanceActivationRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.activateMaintenancePackage(id,request.paymentId(),
            UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/api/v1/admin/automation/maintenance/packages/{id}/sessions")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String,Object> recordSession(@PathVariable UUID id,
        @Valid @RequestBody MaintenanceSessionRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.recordMaintenanceSession(id,request.therapySessionId(),
            UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/api/v1/admin/automation/jobs/{id}/retry")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String,Object> retryJob(@PathVariable UUID id,
        @AuthenticationPrincipal Jwt jwt) {
        return service.retryFailedJob(id,UUID.fromString(jwt.getSubject()));
    }

    @PutMapping("/api/v1/admin/automation/controls/{key}")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String,Object> control(@PathVariable String key,@RequestParam boolean enabled,
        @AuthenticationPrincipal Jwt jwt) {
        service.setAutomationEnabled(key,enabled,UUID.fromString(jwt.getSubject()));
        return Map.of("key",key,"enabled",enabled);
    }

    @GetMapping("/api/v1/admin/automation/reports/{type}")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Map<String,Object>> report(@PathVariable String type) {
        return service.report(type);
    }

    @GetMapping("/api/v1/admin/automation/reports/{type}/export")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> exportReport(@PathVariable String type,
        @RequestParam(defaultValue="PDF") String format) {
        byte[] bytes=exports.export(type,format);
        boolean pdf="PDF".equalsIgnoreCase(format);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"auralife-"+type.toLowerCase()+"."+ (pdf?"pdf":"xlsx")+"\"")
            .contentType(pdf?MediaType.APPLICATION_PDF:
                MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
            .body(bytes);
    }

    @GetMapping("/api/v1/lead/automation/dashboard")
    @PreAuthorize("hasRole('LEAD_PRACTITIONER')")
    public Map<String,Object> leadDashboard() {
        return service.leadDashboard();
    }

    @PostMapping("/api/v1/lead/automation/maintenance/recommendations/{id}/decision")
    @PreAuthorize("hasRole('LEAD_PRACTITIONER')")
    public Map<String,Object> leadDecide(@PathVariable UUID id,
        @Valid @RequestBody MaintenanceDecisionRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.decideMaintenance(id,request,UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/api/v1/healer/automation/checkpoints")
    @PreAuthorize("hasRole('HEALER')")
    public List<Map<String,Object>> healerCheckpoints(@AuthenticationPrincipal Jwt jwt) {
        return service.healerCheckpoints(UUID.fromString(jwt.getSubject()));
    }

    @PutMapping("/api/v1/healer/automation/checkpoints/{id}")
    @PreAuthorize("hasRole('HEALER')")
    public Map<String,Object> submitCheckpoint(@PathVariable UUID id,
        @Valid @RequestBody CheckpointSubmissionRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.submitCheckpoint(id,UUID.fromString(jwt.getSubject()),request,true);
    }

    @PostMapping("/api/v1/admin/automation/checkpoints/{id}/decision")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String,Object> adminCheckpointDecision(@PathVariable UUID id,
        @Valid @RequestBody CheckpointReviewDecisionRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.decideCheckpoint(id,UUID.fromString(jwt.getSubject()),request);
    }

    @PostMapping("/api/v1/lead/automation/checkpoints/{id}/decision")
    @PreAuthorize("hasRole('LEAD_PRACTITIONER')")
    public Map<String,Object> leadCheckpointDecision(@PathVariable UUID id,
        @Valid @RequestBody CheckpointReviewDecisionRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.decideCheckpoint(id,UUID.fromString(jwt.getSubject()),request);
    }

    @PostMapping("/api/v1/healer/automation/maintenance/packages/{id}/sessions")
    @PreAuthorize("hasRole('HEALER')")
    public Map<String,Object> healerRecordSession(@PathVariable UUID id,
        @Valid @RequestBody MaintenanceSessionRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.recordMaintenanceSession(id,request.therapySessionId(),
            UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/api/v1/customer/automation/progress")
    @PreAuthorize("hasRole('CUSTOMER')")
    public Map<String,Object> customerProgress(@AuthenticationPrincipal Jwt jwt) {
        return service.customerProgress(UUID.fromString(jwt.getSubject()));
    }
}
