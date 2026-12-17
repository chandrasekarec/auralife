package com.auralife.api.controller;

import com.auralife.api.dto.CustomerNoteCategoryRequest;
import com.auralife.api.dto.CustomerNoteUpsertRequest;
import com.auralife.api.service.CustomerNoteService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CustomerNotesController {
    private final CustomerNoteService notes;

    public CustomerNotesController(CustomerNoteService notes) {
        this.notes = notes;
    }

    @GetMapping("/admin/customers/{customerId}/notes")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> adminNotes(
        @PathVariable UUID customerId,
        @RequestParam(required = false) String search,
        @RequestParam(required = false) String scope,
        @RequestParam(required = false) UUID categoryId,
        @RequestParam(required = false) UUID caseId,
        @RequestParam(required = false) UUID sessionId,
        @RequestParam(required = false) UUID creatorId,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String visibility,
        @RequestParam(defaultValue = "false") boolean includeArchived
    ) {
        return notes.adminNotes(customerId, search, scope, categoryId, caseId,
            sessionId, creatorId, from, to, visibility, includeArchived);
    }

    @PostMapping("/admin/customers/{customerId}/notes")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> createAdminNote(
        @PathVariable UUID customerId,
        @Valid @RequestBody CustomerNoteUpsertRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return notes.createAdminNote(customerId, userId(jwt), request);
    }

    @PutMapping("/admin/customers/{customerId}/notes/{noteId}")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> updateNote(
        @PathVariable UUID customerId,
        @PathVariable UUID noteId,
        @Valid @RequestBody CustomerNoteUpsertRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return notes.updateNote(customerId, noteId, userId(jwt), request);
    }

    @PostMapping("/admin/customers/{customerId}/notes/{noteId}/archive")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void archiveNote(
        @PathVariable UUID customerId,
        @PathVariable UUID noteId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        notes.archiveNote(customerId, noteId, userId(jwt));
    }

    @GetMapping("/admin/customers/{customerId}/notes/{noteId}/history")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Map<String, Object>> noteHistory(
        @PathVariable UUID customerId,
        @PathVariable UUID noteId
    ) {
        return notes.history(customerId, noteId);
    }

    @GetMapping("/admin/note-categories")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Map<String, Object>> categories(
        @RequestParam(defaultValue = "false") boolean includeInactive
    ) {
        return notes.categories(includeInactive);
    }

    @PostMapping("/admin/note-categories")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> createCategory(
        @Valid @RequestBody CustomerNoteCategoryRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return notes.createCategory(request, userId(jwt));
    }

    @PatchMapping("/admin/note-categories/{categoryId}")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> updateCategory(
        @PathVariable UUID categoryId,
        @Valid @RequestBody CustomerNoteCategoryRequest request
    ) {
        return notes.updateCategory(categoryId, request);
    }

    @GetMapping("/healer/customers/{customerId}/notes")
    @PreAuthorize("hasRole('HEALER')")
    public List<Map<String, Object>> healerNotes(
        @PathVariable UUID customerId,
        @RequestParam(required = false) String search,
        @RequestParam(required = false) String scope,
        @RequestParam(required = false) UUID categoryId,
        @RequestParam(required = false) UUID caseId,
        @RequestParam(required = false) UUID sessionId,
        @RequestParam(required = false) UUID creatorId,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String visibility,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return notes.healerNotes(customerId, userId(jwt), search, scope, categoryId,
            caseId, sessionId, creatorId, from, to, visibility);
    }

    @PostMapping("/healer/customers/{customerId}/notes")
    @PreAuthorize("hasRole('HEALER')")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> createHealerNote(
        @PathVariable UUID customerId,
        @Valid @RequestBody CustomerNoteUpsertRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return notes.createHealerNote(customerId, userId(jwt), request);
    }

    @GetMapping("/customer/portal/notes")
    @PreAuthorize("hasRole('CUSTOMER')")
    public List<Map<String, Object>> customerSharedNotes(@AuthenticationPrincipal Jwt jwt) {
        return notes.customerSharedNotes(userId(jwt));
    }

    private UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
