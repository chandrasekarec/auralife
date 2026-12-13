package com.auralife.api.controller;

import com.auralife.api.service.HealerWorkspaceService;
import com.auralife.api.dto.CaseProgressNoteRequest;
import com.auralife.api.time.IndiaTime;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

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

    @GetMapping("/cases")
    public java.util.List<Map<String, Object>> assignedCases(
        @AuthenticationPrincipal Jwt jwt
    ) {
        return healerWorkspaceService.assignedCases(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/customers/{customerId}/case-summary")
    public Map<String, Object> customerCaseSummary(
        @PathVariable UUID customerId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return healerWorkspaceService.customerCaseSummary(
            UUID.fromString(jwt.getSubject()), customerId);
    }

    @PostMapping("/cases/{caseId}/progress")
    public Map<String, Object> addAssignedCaseProgress(
        @PathVariable UUID caseId,
        @Valid @RequestBody CaseProgressNoteRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return healerWorkspaceService.addAssignedCaseProgress(
            UUID.fromString(jwt.getSubject()), caseId, request);
    }
}
