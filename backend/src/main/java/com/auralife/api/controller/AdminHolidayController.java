package com.auralife.api.controller;

import com.auralife.api.dto.HolidayCancellationRequest;
import com.auralife.api.dto.HolidayDashboardResponse;
import com.auralife.api.dto.HolidayDecisionRequest;
import com.auralife.api.dto.HolidayConflictResponse;
import com.auralife.api.dto.HolidayResponse;
import com.auralife.api.dto.HolidayUpsertRequest;
import com.auralife.api.service.HolidayManagementService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/holidays")
public class AdminHolidayController {
    private final HolidayManagementService holidays;

    public AdminHolidayController(HolidayManagementService holidays) {
        this.holidays = holidays;
    }

    @GetMapping("/summary")
    public HolidayDashboardResponse summary() {
        return holidays.dashboard();
    }

    @GetMapping
    public List<HolidayResponse> list(
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String type,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) UUID healerId,
        @RequestParam(required = false) String search
    ) {
        return holidays.list(from, to, type, status, healerId, search);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public HolidayResponse create(
        @Valid @RequestBody HolidayUpsertRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return holidays.createAdminHoliday(request, UUID.fromString(jwt.getSubject()));
    }

    @PutMapping("/{holidayId}")
    public HolidayResponse update(
        @PathVariable UUID holidayId,
        @Valid @RequestBody HolidayUpsertRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return holidays.update(holidayId, request, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/{holidayId}/decision")
    public HolidayResponse decide(
        @PathVariable UUID holidayId,
        @Valid @RequestBody HolidayDecisionRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return holidays.decide(
            holidayId, request.decision(), request.reason(), UUID.fromString(jwt.getSubject())
        );
    }

    @DeleteMapping("/{holidayId}")
    public void cancel(
        @PathVariable UUID holidayId,
        @Valid @RequestBody HolidayCancellationRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        holidays.cancel(holidayId, request.reason(), UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/{holidayId}/conflicts")
    public List<HolidayConflictResponse> conflicts(@PathVariable UUID holidayId) {
        return holidays.conflicts(holidayId);
    }

    @GetMapping("/{holidayId}/history")
    public List<Map<String, Object>> history(@PathVariable UUID holidayId) {
        return holidays.history(holidayId);
    }
}
