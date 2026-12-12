package com.auralife.api.controller;

import com.auralife.api.dto.HealingCampSettingsRequest;
import com.auralife.api.dto.HealingCampSettingsResponse;
import com.auralife.api.service.HealingCampService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/healing-camp")
public class AdminHealingCampController {
    private final HealingCampService healingCampService;

    public AdminHealingCampController(HealingCampService healingCampService) {
        this.healingCampService = healingCampService;
    }

    @GetMapping
    public HealingCampSettingsResponse settings() {
        return healingCampService.adminSettings();
    }

    @PutMapping
    public HealingCampSettingsResponse update(
        @Valid @RequestBody HealingCampSettingsRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return healingCampService.updateSettings(request, UUID.fromString(jwt.getSubject()));
    }
}
