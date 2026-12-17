package com.auralife.api.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.auralife.api.dto.CommunicationChannelConfigRequest;
import com.auralife.api.dto.CommunicationFollowUpRequest;
import com.auralife.api.dto.CommunicationPreferencesRequest;
import com.auralife.api.dto.CommunicationRuleRequest;
import com.auralife.api.dto.CommunicationTemplateRequest;
import com.auralife.api.exception.ApiException;
import com.auralife.api.time.IndiaTime;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class CommunicationCentreService {
    private static final Pattern PLACEHOLDER_PATTERN =
        Pattern.compile("\\{([A-Za-z][A-Za-z0-9]*)\\}");
    private static final Set<String> ALLOWED_PLACEHOLDERS = Set.of(
        "customerName", "sessionDate", "sessionTime", "healerName", "bookingId",
        "feedbackLink", "sessionType", "rescheduleContact", "announcementText"
    );

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public CommunicationCentreService(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> dashboard(LocalDate from, LocalDate to,
        String channel, String status) {
        List<Object> args = new ArrayList<>();
        StringBuilder filters = new StringBuilder();
        addDateFilter(filters, args, from, to);
        addTextFilter(filters, args, "nd.channel", channel);
        addTextFilter(filters, args, "nd.status", status);

        Map<String, Object> metrics = jdbc.queryForObject("""
            SELECT count(*) AS total,
                   count(*) FILTER (
                       WHERE nd.status='SENT' AND nd.sent_at >= CURRENT_DATE
                   ) AS sent_today,
                   count(*) FILTER (WHERE nd.status='SENT') AS sent,
                   count(*) FILTER (WHERE nd.status='DELIVERED') AS delivered,
                   count(*) FILTER (WHERE nd.status='READ') AS read,
                   count(*) FILTER (WHERE nd.status='FAILED') AS failed,
                   count(*) FILTER (
                       WHERE nd.status IN ('QUEUED','RETRY_PENDING','PROCESSING')
                   ) AS pending,
                   count(*) FILTER (WHERE nd.status='SCHEDULED') AS scheduled,
                   count(*) FILTER (WHERE nd.status='PROCESSING') AS processing,
                   count(*) FILTER (WHERE nd.status='RETRY_PENDING') AS retry_pending,
                   count(*) FILTER (WHERE nd.status='CANCELLED') AS cancelled,
                   count(*) FILTER (WHERE nd.status='SKIPPED') AS skipped,
                   count(*) FILTER (WHERE nd.status='EXPIRED') AS expired,
                   count(*) FILTER (WHERE nd.response_received_at IS NOT NULL) AS responses,
                   count(*) FILTER (
                       WHERE nd.category='CUSTOMER_FEEDBACK_REQUEST'
                         AND nd.response_received_at IS NULL
                   ) AS pending_follow_ups
            FROM auralife.notification_deliveries nd
            WHERE 1=1
            """ + filters, (rs, rowNum) -> {
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("totalCommunications", rs.getLong("total"));
                result.put("messagesSentToday", rs.getLong("sent_today"));
                result.put("sentMessages", rs.getLong("sent"));
                result.put("deliveredMessages", rs.getLong("delivered"));
                result.put("readMessages", rs.getLong("read"));
                result.put("failedMessages", rs.getLong("failed"));
                result.put("pendingMessages", rs.getLong("pending"));
                result.put("scheduledMessages", rs.getLong("scheduled"));
                result.put("processingMessages", rs.getLong("processing"));
                result.put("retryPendingMessages", rs.getLong("retry_pending"));
                result.put("cancelledMessages", rs.getLong("cancelled"));
                result.put("skippedMessages", rs.getLong("skipped"));
                result.put("expiredMessages", rs.getLong("expired"));
                result.put("customerResponses", rs.getLong("responses"));
                result.put("pendingFollowUps", rs.getLong("pending_follow_ups"));
                long delivered = rs.getLong("delivered");
                long failed = rs.getLong("failed");
                result.put("deliverySuccessRate", delivered + failed == 0
                    ? 0.0 : Math.round(delivered * 10000.0 / (delivered + failed)) / 100.0);
                return result;
            }, args.toArray());

        long upcomingReminders = jdbc.queryForObject("""
            SELECT count(*)
            FROM auralife.appointments
            WHERE status IN ('CONFIRMED','RESCHEDULED')
              AND scheduled_start_at >= now()
              AND scheduled_start_at <= now() + interval '24 hours'
            """, Long.class);
        long pendingRequests = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.communication_follow_up_requests
            WHERE status='PENDING'
            """, Long.class);
        metrics.put("upcomingAutomatedReminders", upcomingReminders);
        metrics.put("pendingFollowUps",
            ((Long) metrics.get("pendingFollowUps")) + pendingRequests);
        metrics.put("failedMessageAlerts", metrics.get("failedMessages"));
        metrics.put("voiceFeedbackSubmissions", jdbc.queryForObject("""
            SELECT count(*) FROM auralife.voice_feedback
            WHERE feedback_status='SUBMITTED' AND deleted_at IS NULL
            """, Long.class));
        metrics.put("writtenFeedbackSubmissions", jdbc.queryForObject("""
            SELECT count(*) FROM auralife.voice_feedback
            WHERE feedback_status='SUBMITTED' AND written_feedback IS NOT NULL
              AND btrim(written_feedback)<>'' AND deleted_at IS NULL
            """, Long.class));
        metrics.put("selfCareRemindersSent", jdbc.queryForObject("""
            SELECT count(*) FROM auralife.self_care_reminder_occurrences
            WHERE status='SENT'
            """, Long.class));
        metrics.put("selfCareCompletionCount", jdbc.queryForObject("""
            SELECT count(*) FROM auralife.self_care_completions
            WHERE status='COMPLETED'
            """, Long.class));
        long automationIssues = jdbc.queryForObject("""
            SELECT
              (SELECT count(*) FROM auralife.notification_incidents
               WHERE status='OPEN')
              +
              (SELECT count(*) FROM auralife.notification_automation_executions
               WHERE status='FAILED' AND started_at >= now() - interval '24 hours')
            """, Long.class);
        metrics.put("automationIssues", automationIssues);
        return metrics;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> history(String scope, UUID actorId, UUID requestedCustomerId,
        LocalDate from, LocalDate to, String channel, String status, String category,
        String notificationType, UUID caseEpisodeId, UUID sessionId,
        String bookingReference, String search, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        addDateFilter(where, args, from, to);
        addTextFilter(where, args, "nd.channel", channel);
        addTextFilter(where, args, "nd.status", status);
        addTextFilter(where, args, "nd.category", category);

        if (StringUtils.hasText(notificationType)) {
            where.append(" AND (nd.category=? OR nd.event_type=?)");
            String value = notificationType.trim().toUpperCase();
            args.add(value);
            args.add(value);
        }
        if (caseEpisodeId != null) {
            where.append(" AND nd.case_episode_id=?");
            args.add(caseEpisodeId);
        }
        if (sessionId != null) {
            where.append(" AND nd.session_id=?");
            args.add(sessionId);
        }
        if (StringUtils.hasText(bookingReference)) {
            where.append(" AND a.booking_reference=?");
            args.add(bookingReference.trim());
        }

        if (StringUtils.hasText(search)) {
            where.append(" AND (c.full_name ILIKE ? OR nd.recipient ILIKE ? OR nd.subject ILIKE ? ")
                .append("OR nd.text_body ILIKE ? OR a.booking_reference ILIKE ?)");
            String pattern = "%" + search.trim() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }

        UUID customerId = requestedCustomerId;
        if ("CUSTOMER".equals(scope)) {
            customerId = customerIdForUser(actorId);
        }
        if (customerId != null) {
            where.append(" AND nd.customer_id=?");
            args.add(customerId);
        }
        if ("HEALER".equals(scope)) {
            UUID healerId = healerIdForUser(actorId);
            where.append("""
                 AND (
                   EXISTS (
                     SELECT 1 FROM auralife.appointments assigned
                     WHERE assigned.id=nd.appointment_id AND assigned.healer_id=?
                   )
                   OR EXISTS (
                     SELECT 1 FROM auralife.case_episodes assigned_case
                     WHERE assigned_case.id=nd.case_episode_id AND assigned_case.healer_id=?
                   )
                 )
                """);
            args.add(healerId);
            args.add(healerId);
        }

        String select = """
            SELECT nd.id,nd.customer_id,c.full_name AS customer_name,
                   nd.appointment_id,a.booking_reference,nd.case_episode_id,
                   nd.session_id,nd.channel,nd.category,nd.event_type,
                   nd.template_code,nd.subject,nd.text_body,nd.status,
                   nd.last_error,nd.response_text,nd.response_received_at,
                   nd.source,nd.attempts,nd.max_attempts,nd.provider_message_id,
                   nd.sent_at,nd.created_at
            FROM auralife.notification_deliveries nd
            LEFT JOIN auralife.customers c ON c.id=nd.customer_id
            LEFT JOIN auralife.appointments a ON a.id=nd.appointment_id
            """;
        String countSql = "SELECT count(*) FROM auralife.notification_deliveries nd "
            + "LEFT JOIN auralife.customers c ON c.id=nd.customer_id "
            + "LEFT JOIN auralife.appointments a ON a.id=nd.appointment_id"
            + where;

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String pageSql = select + where + " ORDER BY nd.created_at DESC LIMIT ? OFFSET ?";
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(safeSize);
        pageArgs.add((long) safePage * safeSize);

        List<Map<String, Object>> content = jdbc.query(pageSql, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", rs.getObject("id", UUID.class));
            row.put("customerId", rs.getObject("customer_id", UUID.class));
            row.put("customerName", rs.getString("customer_name"));
            row.put("appointmentId", rs.getObject("appointment_id", UUID.class));
            row.put("bookingReference", rs.getString("booking_reference"));
            row.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
            row.put("sessionId", rs.getObject("session_id", UUID.class));
            row.put("channel", rs.getString("channel"));
            row.put("category", rs.getString("category"));
            row.put("eventType", rs.getString("event_type"));
            row.put("templateCode", rs.getString("template_code"));
            row.put("subject", rs.getString("subject"));
            row.put("content", rs.getString("text_body"));
            row.put("status", rs.getString("status"));
            row.put("failureReason", rs.getString("last_error"));
            row.put("customerResponse", rs.getString("response_text"));
            row.put("responseReceivedAt", rs.getObject("response_received_at", OffsetDateTime.class));
            row.put("senderOrSource", rs.getString("source"));
            row.put("attempts", rs.getInt("attempts"));
            row.put("maxAttempts", rs.getInt("max_attempts"));
            row.put("providerMessageId", rs.getString("provider_message_id"));
            row.put("sentAt", rs.getObject("sent_at", OffsetDateTime.class));
            row.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
            return row;
        }, pageArgs.toArray());

        long total = jdbc.queryForObject(countSql, Long.class, args.toArray());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", content);
        result.put("page", safePage);
        result.put("size", safeSize);
        result.put("totalElements", total);
        result.put("totalPages", total == 0 ? 0 : (total + safeSize - 1) / safeSize);
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> templates() {
        return jdbc.query("""
            SELECT id,code,name,category,channel,language,subject,body,
                   provider_template_name,placeholders::text,version,active,
                   created_at,updated_at
            FROM auralife.communication_templates
            ORDER BY category,channel,language
            """, (rs, rowNum) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", rs.getObject("id", UUID.class));
                row.put("code", rs.getString("code"));
                row.put("name", rs.getString("name"));
                row.put("category", rs.getString("category"));
                row.put("channel", rs.getString("channel"));
                row.put("language", rs.getString("language"));
                row.put("subject", rs.getString("subject"));
                row.put("body", rs.getString("body"));
                row.put("providerTemplateName", rs.getString("provider_template_name"));
                row.put("placeholders", json(rs.getString("placeholders")));
                row.put("version", rs.getInt("version"));
                row.put("active", rs.getBoolean("active"));
                row.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                row.put("updatedAt", rs.getObject("updated_at", OffsetDateTime.class));
                return row;
            });
    }

    @Transactional
    public Map<String, Object> createTemplate(CommunicationTemplateRequest request, UUID actorId) {
        Set<String> placeholders = validateTemplate(request);
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO auralife.communication_templates(
                id,code,name,category,channel,language,subject,body,
                provider_template_name,placeholders,created_by,updated_by
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?)
            """, id, request.code(), request.name().trim(), request.category(),
            request.channel(), request.language(), request.subject(), request.body().trim(),
            request.providerTemplateName(), jsonString(placeholders),
            actorId, actorId);
        audit(null, actorId, "COMMUNICATION_TEMPLATE_CREATED",
            Map.of("templateId", id, "code", request.code()));
        return template(id);
    }

    @Transactional
    public Map<String, Object> updateTemplate(UUID id, CommunicationTemplateRequest request,
        UUID actorId) {
        Set<String> placeholders = validateTemplate(request);
        int updated = jdbc.update("""
            UPDATE auralife.communication_templates
            SET name=?,category=?,channel=?,language=?,subject=?,body=?,
                provider_template_name=?,placeholders=?::jsonb,version=version+1,
                updated_by=?,updated_at=now()
            WHERE id=? AND code=?
            """, request.name().trim(), request.category(), request.channel(),
            request.language(), request.subject(), request.body().trim(),
            request.providerTemplateName(), jsonString(placeholders),
            actorId, id, request.code());
        if (updated == 0) throw notFound("COMMUNICATION_TEMPLATE_NOT_FOUND",
            "Communication template was not found.");
        audit(null, actorId, "COMMUNICATION_TEMPLATE_UPDATED",
            Map.of("templateId", id, "code", request.code()));
        return template(id);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> rules() {
        return jdbc.query("""
            SELECT id,code,name,event_type,channel,template_code,enabled,
                   schedule_offset_minutes,quiet_hours_start,quiet_hours_end,
                   consent_required,config::text,created_at,updated_at
            FROM auralife.communication_automation_rules
            ORDER BY event_type,channel
            """, (rs, rowNum) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", rs.getObject("id", UUID.class));
                row.put("code", rs.getString("code"));
                row.put("name", rs.getString("name"));
                row.put("eventType", rs.getString("event_type"));
                row.put("channel", rs.getString("channel"));
                row.put("templateCode", rs.getString("template_code"));
                row.put("enabled", rs.getBoolean("enabled"));
                row.put("scheduleOffsetMinutes", rs.getObject("schedule_offset_minutes", Integer.class));
                row.put("quietHoursStart", rs.getObject("quiet_hours_start", LocalTime.class));
                row.put("quietHoursEnd", rs.getObject("quiet_hours_end", LocalTime.class));
                row.put("consentRequired", rs.getBoolean("consent_required"));
                row.put("config", json(rs.getString("config")));
                row.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                row.put("updatedAt", rs.getObject("updated_at", OffsetDateTime.class));
                return row;
            });
    }

    @Transactional
    public Map<String, Object> updateRule(UUID id, CommunicationRuleRequest request,
        UUID actorId) {
        int updated = jdbc.update("""
            UPDATE auralife.communication_automation_rules
            SET enabled=?,schedule_offset_minutes=?,quiet_hours_start=?,
                quiet_hours_end=?,consent_required=?,config=?::jsonb,
                updated_by=?,updated_at=now()
            WHERE id=?
            """, request.enabled(), request.scheduleOffsetMinutes(),
            request.quietHoursStart(), request.quietHoursEnd(), request.consentRequired(),
            jsonString(request.config()), actorId, id);
        if (updated == 0) throw notFound("COMMUNICATION_RULE_NOT_FOUND",
            "Communication automation rule was not found.");
        audit(null, actorId, "COMMUNICATION_RULE_UPDATED",
            Map.of("ruleId", id, "enabled", request.enabled()));
        return rule(id);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> channelConfigs() {
        return jdbc.query("""
            SELECT channel,enabled,provider,secret_configured,updated_at
            FROM auralife.communication_channel_configs
            ORDER BY channel
            """, (rs, rowNum) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("channel", rs.getString("channel"));
                row.put("enabled", rs.getBoolean("enabled"));
                row.put("provider", rs.getString("provider"));
                row.put("config", Map.of());
                row.put("secretConfigured", rs.getBoolean("secret_configured"));
                row.put("updatedAt", rs.getObject("updated_at", OffsetDateTime.class));
                return row;
            });
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> activityLogs(int limit) {
        return jdbc.query("""
            SELECT al.id,al.delivery_id,al.action,al.details::text,
                   al.created_at,u.email AS actor_email
            FROM auralife.communication_audit_logs al
            LEFT JOIN auralife.users u ON u.id=al.actor_user_id
            ORDER BY al.created_at DESC
            LIMIT ?
            """, (rs, rowNum) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", rs.getObject("id", UUID.class));
                row.put("deliveryId", rs.getObject("delivery_id", UUID.class));
                row.put("action", rs.getString("action"));
                row.put("details", json(rs.getString("details")));
                row.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                row.put("actorEmail", rs.getString("actor_email"));
                return row;
            }, Math.min(Math.max(limit, 1), 200));
    }

    @Transactional
    public Map<String, Object> updateChannelConfig(String channel,
        CommunicationChannelConfigRequest request, UUID actorId) {
        int updated = jdbc.update("""
            UPDATE auralife.communication_channel_configs
            SET enabled=?,provider=?,updated_by=?,updated_at=now()
            WHERE channel=?
            """, request.enabled(), request.provider().trim(), actorId, channel);
        if (updated == 0) throw notFound("COMMUNICATION_CHANNEL_NOT_FOUND",
            "Communication channel configuration was not found.");
        audit(null, actorId, "COMMUNICATION_CHANNEL_UPDATED",
            Map.of("channel", channel, "enabled", request.enabled()));
        return channelConfig(channel);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> preferences(UUID userId) {
        UUID customerId = customerIdForUser(userId);
        return jdbc.query("""
            SELECT channel,enabled,preferred_language,quiet_hours_start,
                   quiet_hours_end,opted_out_at,updated_at
            FROM auralife.communication_preferences
            WHERE customer_id=?
            ORDER BY channel
            """, (rs, rowNum) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("channel", rs.getString("channel"));
                row.put("enabled", rs.getBoolean("enabled"));
                row.put("preferredLanguage", rs.getString("preferred_language"));
                row.put("quietHoursStart", rs.getObject("quiet_hours_start", LocalTime.class));
                row.put("quietHoursEnd", rs.getObject("quiet_hours_end", LocalTime.class));
                row.put("optedOutAt", rs.getObject("opted_out_at", OffsetDateTime.class));
                row.put("updatedAt", rs.getObject("updated_at", OffsetDateTime.class));
                return row;
            }, customerId);
    }

    @Transactional
    public void updatePreferences(UUID userId, CommunicationPreferencesRequest request) {
        UUID customerId = customerIdForUser(userId);
        jdbc.update("""
            INSERT INTO auralife.communication_preferences(
                customer_id,channel,enabled,preferred_language,quiet_hours_start,
                quiet_hours_end,opted_out_at,updated_by,updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, now())
            ON CONFLICT (customer_id,channel) DO UPDATE SET
                enabled=EXCLUDED.enabled,
                preferred_language=EXCLUDED.preferred_language,
                quiet_hours_start=EXCLUDED.quiet_hours_start,
                quiet_hours_end=EXCLUDED.quiet_hours_end,
                opted_out_at=EXCLUDED.opted_out_at,
                updated_by=EXCLUDED.updated_by,
                updated_at=now()
            """, customerId, request.channel(), request.enabled(),
            request.preferredLanguage(), request.quietHoursStart(), request.quietHoursEnd(),
            request.enabled() ? null : OffsetDateTime.now(ZoneOffset.UTC), userId);

        if (!"IN_APP".equals(request.channel())) {
            jdbc.update("""
                UPDATE auralife.customer_consent_records
                SET revoked_at=now()
                WHERE customer_id=? AND channel=? AND accepted=true AND revoked_at IS NULL
                """, customerId, request.channel());
            jdbc.update("""
                INSERT INTO auralife.customer_consent_records(
                    customer_id,consent_purpose,channel,accepted,consent_version,
                    consented_at,recorded_by
                ) VALUES (?, 'SERVICE', ?, ?, 'COMMUNICATION_PREFERENCES_V1', now(), ?)
                """, customerId, request.channel(), request.enabled(), userId);
        }
        audit(null, userId, "COMMUNICATION_PREFERENCES_UPDATED",
            Map.of("channel", request.channel(), "enabled", request.enabled()));
    }

    @Transactional
    public void auditRetry(UUID deliveryId, UUID actorId) {
        audit(deliveryId, actorId, "COMMUNICATION_RETRY_REQUESTED",
            Map.of("deliveryId", deliveryId));
    }

    @Transactional
    public Map<String, Object> requestFollowUp(UUID actorId,
        CommunicationFollowUpRequest request) {
        UUID healerId = healerIdForUser(actorId);
        Boolean authorized = jdbc.queryForObject("""
            SELECT EXISTS(
              SELECT 1 FROM auralife.appointments a
              WHERE a.customer_id=? AND a.healer_id=?
                AND (?::uuid IS NULL OR a.case_episode_id=?)
              UNION ALL
              SELECT 1 FROM auralife.case_episodes ce
              WHERE ce.customer_id=? AND ce.healer_id=?
                AND (?::uuid IS NULL OR ce.id=?)
            )
            """, Boolean.class, request.customerId(), healerId,
            request.caseEpisodeId(), request.caseEpisodeId(),
            request.customerId(), healerId, request.caseEpisodeId(), request.caseEpisodeId());
        if (!Boolean.TRUE.equals(authorized)) throw forbidden();

        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO auralife.communication_follow_up_requests(
                id,customer_id,case_episode_id,session_id,requested_by,reason
            ) VALUES (?, ?, ?, ?, ?, ?)
            """, id, request.customerId(), request.caseEpisodeId(), request.sessionId(),
            actorId, request.reason().trim());
        audit(null, actorId, "COMMUNICATION_FOLLOW_UP_REQUESTED",
            Map.of("requestId", id, "customerId", request.customerId()));
        return Map.of("id", id, "status", "PENDING");
    }

    public Map<String, Object> renderTemplate(String code, String channel,
        String language, Map<String, String> values) {
        Map<String, Object> template = jdbc.queryForMap("""
            SELECT subject,body
            FROM auralife.communication_templates
            WHERE code=? AND channel=? AND language=? AND active=true
            """, code, channel, language);
        String subject = render((String) template.get("subject"), values);
        String body = render((String) template.get("body"), values);
        return Map.of("subject", subject == null ? "" : subject, "body", body);
    }

    @Transactional(readOnly = true)
    public boolean automationEnabled(String eventType, String channel) {
        Map<String, Object> rule = jdbc.query("""
            SELECT enabled,quiet_hours_start,quiet_hours_end
            FROM auralife.communication_automation_rules
            WHERE event_type=? AND channel=? LIMIT 1
            """, (rs, rowNum) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("enabled", rs.getBoolean("enabled"));
                item.put("start", rs.getObject("quiet_hours_start", LocalTime.class));
                item.put("end", rs.getObject("quiet_hours_end", LocalTime.class));
                return item;
            }, eventType, channel).stream().findFirst().orElse(null);
        if (rule == null) return true;
        if (!Boolean.TRUE.equals(rule.get("enabled"))) return false;
        LocalTime now = OffsetDateTime.now(IndiaTime.ZONE).toLocalTime();
        LocalTime start = (LocalTime) rule.get("start");
        LocalTime end = (LocalTime) rule.get("end");
        if (start == null || end == null) return true;
        boolean quiet = start.isBefore(end)
            ? !now.isBefore(start) && now.isBefore(end)
            : now.isBefore(end) || !now.isBefore(start);
        return !quiet;
    }

    @Transactional(readOnly = true)
    public String templateCode(String eventType, String channel) {
        return jdbc.query("""
            SELECT template_code FROM auralife.communication_automation_rules
            WHERE event_type=? AND channel=? LIMIT 1
            """, (rs, rowNum) -> rs.getString("template_code"),
            eventType, channel).stream().findFirst().orElse(null);
    }

    @Transactional(readOnly = true)
    public String languageForCustomer(UUID customerId) {
        String language = jdbc.query("""
            SELECT preferred_language FROM auralife.customers WHERE id=? LIMIT 1
            """, (rs, rowNum) -> rs.getString("preferred_language"), customerId)
            .stream().findFirst().orElse("EN");
        return Set.of("EN", "TA", "HI").contains(language) ? language : "EN";
    }

    @Transactional(readOnly = true)
    public String providerTemplateName(String code, String channel, String language) {
        return jdbc.query("""
            SELECT provider_template_name
            FROM auralife.communication_templates
            WHERE code=? AND channel=? AND language=? AND active=true
            """, (rs, rowNum) -> rs.getString("provider_template_name"),
            code, channel, language).stream().findFirst().orElse(null);
    }

    @Transactional(readOnly = true)
    public List<Integer> reminderOffsets() {
        return jdbc.query("""
            SELECT DISTINCT schedule_offset_minutes
            FROM auralife.communication_automation_rules
            WHERE enabled=true
              AND (event_type IN ('REMINDER','REMINDER_2_HOURS')
                   OR event_type LIKE 'REMINDER_CUSTOM_%')
              AND schedule_offset_minutes IS NOT NULL
            ORDER BY schedule_offset_minutes
            """, (rs, rowNum) -> rs.getInt("schedule_offset_minutes"));
    }

    private Map<String, Object> template(UUID id) {
        return templates().stream()
            .filter(row -> id.equals(row.get("id")))
            .findFirst()
            .orElseThrow(() -> notFound("COMMUNICATION_TEMPLATE_NOT_FOUND",
                "Communication template was not found."));
    }

    private Map<String, Object> rule(UUID id) {
        return rules().stream()
            .filter(row -> id.equals(row.get("id")))
            .findFirst()
            .orElseThrow(() -> notFound("COMMUNICATION_RULE_NOT_FOUND",
                "Communication automation rule was not found."));
    }

    private Map<String, Object> channelConfig(String channel) {
        return channelConfigs().stream()
            .filter(row -> channel.equals(row.get("channel")))
            .findFirst()
            .orElseThrow(() -> notFound("COMMUNICATION_CHANNEL_NOT_FOUND",
                "Communication channel configuration was not found."));
    }

    private Set<String> validateTemplate(CommunicationTemplateRequest request) {
        Set<String> bodyPlaceholders = placeholders(request.body());
        if (StringUtils.hasText(request.subject())) {
            bodyPlaceholders.addAll(placeholders(request.subject()));
        }
        Set<String> unknown = new HashSet<>(bodyPlaceholders);
        unknown.removeAll(ALLOWED_PLACEHOLDERS);
        if (!unknown.isEmpty()) {
            throw badRequest("INVALID_TEMPLATE_PLACEHOLDERS",
                "Unknown placeholders: " + String.join(", ", unknown));
        }
        Set<String> declared = request.placeholders() == null
            ? new HashSet<>(bodyPlaceholders) : new HashSet<>(request.placeholders());
        if (!declared.containsAll(bodyPlaceholders)) {
            throw badRequest("INVALID_TEMPLATE_PLACEHOLDERS",
                "Declared placeholders do not cover the template body.");
        }
        for (String placeholder : declared) {
            if (!ALLOWED_PLACEHOLDERS.contains(placeholder)) {
                throw badRequest("INVALID_TEMPLATE_PLACEHOLDERS",
                    "Unknown placeholder: " + placeholder);
            }
        }
        return declared;
    }

    private Set<String> placeholders(String value) {
        Set<String> placeholders = new HashSet<>();
        if (!StringUtils.hasText(value)) return placeholders;
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(value);
        while (matcher.find()) placeholders.add(matcher.group(1));
        return placeholders;
    }

    private String render(String value, Map<String, String> replacements) {
        if (!StringUtils.hasText(value)) return value;
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(value);
        StringBuffer output = new StringBuffer();
        while (matcher.find()) {
            String replacement = replacements.getOrDefault(matcher.group(1), "");
            matcher.appendReplacement(output, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(output);
        return output.toString();
    }

    private UUID customerIdForUser(UUID userId) {
        UUID id = jdbc.queryForObject(
            "SELECT id FROM auralife.customers WHERE user_id=?", UUID.class, userId);
        if (id == null) throw forbidden();
        return id;
    }

    private UUID healerIdForUser(UUID userId) {
        UUID id = jdbc.queryForObject(
            "SELECT id FROM auralife.healers WHERE user_id=?", UUID.class, userId);
        if (id == null) throw forbidden();
        return id;
    }

    private void addDateFilter(StringBuilder sql, List<Object> args,
        LocalDate from, LocalDate to) {
        if (from != null) {
            sql.append(" AND nd.created_at >= ?");
            args.add(from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime());
        }
        if (to != null) {
            sql.append(" AND nd.created_at < ?");
            args.add(to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime());
        }
    }

    private void addTextFilter(StringBuilder sql, List<Object> args,
        String column, String value) {
        if (!StringUtils.hasText(value)) return;
        sql.append(" AND ").append(column).append("=?");
        args.add(value.trim().toUpperCase());
    }

    private void audit(UUID deliveryId, UUID actorId, String action,
        Map<String, Object> details) {
        jdbc.update("""
            INSERT INTO auralife.communication_audit_logs(
                delivery_id,actor_user_id,action,details
            ) VALUES (?, ?, ?, ?::jsonb)
            """, deliveryId, actorId, action, jsonString(details));
    }

    private JsonNode json(String value) {
        try {
            return objectMapper.readTree(value);
        } catch (Exception exception) {
            throw new IllegalStateException("Invalid communication JSON.", exception);
        }
    }

    private String jsonString(Object value) {
        try {
            return objectMapper.writeValueAsString(value == null ? Map.of() : value);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not serialize communication JSON.", exception);
        }
    }

    private ApiException badRequest(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    private ApiException notFound(String code, String message) {
        return new ApiException(HttpStatus.NOT_FOUND, code, message);
    }

    private ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "COMMUNICATION_ACCESS_DENIED",
            "Communication access is not authorized.");
    }
}
