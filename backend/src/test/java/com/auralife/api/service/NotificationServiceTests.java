package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificationServiceTests {
    @Test
    void reminderIdempotencyIsStableForOneScheduleAndChangesAfterReschedule() {
        UUID appointmentId = UUID.randomUUID();
        Instant originalStart = Instant.parse("2026-12-20T08:00:00Z");
        Instant rescheduledStart = Instant.parse("2026-12-21T08:00:00Z");

        String originalKey = NotificationService.appointmentIdempotencyKey(
            "email", appointmentId, "REMINDER", originalStart);

        assertEquals(originalKey, NotificationService.appointmentIdempotencyKey(
            "email", appointmentId, "REMINDER", originalStart));
        assertNotEquals(originalKey, NotificationService.appointmentIdempotencyKey(
            "email", appointmentId, "REMINDER", rescheduledStart));
    }

    @Test
    void nonReminderIdempotencyDoesNotChangeWithScheduledTime() {
        UUID appointmentId = UUID.randomUUID();

        assertEquals(
            NotificationService.appointmentIdempotencyKey(
                "email", appointmentId, "CONFIRMATION", Instant.EPOCH),
            NotificationService.appointmentIdempotencyKey(
                "email", appointmentId, "CONFIRMATION", Instant.MAX));
    }
}
