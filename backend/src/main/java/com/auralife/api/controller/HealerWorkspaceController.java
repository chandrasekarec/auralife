package com.auralife.api.controller;

import com.auralife.api.service.HealerWorkspaceService;
import com.auralife.api.service.FeedbackCorrectionService;
import com.auralife.api.service.ClinicalJourneyAnalyticsService;
import com.auralife.api.service.ProgressTrackingService;
import com.auralife.api.dto.CaseProgressNoteRequest;
import com.auralife.api.dto.ProgressEntryRequest;
import com.auralife.api.dto.HealerSessionEntryRequest;
import com.auralife.api.dto.HealerFollowUpRequest;
import com.auralife.api.dto.HealerSessionCaseLinkRequest;
import com.auralife.api.dto.AttendanceRecordRequest;
import com.auralife.api.dto.CaseReassignmentRequest;
import com.auralife.api.time.IndiaTime;
import com.auralife.api.service.MissedAppointmentService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

@RestController
@RequestMapping("/api/v1/healer")
public class HealerWorkspaceController {
    private final HealerWorkspaceService healerWorkspaceService;
    private final ClinicalJourneyAnalyticsService analytics;
    private final ProgressTrackingService progress;
    private final FeedbackCorrectionService feedbackCorrections;
    private final MissedAppointmentService missedAppointments;

