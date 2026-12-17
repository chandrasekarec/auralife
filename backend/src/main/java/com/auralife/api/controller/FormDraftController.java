package com.auralife.api.controller;

import com.auralife.api.dto.DraftResponse;
import com.auralife.api.dto.DraftSaveRequest;
import com.auralife.api.dto.DraftView;
import com.auralife.api.service.FormDraftService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PutMapping;

@RestController
@RequestMapping("/api/v1/drafts")
public class FormDraftController {
    private final FormDraftService drafts;

    public FormDraftController(FormDraftService drafts) {
        this.drafts = drafts;
    }

    @GetMapping
    public DraftResponse get(
        @RequestParam @NotBlank @Size(max = 100)
            @Pattern(regexp = "^[a-z0-9][a-z0-9._-]{0,99}$") String formKey,
        @RequestParam(required = false) UUID entityId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return new DraftResponse(drafts.get(
            userId(jwt), roles(jwt), formKey, entityId).orElse(null));
    }

    @PutMapping
    public DraftView save(
        @Valid @RequestBody DraftSaveRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return drafts.save(userId(jwt), roles(jwt), request);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void discard(
        @RequestParam @NotBlank @Size(max = 100)
            @Pattern(regexp = "^[a-z0-9][a-z0-9._-]{0,99}$") String formKey,
        @RequestParam(required = false) UUID entityId,
        @RequestParam @Min(1) int version,
        @AuthenticationPrincipal Jwt jwt
    ) {
        drafts.discard(userId(jwt), roles(jwt), formKey, entityId, version);
    }

    private UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private List<String> roles(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        return roles == null ? List.of() : roles;
    }
}
