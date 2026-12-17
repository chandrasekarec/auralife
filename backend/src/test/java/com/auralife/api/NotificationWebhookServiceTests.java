package com.auralife.api;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.auralife.api.service.NotificationMonitoringService;
import com.auralife.api.service.NotificationWebhookService;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

class NotificationWebhookServiceTests {
    @Test
    void validatesMetaWebhookSignature() throws Exception {
        NotificationWebhookService service = service("test-secret", "twilio-token");
        String payload = "{\"entry\":[]}";
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("test-secret".getBytes(StandardCharsets.UTF_8),
            "HmacSHA256"));
        byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        StringBuilder signature = new StringBuilder("sha256=");
        for (byte value : digest) {
            signature.append(String.format("%02x", value));
        }

        assertTrue(service.validSignature("META", signature.toString(),
            payload, "", Map.of()));
    }

    @Test
    void rejectsInvalidMetaWebhookSignature() {
        NotificationWebhookService service = service("test-secret", "twilio-token");

        assertFalse(service.validSignature("META", "sha256=invalid",
            "{\"entry\":[]}", "", Map.of()));
    }

    private NotificationWebhookService service(String metaSecret,
        String twilioToken) {
        return new NotificationWebhookService(mock(JdbcTemplate.class),
            new ObjectMapper(), mock(NotificationMonitoringService.class),
            metaSecret, twilioToken);
    }
}
