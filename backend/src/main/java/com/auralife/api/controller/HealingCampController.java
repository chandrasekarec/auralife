package com.auralife.api.controller;

import com.auralife.api.dto.HealingCampSettingsResponse;
import com.auralife.api.service.HealingCampService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/healing-camp")
public class HealingCampController {
    private final HealingCampService healingCampService;

    public HealingCampController(HealingCampService healingCampService) {
        this.healingCampService = healingCampService;
    }

    @GetMapping
    public HealingCampSettingsResponse settings() {
        return healingCampService.publicSettings();
    }
}
