package com.auralife.api.controller;

import com.auralife.api.dto.CaseAssignmentRequest;
import com.auralife.api.service.AdminWorkspaceService;
import com.auralife.api.service.ClinicalJourneyAnalyticsService;
import com.auralife.api.service.AuditTrailService;
import com.auralife.api.service.LeadPractitionerService;
import com.auralife.api.service.AppointmentService;
import com.auralife.api.service.ProgressTrackingService;
import com.auralife.api.dto.HealerReassignmentRequest;
import com.auralife.api.dto.AdminAppointmentResponse;
import com.auralife.api.dto.ProgressEntryRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@RestController
@RequestMapping("/api/v1/lead")
@PreAuthorize("hasRole('LEAD_PRACTITIONER')")
public class LeadPractitionerController {
    private final LeadPractitionerService service;
    private final AdminWorkspaceService workspace;
    private final ClinicalJourneyAnalyticsService analytics;
    private final AuditTrailService audit;
    private final AppointmentService appointments;
    private final ProgressTrackingService progress;

    public LeadPractitionerController(LeadPractitionerService service, AdminWorkspaceService workspace,
        ClinicalJourneyAnalyticsService analytics,AuditTrailService audit,AppointmentService appointments,
        ProgressTrackingService progress) {
        this.service = service;
        this.workspace = workspace;
        this.analytics = analytics;
        this.audit=audit;
        this.appointments=appointments;
        this.progress=progress;
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(@RequestParam(required = false) String search,
        @RequestParam(required = false) LocalDate date) {
        return service.dashboard(search, date);
    }

    @GetMapping("/clinical-analytics")
    public Map<String,Object> clinicalAnalytics(@RequestParam(required=false) java.time.LocalDate from,
        @RequestParam(required=false) java.time.LocalDate to,@RequestParam(required=false) UUID customerId,
        @RequestParam(required=false) UUID caseId,@RequestParam(required=false) UUID healerId,
        @RequestParam(required=false) String status,@RequestParam(required=false) String sessionType,
        @RequestParam(required=false) String sessionStatus,@RequestParam(required=false) String search,
        @RequestParam(required=false) String sortBy,@RequestParam(required=false) String sortDirection,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return analytics.clinical(from,to,customerId,caseId,healerId,status,sessionType,
            sessionStatus,search,sortBy,sortDirection,page,size);
    }

    @GetMapping(value="/cases/{caseId}/progress/report",produces=MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> progressReport(@PathVariable UUID caseId,
        @RequestParam(defaultValue="EN") String language,@AuthenticationPrincipal Jwt jwt) {
        byte[] report=progress.adminReportPdf(caseId,UUID.fromString(jwt.getSubject()),language);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"case-progress-"+caseId+".pdf\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(report);
    }

    @GetMapping("/cases/{caseId}/progress")
    public Map<String,Object> caseProgress(@PathVariable UUID caseId) {
        return progress.adminProgress(caseId, null, null, null, null,
            null, null, null);
    }

    @PostMapping("/cases/{caseId}/progress/final-assessment")
    public Map<String,Object> createFinalAssessment(@PathVariable UUID caseId,
        @Valid @RequestBody ProgressEntryRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return progress.createFinalAssessment(
            caseId, UUID.fromString(jwt.getSubject()), request);
    }

    @PostMapping("/cases/{caseId}/progress/entries/{entryId}/submit")
    public Map<String,Object> submitFinalAssessment(@PathVariable UUID caseId,
        @PathVariable UUID entryId, @AuthenticationPrincipal Jwt jwt) {
        return progress.submitFinalAssessment(
            caseId, entryId, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/history")
    public Map<String,Object> operationalHistory(@RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="25") int size,@RequestParam(required=false) java.time.LocalDate from,
        @RequestParam(required=false) java.time.LocalDate to,@RequestParam(required=false) String module,
        @RequestParam(required=false) String action,@RequestParam(required=false) String result,
        @RequestParam(required=false) String search) {
        return audit.leadOperationalPage(page,size,from,to,module,action,result,search);
    }

    @PatchMapping("/cases/{caseId}/healers")
    public Map<String, Object> assignHealers(@PathVariable UUID caseId,
        @Valid @RequestBody CaseAssignmentRequest request, @AuthenticationPrincipal Jwt jwt) {
        Map<String,Object> detail=new java.util.LinkedHashMap<>(workspace.assignCaseHealers(caseId, request, UUID.fromString(jwt.getSubject())));
        detail.remove("payments");
        return detail;
    }

    @PatchMapping("/sessions/{appointmentId}/reassign")
    public AdminAppointmentResponse reassignSession(@PathVariable UUID appointmentId,
        @Valid @RequestBody HealerReassignmentRequest request,@AuthenticationPrincipal Jwt jwt) {
        return appointments.reassignHealer(appointmentId,request,UUID.fromString(jwt.getSubject()));
    }
}
