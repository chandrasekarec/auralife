package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.auralife.api.dto.CustomerPortalSupportRequest;
import com.auralife.api.entity.Customer;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.CustomerRepository;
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
class CustomerPortalServiceTests {
    @Mock private JdbcTemplate jdbc;
    @Mock private CustomerRepository customers;
    @Mock private AuditTrailService audit;
    @Mock private ObjectMapper objectMapper;
    @Mock private BillingDocumentService billingDocuments;

    private CustomerPortalService service;
    private final UUID userId = UUID.randomUUID();
    private final UUID customerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new CustomerPortalService(jdbc, customers, audit, objectMapper, billingDocuments);
    }

    @Test
    void supportRequestIsBoundToCustomerFromAuthenticatedUser() {
        Customer customer = mock(Customer.class);
        when(customer.getId()).thenReturn(customerId);
        when(customers.findByUserId(userId)).thenReturn(Optional.of(customer));
        when(jdbc.queryForMap(contains("FROM auralife.customer_support_requests"),
            any(UUID.class), any(UUID.class))).thenAnswer(invocation -> {
                return Map.of("id", invocation.getArgument(1), "customer_id", invocation.getArgument(2));
            });

        Map<String, Object> created = service.createSupportRequest(userId,
            new CustomerPortalSupportRequest("GENERAL", "Help", "Please contact me.", null));

        assertEquals(customerId, created.get("customer_id"));
        verify(jdbc).update(contains("INSERT INTO auralife.customer_support_requests"),
            any(UUID.class), eq(customerId), isNull(), eq("GENERAL"), eq("Help"), eq("Please contact me."));
        verify(audit).record(eq(userId), eq("CUSTOMER_SUPPORT_REQUEST_CREATED"),
            eq("CUSTOMER_SUPPORT_REQUEST"), any(UUID.class), isNull(), anyMap(), isNull(),
            eq("SUCCESS"), isNull(), isNull(), isNull());
    }

    @Test
    void supportRequestRequiresCustomerProfileAndDoesNotQueryUsingClientIdentity() {
        when(customers.findByUserId(userId)).thenReturn(Optional.empty());

        assertThrows(ApiException.class, () -> service.createSupportRequest(userId,
            new CustomerPortalSupportRequest("GENERAL", "Help", "Please contact me.", null)));

        verify(jdbc, org.mockito.Mockito.never()).update(anyString(), any(Object[].class));
    }
}
