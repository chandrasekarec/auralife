package com.auralife.api.controller;

import com.auralife.api.dto.PricingAuthorizationRequest;
import com.auralife.api.dto.PricingAuthorizationResponse;
import com.auralife.api.dto.PricingChangeRequest;
import com.auralife.api.dto.PricingConfigurationRequest;
import com.auralife.api.dto.PricingConfigurationResponse;
import com.auralife.api.dto.PricingHistoryResponse;
import com.auralife.api.service.PricingService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class PricingController {
    private final PricingService pricingService;

    public PricingController(PricingService pricingService) {
        this.pricingService = pricingService;
    }

    @GetMapping("/admin/pricing")
    @PreAuthorize("hasRole('ADMIN')")
    public List<PricingConfigurationResponse> adminConfigurations(
        @AuthenticationPrincipal Jwt jwt
    ) {
        return pricingService.list(actorId(jwt));
    }

    @PostMapping("/admin/pricing")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public PricingConfigurationResponse createAdmin(
        @Valid @RequestBody PricingConfigurationRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return pricingService.create(request, actorId(jwt));
    }

    @PutMapping("/admin/pricing/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public PricingConfigurationResponse updateAdmin(
        @PathVariable UUID id,
        @Valid @RequestBody PricingConfigurationRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return pricingService.update(id, request, actorId(jwt));
    }

    @DeleteMapping("/admin/pricing/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deactivateAdmin(
        @PathVariable UUID id,
        @Valid @RequestBody PricingChangeRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        pricingService.deactivate(id, request, actorId(jwt));
    }

    @GetMapping("/admin/pricing/history")
    @PreAuthorize("hasRole('ADMIN')")
    public List<PricingHistoryResponse> adminHistory(@AuthenticationPrincipal Jwt jwt) {
        return pricingService.history(actorId(jwt));
    }

    @GetMapping("/admin/pricing/authorizations")
    @PreAuthorize("hasRole('ADMIN')")
    public List<PricingAuthorizationResponse> authorizations(
        @AuthenticationPrincipal Jwt jwt
    ) {
        return pricingService.authorizations(actorId(jwt));
    }

    @PostMapping("/admin/pricing/authorizations")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public PricingAuthorizationResponse authorizeLead(
        @Valid @RequestBody PricingAuthorizationRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return pricingService.authorizeLead(request, actorId(jwt));
    }

    @DeleteMapping("/admin/pricing/authorizations/{leadUserId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void revokeLead(
        @PathVariable UUID leadUserId,
        @Valid @RequestBody PricingChangeRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        pricingService.revokeLead(leadUserId, request, actorId(jwt));
    }

    @GetMapping("/lead/pricing")
    @PreAuthorize("hasRole('LEAD_PRACTITIONER')")
    public List<PricingConfigurationResponse> leadConfigurations(
        @AuthenticationPrincipal Jwt jwt
    ) {
        return pricingService.list(actorId(jwt));
    }

    @PostMapping("/lead/pricing")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('LEAD_PRACTITIONER')")
    public PricingConfigurationResponse createLead(
        @Valid @RequestBody PricingConfigurationRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return pricingService.create(request, actorId(jwt));
    }

    @PutMapping("/lead/pricing/{id}")
    @PreAuthorize("hasRole('LEAD_PRACTITIONER')")
    public PricingConfigurationResponse updateLead(
        @PathVariable UUID id,
        @Valid @RequestBody PricingConfigurationRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return pricingService.update(id, request, actorId(jwt));
    }

    @DeleteMapping("/lead/pricing/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('LEAD_PRACTITIONER')")
    public void deactivateLead(
        @PathVariable UUID id,
        @Valid @RequestBody PricingChangeRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        pricingService.deactivate(id, request, actorId(jwt));
    }

    private UUID actorId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
