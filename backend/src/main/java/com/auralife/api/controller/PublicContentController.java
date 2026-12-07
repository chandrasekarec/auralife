package com.auralife.api.controller;

import com.auralife.api.dto.ContactMessageRequest;
import com.auralife.api.dto.ContactMessageResponse;
import com.auralife.api.dto.PublicChakraResponse;
import com.auralife.api.dto.PublicConditionResponse;
import com.auralife.api.dto.PublicFaqResponse;
import com.auralife.api.dto.PublicHealerResponse;
import com.auralife.api.dto.PublicSiteContentResponse;
import com.auralife.api.dto.PublicTestimonialResponse;
import com.auralife.api.dto.TestimonialRequest;
import com.auralife.api.service.PublicContentService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class PublicContentController {
    private final PublicContentService contentService;

    public PublicContentController(PublicContentService contentService) {
        this.contentService = contentService;
    }

    @GetMapping("/public/conditions")
    public List<PublicConditionResponse> conditions(@RequestParam(defaultValue = "en") String locale) {
        return contentService.conditions(locale);
    }

    @GetMapping("/public/chakras")
    public List<PublicChakraResponse> chakras(@RequestParam(defaultValue = "en") String locale) {
        return contentService.chakras(locale);
    }

    @GetMapping("/public/faqs")
    public List<PublicFaqResponse> faqs(
        @RequestParam(defaultValue = "home") String page,
        @RequestParam(defaultValue = "en") String locale
    ) {
        return contentService.faqs(page, locale);
    }

    @GetMapping("/public/testimonials")
    public List<PublicTestimonialResponse> testimonials(@RequestParam(defaultValue = "en") String locale) {
        return contentService.testimonials(locale);
    }

    @GetMapping("/public/healer")
    public List<PublicHealerResponse> healers() {
        return contentService.healers();
    }

    @GetMapping("/public/content")
    public List<PublicSiteContentResponse> siteContent(@RequestParam(defaultValue = "en") String locale) {
        return contentService.siteContent(locale);
    }

    @PostMapping("/testimonials")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, UUID> submitTestimonial(@Valid @RequestBody TestimonialRequest request) {
        return Map.of("id", contentService.submitTestimonial(request));
    }

    @PostMapping("/contact")
    @ResponseStatus(HttpStatus.CREATED)
    public ContactMessageResponse createContactMessage(@Valid @RequestBody ContactMessageRequest request) {
        return contentService.createContactMessage(request);
    }
}
