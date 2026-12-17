package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.auralife.api.dto.DraftSaveRequest;
import com.auralife.api.entity.Customer;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.CustomerRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class FormDraftServiceTests {
    @Mock private JdbcTemplate jdbc;
    @Mock private CustomerRepository customers;

    private FormDraftService service;
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new FormDraftService(jdbc, customers, new ObjectMapper());
    }

    @Test
    void rejectsSecretsNestedInDraftPayload() {
        ApiException exception = assertThrows(ApiException.class, () -> service.save(
            userId,
            List.of("CUSTOMER"),
            new DraftSaveRequest("customer.support", null, 0,
                Map.of("message", Map.of("accessToken", "do-not-store")))));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsDraftsLargerThanTheSupportedLimit() {
        ApiException exception = assertThrows(ApiException.class, () -> service.save(
            userId,
            List.of("CUSTOMER"),
            new DraftSaveRequest("customer.support", null, 0,
                Map.of("message", "x".repeat(32_769)))));

        assertEquals("DRAFT_TOO_LARGE", exception.getCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    void staleDraftVersionReturnsConflictInsteadOfOverwriting() {
        when(jdbc.queryForList(contains("ON CONFLICT"), any(Object[].class)))
            .thenReturn(List.of());

        ApiException exception = assertThrows(ApiException.class, () -> service.save(
            userId,
            List.of("CUSTOMER"),
            new DraftSaveRequest("customer.support", null, 3,
                Map.of("message", "A later edit"))));

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        assertEquals("DRAFT_VERSION_CONFLICT", exception.getCode());
    }

    @Test
    void customerCannotAssociateDraftWithAnotherCustomer() {
        UUID ownCustomerId = UUID.randomUUID();
        Customer customer = org.mockito.Mockito.mock(Customer.class);
        when(customer.getId()).thenReturn(ownCustomerId);
        when(customers.findByUserId(userId)).thenReturn(Optional.of(customer));

        ApiException exception = assertThrows(ApiException.class, () -> service.save(
            userId,
            List.of("CUSTOMER"),
            new DraftSaveRequest("customer.support", UUID.randomUUID(), 0,
                Map.of("message", "Private content"))));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatus());
        verifyNoInteractions(jdbc);
    }
}
