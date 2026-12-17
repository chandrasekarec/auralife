package com.auralife.api.controller;

import com.auralife.api.dto.AvailableDateResponse;
import com.auralife.api.dto.ApprovalSubmitRequest;
import com.auralife.api.dto.HealerAvailabilityChangeRequest;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.HealerRepository;
import com.auralife.api.service.ApprovalWorkflowService;
import com.auralife.api.service.BookingAvailabilityService;
import com.auralife.api.service.HealerAvailabilityChangeService;
import com.auralife.api.time.IndiaTime;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/healer/availability")
@PreAuthorize("hasRole('HEALER')")
public class HealerAvailabilityController {
    private final HealerRepository healers;
    private final BookingAvailabilityService availability;
    private final HealerAvailabilityChangeService changeRequests;
    private final ApprovalWorkflowService approvals;
    private final JdbcTemplate jdbc;

    public HealerAvailabilityController(
        HealerRepository healers,
        BookingAvailabilityService availability,
        HealerAvailabilityChangeService changeRequests,
        ApprovalWorkflowService approvals,
        JdbcTemplate jdbc
    ) {
        this.healers = healers;
        this.availability = availability;
        this.changeRequests = changeRequests;
        this.approvals = approvals;
        this.jdbc = jdbc;
    }

    @GetMapping
    public Map<String, Object> availability(
        @RequestParam LocalDate from,
        @RequestParam LocalDate to,
        @AuthenticationPrincipal Jwt jwt
    ) {
        UUID healerId = resolveHealerId(jwt);
        List<AvailableDateResponse> availableDates = availability.publicAvailability(healerId, from, to);

        List<Map<String, Object>> weeklySchedule = jdbc.query("""
            SELECT weekday,start_time,end_time,timezone,effective_from,effective_to
            FROM auralife.healer_availability
            WHERE healer_id=? AND active=true
              AND (effective_from IS NULL OR effective_from<=?)
              AND (effective_to IS NULL OR effective_to>=?)
            ORDER BY weekday,start_time
            """, (rs, row) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("weekday", rs.getInt("weekday"));
            item.put("startTime", rs.getObject("start_time").toString());
            item.put("endTime", rs.getObject("end_time").toString());
            item.put("timezone", rs.getString("timezone"));
            item.put("effectiveFrom", rs.getObject("effective_from", LocalDate.class));
            item.put("effectiveTo", rs.getObject("effective_to", LocalDate.class));
            return item;
        }, healerId, to, from);

        List<Map<String, Object>> blockedTimeSlots = jdbc.query("""
            SELECT starts_at,ends_at
            FROM auralife.healer_availability_exceptions
            WHERE healer_id=? AND available=false
              AND starts_at<? AND ends_at>?
            ORDER BY starts_at
            """, (rs, row) -> Map.<String, Object>of(
            "startsAt", rs.getObject("starts_at", OffsetDateTime.class),
            "endsAt", rs.getObject("ends_at", OffsetDateTime.class)
        ), healerId, to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime(),
            from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime());

        return Map.of(
            "weeklySchedule", weeklySchedule,
            "availableDates", availableDates,
            "blockedTimeSlots", blockedTimeSlots
        );
    }

    @PostMapping("/change-requests")
    public Map<String, Object> submitChangeRequest(
        @Valid @RequestBody HealerAvailabilityChangeRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());
        Map<String, Object> payload = changeRequests.createPayload(userId, request);
        ApprovalSubmitRequest approvalRequest = new ApprovalSubmitRequest(
            "OTHER",
            "HEALER_AVAILABILITY_CHANGE",
            UUID.randomUUID(),
            null,
            null,
            null,
            "NORMAL",
            payload,
            Map.of()
        );
        return approvals.submit(approvalRequest, userId);
    }

    @GetMapping("/change-requests")
    public List<Map<String, Object>> changeRequestHistory(@AuthenticationPrincipal Jwt jwt) {
        return changeRequests.listMine(UUID.fromString(jwt.getSubject()));
    }

    private UUID resolveHealerId(Jwt jwt) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return healers.findByUserId(userId)
            .filter(healer -> healer != null && healer.isActive())
            .map(healer -> healer.getId())
            .orElseThrow(() -> new ApiException(
                HttpStatus.FORBIDDEN,
                "HEALER_PROFILE_NOT_FOUND",
                "No active healer profile is linked to this login."
            ));
    }
}
