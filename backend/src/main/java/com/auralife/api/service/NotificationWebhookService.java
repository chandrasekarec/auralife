package com.auralife.api.service;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class NotificationWebhookService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final NotificationMonitoringService monitoring;
    private final String metaAppSecret;
    private final String twilioAuthToken;

    public NotificationWebhookService(JdbcTemplate jdbc, ObjectMapper objectMapper,
        NotificationMonitoringService monitoring,
        @Value("${app.notifications.whatsapp.app-secret:}") String metaAppSecret,
        @Value("${app.notifications.sms.auth-token:}") String twilioAuthToken) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.monitoring = monitoring;
        this.metaAppSecret = metaAppSecret;
        this.twilioAuthToken = twilioAuthToken;
    }

    public boolean validSignature(String provider, String signature,
        String rawPayload, String requestUrl, Map<String, String[]> parameters) {
        if (!StringUtils.hasText(signature)) return false;
        if ("META".equals(provider)) {
            return validMetaSignature(signature, rawPayload);
        }
        if ("TWILIO".equals(provider)) {
            return validTwilioSignature(signature, requestUrl, parameters);
        }
        return false;
    }

    @Transactional
    public Map<String, Object> process(String provider, String rawPayload,
        boolean signatureValid) {
        String normalizedProvider = provider.toUpperCase();
        String eventId = eventIdFallback(rawPayload);
        try {
            WebhookEvent event = parseEvent(normalizedProvider, rawPayload);
            eventId = event.eventId();
            String payloadHash = sha256(rawPayload);
            int inserted = jdbc.update("""
                INSERT INTO auralife.notification_webhook_events(
                    provider,event_id,provider_message_id,event_type,
                    received_at,processing_status,processing_attempts,
                    payload_hash,signature_valid,payload
                ) VALUES (?, ?, ?, ?, now(), 'PENDING', 1, ?, ?, ?::jsonb)
                ON CONFLICT (provider,event_id) DO NOTHING
                """, normalizedProvider, event.eventId(), event.providerMessageId(),
                event.eventType(), payloadHash, signatureValid, event.payloadJson());
            if (inserted == 0) {
                jdbc.update("""
                    UPDATE auralife.notification_webhook_events
                    SET processing_status='DUPLICATE',
                        processing_attempts=processing_attempts+1,
                        updated_at=now()
                    WHERE provider=? AND event_id=?
                    """, normalizedProvider, event.eventId());
                return Map.of("status", "DUPLICATE", "eventId", event.eventId());
            }
            if (!signatureValid) {
                failWebhook(normalizedProvider, event.eventId(),
                    "Invalid webhook signature.");
                return Map.of("status", "REJECTED", "eventId", event.eventId());
            }

            processDelivery(normalizedProvider, event);
            jdbc.update("""
                UPDATE auralife.notification_webhook_events
                SET processing_status='PROCESSED',processing_attempts=1,
                    error_details=NULL,updated_at=now()
                WHERE provider=? AND event_id=?
                """, normalizedProvider, event.eventId());
            monitoring.recordProviderHealth(providerName(normalizedProvider),
                channelForProvider(normalizedProvider), "HEALTHY", 0L, true,
                Map.of("webhookEventId", event.eventId()));
            return Map.of("status", "PROCESSED", "eventId", event.eventId());
        } catch (Exception exception) {
            jdbc.update("""
                UPDATE auralife.notification_webhook_events
                SET processing_status='FAILED',processing_attempts=processing_attempts+1,
                    error_details=?,updated_at=now()
                WHERE provider=? AND event_id=?
                """, exception.getMessage(), normalizedProvider, eventId);
            return Map.of("status", "FAILED", "eventId", eventId,
                "error", exception.getMessage());
        }
    }

    private void processDelivery(String provider, WebhookEvent event) {
        String status = switch (event.eventType().toLowerCase()) {
            case "read" -> "READ";
            case "delivered" -> "DELIVERED";
            case "sent" -> "SENT";
            case "failed", "undelivered" -> "FAILED";
            default -> "SENT";
        };
        String providerErrorCode = event.providerErrorCode();
        String failureReason = event.failureReason();
        int updated = jdbc.update("""
            UPDATE auralife.notification_deliveries
            SET status=?,
                provider_message_id=COALESCE(provider_message_id,?),
                provider=?,
                provider_response_status=?,
                provider_response_category=?,
                provider_error_code=?,
                provider_response=?,
                provider_received_at=now(),
                delivery_receipt=?::jsonb,
                delivered_at=CASE WHEN ?='DELIVERED' THEN now() ELSE delivered_at END,
                read_at=CASE WHEN ?='READ' THEN now() ELSE read_at END,
                last_error=CASE WHEN ?='FAILED' THEN ? ELSE NULL END,
                failure_category=CASE WHEN ?='FAILED' THEN 'PROVIDER_REJECTION' ELSE NULL END,
                retry_status=CASE WHEN ?='FAILED' THEN 'PENDING' ELSE NULL END,
                updated_at=now()
            WHERE provider_message_id=?
            """, status, event.providerMessageId(), providerName(provider),
            event.eventType().toUpperCase(),
            "FAILED".equals(status) ? "ERROR" : "SUCCESS",
            providerErrorCode, event.payloadJson(), event.payloadJson(),
            status, status, status, failureReason,
            status, status, event.providerMessageId());
        if (updated == 0) {
            throw new IllegalStateException(
                "Notification delivery was not found for provider message.");
        }
    }

    private void failWebhook(String provider, String eventId, String error) {
        jdbc.update("""
            UPDATE auralife.notification_webhook_events
            SET processing_status='FAILED',processing_attempts=1,
                error_details=?,updated_at=now()
            WHERE provider=? AND event_id=?
            """, error, provider, eventId);
    }

    private WebhookEvent parseEvent(String provider, String rawPayload) throws Exception {
        if ("META".equals(provider)) return parseMeta(rawPayload);
        if ("TWILIO".equals(provider)) return parseTwilio(rawPayload);
        throw new IllegalArgumentException("Unsupported notification webhook provider.");
    }

    private WebhookEvent parseMeta(String rawPayload) {
        JsonNode root = json(rawPayload);
        for (JsonNode entry : root.path("entry")) {
            for (JsonNode change : entry.path("changes")) {
                JsonNode value = change.path("value");
                for (JsonNode status : value.path("statuses")) {
                    String messageId = status.path("id").asString(null);
                    String eventType = status.path("status").asString(null);
                    String timestamp = status.path("timestamp").asString(null);
                    if (!StringUtils.hasText(messageId)
                        || !StringUtils.hasText(eventType)) continue;
                    String eventId = messageId + ":" + eventType + ":"
                        + (StringUtils.hasText(timestamp) ? timestamp : eventIdFallback(rawPayload));
                    JsonNode error = status.path("errors").isArray()
                        && status.path("errors").size() > 0
                        ? status.path("errors").get(0) : null;
                    String errorCode = error == null
                        ? null : error.path("code").asString(null);
                    String failureReason = error == null
                        ? null : error.path("title").asString(null);
                    return new WebhookEvent(eventId, messageId, eventType,
                        status.toString(), errorCode, failureReason);
                }
            }
        }
        throw new IllegalArgumentException("Meta webhook did not contain a status.");
    }

    private WebhookEvent parseTwilio(String rawPayload) throws Exception {
        Map<String, String> values = parseForm(rawPayload);
        String messageId = values.get("SmsSid");
        String eventType = values.get("MessageStatus");
        String timestamp = values.get("Timestamp");
        if (!StringUtils.hasText(messageId) || !StringUtils.hasText(eventType)) {
            throw new IllegalArgumentException(
                "Twilio webhook did not contain a message status.");
        }
        String eventId = messageId + ":" + eventType + ":"
            + (StringUtils.hasText(timestamp) ? timestamp : eventIdFallback(rawPayload));
        return new WebhookEvent(eventId, messageId, eventType,
            objectMapper.writeValueAsString(values), null, values.get("ErrorMessage"));
    }

    private boolean validMetaSignature(String signature, String rawPayload) {
        if (!StringUtils.hasText(metaAppSecret)) return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(metaAppSecret.getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"));
            byte[] expected = mac.doFinal(rawPayload.getBytes(StandardCharsets.UTF_8));
            String actual = signature.startsWith("sha256=")
                ? signature.substring("sha256=".length()) : "";
            return MessageDigest.isEqual(hex(expected).getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
        } catch (Exception exception) {
            return false;
        }
    }

    private boolean validTwilioSignature(String signature, String requestUrl,
        Map<String, String[]> parameters) {
        if (!StringUtils.hasText(twilioAuthToken)) return false;
        try {
            StringBuilder data = new StringBuilder(requestUrl);
            TreeMap<String, String[]> sorted = new TreeMap<>(parameters);
            for (Map.Entry<String, String[]> entry : sorted.entrySet()) {
                data.append(entry.getKey());
                for (String value : entry.getValue()) data.append(value);
            }
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(twilioAuthToken.getBytes(StandardCharsets.UTF_8),
                "HmacSHA1"));
            String expected = Base64.getEncoder().encodeToString(
                mac.doFinal(data.toString().getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
        } catch (Exception exception) {
            return false;
        }
    }

    private Map<String, String> parseForm(String rawPayload) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String pair : rawPayload.split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts.length != 2) continue;
            values.put(URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
                URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
        }
        return values;
    }

    private JsonNode json(String value) {
        try {
            return objectMapper.readTree(value);
        } catch (Exception exception) {
            throw new IllegalArgumentException("Invalid notification webhook JSON.", exception);
        }
    }

    private String eventIdFallback(String rawPayload) {
        return sha256(rawPayload);
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));
            return hex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    private String hex(byte[] bytes) {
        StringBuilder output = new StringBuilder();
        for (byte value : bytes) {
            output.append(String.format("%02x", value));
        }
        return output.toString();
    }

    private String providerName(String provider) {
        return "META".equals(provider) ? "META_CLOUD_API" : "TWILIO";
    }

    private String channelForProvider(String provider) {
        return "META".equals(provider) ? "WHATSAPP" : "SMS";
    }

    private record WebhookEvent(String eventId, String providerMessageId,
        String eventType, String payloadJson, String providerErrorCode,
        String failureReason) {
    }
}
