package com.auralife.api.controller;

import com.auralife.api.dto.TranslationDashboardResponse;
import com.auralife.api.dto.TranslationGlossaryResponse;
import com.auralife.api.dto.TranslationLanguageResponse;
import com.auralife.api.dto.TranslationLanguageUpsertRequest;
import com.auralife.api.dto.TranslationResourceResponse;
import com.auralife.api.dto.TranslationResourceUpsertRequest;
import com.auralife.api.dto.TranslationReviewRequest;
import com.auralife.api.service.TranslationVerificationService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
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
public class TranslationVerificationController {
    private final TranslationVerificationService service;

    public TranslationVerificationController(TranslationVerificationService service) {
        this.service = service;
    }

    @GetMapping("/admin/translations")
    @PreAuthorize("hasRole('ADMIN')")
    public List<TranslationResourceResponse> adminList(
        @RequestParam(required = false) String module,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String locale,
        @RequestParam(required = false) String search
    ) {
        return service.list(module, status, locale, search);
    }

    @GetMapping("/admin/translations/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    public TranslationDashboardResponse dashboard() {
        return service.dashboard();
    }

    @GetMapping("/admin/translations/glossary")
    @PreAuthorize("hasRole('ADMIN')")
    public List<TranslationGlossaryResponse> glossary() {
        return service.glossary();
    }

    @GetMapping("/admin/translations/languages")
    @PreAuthorize("hasRole('ADMIN')")
    public List<TranslationLanguageResponse> languages() {
        return service.languages();
    }

    @PutMapping("/admin/translations/languages")
    @PreAuthorize("hasRole('ADMIN')")
    public TranslationLanguageResponse updateLanguage(
        @Valid @RequestBody TranslationLanguageUpsertRequest request
    ) {
        return service.updateLanguage(request);
    }

    @PutMapping("/admin/translations")
    @PreAuthorize("hasRole('ADMIN')")
    public TranslationResourceResponse upsert(
        @Valid @RequestBody TranslationResourceUpsertRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.upsert(request, actorId(jwt), reviewerName(jwt));
    }

    @PostMapping("/admin/translations/{key}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public TranslationResourceResponse approve(
        @PathVariable String key,
        @RequestBody(required = false) Map<String, String> body,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.approve(key, actorId(jwt), reviewerName(jwt),
            body == null ? null : body.get("comment"));
    }

    @PostMapping("/admin/translations/{key}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public TranslationResourceResponse reject(
        @PathVariable String key,
        @RequestBody(required = false) Map<String, String> body,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.reject(key, actorId(jwt), reviewerName(jwt),
            body == null ? null : body.get("comment"));
    }

    @PostMapping("/lead/translations/{key}/review")
    @PreAuthorize("hasRole('LEAD_PRACTITIONER')")
    public TranslationResourceResponse leadReview(
        @PathVariable String key,
        @Valid @RequestBody TranslationReviewRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.review(key, request, actorId(jwt), reviewerName(jwt));
    }

    @PostMapping("/healer/translations/{key}/suggest")
    @PreAuthorize("hasRole('HEALER')")
    public TranslationResourceResponse healerSuggest(
        @PathVariable String key,
        @Valid @RequestBody TranslationReviewRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return service.suggestCorrection(key, request, actorId(jwt), reviewerName(jwt));
    }

    @GetMapping("/public/translations")
    public Map<String, String> publicTranslations(
        @RequestParam(defaultValue = "en") String locale
    ) {
        return service.publicTranslations(locale);
    }

    private UUID actorId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private String reviewerName(Jwt jwt) {
        String email = jwt.getClaimAsString("email");
        return email == null || email.isBlank() ? jwt.getSubject() : email;
    }
}
