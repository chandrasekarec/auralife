package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.auralife.api.dto.HealerAvailabilityChangeRequest;
import com.auralife.api.entity.Healer;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.HealerRepository;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class HealerAvailabilityChangeServiceTests {
    private HealerRepository healers;
    private BookingAvailabilityService availability;
    private JdbcTemplate jdbc;
    private AuditTrailService audit;
    private HealerAvailabilityChangeService service;

    @BeforeEach
    void setUp() {
        healers = mock(HealerRepository.class);
        availability = mock(BookingAvailabilityService.class);
        jdbc = mock(JdbcTemplate.class);
        audit = mock(AuditTrailService.class);
        service = new HealerAvailabilityChangeService(healers, availability, jdbc, audit);
    }

    @Test
    void rejectsNonCanonicalDateSpecificTimeSlots() {
        UUID userId = UUID.randomUUID();
        Healer healer = mockActiveHealer(UUID.randomUUID());
        when(healers.findByUserId(userId)).thenReturn(Optional.of(healer));

        HealerAvailabilityChangeRequest request = new HealerAvailabilityChangeRequest(
            "DATE_SPECIFIC", LocalDate.now().toString(), false, 1, java.util.List.of("9:00"),
            null, null, null, null, null
        );

        ApiException error = assertThrows(ApiException.class, () -> service.createPayload(userId, request));
        assertEquals("INVALID_AVAILABILITY_TIME", error.getCode());
    }

    @Test
    void doesNotApplyAnAvailabilityRequestForAnotherHealer() {
        UUID submitter = UUID.randomUUID();
        UUID currentHealerId = UUID.randomUUID();
        Healer healer = mockActiveHealer(currentHealerId);
        when(healers.findByUserId(submitter)).thenReturn(Optional.of(healer));

        ApiException error = assertThrows(ApiException.class, () -> service.applyApproved(
            Map.of(
                "healerId", UUID.randomUUID().toString(),
                "changeType", "DATE_SPECIFIC",
                "date", LocalDate.now().toString(),
                "closeDate", true
            ),
            submitter,
            UUID.randomUUID()
        ));

        assertEquals("AVAILABILITY_REQUEST_OWNER_MISMATCH", error.getCode());
        verifyNoInteractions(availability, jdbc, audit);
    }

    @Test
    void rejectsSubmissionPayloadsThatClaimAnotherHealer() {
        UUID userId = UUID.randomUUID();
        Healer healer = mockActiveHealer(UUID.randomUUID());
        when(healers.findByUserId(userId)).thenReturn(Optional.of(healer));

        ApiException error = assertThrows(ApiException.class, () -> service.validateSubmissionPayload(
            userId,
            Map.of(
                "healerId", UUID.randomUUID().toString(),
                "changeType", "DATE_SPECIFIC",
                "date", LocalDate.now().toString(),
                "closeDate", true
            )
        ));

        assertEquals("AVAILABILITY_REQUEST_OWNER_MISMATCH", error.getCode());
    }

    private Healer mockActiveHealer(UUID id) {
        Healer healer = mock(Healer.class);
        when(healer.isActive()).thenReturn(true);
        when(healer.getId()).thenReturn(id);
        return healer;
    }
}
