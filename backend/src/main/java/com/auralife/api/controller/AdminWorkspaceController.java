package com.auralife.api.controller;

import com.auralife.api.dto.AdminContactMessageResponse;
import com.auralife.api.dto.AdminAnalyticsResponse;
import com.auralife.api.dto.PracticeSettingsRequest;
import com.auralife.api.dto.AdminCustomerResponse;
import com.auralife.api.dto.CustomerProfileUpdateRequest;
import com.auralife.api.dto.CustomerSessionCreateRequest;
import com.auralife.api.dto.CaseNoteRequest;
import com.auralife.api.dto.CaseStatusUpdateRequest;
import com.auralife.api.dto.CaseEpisodeCreateRequest;
import com.auralife.api.dto.CaseEpisodeUpdateRequest;
import com.auralife.api.dto.CaseAssignmentRequest;
import com.auralife.api.dto.CaseAssignmentRemovalRequest;
import com.auralife.api.dto.CaseAssignmentStatusRequest;
import com.auralife.api.dto.CaseProgressNoteRequest;
import com.auralife.api.dto.ProgressEntryRequest;
import com.auralife.api.dto.AdminDashboardResponse;
import com.auralife.api.dto.AdminHealerResponse;
import com.auralife.api.dto.AdminSessionResponse;
import com.auralife.api.dto.ContactMessageStatusUpdateRequest;
import com.auralife.api.dto.PageResponse;
import com.auralife.api.dto.SessionStatusUpdateRequest;
import com.auralife.api.service.AdminWorkspaceService;
import com.auralife.api.service.ClinicalJourneyAnalyticsService;
import com.auralife.api.service.ProgressTrackingService;
import com.auralife.api.time.IndiaTime;
import jakarta.validation.Valid;
import java.util.UUID;
import java.time.LocalDate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestPart;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminWorkspaceController {
    private final AdminWorkspaceService workspaceService;
    private final ClinicalJourneyAnalyticsService analyticsService;
    private final ProgressTrackingService progress;

    public AdminWorkspaceController(AdminWorkspaceService workspaceService,
        ClinicalJourneyAnalyticsService analyticsService, ProgressTrackingService progress) {
        this.workspaceService = workspaceService;
        this.analyticsService = analyticsService;
        this.progress = progress;
    }

    @GetMapping("/dashboard")
    public AdminDashboardResponse dashboard() {
        return workspaceService.dashboard();
    }

    @GetMapping("/practice-settings")
    public java.util.Map<String, Object> practiceSettings() {
        return workspaceService.practiceSettings();
    }

    @PutMapping("/practice-settings")
    public java.util.Map<String, Object> updatePracticeSettings(
        @Valid @RequestBody PracticeSettingsRequest request
    ) {
        return workspaceService.updatePracticeSettings(request);
    }

    @PostMapping("/customers/{customerId}/new-case")
    public java.util.Map<String, Object> startNewCaseEpisode(
        @PathVariable UUID customerId,
        @RequestParam(required = false) UUID healerId,
        @RequestParam(required = false) String primaryAilment,
        @RequestParam(defaultValue = "SIMPLE_PHYSICAL") String complexityTag,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.startNewCaseEpisode(
            customerId,
            healerId,
            primaryAilment,
            complexityTag,
            UUID.fromString(jwt.getSubject())
        );
    }

    @GetMapping("/cases")
    public java.util.Map<String, Object> cases(
        @RequestParam(required = false) String search,
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID healerId,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) UUID categoryId
    ) {
        return workspaceService.caseDashboard(search, customerId, healerId, status, categoryId);
    }

    @PostMapping("/cases")
    public java.util.Map<String, Object> createCase(
        @Valid @RequestBody CaseEpisodeCreateRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.createCaseEpisode(request, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/cases/{caseId}")
    public java.util.Map<String, Object> caseDetail(
        @PathVariable UUID caseId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.caseDetail(caseId, UUID.fromString(jwt.getSubject()));
    }

    @PutMapping("/cases/{caseId}")
    public java.util.Map<String, Object> updateCase(
        @PathVariable UUID caseId,
        @Valid @RequestBody CaseEpisodeUpdateRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.updateCaseEpisode(caseId, request, UUID.fromString(jwt.getSubject()));
    }

    @PatchMapping("/cases/{caseId}/healers")
    public java.util.Map<String, Object> assignCaseHealers(
        @PathVariable UUID caseId,
        @Valid @RequestBody CaseAssignmentRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.assignCaseHealers(caseId, request, UUID.fromString(jwt.getSubject()));
    }

    @DeleteMapping("/cases/{caseId}/healers/{assignmentId}")
    public java.util.Map<String, Object> removeCaseHealer(
        @PathVariable UUID caseId,
        @PathVariable UUID assignmentId,
        @Valid @RequestBody CaseAssignmentRemovalRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.removeCaseHealer(
            caseId, assignmentId, request, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/healer-assignments")
    public java.util.Map<String, Object> healerAssignments(
        @RequestParam(required = false) UUID healerId,
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID caseId,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) LocalDate assignedFrom,
        @RequestParam(required = false) LocalDate assignedTo
    ) {
        return workspaceService.healerAssignmentDashboard(
            healerId, customerId, caseId, status, assignedFrom, assignedTo);
    }

    @GetMapping("/healer-assignments/candidates")
    public java.util.List<java.util.Map<String, Object>> healerAssignmentCandidates(
        @RequestParam UUID caseId,
        @RequestParam LocalDate startDate
    ) {
        return workspaceService.healerAssignmentCandidates(caseId, startDate);
    }

    @PatchMapping("/case-assignments/{assignmentId}/status")
    public java.util.Map<String, Object> updateCaseAssignmentStatus(
        @PathVariable UUID assignmentId,
        @Valid @RequestBody CaseAssignmentStatusRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.updateCaseAssignmentStatus(
            assignmentId, request, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/cases/{caseId}/progress")
    public java.util.Map<String, Object> addCaseProgress(
        @PathVariable UUID caseId,
        @Valid @RequestBody CaseProgressNoteRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.addProgressNote(caseId, UUID.fromString(jwt.getSubject()), request);
    }

    @GetMapping("/cases/{caseId}/progress")
    public java.util.Map<String, Object> caseProgress(
        @PathVariable UUID caseId,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String metricCategory,
        @RequestParam(required = false) Integer sessionNumber,
        @RequestParam(required = false) String recordedBy,
        @RequestParam(required = false) Boolean customerFeedback,
        @RequestParam(required = false) Boolean practitionerObservations
    ) {
        return progress.adminProgress(caseId, from, to, metricCategory, sessionNumber,
            recordedBy, customerFeedback, practitionerObservations);
    }

    @PostMapping("/cases/{caseId}/progress/entries")
    public java.util.Map<String, Object> createProgressEntry(
        @PathVariable UUID caseId,
        @Valid @RequestBody ProgressEntryRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return progress.createEntry(caseId, UUID.fromString(jwt.getSubject()), request);
    }

    @PutMapping("/cases/{caseId}/progress/entries/{entryId}")
    public java.util.Map<String, Object> editProgressEntry(
        @PathVariable UUID caseId,
        @PathVariable UUID entryId,
        @Valid @RequestBody ProgressEntryRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return progress.editEntry(caseId, entryId, UUID.fromString(jwt.getSubject()), request);
    }

    @PostMapping("/cases/{caseId}/progress/entries/{entryId}/submit")
    public java.util.Map<String, Object> submitProgressEntry(
        @PathVariable UUID caseId,
        @PathVariable UUID entryId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return progress.submitEntry(caseId, entryId, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/cases/{caseId}/progress/entries/{entryId}/history")
    public java.util.List<java.util.Map<String, Object>> progressHistory(
        @PathVariable UUID caseId,
        @PathVariable UUID entryId
    ) {
        return progress.history(caseId, entryId);
    }

    @GetMapping(value = "/cases/{caseId}/progress/report",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> progressReport(@PathVariable UUID caseId,
        @RequestParam(defaultValue="EN") String language,@AuthenticationPrincipal Jwt jwt) {
        byte[] report = progress.adminReportPdf(caseId,UUID.fromString(jwt.getSubject()),language);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
            "attachment; filename=\"case-progress-" + caseId + ".pdf\"");
        return new ResponseEntity<>(report, headers, 200);
    }

    @GetMapping("/analytics")
    public AdminAnalyticsResponse analytics(
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to
    ) {
        LocalDate end = to == null ? LocalDate.now(IndiaTime.ZONE) : to;
        LocalDate start = from == null ? end.minusDays(30) : from;
        return workspaceService.analytics(start, end);
    }

    @GetMapping("/clinical-analytics")
    public java.util.Map<String,Object> clinicalAnalytics(@RequestParam(required=false) LocalDate from,
        @RequestParam(required=false) LocalDate to,@RequestParam(required=false) UUID customerId,
        @RequestParam(required=false) UUID caseId,@RequestParam(required=false) UUID healerId,
        @RequestParam(required=false) String status,@RequestParam(required=false) String sessionType,
        @RequestParam(required=false) String sessionStatus,@RequestParam(required=false) String search,
        @RequestParam(required=false) String sortBy,@RequestParam(required=false) String sortDirection,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return analyticsService.clinical(from,to,customerId,caseId,healerId,status,sessionType,
            sessionStatus,search,sortBy,sortDirection,page,size);
    }

    @GetMapping("/journey-analytics")
    public java.util.Map<String,Object> journeyAnalytics(@RequestParam(required=false) LocalDate from,
        @RequestParam(required=false) LocalDate to) {
        return analyticsService.journey(from,to);
    }

    @GetMapping(value="/journey-analytics/export",produces="text/csv")
    public ResponseEntity<byte[]> journeyAnalyticsExport(@RequestParam(required=false) LocalDate from,
        @RequestParam(required=false) LocalDate to) {
        String csv=analyticsService.journeyCsv(from,to);
        HttpHeaders headers=new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/csv;charset=UTF-8"));
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
            "attachment; filename=\"auralife-client-retention-" +
                (to==null?LocalDate.now(IndiaTime.ZONE):to) + ".csv\"");
        return new ResponseEntity<>(csv.getBytes(java.nio.charset.StandardCharsets.UTF_8),
            headers,200);
    }

    @GetMapping("/customers/{customerId}/journey")
    public java.util.List<java.util.Map<String,Object>> customerJourney(@PathVariable UUID customerId) {
        return analyticsService.customerTimeline(customerId);
    }

    @GetMapping("/healers")
    public java.util.List<AdminHealerResponse> activeHealers() {
        return workspaceService.activeHealers();
    }

    @GetMapping("/customers")
    public PageResponse<AdminCustomerResponse> customers(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size,
        @RequestParam(required = false) String search
    ) {
        return workspaceService.customers(page, size, search);
    }

    @GetMapping("/customers/{customerId}")
    public java.util.Map<String, Object> customerProfile(@PathVariable UUID customerId) {
        return workspaceService.customerProfile(customerId);
    }

    @PutMapping("/customers/{customerId}")
    public java.util.Map<String, Object> updateCustomerProfile(
        @PathVariable UUID customerId,
        @Valid @RequestBody CustomerProfileUpdateRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.updateCustomerProfile(customerId, UUID.fromString(jwt.getSubject()), request);
    }

    @PatchMapping("/cases/{caseId}/status")
    public java.util.Map<String, Object> updateCaseStatus(
        @PathVariable UUID caseId,
        @Valid @RequestBody CaseStatusUpdateRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.updateCaseStatus(
            caseId, request.status(), request.reason(), UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/cases/{caseId}/notes")
    public java.util.Map<String, Object> addCaseNote(
        @PathVariable UUID caseId,
        @Valid @RequestBody CaseNoteRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.addCaseNote(caseId, UUID.fromString(jwt.getSubject()), request);
    }

    @PostMapping("/customers/{customerId}/documents")
    public java.util.Map<String, Object> uploadCustomerDocument(
        @PathVariable UUID customerId,
        @RequestParam(required = false) UUID caseEpisodeId,
        @RequestParam(required = false) UUID therapySessionId,
        @RequestParam(required = false) UUID previousDocumentId,
        @RequestParam String title,
        @RequestParam String category,
        @RequestParam(required = false) String description,
        @RequestParam(required = false) String documentDate,
        @RequestParam(defaultValue = "false") boolean sharedWithCustomer,
        @RequestPart("file") MultipartFile file,
        @AuthenticationPrincipal Jwt jwt
    ) {
        UUID documentId = workspaceService.uploadCaseDocument(
            customerId, caseEpisodeId, therapySessionId, previousDocumentId,
            UUID.fromString(jwt.getSubject()), file, title, category, description, documentDate, sharedWithCustomer);
        return java.util.Map.of("id", documentId);
    }

    @PostMapping("/customers/{customerId}/sessions")
    public java.util.Map<String, Object> createCustomerSession(
        @PathVariable UUID customerId,
        @Valid @RequestBody CustomerSessionCreateRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.createCustomerSession(
            customerId, request, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/documents/{documentId}")
    public ResponseEntity<byte[]> downloadDocument(
        @PathVariable UUID documentId,
        @RequestParam(defaultValue = "false") boolean preview,
        @AuthenticationPrincipal Jwt jwt
    ) {
        java.util.Map<String, Object> document = workspaceService.caseDocument(documentId, UUID.fromString(jwt.getSubject()));
        String disposition = preview && (document.get("contentType").equals("application/pdf")
            || document.get("contentType").toString().startsWith("image/")) ? "inline" : "attachment";
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition + "; filename=\""
                + document.get("fileName").toString().replace("\"", "") + "\"")
            .header("X-Content-Type-Options", "nosniff")
            .contentType(MediaType.parseMediaType(document.get("contentType").toString()))
            .body((byte[]) document.get("fileData"));
    }

    @DeleteMapping("/documents/{documentId}")
    public void archiveDocument(@PathVariable UUID documentId, @AuthenticationPrincipal Jwt jwt) {
        workspaceService.archiveCaseDocument(documentId, UUID.fromString(jwt.getSubject()));
    }

    @PatchMapping("/documents/{documentId}")
    public void updateDocument(
        @PathVariable UUID documentId,
        @RequestBody java.util.Map<String, Object> request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        workspaceService.updateCaseDocument(documentId, request, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/sessions")
    public PageResponse<AdminSessionResponse> sessions(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return workspaceService.sessions(page, size);
    }

    @PatchMapping("/sessions/{sessionId}/status")
    public AdminSessionResponse updateSessionStatus(
        @PathVariable UUID sessionId,
        @Valid @RequestBody SessionStatusUpdateRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.updateSessionStatus(sessionId, request, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/contact-messages")
    public PageResponse<AdminContactMessageResponse> contactMessages(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return workspaceService.contactMessages(page, size);
    }

    @PatchMapping("/contact-messages/{messageId}/status")
    public AdminContactMessageResponse updateContactMessageStatus(
        @PathVariable UUID messageId,
        @Valid @RequestBody ContactMessageStatusUpdateRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.updateContactMessageStatus(messageId, request, UUID.fromString(jwt.getSubject()));
    }
}
