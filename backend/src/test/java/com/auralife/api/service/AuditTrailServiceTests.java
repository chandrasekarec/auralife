package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class AuditTrailServiceTests {
    private final AuditTrailService service = new AuditTrailService(null, new ObjectMapper());

    @Test
    void masksSensitiveValuesRecursivelyBeforeWritingAuditRecords() {
        String oldValues = service.json(
            Map.of("contact", List.of(Map.of("phone", "9876543210", "email", "person@example.com")),
                "password", "private-password", "address", Map.of("line1", "Confidential"),
                "customerName", "Customer Person", "bankAccountNumber", "123456789012"));

        assertFalse(oldValues.contains("9876543210"));
        assertFalse(oldValues.contains("person@example.com"));
        assertFalse(oldValues.contains("private-password"));
        assertFalse(oldValues.contains("Confidential"));
        assertFalse(oldValues.contains("Customer Person"));
        assertFalse(oldValues.contains("123456789012"));
        assertTrue(oldValues.contains("[REDACTED]"));
    }

    @Test
    void categorizesTheRequestedBusinessAndSecurityActions() {
        assertEquals("STATUS_CHANGE", service.actionType("CASE_STATUS_UPDATED"));
        assertEquals("APPROVE", service.actionType("CASE_STATUS_APPROVED"));
        assertEquals("CREATE", service.actionType("APPROVAL_DRAFT_CREATED"));
        assertEquals("UNASSIGN", service.actionType("HEALER_UNASSIGNED"));
        assertEquals("LOGIN", service.actionType("LOGIN_FAILED"));
        assertEquals("LOGOUT", service.actionType("LOGOUT_SUCCESS"));
        assertEquals("EXPORT", service.actionType("AUDIT_TRAIL_EXPORTED"));
        assertEquals("EXPORT", service.actionType("DUAL_PDF_REPORT_GENERATED"));
        assertEquals("VIEW", service.actionType("AUDIT_TRAIL_VIEWED"));
    }

    @Test
    void redactsContactDetailsAndCredentialsFromFreeTextReasons() {
        String cleaned = service.cleanReason(
            "Call person@example.com at 9876543210; Bearer abc123 password=hidden");

        assertFalse(cleaned.contains("person@example.com"));
        assertFalse(cleaned.contains("9876543210"));
        assertFalse(cleaned.contains("abc123"));
        assertFalse(cleaned.contains("hidden"));
    }
}
