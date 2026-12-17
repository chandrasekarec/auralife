package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.auralife.api.entity.Customer;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.CustomerRepository;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class CustomerVoiceFeedbackIsolationTests {
    @Mock private JdbcTemplate jdbc;
    @Mock private CustomerRepository customers;
    @Mock private LocalWhisperTranscriptionService whisper;
    @Mock private AuditTrailService audit;

    @Test
    void reusedIdempotencyKeyDoesNotRevealAnotherCustomersFeedback() {
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID caseId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        Customer customer = mock(Customer.class);
        when(customer.getId()).thenReturn(customerId);
        when(customers.findByUserId(userId)).thenReturn(Optional.of(customer));
        when(jdbc.queryForObject(anyString(), eq(Boolean.class), eq("known-key"))).thenReturn(true);

        CustomerVoiceFeedbackService service =
            new CustomerVoiceFeedbackService(jdbc, customers, whisper, audit, false, 0);

        assertThrows(ApiException.class, () -> service.submit(
            userId,
            caseId,
            sessionId,
            "EN",
            true,
            "known-key",
            new MockMultipartFile("audio", "feedback.webm", "audio/webm", new byte[]{1, 2, 3})
        ));

        verify(jdbc).query(contains("idempotency_key=? AND customer_id=?"),
            org.mockito.ArgumentMatchers.<ResultSetExtractor<java.util.Map<String, Object>>>any(),
            eq("known-key"), eq(customerId));
    }

    @Test
    void customerHistoryExcludesPractitionerAuthoredVoiceNotes() {
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        Customer customer = mock(Customer.class);
        when(customer.getId()).thenReturn(customerId);
        when(customers.findByUserId(userId)).thenReturn(Optional.of(customer));
        when(jdbc.queryForList(contains("vf.submitted_by_role='CUSTOMER'"), eq(customerId)))
            .thenReturn(List.of());

        CustomerVoiceFeedbackService service =
            new CustomerVoiceFeedbackService(jdbc, customers, whisper, audit, false, 0);

        service.own(userId);

        verify(jdbc).queryForList(contains("vf.submitted_by_role='CUSTOMER'"), eq(customerId));
    }
}
