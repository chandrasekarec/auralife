package com.auralife.api.controller;

import com.auralife.api.dto.AdminChakraResponse;
import com.auralife.api.dto.AdminConditionResponse;
import com.auralife.api.dto.AdminFaqResponse;
import com.auralife.api.dto.AdminTestimonialResponse;
import com.auralife.api.dto.ChakraUpsertRequest;
import com.auralife.api.dto.ConditionUpsertRequest;
import com.auralife.api.dto.FaqUpsertRequest;
import com.auralife.api.dto.SiteContentUpsertRequest;
import com.auralife.api.dto.TestimonialModerationRequest;
import com.auralife.api.service.AdminContentService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminContentController {
    private final AdminContentService contentService;

    public AdminContentController(AdminContentService contentService) {
        this.contentService = contentService;
    }

    @GetMapping("/conditions")
    public List<AdminConditionResponse> conditions() {
        return contentService.conditions();
    }

    @PostMapping("/conditions")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminConditionResponse createCondition(
        @Valid @RequestBody ConditionUpsertRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return contentService.createCondition(request, actorId(jwt));
    }

    @PutMapping("/conditions/{id}")
    public AdminConditionResponse updateCondition(
        @PathVariable UUID id,
        @Valid @RequestBody ConditionUpsertRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return contentService.updateCondition(id, request, actorId(jwt));
    }

    @DeleteMapping("/conditions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivateCondition(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        contentService.deactivateCondition(id, actorId(jwt));
    }

    @GetMapping("/chakras")
    public List<AdminChakraResponse> chakras() {
        return contentService.chakras();
    }

    @PostMapping("/chakras")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminChakraResponse createChakra(
        @Valid @RequestBody ChakraUpsertRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return contentService.createChakra(request, actorId(jwt));
    }

    @PutMapping("/chakras/{id}")
    public AdminChakraResponse updateChakra(
        @PathVariable UUID id,
        @Valid @RequestBody ChakraUpsertRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return contentService.updateChakra(id, request, actorId(jwt));
    }

    @DeleteMapping("/chakras/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivateChakra(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        contentService.deactivateChakra(id, actorId(jwt));
    }

    @GetMapping("/faqs")
    public List<AdminFaqResponse> faqs() {
        return contentService.faqs();
    }

    @PostMapping("/faqs")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminFaqResponse createFaq(
        @Valid @RequestBody FaqUpsertRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return contentService.createFaq(request, actorId(jwt));
    }

    @PutMapping("/faqs/{id}")
    public AdminFaqResponse updateFaq(
        @PathVariable UUID id,
        @Valid @RequestBody FaqUpsertRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return contentService.updateFaq(id, request, actorId(jwt));
    }

    @DeleteMapping("/faqs/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivateFaq(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        contentService.deactivateFaq(id, actorId(jwt));
    }

    @GetMapping("/testimonials")
    public List<AdminTestimonialResponse> testimonials() {
        return contentService.testimonials();
    }

    @PatchMapping("/testimonials/{id}")
    public AdminTestimonialResponse moderateTestimonial(
        @PathVariable UUID id,
        @Valid @RequestBody TestimonialModerationRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return contentService.moderateTestimonial(id, request, actorId(jwt));
    }

    @PutMapping("/site-content")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveSiteContent(
        @Valid @RequestBody SiteContentUpsertRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        contentService.saveSiteContent(request, actorId(jwt));
    }

    private UUID actorId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
