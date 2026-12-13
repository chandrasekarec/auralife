package com.auralife.api.controller;

import com.auralife.api.dto.AdminContactMessageResponse;
import com.auralife.api.dto.AdminAnalyticsResponse;
import com.auralife.api.dto.PracticeSettingsRequest;
import com.auralife.api.dto.AdminCustomerResponse;
import com.auralife.api.dto.CustomerProfileUpdateRequest;
import com.auralife.api.dto.CaseNoteRequest;
import com.auralife.api.dto.CaseStatusUpdateRequest;
import com.auralife.api.dto.CaseEpisodeCreateRequest;
import com.auralife.api.dto.CaseEpisodeUpdateRequest;
import com.auralife.api.dto.CaseAssignmentRequest;
import com.auralife.api.dto.CaseProgressNoteRequest;
import com.auralife.api.dto.AdminDashboardResponse;
import com.auralife.api.dto.AdminHealerResponse;
import com.auralife.api.dto.AdminSessionResponse;
import com.auralife.api.dto.ContactMessageStatusUpdateRequest;
import com.auralife.api.dto.PageResponse;
import com.auralife.api.dto.SessionStatusUpdateRequest;
import com.auralife.api.service.AdminWorkspaceService;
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

    public AdminWorkspaceController(AdminWorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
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

    @PostMapping("/holidays")
    public void blockHoliday(
        @RequestParam LocalDate date,
        @RequestParam(defaultValue = "Clinic holiday") String reason
    ) {
        workspaceService.blockHoliday(date, reason);
    }

    @DeleteMapping("/holidays")
    public void unblockHoliday(@RequestParam LocalDate date) {
        workspaceService.unblockHoliday(date);
    }

    @PostMapping("/customers/{customerId}/new-case")
    public java.util.Map<String, Object> startNewCaseEpisode(
        @PathVariable UUID customerId,
        @RequestParam(required = false) UUID healerId,
        @RequestParam(required = false) String primaryAilment,
        @RequestParam(defaultValue = "SIMPLE_PHYSICAL") String complexityTag
    ) {
        return workspaceService.startNewCaseEpisode(
            customerId,
            healerId,
            primaryAilment,
            complexityTag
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

    @PostMapping("/cases/{caseId}/progress")
    public java.util.Map<String, Object> addCaseProgress(
        @PathVariable UUID caseId,
        @Valid @RequestBody CaseProgressNoteRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return workspaceService.addProgressNote(caseId, UUID.fromString(jwt.getSubject()), request);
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
        @RequestPart("file") MultipartFile file,
        @AuthenticationPrincipal Jwt jwt
    ) {
        UUID documentId = workspaceService.uploadCaseDocument(
            customerId, caseEpisodeId, UUID.fromString(jwt.getSubject()), file);
        return java.util.Map.of("id", documentId);
    }

    @GetMapping("/documents/{documentId}")
    public ResponseEntity<byte[]> downloadDocument(@PathVariable UUID documentId) {
        java.util.Map<String, Object> document = workspaceService.caseDocument(documentId);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"" + document.get("fileName").toString().replace("\"", "") + "\"")
            .contentType(MediaType.parseMediaType(document.get("contentType").toString()))
            .body((byte[]) document.get("fileData"));
    }

    @DeleteMapping("/documents/{documentId}")
    public void deleteDocument(@PathVariable UUID documentId) {
        workspaceService.deleteCaseDocument(documentId);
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
