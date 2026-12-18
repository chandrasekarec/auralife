package com.auralife.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auralife.api.dto.InvoiceAdjustmentRequest;
import com.auralife.api.dto.InvoiceCreateRequest;
import com.auralife.api.dto.LedgerPaymentRequest;
import com.auralife.api.dto.RefundRequest;
import com.auralife.api.entity.PaymentMethod;
import com.auralife.api.service.AdminWorkspaceService;
import com.auralife.api.service.BillingService;
import com.auralife.api.service.ClinicalJourneyAnalyticsService;
import com.auralife.api.service.HolidayManagementService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataAccessException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class PostgresMigrationTests {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private BillingService billing;

    @Autowired
    private ClinicalJourneyAnalyticsService clinicalAnalytics;

    @Autowired
    private AdminWorkspaceService adminWorkspace;

    @Autowired
    private HolidayManagementService holidayManagement;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add(
            "app.security.jwt-secret-base64",
            () -> "dGVzdC1vbmx5LWtleS1tYXRlcmlhbC1mb3ItdGVzdHMtMzItYnl0ZXMh"
        );
    }

    @Test
    void migrationsRunAndCreateApplicationSchema() {
        Integer roleCount = jdbcTemplate.queryForObject("select count(*) from auralife.roles", Integer.class);
        Integer migrationCount = jdbcTemplate.queryForObject(
            "select count(*) from auralife.flyway_schema_history where success = true",
            Integer.class
        );
        Integer auditTaxonomyMigration = jdbcTemplate.queryForObject("""
            SELECT count(*) FROM auralife.flyway_schema_history
            WHERE version='84' AND success=true
            """, Integer.class);
        Integer auditTrailReconciliationMigration = jdbcTemplate.queryForObject("""
            SELECT count(*) FROM auralife.flyway_schema_history
            WHERE version='35.1' AND success=true
            """, Integer.class);
        Integer lifecycleReasonColumn = jdbcTemplate.queryForObject("""
            SELECT count(*) FROM information_schema.columns
            WHERE table_schema='auralife' AND table_name='record_lifecycle_history'
              AND column_name='reason'
            """, Integer.class);
        Integer internalReportGuard = jdbcTemplate.queryForObject("""
            SELECT count(*) FROM pg_trigger
            WHERE tgname='trg_reject_locked_dual_pdf_report' AND NOT tgisinternal
            """, Integer.class);
        Integer freeTrialColumns = jdbcTemplate.queryForObject("""
            SELECT count(*) FROM information_schema.columns
            WHERE table_schema='auralife' AND table_name='appointments'
              AND column_name IN ('trial_primary_concern','trial_special_instructions',
                'trial_duration_minutes','trial_override_reason','trial_language')
            """, Integer.class);
        Integer freeTrialGuards = jdbcTemplate.queryForObject("""
            SELECT count(*) FROM pg_trigger
            WHERE tgname IN ('trg_invoices_no_free_trial','trg_payments_no_free_trial')
              AND NOT tgisinternal
            """, Integer.class);
        assertTrue(roleCount != null && roleCount >= 3);
        assertTrue(migrationCount != null && migrationCount >= 11);
        assertEquals(1, auditTaxonomyMigration);
        assertEquals(1, auditTrailReconciliationMigration);
        assertEquals(1, lifecycleReasonColumn);
        assertEquals(1, internalReportGuard);
        assertEquals(5, freeTrialColumns);
        assertEquals(2, freeTrialGuards);
    }

    @Test
    @Transactional
    void auditTrailMigrationRedactsValuesAndRejectsMutation() {
        UUID auditId = jdbcTemplate.queryForObject("""
            INSERT INTO auralife.audit_logs(action,resource_type,metadata)
            VALUES ('CUSTOMER_PROFILE_UPDATED','CUSTOMER',
                '{"password":"private","phone":"9876543210","email":"person@example.com"}'::jsonb)
            RETURNING id
            """, UUID.class);

        Map<String, Object> saved = jdbcTemplate.queryForMap("""
            SELECT action_type,description,metadata->>'password' AS password,
                metadata->>'phone' AS phone,metadata->>'email' AS email
            FROM auralife.audit_logs WHERE id=?
            """, auditId);
        assertEquals("UPDATE", saved.get("action_type"));
        assertEquals("Customer Profile Updated", saved.get("description"));
        assertEquals("[REDACTED]", saved.get("password"));
        assertEquals("****3210", saved.get("phone"));
        assertEquals("p***@example.com", saved.get("email"));

        String classifiedAction = jdbcTemplate.queryForObject("""
            INSERT INTO auralife.audit_logs(
                action, action_type, resource_type, previous_value, new_value)
            VALUES ('CASE_STATUS_APPROVED', 'APPROVE', 'CASE_EPISODE',
                '{"status":"PENDING"}'::jsonb, '{"status":"APPROVED"}'::jsonb)
            RETURNING action_type
            """, String.class);
        assertEquals("APPROVE", classifiedAction);

        assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
            "UPDATE auralife.audit_logs SET action='ALTERED' WHERE id=?", auditId));
    }

    @Test
    void voiceFeedbackLifecycleMigrationAddsRetentionAuditAndImmutableAudioGuard() {
        Integer lifecycleColumns = jdbcTemplate.queryForObject("""
            SELECT count(*) FROM information_schema.columns
            WHERE table_schema='auralife' AND table_name='voice_feedback'
              AND column_name IN ('submitted_by_user_id','submitted_by_role',
                'recording_duration_seconds','transcription_attempts',
                'transcription_claim_token','deleted_at','audio_retention_expired_at')
            """, Integer.class);
        Integer immutableAudioTrigger = jdbcTemplate.queryForObject("""
            SELECT count(*) FROM pg_trigger
            WHERE tgname='trg_voice_feedback_audio_immutable' AND NOT tgisinternal
            """, Integer.class);
        String retentionDays = jdbcTemplate.queryForObject("""
            SELECT value FROM auralife.practice_settings
            WHERE key='voice_feedback_audio_retention_days'
            """, String.class);

        assertEquals(7, lifecycleColumns);
        assertEquals(1, immutableAudioTrigger);
        assertEquals("0", retentionDays);
    }

    @Test
    void maintenancePackagesUseConfigurableRulesAndCompletionConsumption() {
        Integer packageTypeCount = jdbcTemplate.queryForObject("""
            SELECT count(*) FROM auralife.maintenance_package_sequence
            WHERE package_type IN ('4_SESSION','3_SESSION','2_SESSION','CUSTOM')
            """, Integer.class);
        Integer packageEventTable = jdbcTemplate.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema='auralife' AND table_name='maintenance_package_events'
            """, Integer.class);
        Integer consumptionTrigger = jdbcTemplate.queryForObject("""
            SELECT count(*) FROM pg_trigger
            WHERE tgname='trg_maintenance_session_consumption' AND NOT tgisinternal
            """, Integer.class);

        assertEquals(4, packageTypeCount);
        assertEquals(1, packageEventTable);
        assertEquals(1, consumptionTrigger);
    }

    @Test
    void clinicalAnalyticsQueriesExistingProgressAndFeedbackTables() {
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
        Map<String,Object> analytics = clinicalAnalytics.clinical(
            today.minusDays(30), today, null, null, null, null,
            null, null, null, null, null, 0, 20
        );

        assertTrue(analytics.containsKey("summary"));
        assertTrue(analytics.containsKey("caseStatusDistribution"));
        assertTrue(analytics.containsKey("sessionDocumentation"));
        assertTrue(analytics.containsKey("sessionProgressTrend"));
        assertTrue(analytics.containsKey("monthlyCaseActivity"));
        assertTrue(analytics.containsKey("feedbackTrends"));
        assertTrue(analytics.containsKey("insights"));
    }

    @Test
    void healerAssignmentDashboardSupportsUnfilteredNullParameters() {
        Map<String,Object> dashboard = adminWorkspace.healerAssignmentDashboard(
            null, null, null, null, null, null);

        assertTrue(dashboard.containsKey("assignments"));
    }

    @Test
    void holidayListSupportsUnfilteredNullParameters() {
        assertTrue(holidayManagement.list(null, null, null, null, null, null).isEmpty());
    }

    @Test
    void journeySessionEngagementAggregationRunsOnPostgres() {
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));

        Map<String,Object> analytics = clinicalAnalytics.journey(today.minusDays(30), today);

        assertTrue(analytics.containsKey("sessionEngagement"));
        assertTrue(((Map<?,?>) analytics.get("sessionEngagement")).containsKey("average_gap_days"));
    }

    @Test
    @Transactional
    void billingFlowPreservesCaseTotalsAcrossPaymentsRefundsAndAdjustments() {
        UUID actor = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID caseId = UUID.randomUUID();
        jdbcTemplate.update("""
            INSERT INTO auralife.users(id,email,email_normalized,password_hash,status)
            VALUES (?, ?, ?, 'hash', 'ACTIVE')
            """, actor, "billing-test@example.com", "billing-test@example.com");
        jdbcTemplate.update("""
            INSERT INTO auralife.customers(id,full_name,phone_e164)
            VALUES (?, 'Billing Test', '+919999999999')
            """, customerId);
        jdbcTemplate.update("""
            INSERT INTO auralife.case_episodes(id,customer_id,case_ref,title,status)
            VALUES (?, ?, 'CASE-BILLING-TEST', 'Billing Test Case', 'ACTIVE')
            """, caseId, customerId);

        UUID invoiceOne = createInvoice(customerId, caseId, actor, "First invoice", "100.00");
        UUID paymentOne = recordPayment(customerId, invoiceOne, actor, "40.00", "key-one");
        verifyPayment(paymentOne, actor, "BANK-ONE");
        UUID paymentTwo = recordPayment(customerId, invoiceOne, actor, "30.00", "key-two");
        verifyPayment(paymentTwo, actor, "BANK-TWO");

        UUID invoiceTwo = createInvoice(customerId, caseId, actor, "Second invoice", "50.00");
        UUID paymentThree = recordPayment(customerId, invoiceTwo, actor, "50.00", "key-three");
        verifyPayment(paymentThree, actor, "BANK-THREE");

        UUID refundId = (UUID) billing.requestRefund(
            new RefundRequest(paymentOne, new BigDecimal("10.00"), "Test partial refund", "ORIGINAL_METHOD"),
            actor
        ).get("id");
        billing.updateRefund(refundId, "PROCESSING", null, actor);
        billing.updateRefund(refundId, "COMPLETED", "REFUND-ONE", actor);
        billing.recordAdjustment(
            new InvoiceAdjustmentRequest(invoiceTwo, new BigDecimal("10.00"), "Test invoice adjustment"),
            actor
        );

        Map<String,Object> ledger = billing.customerLedger(customerId);
        assertEquals(new BigDecimal("160.00"), ledger.get("invoiced"));
        assertEquals(new BigDecimal("110.00"), ledger.get("paid"));
        assertEquals(new BigDecimal("10.00"), ledger.get("refund_total"));
        assertEquals(new BigDecimal("50.00"), ledger.get("outstanding"));
        assertTrue(ledger.get("lastPaymentDate") != null);

        Map<String,Object> ledgerPage = billing.ledger(
            0, 100, null, null, customerId.toString(), null, null
        );
        @SuppressWarnings("unchecked")
        List<Map<String,Object>> transactions =
            (List<Map<String,Object>>) ledgerPage.get("content");
        Map<String,Object> invoiceCharge = transactions.stream()
            .filter(row -> invoiceTwo.equals(row.get("transactionId"))
                && "INVOICE_CHARGE".equals(row.get("type")))
            .findFirst().orElseThrow();
        assertEquals(new BigDecimal("50.00"), invoiceCharge.get("debit"));
        List<Map<String,Object>> receivableAdjustments = transactions.stream()
            .filter(row -> "RECEIVABLE_ADJUSTMENT".equals(row.get("type")))
            .toList();
        assertEquals(1, receivableAdjustments.size());
        assertEquals(new BigDecimal("10.00"), receivableAdjustments.get(0).get("debit"));
        assertEquals("Test invoice adjustment", receivableAdjustments.get(0).get("description"));

        @SuppressWarnings("unchecked")
        List<Map<String,Object>> caseSummaries = (List<Map<String,Object>>) ledger.get("caseSummaries");
        assertEquals(1, caseSummaries.size());
        assertEquals(new BigDecimal("160.00"), caseSummaries.get(0).get("billed"));
        assertEquals(new BigDecimal("110.00"), caseSummaries.get(0).get("paid"));
        assertEquals(new BigDecimal("50.00"), caseSummaries.get(0).get("outstanding"));
    }

    private UUID createInvoice(UUID customerId, UUID caseId, UUID actor, String description, String amount) {
        return (UUID) billing.createInvoice(
            new InvoiceCreateRequest(
                customerId, null, caseId, null, LocalDate.now(), LocalDate.now().plusDays(30),
                description,
                List.of(new InvoiceCreateRequest.Item(description, BigDecimal.ONE,
                    new BigDecimal(amount), BigDecimal.ZERO, BigDecimal.ZERO)),
                BigDecimal.ZERO, BigDecimal.ZERO
            ),
            actor
        ).get("id");
    }

    private UUID recordPayment(UUID customerId, UUID invoiceId, UUID actor, String amount, String key) {
        return (UUID) billing.recordPayment(
            new LedgerPaymentRequest(
                customerId, invoiceId, null, null, new BigDecimal(amount), PaymentMethod.UPI,
                "INR", "Test payment"
            ),
            actor, key
        ).get("id");
    }

    private void verifyPayment(UUID paymentId, UUID actor, String reference) {
        billing.verifyPayment(paymentId, reference, actor);
    }
}
