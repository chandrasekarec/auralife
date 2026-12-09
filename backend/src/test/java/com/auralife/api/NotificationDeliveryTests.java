package com.auralife.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.auralife.api.entity.NotificationDelivery;
import org.junit.jupiter.api.Test;

class NotificationDeliveryTests {
    @Test
    void failureRetriesThenReachesTerminalFailure() {
        NotificationDelivery delivery = new NotificationDelivery(
            null, "EMAIL", "CONFIRMATION", "client@example.test",
            "Confirmed", "text", "<p>text</p>", "email:CONFIRMATION:test");

        delivery.markFailure("Temporary provider failure");
        assertEquals("QUEUED", delivery.getStatus());
        assertEquals(1, delivery.getAttempts());

        for (int index = 0; index < 4; index++) {
            delivery.markFailure("Temporary provider failure");
        }

        assertEquals("FAILED", delivery.getStatus());
        assertEquals(5, delivery.getAttempts());
        assertEquals("Temporary provider failure", delivery.getLastError());
    }

    @Test
    void sentDeliveryClearsFailureAndRecordsMessageId() {
        NotificationDelivery delivery = new NotificationDelivery(
            null, "WHATSAPP", "REMINDER", "+919944352592",
            null, "Reminder", null, "whatsapp:REMINDER:test");

        delivery.markFailure("Initial failure");
        delivery.markSent("wamid.test");

        assertEquals("SENT", delivery.getStatus());
        assertEquals("wamid.test", delivery.getProviderMessageId());
        assertNull(delivery.getLastError());
    }

    @Test
    void manualRetryResetsTheDeliveryForProcessing() {
        NotificationDelivery delivery = new NotificationDelivery(
            null, "EMAIL", "CANCELLATION", "client@example.test",
            "Cancelled", "text", "<p>text</p>", "email:CANCELLATION:test");
        delivery.markFailure("Failure");

        delivery.resetForRetry();

        assertEquals("QUEUED", delivery.getStatus());
        assertEquals(0, delivery.getAttempts());
        assertNull(delivery.getLastError());
    }
}
