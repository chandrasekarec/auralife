package com.auralife.api.service;

import com.auralife.api.dto.CustomReportGenerateRequest;
import com.auralife.api.dto.CustomReportConfigurationRequest;
import com.auralife.api.dto.CustomReportRequest;
import com.auralife.api.dto.ReportFilters;
import com.auralife.api.dto.ReportGenerateRequest;
import com.auralife.api.dto.ReportScheduleRequest;
import com.auralife.api.dto.ReportScheduleUpdateRequest;
import com.auralife.api.exception.ApiException;
import com.auralife.api.service.ReportExportService.ReportColumn;
import com.auralife.api.service.ReportExportService.ReportDocument;
import com.auralife.api.service.ReportExportService.ReportFile;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class ReportCentreService {
    private static final Logger LOGGER = LoggerFactory.getLogger(ReportCentreService.class);
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final int PREVIEW_SIZE = 100;
    private static final int EXPORT_SIZE = 100000;
    private static final String REPORT_FILTERS_MARKER = "/* REPORT_FILTERS */";
    private static final Set<String> FORMATS = Set.of("CSV", "EXCEL", "PDF");
    private static final Set<String> FREQUENCIES = Set.of(
        "DAILY", "WEEKLY", "MONTHLY", "QUARTERLY", "ANNUAL");
    private static final Map<String, ReportDefinition> REPORTS = new LinkedHashMap<>();
    private static final List<ReportCard> CARDS = List.of(
        new ReportCard("TOTAL_CUSTOMERS", "Total Customers", "Customers",
            "Complete customer directory and registration history.", "totalCustomers"),
        new ReportCard("CUSTOMER_PROFILES", "Customer Profiles", "Customers",
            "Authorized customer profile details and contact preferences.", "customerProfiles"),
        new ReportCard("ACTIVE_CUSTOMERS", "Active Customers", "Customers",
            "Customers currently marked active.", "activeCustomers"),
        new ReportCard("HEALING_EPISODES", "Healing Cases / Episodes", "Clinical",
            "Episode-wise healing case history and current status.", "healingEpisodes"),
        new ReportCard("INITIAL_ASSESSMENTS", "Initial Assessments", "Clinical",
            "Current baseline assessments and persisted assessment payloads.", "initialAssessments"),
        new ReportCard("BOOKINGS", "Booking & Appointment", "Scheduling",
            "Booking requests, confirmations, cancellations and reschedules.", "bookings"),
        new ReportCard("SESSION_COMPLETION", "Session Completion", "Sessions",
            "Completed, pending, missed and rescheduled therapy sessions.", "completedSessions"),
        new ReportCard("HEALER_PERFORMANCE", "Healer Performance", "Team",
            "Assigned case, session, completion and workload statistics.", "activeHealers"),
        new ReportCard("HEALER_ASSIGNMENTS", "Healer Assignments", "Team",
            "Case assignment history, status, dates and operational notes.", "healerAssignments"),
        new ReportCard("HEALER_AVAILABILITY", "Healer Availability", "Team",
            "Daily healer capacity, time slots and availability status.", "healerAvailability"),
        new ReportCard("CUSTOMER_PROGRESS", "Customer Progress", "Clinical",
            "Healing progress summaries and customer-reported feedback.", "activeCases"),
        new ReportCard("COMMUNICATION", "Customer Communication", "Communication",
            "Email and WhatsApp activity, delivery and follow-up records.", "communications"),
        new ReportCard("PACKAGES", "Package & Subscription", "Packages",
            "Healing plan and package status history.", "packages"),
        new ReportCard("PAYMENTS", "Payment & Revenue", "Financial",
            "Collected payment transactions and revenue records.", "payments"),
        new ReportCard("REVENUE_ANALYTICS", "Revenue Analytics", "Financial",
            "Monthly gross revenue, refunds and net revenue analytics.", "revenuePeriods"),
        new ReportCard("OUTSTANDING", "Outstanding Payments", "Financial",
            "Unpaid invoice balances and outstanding receivables.", "outstanding"),
        new ReportCard("REFUNDS", "Refund", "Financial",
            "Refund requests and completed refunds.", "refunds"),
        new ReportCard("EXPENSES", "Expense & Profitability", "Financial",
            "Expense records and profitability inputs.", "expenses"),
        new ReportCard("HEALER_PAYOUTS", "Healer Payouts", "Financial",
            "Healer payout periods, adjustments, deductions and payment status.", "healerPayouts"),
        new ReportCard("FEEDBACK", "Customer Feedback", "Experience",
            "Voice, portal and customer feedback history.", "feedback"),
        new ReportCard("DOCUMENTATION", "Practitioner Documentation", "Clinical",
            "Approved and shared practitioner documentation.", "documentation"),
        new ReportCard("AUDIT_LOGS", "Reports & Audit Logs", "Security",
            "Authorized administrative audit trail and report activity.", "auditLogs")
    );

    static {
        addReport(new ReportDefinition(
            "TOTAL_CUSTOMERS", "Total Customers", "Customers", false,
            List.of(
                column("customer_id", "Customer ID"),
                column("customer_name", "Customer Name"),
                column("phone", "Phone"),
                column("email", "Email"),
                column("status", "Status"),
                column("registration_source", "Registration Source"),
                column("verification_status", "Verification Status"),
                column("registration_date", "Registration Date", true, false)
            ),
            """
            SELECT c.id AS customer_id,c.full_name AS customer_name,c.phone_e164 AS phone,
                   c.guest_email AS email,c.customer_status AS status,
                   c.registration_source,c.verification_status,c.created_at AS registration_date
            FROM auralife.customers c
            """,
            "registration_date DESC, customer_name ASC",
            "c.created_at", true,
            "c.id", null, "c.id", null, null, null, null, "c.customer_status",
            "c.user_id = ?",
            """
            AND EXISTS (
              SELECT 1 FROM (
                SELECT a.customer_id,h.user_id FROM auralife.appointments a
                JOIN auralife.healers h ON h.id=a.healer_id
                UNION ALL
                SELECT ce.customer_id,h.user_id FROM auralife.case_episodes ce
                JOIN auralife.healers h ON h.id=ce.healer_id
              ) assigned
              WHERE assigned.customer_id=c.id AND assigned.user_id=?
            )
            """,
            null
        ));
        addReport(new ReportDefinition(
            "CUSTOMER_PROFILES", "Customer Profiles", "Customers", false,
            List.of(
                column("customer_id", "Customer ID"),
                column("customer_name", "Customer Name"),
                column("preferred_name", "Preferred Name"),
                column("phone", "Phone"),
                column("email", "Email"),
                column("date_of_birth", "Date of Birth", true, false),
                column("gender", "Gender"),
                column("whatsapp", "WhatsApp"),
                column("preferred_language", "Preferred Language"),
                column("preferred_contact", "Preferred Contact"),
                column("preferred_session_format", "Preferred Session Format"),
                column("status", "Status"),
                column("verification_status", "Verification Status"),
                column("registration_date", "Registration Date", true, false)
            ),
            """
            SELECT c.id AS customer_id,c.full_name AS customer_name,c.preferred_name,
                   c.phone_e164 AS phone,c.guest_email AS email,c.date_of_birth,c.gender,
                   c.whatsapp_e164 AS whatsapp,c.preferred_language,
                   c.preferred_contact_method AS preferred_contact,
                   c.preferred_session_format,c.customer_status AS status,
                   c.verification_status,c.created_at AS registration_date
            FROM auralife.customers c
            """,
            "registration_date DESC, customer_name ASC",
            "c.created_at", true,
            "c.id", null, null, null, null, null, null, null, "c.customer_status",
            "c.user_id = ?",
            """
            AND EXISTS (
              SELECT 1 FROM (
                SELECT a.customer_id,h.user_id FROM auralife.appointments a
                JOIN auralife.healers h ON h.id=a.healer_id
                UNION ALL
                SELECT ce.customer_id,h.user_id FROM auralife.case_episodes ce
                JOIN auralife.healers h ON h.id=ce.healer_id
              ) assigned
              WHERE assigned.customer_id=c.id AND assigned.user_id=?
            )
            """,
            null
        ));
        addReport(new ReportDefinition(
            "ACTIVE_CUSTOMERS", "Active Customers", "Customers", false,
            List.of(
                column("customer_id", "Customer ID"),
                column("customer_name", "Customer Name"),
                column("phone", "Phone"),
                column("email", "Email"),
                column("status", "Status"),
                column("registration_date", "Registration Date", true, false)
            ),
            """
            SELECT c.id AS customer_id,c.full_name AS customer_name,c.phone_e164 AS phone,
                   c.guest_email AS email,c.customer_status AS status,c.created_at AS registration_date
            FROM auralife.customers c
            """,
            "registration_date DESC, customer_name ASC",
            "c.created_at", true,
            "c.id", null, "c.id", null, null, null, null, "c.customer_status",
            "c.user_id = ?", "AND EXISTS (SELECT 1 FROM auralife.appointments a JOIN auralife.healers h ON h.id=a.healer_id WHERE a.customer_id=c.id AND h.user_id=?)",
            "c.customer_status='ACTIVE'"
        ));
        addReport(new ReportDefinition(
            "HEALING_EPISODES", "Healing Cases / Episodes", "Clinical", false,
            List.of(
                column("episode_id", "Episode ID"),
                column("case_ref", "Case Reference"),
                column("customer_id", "Customer ID"),
                column("customer_name", "Customer Name"),
                column("healer_id", "Healer ID"),
                column("healer_name", "Healer"),
                column("status", "Status"),
                column("primary_ailment", "Primary Concern"),
                column("start_date", "Start Date", true, false),
                column("completion_date", "Completion Date", true, false),
                column("created_at", "Created At", true, false)
            ),
            """
            SELECT ce.id AS episode_id,ce.case_ref,c.id AS customer_id,c.full_name AS customer_name,
                   h.id AS healer_id,h.display_name AS healer_name,ce.status,
                   ce.primary_ailment,ce.start_date,ce.completion_date,ce.created_at
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id=ce.customer_id
            LEFT JOIN auralife.healers h ON h.id=ce.healer_id
            """,
            "created_at DESC, case_ref ASC",
            "ce.created_at", true,
            "c.id", "ce.id", "h.id", null, null, null, null, "ce.status",
            "c.user_id = ?", "ce.healer_id IN (SELECT id FROM auralife.healers h2 WHERE h2.user_id=?)",
            null
        ));
        addReport(new ReportDefinition(
            "INITIAL_ASSESSMENTS", "Initial Assessments", "Clinical", false,
            List.of(
                column("assessment_id", "Assessment ID"),
                column("episode_id", "Episode ID"),
                column("case_ref", "Case Reference"),
                column("customer_id", "Customer ID"),
                column("customer_name", "Customer Name"),
                column("healer_id", "Healer ID"),
                column("healer_name", "Healer"),
                column("assessment_date", "Assessment Date", true, false),
                column("approval_status", "Approval Status"),
                column("assessment_payload", "Assessment Payload")
            ),
            """
            SELECT cn.id AS assessment_id,ce.id AS episode_id,ce.case_ref,
                   c.id AS customer_id,c.full_name AS customer_name,
                   h.id AS healer_id,h.display_name AS healer_name,
                   cn.recorded_at AS assessment_date,cn.approval_status,
                   cn.progress_payload AS assessment_payload
            FROM auralife.case_notes cn
            JOIN auralife.case_episodes ce ON ce.id=cn.case_episode_id
            JOIN auralife.customers c ON c.id=ce.customer_id
            LEFT JOIN auralife.healers h ON h.id=ce.healer_id
            """,
            "assessment_date DESC, assessment_id DESC",
            "cn.recorded_at", true,
            "c.id", "ce.id", "ce.healer_id", null, null, null, null, null,
            "cn.approval_status",
            "c.user_id = ? AND cn.shared_with_customer=true",
            "ce.healer_id IN (SELECT id FROM auralife.healers h2 WHERE h2.user_id=?)",
            "cn.entry_type='BASELINE' AND cn.is_current=true"
        ));
        addReport(new ReportDefinition(
            "BOOKINGS", "Booking & Appointment", "Scheduling", false,
            List.of(
                column("appointment_id", "Appointment ID"),
                column("booking_reference", "Booking Reference"),
                column("customer_id", "Customer ID"),
                column("customer_name", "Customer Name"),
                column("episode_id", "Episode ID"),
                column("healer_id", "Healer ID"),
                column("healer_name", "Healer"),
                column("booking_status", "Booking Status"),
                column("session_type", "Session Type"),
                column("booking_type", "Booking Type"),
                column("requested_at", "Requested At", true, false),
                column("scheduled_at", "Scheduled At", true, false),
                column("scheduled_end_at", "Scheduled End", true, false),
                column("scheduling_conflict", "Scheduling Conflict")
            ),
            """
            SELECT a.id AS appointment_id,a.booking_reference,c.id AS customer_id,
                   c.full_name AS customer_name,a.case_episode_id AS episode_id,
                   h.id AS healer_id,h.display_name AS healer_name,a.status AS booking_status,
                   a.session_type,a.booking_type,a.requested_start_at AS requested_at,
                   a.scheduled_start_at AS scheduled_at,a.scheduled_end_at,
                   EXISTS (
                     SELECT 1 FROM auralife.appointments overlap
                     WHERE overlap.id<>a.id AND overlap.healer_id=a.healer_id
                       AND overlap.status IN ('CONFIRMED','RESCHEDULED')
                       AND overlap.scheduled_start_at IS NOT NULL
                       AND overlap.scheduled_end_at IS NOT NULL
                        AND a.scheduled_start_at IS NOT NULL
                        AND a.scheduled_end_at IS NOT NULL
                       AND tstzrange(a.scheduled_start_at,a.scheduled_end_at,'[)')
                           && tstzrange(overlap.scheduled_start_at,overlap.scheduled_end_at,'[)')
                   ) AS scheduling_conflict
            FROM auralife.appointments a
            JOIN auralife.customers c ON c.id=a.customer_id
            LEFT JOIN auralife.healers h ON h.id=a.healer_id
            """,
            "requested_at DESC, booking_reference ASC",
            "a.requested_start_at", true,
            "c.id", "a.case_episode_id", "a.healer_id", null, "a.status",
            null, null, "a.status",
            "c.user_id = ?", "a.healer_id IN (SELECT id FROM auralife.healers h2 WHERE h2.user_id=?)",
            null
        ));
        addReport(new ReportDefinition(
            "SESSION_COMPLETION", "Session Completion", "Sessions", false,
            List.of(
                column("session_id", "Session ID"),
                column("appointment_id", "Appointment ID"),
                column("booking_reference", "Booking Reference"),
                column("customer_id", "Customer ID"),
                column("customer_name", "Customer Name"),
                column("episode_id", "Episode ID"),
                column("case_ref", "Case Reference"),
                column("healer_id", "Healer ID"),
                column("healer_name", "Healer"),
                column("session_status", "Session Status"),
                column("scheduled_at", "Scheduled At", true, false),
                column("actual_start_at", "Actual Start", true, false),
                column("actual_end_at", "Actual End", true, false)
            ),
            """
            SELECT ts.id AS session_id,a.id AS appointment_id,a.booking_reference,
                   c.id AS customer_id,c.full_name AS customer_name,
                   ce.id AS episode_id,ce.case_ref,h.id AS healer_id,h.display_name AS healer_name,
                   ts.status AS session_status,a.scheduled_start_at AS scheduled_at,
                   ts.actual_start_at,ts.actual_end_at
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            JOIN auralife.customers c ON c.id=a.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id=a.case_episode_id
            LEFT JOIN auralife.healers h ON h.id=a.healer_id
            """,
            "scheduled_at DESC NULLS LAST, session_id DESC",
            "COALESCE(ts.actual_start_at,a.scheduled_start_at,a.requested_start_at)", true,
            "c.id", "a.case_episode_id", "a.healer_id", "ts.status", null,
            null, null, "ts.status",
            "c.user_id = ?", "a.healer_id IN (SELECT id FROM auralife.healers h2 WHERE h2.user_id=?)",
            null
        ));
        addReport(new ReportDefinition(
            "HEALER_PERFORMANCE", "Healer Performance", "Team", false,
            List.of(
                column("healer_id", "Healer ID"),
                column("healer_name", "Healer"),
                column("active", "Active"),
                column("assigned_customer_count", "Assigned Customers"),
                column("active_case_count", "Active Cases"),
                column("completed_session_count", "Completed Sessions"),
                column("pending_session_count", "Pending Sessions"),
                column("missed_session_count", "Missed Sessions"),
                column("completed_sessions_this_month", "Completed This Month"),
                column("pending_sessions_this_month", "Pending This Month"),
                column("available_days", "Available Days")
            ),
            """
            SELECT h.id AS healer_id,h.display_name AS healer_name,h.active,
                   (SELECT count(DISTINCT a.customer_id) FROM auralife.appointments a
                    WHERE a.healer_id=h.id) AS assigned_customer_count,
                   (SELECT count(*) FROM auralife.case_episodes ce
                    WHERE ce.healer_id=h.id AND ce.status IN ('ACTIVE','ON_HOLD','MAINTENANCE')) AS active_case_count,
                   (SELECT count(*) FROM auralife.therapy_sessions ts
                    JOIN auralife.appointments a ON a.id=ts.appointment_id
                    WHERE a.healer_id=h.id AND ts.status='COMPLETED') AS completed_session_count,
                   (SELECT count(*) FROM auralife.therapy_sessions ts
                    JOIN auralife.appointments a ON a.id=ts.appointment_id
                    WHERE a.healer_id=h.id AND ts.status IN ('SCHEDULED','IN_PROGRESS')) AS pending_session_count,
                   (SELECT count(*) FROM auralife.therapy_sessions ts
                    JOIN auralife.appointments a ON a.id=ts.appointment_id
                    WHERE a.healer_id=h.id AND ts.status='MISSED') AS missed_session_count,
                   (SELECT count(*) FROM auralife.therapy_sessions ts
                    JOIN auralife.appointments a ON a.id=ts.appointment_id
                    WHERE a.healer_id=h.id AND ts.status='COMPLETED'
                      AND ts.actual_start_at>=date_trunc('month',current_date)) AS completed_sessions_this_month,
                   (SELECT count(*) FROM auralife.therapy_sessions ts
                    JOIN auralife.appointments a ON a.id=ts.appointment_id
                    WHERE a.healer_id=h.id AND ts.status IN ('SCHEDULED','IN_PROGRESS')
                      AND COALESCE(ts.actual_start_at,a.scheduled_start_at)>=date_trunc('month',current_date))
                    AS pending_sessions_this_month,
                   (SELECT count(*) FROM auralife.healer_daily_availability hda
                    WHERE hda.healer_id=h.id AND hda.available_date>=current_date) AS available_days
            FROM auralife.healers h
            """,
            "healer_name ASC",
            "h.created_at", true,
            null, null, "h.id", null, null, null, null, null,
            null, "h.user_id = ?", null
        ));
        addReport(new ReportDefinition(
            "HEALER_ASSIGNMENTS", "Healer Assignments", "Team", false,
            List.of(
                column("assignment_id", "Assignment ID"),
                column("episode_id", "Episode ID"),
                column("case_ref", "Case Reference"),
                column("customer_id", "Customer ID"),
                column("customer_name", "Customer Name"),
                column("healer_id", "Healer ID"),
                column("healer_name", "Healer"),
                column("status", "Assignment Status"),
                column("start_date", "Start Date", true, false),
                column("end_date", "End Date", true, false),
                column("assigned_at", "Assigned At", true, false),
                column("unassigned_at", "Unassigned At", true, false),
                column("reason", "Reason"),
                column("assignment_notes", "Assignment Notes")
            ),
            """
            SELECT cah.id AS assignment_id,ce.id AS episode_id,ce.case_ref,
                   c.id AS customer_id,c.full_name AS customer_name,
                   h.id AS healer_id,h.display_name AS healer_name,cah.status,
                   cah.start_date,cah.end_date,cah.assigned_at,cah.unassigned_at,
                   cah.reason,cah.assignment_notes
            FROM auralife.case_assignment_history cah
            JOIN auralife.case_episodes ce ON ce.id=cah.case_episode_id
            JOIN auralife.customers c ON c.id=ce.customer_id
            JOIN auralife.healers h ON h.id=cah.healer_id
            """,
            "assigned_at DESC, assignment_id DESC",
            "cah.assigned_at", true,
            "c.id", "ce.id", "h.id", null, null, null, null, null,
            "cah.status",
            null,
            "h.user_id = ?",
            null
        ));
        addReport(new ReportDefinition(
            "HEALER_AVAILABILITY", "Healer Availability", "Team", false,
            List.of(
                column("availability_id", "Availability ID"),
                column("healer_id", "Healer ID"),
                column("healer_name", "Healer"),
                column("available_date", "Available Date", true, false),
                column("daily_capacity", "Daily Capacity"),
                column("time_slots", "Time Slots"),
                column("active", "Active"),
                column("created_at", "Created At", true, false),
                column("updated_at", "Updated At", true, false)
            ),
            """
            SELECT hda.id AS availability_id,h.id AS healer_id,h.display_name AS healer_name,
                   hda.available_date,hda.daily_capacity,hda.time_slots,hda.active,
                   hda.created_at,hda.updated_at
            FROM auralife.healer_daily_availability hda
            JOIN auralife.healers h ON h.id=hda.healer_id
            """,
            "available_date DESC, availability_id DESC",
            "hda.available_date", false,
            null, null, "h.id", null, null, null, null, null, null,
            null,
            "h.user_id = ?",
            null
        ));
        addReport(new ReportDefinition(
            "CUSTOMER_PROGRESS", "Customer Progress", "Clinical", false,
            List.of(
                column("episode_id", "Episode ID"),
                column("case_ref", "Case Reference"),
                column("customer_id", "Customer ID"),
                column("customer_name", "Customer Name"),
                column("healer_id", "Healer ID"),
                column("healer_name", "Healer"),
                column("status", "Case Status"),
                column("completed_sessions", "Completed Sessions"),
                column("latest_discomfort_average", "Latest Discomfort"),
                column("latest_feedback_at", "Latest Feedback", true, false),
                column("start_date", "Start Date", true, false),
                column("completion_date", "Completion Date", true, false)
            ),
            """
            SELECT ce.id AS episode_id,ce.case_ref,c.id AS customer_id,c.full_name AS customer_name,
                   h.id AS healer_id,h.display_name AS healer_name,ce.status,
                   (SELECT count(*) FROM auralife.therapy_sessions ts
                    WHERE ts.case_episode_id=ce.id AND ts.status='COMPLETED') AS completed_sessions,
                   (SELECT avg(vf.discomfort_average) FROM auralife.voice_feedback vf
                    WHERE vf.case_episode_id=ce.id) AS latest_discomfort_average,
                   (SELECT max(vf.submitted_at) FROM auralife.voice_feedback vf
                    WHERE vf.case_episode_id=ce.id) AS latest_feedback_at,
                   ce.start_date,ce.completion_date
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id=ce.customer_id
            LEFT JOIN auralife.healers h ON h.id=ce.healer_id
            """,
            "latest_feedback_at DESC NULLS LAST, case_ref ASC",
            "ce.created_at", true,
            "c.id", "ce.id", "h.id", null, null, null, null, "ce.status",
            "c.user_id = ?", "ce.healer_id IN (SELECT id FROM auralife.healers h2 WHERE h2.user_id=?)",
            null
        ));
        addReport(new ReportDefinition(
            "COMMUNICATION", "Customer Communication", "Communication", false,
            List.of(
                column("delivery_id", "Delivery ID"),
                column("customer_id", "Customer ID"),
                column("customer_name", "Customer Name"),
                column("appointment_id", "Appointment ID"),
                column("channel", "Channel"),
                column("event_type", "Event"),
                column("status", "Delivery Status"),
                column("recipient", "Recipient"),
                column("sent_at", "Sent At", true, false),
                column("created_at", "Created At", true, false)
            ),
            """
            WITH communication_rows AS (
              SELECT nd.id AS delivery_id,c.id AS customer_id,c.full_name AS customer_name,
                     nd.appointment_id,nd.channel,nd.event_type,nd.status,nd.recipient,
                     nd.sent_at,nd.created_at,a.healer_id
              FROM auralife.notification_deliveries nd
              LEFT JOIN auralife.appointments a ON a.id=nd.appointment_id
              LEFT JOIN auralife.customers c ON c.id=a.customer_id
              UNION ALL
              SELECT hf.id,c.id,c.full_name,NULL,'FOLLOW_UP','PENDING_FOLLOW_UP',
                     hf.status,COALESCE(c.guest_email,c.phone_e164),hf.reminder_sent_at,
                     hf.created_at,ce.healer_id
              FROM auralife.healer_follow_ups hf
              JOIN auralife.customers c ON c.id=hf.customer_id
              JOIN auralife.case_episodes ce ON ce.id=hf.case_episode_id
            )
            SELECT f.* FROM communication_rows f
            """,
            "created_at DESC, delivery_id DESC",
            "f.created_at", true,
            "f.customer_id", null, "f.healer_id", null, null, null, "f.channel",
            "f.status",
            "f.customer_id IN (SELECT id FROM auralife.customers c WHERE c.user_id=?)",
            "f.healer_id IN (SELECT id FROM auralife.healers h WHERE h.user_id=?)",
            null
        ));
        addReport(new ReportDefinition(
            "PACKAGES", "Package & Subscription", "Packages", false,
            List.of(
                column("plan_id", "Plan ID"),
                column("customer_id", "Customer ID"),
                column("customer_name", "Customer Name"),
                column("healer_id", "Healer ID"),
                column("healer_name", "Healer"),
                column("package_status", "Package Status"),
                column("session_type", "Session Type"),
                column("monthly_frequency", "Monthly Frequency"),
                column("package_total", "Package Total", false, true),
                column("total_paid", "Total Paid", false, true),
                column("outstanding_balance", "Outstanding", false, true),
                column("starts_on", "Starts On", true, false),
                column("ends_on", "Ends On", true, false),
                column("created_at", "Created At", true, false)
            ),
            """
            SELECT hp.id AS plan_id,c.id AS customer_id,c.full_name AS customer_name,
                   h.id AS healer_id,h.display_name AS healer_name,hp.status AS package_status,
                   hp.session_type,hp.monthly_frequency,hp.package_total,hp.total_paid,
                   hp.outstanding_balance,hp.starts_on,hp.ends_on,hp.created_at
            FROM auralife.healing_plans hp
            JOIN auralife.customers c ON c.id=hp.customer_id
            JOIN auralife.healers h ON h.id=hp.healer_id
            """,
            "created_at DESC, plan_id DESC",
            "hp.created_at", true,
            "c.id", null, "h.id", null, null, "hp.status", null,
            "hp.status",
            "c.user_id = ?", "hp.healer_id IN (SELECT id FROM auralife.healers h2 WHERE h2.user_id=?)",
            null
        ));
        addReport(new ReportDefinition(
            "PAYMENTS", "Payment & Revenue", "Financial", true,
            List.of(
                column("payment_id", "Payment ID"),
                column("customer_id", "Customer ID"),
                column("customer_name", "Customer Name"),
                column("invoice_id", "Invoice ID"),
                column("invoice_number", "Invoice Number"),
                column("amount", "Amount", false, true),
                column("currency", "Currency"),
                column("status", "Status"),
                column("payment_method", "Method"),
                column("payment_reference", "Reference"),
                column("paid_at", "Paid At", true, false),
                column("created_at", "Created At", true, false)
            ),
            """
            SELECT p.id AS payment_id,c.id AS customer_id,c.full_name AS customer_name,
                   i.id AS invoice_id,i.invoice_number,p.amount,p.currency,p.status,
                   p.payment_method,p.payment_reference,p.paid_at,p.created_at
            FROM auralife.payments p
            JOIN auralife.customers c ON c.id=p.customer_id
            LEFT JOIN auralife.invoices i ON i.id=p.invoice_id
            """,
            "paid_at DESC NULLS LAST, payment_id DESC",
            "p.paid_at", true,
            "c.id", null, null, null, null, null, null, "p.status",
            null, null, null
        ));
        addReport(new ReportDefinition(
            "REVENUE_ANALYTICS", "Revenue Analytics", "Financial", true,
            List.of(
                column("period", "Period", true, false),
                column("transaction_count", "Transactions"),
                column("gross_revenue", "Gross Revenue", false, true),
                column("refund_amount", "Refunds", false, true),
                column("net_revenue", "Net Revenue", false, true)
            ),
            """
            SELECT date_trunc('month',p.paid_at)::date AS period,
                   count(*) AS transaction_count,
                   sum(p.amount) AS gross_revenue,
                   COALESCE((
                     SELECT sum(r.amount)
                     FROM auralife.refund_requests r
                     JOIN auralife.payments rp ON rp.id=r.payment_id
                     WHERE r.status='COMPLETED'
                       AND date_trunc('month',rp.paid_at)=date_trunc('month',p.paid_at)
                   ),0) AS refund_amount,
                   sum(p.amount)-COALESCE((
                     SELECT sum(r.amount)
                     FROM auralife.refund_requests r
                     JOIN auralife.payments rp ON rp.id=r.payment_id
                     WHERE r.status='COMPLETED'
                       AND date_trunc('month',rp.paid_at)=date_trunc('month',p.paid_at)
                   ),0) AS net_revenue
            FROM auralife.payments p
            /* REPORT_FILTERS */
            GROUP BY date_trunc('month',p.paid_at)
            """,
            "period DESC",
            "p.paid_at", true,
            null, null, null, null, null, null, null, null, null,
            null, null, "p.status='PAID' AND p.paid_at IS NOT NULL"
        ));
        addReport(new ReportDefinition(
            "OUTSTANDING", "Outstanding Payments", "Financial", true,
            List.of(
                column("invoice_id", "Invoice ID"),
                column("invoice_number", "Invoice Number"),
                column("customer_id", "Customer ID"),
                column("customer_name", "Customer Name"),
                column("invoice_date", "Invoice Date", true, false),
                column("due_date", "Due Date", true, false),
                column("total_amount", "Invoice Total", false, true),
                column("paid_amount", "Paid", false, true),
                column("outstanding", "Outstanding", false, true),
                column("status", "Status")
            ),
            """
            SELECT i.id AS invoice_id,i.invoice_number,c.id AS customer_id,c.full_name AS customer_name,
                   i.invoice_date,i.due_date,i.total_amount,
                   GREATEST(COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                    WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                    - COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                    WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0) AS paid_amount,
                   GREATEST(i.total_amount
                    - COALESCE((SELECT sum(p.amount) FROM auralife.payments p
                    WHERE p.invoice_id=i.id AND p.status IN ('PAID','REFUNDED')),0)
                    + COALESCE((SELECT sum(r.amount) FROM auralife.refund_requests r
                    WHERE r.invoice_id=i.id AND r.status='COMPLETED'),0),0) AS outstanding,
                   i.status
            FROM auralife.invoices i
            JOIN auralife.customers c ON c.id=i.customer_id
            """,
            "due_date ASC NULLS LAST, invoice_number ASC",
            "i.invoice_date", false,
            "c.id", null, null, null, null, null, null, "i.status",
            null, null, null
        ));
        addReport(new ReportDefinition(
            "REFUNDS", "Refund", "Financial", true,
            List.of(
                column("refund_id", "Refund ID"),
                column("customer_id", "Customer ID"),
                column("customer_name", "Customer Name"),
                column("invoice_id", "Invoice ID"),
                column("invoice_number", "Invoice Number"),
                column("payment_reference", "Payment Reference"),
                column("amount", "Amount", false, true),
                column("status", "Status"),
                column("requested_at", "Requested At", true, false),
                column("completed_at", "Completed At", true, false),
                column("refund_reference", "Refund Reference")
            ),
            """
            SELECT r.id AS refund_id,c.id AS customer_id,c.full_name AS customer_name,
                   i.id AS invoice_id,i.invoice_number,p.payment_reference,r.amount,r.status,
                   r.requested_at,r.completed_at,r.refund_reference
            FROM auralife.refund_requests r
            JOIN auralife.payments p ON p.id=r.payment_id
            JOIN auralife.customers c ON c.id=p.customer_id
            LEFT JOIN auralife.invoices i ON i.id=r.invoice_id
            """,
            "requested_at DESC, refund_id DESC",
            "r.requested_at", true,
            "c.id", null, null, null, null, null, null, "r.status",
            null, null, null
        ));
        addReport(new ReportDefinition(
            "EXPENSES", "Expense & Profitability", "Financial", true,
            List.of(
                column("expense_id", "Expense ID"),
                column("expense_date", "Expense Date", true, false),
                column("category", "Category"),
                column("description", "Description"),
                column("amount", "Amount", false, true),
                column("payment_method", "Payment Method"),
                column("payment_status", "Payment Status"),
                column("approval_status", "Approval Status"),
                column("document_reference", "Document")
            ),
            """
            SELECT e.id AS expense_id,e.expense_date,e.category,e.description,e.amount,
                   e.payment_method,e.payment_status,e.approval_status,
                   e.document_reference
            FROM auralife.expenses e
            """,
            "expense_date DESC, expense_id DESC",
            "e.expense_date", false,
            null, null, null, null, null, null, null, "e.payment_status",
            null, null, null
        ));
        addReport(new ReportDefinition(
            "HEALER_PAYOUTS", "Healer Payouts", "Financial", true,
            List.of(
                column("payout_id", "Payout ID"),
                column("payout_ref", "Payout Reference"),
                column("healer_id", "Healer ID"),
                column("healer_name", "Healer"),
                column("period_start", "Period Start", true, false),
                column("period_end", "Period End", true, false),
                column("gross_amount", "Gross Amount", false, true),
                column("adjustments", "Adjustments", false, true),
                column("deductions", "Deductions", false, true),
                column("net_amount", "Net Amount", false, true),
                column("status", "Status"),
                column("payment_date", "Payment Date", true, false),
                column("payment_reference", "Payment Reference"),
                column("created_at", "Created At", true, false)
            ),
            """
            SELECT hp.id AS payout_id,hp.payout_ref,h.id AS healer_id,
                   h.display_name AS healer_name,hp.period_start,hp.period_end,
                   hp.gross_amount,hp.adjustments,hp.deductions,hp.net_amount,
                   hp.status,hp.payment_date,hp.payment_reference,hp.created_at
            FROM auralife.healer_payouts hp
            JOIN auralife.healers h ON h.id=hp.healer_id
            """,
            "period_end DESC, payout_id DESC",
            "hp.period_start", false,
            null, null, "h.id", null, null, null, null, null,
            "hp.status",
            null, null, null
        ));
        addReport(new ReportDefinition(
            "FEEDBACK", "Customer Feedback", "Experience", false,
            List.of(
                column("feedback_id", "Feedback ID"),
                column("source", "Source"),
                column("customer_id", "Customer ID"),
                column("customer_name", "Customer Name"),
                column("episode_id", "Episode ID"),
                column("healer_id", "Healer ID"),
                column("language", "Language"),
                column("message", "Feedback"),
                column("discomfort_average", "Discomfort Average"),
                column("submitted_at", "Submitted At", true, false)
            ),
            """
            WITH feedback_rows AS (
              SELECT vf.id AS feedback_id,'VOICE' AS source,c.id AS customer_id,
                     c.full_name AS customer_name,ce.id AS episode_id,vf.healer_id,
                     vf.language,COALESCE(vf.transcript_english,vf.transcript_tamil,
                     vf.transcript_original) AS message,vf.discomfort_average,vf.submitted_at
              FROM auralife.voice_feedback vf
              JOIN auralife.customers c ON c.id=vf.customer_id
              LEFT JOIN auralife.case_episodes ce ON ce.id=vf.case_episode_id
              UNION ALL
              SELECT cpf.id,'PORTAL',c.id,c.full_name,ce.id,ce.healer_id,
                     cpf.language,cpf.message,NULL,cpf.submitted_at
              FROM auralife.customer_portal_feedback cpf
              JOIN auralife.customers c ON c.id=cpf.customer_id
              LEFT JOIN auralife.case_episodes ce ON ce.id=cpf.case_episode_id
            )
            SELECT f.* FROM feedback_rows f
            """,
            "submitted_at DESC, feedback_id DESC",
            "f.submitted_at", true,
            "f.customer_id", "f.episode_id", "f.healer_id", null, null,
            null, null, null,
            "f.customer_id IN (SELECT id FROM auralife.customers c WHERE c.user_id=?)",
            "f.healer_id IN (SELECT id FROM auralife.healers h WHERE h.user_id=?)",
            null
        ));
        addReport(new ReportDefinition(
            "DOCUMENTATION", "Practitioner Documentation", "Clinical", false,
            List.of(
                column("document_id", "Document ID"),
                column("customer_id", "Customer ID"),
                column("customer_name", "Customer Name"),
                column("episode_id", "Episode ID"),
                column("case_ref", "Case Reference"),
                column("category", "Category"),
                column("title", "Title"),
                column("shared_with_customer", "Shared With Customer"),
                column("document_date", "Document Date", true, false),
                column("created_at", "Created At", true, false)
            ),
            """
            WITH documentation_rows AS (
              SELECT cd.id AS document_id,c.id AS customer_id,c.full_name AS customer_name,
                     ce.id AS episode_id,ce.case_ref,cd.category,cd.title,
                     cd.shared_with_customer,cd.document_date,cd.created_at,ce.healer_id
              FROM auralife.case_documents cd
              JOIN auralife.customers c ON c.id=cd.customer_id
              LEFT JOIN auralife.case_episodes ce ON ce.id=cd.case_episode_id
              WHERE cd.archived_at IS NULL
              UNION ALL
              SELECT cdr.id,c.id,c.full_name,ce.id,ce.case_ref,cdr.entry_type,cdr.entry_type,
                     false,(cdr.created_at AT TIME ZONE 'Asia/Kolkata')::date,cdr.created_at,
                     ce.healer_id
              FROM auralife.clinical_documentation_records cdr
              JOIN auralife.case_episodes ce ON ce.id=cdr.case_episode_id
              JOIN auralife.customers c ON c.id=ce.customer_id
              WHERE cdr.is_current=true
            )
            SELECT f.* FROM documentation_rows f
            """,
            "created_at DESC, document_id DESC",
            "f.created_at", true,
            "f.customer_id", "f.episode_id", "f.healer_id", null, null,
            null, null, null,
            "f.customer_id IN (SELECT id FROM auralife.customers c WHERE c.user_id=?) AND f.shared_with_customer=true",
            "f.healer_id IN (SELECT id FROM auralife.healers h WHERE h.user_id=?)",
            null
        ));
        addReport(new ReportDefinition(
            "AUDIT_LOGS", "Reports & Audit Logs", "Security", false,
            List.of(
                column("log_id", "Log ID"),
                column("actor_user_id", "Actor User ID"),
                column("actor_email", "Actor Email"),
                column("action", "Action"),
                column("resource_type", "Resource Type"),
                column("resource_id", "Resource ID"),
                column("request_id", "Request ID"),
                column("created_at", "Created At", true, false)
            ),
            """
            SELECT al.id AS log_id,al.actor_user_id,u.email AS actor_email,
                   al.action,al.resource_type,al.resource_id,al.request_id,
                   al.created_at
            FROM auralife.audit_logs al
            LEFT JOIN auralife.users u ON u.id=al.actor_user_id
            """,
            "created_at DESC, log_id DESC",
            "al.created_at", true,
            null, null, null, null, null, null, null, null,
            "al.action",
            null, null, null
        ));
    }

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final AuditTrailService audit;
    private final ReportExportService exports;
    private final JavaMailSender mailSender;
    private final String reportSender;

    public ReportCentreService(JdbcTemplate jdbc, ObjectMapper mapper, AuditTrailService audit,
        ReportExportService exports, JavaMailSender mailSender,
        @Value("${app.reports.sender:reports@auralife.in}") String reportSender) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.audit = audit;
        this.exports = exports;
        this.mailSender = mailSender;
        this.reportSender = reportSender;
    }

    public List<Map<String, Object>> catalogue(String role, UUID actorId) {
        ensureRole(role);
        List<Map<String, Object>> items = new ArrayList<>();
        for (ReportCard card : CARDS) {
            if (!roleAllowed(role, card.key())) continue;
            ReportDefinition definition = REPORTS.get(card.key());
            long count = preview(role, actorId, card.key(), null, 0, 1)
                .get("totalElements") instanceof Number number ? number.longValue() : 0L;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("key", card.key());
            item.put("title", card.title());
            item.put("category", card.category());
            item.put("description", card.description());
            item.put("available", true);
            item.put("financial", definition.financial());
            item.put("summaryLabel", card.summaryLabel());
            item.put("summaryValue", count);
            items.add(item);
        }
        return items;
    }

    public Map<String, Object> preview(String role, UUID actorId, String reportKey,
        ReportFilters filters, int page, int size) {
        ReportDefinition definition = allowedDefinition(role, reportKey);
        ReportData data = buildData(definition, role, actorId, filters,
            Math.max(0, page), Math.max(1, Math.min(PREVIEW_SIZE, size)));
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("reportKey", definition.key());
        response.put("title", definition.title());
        response.put("category", definition.category());
        response.put("columns", definition.columns());
        response.put("headers", definition.columns().stream()
            .filter(column -> column != null).map(column -> column.label()).toList());
        response.put("rows", data.rows());
        response.put("summary", data.summary());
        response.put("filters", normalize(filters).toMap());
        response.put("page", data.page());
        response.put("size", data.size());
        response.put("totalElements", data.totalElements());
        response.put("totalPages", data.totalPages());
        return response;
    }

    public Map<String, Object> generate(String role, UUID actorId, ReportGenerateRequest request) {
        ReportDefinition definition = allowedDefinition(role, request.reportKey());
        String format = validateFormat(request.format());
        ReportFilters filters = normalize(request.filters());
        UUID historyId = insertHistory(definition.key(), definition.category(), definition.title(),
            actorId, role, format, filters);
        CompletableFuture.runAsync(() ->
            generateInBackground(historyId, definition, role, actorId, filters, format));
        return Map.of("id", historyId, "status", "QUEUED");
    }

    public Map<String, Object> customFields(String role) {
        ensureRole(role);
        Map<String, List<ReportColumn>> fields = new LinkedHashMap<>();
        for (ReportCard card : CARDS) {
            if (roleAllowed(role, card.key())) {
                fields.put(card.key(), REPORTS.get(card.key()).columns());
            }
        }
        return Map.of("categories", fields);
    }

    public Map<String, Object> customPreview(String role, UUID actorId, CustomReportRequest request) {
        ensureRole(role);
        ReportDefinition definition = allowedDefinition(role, request.category());
        ReportData data = buildData(definition, role, actorId, request.filters(), 0, PREVIEW_SIZE);
        ReportData custom = customize(data, request.columns(), request.groupBy(), request.sortBy());
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("title", "Custom " + definition.title());
        response.put("category", "CUSTOM");
        response.put("columns", custom.columns());
        response.put("headers", custom.columns().stream()
            .filter(column -> column != null).map(column -> column.label()).toList());
        response.put("rows", custom.rows());
        response.put("summary", custom.summary());
        response.put("filters", normalize(request.filters()).toMap());
        return response;
    }

    public Map<String, Object> customGenerate(String role, UUID actorId,
        CustomReportGenerateRequest request) {
        ensureRole(role);
        ReportDefinition definition = allowedDefinition(role, request.category());
        String format = validateFormat(request.format());
        ReportFilters filters = normalize(request.filters());
        UUID historyId = insertHistory("CUSTOM_" + definition.key(), "CUSTOM",
            "Custom " + definition.title(), actorId, role, format, filters);
        CompletableFuture.runAsync(() ->
            generateCustomInBackground(historyId, definition, role, actorId, filters,
                request.columns(), request.groupBy(), request.sortBy(), format));
        return Map.of("id", historyId, "status", "QUEUED");
    }

    public List<Map<String, Object>> customConfigurations(UUID actorId) {
        return jdbc.query("""
            SELECT id,name,category,columns,filters,group_by,sort_by,export_format,
                   created_at,updated_at
            FROM auralife.export_configs
            WHERE created_by=? ORDER BY updated_at DESC,name ASC
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("name", rs.getString("name"));
                item.put("category", rs.getString("category"));
                item.put("columns", rs.getObject("columns", String[].class));
                item.put("filters", rs.getString("filters"));
                item.put("groupBy", rs.getString("group_by"));
                item.put("sortBy", rs.getString("sort_by"));
                item.put("format", rs.getString("export_format"));
                item.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                item.put("updatedAt", rs.getObject("updated_at", OffsetDateTime.class));
                return item;
            }, actorId);
    }

    public Map<String, Object> saveCustomConfiguration(UUID actorId,
        CustomReportConfigurationRequest request) {
        ReportDefinition definition = allowedDefinition("ADMIN", request.category());
        String format = validateFormat(request.format());
        ReportFilters filters = normalize(request.filters());
        validateCustomSelection(definition.columns(), request.columns(),
            request.groupBy(), request.sortBy());
        UUID id = jdbc.queryForObject("""
            INSERT INTO auralife.export_configs(created_by,name,category,columns,filters,
                group_by,sort_by,export_format)
            VALUES (?, ?, ?, ?::text[], ?::jsonb, ?, ?, ?)
            ON CONFLICT (created_by,name) DO UPDATE SET
                category=EXCLUDED.category,columns=EXCLUDED.columns,
                filters=EXCLUDED.filters,group_by=EXCLUDED.group_by,
                sort_by=EXCLUDED.sort_by,export_format=EXCLUDED.export_format,
                updated_at=now()
            RETURNING id
            """, UUID.class, actorId, request.name().trim(), definition.key(),
            request.columns().toArray(String[]::new), json(filters.toMap()),
            request.groupBy(), request.sortBy(), format);
        return Map.of("id", id, "status", "SAVED");
    }

    public Map<String, Object> deleteCustomConfiguration(UUID actorId, UUID configId) {
        int updated = jdbc.update("""
            DELETE FROM auralife.export_configs WHERE id=? AND created_by=?
            """, configId, actorId);
        if (updated != 1) throw new ApiException(HttpStatus.NOT_FOUND,
            "EXPORT_CONFIG_NOT_FOUND", "The export configuration was not found.");
        return Map.of("id", configId, "status", "DELETED");
    }

    public Map<String, Object> history(String role, UUID actorId, int page, int size) {
        ensureRole(role);
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(PREVIEW_SIZE, size));
        List<Object> args = new ArrayList<>();
        String where = role.equals("ADMIN") ? " WHERE 1=1 " : " WHERE generated_by=? ";
        if (!role.equals("ADMIN")) args.add(actorId);
        Long total = jdbc.queryForObject(
            "SELECT count(*) FROM auralife.report_history" + where, Long.class, args.toArray());
        args.add(safeSize);
        args.add((long) safePage * safeSize);
        List<Map<String, Object>> rows = jdbc.query("""
            SELECT id,report_key,category,title,generated_by,actor_role,filters,export_format,status,
                   file_name,media_type,file_size_bytes,record_count,error_message,
                   created_at,completed_at,expires_at
            FROM auralife.report_history
            """ + where + " ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",
            (rs, row) -> historyMap(rs), args.toArray());
        return Map.of("content", rows, "page", safePage, "size", safeSize,
            "totalElements", total == null ? 0L : total,
            "totalPages", total == null ? 0 : (int) Math.ceil((double) total / safeSize));
    }

    public Map<String, Object> historyDetail(String role, UUID actorId, UUID historyId) {
        ensureRole(role);
        List<Map<String, Object>> rows = jdbc.query("""
            SELECT id,report_key,category,title,generated_by,actor_role,filters,export_format,status,
                   file_name,media_type,file_size_bytes,record_count,error_message,
                   created_at,completed_at,expires_at
            FROM auralife.report_history WHERE id=?
            """, (rs, row) -> historyMap(rs), historyId);
        if (rows.isEmpty()) throw reportNotFound();
        Map<String, Object> item = rows.get(0);
        if (!role.equals("ADMIN") && !actorId.equals(item.get("generatedBy"))) throw forbidden();
        return item;
    }

    public ReportFile download(String role, UUID actorId, UUID historyId) {
        ensureRole(role);
        List<ReportFileRow> rows = jdbc.query("""
            SELECT generated_by,status,file_data,file_name,media_type
            FROM auralife.report_history WHERE id=?
            """, (rs, row) -> new ReportFileRow(
                rs.getObject("generated_by", UUID.class),
                rs.getString("status"),
                rs.getBytes("file_data"),
                rs.getString("file_name"),
                rs.getString("media_type")
            ), historyId);
        if (rows.isEmpty()) throw reportNotFound();
        ReportFileRow row = rows.get(0);
        if (!role.equals("ADMIN") && !actorId.equals(row.generatedBy())) throw forbidden();
        if (!"READY".equals(row.status()) || row.fileData() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "REPORT_NOT_READY",
                "The report is not available for download.");
        }
        audit.record(actorId, "REPORT_DOWNLOADED", "REPORT_HISTORY", historyId,
            null, Map.of("status", "READY"), "Secure report download", "SUCCESS",
            null, null, null);
        return new ReportFile(row.fileData(), row.mediaType(), row.fileName());
    }

    public Map<String, Object> retry(String role, UUID actorId, UUID historyId) {
        ensureRole(role);
        List<RetryHistoryRow> rows = jdbc.query("""
            SELECT generated_by,report_key,filters,export_format,status
            FROM auralife.report_history WHERE id=?
            """, (rs, row) -> new RetryHistoryRow(
                rs.getObject("generated_by", UUID.class),
                rs.getString("report_key"),
                rs.getString("filters"),
                rs.getString("export_format"),
                rs.getString("status")
            ), historyId);
        if (rows.isEmpty()) throw reportNotFound();
        RetryHistoryRow row = rows.get(0);
        if (!role.equals("ADMIN") && !actorId.equals(row.generatedBy())) throw forbidden();
        if (!"FAILED".equals(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "REPORT_RETRY_NOT_ALLOWED",
                "Only failed report generations can be retried.");
        }
        ReportDefinition definition = allowedDefinition(role, row.reportKey());
        ReportFilters filters = parseFilters(row.filters());
        int updated = jdbc.update("""
            UPDATE auralife.report_history
            SET status='QUEUED',file_data=NULL,file_name=NULL,media_type=NULL,
                file_size_bytes=NULL,record_count=0,error_message=NULL,
                completed_at=NULL,expires_at=now()+interval '30 days'
            WHERE id=? AND status='FAILED'
            """, historyId);
        if (updated != 1) {
            throw new ApiException(HttpStatus.CONFLICT, "REPORT_RETRY_NOT_ALLOWED",
                "The report generation could not be retried.");
        }
        CompletableFuture.runAsync(() ->
            generateInBackground(historyId, definition, role, actorId, filters, row.format()));
        return Map.of("id", historyId, "status", "QUEUED");
    }

    public Map<String, Object> scheduleCreate(UUID actorId, ReportScheduleRequest request) {
        ReportDefinition definition = allowedDefinition("ADMIN", request.reportKey());
        String format = validateFormat(request.format());
        String frequency = validateFrequency(request.frequency());
        ReportFilters filters = normalize(request.filters());
        OffsetDateTime nextRun = nextRunAt(frequency, OffsetDateTime.now(INDIA));
        UUID scheduleId = jdbc.queryForObject("""
            INSERT INTO auralife.report_schedules(created_by,report_key,category,title,frequency,
                enabled,filters,export_format,recipient_emails,next_run_at)
            VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?::text[], ?)
            RETURNING id
            """, UUID.class, actorId, definition.key(), definition.category(), definition.title(),
            frequency, request.enabled(), json(filters.toMap()), format,
            request.recipientEmails().toArray(String[]::new), nextRun);
        return Map.of("id", scheduleId, "status", "CREATED");
    }

    public List<Map<String, Object>> scheduleList() {
        return jdbc.query("""
            SELECT id,created_by,report_key,category,title,frequency,enabled,filters,
                   export_format,recipient_emails,next_run_at,last_run_at,last_status,last_error,
                   created_at,updated_at
            FROM auralife.report_schedules ORDER BY created_at DESC
            """, (rs, row) -> scheduleMap(rs));
    }

    public Map<String, Object> scheduleUpdate(UUID scheduleId, ReportScheduleUpdateRequest request) {
        List<Map<String, Object>> existing = jdbc.query("""
            SELECT id,export_format,filters FROM auralife.report_schedules WHERE id=?
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("format", rs.getString("export_format"));
                item.put("filters", rs.getString("filters"));
                return item;
            }, scheduleId);
        if (existing.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND,
            "REPORT_SCHEDULE_NOT_FOUND", "The report schedule was not found.");
        String format = request.format() == null || request.format().isBlank()
            ? (String) existing.get(0).get("format") : validateFormat(request.format());
        ReportFilters filters = request.filters() == null
            ? parseFilters((String) existing.get(0).get("filters")) : normalize(request.filters());
        jdbc.update("""
            UPDATE auralife.report_schedules SET enabled=?,recipient_emails=?::text[],
                export_format=?,filters=?::jsonb,updated_at=now() WHERE id=?
            """, request.enabled(), request.recipientEmails().toArray(String[]::new),
            format, json(filters.toMap()), scheduleId);
        return Map.of("id", scheduleId, "status", "UPDATED");
    }

    public List<Map<String, Object>> scheduleDeliveries(UUID scheduleId) {
        return jdbc.query("""
            SELECT id,schedule_id,history_id,recipient_email,status,sent_at,error_message,created_at
            FROM auralife.report_schedule_deliveries
            WHERE schedule_id=? ORDER BY created_at DESC
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("scheduleId", rs.getObject("schedule_id", UUID.class));
                item.put("historyId", rs.getObject("history_id", UUID.class));
                item.put("recipientEmail", rs.getString("recipient_email"));
                item.put("status", rs.getString("status"));
                item.put("sentAt", rs.getObject("sent_at", OffsetDateTime.class));
                item.put("errorMessage", rs.getString("error_message"));
                item.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                return item;
            }, scheduleId);
    }

    @Scheduled(fixedDelay = 60000)
    public void runScheduledReports() {
        List<UUID> scheduleIds = jdbc.queryForList("""
            SELECT id FROM auralife.report_schedules
            WHERE enabled=true AND next_run_at<=now()
            ORDER BY next_run_at ASC LIMIT 20
            """, UUID.class);
        for (UUID scheduleId : scheduleIds) {
            try {
                runSchedule(scheduleId);
            } catch (Exception ex) {
                LOGGER.error("Scheduled report {} failed.", scheduleId, ex);
            }
        }
    }

    @Scheduled(cron = "0 15 2 * * *", zone = "Asia/Kolkata")
    public void expireReportHistory() {
        jdbc.update("""
            UPDATE auralife.report_history
            SET status='EXPIRED',file_data=NULL,file_name=NULL,media_type=NULL,
                file_size_bytes=NULL,error_message='Report retention period expired',
                completed_at=COALESCE(completed_at,now())
            WHERE status='READY' AND expires_at<now()
            """);
    }

    private void runSchedule(UUID scheduleId) {
        List<ScheduleRow> schedules = jdbc.query("""
            SELECT id,created_by,report_key,frequency,filters,export_format,recipient_emails
            FROM auralife.report_schedules WHERE id=? AND enabled=true
            """, (rs, row) -> new ScheduleRow(
                rs.getObject("id", UUID.class),
                rs.getObject("created_by", UUID.class),
                rs.getString("report_key"),
                rs.getString("frequency"),
                rs.getString("filters"),
                rs.getString("export_format"),
                rs.getObject("recipient_emails", String[].class)
            ), scheduleId);
        if (schedules.isEmpty()) return;
        ScheduleRow schedule = schedules.get(0);
        ReportDefinition definition = allowedDefinition("ADMIN", schedule.reportKey());
        ReportFilters filters = parseFilters(schedule.filters());
        UUID historyId = insertHistory(definition.key(), definition.category(), definition.title(),
            schedule.createdBy(), "ADMIN", schedule.format(), filters);
        try {
            updateHistoryRunning(historyId);
            ReportData data = buildData(definition, "ADMIN", schedule.createdBy(), filters, 0, EXPORT_SIZE);
            ReportFile file = exports.export(document(data), schedule.format());
            updateHistoryReady(historyId, file, data.totalElements());
            boolean allSent = true;
            for (String recipient : schedule.recipientEmails()) {
                try {
                    sendScheduledReport(recipient, file, definition.title());
                    insertDelivery(scheduleId, historyId, recipient, "SENT", null);
                } catch (Exception ex) {
                    allSent = false;
                    insertDelivery(scheduleId, historyId, recipient, "FAILED", ex.getMessage());
                }
            }
            jdbc.update("""
                UPDATE auralife.report_schedules
                SET last_run_at=now(),last_status=?,last_error=?,next_run_at=?,
                    updated_at=now() WHERE id=?
                """, allSent ? "SUCCESS" : "FAILED",
                allSent ? null : "One or more scheduled report deliveries failed.",
                nextRunAt(schedule.frequency(), OffsetDateTime.now(INDIA)), scheduleId);
        } catch (Exception ex) {
            updateHistoryFailed(historyId, ex);
            jdbc.update("""
                UPDATE auralife.report_schedules SET last_run_at=now(),last_status='FAILED',
                    last_error=?,next_run_at=?,updated_at=now() WHERE id=?
                """, ex.getMessage(), nextRunAt(schedule.frequency(), OffsetDateTime.now(INDIA)),
                scheduleId);
            throw ex;
        }
    }

    private void sendScheduledReport(String recipient, ReportFile file, String title) throws Exception {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        helper.setFrom(reportSender);
        helper.setTo(recipient);
        helper.setSubject("AuraLife scheduled report - " + title);
        helper.setText("Your scheduled AuraLife report is attached.", false);
        helper.addAttachment(file.filename(), new ByteArrayResource(file.bytes()), file.mediaType());
        mailSender.send(message);
    }

    private void insertDelivery(UUID scheduleId, UUID historyId, String recipient,
        String status, String errorMessage) {
        jdbc.update("""
            INSERT INTO auralife.report_schedule_deliveries(schedule_id,history_id,
                recipient_email,status,sent_at,error_message)
            VALUES (?, ?, ?, ?, ?, ?)
            """, scheduleId, historyId, recipient, status,
            "SENT".equals(status) ? OffsetDateTime.now(INDIA) : null, errorMessage);
    }

    private void generateInBackground(UUID historyId, ReportDefinition definition,
        String role, UUID actorId, ReportFilters filters, String format) {
        try {
            updateHistoryRunning(historyId);
            ReportData data = buildData(definition, role, actorId, filters, 0, EXPORT_SIZE);
            ReportFile file = exports.export(document(data), format);
            updateHistoryReady(historyId, file, data.totalElements());
            audit.record(actorId, "REPORT_GENERATED", "REPORT_HISTORY", historyId,
                null, Map.of("reportKey", definition.key(), "format", format),
                "Report generation completed", "SUCCESS", null, null, null);
        } catch (Exception ex) {
            updateHistoryFailed(historyId, ex);
            LOGGER.error("Report generation {} failed.", historyId, ex);
            audit.record(actorId, "REPORT_GENERATION_FAILED", "REPORT_HISTORY", historyId,
                null, Map.of("reportKey", definition.key(), "format", format),
                ex.getMessage(), "FAILURE", null, null, null);
        }
    }

    private void generateCustomInBackground(UUID historyId, ReportDefinition definition,
        String role, UUID actorId, ReportFilters filters, List<String> columns,
        String groupBy, String sortBy, String format) {
        try {
            updateHistoryRunning(historyId);
            ReportData data = buildData(definition, role, actorId, filters, 0, EXPORT_SIZE);
            ReportData custom = customize(data, columns, groupBy, sortBy);
            ReportFile file = exports.export(document(custom), format);
            updateHistoryReady(historyId, file, data.totalElements());
            audit.record(actorId, "CUSTOM_REPORT_GENERATED", "REPORT_HISTORY", historyId,
                null, Map.of("category", definition.key(), "format", format),
                "Custom report generation completed", "SUCCESS", null, null, null);
        } catch (Exception ex) {
            updateHistoryFailed(historyId, ex);
            LOGGER.error("Custom report generation {} failed.", historyId, ex);
            audit.record(actorId, "CUSTOM_REPORT_GENERATION_FAILED", "REPORT_HISTORY", historyId,
                null, Map.of("category", definition.key(), "format", format),
                ex.getMessage(), "FAILURE", null, null, null);
        }
    }

    private ReportData buildData(ReportDefinition definition, String role, UUID actorId,
        ReportFilters filters, int page, int size) {
        ReportSql reportSql = reportSql(definition, role, actorId, normalize(filters));
        Long total = jdbc.queryForObject(
            "SELECT count(*) FROM (" + reportSql.sql() + ") report_rows",
            Long.class, reportSql.args().toArray());
        long totalElements = total == null ? 0L : total;
        int safeSize = Math.max(1, Math.min(size, EXPORT_SIZE));
        int safePage = Math.max(0, page);
        List<Object> detailArgs = new ArrayList<>(reportSql.args());
        detailArgs.add(safeSize);
        detailArgs.add((long) safePage * safeSize);
        List<Map<String, Object>> rows = jdbc.query(
            "SELECT * FROM (" + reportSql.sql() + ") report_rows ORDER BY "
                + definition.orderBy() + " LIMIT ? OFFSET ?",
            (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                for (ReportColumn column : definition.columns()) {
                    item.put(column.key(), rs.getObject(column.key()));
                }
                return item;
            }, detailArgs.toArray());
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalElements", totalElements);
        summary.put("rowsReturned", rows.size());
        summary.put("page", safePage + 1);
        summary.put("size", safeSize);
        summary.put("filters", normalize(filters).toMap());
        return new ReportData(definition.title(), definition.category(), definition.columns(),
            rows, summary, safePage, safeSize, totalElements,
            (int) Math.ceil((double) totalElements / safeSize));
    }

    private ReportSql reportSql(ReportDefinition definition, String role, UUID actorId,
        ReportFilters filters) {
        String baseSql = definition.baseSql();
        int markerIndex = baseSql.indexOf(REPORT_FILTERS_MARKER);
        String suffix = "";
        StringBuilder sql;
        if (markerIndex >= 0) {
            sql = new StringBuilder(baseSql.substring(0, markerIndex));
            suffix = baseSql.substring(markerIndex + REPORT_FILTERS_MARKER.length());
        } else {
            sql = new StringBuilder(baseSql);
        }
        sql.append(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (definition.fixedStatus() != null) {
            sql.append(" AND ").append(definition.fixedStatus());
        }
        if (role.equals("HEALER") && definition.healerScope() != null) {
            sql.append(" ").append(definition.healerScope());
            args.add(actorId);
        } else if (role.equals("CUSTOMER") && definition.customerScope() != null) {
            sql.append(" ").append(definition.customerScope());
            args.add(actorId);
        }
        if (filters.from() != null) {
            sql.append(" AND ").append(definition.dateColumn()).append(" >= ?");
            args.add(definition.dateIsTimestamp()
                ? filters.from().atStartOfDay(INDIA).toOffsetDateTime() : filters.from());
        }
        if (filters.to() != null) {
            sql.append(" AND ").append(definition.dateColumn()).append(" < ?");
            args.add(definition.dateIsTimestamp()
                ? filters.to().plusDays(1).atStartOfDay(INDIA).toOffsetDateTime()
                : filters.to().plusDays(1));
        }
        if (filters.customerId() != null && definition.customerColumn() != null) {
            sql.append(" AND ").append(definition.customerColumn()).append("=?");
            args.add(filters.customerId());
        }
        if (filters.episodeId() != null && definition.episodeColumn() != null) {
            sql.append(" AND ").append(definition.episodeColumn()).append("=?");
            args.add(filters.episodeId());
        }
        if (filters.healerId() != null && definition.healerColumn() != null) {
            sql.append(" AND ").append(definition.healerColumn()).append("=?");
            args.add(filters.healerId());
        }
        if (hasText(filters.customerName()) && definition.customerNameColumn() != null) {
            sql.append(" AND lower(").append(definition.customerNameColumn())
                .append(") LIKE lower(?)");
            args.add("%" + filters.customerName().trim() + "%");
        }
        if (hasText(filters.sessionStatus()) && definition.sessionStatusColumn() != null) {
            sql.append(" AND ").append(definition.sessionStatusColumn()).append("=?");
            args.add(filters.sessionStatus().trim().toUpperCase(Locale.ROOT));
        }
        if (hasText(filters.bookingStatus()) && definition.bookingStatusColumn() != null) {
            sql.append(" AND ").append(definition.bookingStatusColumn()).append("=?");
            args.add(filters.bookingStatus().trim().toUpperCase(Locale.ROOT));
        }
        if (hasText(filters.packageType()) && definition.packageTypeColumn() != null) {
            sql.append(" AND ").append(definition.packageTypeColumn()).append("=?");
            args.add(filters.packageType().trim().toUpperCase(Locale.ROOT));
        }
        if (hasText(filters.communicationChannel()) && definition.channelColumn() != null) {
            sql.append(" AND ").append(definition.channelColumn()).append("=?");
            args.add(filters.communicationChannel().trim().toUpperCase(Locale.ROOT));
        }
        if (hasText(filters.paymentStatus()) && definition.paymentStatusColumn() != null) {
            sql.append(" AND ").append(definition.paymentStatusColumn()).append("=?");
            args.add(filters.paymentStatus().trim().toUpperCase(Locale.ROOT));
        }
        if (hasText(filters.status()) && definition.statusColumn() != null) {
            sql.append(" AND ").append(definition.statusColumn()).append("=?");
            args.add(filters.status().trim().toUpperCase(Locale.ROOT));
        }
        return new ReportSql(sql.append(suffix).toString(), args);
    }

    private ReportData customize(ReportData data, List<String> requestedColumns,
        String groupBy, String sortBy) {
        validateCustomSelection(data.columns(), requestedColumns, groupBy, sortBy);
        Map<String, ReportColumn> allowed = data.columns().stream()
            .filter(column -> column != null)
            .collect(Collectors.toMap(column -> column.key(), column -> column));
        List<ReportColumn> selected = requestedColumns.stream()
            .map(allowed::get).toList();
        List<ReportColumn> selectedColumns = selected;
        List<Map<String, Object>> rows = data.rows().stream()
            .map(row -> {
                Map<String, Object> selectedRow = selectedColumns.stream().collect(Collectors.toMap(
                    column -> column == null ? "" : column.key(),
                    column -> column == null ? null : row.get(column.key()),
                    (first, second) -> first, LinkedHashMap::new));
                return mapValue(selectedRow);
            })
            .toList();
        if (groupBy != null) {
            Map<Object, List<Map<String, Object>>> groups = rows.stream()
                .collect(Collectors.groupingBy(row -> row.get(groupBy), LinkedHashMap::new,
                    Collectors.toList()));
            rows = groups.values().stream().map(group -> {
                Map<String, Object> first = new LinkedHashMap<>(group.get(0));
                first.put("group_count", group.size());
                return first;
            }).toList();
            selected = new ArrayList<>(selected);
            selected.add(new ReportColumn("group_count", "Group Count", false, false));
        }
        if (sortBy != null) {
            rows = rows.stream().sorted((left, right) ->
                compare(left.get(sortBy), right.get(sortBy))).toList();
        }
        Map<String, Object> summary = new LinkedHashMap<>(data.summary());
        summary.put("rowsReturned", rows.size());
        return new ReportData(data.title(), data.category(), selected, rows, summary,
            data.page(), data.size(), rows.size(), data.totalPages());
    }

    private void validateCustomSelection(List<ReportColumn> columns,
        List<String> requestedColumns, String groupBy, String sortBy) {
        Map<String, ReportColumn> allowed = columns.stream()
            .filter(column -> column != null)
            .collect(Collectors.toMap(column -> column.key(), column -> column));
        for (String requestedColumn : requestedColumns) {
            if (!allowed.containsKey(requestedColumn)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "CUSTOM_COLUMNS_INVALID",
                    "The requested custom report column is not authorized.");
            }
        }
        if (requestedColumns.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CUSTOM_COLUMNS_INVALID",
                "No authorized custom report columns were selected.");
        }
        if (groupBy != null && (!allowed.containsKey(groupBy)
            || !requestedColumns.contains(groupBy))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CUSTOM_GROUP_INVALID",
                "The requested grouping field is not authorized.");
        }
        if (sortBy != null && ((!requestedColumns.contains(sortBy)
            && !"group_count".equals(sortBy))
            || ("group_count".equals(sortBy) && groupBy == null))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CUSTOM_SORT_INVALID",
                "The requested sorting field is not authorized.");
        }
    }

    private int compare(Object left, Object right) {
        if (left == null && right == null) return 0;
        if (left == null) return 1;
        if (right == null) return -1;
        if (left instanceof Number leftNumber && right instanceof Number rightNumber) {
            return Double.compare(leftNumber.doubleValue(), rightNumber.doubleValue());
        }
        return String.valueOf(left).compareToIgnoreCase(String.valueOf(right));
    }

    private UUID insertHistory(String reportKey, String category, String title, UUID actorId,
        String role, String format, ReportFilters filters) {
        return jdbc.queryForObject("""
            INSERT INTO auralife.report_history(report_key,category,title,generated_by,actor_role,
                filters,export_format,status)
            VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, 'QUEUED')
            RETURNING id
            """, UUID.class, reportKey, category, title, actorId, role,
            json(filters.toMap()), format);
    }

    private void updateHistoryRunning(UUID historyId) {
        jdbc.update("UPDATE auralife.report_history SET status='RUNNING' WHERE id=?", historyId);
    }

    private void updateHistoryReady(UUID historyId, ReportFile file, long recordCount) {
        jdbc.update("""
            UPDATE auralife.report_history SET status='READY',file_data=?,file_name=?,
                media_type=?,file_size_bytes=?,record_count=?,completed_at=now() WHERE id=?
            """, file.bytes(), file.filename(), file.mediaType(), (long) file.bytes().length,
            recordCount, historyId);
    }

    private void updateHistoryFailed(UUID historyId, Exception ex) {
        jdbc.update("""
            UPDATE auralife.report_history SET status='FAILED',error_message=?,
                completed_at=now() WHERE id=?
            """, ex.getMessage() == null ? "Report generation failed." : ex.getMessage(), historyId);
    }

    private ReportDocument document(ReportData data) {
        return new ReportDocument(data.title(), data.columns(), data.rows(),
            data.filters(), data.summary(), OffsetDateTime.now(INDIA));
    }

    private ReportFilters normalize(ReportFilters filters) {
        return filters == null ? new ReportFilters(null, null, null, null, null,
            null, null, null, null, null, null, null) : filters;
    }

    private ReportFilters parseFilters(String json) {
        try {
            return mapper.readValue(json, ReportFilters.class);
        } catch (JacksonException ex) {
            throw new IllegalStateException("The saved report filters are invalid.", ex);
        }
    }

    private String json(Map<String, Object> values) {
        try {
            return mapper.writeValueAsString(values);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Report filters could not be serialized.", ex);
        }
    }

    private String validateFormat(String format) {
        String value = format == null ? "" : format.toUpperCase(Locale.ROOT);
        if (!FORMATS.contains(value)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REPORT_FORMAT_INVALID",
                "Use CSV, EXCEL, or PDF.");
        }
        return value;
    }

    private String validateFrequency(String frequency) {
        String value = frequency == null ? "" : frequency.toUpperCase(Locale.ROOT);
        if (!FREQUENCIES.contains(value)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REPORT_FREQUENCY_INVALID",
                "Use DAILY, WEEKLY, MONTHLY, QUARTERLY, or ANNUAL.");
        }
        return value;
    }

    private OffsetDateTime nextRunAt(String frequency, OffsetDateTime current) {
        return switch (frequency) {
            case "DAILY" -> current.plusDays(1);
            case "WEEKLY" -> current.plusWeeks(1);
            case "MONTHLY" -> current.plusMonths(1);
            case "QUARTERLY" -> current.plusMonths(3);
            case "ANNUAL" -> current.plusYears(1);
            default -> throw new IllegalArgumentException("Unsupported schedule frequency.");
        };
    }

    private ReportDefinition allowedDefinition(String role, String reportKey) {
        ensureRole(role);
        String key = reportKey == null ? "" : reportKey.toUpperCase(Locale.ROOT);
        ReportDefinition definition = REPORTS.get(key);
        if (definition == null || !roleAllowed(role, key)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "REPORT_ACCESS_DENIED",
                "This report is not available for your role.");
        }
        return definition;
    }

    private boolean roleAllowed(String role, String reportKey) {
        return switch (role) {
            case "ADMIN" -> true;
            case "LEAD_PRACTITIONER" -> Set.of(
                "TOTAL_CUSTOMERS", "CUSTOMER_PROFILES", "ACTIVE_CUSTOMERS",
                "HEALING_EPISODES", "INITIAL_ASSESSMENTS", "BOOKINGS",
                "SESSION_COMPLETION", "HEALER_PERFORMANCE", "HEALER_ASSIGNMENTS",
                "HEALER_AVAILABILITY", "CUSTOMER_PROGRESS", "COMMUNICATION",
                "PACKAGES", "FEEDBACK", "DOCUMENTATION").contains(reportKey);
            case "HEALER" -> Set.of(
                "TOTAL_CUSTOMERS", "CUSTOMER_PROFILES", "ACTIVE_CUSTOMERS",
                "HEALING_EPISODES", "INITIAL_ASSESSMENTS", "BOOKINGS",
                "SESSION_COMPLETION", "HEALER_PERFORMANCE", "HEALER_ASSIGNMENTS",
                "HEALER_AVAILABILITY", "CUSTOMER_PROGRESS", "COMMUNICATION",
                "PACKAGES", "FEEDBACK", "DOCUMENTATION").contains(reportKey);
            case "CUSTOMER" -> Set.of(
                "TOTAL_CUSTOMERS", "CUSTOMER_PROFILES", "ACTIVE_CUSTOMERS",
                "HEALING_EPISODES", "INITIAL_ASSESSMENTS", "BOOKINGS",
                "SESSION_COMPLETION", "CUSTOMER_PROGRESS", "COMMUNICATION",
                "PACKAGES", "FEEDBACK", "DOCUMENTATION").contains(reportKey);
            default -> false;
        };
    }

    private void ensureRole(String role) {
        if (!Set.of("ADMIN", "LEAD_PRACTITIONER", "HEALER", "CUSTOMER").contains(role)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "REPORT_ROLE_INVALID",
                "The report role is not authorized.");
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static ReportColumn column(String key, String label) {
        return new ReportColumn(key, label, false, false);
    }

    private static ReportColumn column(String key, String label, boolean date, boolean currency) {
        return new ReportColumn(key, label, date, currency);
    }

    private static void addReport(ReportDefinition definition) {
        REPORTS.put(definition.key(), definition);
    }

    private Map<String, Object> historyMap(java.sql.ResultSet rs) throws java.sql.SQLException {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", rs.getObject("id", UUID.class));
        item.put("reportKey", rs.getString("report_key"));
        item.put("category", rs.getString("category"));
        item.put("title", rs.getString("title"));
        item.put("generatedBy", rs.getObject("generated_by", UUID.class));
        item.put("actorRole", rs.getString("actor_role"));
        item.put("filters", rs.getString("filters"));
        item.put("format", rs.getString("export_format"));
        item.put("status", rs.getString("status"));
        item.put("fileName", rs.getString("file_name"));
        item.put("mediaType", rs.getString("media_type"));
        item.put("fileSizeBytes", rs.getObject("file_size_bytes", Long.class));
        item.put("recordCount", rs.getObject("record_count", Long.class));
        item.put("errorMessage", rs.getString("error_message"));
        item.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
        item.put("completedAt", rs.getObject("completed_at", OffsetDateTime.class));
        item.put("expiresAt", rs.getObject("expires_at", OffsetDateTime.class));
        return item;
    }

    private Map<String, Object> scheduleMap(java.sql.ResultSet rs) throws java.sql.SQLException {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", rs.getObject("id", UUID.class));
        item.put("createdBy", rs.getObject("created_by", UUID.class));
        item.put("reportKey", rs.getString("report_key"));
        item.put("category", rs.getString("category"));
        item.put("title", rs.getString("title"));
        item.put("frequency", rs.getString("frequency"));
        item.put("enabled", rs.getBoolean("enabled"));
        item.put("filters", rs.getString("filters"));
        item.put("format", rs.getString("export_format"));
        item.put("recipientEmails", rs.getObject("recipient_emails", String[].class));
        item.put("nextRunAt", rs.getObject("next_run_at", OffsetDateTime.class));
        item.put("lastRunAt", rs.getObject("last_run_at", OffsetDateTime.class));
        item.put("lastStatus", rs.getString("last_status"));
        item.put("lastError", rs.getString("last_error"));
        item.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
        item.put("updatedAt", rs.getObject("updated_at", OffsetDateTime.class));
        return item;
    }

    private ApiException reportNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "REPORT_NOT_FOUND",
            "The report history record was not found.");
    }

    private ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "REPORT_ACCESS_DENIED",
            "This report is not available to your account.");
    }

    private record ReportCard(String key, String title, String category, String description,
        String summaryLabel) {
    }

    private record ReportDefinition(
        String key, String title, String category, boolean financial,
        List<ReportColumn> columns, String baseSql, String orderBy,
        String dateColumn, boolean dateIsTimestamp,
        String customerColumn, String episodeColumn, String healerColumn,
        String sessionStatusColumn, String bookingStatusColumn,
        String packageTypeColumn, String channelColumn, String paymentStatusColumn,
        String statusColumn, String customerScope, String healerScope, String fixedStatus
    ) {
        private ReportDefinition(
            String key, String title, String category, boolean financial,
            List<ReportColumn> columns, String baseSql, String orderBy,
            String dateColumn, boolean dateIsTimestamp,
            String customerColumn, String episodeColumn, String healerColumn,
            String sessionStatusColumn, String bookingStatusColumn,
            String packageTypeColumn, String channelColumn, String paymentStatusColumn,
            String statusColumn, String customerScope, String healerScope
        ) {
            this(key, title, category, financial, columns, baseSql, orderBy,
                dateColumn, dateIsTimestamp, customerColumn, episodeColumn, healerColumn,
                sessionStatusColumn, bookingStatusColumn, packageTypeColumn, channelColumn,
                paymentStatusColumn, statusColumn, customerScope, healerScope, null);
        }

        private String customerNameColumn() {
            return switch (key) {
                case "COMMUNICATION", "DOCUMENTATION", "FEEDBACK" -> "f.customer_name";
                case "HEALER_PERFORMANCE", "HEALER_AVAILABILITY", "EXPENSES",
                    "HEALER_PAYOUTS", "REVENUE_ANALYTICS", "AUDIT_LOGS" -> null;
                default -> "c.full_name";
            };
        }
    }

    private record ReportSql(String sql, List<Object> args) {
    }

    private record ReportData(String title, String category, List<ReportColumn> columns,
        List<Map<String, Object>> rows, Map<String, Object> summary,
        int page, int size, long totalElements, int totalPages) {
        private Map<String, Object> filters() {
            Object value = summary.get("filters");
            if (!(value instanceof Map<?, ?> source)) return Map.of();
            Map<String, Object> result = new LinkedHashMap<>();
            source.forEach((key, item) -> result.put(String.valueOf(key), item));
            return result;
        }
    }

    private record ReportFileRow(UUID generatedBy, String status, byte[] fileData,
        String fileName, String mediaType) {
    }

    private record RetryHistoryRow(UUID generatedBy, String reportKey, String filters,
        String format, String status) {
    }

    private record ScheduleRow(UUID id, UUID createdBy, String reportKey, String frequency,
        String filters, String format, String[] recipientEmails) {
    }

    private static Map<String, Object> mapValue(Object value) {
        if (!(value instanceof Map<?, ?> source)) return Map.of();
        Map<String, Object> converted = new LinkedHashMap<>();
        source.forEach((key, item) -> converted.put(String.valueOf(key), item));
        return converted;
    }
}
