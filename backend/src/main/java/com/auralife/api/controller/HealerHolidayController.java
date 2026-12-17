package com.auralife.api.controller;

import com.auralife.api.dto.HolidayResponse;
import com.auralife.api.dto.HolidayUpsertRequest;
import com.auralife.api.service.HolidayManagementService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/healer")
public class HealerHolidayController {
    private final HolidayManagementService holidays;

    public HealerHolidayController(HolidayManagementService holidays) {
        this.holidays = holidays;
    }

    @GetMapping("/holidays")
    public List<HolidayResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return holidays.healerRecords(UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/leave-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public HolidayResponse requestLeave(
        @Valid @RequestBody HolidayUpsertRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return holidays.requestHealerLeave(request, UUID.fromString(jwt.getSubject()));
    }
}
