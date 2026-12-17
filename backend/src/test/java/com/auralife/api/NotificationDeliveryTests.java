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
        assertEquals("RETRY_PENDING", delivery.getStatus());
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
    void processingAttemptIsCountedOnceAcrossFailure() {
        NotificationDelivery delivery = new NotificationDelivery(
            null, "SMS", "REMINDER", "+919944352592",
            null, "Reminder", null, "sms:REMINDER:test");

        delivery.markProcessing();
        delivery.markFailure("Temporary provider failure");

        assertEquals("RETRY_PENDING", delivery.getStatus());
        assertEquals(1, delivery.getAttempts());
    }

    @Test
    void deliveryReceiptDistinguishesSentDeliveredAndRead() {
        NotificationDelivery delivery = new NotificationDelivery(
            null, "WHATSAPP", "REMINDER", "+919944352592",
            null, "Reminder", null, "whatsapp:REMINDER:receipt");

        delivery.markSent("wamid.sent");
        assertEquals("SENT", delivery.getStatus());
        delivery.markDelivered("wamid.sent");
        assertEquals("DELIVERED", delivery.getStatus());
        delivery.markRead("wamid.sent");
        assertEquals("READ", delivery.getStatus());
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
