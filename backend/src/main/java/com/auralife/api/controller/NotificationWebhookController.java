package com.auralife.api.controller;

import com.auralife.api.service.NotificationWebhookService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/webhooks/notifications")
public class NotificationWebhookController {
    private final NotificationWebhookService webhooks;

    public NotificationWebhookController(NotificationWebhookService webhooks) {
        this.webhooks = webhooks;
    }

    @PostMapping("/{provider}")
    public ResponseEntity<Map<String, Object>> webhook(
        @PathVariable String provider,
        @RequestBody String rawPayload,
        @RequestHeader(value = "X-Hub-Signature-256", required = false)
            String metaSignature,
        @RequestHeader(value = "X-Twilio-Signature", required = false)
            String twilioSignature,
        HttpServletRequest request
    ) {
        String normalizedProvider = provider.toUpperCase();
        String signature = "META".equals(normalizedProvider)
            ? metaSignature : twilioSignature;
        boolean valid = webhooks.validSignature(normalizedProvider, signature,
            rawPayload, request.getRequestURL().toString(),
            request.getParameterMap());
        Map<String, Object> result = webhooks.process(normalizedProvider,
            rawPayload, valid);
        if ("REJECTED".equals(result.get("status"))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(result);
        }
        if ("FAILED".equals(result.get("status"))) {
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(result);
        }
        return ResponseEntity.ok(result);
    }
}
