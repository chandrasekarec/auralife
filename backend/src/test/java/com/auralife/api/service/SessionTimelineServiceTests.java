package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.auralife.api.entity.Customer;
import com.auralife.api.repository.CustomerRepository;
import com.auralife.api.repository.HealerRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class SessionTimelineServiceTests {
    @Mock private JdbcTemplate jdbc;
    @Mock private CustomerRepository customers;
    @Mock private HealerRepository healers;
    @Mock private EncryptedHealerNoteService encryptedNotes;
    @Mock private ObjectMapper mapper;
    @Mock private ReportExportService reportExport;

    private SessionTimelineService service;
    private UUID caseId;
    private UUID customerId;
    private UUID actorId;

    @BeforeEach
    void setUp() {
        service = new SessionTimelineService(
            jdbc, customers, healers, encryptedNotes, mapper, reportExport
        );
        caseId = UUID.randomUUID();
        customerId = UUID.randomUUID();
        actorId = UUID.randomUUID();
    }

    @Test
    void customerTimelineHidesPaymentEvents() {
        Customer customer = mock(Customer.class);
        when(customer.getId()).thenReturn(customerId);
        when(customers.findByUserId(actorId)).thenReturn(Optional.of(customer));
        mockRows();

        Map<String, Object> response = service.timeline(
            caseId, actorId, List.of("CUSTOMER"), 0, 25,
            "ALL", null, null, null, null, null
        );

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> content = (List<Map<String, Object>>) response.get("content");
        assertEquals(0, content.size());
    }

    @Test
    void adminTimelineIncludesPaymentEvents() {
        mockRows();

        Map<String, Object> response = service.timeline(
            caseId, actorId, List.of("ADMIN"), 0, 25,
            "ALL", null, null, null, null, null
        );

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> content = (List<Map<String, Object>>) response.get("content");
        assertEquals(1, content.size());
        assertEquals("PAYMENTS", content.get(0).get("category"));
    }

    private void mockRows() {
        Map<String, Object> episode = new LinkedHashMap<>();
        episode.put("id", caseId);
        episode.put("customer_id", customerId);
        episode.put("customer_name", "Customer");
        episode.put("case_ref", "CASE-1");
        episode.put("title", "Healing Case");
        episode.put("status", "ACTIVE");
        episode.put("start_date", null);
        episode.put("completion_date", null);
        episode.put("healer_id", null);
        episode.put("healer_name", null);
        episode.put("primary_concern", "Concern");
        episode.put("preferred_session_format", "DISTANCE");
        episode.put("preferred_language", "English");
        episode.put("healing_service", "Pranic Healing");

        Map<String, Object> payment = new LinkedHashMap<>();
        payment.put("id", UUID.randomUUID());
        payment.put("appointment_id", null);
        payment.put("amount", new BigDecimal("300.00"));
        payment.put("currency", "INR");
        payment.put("status", "PAID");
        payment.put("paid_at", OffsetDateTime.now());
        payment.put("created_at", OffsetDateTime.now());
        payment.put("payment_reference", "PAY-1");
        payment.put("receipt_number", "AL-RCP-1");

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0, String.class);
            if (sql.contains("SELECT ce.id, ce.customer_id, c.full_name AS customer_name")) {
                return List.of(episode);
            }
            if (sql.contains("FROM auralife.payments py")) {
                return List.of(payment);
            }
            return List.of();
        });
    }
}
