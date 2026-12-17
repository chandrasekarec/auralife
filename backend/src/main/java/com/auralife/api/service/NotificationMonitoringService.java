package com.auralife.api.service;

import com.auralife.api.dto.NotificationMonitoringFilter;
import com.auralife.api.time.IndiaTime;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class NotificationMonitoringService {
    private static final Set<String> SORT_FIELDS = Set.of(
        "createdAt", "scheduledAt", "sentAt", "deliveredAt", "status", "channel", "attempts"
    );

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public NotificationMonitoringService(JdbcTemplate jdbc, ObjectMapper objectMapper) {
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

        Map<String, Object> summary = jdbc.queryForObject("""
            SELECT count(*) AS total,
                   count(*) FILTER (WHERE nd.status='SCHEDULED') AS scheduled,
                   count(*) FILTER (WHERE nd.status='QUEUED') AS queued,
                   count(*) FILTER (WHERE nd.status='PROCESSING') AS processing,
                   count(*) FILTER (WHERE nd.status='SENT') AS sent,
                   count(*) FILTER (WHERE nd.status='DELIVERED') AS delivered,
                   count(*) FILTER (WHERE nd.status='READ') AS read,
                   count(*) FILTER (WHERE nd.status='FAILED') AS failed,
                   count(*) FILTER (WHERE nd.status='RETRY_PENDING') AS retry_pending,
                   count(*) FILTER (WHERE nd.status='CANCELLED') AS cancelled,
                   count(*) FILTER (WHERE nd.status='SKIPPED') AS skipped,
                   count(*) FILTER (WHERE nd.status='EXPIRED') AS expired
            FROM auralife.notification_deliveries nd
            WHERE 1=1
            """ + filters, (rs, rowNum) -> {
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("totalNotifications", rs.getLong("total"));
                result.put("scheduledNotifications", rs.getLong("scheduled"));
                result.put("queuedNotifications", rs.getLong("queued"));
                result.put("processingNotifications", rs.getLong("processing"));
                result.put("sentNotifications", rs.getLong("sent"));
                result.put("deliveredNotifications", rs.getLong("delivered"));
                result.put("readNotifications", rs.getLong("read"));
                result.put("failedNotifications", rs.getLong("failed"));
                result.put("pendingRetries", rs.getLong("retry_pending"));
                result.put("cancelledNotifications", rs.getLong("cancelled"));
                result.put("skippedNotifications", rs.getLong("skipped"));
                result.put("expiredNotifications", rs.getLong("expired"));
                long delivered = rs.getLong("delivered");
                long failed = rs.getLong("failed");
                long terminal = delivered + failed;
                result.put("deliverySuccessRate", terminal == 0 ? 0.0
                    : Math.round(delivered * 10000.0 / terminal) / 100.0);
                result.put("deliveryFailureRate", terminal == 0 ? 0.0
                    : Math.round(failed * 10000.0 / terminal) / 100.0);
                return result;
            }, args.toArray());

        List<Map<String, Object>> channelStats = jdbc.query("""
            SELECT nd.channel,
                   count(*) AS total,
                   count(*) FILTER (WHERE nd.status='SENT') AS sent,
                   count(*) FILTER (WHERE nd.status='DELIVERED') AS delivered,
                   count(*) FILTER (WHERE nd.status='FAILED') AS failed,
                   count(*) FILTER (WHERE nd.status='RETRY_PENDING') AS retry_pending
            FROM auralife.notification_deliveries nd
            WHERE 1=1
            """ + filters + " GROUP BY nd.channel ORDER BY nd.channel",
            (rs, rowNum) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("channel", rs.getString("channel"));
                row.put("total", rs.getLong("total"));
                row.put("sent", rs.getLong("sent"));
                row.put("delivered", rs.getLong("delivered"));
                row.put("failed", rs.getLong("failed"));
                row.put("pendingRetries", rs.getLong("retry_pending"));
                long terminal = rs.getLong("delivered") + rs.getLong("failed");
                row.put("deliverySuccessRate", terminal == 0 ? 0.0
                    : Math.round(rs.getLong("delivered") * 10000.0 / terminal) / 100.0);
                return row;
            }, args.toArray());
        summary.put("channelStats", channelStats);
        return summary;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> history(NotificationMonitoringFilter filter) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        addDateFilter(where, args, filter.from(), filter.to());
        addTextFilter(where, args, "nd.channel", filter.channel());
        addTextFilter(where, args, "nd.status", filter.status());
        addTextFilter(where, args, "nd.failure_category", filter.failureCategory());
        addTextFilter(where, args, "nd.provider", filter.provider());
        addTextFilter(where, args, "nd.retry_status", filter.retryStatus());

        if (StringUtils.hasText(filter.notificationType())) {
            where.append(" AND (nd.category=? OR nd.event_type=?)");
            String value = filter.notificationType().trim().toUpperCase();
            args.add(value);
            args.add(value);
        }
        if (StringUtils.hasText(filter.category())) {
            where.append(" AND nd.category=?");
            args.add(filter.category().trim().toUpperCase());
        }
        if (filter.customerId() != null) {
            where.append(" AND nd.customer_id=?");
            args.add(filter.customerId());
        }
        if (filter.caseEpisodeId() != null) {
            where.append(" AND nd.case_episode_id=?");
            args.add(filter.caseEpisodeId());
        }
        if (filter.sessionId() != null) {
            where.append(" AND nd.session_id=?");
            args.add(filter.sessionId());
        }
        if (filter.notificationId() != null) {
            where.append(" AND nd.id=?");
            args.add(filter.notificationId());
        }
        if (StringUtils.hasText(filter.providerMessageId())) {
            where.append(" AND nd.provider_message_id=?");
            args.add(filter.providerMessageId().trim());
        }
        if (StringUtils.hasText(filter.bookingReference())) {
            where.append(" AND a.booking_reference=?");
            args.add(filter.bookingReference().trim());
        }
        if (StringUtils.hasText(filter.templateName())) {
            where.append("""
                 AND EXISTS (
                   SELECT 1 FROM auralife.communication_templates ct
                   WHERE ct.code=nd.template_code
                     AND ct.channel=nd.channel
                     AND ct.name ILIKE ?
                 )
                """);
            args.add("%" + filter.templateName().trim() + "%");
        }
        if (filter.automationRuleId() != null) {
            where.append(" AND nd.automation_rule_id=?");
            args.add(filter.automationRuleId());
        }
        if (StringUtils.hasText(filter.search())) {
            where.append("""
                 AND (
                   nd.id::text ILIKE ? OR nd.provider_message_id ILIKE ?
                   OR c.full_name ILIKE ? OR nd.recipient ILIKE ?
                   OR a.booking_reference ILIKE ? OR nd.subject ILIKE ?
                   OR nd.text_body ILIKE ?
                 )
                """);
            String pattern = "%" + filter.search().trim() + "%";
            for (int index = 0; index < 7; index++) args.add(pattern);
        }

        String select = """
            SELECT nd.id,nd.customer_id,c.full_name AS customer_name,
                   nd.appointment_id,a.booking_reference,nd.case_episode_id,
                   nd.session_id,nd.channel,nd.category,nd.event_type,
                   nd.template_code,nd.subject,nd.recipient,nd.status,
                   nd.scheduled_at,nd.sent_at,nd.delivered_at,nd.read_at,
                   nd.cancelled_at,nd.last_error,nd.failure_category,
                   nd.provider,nd.provider_message_id,nd.provider_response_status,
                   nd.provider_response_category,nd.provider_error_code,
                   nd.retry_status,nd.attempts,nd.max_attempts,
                   nd.next_attempt_at,nd.next_retry_at,nd.automation_rule_id,
                   nd.trigger_source,nd.eligibility_result,nd.consent_result,
                   nd.created_at,nd.updated_at
            FROM auralife.notification_deliveries nd
            LEFT JOIN auralife.customers c ON c.id=nd.customer_id
            LEFT JOIN auralife.appointments a ON a.id=nd.appointment_id
            """;
        String countSql = "SELECT count(*) FROM auralife.notification_deliveries nd "
            + "LEFT JOIN auralife.customers c ON c.id=nd.customer_id "
            + "LEFT JOIN auralife.appointments a ON a.id=nd.appointment_id"
            + where;
        String orderBy = orderBy(filter.sort(), filter.direction());
        int safePage = Math.max(filter.page(), 0);
        int safeSize = Math.min(Math.max(filter.size(), 1), 100);
        String pageSql = select + where + orderBy + " LIMIT ? OFFSET ?";
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(safeSize);
        pageArgs.add((long) safePage * safeSize);

        List<Map<String, Object>> content = jdbc.query(pageSql, (rs, rowNum) -> {
            Map<String, Object> row = historyRow(rs);
            row.put("recipient", maskRecipient(rs.getString("channel"),
                rs.getString("recipient")));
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
    public Map<String, Object> detail(UUID notificationId, boolean includeSensitive) {
        Map<String, Object> detail = jdbc.query("""
            SELECT nd.id,nd.customer_id,c.full_name AS customer_name,
                   nd.appointment_id,a.booking_reference,nd.case_episode_id,
                   nd.session_id,nd.channel,nd.category,nd.event_type,
                   nd.template_code,ct.name AS template_name,nd.template_version,
                   nd.subject,nd.text_body,nd.recipient,nd.status,
                   nd.scheduled_at,nd.sent_at,nd.delivered_at,nd.read_at,
                   nd.cancelled_at,nd.last_error,nd.failure_category,
                   nd.provider,nd.provider_message_id,nd.provider_response_status,
                   nd.provider_response_category,nd.provider_error_code,
                   nd.provider_response,nd.provider_received_at,
                   nd.delivery_receipt::text,nd.retry_status,nd.attempts,
                   nd.max_attempts,nd.next_attempt_at,nd.next_retry_at,
                   nd.automation_rule_id,nd.trigger_source,nd.eligibility_result,
                   nd.consent_result,nd.created_at,nd.updated_at
            FROM auralife.notification_deliveries nd
            LEFT JOIN auralife.customers c ON c.id=nd.customer_id
            LEFT JOIN auralife.appointments a ON a.id=nd.appointment_id
            LEFT JOIN auralife.communication_templates ct
              ON ct.code=nd.template_code AND ct.channel=nd.channel
            WHERE nd.id=? LIMIT 1
            """, (rs, rowNum) -> {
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
                row.put("templateName", rs.getString("template_name"));
                row.put("templateVersion", rs.getObject("template_version", Integer.class));
                row.put("subject", rs.getString("subject"));
                row.put("content", includeSensitive ? rs.getString("text_body") : null);
                row.put("recipient", maskRecipient(rs.getString("channel"),
                    rs.getString("recipient")));
                row.put("status", rs.getString("status"));
                row.put("scheduledAt", rs.getObject("scheduled_at", OffsetDateTime.class));
                row.put("sentAt", rs.getObject("sent_at", OffsetDateTime.class));
                row.put("deliveredAt", rs.getObject("delivered_at", OffsetDateTime.class));
                row.put("readAt", rs.getObject("read_at", OffsetDateTime.class));
                row.put("cancelledAt", rs.getObject("cancelled_at", OffsetDateTime.class));
                row.put("failureReason", rs.getString("last_error"));
                row.put("failureCategory", rs.getString("failure_category"));
                row.put("provider", rs.getString("provider"));
                row.put("providerMessageId", rs.getString("provider_message_id"));
                row.put("providerResponseStatus", rs.getString("provider_response_status"));
                row.put("providerResponseCategory", rs.getString("provider_response_category"));
                row.put("providerErrorCode", rs.getString("provider_error_code"));
                row.put("providerResponse", rs.getString("provider_response"));
                row.put("providerReceivedAt",
                    rs.getObject("provider_received_at", OffsetDateTime.class));
                row.put("deliveryReceipt", json(rs.getString("delivery_receipt")));
                row.put("retryStatus", rs.getString("retry_status"));
                row.put("attempts", rs.getInt("attempts"));
                row.put("maxAttempts", rs.getInt("max_attempts"));
                row.put("nextAttemptAt", rs.getObject("next_attempt_at", OffsetDateTime.class));
                row.put("nextRetryAt", rs.getObject("next_retry_at", OffsetDateTime.class));
                row.put("automationRuleId", rs.getObject("automation_rule_id", UUID.class));
                row.put("triggerSource", rs.getString("trigger_source"));
                row.put("eligibilityResult", rs.getString("eligibility_result"));
                row.put("consentResult", rs.getString("consent_result"));
                row.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                row.put("updatedAt", rs.getObject("updated_at", OffsetDateTime.class));
                return row;
            }, notificationId).stream().findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Notification delivery was not found."));
        detail.put("attemptHistory", jdbc.query("""
            SELECT id,attempt_number,started_at,completed_at,status,
                   provider_response_status,provider_response_category,
                   provider_error_code,error_message,duration_ms,created_at
            FROM auralife.notification_delivery_attempts
            WHERE delivery_id=? ORDER BY attempt_number DESC
            """, (rs, rowNum) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", rs.getObject("id", UUID.class));
                row.put("attemptNumber", rs.getInt("attempt_number"));
                row.put("startedAt", rs.getObject("started_at", OffsetDateTime.class));
                row.put("completedAt", rs.getObject("completed_at", OffsetDateTime.class));
                row.put("status", rs.getString("status"));
                row.put("providerResponseStatus",
                    rs.getString("provider_response_status"));
                row.put("providerResponseCategory",
                    rs.getString("provider_response_category"));
                row.put("providerErrorCode", rs.getString("provider_error_code"));
                row.put("errorMessage", rs.getString("error_message"));
                row.put("durationMs", rs.getObject("duration_ms", Long.class));
                row.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                return row;
            }, notificationId));
        return detail;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> automationExecutions(int page, int size,
        String status, UUID ruleId) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        addTextFilter(where, args, "e.status", status);
        if (ruleId != null) {
            where.append(" AND e.rule_id=?");
            args.add(ruleId);
        }
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String sql = """
            SELECT e.id,e.rule_id,r.name AS rule_name,e.external_execution_id,
                   e.trigger_event,e.customer_id,e.case_episode_id,e.appointment_id,
                   e.session_id,e.started_at,e.completed_at,e.duration_ms,e.status,
                   e.result,e.error_details,e.eligibility_result,e.consent_result,
                   e.notification_ids::text,e.created_at
            FROM auralife.notification_automation_executions e
            LEFT JOIN auralife.communication_automation_rules r ON r.id=e.rule_id
            """ + where + " ORDER BY e.started_at DESC LIMIT ? OFFSET ?";
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(safeSize);
        pageArgs.add((long) safePage * safeSize);
        List<Map<String, Object>> content = jdbc.query(sql, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", rs.getObject("id", UUID.class));
            row.put("ruleId", rs.getObject("rule_id", UUID.class));
            row.put("ruleName", rs.getString("rule_name"));
            row.put("executionId", rs.getString("external_execution_id"));
            row.put("triggerEvent", rs.getString("trigger_event"));
            row.put("customerId", rs.getObject("customer_id", UUID.class));
            row.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
            row.put("appointmentId", rs.getObject("appointment_id", UUID.class));
            row.put("sessionId", rs.getObject("session_id", UUID.class));
            row.put("startedAt", rs.getObject("started_at", OffsetDateTime.class));
            row.put("completedAt", rs.getObject("completed_at", OffsetDateTime.class));
            row.put("durationMs", rs.getObject("duration_ms", Long.class));
            row.put("status", rs.getString("status"));
            row.put("result", rs.getString("result"));
            row.put("errorDetails", rs.getString("error_details"));
            row.put("eligibilityResult", rs.getString("eligibility_result"));
            row.put("consentResult", rs.getString("consent_result"));
            row.put("notificationIds", json(rs.getString("notification_ids")));
            row.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
            return row;
        }, pageArgs.toArray());
        long total = jdbc.queryForObject(
            "SELECT count(*) FROM auralife.notification_automation_executions e" + where,
            Long.class, args.toArray());
        return pageResult(content, safePage, safeSize, total);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> providerHealth() {
        return jdbc.query("""
            SELECT DISTINCT ON (provider,channel)
                   provider,channel,checked_at,health_status,last_success_at,
                   last_failure_at,success_count,failure_count,
                   average_response_ms,rate_limit_info::text,details::text
            FROM auralife.notification_provider_health
            ORDER BY provider,channel,checked_at DESC
            """, (rs, rowNum) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("provider", rs.getString("provider"));
                row.put("channel", rs.getString("channel"));
                row.put("checkedAt", rs.getObject("checked_at", OffsetDateTime.class));
                row.put("healthStatus", rs.getString("health_status"));
                row.put("lastSuccessAt", rs.getObject("last_success_at", OffsetDateTime.class));
                row.put("lastFailureAt", rs.getObject("last_failure_at", OffsetDateTime.class));
                row.put("successCount", rs.getLong("success_count"));
                row.put("failureCount", rs.getLong("failure_count"));
                row.put("averageResponseMs", rs.getObject("average_response_ms", Long.class));
                row.put("rateLimitInfo", json(rs.getString("rate_limit_info")));
                row.put("details", json(rs.getString("details")));
                return row;
            });
    }

    @Transactional(readOnly = true)
    public Map<String, Object> webhookEvents(int page, int size,
        String provider, String status) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        addTextFilter(where, args, "provider", provider);
        addTextFilter(where, args, "processing_status", status);
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(safeSize);
        pageArgs.add((long) safePage * safeSize);
        List<Map<String, Object>> content = jdbc.query("""
            SELECT id,provider,event_id,provider_message_id,event_type,
                   received_at,processing_status,processing_attempts,
                   error_details,payload_hash,signature_valid,created_at,updated_at
            FROM auralife.notification_webhook_events
            """ + where + " ORDER BY received_at DESC LIMIT ? OFFSET ?",
            (rs, rowNum) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", rs.getObject("id", UUID.class));
                row.put("provider", rs.getString("provider"));
                row.put("eventId", rs.getString("event_id"));
                row.put("providerMessageId", rs.getString("provider_message_id"));
                row.put("eventType", rs.getString("event_type"));
                row.put("receivedAt", rs.getObject("received_at", OffsetDateTime.class));
                row.put("processingStatus", rs.getString("processing_status"));
                row.put("processingAttempts", rs.getInt("processing_attempts"));
                row.put("errorDetails", rs.getString("error_details"));
                row.put("payloadHash", rs.getString("payload_hash"));
                row.put("signatureValid", rs.getBoolean("signature_valid"));
                row.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                row.put("updatedAt", rs.getObject("updated_at", OffsetDateTime.class));
                return row;
            }, pageArgs.toArray());
        long total = jdbc.queryForObject(
            "SELECT count(*) FROM auralife.notification_webhook_events" + where,
            Long.class, args.toArray());
        return pageResult(content, safePage, safeSize, total);
    }

    @Transactional
    public void recordAttempt(UUID deliveryId, int attemptNumber, String status,
        String providerResponseStatus, String providerResponseCategory,
        String providerErrorCode, String errorMessage, String responseBody,
        Long durationMs) {
        jdbc.update("""
            INSERT INTO auralife.notification_delivery_attempts(
                delivery_id,attempt_number,started_at,completed_at,status,
                provider_response_status,provider_response_category,
                provider_error_code,error_message,response_body,duration_ms
            ) VALUES (?, ?, now(), now(), ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (delivery_id,attempt_number) DO UPDATE SET
                completed_at=now(),status=EXCLUDED.status,
                provider_response_status=EXCLUDED.provider_response_status,
                provider_response_category=EXCLUDED.provider_response_category,
                provider_error_code=EXCLUDED.provider_error_code,
                error_message=EXCLUDED.error_message,
                response_body=EXCLUDED.response_body,
                duration_ms=EXCLUDED.duration_ms
            """, deliveryId, attemptNumber, status, providerResponseStatus,
            providerResponseCategory, providerErrorCode, errorMessage, responseBody,
            durationMs);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String startAutomationExecution(UUID ruleId, String triggerEvent,
        UUID customerId, UUID caseEpisodeId, UUID appointmentId, UUID sessionId) {
        String externalExecutionId = UUID.randomUUID().toString();
        UUID resolvedRuleId = ruleId;
        if (resolvedRuleId == null) {
            resolvedRuleId = jdbc.query("""
                SELECT id FROM auralife.communication_automation_rules
                WHERE event_type=? ORDER BY created_at LIMIT 1
                """, (rs, rowNum) -> rs.getObject("id", UUID.class),
                triggerEvent).stream().findFirst().orElse(null);
        }
        jdbc.update("""
            INSERT INTO auralife.notification_automation_executions(
                rule_id,external_execution_id,trigger_event,customer_id,
                case_episode_id,appointment_id,session_id,status,result,
                eligibility_result,consent_result
            ) VALUES (?, ?, ?, ?, ?, ?, ?, 'RUNNING', 'PENDING',
                      'PENDING', 'PENDING')
            """, resolvedRuleId, externalExecutionId, triggerEvent, customerId,
            caseEpisodeId, appointmentId, sessionId);
        return externalExecutionId;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void completeAutomationExecution(String externalExecutionId,
        String status, String result, String errorDetails,
        String eligibilityResult, String consentResult,
        List<UUID> notificationIds) {
        jdbc.update("""
            UPDATE auralife.notification_automation_executions
            SET status=?,result=?,error_details=?,eligibility_result=?,
                consent_result=?,notification_ids=?::jsonb,
                completed_at=now(),
                duration_ms=EXTRACT(EPOCH FROM (now()-started_at))*1000,
                updated_at=now()
            WHERE external_execution_id=?
            """, status, result, errorDetails, eligibilityResult, consentResult,
            jsonString(notificationIds), externalExecutionId);
    }

    @Transactional(readOnly = true)
    public List<UUID> notificationIdsForExecution(String externalExecutionId) {
        return jdbc.query("""
            SELECT nd.id
            FROM auralife.notification_deliveries nd
            JOIN auralife.notification_automation_executions e
              ON e.external_execution_id=?
            WHERE nd.appointment_id=e.appointment_id
              AND nd.event_type=e.trigger_event
              AND nd.created_at>=e.started_at
            ORDER BY nd.created_at
            """, (rs, rowNum) -> rs.getObject("id", UUID.class),
            externalExecutionId);
    }

    @Transactional
    public void recordProviderHealth(String provider, String channel,
        String healthStatus, long responseMs, boolean success,
        Map<String, Object> details) {
        jdbc.update("""
            INSERT INTO auralife.notification_provider_health(
                provider,channel,checked_at,health_status,last_success_at,
                last_failure_at,success_count,failure_count,
                average_response_ms,details
            ) VALUES (?, ?, now(), ?, ?, ?, ?, ?, ?, ?::jsonb)
            """, provider, channel, healthStatus,
            success ? OffsetDateTime.now(IndiaTime.ZONE) : null,
            success ? null : OffsetDateTime.now(IndiaTime.ZONE),
            success ? 1L : 0L, success ? 0L : 1L, responseMs,
            jsonString(details));
    }

    private Map<String, Object> historyRow(java.sql.ResultSet rs)
        throws java.sql.SQLException {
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
        row.put("status", rs.getString("status"));
        row.put("scheduledAt", rs.getObject("scheduled_at", OffsetDateTime.class));
        row.put("sentAt", rs.getObject("sent_at", OffsetDateTime.class));
        row.put("deliveredAt", rs.getObject("delivered_at", OffsetDateTime.class));
        row.put("readAt", rs.getObject("read_at", OffsetDateTime.class));
        row.put("cancelledAt", rs.getObject("cancelled_at", OffsetDateTime.class));
        row.put("failureReason", rs.getString("last_error"));
        row.put("failureCategory", rs.getString("failure_category"));
        row.put("provider", rs.getString("provider"));
        row.put("providerMessageId", rs.getString("provider_message_id"));
        row.put("providerResponseStatus", rs.getString("provider_response_status"));
        row.put("providerResponseCategory",
            rs.getString("provider_response_category"));
        row.put("providerErrorCode", rs.getString("provider_error_code"));
        row.put("retryStatus", rs.getString("retry_status"));
        row.put("attempts", rs.getInt("attempts"));
        row.put("maxAttempts", rs.getInt("max_attempts"));
        row.put("nextAttemptAt", rs.getObject("next_attempt_at", OffsetDateTime.class));
        row.put("nextRetryAt", rs.getObject("next_retry_at", OffsetDateTime.class));
        row.put("automationRuleId", rs.getObject("automation_rule_id", UUID.class));
        row.put("triggerSource", rs.getString("trigger_source"));
        row.put("eligibilityResult", rs.getString("eligibility_result"));
        row.put("consentResult", rs.getString("consent_result"));
        row.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
        row.put("updatedAt", rs.getObject("updated_at", OffsetDateTime.class));
        return row;
    }

    private Map<String, Object> pageResult(List<Map<String, Object>> content,
        int page, int size, long total) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", content);
        result.put("page", page);
        result.put("size", size);
        result.put("totalElements", total);
        result.put("totalPages", total == 0 ? 0 : (total + size - 1) / size);
        return result;
    }

    private String orderBy(String sort, String direction) {
        String field = SORT_FIELDS.contains(sort) ? sort : "createdAt";
        String column = switch (field) {
            case "scheduledAt" -> "nd.scheduled_at";
            case "sentAt" -> "nd.sent_at";
            case "deliveredAt" -> "nd.delivered_at";
            case "status" -> "nd.status";
            case "channel" -> "nd.channel";
            case "attempts" -> "nd.attempts";
            default -> "nd.created_at";
        };
        String directionSql = "ASC".equalsIgnoreCase(direction) ? "ASC" : "DESC";
        return " ORDER BY " + column + " " + directionSql + ", nd.created_at DESC";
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

    private String maskRecipient(String channel, String recipient) {
        if (!StringUtils.hasText(recipient)) return null;
        if ("EMAIL".equals(channel)) {
            int at = recipient.indexOf('@');
            if (at <= 1) return "***";
            return recipient.substring(0, 1) + "***" + recipient.substring(at);
        }
        if ("WHATSAPP".equals(channel) || "SMS".equals(channel)) {
            int visible = Math.min(4, recipient.length());
            return "*".repeat(Math.max(0, recipient.length() - visible))
                + recipient.substring(recipient.length() - visible);
        }
        return "****";
    }

    private JsonNode json(String value) {
        try {
            return objectMapper.readTree(value);
        } catch (Exception exception) {
            throw new IllegalStateException("Invalid notification monitoring JSON.", exception);
        }
    }

    private String jsonString(Object value) {
        try {
            return objectMapper.writeValueAsString(value == null ? Map.of() : value);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not serialize notification monitoring JSON.",
                exception);
        }
    }
}
