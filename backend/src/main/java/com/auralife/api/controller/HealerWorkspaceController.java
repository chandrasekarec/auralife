package com.auralife.api.controller;

import com.auralife.api.service.HealerWorkspaceService;
import com.auralife.api.time.IndiaTime;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/healer")
public class HealerWorkspaceController {
    private final HealerWorkspaceService healerWorkspaceService;

    public HealerWorkspaceController(HealerWorkspaceService healerWorkspaceService) {
        this.healerWorkspaceService = healerWorkspaceService;
    }

    @GetMapping("/schedule")
    public Map<String, Object> schedule(
        @RequestParam(required = false) LocalDate date,
        @AuthenticationPrincipal Jwt jwt
    ) {
        LocalDate scheduleDate = date == null ? LocalDate.now(IndiaTime.ZONE) : date;
        return healerWorkspaceService.schedule(
            UUID.fromString(jwt.getSubject()),
            scheduleDate
        );
    }
}
