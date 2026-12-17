package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.auralife.api.repository.AppointmentRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class FreeTrialBookingServiceTests {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final BookingAvailabilityService availability = mock(BookingAvailabilityService.class);
    private final FreeTrialBookingService service = new FreeTrialBookingService(
        jdbc, availability, mock(AppointmentRepository.class), mock(NotificationService.class));

    @Test
    void trialAvailabilityUsesTheConfiguredDuration() {
        LocalDate date = LocalDate.of(2026, 12, 17);
        when(jdbc.queryForObject(anyString(), eq(Integer.class))).thenReturn(35);
        when(availability.publicAvailability(null, date, date, 35)).thenReturn(List.of());

        assertTrue(service.availability(null, date, date).isEmpty());

        verify(availability).publicAvailability(null, date, date, 35);
    }

    @Test
    void previousFreeTrialBookingMarksTheCustomerIneligible() {
        UUID customerId = UUID.randomUUID();
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(customerId))).thenReturn(1);

        assertTrue(service.eligibilityUsed(customerId));
        verify(jdbc).queryForObject(
            org.mockito.ArgumentMatchers.contains("booking_type='FREE_TRIAL'"),
            eq(Integer.class), eq(customerId));
    }
}
