package com.auralife.api.controller;

import com.auralife.api.dto.ClinicalDocumentationRequest;
import com.auralife.api.service.ClinicalDocumentationService;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/healer/clinical")
public class ClinicalDocumentationController {
    private final ClinicalDocumentationService service;

    public ClinicalDocumentationController(ClinicalDocumentationService service) {
        this.service = service;
    }

    @GetMapping("/cases/{caseId}")
    public Map<String, Object> detail(@PathVariable UUID caseId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.healerCase(UUID.fromString(jwt.getSubject()), caseId);
    }

    @PutMapping("/cases/{caseId}/assessment")
    public Map<String, Object> assessment(@PathVariable UUID caseId,
        @Valid @RequestBody ClinicalDocumentationRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.saveAssessment(UUID.fromString(jwt.getSubject()), caseId, request);
    }

    @PutMapping("/cases/{caseId}/sessions/{sessionId}")
    public Map<String, Object> session(@PathVariable UUID caseId,
        @PathVariable UUID sessionId,
        @Valid @RequestBody ClinicalDocumentationRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.saveSession(UUID.fromString(jwt.getSubject()), caseId, sessionId, request);
    }

    @PutMapping("/cases/{caseId}/progress")
    public Map<String, Object> progress(@PathVariable UUID caseId,
        @Valid @RequestBody ClinicalDocumentationRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.saveProgress(UUID.fromString(jwt.getSubject()), caseId, request);
    }

    @PostMapping(value = "/cases/{caseId}/transcribe",
        consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> transcribe(@PathVariable UUID caseId,
        @RequestParam(required = false) UUID therapySessionId,
        @RequestParam(defaultValue = "EN") String language,
        @RequestParam(defaultValue = "false") boolean consentAccepted,
        @RequestPart("audio") MultipartFile audio,
        @AuthenticationPrincipal Jwt jwt) {
        return service.transcribe(UUID.fromString(jwt.getSubject()), caseId,
            therapySessionId, language, consentAccepted, audio);
    }

    @PostMapping(value = "/cases/{caseId}/documents",
        consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> uploadDocument(@PathVariable UUID caseId,
        @RequestParam(required = false) UUID therapySessionId,
        @RequestParam String title,
        @RequestParam String category,
        @RequestParam(required = false) String description,
        @RequestParam(required = false) String documentDate,
        @RequestParam(defaultValue = "false") boolean sharedWithCustomer,
        @RequestPart("file") MultipartFile file,
        @AuthenticationPrincipal Jwt jwt) {
        UUID id = service.uploadDocument(UUID.fromString(jwt.getSubject()), caseId,
            therapySessionId, file, title, category, description, documentDate,
            sharedWithCustomer);
        return Map.of("id", id);
    }

    @GetMapping("/documents/{documentId}")
    public ResponseEntity<byte[]> document(@PathVariable UUID documentId,
        @AuthenticationPrincipal Jwt jwt) {
        Map<String, Object> file = service.document(UUID.fromString(jwt.getSubject()), documentId);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"" + file.get("fileName").toString().replace("\"", "") + "\"")
            .header("X-Content-Type-Options", "nosniff")
            .contentType(MediaType.parseMediaType(file.get("contentType").toString()))
            .body((byte[]) file.get("fileData"));
    }

    @GetMapping(value = "/cases/{caseId}/reports/{reportType}",
        produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> report(@PathVariable UUID caseId,
        @PathVariable String reportType,
        @RequestParam(required = false) UUID sessionId,
        @AuthenticationPrincipal Jwt jwt) {
        byte[] pdf = service.reportPdf(UUID.fromString(jwt.getSubject()), caseId,
            reportType, sessionId);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"auralife-" + reportType.toLowerCase() + "-"
                    + caseId + ".pdf\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdf);
    }
}
