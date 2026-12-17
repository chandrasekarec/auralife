package com.auralife.api.controller;

import com.auralife.api.dto.CommunicationChannelConfigRequest;
import com.auralife.api.dto.CommunicationRuleRequest;
import com.auralife.api.dto.CommunicationTemplateRequest;
import com.auralife.api.dto.NotificationMonitoringFilter;
import com.auralife.api.service.CommunicationCentreService;
import com.auralife.api.service.NotificationMonitoringService;
import com.auralife.api.service.NotificationService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/admin/communication-centre")
@PreAuthorize("hasRole('ADMIN')")
public class AdminCommunicationController {
    private final CommunicationCentreService communication;
    private final NotificationService notifications;
    private final NotificationMonitoringService monitoring;

    public AdminCommunicationController(CommunicationCentreService communication,
        NotificationService notifications, NotificationMonitoringService monitoring) {
        this.communication = communication;
        this.notifications = notifications;
        this.monitoring = monitoring;
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String channel,
        @RequestParam(required = false) String status
    ) {
        return communication.dashboard(from, to, channel, status);
    }

    @GetMapping("/history")
    public Map<String, Object> history(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String channel,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String category,
        @RequestParam(required = false) String notificationType,
        @RequestParam(required = false) String search,
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID caseEpisodeId,
        @RequestParam(required = false) UUID sessionId,
        @RequestParam(required = false) String bookingReference
    ) {
        return communication.history("ADMIN", null, customerId, from, to, channel,
            status, category, notificationType, caseEpisodeId, sessionId,
            bookingReference, search, page, size);
    }

    @GetMapping("/failed")
    public Map<String, Object> failed(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String channel,
        @RequestParam(required = false) String search
    ) {
        return communication.history("ADMIN", null, null, from, to, channel,
            "FAILED", null, null, null, null, null, search, page, size);
    }

    @GetMapping("/templates")
    public List<Map<String, Object>> templates() {
        return communication.templates();
    }

    @PostMapping("/templates")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> createTemplate(
        @Valid @RequestBody CommunicationTemplateRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return communication.createTemplate(request, UUID.fromString(jwt.getSubject()));
    }

    @PatchMapping("/templates/{id}")
    public Map<String, Object> updateTemplate(
        @PathVariable UUID id,
        @Valid @RequestBody CommunicationTemplateRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return communication.updateTemplate(id, request, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/rules")
    public List<Map<String, Object>> rules() {
        return communication.rules();
    }

    @PatchMapping("/rules/{id}")
    public Map<String, Object> updateRule(
        @PathVariable UUID id,
        @Valid @RequestBody CommunicationRuleRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return communication.updateRule(id, request, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/channel-config")
    public List<Map<String, Object>> channelConfigs() {
        return communication.channelConfigs();
    }

    @GetMapping("/activity")
    public List<Map<String, Object>> activity(
        @RequestParam(defaultValue = "100") int limit
    ) {
        return communication.activityLogs(limit);
    }

    @GetMapping("/monitoring/dashboard")
    public Map<String, Object> monitoringDashboard(
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String channel,
        @RequestParam(required = false) String status
    ) {
        return monitoring.dashboard(from, to, channel, status);
    }

    @GetMapping("/monitoring/history")
    public Map<String, Object> monitoringHistory(
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to,
        @RequestParam(required = false) String channel,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String notificationType,
        @RequestParam(required = false) String category,
        @RequestParam(required = false) String search,
        @RequestParam(required = false) UUID customerId,
        @RequestParam(required = false) UUID caseEpisodeId,
        @RequestParam(required = false) UUID sessionId,
        @RequestParam(required = false) UUID notificationId,
        @RequestParam(required = false) String providerMessageId,
        @RequestParam(required = false) String bookingReference,
        @RequestParam(required = false) String failureCategory,
        @RequestParam(required = false) String provider,
        @RequestParam(required = false) String retryStatus,
        @RequestParam(required = false) String templateName,
        @RequestParam(required = false) UUID automationRuleId,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @RequestParam(defaultValue = "createdAt") String sort,
        @RequestParam(defaultValue = "desc") String direction
    ) {
        return monitoring.history(new NotificationMonitoringFilter(
            from, to, channel, status, notificationType, category, search,
            customerId, caseEpisodeId, sessionId, notificationId, providerMessageId,
            bookingReference, failureCategory, provider, retryStatus, templateName,
            automationRuleId, page, size, sort, direction));
    }

    @GetMapping("/monitoring/{notificationId}")
    public Map<String, Object> monitoringDetail(
        @PathVariable UUID notificationId,
        @RequestParam(defaultValue = "false") boolean includeSensitive
    ) {
        try {
            return monitoring.detail(notificationId, includeSensitive);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage());
        }
    }

    @GetMapping("/monitoring/automation-executions")
    public Map<String, Object> automationExecutions(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) UUID ruleId
    ) {
        return monitoring.automationExecutions(page, size, status, ruleId);
    }

    @GetMapping("/monitoring/provider-health")
    public List<Map<String, Object>> providerHealth() {
        return monitoring.providerHealth();
    }

    @GetMapping("/monitoring/webhook-events")
    public Map<String, Object> webhookEvents(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size,
        @RequestParam(required = false) String provider,
        @RequestParam(required = false) String status
    ) {
        return monitoring.webhookEvents(page, size, provider, status);
    }

    @PatchMapping("/channel-config/{channel}")
    public Map<String, Object> updateChannelConfig(
        @PathVariable String channel,
        @Valid @RequestBody CommunicationChannelConfigRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        return communication.updateChannelConfig(channel.toUpperCase(),
            request, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/notifications/{notificationId}/retry")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retry(@PathVariable UUID notificationId,
        @AuthenticationPrincipal Jwt jwt) {
        try {
            notifications.retry(notificationId);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage());
        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
        }
        communication.auditRetry(notificationId, UUID.fromString(jwt.getSubject()));
    }
}