    public HealerWorkspaceController(HealerWorkspaceService healerWorkspaceService,
        ClinicalJourneyAnalyticsService analytics,
        ProgressTrackingService progress, FeedbackCorrectionService feedbackCorrections,
        MissedAppointmentService missedAppointments) {
        this.healerWorkspaceService = healerWorkspaceService;
        this.analytics = analytics;
        this.progress = progress;
        this.feedbackCorrections = feedbackCorrections;
        this.missedAppointments = missedAppointments;
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(@AuthenticationPrincipal Jwt jwt) {
        return healerWorkspaceService.dashboardSummary(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/clinical-analytics")
    public Map<String,Object> clinicalAnalytics(@AuthenticationPrincipal Jwt jwt,
        @RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to,
        @RequestParam(required=false) UUID customerId,@RequestParam(required=false) UUID caseId,
        @RequestParam(required=false) String status,@RequestParam(required=false) String sessionType,
        @RequestParam(required=false) String sessionStatus,@RequestParam(required=false) String search,
        @RequestParam(required=false) String sortBy,@RequestParam(required=false) String sortDirection,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return analytics.healerClinical(UUID.fromString(jwt.getSubject()),from,to,customerId,
            caseId,status,sessionType,sessionStatus,search,sortBy,sortDirection,page,size);
    }

    @GetMapping("/schedule")
    public Map<String, Object> schedule(
        @RequestParam(required = false) LocalDate date,
        @AuthenticationPrincipal Jwt jwt
    ) {
        LocalDate scheduleDate = date == null ? LocalDate.now(IndiaTime.ZONE) : date;
        return healerWorkspaceService.schedule(
            UUID.fromString(jwt.getSubject()),
            scheduleDate
        );
    }

    @GetMapping("/schedule/range")
    public java.util.List<Map<String,Object>> scheduleRange(@RequestParam LocalDate from,
        @RequestParam LocalDate to,@AuthenticationPrincipal Jwt jwt) {
        return healerWorkspaceService.scheduleRange(UUID.fromString(jwt.getSubject()),from,to);
    }

    @GetMapping("/profile")
    public Map<String,Object> profile(@AuthenticationPrincipal Jwt jwt) {
        return healerWorkspaceService.profile(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/cases")
    public java.util.List<Map<String, Object>> assignedCases(
        @AuthenticationPrincipal Jwt jwt
    ) {
        return healerWorkspaceService.assignedCases(UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/cases/{caseId}/reassignment-requests")
    public Map<String, Object> requestCaseReassignment(
        @PathVariable UUID caseId,
        @Valid @RequestBody CaseReassignmentRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return healerWorkspaceService.requestCaseReassignment(
            caseId, request, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/customers")
    public java.util.List<Map<String, Object>> assignedCustomers(
        @AuthenticationPrincipal Jwt jwt
    ) {
        return healerWorkspaceService.assignedCustomers(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/customers/{customerId}/profile")
    public Map<String,Object> assignedCustomerProfile(
        @PathVariable UUID customerId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return healerWorkspaceService.customerProfile(
            UUID.fromString(jwt.getSubject()), customerId);
    }

    @GetMapping("/feedback")
    public java.util.List<Map<String, Object>> assignedFeedback(
        @AuthenticationPrincipal Jwt jwt
    ) {
        return feedbackCorrections.healerList(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/customers/{customerId}/case-summary")
    public Map<String, Object> customerCaseSummary(
        @PathVariable UUID customerId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return healerWorkspaceService.customerCaseSummary(
            UUID.fromString(jwt.getSubject()), customerId);
    }

    @PostMapping("/sessions/{appointmentId}/start")
    public Map<String,Object> startSession(@PathVariable UUID appointmentId,@AuthenticationPrincipal Jwt jwt) {
        return healerWorkspaceService.startSession(UUID.fromString(jwt.getSubject()),appointmentId);
    }

    @PostMapping("/sessions/{appointmentId}/no-show")
    public com.auralife.api.dto.MissedAppointmentDashboardResponse.AttendanceRecord reportNoShow(
        @PathVariable UUID appointmentId,
        @Valid @RequestBody AttendanceRecordRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return missedAppointments.reportHealerNoShow(
            appointmentId, request, UUID.fromString(jwt.getSubject()));
    }

    @PutMapping("/sessions/{appointmentId}/case")
    public Map<String,Object> linkSessionCase(@PathVariable UUID appointmentId,
        @Valid @RequestBody HealerSessionCaseLinkRequest request,@AuthenticationPrincipal Jwt jwt) {
        return healerWorkspaceService.linkSessionCase(UUID.fromString(jwt.getSubject()),appointmentId,request.caseEpisodeId());
    }

    @GetMapping("/sessions/{appointmentId}/entry")
    public Map<String,Object> sessionEntry(@PathVariable UUID appointmentId,@AuthenticationPrincipal Jwt jwt) {
        return healerWorkspaceService.sessionEntry(UUID.fromString(jwt.getSubject()),appointmentId);
    }

    @PutMapping("/sessions/{appointmentId}/entry")
    public Map<String,Object> saveSessionEntry(@PathVariable UUID appointmentId,
        @Valid @RequestBody HealerSessionEntryRequest request,@AuthenticationPrincipal Jwt jwt) {
        return healerWorkspaceService.saveSessionEntry(UUID.fromString(jwt.getSubject()),appointmentId,request);
    }

    @GetMapping("/sessions/history")
    public java.util.List<Map<String,Object>> sessionHistory(@RequestParam(required=false) LocalDate from,
        @RequestParam(required=false) LocalDate to,@RequestParam(required=false) UUID customerId,
        @RequestParam(required=false) UUID caseId,@RequestParam(required=false) String status,
        @AuthenticationPrincipal Jwt jwt) {
        return healerWorkspaceService.sessionHistory(UUID.fromString(jwt.getSubject()),from,to,customerId,caseId,status);
    }

    @GetMapping("/follow-ups")
    public java.util.List<Map<String,Object>> followUps(@RequestParam(defaultValue="false") boolean pendingOnly,
        @AuthenticationPrincipal Jwt jwt) {
        return healerWorkspaceService.followUps(UUID.fromString(jwt.getSubject()),pendingOnly);
    }

    @GetMapping("/follow-ups/count")
    public Map<String,Object> followUpCounts(@AuthenticationPrincipal Jwt jwt) {
        return healerWorkspaceService.followUpCounts(UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/follow-ups")
    public Map<String,Object> createFollowUp(@Valid @RequestBody HealerFollowUpRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return healerWorkspaceService.createFollowUp(UUID.fromString(jwt.getSubject()),request);
    }

    @PostMapping("/follow-ups/{followUpId}/complete")
    public Map<String,Object> completeFollowUp(@PathVariable UUID followUpId,@AuthenticationPrincipal Jwt jwt) {
        return healerWorkspaceService.completeFollowUp(UUID.fromString(jwt.getSubject()),followUpId);
    }

    @GetMapping("/notifications")
    public java.util.List<Map<String,Object>> notifications(@AuthenticationPrincipal Jwt jwt) {
        return healerWorkspaceService.notifications(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/notifications/unread-count")
    public Map<String,Long> unreadNotificationCount(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("count",healerWorkspaceService.unreadNotificationCount(UUID.fromString(jwt.getSubject())));
    }

    @PostMapping("/notifications/{notificationId}/read")
    public void markNotificationRead(@PathVariable UUID notificationId,@AuthenticationPrincipal Jwt jwt) {
        healerWorkspaceService.markNotificationRead(UUID.fromString(jwt.getSubject()),notificationId);
    }

    @PostMapping("/cases/{caseId}/progress")
    public Map<String, Object> addAssignedCaseProgress(
        @PathVariable UUID caseId,
        @Valid @RequestBody CaseProgressNoteRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return healerWorkspaceService.addAssignedCaseProgress(
            UUID.fromString(jwt.getSubject()), caseId, request);
    }

    @GetMapping("/cases/{caseId}/progress")
    public Map<String, Object> caseProgress(
        @PathVariable UUID caseId,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String metricCategory,
        @RequestParam(required = false) Integer sessionNumber,
        @RequestParam(required = false) String recordedBy,
        @RequestParam(required = false) Boolean customerFeedback,
        @RequestParam(required = false) Boolean practitionerObservations,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return progress.healerProgress(UUID.fromString(jwt.getSubject()), caseId,
            from, to, metricCategory, sessionNumber, recordedBy,
            customerFeedback, practitionerObservations);
    }

    @PostMapping("/cases/{caseId}/progress/entries")
    public Map<String, Object> createProgressEntry(
        @PathVariable UUID caseId,
        @Valid @RequestBody ProgressEntryRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return progress.createHealerEntry(UUID.fromString(jwt.getSubject()), caseId, request);
    }

    @PutMapping("/cases/{caseId}/progress/entries/{entryId}")
    public Map<String, Object> editProgressEntry(
        @PathVariable UUID caseId,
        @PathVariable UUID entryId,
        @Valid @RequestBody ProgressEntryRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return progress.editHealerEntry(UUID.fromString(jwt.getSubject()),
            caseId, entryId, request);
    }

    @PostMapping("/cases/{caseId}/progress/entries/{entryId}/submit")
    public Map<String, Object> submitProgressEntry(
        @PathVariable UUID caseId,
        @PathVariable UUID entryId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return progress.submitHealerEntry(UUID.fromString(jwt.getSubject()),
            caseId, entryId);
    }

    @GetMapping("/cases/{caseId}/progress/entries/{entryId}/history")
    public java.util.List<Map<String, Object>> progressHistory(
        @PathVariable UUID caseId,
        @PathVariable UUID entryId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return progress.healerHistory(UUID.fromString(jwt.getSubject()), caseId, entryId);
    }

    @GetMapping(value = "/cases/{caseId}/progress/report",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> progressReport(
        @PathVariable UUID caseId,
        @RequestParam(defaultValue="EN") String language,
        @AuthenticationPrincipal Jwt jwt
    ) {
        byte[] report = progress.healerReportPdf(
            UUID.fromString(jwt.getSubject()), caseId,language);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
            "attachment; filename=\"case-progress-" + caseId + ".pdf\"");
        return new ResponseEntity<>(report, headers, 200);
    }

    @GetMapping("/documents")
    public java.util.List<Map<String,Object>> assignedDocuments(@AuthenticationPrincipal Jwt jwt) {
        return healerWorkspaceService.assignedDocuments(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/documents/{documentId}")
    public org.springframework.http.ResponseEntity<byte[]> assignedDocument(@PathVariable UUID documentId,
        @AuthenticationPrincipal Jwt jwt) {
        Map<String,Object> file=healerWorkspaceService.assignedDocument(UUID.fromString(jwt.getSubject()),documentId);
        return org.springframework.http.ResponseEntity.ok()
            .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\""+file.get("fileName").toString().replace("\"","")+"\"")
            .header("X-Content-Type-Options","nosniff")
            .contentType(org.springframework.http.MediaType.parseMediaType(file.get("contentType").toString()))
            .body((byte[])file.get("fileData"));
    }
}
