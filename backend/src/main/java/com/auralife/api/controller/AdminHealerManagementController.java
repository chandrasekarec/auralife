package com.auralife.api.controller;

import com.auralife.api.dto.HealerManagementRequest;
import com.auralife.api.dto.HealerPasswordResetRequest;
import com.auralife.api.dto.HealerStatusRequest;
import com.auralife.api.service.HealerManagementService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.RequestPart;

@RestController
@RequestMapping("/api/v1/admin/healer-management")
public class AdminHealerManagementController {
    private final HealerManagementService service;

    public AdminHealerManagementController(HealerManagementService service) {
        this.service = service;
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard() {
        return service.dashboard();
    }

    @GetMapping
    public Map<String, Object> directory(
        @RequestParam(required = false) String search,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String sessionFormat,
        @RequestParam(required = false) String language,
        @RequestParam(required = false) Integer minExperience,
        @RequestParam(required = false) String qualification,
        @RequestParam(required = false) Boolean available,
        @RequestParam(required = false) Integer minAssignedCases
    ) {
        return service.directory(search, status, sessionFormat, language, minExperience,
            qualification, available, minAssignedCases);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(
        @Valid @RequestBody HealerManagementRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.create(request, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/{healerId}")
    public Map<String, Object> profile(@PathVariable UUID healerId) {
        return service.profile(healerId);
    }

    @PutMapping("/{healerId}")
    public Map<String, Object> update(
        @PathVariable UUID healerId,
        @Valid @RequestBody HealerManagementRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.update(healerId, request, UUID.fromString(jwt.getSubject()));
    }

    @PatchMapping("/{healerId}/status")
    public Map<String, Object> updateStatus(
        @PathVariable UUID healerId,
        @Valid @RequestBody HealerStatusRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.updateStatus(healerId, request.active(),
            UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/{healerId}/password-reset")
    public Map<String, Object> resetPassword(
        @PathVariable UUID healerId,
        @Valid @RequestBody HealerPasswordResetRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.resetPassword(healerId, request.password(),
            UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/{healerId}/documents")
    public java.util.List<Map<String, Object>> documents(@PathVariable UUID healerId) {
        return service.documents(healerId);
    }

    @PostMapping("/{healerId}/documents")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> uploadDocument(
        @PathVariable UUID healerId,
        @RequestPart("file") MultipartFile file,
        @RequestPart("documentName") String documentName,
        @RequestPart("category") String category,
        @RequestPart(value = "expiresOn", required = false) LocalDate expiresOn,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.uploadDocument(healerId, file, documentName, category, expiresOn,
            UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/{healerId}/documents/{documentId}")
    public org.springframework.http.ResponseEntity<byte[]> downloadDocument(
        @PathVariable UUID healerId, @PathVariable UUID documentId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        Map<String, Object> document = service.documentFile(healerId, documentId,
            UUID.fromString(jwt.getSubject()));
        return org.springframework.http.ResponseEntity.ok()
            .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"" + document.get("fileName") + "\"")
            .header("X-Content-Type-Options", "nosniff")
            .contentType(org.springframework.http.MediaType.APPLICATION_OCTET_STREAM)
            .body((byte[]) document.get("fileData"));
    }

    @PatchMapping("/{healerId}/documents/{documentId}/verification")
    public Map<String, Object> verifyDocument(
        @PathVariable UUID healerId,
        @PathVariable UUID documentId,
        @RequestBody Map<String, String> request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.verifyDocument(healerId, documentId, request.get("status"),
            UUID.fromString(jwt.getSubject()));
    }
}
