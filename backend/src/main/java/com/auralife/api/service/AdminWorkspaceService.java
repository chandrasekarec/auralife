package com.auralife.api.service;

import com.auralife.api.dto.AdminContactMessageResponse;
import com.auralife.api.dto.AdminAnalyticsResponse;
import com.auralife.api.dto.PracticeSettingsRequest;
import com.auralife.api.dto.AdminCustomerResponse;
import com.auralife.api.dto.CustomerProfileUpdateRequest;
import com.auralife.api.dto.CaseNoteRequest;
import com.auralife.api.dto.CaseStatusUpdateRequest;
import com.auralife.api.dto.CaseEpisodeCreateRequest;
import com.auralife.api.dto.CaseEpisodeUpdateRequest;
import com.auralife.api.dto.CaseAssignmentRequest;
import com.auralife.api.dto.CaseAssignmentRemovalRequest;
import com.auralife.api.dto.CaseAssignmentStatusRequest;
import com.auralife.api.dto.CaseProgressNoteRequest;
import com.auralife.api.dto.CustomerSessionCreateRequest;
import com.auralife.api.dto.ApprovalSubmitRequest;
import com.auralife.api.dto.AdminDashboardResponse;
import com.auralife.api.dto.AdminHealerResponse;
import com.auralife.api.dto.AdminSessionResponse;
import com.auralife.api.dto.ContactMessageStatusUpdateRequest;
import com.auralife.api.dto.PageResponse;
import com.auralife.api.dto.SessionStatusUpdateRequest;
import com.auralife.api.entity.TherapySessionStatus;
import com.auralife.api.exception.ApiException;
import com.auralife.api.phone.PhoneNumberSupport;
import com.auralife.api.time.IndiaTime;
import java.sql.Array;
import java.sql.Timestamp;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AdminWorkspaceService {
    private static final int MAX_PAGE_SIZE = 100;
    private final JdbcTemplate jdbcTemplate;
    private final ApprovalWorkflowService approvals;
    private final SessionLimitPolicy sessionLimits;
    private final EncryptedHealerNoteService encryptedNotes;
    private final NotificationService notifications;
    private final PdfVersionHistoryService pdfVersions;

    public AdminWorkspaceService(
        JdbcTemplate jdbcTemplate,
        ApprovalWorkflowService approvals,
        SessionLimitPolicy sessionLimits,
        EncryptedHealerNoteService encryptedNotes,
        NotificationService notifications,
        PdfVersionHistoryService pdfVersions
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.approvals = approvals;
        this.sessionLimits = sessionLimits;
        this.encryptedNotes = encryptedNotes;
        this.notifications = notifications;
        this.pdfVersions = pdfVersions;
    }

    @Transactional(readOnly = true)
    public AdminDashboardResponse dashboard() {
        return jdbcTemplate.queryForObject("""
            SELECT
              (SELECT count(*) FROM auralife.customers) AS customers,
              (SELECT count(*) FROM auralife.appointments WHERE status = 'PENDING') AS pending_appointments,
              (SELECT count(*) FROM auralife.appointments WHERE status IN ('CONFIRMED', 'RESCHEDULED')) AS confirmed_appointments,
              (SELECT count(*) FROM auralife.therapy_sessions WHERE status = 'COMPLETED') AS completed_sessions,
              (SELECT count(*) FROM auralife.contact_messages WHERE status <> 'CLOSED') AS open_contact_messages,
              (SELECT count(*) FROM auralife.case_episodes) AS total_cases,
              (SELECT count(*) FROM auralife.case_episodes WHERE status = 'ACTIVE') AS active_cases,
              (SELECT count(*) FROM auralife.case_episodes WHERE status = 'COMPLETED') AS completed_cases,
              (SELECT count(*) FROM auralife.appointments) AS total_bookings,
              (SELECT count(*) FROM auralife.appointments WHERE status IN ('CONFIRMED', 'RESCHEDULED') AND scheduled_start_at >= now()) AS upcoming_sessions,
              (SELECT COALESCE(sum(amount), 0) FROM auralife.payments WHERE status = 'PAID') AS revenue_collected,
              (SELECT COALESCE(sum(amount), 0) FROM auralife.payments WHERE status = 'PENDING') AS pending_payments
            """, (rs, row) -> new AdminDashboardResponse(
                rs.getLong("customers"), rs.getLong("pending_appointments"),
                rs.getLong("confirmed_appointments"), rs.getLong("completed_sessions"),
                rs.getLong("open_contact_messages"), rs.getLong("total_cases"),
                rs.getLong("active_cases"), rs.getLong("completed_cases"),
                rs.getLong("total_bookings"), rs.getLong("upcoming_sessions"),
                rs.getBigDecimal("revenue_collected"), rs.getBigDecimal("pending_payments")
            ));
    }

    @Transactional
    public Map<String, Object> updatePracticeSettings(PracticeSettingsRequest request) {
        if (request.leadDailyCapacity() != null
            && (request.leadDailyCapacity() < 10 || request.leadDailyCapacity() > 15)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_LEAD_CAPACITY",
                "Lead practitioner daily capacity must be between 10 and 15.");
        }
        upsertSetting("active_session_rate", request.activeSessionRate().toPlainString());
        upsertSetting("maintenance_session_rate", request.maintenanceSessionRate().toPlainString());
        if (request.leadDailyCapacity() != null) {
            upsertSetting("lead_daily_capacity", request.leadDailyCapacity().toString());
        }
        return practiceSettings();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> practiceSettings() {
        BigDecimal active = settingAmount("active_session_rate", "300");
        BigDecimal maintenance = settingAmount("maintenance_session_rate", "250");
        Integer leadCapacity = jdbcTemplate.queryForObject(
            "SELECT COALESCE((SELECT value::int FROM auralife.practice_settings WHERE key = 'lead_daily_capacity'), 10)",
            Integer.class
        );
        return Map.of(
            "activeSessionRate", active,
            "maintenanceSessionRate", maintenance,
            "leadDailyCapacity", leadCapacity
        );
    }

    @Transactional
    public Map<String, Object> startNewCaseEpisode(
        UUID customerId,
        UUID healerId,
        String primaryAilment,
        String complexityTag,
        UUID actorId
    ) {
        Integer customerCount = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.customers WHERE id = ?", Integer.class, customerId);
        if (customerCount == null || customerCount == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CUSTOMER_NOT_FOUND", "Customer was not found.");
        }
        String caseRef = "CASE-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        UUID episodeId = jdbcTemplate.queryForObject("""
            INSERT INTO auralife.case_episodes
              (customer_id, case_ref, healer_id, primary_ailment, complexity_tag, status, start_date)
            VALUES (?, ?, ?, ?, ?, 'ACTIVE', current_date)
            RETURNING id
            """, UUID.class,
            customerId,
            caseRef,
            healerId,
            primaryAilment,
            (complexityTag == null || complexityTag.isBlank()) ? "SIMPLE_PHYSICAL" : complexityTag
        );
        if (healerId != null) {
            assignCaseHealers(episodeId, new CaseAssignmentRequest(
                List.of(healerId), "Initial case assignment",
                LocalDate.now(IndiaTime.ZONE), null, null, "PRIMARY", null), actorId);
        }
        createInitialBaseline(episodeId, null, primaryAilment,
            java.time.LocalDate.now(IndiaTime.ZONE));
        return Map.of("id", episodeId, "caseRef", caseRef);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> caseDashboard(
        String search, UUID customerId, UUID healerId, String status, UUID categoryId
    ) {
        StringBuilder sql = new StringBuilder("""
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id = ce.customer_id
            LEFT JOIN auralife.healers h ON h.id = ce.healer_id
            LEFT JOIN auralife.wellness_categories wc ON wc.id = ce.wellness_category_id
            LEFT JOIN auralife.programs p ON p.id = ce.program_id
            WHERE 1=1
            """);
        List<Object> params = new java.util.ArrayList<>();
        if (StringUtils.hasText(search)) {
            sql.append(" AND (lower(ce.case_ref) LIKE ? OR lower(ce.title) LIKE ? OR lower(c.full_name) LIKE ? OR c.id::text LIKE ?)");
            String term = "%" + search.trim().toLowerCase() + "%";
            params.add(term); params.add(term); params.add(term); params.add(term);
        }
        if (customerId != null) { sql.append(" AND ce.customer_id = ?"); params.add(customerId); }
        if (healerId != null) {
            sql.append(" AND EXISTS (SELECT 1 FROM auralife.case_assignment_history cah WHERE cah.case_episode_id = ce.id AND cah.healer_id = ? AND cah.unassigned_at IS NULL)");
            params.add(healerId);
        }
        if (StringUtils.hasText(status)) { sql.append(" AND ce.status = ?"); params.add(status); }
        if (categoryId != null) { sql.append(" AND ce.wellness_category_id = ?"); params.add(categoryId); }

        Map<String, Object> totals = jdbcTemplate.queryForMap("""
            SELECT count(*)::bigint AS total,
              count(*) FILTER (WHERE status='ACTIVE')::bigint AS active,
              count(*) FILTER (WHERE status='PENDING_REVIEW')::bigint AS pending,
              count(*) FILTER (WHERE status='ON_HOLD')::bigint AS on_hold,
              count(*) FILTER (WHERE status='COMPLETED')::bigint AS completed,
              count(*) FILTER (WHERE status='CANCELLED')::bigint AS cancelled
            FROM auralife.case_episodes
            """);

        sql.append(" ORDER BY ce.updated_at DESC");
        List<Map<String, Object>> cases = jdbcTemplate.query("""
            SELECT ce.id, ce.case_ref, ce.title, ce.status, ce.priority, ce.start_date,
                   ce.completion_date, ce.created_at, ce.updated_at,
                   ce.primary_wellness_concern, ce.primary_ailment, ce.customer_goals,
                   ce.description, ce.preferred_session_format, ce.preferred_language,
                   c.id AS customer_id, c.full_name AS customer_name,
                   h.id AS healer_id, h.display_name AS healer_name,
                   wc.id AS category_id, wc.name AS category_name,
                   ce.wellness_subcategory_id,
                   p.id AS program_id, p.slug AS program_name
            """ + sql, (rs, row) -> {
                Map<String, Object> map = new java.util.LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("caseRef", rs.getString("case_ref"));
                map.put("title", rs.getString("title"));
                map.put("status", rs.getString("status"));
                map.put("priority", rs.getString("priority"));
                map.put("startDate", rs.getObject("start_date", LocalDate.class));
                map.put("completionDate", rs.getObject("completion_date", LocalDate.class));
                map.put("createdAt", rs.getTimestamp("created_at").toInstant());
                map.put("updatedAt", rs.getTimestamp("updated_at").toInstant());
                map.put("customerId", rs.getObject("customer_id", UUID.class));
                map.put("customerName", rs.getString("customer_name"));
                map.put("healerId", rs.getObject("healer_id", UUID.class));
                map.put("healerName", rs.getString("healer_name"));
                map.put("categoryId", rs.getObject("category_id", UUID.class));
                map.put("category", rs.getString("category_name"));
                map.put("subcategoryId", rs.getObject("wellness_subcategory_id", UUID.class));
                map.put("programId", rs.getObject("program_id", UUID.class));
                map.put("program", rs.getString("program_name"));
                map.put("primaryConcern", rs.getString("primary_wellness_concern") == null
                    ? rs.getString("primary_ailment") : rs.getString("primary_wellness_concern"));
                map.put("customerGoals", rs.getString("customer_goals"));
                map.put("description", rs.getString("description"));
                map.put("preferredSessionFormat", rs.getString("preferred_session_format"));
                map.put("preferredLanguage", rs.getString("preferred_language"));
                return map;
            }, params.toArray());

        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("totals", totals);
        result.put("cases", cases);
        return result;
    }

    @Transactional
    public Map<String, Object> createCaseEpisode(CaseEpisodeCreateRequest request, UUID actorId) {
        Integer customerCount = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.customers WHERE id = ?", Integer.class, request.customerId());
        if (customerCount == null || customerCount == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CUSTOMER_NOT_FOUND", "Customer was not found.");
        }
        String status = StringUtils.hasText(request.status()) ? request.status() : "DRAFT";
        String priority = StringUtils.hasText(request.priority()) ? request.priority() : "NORMAL";
        String caseRef = "CASE-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        UUID caseId = jdbcTemplate.queryForObject("""
            INSERT INTO auralife.case_episodes (
              customer_id, case_ref, title, wellness_category_id, wellness_subcategory_id, program_id,
              description, primary_wellness_concern, primary_ailment, affected_body_area,
              concern_started_date, previous_treatments, customer_goals,
              background_information, preferred_session_format, preferred_language,
              preferred_days, preferred_time, special_instructions, additional_notes,
              priority, status, start_date, healer_id, created_by,
              consent_accepted, consent_accepted_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            RETURNING id
            """, UUID.class, request.customerId(), caseRef, request.title().trim(),
            request.wellnessCategoryId(), request.wellnessSubcategoryId(), request.programId(),
            request.description(), request.primaryWellnessConcern(), request.primaryWellnessConcern(),
            request.affectedBodyArea(), request.concernStartedDate(), request.previousTreatments(),
            request.customerGoals(), request.backgroundInformation(),
            StringUtils.hasText(request.preferredSessionFormat()) ? request.preferredSessionFormat() : "DISTANCE",
            StringUtils.hasText(request.preferredLanguage()) ? request.preferredLanguage() : "English",
            request.preferredDays(), request.preferredTime(), request.specialInstructions(),
            request.additionalNotes(), priority, status,
            request.startDate() == null ? java.time.LocalDate.now(IndiaTime.ZONE) : request.startDate(),
            request.healerId(), actorId,
            Boolean.TRUE.equals(request.consentConfirmed()),
            Boolean.TRUE.equals(request.consentConfirmed()) ? java.time.OffsetDateTime.now(IndiaTime.ZONE) : null);

        jdbcTemplate.update("""
            INSERT INTO auralife.case_status_history(case_episode_id, from_status, to_status, changed_by, reason)
            VALUES (?, NULL, ?, ?, 'Initial case creation')
            """, caseId, status, actorId);
        jdbcTemplate.update("""
            INSERT INTO auralife.case_timeline(
              case_episode_id, event_type, title, description, actor_user_id,
              event_reference, source_type, source_id)
            VALUES (?, 'CASE_CREATED', 'Case created', ?, ?, ?, 'CASE_EPISODE', ?)
            ON CONFLICT DO NOTHING
            """, caseId, "Case " + caseRef + " was created.", actorId,
            "case:" + caseId + ":created", caseId);
        if (request.healerId() != null) {
            assignCaseHealers(caseId, new CaseAssignmentRequest(
                List.of(request.healerId()), "Initial case assignment",
                request.startDate() == null ? LocalDate.now(IndiaTime.ZONE) : request.startDate(),
                null, null, "PRIMARY", null), actorId);
            jdbcTemplate.update("""
                INSERT INTO auralife.case_timeline(
                  case_episode_id, event_type, title, actor_user_id,
                  event_reference, source_type, source_id)
                VALUES (?, 'HEALER_ASSIGNED', 'Healer assigned', ?, ?, 'HEALER', ?)
                ON CONFLICT DO NOTHING
                """, caseId, actorId,
                "case:" + caseId + ":assignment:" + request.healerId(), request.healerId());
        }
        Map<String, Object> customer = jdbcTemplate.queryForMap("""
            SELECT full_name,guest_email,phone_e164
            FROM auralife.customers WHERE id=?
            """, request.customerId());
        String customerName = (String) customer.get("full_name");
        String email = (String) customer.get("guest_email");
        String phone = (String) customer.get("phone_e164");
        notifications.enqueueCustomerEvent(
            request.customerId(), customerName, email, phone, caseId, caseId,
            "CASE_EPISODE", "NEW_CASE_REGISTERED", "New AuraLife case registered",
            "Dear " + customerName + ", your AuraLife case " + caseRef
                + " has been registered.",
            "new-case:" + caseId,
            Map.of("customerName", customerName, "bookingId", caseRef));
        if (request.healerId() != null) {
            String healerName = jdbcTemplate.queryForObject(
                "SELECT display_name FROM auralife.healers WHERE id=?",
                String.class, request.healerId());
            notifications.enqueueCustomerEvent(
                request.customerId(), customerName, email, phone, caseId, caseId,
                "CASE_EPISODE", "HEALER_ASSIGNED", "Healer assigned",
                "Dear " + customerName + ", healer " + healerName
                    + " has been assigned to your AuraLife case.",
                "healer-assigned:" + caseId + ":" + request.healerId(),
                Map.of("customerName", customerName, "healerName", healerName,
                    "bookingId", caseRef));
        }
        createInitialBaseline(caseId, actorId, request.primaryWellnessConcern(),
            request.startDate() == null
                ? java.time.LocalDate.now(IndiaTime.ZONE) : request.startDate());
        return caseDetail(caseId, actorId);
    }

    private void createInitialBaseline(UUID caseId, UUID actorId,
        String primaryConcern, java.time.LocalDate assessmentDate) {
        jdbcTemplate.update("""
            INSERT INTO auralife.case_notes(
                case_episode_id, author_id, note_type, content, entry_type,
                recorded_at, progress_payload, version_group_id, version_number,
                is_current, approval_status, shared_with_customer, session_observation
            )
            VALUES (?, ?, 'PROGRESS',
                    'Initial baseline assessment created for this case.',
                    'BASELINE', ?::timestamptz,
                    jsonb_build_object(
                        'primaryConcern', COALESCE(?,''),
                        'assessmentMethodology', 'Initial case assessment',
                        'assessedBy', ?,
                        'measurements', '[]'::jsonb,
                        'customerVisibleMetrics', '[]'::jsonb
                    ),
                    gen_random_uuid(), 1, true, 'DRAFT', false, false)
            """, caseId, actorId,
            assessmentDate.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime(),
            primaryConcern, actorId);
    }

    @Transactional
    public Map<String, Object> updateCaseEpisode(UUID caseId, CaseEpisodeUpdateRequest request, UUID actorId) {
        if (jdbcTemplate.queryForObject("SELECT count(*) FROM auralife.case_episodes WHERE id = ?", Integer.class, caseId) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CASE_NOT_FOUND", "Case was not found.");
        }
        jdbcTemplate.update("""
            UPDATE auralife.case_episodes SET
              title = COALESCE(?, title),
              wellness_category_id = ?, wellness_subcategory_id = ?, program_id = ?,
              description = COALESCE(?, description),
              primary_wellness_concern = COALESCE(?, primary_wellness_concern),
              primary_ailment = COALESCE(?, primary_ailment),
              customer_goals = COALESCE(?, customer_goals),
              background_information = COALESCE(?, background_information),
              preferred_session_format = COALESCE(?, preferred_session_format),
              preferred_language = COALESCE(?, preferred_language),
              special_instructions = COALESCE(?, special_instructions),
              additional_notes = COALESCE(?, additional_notes),
              start_date = COALESCE(?, start_date),
              priority = COALESCE(?, priority),
              updated_at = now()
            WHERE id = ?
            """, request.title(), request.wellnessCategoryId(), request.wellnessSubcategoryId(), request.programId(),
            request.description(), request.primaryWellnessConcern(), request.primaryWellnessConcern(),
            request.customerGoals(), request.backgroundInformation(), request.preferredSessionFormat(),
            request.preferredLanguage(), request.specialInstructions(), request.additionalNotes(),
            request.startDate(), request.priority(), caseId);
        jdbcTemplate.update("""
            INSERT INTO auralife.case_timeline(
              case_episode_id, event_type, title, description, actor_user_id,
              event_reference, source_type, source_id)
            VALUES (?, 'CASE_UPDATED', 'Case details updated',
                    'Restricted case details were modified.', ?, ?, 'CASE_EPISODE', ?)
            ON CONFLICT DO NOTHING
            """, caseId, actorId,
            "case:" + caseId + ":updated:" + request.hashCode(), caseId);
        return caseDetail(caseId, actorId);
    }

    private void upsertSetting(String key, String value) {
        jdbcTemplate.update("""
            INSERT INTO auralife.practice_settings (key, value)
            VALUES (?, ?)
            ON CONFLICT (key) DO UPDATE SET value = excluded.value, updated_at = now()
            """, key, value);
    }

    private BigDecimal settingAmount(String key, String fallback) {
        String value = jdbcTemplate.queryForObject(
            "SELECT COALESCE((SELECT value FROM auralife.practice_settings WHERE key = ?), ?)",
            String.class,
            key,
            fallback
        );
        try {
            return new BigDecimal(value);
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INVALID_PRACTICE_SETTING",
                "A practice pricing setting is invalid.");
        }
    }

    @Transactional(readOnly = true)
    public AdminAnalyticsResponse analytics(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ANALYTICS_RANGE",
                "The end date must be on or after the start date.");
        }
        BigDecimal today = paidAmount(
            "WHERE p.status = 'PAID' AND date(p.paid_at) = current_date");
        BigDecimal thisWeek = paidAmount(
            "WHERE p.status = 'PAID' AND p.paid_at >= date_trunc('week', now())");
        BigDecimal thisMonth = paidAmount(
            "WHERE p.status = 'PAID' AND p.paid_at >= date_trunc('month', now())");
        BigDecimal activePackages = paidAmount(
            "WHERE p.status = 'PAID' AND hp.maintenance_plan IS NULL");
        BigDecimal maintenancePlans = paidAmount(
            "WHERE p.status = 'PAID' AND hp.maintenance_plan IS NOT NULL");
        BigDecimal pendingBalance = jdbcTemplate.queryForObject(
            "SELECT COALESCE(sum(amount), 0) FROM auralife.payments WHERE status = 'PENDING'",
            BigDecimal.class);

        Long trialAttendees = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.appointments WHERE booking_type = 'THURSDAY_CAMP' AND status = 'COMPLETED'",
            Long.class);
        Long conversions = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.healing_plans WHERE lifecycle_stage <> 'INITIAL'",
            Long.class);
        Long maintenanceTransitions = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.healing_plans WHERE maintenance_plan IS NOT NULL",
            Long.class);
        Long newEpisodes = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.case_episodes WHERE start_date BETWEEN ? AND ?",
            Long.class, from, to);

        List<AdminAnalyticsResponse.HealerWorkload> workload = jdbcTemplate.query("""
            SELECT h.display_name,
                   count(ts.id) FILTER (WHERE ts.status = 'COMPLETED'
                     AND date(ts.actual_end_at) BETWEEN ? AND ?) AS range_sessions,
                   count(ts.id) FILTER (WHERE ts.status = 'COMPLETED') AS lifetime_sessions
            FROM auralife.healers h
            LEFT JOIN auralife.appointments a ON a.healer_id = h.id
            LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id = a.id
            WHERE h.active = true
            GROUP BY h.id, h.display_name
            ORDER BY h.display_name
            """, (rs, row) -> new AdminAnalyticsResponse.HealerWorkload(
                rs.getString("display_name"), rs.getLong("range_sessions"), rs.getLong("lifetime_sessions")
            ), from, to);

        BigDecimal averageRelief = jdbcTemplate.queryForObject("""
            SELECT COALESCE(avg(
              CASE WHEN vf.discomfort_scores IS NOT NULL THEN vf.discomfort_average END
            ), 0)
            FROM auralife.voice_feedback vf
            """, BigDecimal.class);
        Long feedbackCount = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.voice_feedback", Long.class);

        return new AdminAnalyticsResponse(
            new AdminAnalyticsResponse.RevenueSummary(
                today, thisWeek, thisMonth, activePackages, maintenancePlans, pendingBalance),
            new AdminAnalyticsResponse.JourneySummary(
                trialAttendees, conversions, maintenanceTransitions, newEpisodes),
            workload,
            new AdminAnalyticsResponse.ClinicalOutcomeSummary(
                averageRelief == null ? BigDecimal.ZERO : averageRelief,
                feedbackCount,
                BigDecimal.valueOf(50))
        );
    }

    private BigDecimal paidAmount(String condition) {
        BigDecimal value = jdbcTemplate.queryForObject(
            "SELECT COALESCE(sum(p.amount), 0) FROM auralife.payments p "
                + "LEFT JOIN auralife.healing_plans hp ON hp.id = p.healing_plan_id "
                + condition,
            BigDecimal.class);
        return value == null ? BigDecimal.ZERO : value;
    }

    @Transactional(readOnly = true)
    public List<AdminHealerResponse> activeHealers() {
        return jdbcTemplate.query("""
            SELECT id, display_name, profile_photo_url, professional_designation,
                   approved_qualifications, qualifications_verified, languages_supported,
                   session_format, active
            FROM auralife.healers
            WHERE active = true
            ORDER BY display_name
            """, (rs, row) -> new AdminHealerResponse(
            rs.getObject("id", UUID.class),
            rs.getString("display_name"),
            IndiaTime.ZONE_ID,
            rs.getString("profile_photo_url"),
            rs.getString("professional_designation"),
            stringArray(rs.getArray("approved_qualifications")),
            rs.getBoolean("qualifications_verified"),
            stringArray(rs.getArray("languages_supported")),
            rs.getString("session_format"),
            rs.getBoolean("active")
        ));
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminCustomerResponse> customers(int page, int size, String search) {
        PageRequest request = pageRequest(page, size);
        String term = search == null ? "" : search.trim();
        boolean searching = !term.isBlank();
        String where = searching
            ? " WHERE c.full_name ILIKE ? OR c.phone_e164 ILIKE ? OR cast(c.id AS text) ILIKE ? "
            : "";
        Object[] countArgs = searching
            ? new Object[]{"%" + term + "%", "%" + term + "%", "%" + term + "%"}
            : new Object[0];
        Long total = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.customers c" + where,
            Long.class,
            countArgs
        );
        List<AdminCustomerResponse> content = jdbcTemplate.query("""
            SELECT c.id, c.full_name, c.phone_e164, COALESCE(c.guest_email, u.email) AS email,
                   c.created_at, count(a.id) AS appointment_count
            FROM auralife.customers c
            LEFT JOIN auralife.users u ON u.id = c.user_id
            LEFT JOIN auralife.appointments a ON a.customer_id = c.id
            """ + (searching ? " WHERE c.full_name ILIKE ? OR c.phone_e164 ILIKE ? OR cast(c.id AS text) ILIKE ? " : "") + """
            GROUP BY c.id, c.full_name, c.phone_e164, c.guest_email, u.email, c.created_at
            ORDER BY c.created_at DESC
            LIMIT ? OFFSET ?
            """, (rs, row) -> new AdminCustomerResponse(
                rs.getObject("id", UUID.class), rs.getString("full_name"), rs.getString("phone_e164"),
                rs.getString("email"), rs.getTimestamp("created_at").toInstant(),
                rs.getLong("appointment_count")
            ), searching
                ? new Object[]{"%" + term + "%", "%" + term + "%", "%" + term + "%",
                    request.getPageSize(), request.getOffset()}
                : new Object[]{request.getPageSize(), request.getOffset()});
        return new PageResponse<>(content, request.getPageNumber(), request.getPageSize(), total,
            (int) Math.ceil((double) total / request.getPageSize()));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> customerProfile(UUID customerId) {
        List<Map<String, Object>> profile = jdbcTemplate.query("""
            SELECT c.id, c.full_name, c.phone_e164, COALESCE(c.guest_email, u.email) AS email,
                   c.created_at, c.updated_at,
                   c.preferred_name, c.date_of_birth, c.gender, c.profile_photo_url,
                   c.alternate_mobile_e164, c.whatsapp_e164, c.preferred_contact_method,
                   c.preferred_language, c.preferred_session_format,
                   c.preferred_communication_time, c.preferred_communication_channel,
                   c.communication_instructions, c.emergency_contact_name,
                   c.emergency_relationship, c.emergency_mobile_e164,
                   c.emergency_alternate_mobile_e164, c.registration_source,
                   c.customer_status, c.verification_status, c.created_by,
                   c.verified_at, u.status AS account_status, u.last_login_at,
                   ca.address_line, ca.city, ca.country, ca.postal_code, ca.state, ca.area
            FROM auralife.customers c
            LEFT JOIN auralife.users u ON u.id = c.user_id
            LEFT JOIN auralife.customer_addresses ca ON ca.customer_id = c.id AND ca.is_primary = true
            WHERE c.id = ?
            """, (rs, row) -> {
                Map<String, Object> map = new java.util.LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("fullName", rs.getString("full_name"));
                map.put("phoneE164", rs.getString("phone_e164"));
                map.put("email", rs.getString("email"));
                map.put("addressLine", rs.getString("address_line"));
                map.put("city", rs.getString("city"));
                map.put("country", rs.getString("country"));
                map.put("postalCode", rs.getString("postal_code"));
                map.put("state", rs.getString("state"));
                map.put("area", rs.getString("area"));
                map.put("preferredName", rs.getString("preferred_name"));
                map.put("dateOfBirth", rs.getObject("date_of_birth", LocalDate.class));
                Integer age = null;
                java.time.LocalDate dob = rs.getObject("date_of_birth", LocalDate.class);
                if (dob != null) {
                    age = java.time.Period.between(dob, java.time.LocalDate.now(IndiaTime.ZONE)).getYears();
                }
                map.put("age", age);
                map.put("gender", rs.getString("gender"));
                map.put("profilePhotoUrl", rs.getString("profile_photo_url"));
                map.put("alternateMobileE164", rs.getString("alternate_mobile_e164"));
                map.put("whatsappE164", rs.getString("whatsapp_e164"));
                map.put("preferredContactMethod", rs.getString("preferred_contact_method"));
                map.put("preferredLanguage", rs.getString("preferred_language"));
                map.put("preferredSessionFormat", rs.getString("preferred_session_format"));
                map.put("preferredCommunicationTime", rs.getString("preferred_communication_time"));
                map.put("preferredCommunicationChannel", rs.getString("preferred_communication_channel"));
                map.put("communicationInstructions", rs.getString("communication_instructions"));
                map.put("emergencyContactName", rs.getString("emergency_contact_name"));
                map.put("emergencyRelationship", rs.getString("emergency_relationship"));
                map.put("emergencyMobileE164", rs.getString("emergency_mobile_e164"));
                map.put("emergencyAlternateMobileE164", rs.getString("emergency_alternate_mobile_e164"));
                map.put("registrationSource", rs.getString("registration_source"));
                map.put("customerStatus", rs.getString("customer_status"));
                map.put("verificationStatus", rs.getString("verification_status"));
                map.put("createdBy", rs.getObject("created_by", UUID.class));
                map.put("verifiedAt", rs.getObject("verified_at", OffsetDateTime.class));
                map.put("accountStatus", rs.getString("account_status"));
                java.sql.Timestamp lastLogin = rs.getTimestamp("last_login_at");
                map.put("lastLoginAt", lastLogin == null ? null : lastLogin.toInstant());
                map.put("createdAt", rs.getTimestamp("created_at").toInstant());
                map.put("updatedAt", rs.getTimestamp("updated_at").toInstant());
                return map;
            }, customerId);
        if (profile.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CUSTOMER_NOT_FOUND", "Customer was not found.");
        }

        List<Map<String, Object>> cases = jdbcTemplate.query("""
            SELECT ce.id, ce.case_ref, ce.title, ce.status, ce.primary_ailment, ce.complexity_tag,
                   ce.start_date, ce.completion_date, ce.created_at, ce.updated_at,
                   h.display_name AS healer_name,
                   LEAST(18, COALESCE(NULLIF(p.session_count, 0), 18)) AS session_entitlement,
                   (SELECT count(*) FROM auralife.therapy_sessions ts
                    JOIN auralife.appointments ta ON ta.id = ts.appointment_id
                    WHERE ts.case_episode_id = ce.id AND ts.status = 'COMPLETED'
                      AND ta.booking_type <> 'FREE_TRIAL') AS completed_sessions,
                   GREATEST(0, LEAST(18, COALESCE(NULLIF(p.session_count, 0), 18))
                     - (SELECT count(*) FROM auralife.therapy_sessions ts
                        JOIN auralife.appointments ta ON ta.id = ts.appointment_id
                        WHERE ts.case_episode_id = ce.id AND ts.status = 'COMPLETED'
                          AND ta.booking_type <> 'FREE_TRIAL')) AS remaining_sessions,
                   mp.package_type AS maintenance_package_type,
                   mp.entitlement_sessions AS maintenance_entitlement,
                   mp.used_sessions AS maintenance_used,
                   mp.entitlement_sessions - mp.used_sessions AS maintenance_remaining
            FROM auralife.case_episodes ce
            LEFT JOIN auralife.healers h ON h.id = ce.healer_id
            LEFT JOIN auralife.programs p ON p.id = COALESCE(ce.program_id, (
                SELECT hp.program_id FROM auralife.healing_plans hp
                WHERE hp.case_episode_id = ce.id
                ORDER BY hp.updated_at DESC LIMIT 1
            ))
            LEFT JOIN LATERAL (
                SELECT package_type, entitlement_sessions, used_sessions
                FROM auralife.maintenance_packages
                WHERE case_episode_id = ce.id AND status = 'ACTIVE'
                ORDER BY activated_at DESC NULLS LAST, created_at DESC
                LIMIT 1
            ) mp ON true
            WHERE ce.customer_id = ?
            ORDER BY ce.start_date DESC, ce.created_at DESC
            """, (rs, row) -> caseSummary(rs), customerId);

        List<Map<String, Object>> bookings = jdbcTemplate.query("""
            SELECT a.id, a.booking_reference, a.status, a.booking_type,
                   a.requested_start_at, a.scheduled_start_at,
                   a.scheduled_end_at, a.case_episode_id, a.healer_id, a.session_type,
                   COALESCE(a.duration_minutes,a.trial_duration_minutes) AS duration_minutes,
                   a.preferred_language, a.special_instructions,
                   a.trial_primary_concern, a.trial_special_instructions,
                   a.supporting_document_names, p.slug AS program_slug
            FROM auralife.appointments a
            LEFT JOIN auralife.programs p ON p.id = a.program_id
            WHERE a.customer_id = ?
            ORDER BY COALESCE(a.scheduled_start_at, a.requested_start_at) DESC
            """, (rs, row) -> {
                Map<String, Object> map = new java.util.LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("bookingReference", rs.getString("booking_reference"));
                map.put("status", rs.getString("status"));
                map.put("bookingType", rs.getString("booking_type"));
                map.put("requestedStartAt", rs.getObject("requested_start_at", OffsetDateTime.class));
                map.put("scheduledStartAt", rs.getObject("scheduled_start_at", OffsetDateTime.class));
                map.put("scheduledEndAt", rs.getObject("scheduled_end_at", OffsetDateTime.class));
                map.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                map.put("healerId", rs.getObject("healer_id", UUID.class));
                map.put("sessionType", rs.getString("session_type"));
                map.put("durationMinutes", rs.getObject("duration_minutes", Short.class));
                map.put("amount", "FREE_TRIAL".equals(rs.getString("booking_type")) ? 0 : null);
                map.put("primaryConcern", rs.getString("trial_primary_concern"));
                map.put("trialSpecialInstructions", rs.getString("trial_special_instructions"));
                map.put("preferredLanguage", rs.getString("preferred_language"));
                map.put("specialInstructions", rs.getString("special_instructions"));
                map.put("supportingDocumentNames", rs.getString("supporting_document_names"));
                map.put("programSlug", rs.getString("program_slug"));
                return map;
            }, customerId);

        List<Map<String, Object>> sessions = jdbcTemplate.query("""
            SELECT ts.id,
                   CASE WHEN ts.status = 'SCHEDULED' AND a.status = 'RESCHEDULED'
                        THEN 'RESCHEDULED' ELSE ts.status END AS status,
                   ts.actual_start_at, ts.actual_end_at, ts.duration_minutes,
                   ts.session_number, ts.created_at, ts.updated_at,
                   a.id AS appointment_id, a.booking_reference, a.customer_id,
                   a.case_episode_id, a.scheduled_start_at, a.scheduled_end_at,
                   a.requested_start_at, a.session_type, a.healer_id, a.booking_type,
                   c.full_name AS customer_name, ce.case_ref, ce.title AS title,
                   COALESCE(pt.title, p.slug) AS program_name,
                   h.display_name AS healer_name,
                   LEAST(18, COALESCE(NULLIF(p.session_count, 0), 18)) AS case_entitlement,
                   (SELECT count(*) FROM auralife.therapy_sessions case_ts
                    JOIN auralife.appointments case_a ON case_a.id = case_ts.appointment_id
                    WHERE case_ts.case_episode_id = a.case_episode_id
                      AND case_a.booking_type <> 'FREE_TRIAL') AS case_session_count,
                   (SELECT count(*) FROM auralife.therapy_sessions case_ts
                    JOIN auralife.appointments case_a ON case_a.id = case_ts.appointment_id
                    WHERE case_ts.case_episode_id = a.case_episode_id
                      AND case_ts.status = 'COMPLETED'
                      AND case_a.booking_type <> 'FREE_TRIAL') AS case_completed_count,
                   GREATEST(0, LEAST(18, COALESCE(NULLIF(p.session_count, 0), 18))
                     - (SELECT count(*) FROM auralife.therapy_sessions case_ts
                        JOIN auralife.appointments case_a ON case_a.id = case_ts.appointment_id
                        WHERE case_ts.case_episode_id = a.case_episode_id
                          AND case_ts.status = 'COMPLETED'
                          AND case_a.booking_type <> 'FREE_TRIAL')) AS case_remaining_count
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id = ts.appointment_id
            JOIN auralife.customers c ON c.id = a.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id = a.case_episode_id
            LEFT JOIN auralife.programs p ON p.id = COALESCE(ce.program_id, (
                SELECT hp.program_id FROM auralife.healing_plans hp
                WHERE hp.case_episode_id = ce.id
                ORDER BY hp.updated_at DESC LIMIT 1
            ))
            LEFT JOIN auralife.program_translations pt
              ON pt.program_id = p.id AND pt.locale = 'en'
            LEFT JOIN auralife.healers h ON h.id = a.healer_id
            WHERE a.customer_id = ?
            ORDER BY COALESCE(ts.actual_start_at, a.scheduled_start_at, a.requested_start_at) DESC
            """, (rs, row) -> {
                Map<String, Object> map = new java.util.LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("appointmentId", rs.getObject("appointment_id", UUID.class));
                map.put("bookingReference", rs.getString("booking_reference"));
                map.put("bookingType", rs.getString("booking_type"));
                map.put("status", rs.getString("status"));
                map.put("actualStartAt", rs.getObject("actual_start_at", OffsetDateTime.class));
                map.put("actualEndAt", rs.getObject("actual_end_at", OffsetDateTime.class));
                map.put("durationMinutes", rs.getObject("duration_minutes", Short.class));
                map.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                map.put("customerId", rs.getObject("customer_id", UUID.class));
                map.put("customerName", rs.getString("customer_name"));
                map.put("sessionNumber", rs.getObject("session_number"));
                map.put("scheduledStartAt", rs.getObject("scheduled_start_at", OffsetDateTime.class));
                map.put("scheduledEndAt", rs.getObject("scheduled_end_at", OffsetDateTime.class));
                map.put("requestedStartAt", rs.getObject("requested_start_at", OffsetDateTime.class));
                map.put("sessionFormat", rs.getString("session_type"));
                map.put("healerId", rs.getObject("healer_id", UUID.class));
                map.put("healerName", rs.getString("healer_name"));
                map.put("caseRef", rs.getString("case_ref"));
                map.put("title", rs.getString("title"));
                map.put("program", rs.getString("program_name"));
                map.put("caseEntitlement", rs.getInt("case_entitlement"));
                map.put("caseSessionCount", rs.getInt("case_session_count"));
                map.put("caseCompletedCount", rs.getInt("case_completed_count"));
                map.put("caseRemainingCount", rs.getInt("case_remaining_count"));
                map.put("createdAt", rs.getTimestamp("created_at").toInstant());
                map.put("updatedAt", rs.getTimestamp("updated_at").toInstant());
                map.put("statusHistory", sessionStatusHistory((UUID) map.get("id")));
                map.put("sessionNotes", sessionNotes((UUID) map.get("id")));
                return map;
            }, customerId);

        List<Map<String, Object>> healers = jdbcTemplate.query("""
            WITH assignment_rows AS (
                SELECT cah.* FROM auralife.case_assignment_history cah
            )
            SELECT ar.id, ce.customer_id, ce.id AS case_episode_id, ce.case_ref,
                   h.id AS healer_id, h.display_name, h.profile_photo_url,
                   h.professional_designation, h.approved_qualifications,
                   h.qualifications_verified, h.languages_supported, h.session_format,
                   h.active, u.email AS contact_email,
                   ar.assigned_at, ar.unassigned_at, ar.start_date, ar.end_date,
                   ar.assignment_type,
                   ar.status, ar.assignment_notes, ar.reason, ar.assigned_by,
                   ab.email AS assigned_by_name, ar.reassigned_from_assignment_id,
                   prior.healer_id AS previous_healer_id,
                   previous_h.display_name AS previous_healer_name,
                   COALESCE(ce.preferred_session_format, h.session_format, 'DISTANCE')
                       AS assigned_session_format,
                   COALESCE((
                       SELECT string_agg(
                           CASE ha.weekday
                               WHEN 0 THEN 'Sun' WHEN 1 THEN 'Mon' WHEN 2 THEN 'Tue'
                               WHEN 3 THEN 'Wed' WHEN 4 THEN 'Thu' WHEN 5 THEN 'Fri'
                               ELSE 'Sat'
                           END || ' ' || ha.start_time || '-' || ha.end_time,
                           '; ' ORDER BY ha.weekday, ha.start_time
                       )
                       FROM auralife.healer_availability ha
                       WHERE ha.healer_id = h.id AND ha.active = true
                   ), 'Availability on request') AS availability_summary,
                   CASE
                       WHEN ar.status IN ('REMOVED', 'REASSIGNED', 'CANCELLED', 'COMPLETED',
                                          'ON_HOLD', 'REASSIGNMENT_REQUESTED') THEN ar.status
                       WHEN ce.status = 'COMPLETED' OR ar.end_date < current_date THEN 'COMPLETED'
                       WHEN ar.start_date > current_date THEN 'PENDING'
                       ELSE ar.status
                   END AS assignment_status
            FROM assignment_rows ar
            JOIN auralife.healers h ON h.id = ar.healer_id
            JOIN auralife.case_episodes ce ON ce.id = ar.case_episode_id
            LEFT JOIN auralife.users u ON u.id = h.user_id
            LEFT JOIN auralife.users ab ON ab.id = ar.assigned_by
            LEFT JOIN auralife.case_assignment_history prior
              ON prior.id = ar.reassigned_from_assignment_id
            LEFT JOIN auralife.healers previous_h ON previous_h.id = prior.healer_id
            WHERE ce.customer_id = ?
            ORDER BY ar.assigned_at DESC
            """, (rs, row) -> {
                Map<String, Object> map = new java.util.LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("customerId", rs.getObject("customer_id", UUID.class));
                map.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                map.put("caseRef", rs.getString("case_ref"));
                map.put("healerId", rs.getObject("healer_id", UUID.class));
                map.put("healerName", rs.getString("display_name"));
                map.put("profilePhotoUrl", rs.getString("profile_photo_url"));
                map.put("professionalDesignation", rs.getString("professional_designation"));
                map.put("approvedQualifications", stringArray(rs.getArray("approved_qualifications")));
                map.put("qualificationsVerified", rs.getBoolean("qualifications_verified"));
                map.put("languagesSupported", stringArray(rs.getArray("languages_supported")));
                map.put("sessionFormat", rs.getString("session_format"));
                map.put("healerActive", rs.getBoolean("active"));
                map.put("contactEmail", rs.getString("contact_email"));
                map.put("assignedAt", rs.getObject("assigned_at", OffsetDateTime.class));
                map.put("unassignedAt", rs.getObject("unassigned_at", OffsetDateTime.class));
                map.put("startDate", rs.getObject("start_date", LocalDate.class));
                map.put("endDate", rs.getObject("end_date", LocalDate.class));
                map.put("status", rs.getString("assignment_status"));
                map.put("assignmentType", rs.getString("assignment_type"));
                map.put("assignmentNotes", rs.getString("assignment_notes"));
                map.put("reason", rs.getString("reason"));
                map.put("assignedBy", rs.getObject("assigned_by", UUID.class));
                map.put("assignedByName", rs.getString("assigned_by_name"));
                map.put("reassignedFromAssignmentId",
                    rs.getObject("reassigned_from_assignment_id", UUID.class));
                map.put("previousHealerId", rs.getObject("previous_healer_id", UUID.class));
                map.put("previousHealerName", rs.getString("previous_healer_name"));
                map.put("assignedSessionFormat", rs.getString("assigned_session_format"));
                map.put("availabilitySummary", rs.getString("availability_summary"));
                map.put("statusHistory", jdbcTemplate.query("""
                    SELECT ash.from_status, ash.to_status, ash.changed_by, u.email AS changed_by_name,
                           ash.changed_at, ash.reason
                    FROM auralife.case_assignment_status_history ash
                    LEFT JOIN auralife.users u ON u.id = ash.changed_by
                    WHERE ash.assignment_id = ?
                    ORDER BY ash.changed_at DESC
                    """, (historyRs, historyRow) -> {
                    Map<String, Object> history = new java.util.LinkedHashMap<>();
                    history.put("fromStatus", historyRs.getString("from_status"));
                    history.put("toStatus", historyRs.getString("to_status"));
                    history.put("changedBy", historyRs.getObject("changed_by", UUID.class));
                    history.put("changedByName", historyRs.getString("changed_by_name"));
                    history.put("changedAt",
                        historyRs.getObject("changed_at", OffsetDateTime.class));
                    history.put("reason", historyRs.getString("reason"));
                    return history;
                }, rs.getObject("id", UUID.class)));
                return map;
            }, customerId);

        List<Map<String, Object>> payments = jdbcTemplate.query("""
            SELECT py.id, py.amount, py.currency, py.payment_method, py.status,
                   py.payment_reference, py.paid_at, py.created_at,
                   hp.case_episode_id, hp.outstanding_balance, hp.package_total
            FROM auralife.payments py
            LEFT JOIN auralife.healing_plans hp ON hp.id = py.healing_plan_id
            LEFT JOIN auralife.appointments ap ON ap.id = py.appointment_id
            WHERE py.customer_id = ?
            ORDER BY COALESCE(py.paid_at, py.created_at) DESC
            """, (rs, row) -> {
                Map<String, Object> map = new java.util.LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("amount", rs.getBigDecimal("amount"));
                map.put("currency", rs.getString("currency"));
                map.put("paymentMethod", rs.getString("payment_method"));
                map.put("status", rs.getString("status"));
                map.put("paymentReference", rs.getString("payment_reference"));
                map.put("paidAt", rs.getObject("paid_at", OffsetDateTime.class));
                map.put("createdAt", rs.getTimestamp("created_at").toInstant());
                map.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                map.put("outstandingBalance", rs.getBigDecimal("outstanding_balance"));
                map.put("packageTotal", rs.getBigDecimal("package_total"));
                return map;
            }, customerId);

        List<Map<String, Object>> notes = jdbcTemplate.query("""
            SELECT cn.id, cn.case_episode_id, cn.note_type, cn.content, cn.created_at, cn.updated_at,
                   u.email AS author_email
            FROM auralife.case_notes cn
            LEFT JOIN auralife.users u ON u.id = cn.author_id
            JOIN auralife.case_episodes ce ON ce.id = cn.case_episode_id
            WHERE ce.customer_id = ?
            ORDER BY cn.created_at DESC
            """, (rs, row) -> {
                Map<String, Object> map = new java.util.LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                map.put("noteType", rs.getString("note_type"));
                map.put("content", rs.getString("content"));
                map.put("author", rs.getString("author_email"));
                map.put("createdAt", rs.getTimestamp("created_at").toInstant());
                map.put("updatedAt", rs.getTimestamp("updated_at").toInstant());
                return map;
            }, customerId);

        List<Map<String, Object>> documents = jdbcTemplate.query("""
            SELECT d.id, d.case_episode_id, ce.case_ref, ce.title AS case_name, d.therapy_session_id,
                   d.title, d.category, d.description, d.document_date, d.file_name,
                   d.content_type, d.file_size, d.shared_with_customer, d.version_group_id,
                   d.version_number, d.uploaded_by, u.email AS uploaded_by_email,
                   d.created_at, d.updated_at
            FROM auralife.case_documents d
            LEFT JOIN auralife.case_episodes ce ON ce.id = d.case_episode_id
            LEFT JOIN auralife.users u ON u.id = d.uploaded_by
            WHERE d.customer_id = ? AND d.archived_at IS NULL
            ORDER BY d.created_at DESC
            """, (rs, row) -> {
                Map<String, Object> map = new java.util.LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                map.put("caseRef", rs.getString("case_ref"));
                map.put("caseName", rs.getString("case_name"));
                map.put("therapySessionId", rs.getObject("therapy_session_id", UUID.class));
                map.put("title", rs.getString("title"));
                map.put("category", rs.getString("category"));
                map.put("description", rs.getString("description"));
                map.put("documentDate", rs.getObject("document_date", LocalDate.class));
                map.put("fileName", rs.getString("file_name"));
                map.put("contentType", rs.getString("content_type"));
                map.put("fileSize", rs.getLong("file_size"));
                map.put("sharedWithCustomer", rs.getBoolean("shared_with_customer"));
                map.put("versionGroupId", rs.getObject("version_group_id", UUID.class));
                map.put("versionNumber", rs.getInt("version_number"));
                map.put("uploadedBy", rs.getObject("uploaded_by", UUID.class));
                map.put("uploadedByEmail", rs.getString("uploaded_by_email"));
                map.put("createdAt", rs.getTimestamp("created_at").toInstant());
                map.put("updatedAt", rs.getTimestamp("updated_at").toInstant());
                return map;
            }, customerId);

        List<Map<String, Object>> consents = jdbcTemplate.query("""
            SELECT DISTINCT ON (consent_purpose, channel)
                   id, consent_purpose, channel, accepted, consent_version, consented_at, revoked_at
            FROM auralife.customer_consent_records
            WHERE customer_id = ?
            ORDER BY consent_purpose, channel, consented_at DESC
            """, (rs, row) -> {
                Map<String, Object> map = new java.util.LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("consentPurpose", rs.getString("consent_purpose"));
                map.put("channel", rs.getString("channel"));
                map.put("accepted", rs.getBoolean("accepted"));
                map.put("consentVersion", rs.getString("consent_version"));
                map.put("consentedAt", rs.getObject("consented_at", OffsetDateTime.class));
                map.put("revokedAt", rs.getObject("revoked_at", OffsetDateTime.class));
                return map;
            }, customerId);

        List<Map<String, Object>> profileAudit = jdbcTemplate.query("""
            SELECT id, actor_user_id, action, changes, created_at
            FROM auralife.customer_profile_audit
            WHERE customer_id = ?
            ORDER BY created_at DESC
            LIMIT 50
            """, (rs, row) -> {
                Map<String, Object> map = new java.util.LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("actorUserId", rs.getObject("actor_user_id", UUID.class));
                map.put("action", rs.getString("action"));
                map.put("createdAt", rs.getTimestamp("created_at").toInstant());
                return map;
            }, customerId);

        Map<String, Object> response = new java.util.LinkedHashMap<>();
        response.put("profile", profile.get(0));
        response.put("cases", cases);
        response.put("bookings", bookings);
        response.put("sessions", sessions);
        response.put("healers", healers);
        response.put("payments", payments);
        response.put("notes", notes);
        response.put("documents", documents);
        response.put("consents", consents);
        response.put("profileAudit", profileAudit);
        return response;
    }

    private Map<String, Object> caseSummary(ResultSet rs) throws SQLException {
        Map<String, Object> map = new java.util.LinkedHashMap<>();
        map.put("id", rs.getObject("id", UUID.class));
        map.put("caseRef", rs.getString("case_ref"));
        map.put("status", rs.getString("status"));
        map.put("primaryAilment", rs.getString("primary_ailment"));
        map.put("complexityTag", rs.getString("complexity_tag"));
        map.put("startDate", rs.getObject("start_date", LocalDate.class));
        map.put("completionDate", rs.getObject("completion_date", LocalDate.class));
        map.put("healerName", rs.getString("healer_name"));
        map.put("createdAt", rs.getTimestamp("created_at").toInstant());
        map.put("updatedAt", rs.getTimestamp("updated_at").toInstant());
        map.put("sessionEntitlement", optionalInt(rs, "session_entitlement"));
        map.put("completedSessions", optionalInt(rs, "completed_sessions"));
        map.put("remainingSessions", optionalInt(rs, "remaining_sessions"));
        map.put("maintenancePackageType", optionalString(rs, "maintenance_package_type"));
        map.put("maintenanceEntitlement", optionalObject(rs, "maintenance_entitlement"));
        map.put("maintenanceUsed", optionalObject(rs, "maintenance_used"));
        map.put("maintenanceRemaining", optionalObject(rs, "maintenance_remaining"));
        return map;
    }

    static Integer optionalInt(ResultSet rs, String column) throws SQLException {
        if (!hasColumn(rs, column)) return null;
        Object value = rs.getObject(column);
        if (value == null) return null;
        if (value instanceof Number number) return Math.toIntExact(number.longValue());
        throw new SQLException("Expected a numeric value for column " + column + ".");
    }

    private String optionalString(ResultSet rs, String column) throws SQLException {
        return hasColumn(rs, column) ? rs.getString(column) : null;
    }

    private Object optionalObject(ResultSet rs, String column) throws SQLException {
        return hasColumn(rs, column) ? rs.getObject(column) : null;
    }

    private static boolean hasColumn(ResultSet rs, String column) throws SQLException {
        try {
            rs.findColumn(column);
            return true;
        } catch (SQLException exception) {
            return false;
        }
    }

    private List<Map<String, Object>> sessionStatusHistory(UUID sessionId) {
        return jdbcTemplate.query("""
            SELECT al.id, al.action, al.actor_user_id, u.email AS actor_email,
                   al.actor_role, al.created_at,
                   COALESCE(al.new_value->>'status', al.metadata->>'status') AS status
            FROM auralife.audit_logs al
            LEFT JOIN auralife.users u ON u.id = al.actor_user_id
            WHERE al.resource_type = 'THERAPY_SESSION' AND al.resource_id = ?
            ORDER BY al.created_at ASC
            """, (rs, row) -> {
                Map<String, Object> history = new java.util.LinkedHashMap<>();
                history.put("id", rs.getObject("id", UUID.class));
                history.put("action", rs.getString("action"));
                history.put("actorUserId", rs.getObject("actor_user_id", UUID.class));
                history.put("actorEmail", rs.getString("actor_email"));
                history.put("actorRole", rs.getString("actor_role"));
                history.put("status", rs.getString("status"));
                history.put("createdAt", rs.getTimestamp("created_at").toInstant());
                return history;
            }, sessionId);
    }

    private Map<String, Object> sessionNotes(UUID sessionId) {
        List<byte[]> payloads = jdbcTemplate.query(
            "SELECT encrypted_payload FROM auralife.healer_session_entries WHERE therapy_session_id = ?",
            (rs, row) -> rs.getBytes(1), sessionId);
        if (payloads.isEmpty()) {
            return Map.of();
        }
        try {
            return encryptedNotes.decrypt(payloads.get(0));
        } catch (ApiException exception) {
            return Map.of("error", exception.getMessage());
        }
    }

    @Transactional
    public Map<String, Object> updateCustomerProfile(UUID customerId, UUID actorId, CustomerProfileUpdateRequest request) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.customers WHERE id = ?", Integer.class, customerId);
        if (count == null || count == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CUSTOMER_NOT_FOUND", "Customer was not found.");
        }
        String phone = PhoneNumberSupport.normalizeE164(request.phoneE164());
        String alternatePhone = StringUtils.hasText(request.alternateMobileE164())
            ? PhoneNumberSupport.normalizeE164(request.alternateMobileE164()) : null;
        String whatsappPhone = StringUtils.hasText(request.whatsappE164())
            ? PhoneNumberSupport.normalizeE164(request.whatsappE164()) : null;
        String emergencyPhone = StringUtils.hasText(request.emergencyMobileE164())
            ? PhoneNumberSupport.normalizeE164(request.emergencyMobileE164()) : null;
        String emergencyAlternatePhone = StringUtils.hasText(request.emergencyAlternateMobileE164())
            ? PhoneNumberSupport.normalizeE164(request.emergencyAlternateMobileE164()) : null;
        Integer duplicateCount = jdbcTemplate.queryForObject("""
            SELECT count(*) FROM auralife.customers
            WHERE phone_e164 = ? AND id <> ?
            """, Integer.class, phone, customerId);
        if (duplicateCount != null && duplicateCount > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_CUSTOMER",
                "Another customer already uses this mobile number.");
        }

        jdbcTemplate.update("""
            UPDATE auralife.customers
            SET full_name = ?, phone_e164 = ?, guest_email = ?, preferred_name = ?,
                date_of_birth = ?, gender = ?, profile_photo_url = ?, alternate_mobile_e164 = ?,
                whatsapp_e164 = ?, preferred_contact_method = ?, preferred_language = ?,
                preferred_session_format = ?, preferred_communication_time = ?,
                preferred_communication_channel = ?, communication_instructions = ?,
                emergency_contact_name = ?, emergency_relationship = ?, emergency_mobile_e164 = ?,
                emergency_alternate_mobile_e164 = ?, customer_status = ?,
                verification_status = ?, updated_at = now()
            WHERE id = ?
            """, request.fullName().trim(), phone,
            StringUtils.hasText(request.email()) ? request.email().trim() : null,
            request.preferredName(), request.dateOfBirth(), request.gender(), request.profilePhotoUrl(),
            alternatePhone, whatsappPhone, request.preferredContactMethod(), request.preferredLanguage(),
            request.preferredSessionFormat(), request.preferredCommunicationTime(),
            request.preferredCommunicationChannel(), request.communicationInstructions(),
            request.emergencyContactName(), request.emergencyRelationship(), emergencyPhone,
            emergencyAlternatePhone,
            StringUtils.hasText(request.customerStatus()) ? request.customerStatus() : "ACTIVE",
            StringUtils.hasText(request.verificationStatus()) ? request.verificationStatus() : "PENDING",
            customerId);

        int addressUpdated = jdbcTemplate.update("""
            UPDATE auralife.customer_addresses
            SET address_line = ?, city = ?, country = ?, postal_code = ?, state = ?, area = ?, updated_at = now()
            WHERE customer_id = ? AND is_primary = true
            """, request.addressLine(), request.city(), request.country(), request.postalCode(),
            request.state(), request.area(), customerId);
        if (addressUpdated == 0) {
            jdbcTemplate.update("""
                INSERT INTO auralife.customer_addresses
                  (customer_id, address_line, city, country, postal_code, state, area, is_primary)
                VALUES (?, ?, ?, ?, ?, ?, ?, true)
                """, customerId, request.addressLine(), request.city(), request.country(),
                request.postalCode(), request.state(), request.area());
        }
        if (request.consents() != null) {
            for (var consent : request.consents()) {
                jdbcTemplate.update("""
                    INSERT INTO auralife.customer_consent_records
                      (customer_id, consent_purpose, channel, accepted, consent_version, recorded_by)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, customerId, consent.consentPurpose(), consent.channel(),
                    consent.accepted(), consent.consentVersion(), actorId);
            }
        }
        jdbcTemplate.update("""
            INSERT INTO auralife.customer_profile_audit
              (customer_id, actor_user_id, action, changes)
            VALUES (?, ?, 'PROFILE_UPDATED', '{}'::jsonb)
            """, customerId, actorId);
        return customerProfile(customerId);
    }

    @Transactional
    public Map<String, Object> updateCaseStatus(UUID caseId, CaseStatusUpdateRequest request) {
        String oldStatus = jdbcTemplate.queryForObject(
            "SELECT status FROM auralife.case_episodes WHERE id = ?", String.class, caseId);
        int updated = jdbcTemplate.update("""
            UPDATE auralife.case_episodes
            SET status = ?, completion_date = CASE WHEN ? IN ('COMPLETED','CLOSED','CANCELLED','ARCHIVED') THEN COALESCE(completion_date, current_date) ELSE NULL END,
                updated_at = now()
            WHERE id = ?
            """, request.status(), request.status(), caseId);
        if (updated == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CASE_NOT_FOUND", "Case was not found.");
        }
        jdbcTemplate.update("""
            INSERT INTO auralife.case_status_history(case_episode_id, from_status, to_status, reason)
            VALUES (?, ?, ?, 'Status updated')
            """, caseId, oldStatus, request.status());
        jdbcTemplate.update("""
            INSERT INTO auralife.case_timeline(
              case_episode_id, event_type, title, description,
              event_reference, source_type, source_id)
            VALUES (?, 'STATUS_CHANGED', 'Case status changed', ?, ?, 'CASE_EPISODE', ?)
            ON CONFLICT DO NOTHING
            """, caseId, oldStatus + " to " + request.status(),
            "case:" + caseId + ":status:" + oldStatus + ":" + request.status(), caseId);
        return caseById(caseId);
    }

    @Transactional
    public Map<String, Object> updateCaseStatus(UUID caseId, String status, String reason, UUID actorId) {
        String oldStatus = jdbcTemplate.query("SELECT status FROM auralife.case_episodes WHERE id = ? FOR UPDATE",
            rs -> rs.next() ? rs.getString(1) : null, caseId);
        if (oldStatus == null) throw new ApiException(HttpStatus.NOT_FOUND, "CASE_NOT_FOUND", "Case was not found.");
        if (!validCaseTransition(oldStatus, status)) {
            throw new ApiException(HttpStatus.CONFLICT, "CASE_TRANSITION_INVALID", "This case status transition is not permitted.");
        }
        if (("REOPENED".equals(status) || "CLOSED".equals(status)) && !StringUtils.hasText(reason)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CASE_REASON_REQUIRED", "Enter a reason for reopening or closing this case.");
        }
        UUID customerId = jdbcTemplate.queryForObject(
            "SELECT customer_id FROM auralife.case_episodes WHERE id=?", UUID.class, caseId);
        Map<String, Object> approval = approvals.submit(new ApprovalSubmitRequest(
            "CASE_EPISODE", "CASE_STATUS_CHANGE", caseId, customerId, caseId, null,
            "NORMAL", Map.of("targetStatus", status, "reason", reason == null ? "" : reason),
            Map.of("status", oldStatus)), actorId);
        Map<String, Object> detail = caseDetail(caseId, actorId);
        detail.put("approval", approval);
        return detail;
    }

    private boolean validCaseTransition(String current, String next) {
        return switch (current) {
            case "DRAFT" -> java.util.Set.of("PENDING_REVIEW", "CANCELLED").contains(next);
            case "PENDING_REVIEW" -> java.util.Set.of("DRAFT", "APPROVED", "CANCELLED").contains(next);
            case "APPROVED" -> java.util.Set.of("ACTIVE", "ON_HOLD", "CANCELLED").contains(next);
            case "ACTIVE" -> java.util.Set.of("ON_HOLD", "COMPLETED", "CANCELLED").contains(next);
            case "ON_HOLD" -> java.util.Set.of("ACTIVE", "COMPLETED", "CANCELLED").contains(next);
            case "COMPLETED", "CLOSED" -> "REOPENED".equals(next);
            case "REOPENED" -> java.util.Set.of("ACTIVE", "ON_HOLD", "COMPLETED", "CLOSED").contains(next);
            case "MAINTENANCE" -> java.util.Set.of("ACTIVE", "COMPLETED", "CLOSED").contains(next);
            case "CANCELLED", "ARCHIVED" -> false;
            default -> false;
        };
    }

    @Transactional(readOnly = true)
    public Map<String, Object> caseDetail(UUID caseId, UUID actorId) {
            Map<String, Object> detail = caseById(caseId);
            List<Map<String, Object>> core = jdbcTemplate.query("""
                SELECT ce.*, c.full_name AS customer_name, c.phone_e164 AS customer_phone,
                       h.display_name AS healer_name, wc.name AS category_name,
                       ws.name AS subcategory_name, p.slug AS program_name
                FROM auralife.case_episodes ce
                JOIN auralife.customers c ON c.id = ce.customer_id
                LEFT JOIN auralife.healers h ON h.id = ce.healer_id
                LEFT JOIN auralife.wellness_categories wc ON wc.id = ce.wellness_category_id
                LEFT JOIN auralife.wellness_subcategories ws ON ws.id = ce.wellness_subcategory_id
                LEFT JOIN auralife.programs p ON p.id = ce.program_id
                WHERE ce.id = ?
                """, (rs, row) -> {
                    Map<String, Object> item = new java.util.LinkedHashMap<>();
                    item.put("customerId", rs.getObject("customer_id", UUID.class));
                    item.put("customerName", rs.getString("customer_name"));
                    item.put("customerPhone", rs.getString("customer_phone"));
                    item.put("caseRef", rs.getString("case_ref"));
                    item.put("title", rs.getString("title"));
                    item.put("status", rs.getString("status"));
                    item.put("priority", rs.getString("priority"));
                    item.put("startDate", rs.getObject("start_date", LocalDate.class));
                    item.put("completionDate", rs.getObject("completion_date", LocalDate.class));
                    item.put("categoryId", rs.getObject("wellness_category_id", UUID.class));
                    item.put("category", rs.getString("category_name"));
                    item.put("subcategoryId", rs.getObject("wellness_subcategory_id", UUID.class));
                    item.put("subcategory", rs.getString("subcategory_name"));
                    item.put("programId", rs.getObject("program_id", UUID.class));
                    item.put("program", rs.getString("program_name"));
                    item.put("description", rs.getString("description"));
                    item.put("primaryConcern", rs.getString("primary_wellness_concern"));
                    item.put("affectedBodyArea", rs.getString("affected_body_area"));
                    item.put("concernStartedDate", rs.getObject("concern_started_date", LocalDate.class));
                    item.put("previousTreatments", rs.getString("previous_treatments"));
                    item.put("customerGoals", rs.getString("customer_goals"));
                    item.put("backgroundInformation", rs.getString("background_information"));
                    item.put("preferredSessionFormat", rs.getString("preferred_session_format"));
                    item.put("preferredLanguage", rs.getString("preferred_language"));
                    item.put("preferredDays", rs.getString("preferred_days"));
                    item.put("preferredTime", rs.getString("preferred_time"));
                    item.put("specialInstructions", rs.getString("special_instructions"));
                    item.put("additionalNotes", rs.getString("additional_notes"));
                    item.put("healerId", rs.getObject("healer_id", UUID.class));
                    item.put("healerName", rs.getString("healer_name"));
                    item.put("createdBy", rs.getObject("created_by", UUID.class));
                    item.put("consentAccepted", rs.getBoolean("consent_accepted"));
                    item.put("consentAcceptedAt", rs.getObject("consent_accepted_at", OffsetDateTime.class));
                    item.put("createdAt", rs.getTimestamp("created_at").toInstant());
                    item.put("updatedAt", rs.getTimestamp("updated_at").toInstant());
                    return item;
                }, caseId);
            if (!core.isEmpty()) detail.putAll(core.get(0));
            detail.put("timeline", jdbcTemplate.query("""
                SELECT id, event_type, title, COALESCE(description, '') AS description,
                       event_at, actor_user_id, metadata
                FROM auralife.case_timeline
                WHERE case_episode_id = ?
                ORDER BY event_at DESC
                """, (rs, row) -> {
                    Map<String, Object> item = new java.util.LinkedHashMap<>();
                    item.put("id", rs.getObject("id", UUID.class));
                    item.put("eventType", rs.getString("event_type"));
                    item.put("title", rs.getString("title"));
                    item.put("description", rs.getString("description"));
                    item.put("eventAt", rs.getObject("event_at", OffsetDateTime.class));
                    item.put("actorUserId", rs.getObject("actor_user_id", UUID.class));
                    item.put("metadata", rs.getString("metadata"));
                    return item;
                }, caseId));
            detail.put("assignmentHistory", jdbcTemplate.query("""
                SELECT cah.id, cah.healer_id, h.display_name, cah.assigned_at, cah.unassigned_at,
                       cah.assigned_by, u.email AS assigned_by_name, cah.reason,
                       cah.start_date, cah.end_date, cah.status, cah.assignment_notes,
                       cah.reassigned_from_assignment_id, cah.assignment_type,
                       prior.healer_id AS previous_healer_id,
                       prior_healer.display_name AS previous_healer_name
                FROM auralife.case_assignment_history cah
                JOIN auralife.healers h ON h.id = cah.healer_id
                LEFT JOIN auralife.users u ON u.id = cah.assigned_by
                LEFT JOIN auralife.case_assignment_history prior
                  ON prior.id = cah.reassigned_from_assignment_id
                LEFT JOIN auralife.healers prior_healer ON prior_healer.id = prior.healer_id
                WHERE cah.case_episode_id = ?
                ORDER BY cah.assigned_at DESC
                """, (rs, row) -> {
                    Map<String, Object> item = new java.util.LinkedHashMap<>();
                    item.put("id", rs.getObject("id", UUID.class));
                    item.put("healerId", rs.getObject("healer_id", UUID.class));
                    item.put("healerName", rs.getString("display_name"));
                    item.put("assignedAt", rs.getObject("assigned_at", OffsetDateTime.class));
                    item.put("unassignedAt", rs.getObject("unassigned_at", OffsetDateTime.class));
                    item.put("assignedBy", rs.getObject("assigned_by", UUID.class));
                    item.put("assignedByName", rs.getString("assigned_by_name"));
                    item.put("reason", rs.getString("reason"));
                    item.put("startDate", rs.getObject("start_date", LocalDate.class));
                    item.put("endDate", rs.getObject("end_date", LocalDate.class));
                    item.put("status", rs.getString("status"));
                    item.put("assignmentNotes", rs.getString("assignment_notes"));
                    item.put("assignmentType", rs.getString("assignment_type"));
                    item.put("reassignedFromAssignmentId",
                        rs.getObject("reassigned_from_assignment_id", UUID.class));
                    item.put("previousHealerId", rs.getObject("previous_healer_id", UUID.class));
                    item.put("previousHealerName", rs.getString("previous_healer_name"));
                    item.put("statusHistory", jdbcTemplate.query("""
                        SELECT ash.from_status, ash.to_status, ash.changed_by, u.email AS changed_by_name,
                               ash.changed_at, ash.reason
                        FROM auralife.case_assignment_status_history ash
                        LEFT JOIN auralife.users u ON u.id = ash.changed_by
                        WHERE ash.assignment_id = ?
                        ORDER BY ash.changed_at DESC
                        """, (historyRs, historyRow) -> {
                        Map<String, Object> history = new java.util.LinkedHashMap<>();
                        history.put("fromStatus", historyRs.getString("from_status"));
                        history.put("toStatus", historyRs.getString("to_status"));
                        history.put("changedBy", historyRs.getObject("changed_by", UUID.class));
                        history.put("changedByName", historyRs.getString("changed_by_name"));
                        history.put("changedAt",
                            historyRs.getObject("changed_at", OffsetDateTime.class));
                        history.put("reason", historyRs.getString("reason"));
                        return history;
                    }, rs.getObject("id", UUID.class)));
                    return item;
                }, caseId));
            detail.put("statusHistory", jdbcTemplate.query("""
                SELECT id, from_status, to_status, changed_by, reason, changed_at
                FROM auralife.case_status_history
                WHERE case_episode_id = ?
                ORDER BY changed_at DESC
                """, (rs, row) -> {
                    Map<String, Object> item = new java.util.LinkedHashMap<>();
                    item.put("id", rs.getObject("id", UUID.class));
                    item.put("fromStatus", rs.getString("from_status"));
                    item.put("toStatus", rs.getString("to_status"));
                    item.put("changedBy", rs.getObject("changed_by", UUID.class));
                    item.put("reason", rs.getString("reason"));
                    item.put("changedAt", rs.getObject("changed_at", OffsetDateTime.class));
                    return item;
                }, caseId));
            detail.put("bookings", jdbcTemplate.query("""
                SELECT id, booking_reference, status, requested_start_at, scheduled_start_at,
                       scheduled_end_at, healer_id
                FROM auralife.appointments
                WHERE case_episode_id = ?
                ORDER BY COALESCE(scheduled_start_at, requested_start_at) DESC
                """, (rs, row) -> {
                    Map<String, Object> item = new java.util.LinkedHashMap<>();
                    item.put("id", rs.getObject("id", UUID.class));
                    item.put("bookingReference", rs.getString("booking_reference"));
                    item.put("status", rs.getString("status"));
                    item.put("requestedStartAt", rs.getObject("requested_start_at", OffsetDateTime.class));
                    item.put("scheduledStartAt", rs.getObject("scheduled_start_at", OffsetDateTime.class));
                    item.put("scheduledEndAt", rs.getObject("scheduled_end_at", OffsetDateTime.class));
                    item.put("healerId", rs.getObject("healer_id", UUID.class));
                    return item;
                }, caseId));
            detail.put("sessions", jdbcTemplate.query("""
                SELECT ts.id, ts.status, ts.actual_start_at, ts.actual_end_at, ts.duration_minutes,
                       a.booking_reference
                FROM auralife.therapy_sessions ts
                JOIN auralife.appointments a ON a.id = ts.appointment_id
                WHERE a.case_episode_id = ?
                ORDER BY COALESCE(ts.actual_start_at, a.scheduled_start_at, a.requested_start_at) DESC
                """, (rs, row) -> {
                    Map<String, Object> item = new java.util.LinkedHashMap<>();
                    item.put("id", rs.getObject("id", UUID.class));
                    item.put("status", rs.getString("status"));
                    item.put("actualStartAt", rs.getObject("actual_start_at", OffsetDateTime.class));
                    item.put("actualEndAt", rs.getObject("actual_end_at", OffsetDateTime.class));
                    item.put("durationMinutes", rs.getObject("duration_minutes", Short.class));
                    item.put("bookingReference", rs.getString("booking_reference"));
                    return item;
                }, caseId));
            detail.put("payments", jdbcTemplate.query("""
                SELECT id, amount, currency, payment_method, status, payment_reference, paid_at, created_at
                FROM auralife.payments
                WHERE case_episode_id = ?
                ORDER BY COALESCE(paid_at, created_at) DESC
                """, (rs, row) -> {
                    Map<String, Object> item = new java.util.LinkedHashMap<>();
                    item.put("id", rs.getObject("id", UUID.class));
                    item.put("amount", rs.getBigDecimal("amount"));
                    item.put("currency", rs.getString("currency"));
                    item.put("paymentMethod", rs.getString("payment_method"));
                    item.put("status", rs.getString("status"));
                    item.put("paymentReference", rs.getString("payment_reference"));
                    item.put("paidAt", rs.getObject("paid_at", OffsetDateTime.class));
                    item.put("createdAt", rs.getTimestamp("created_at").toInstant());
                    return item;
                }, caseId));
            detail.put("notes", jdbcTemplate.query("""
                SELECT cn.id, cn.note_type, cn.content, cn.shared_with_customer,
                       cn.session_observation, cn.created_at, cn.updated_at, u.email AS author
                FROM auralife.case_notes cn
                LEFT JOIN auralife.users u ON u.id = cn.author_id
                WHERE cn.case_episode_id = ?
                ORDER BY cn.created_at DESC
                """, (rs, row) -> {
                    Map<String, Object> item = new java.util.LinkedHashMap<>();
                    item.put("id", rs.getObject("id", UUID.class));
                    item.put("noteType", rs.getString("note_type"));
                    item.put("content", rs.getString("content"));
                    item.put("sharedWithCustomer", rs.getBoolean("shared_with_customer"));
                    item.put("sessionObservation", rs.getBoolean("session_observation"));
                    item.put("createdAt", rs.getTimestamp("created_at").toInstant());
                    item.put("updatedAt", rs.getTimestamp("updated_at").toInstant());
                    item.put("author", rs.getString("author"));
                    return item;
                }, caseId));
            detail.put("documents", jdbcTemplate.query("""
                SELECT id, file_name, content_type, file_size, shared_with_customer, created_at
                FROM auralife.case_documents
                WHERE case_episode_id = ? AND archived_at IS NULL
                ORDER BY created_at DESC
                """, (rs, row) -> {
                    Map<String, Object> item = new java.util.LinkedHashMap<>();
                    item.put("id", rs.getObject("id", UUID.class));
                    item.put("fileName", rs.getString("file_name"));
                    item.put("contentType", rs.getString("content_type"));
                    item.put("fileSize", rs.getLong("file_size"));
                    item.put("sharedWithCustomer", rs.getBoolean("shared_with_customer"));
                    item.put("createdAt", rs.getTimestamp("created_at").toInstant());
                    return item;
                }, caseId));
            return detail;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> healerAssignmentDashboard(
        UUID healerId,
        UUID customerId,
        UUID caseId,
        String status,
        LocalDate assignedFrom,
        LocalDate assignedTo
    ) {
        if (assignedFrom != null && assignedTo != null && assignedTo.isBefore(assignedFrom)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ASSIGNMENT_DATE_RANGE",
                "The assignment end date cannot be before the start date.");
        }
        String normalizedStatus = StringUtils.hasText(status) ? status.trim().toUpperCase() : null;
        if (normalizedStatus != null && !List.of(
            "PENDING", "ACTIVE", "ON_HOLD", "REASSIGNMENT_REQUESTED",
            "REASSIGNED", "COMPLETED", "CANCELLED", "REMOVED"
        ).contains(normalizedStatus)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ASSIGNMENT_STATUS",
                "The requested assignment status is not supported.");
        }
        Map<String, Object> summary = jdbcTemplate.queryForMap("""
            SELECT
              (SELECT count(*) FROM auralife.case_assignment_history) AS total_assignments,
              (SELECT count(*) FROM auralife.case_assignment_history
               WHERE status = 'ACTIVE' AND unassigned_at IS NULL) AS active_assignments,
              (SELECT count(*) FROM auralife.case_assignment_history
               WHERE status = 'PENDING' AND unassigned_at IS NULL) AS pending_assignments,
              (SELECT count(*) FROM auralife.case_episodes ce
               WHERE ce.status IN ('ACTIVE', 'PENDING_REVIEW')
                 AND NOT EXISTS (
                   SELECT 1 FROM auralife.case_assignment_history cah
                   WHERE cah.case_episode_id = ce.id AND cah.assignment_type = 'PRIMARY'
                     AND cah.status IN ('PENDING', 'ACTIVE', 'ON_HOLD', 'REASSIGNMENT_REQUESTED')
                     AND cah.unassigned_at IS NULL
                 )) AS cases_without_healer,
              (SELECT count(*) FROM auralife.case_assignment_history
               WHERE status = 'REASSIGNMENT_REQUESTED' AND unassigned_at IS NULL)
                   AS reassignment_requests,
              (SELECT count(*) FROM auralife.case_assignment_history
               WHERE status = 'COMPLETED') AS completed_assignments
            """);

        StringBuilder sql = new StringBuilder("""
            SELECT cah.id, cah.case_episode_id, ce.case_ref, ce.title AS case_name,
                   ce.status AS case_status, ce.customer_id, c.full_name AS customer_name,
                   cah.healer_id, h.display_name AS healer_name, h.profile_photo_url,
                   h.professional_designation, h.approved_qualifications,
                   h.qualifications_verified, h.experience_years,
                   h.languages_supported, h.session_format, h.active AS healer_active,
                   cah.assignment_type, cah.assigned_at, cah.start_date, cah.end_date,
                   cah.status AS assignment_status, cah.reason, cah.assignment_notes,
                   cah.unassigned_at, cah.reassigned_from_assignment_id,
                   assigned_by.email AS assigned_by_name,
                   (SELECT count(*) FROM auralife.case_assignment_history load
                    WHERE load.healer_id = h.id AND load.unassigned_at IS NULL
                      AND load.status IN ('PENDING', 'ACTIVE', 'ON_HOLD',
                                          'REASSIGNMENT_REQUESTED')) AS current_workload
            FROM auralife.case_assignment_history cah
            JOIN auralife.case_episodes ce ON ce.id = cah.case_episode_id
            JOIN auralife.customers c ON c.id = ce.customer_id
            JOIN auralife.healers h ON h.id = cah.healer_id
            LEFT JOIN auralife.users assigned_by ON assigned_by.id = cah.assigned_by
            WHERE (?::uuid IS NULL OR cah.healer_id = ?)
              AND (?::uuid IS NULL OR ce.customer_id = ?)
              AND (?::uuid IS NULL OR ce.id = ?)
              AND (?::varchar IS NULL OR cah.status = ?)
              AND (?::date IS NULL OR cah.assigned_at::date >= ?)
              AND (?::date IS NULL OR cah.assigned_at::date <= ?)
            ORDER BY cah.assigned_at DESC, cah.id
            """);
        List<Map<String, Object>> assignments = jdbcTemplate.query(sql.toString(), (rs, row) -> {
            Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("id", rs.getObject("id", UUID.class));
            item.put("caseId", rs.getObject("case_episode_id", UUID.class));
            item.put("caseRef", rs.getString("case_ref"));
            item.put("caseName", rs.getString("case_name"));
            item.put("caseStatus", rs.getString("case_status"));
            item.put("customerId", rs.getObject("customer_id", UUID.class));
            item.put("customerName", rs.getString("customer_name"));
            item.put("healerId", rs.getObject("healer_id", UUID.class));
            item.put("healerName", rs.getString("healer_name"));
            item.put("profilePhotoUrl", rs.getString("profile_photo_url"));
            item.put("designation", rs.getString("professional_designation"));
            item.put("qualifications", stringArray(rs.getArray("approved_qualifications")));
            item.put("qualificationsVerified", rs.getBoolean("qualifications_verified"));
            item.put("experienceYears", rs.getInt("experience_years"));
            item.put("languages", stringArray(rs.getArray("languages_supported")));
            item.put("sessionFormat", rs.getString("session_format"));
            item.put("healerActive", rs.getBoolean("healer_active"));
            item.put("assignmentType", rs.getString("assignment_type"));
            item.put("assignedAt", rs.getObject("assigned_at", OffsetDateTime.class));
            item.put("startDate", rs.getObject("start_date", LocalDate.class));
            item.put("endDate", rs.getObject("end_date", LocalDate.class));
            item.put("status", rs.getString("assignment_status"));
            item.put("reason", rs.getString("reason"));
            item.put("assignmentNotes", rs.getString("assignment_notes"));
            item.put("unassignedAt", rs.getObject("unassigned_at", OffsetDateTime.class));
            item.put("reassignedFromAssignmentId",
                rs.getObject("reassigned_from_assignment_id", UUID.class));
            item.put("assignedByName", rs.getString("assigned_by_name"));
            item.put("currentWorkload", rs.getLong("current_workload"));
            return item;
        }, healerId, healerId, customerId, customerId, caseId, caseId,
            normalizedStatus, normalizedStatus, assignedFrom, assignedFrom, assignedTo, assignedTo);

        List<Map<String, Object>> unassignedCases = jdbcTemplate.query("""
            SELECT ce.id AS case_id, ce.case_ref, ce.title AS case_name, ce.status AS case_status,
                   ce.customer_id, c.full_name AS customer_name
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id = ce.customer_id
            WHERE ce.status IN ('ACTIVE', 'PENDING_REVIEW')
              AND NOT EXISTS (
                SELECT 1 FROM auralife.case_assignment_history cah
                WHERE cah.case_episode_id = ce.id AND cah.assignment_type = 'PRIMARY'
                  AND cah.status IN ('PENDING', 'ACTIVE', 'ON_HOLD', 'REASSIGNMENT_REQUESTED')
                  AND cah.unassigned_at IS NULL
              )
            ORDER BY ce.updated_at DESC, ce.case_ref
            """, (rs, row) -> {
            Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("caseId", rs.getObject("case_id", UUID.class));
            item.put("caseRef", rs.getString("case_ref"));
            item.put("caseName", rs.getString("case_name"));
            item.put("caseStatus", rs.getString("case_status"));
            item.put("customerId", rs.getObject("customer_id", UUID.class));
            item.put("customerName", rs.getString("customer_name"));
            return item;
        });
        List<Map<String, Object>> caseOptions = jdbcTemplate.query("""
            SELECT ce.id AS case_id, ce.case_ref, ce.title AS case_name, ce.status AS case_status,
                   ce.customer_id, c.full_name AS customer_name
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id = ce.customer_id
            ORDER BY ce.updated_at DESC, ce.case_ref
            """, (rs, row) -> {
            Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("caseId", rs.getObject("case_id", UUID.class));
            item.put("caseRef", rs.getString("case_ref"));
            item.put("caseName", rs.getString("case_name"));
            item.put("caseStatus", rs.getString("case_status"));
            item.put("customerId", rs.getObject("customer_id", UUID.class));
            item.put("customerName", rs.getString("customer_name"));
            return item;
        });
        List<Map<String, Object>> healerOptions = jdbcTemplate.query("""
            SELECT id, display_name, active
            FROM auralife.healers ORDER BY display_name, id
            """, (rs, row) -> {
            Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("healerId", rs.getObject("id", UUID.class));
            item.put("healerName", rs.getString("display_name"));
            item.put("active", rs.getBoolean("active"));
            return item;
        });
        Map<String, Object> response = new java.util.LinkedHashMap<>();
        response.put("summary", summary);
        response.put("assignments", assignments);
        response.put("unassignedCases", unassignedCases);
        response.put("caseOptions", caseOptions);
        response.put("healerOptions", healerOptions);
        return response;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> healerAssignmentCandidates(UUID caseId, LocalDate startDate) {
        Map<String, Object> caseDetails;
        try {
            caseDetails = jdbcTemplate.queryForMap("""
                SELECT preferred_session_format, preferred_language
                FROM auralife.case_episodes WHERE id = ?
                """, caseId);
        } catch (org.springframework.dao.EmptyResultDataAccessException missing) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CASE_NOT_FOUND", "Case was not found.");
        }
        String requiredFormat = (String) caseDetails.get("preferred_session_format");
        String requiredLanguage = (String) caseDetails.get("preferred_language");
        LocalDate effectiveDate = startDate == null ? LocalDate.now(IndiaTime.ZONE) : startDate;
        return jdbcTemplate.query("""
            SELECT h.id, h.display_name, h.profile_photo_url, h.professional_designation,
                   h.approved_qualifications, h.qualifications_verified, h.experience_years,
                   h.languages_supported, h.session_format, h.active,
                   u.status AS account_status,
                   (SELECT count(*) FROM auralife.case_assignment_history cah
                    WHERE cah.healer_id = h.id AND cah.unassigned_at IS NULL
                      AND cah.status IN ('PENDING', 'ACTIVE', 'ON_HOLD',
                                         'REASSIGNMENT_REQUESTED')) AS current_workload,
                   EXISTS (SELECT 1 FROM auralife.case_assignment_history cah
                           WHERE cah.case_episode_id = ? AND cah.healer_id = h.id
                             AND cah.unassigned_at IS NULL) AS already_assigned
            FROM auralife.healers h
            JOIN auralife.users u ON u.id = h.user_id
            ORDER BY h.display_name
            """, (rs, row) -> {
            UUID healerId = rs.getObject("id", UUID.class);
            List<String> qualifications = stringArray(rs.getArray("approved_qualifications"));
            List<String> languages = stringArray(rs.getArray("languages_supported"));
            boolean active = rs.getBoolean("active") && "ACTIVE".equals(rs.getString("account_status"));
            boolean verified = rs.getBoolean("qualifications_verified");
            String format = rs.getString("session_format");
            List<String> reasons = new ArrayList<>();
            if (!active) reasons.add("Healer account is inactive.");
            if (!verified) reasons.add("Professional qualifications are not verified.");
            if (StringUtils.hasText(requiredFormat)
                && !formatSupports(format, requiredFormat)) {
                reasons.add("Required session format is not supported.");
            }
            if (StringUtils.hasText(requiredLanguage)
                && languages.stream().noneMatch(language ->
                    language.equalsIgnoreCase(requiredLanguage.trim()))) {
                reasons.add("Required language is not listed.");
            }
            if (rs.getBoolean("already_assigned")) {
                reasons.add("This healer already has an active assignment for the case.");
            }
            String availabilityIssue = healerAvailabilityIssue(healerId, effectiveDate);
            if (availabilityIssue != null) reasons.add(availabilityIssue);

            Map<String, Object> candidate = new java.util.LinkedHashMap<>();
            candidate.put("healerId", healerId);
            candidate.put("healerName", rs.getString("display_name"));
            candidate.put("profilePhotoUrl", rs.getString("profile_photo_url"));
            candidate.put("designation", rs.getString("professional_designation"));
            candidate.put("qualifications", qualifications);
            candidate.put("qualificationsVerified", verified);
            candidate.put("experienceYears", rs.getInt("experience_years"));
            candidate.put("languages", languages);
            candidate.put("sessionFormat", format);
            candidate.put("available", availabilityIssue == null);
            candidate.put("currentWorkload", rs.getLong("current_workload"));
            candidate.put("eligible", reasons.isEmpty());
            candidate.put("ineligibilityReasons", reasons);
            return candidate;
        }, caseId);
    }

    @Transactional
    public Map<String, Object> assignCaseHealers(UUID caseId, CaseAssignmentRequest request, UUID actorId) {
        Map<String, Object> caseDetails;
        try {
            caseDetails = jdbcTemplate.queryForMap("""
                SELECT customer_id, preferred_session_format, preferred_language
                FROM auralife.case_episodes WHERE id = ? FOR UPDATE
                """, caseId);
        } catch (org.springframework.dao.EmptyResultDataAccessException missing) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CASE_NOT_FOUND", "Case was not found.");
        }
        LocalDate startDate = request.startDate() == null
            ? LocalDate.now(IndiaTime.ZONE) : request.startDate();
        LocalDate endDate = request.endDate();
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ASSIGNMENT_DATES",
                "Assignment end date cannot be before the start date.");
        }
        List<UUID> healerIds = request.healerIds().stream().distinct().toList();
        String assignmentType = StringUtils.hasText(request.assignmentType())
            ? request.assignmentType().trim().toUpperCase() : "PRIMARY";
        if ("PRIMARY".equals(assignmentType) && healerIds.size() != 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SINGLE_PRIMARY_HEALER_REQUIRED",
                "Assign one primary healer at a time.");
        }
        String reason = request.reason().trim();
        Map<String, Object> currentPrimary = jdbcTemplate.query("""
            SELECT id, healer_id, start_date, status, assignment_type
            FROM auralife.case_assignment_history
            WHERE case_episode_id = ? AND assignment_type = 'PRIMARY'
              AND unassigned_at IS NULL
              AND status IN ('PENDING', 'ACTIVE', 'ON_HOLD', 'REASSIGNMENT_REQUESTED')
            ORDER BY assigned_at DESC
            LIMIT 1
            FOR UPDATE
            """, (rs, row) -> {
            Map<String, Object> value = new java.util.LinkedHashMap<>();
            value.put("id", rs.getObject("id", UUID.class));
            value.put("healer_id", rs.getObject("healer_id", UUID.class));
            value.put("start_date", rs.getObject("start_date", LocalDate.class));
            value.put("status", rs.getString("status"));
            value.put("assignment_type", rs.getString("assignment_type"));
            return value;
        }, caseId).stream().findFirst().orElse(null);
        if ("SUPPORTING".equals(assignmentType) && currentPrimary == null) {
            throw new ApiException(HttpStatus.CONFLICT, "PRIMARY_HEALER_REQUIRED",
                "Assign a primary healer before adding a supporting healer.");
        }
        Map<String, Object> replacement = null;
        if ("PRIMARY".equals(assignmentType)) replacement = currentPrimary;
        if (request.replacesAssignmentId() != null) {
            replacement = jdbcTemplate.query("""
                SELECT id, healer_id, start_date, status, assignment_type
                FROM auralife.case_assignment_history
                WHERE id = ? AND case_episode_id = ? AND unassigned_at IS NULL
                FOR UPDATE
                """, (rs, row) -> {
                Map<String, Object> value = new java.util.LinkedHashMap<>();
                value.put("id", rs.getObject("id", UUID.class));
                value.put("healer_id", rs.getObject("healer_id", UUID.class));
                value.put("start_date", rs.getObject("start_date", LocalDate.class));
                value.put("status", rs.getString("status"));
                value.put("assignment_type", rs.getString("assignment_type"));
                return value;
            }, request.replacesAssignmentId(), caseId).stream().findFirst().orElse(null);
            if (replacement == null || !assignmentType.equals(replacement.get("assignment_type"))) {
                throw new ApiException(HttpStatus.NOT_FOUND, "HEALER_ASSIGNMENT_NOT_FOUND",
                    "The active assignment selected for replacement was not found.");
            }
        }
        if ("PRIMARY".equals(assignmentType) && currentPrimary != null
            && replacement != null && !currentPrimary.get("id").equals(replacement.get("id"))) {
            throw new ApiException(HttpStatus.CONFLICT, "PRIMARY_ASSIGNMENT_CHANGED",
                "The primary assignment changed. Refresh the case before reassigning.");
        }
        UUID previousAssignmentId = replacement == null
            ? null : (UUID) replacement.get("id");
        UUID previousPrimaryId = currentPrimary == null
            ? null : (UUID) currentPrimary.get("healer_id");
        if (replacement != null && healerIds.contains(replacement.get("healer_id"))) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_ACTIVE_ASSIGNMENT",
                "The selected healer is already assigned to this case.");
        }
        if (replacement != null && replacement.get("start_date") instanceof LocalDate currentStart
            && startDate.isBefore(currentStart)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_REASSIGNMENT_EFFECTIVE_DATE",
                "A replacement cannot take effect before the current assignment starts.");
        }

        for (UUID healerId : healerIds) {
            Map<String, Object> healer;
            try {
                healer = jdbcTemplate.queryForMap("""
                    SELECT h.active, h.qualifications_verified, h.session_format,
                           h.languages_supported, u.status AS account_status
                    FROM auralife.healers h JOIN auralife.users u ON u.id = h.user_id
                    WHERE h.id = ?
                    """, healerId);
            } catch (org.springframework.dao.EmptyResultDataAccessException missing) {
                throw new ApiException(HttpStatus.NOT_FOUND, "HEALER_NOT_FOUND",
                    "The selected healer was not found.");
            }
            if (!Boolean.TRUE.equals(healer.get("active"))
                || !"ACTIVE".equals(healer.get("account_status"))) {
                throw new ApiException(HttpStatus.CONFLICT, "INACTIVE_HEALER",
                    "Inactive healers cannot be assigned.");
            }
            if (!Boolean.TRUE.equals(healer.get("qualifications_verified"))) {
                throw new ApiException(HttpStatus.CONFLICT, "UNVERIFIED_HEALER",
                    "Only verified healers can be assigned.");
            }
            if (StringUtils.hasText((String) caseDetails.get("preferred_session_format"))
                && !formatSupports((String) healer.get("session_format"),
                    (String) caseDetails.get("preferred_session_format"))) {
                throw new ApiException(HttpStatus.CONFLICT, "SESSION_FORMAT_MISMATCH",
                    "The healer does not support the case session format.");
            }
            String requiredLanguage = (String) caseDetails.get("preferred_language");
            List<String> supportedLanguages = jdbcTemplate.query("""
                SELECT languages_supported FROM auralife.healers WHERE id = ?
                """, (rs, row) -> stringArray(rs.getArray("languages_supported")), healerId)
                .stream().findFirst().orElse(List.of());
            if (StringUtils.hasText(requiredLanguage)
                && supportedLanguages.stream().noneMatch(language ->
                    language.equalsIgnoreCase(requiredLanguage.trim()))) {
                throw new ApiException(HttpStatus.CONFLICT, "LANGUAGE_MISMATCH",
                    "The healer does not list the case's preferred language.");
            }
            String availabilityIssue = healerAvailabilityIssue(healerId, startDate);
            if (availabilityIssue != null) {
                throw new ApiException(HttpStatus.CONFLICT, "HEALER_UNAVAILABLE",
                    availabilityIssue);
            }
            Integer duplicate = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM auralife.case_assignment_history
                WHERE case_episode_id = ? AND healer_id = ? AND unassigned_at IS NULL
                  AND status IN ('PENDING', 'ACTIVE', 'ON_HOLD', 'REASSIGNMENT_REQUESTED')
                  AND (? IS NULL OR id <> ?)
                """, Integer.class, caseId, healerId, previousAssignmentId, previousAssignmentId);
            if (duplicate != null && duplicate > 0) {
                throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_ACTIVE_ASSIGNMENT",
                    "This healer already has an active assignment for the case.");
            }
        }

        if (replacement != null) {
            jdbcTemplate.update("""
                UPDATE auralife.case_assignment_history
                SET unassigned_at = now(), status = 'REASSIGNED',
                    end_date = ?, updated_at = now()
                WHERE id = ?
                """, startDate.minusDays(1), previousAssignmentId);
            recordAssignmentStatusChange(previousAssignmentId,
                (String) replacement.get("status"), "REASSIGNED", actorId, reason);
            jdbcTemplate.update("""
                INSERT INTO auralife.notifications(user_id, category, title, body, dedupe_key)
                SELECT h.user_id, 'CASE_ASSIGNMENT',
                       CASE WHEN ? = 'REASSIGNMENT_REQUESTED'
                            THEN 'Reassignment request approved' ELSE 'Case assignment ended' END,
                       'Your assignment for case ' || ce.case_ref || ' has ended.',
                       'case-assignment-ended:' || cah.id
                FROM auralife.case_assignment_history cah
                JOIN auralife.healers h ON h.id = cah.healer_id
                JOIN auralife.case_episodes ce ON ce.id = cah.case_episode_id
                WHERE cah.id = ? AND h.user_id IS NOT NULL
                ON CONFLICT (user_id, dedupe_key) DO NOTHING
                """, replacement.get("status"), previousAssignmentId);
        }

        for (UUID healerId : healerIds) {
            UUID assignmentId = jdbcTemplate.queryForObject("""
                INSERT INTO auralife.case_assignment_history(
                  case_episode_id, healer_id, assigned_by, reason, start_date, end_date,
                  status, assignment_notes, reassigned_from_assignment_id, assignment_type)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """, UUID.class, caseId, healerId, actorId, reason, startDate, endDate,
                assignmentStatus(startDate, endDate),
                StringUtils.hasText(request.assignmentNotes())
                    ? request.assignmentNotes().trim() : null,
                "PRIMARY".equals(assignmentType) ? previousAssignmentId : null,
                assignmentType);
            recordAssignmentStatusChange(assignmentId, null,
                assignmentStatus(startDate, endDate), actorId, reason);
                jdbcTemplate.update("""
                    INSERT INTO auralife.notifications(user_id, category, title, body, dedupe_key)
                    SELECT h.user_id, 'CASE_ASSIGNMENT', 'New case assignment',
                           'You have a new ' || lower(?) || ' assignment for case ' || ce.case_ref || '.',
                           'case-assignment-created:' || ?
                    FROM auralife.healers h
                    JOIN auralife.case_episodes ce ON ce.id = ?
                    WHERE h.id = ? AND h.user_id IS NOT NULL
                    ON CONFLICT (user_id, dedupe_key) DO NOTHING
                    """, assignmentType, assignmentId, caseId, healerId);
        }
        if ("PRIMARY".equals(assignmentType)) {
            jdbcTemplate.update("""
                UPDATE auralife.case_episodes SET healer_id = ?, updated_at = now() WHERE id = ?
                """, healerIds.get(0), caseId);
        }
        String healerArray = healerIds.stream()
            .filter(healerId -> healerId != null)
            .map(healerId -> healerId.toString())
            .collect(java.util.stream.Collectors.joining(",", "{", "}"));
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs(actor_user_id,actor_role,action,resource_type,resource_id,previous_value,new_value,operation_result,metadata)
            SELECT ?, (SELECT min(r.code) FROM auralife.user_roles ur JOIN auralife.roles r ON r.id=ur.role_id WHERE ur.user_id=?),
              'CASE_HEALERS_ASSIGNED','CASE_EPISODE',?,?::jsonb,
              jsonb_build_object('healerIds',to_jsonb(?::uuid[]),'assignmentType',?,'reason',?),'SUCCESS','{}'::jsonb)
            """, actorId, actorId, caseId,
            previousPrimaryId == null ? "[]" : "[\"" + previousPrimaryId + "\"]",
            healerArray, assignmentType, reason);

        Map<String, Object> customer = jdbcTemplate.queryForMap("""
            SELECT ce.customer_id,c.full_name,c.guest_email,c.phone_e164,ce.case_ref
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id=ce.customer_id
            WHERE ce.id=?
            """, caseId);
        String customerName = (String) customer.get("full_name");
        String caseRef = (String) customer.get("case_ref");
        for (UUID healerId : healerIds) {
            String healerName = jdbcTemplate.queryForObject(
                "SELECT display_name FROM auralife.healers WHERE id=?",
                String.class, healerId);
            notifications.enqueueCustomerEvent(
                (UUID) customer.get("customer_id"), customerName,
                (String) customer.get("guest_email"), (String) customer.get("phone_e164"),
                caseId, caseId, "CASE_EPISODE", "HEALER_ASSIGNED",
                "Healer assigned", "Dear " + customerName + ", healer " + healerName
                    + " has been assigned to your AuraLife case.",
                "healer-assigned:" + caseId + ":" + healerId,
                Map.of("customerName", customerName, "healerName", healerName,
                    "bookingId", caseRef));
        }
        return caseDetail(caseId, actorId);
    }

    @Transactional
    public Map<String, Object> removeCaseHealer(
        UUID caseId,
        UUID assignmentId,
        CaseAssignmentRemovalRequest request,
        UUID actorId
    ) {
        Map<String, Object> assignment = jdbcTemplate.query("""
            SELECT healer_id, assignment_type, status
            FROM auralife.case_assignment_history
            WHERE id = ? AND case_episode_id = ? AND unassigned_at IS NULL
            FOR UPDATE
            """, (rs, row) -> {
            Map<String, Object> value = new java.util.LinkedHashMap<>();
            value.put("healerId", rs.getObject("healer_id", UUID.class));
            value.put("assignmentType", rs.getString("assignment_type"));
            value.put("status", rs.getString("status"));
            return value;
        }, assignmentId, caseId).stream().findFirst().orElse(null);
        if (assignment == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "HEALER_ASSIGNMENT_NOT_FOUND",
                "The active healer assignment was not found.");
        }
        jdbcTemplate.update("""
            UPDATE auralife.case_assignment_history
            SET unassigned_at = COALESCE(unassigned_at, now()),
                status = 'REMOVED',
                end_date = COALESCE(end_date, current_date),
                reason = ?,
                updated_at = now()
            WHERE id = ? AND case_episode_id = ? AND unassigned_at IS NULL
            """, request.reason().trim(), assignmentId, caseId);
        recordAssignmentStatusChange(assignmentId, (String) assignment.get("status"),
            "REMOVED", actorId, request.reason().trim());
        jdbcTemplate.update("""
            INSERT INTO auralife.notifications(user_id, category, title, body, dedupe_key)
            SELECT h.user_id, 'CASE_ASSIGNMENT', 'Case assignment removed',
                   'Your assignment for case ' || ce.case_ref || ' was removed.',
                   'case-assignment-removed:' || cah.id
            FROM auralife.case_assignment_history cah
            JOIN auralife.healers h ON h.id = cah.healer_id
            JOIN auralife.case_episodes ce ON ce.id = cah.case_episode_id
            WHERE cah.id = ? AND h.user_id IS NOT NULL
            ON CONFLICT (user_id, dedupe_key) DO NOTHING
            """, assignmentId);
        if ("PRIMARY".equals(assignment.get("assignmentType"))) {
            jdbcTemplate.update("""
            UPDATE auralife.case_episodes
                SET healer_id = NULL, updated_at = now()
                WHERE id = ? AND healer_id = ?
                """, caseId, assignment.get("healerId"));
        }
        jdbcTemplate.update("""
            INSERT INTO auralife.case_timeline(
              case_episode_id, event_type, title, description, actor_user_id,
              event_reference, source_type, source_id)
            VALUES (?, 'HEALER_REMOVED', 'Healer assignment removed',
                    'The active healer assignment was removed.', ?, ?, 'CASE_ASSIGNMENT', ?)
            ON CONFLICT DO NOTHING
            """, caseId, actorId,
            "case:" + caseId + ":assignment-remove:" + assignmentId, assignmentId);
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs(actor_user_id,actor_role,action,resource_type,resource_id,previous_value,new_value,operation_result,metadata)
            SELECT ?, (SELECT min(r.code) FROM auralife.user_roles ur JOIN auralife.roles r ON r.id=ur.role_id WHERE ur.user_id=?),
              'CASE_HEALER_REMOVED','CASE_EPISODE',?, '{}'::jsonb,
              jsonb_build_object('assignmentId',?,'reason',?),'SUCCESS','{}'::jsonb)
            """, actorId, actorId, caseId, assignmentId, request.reason().trim());
        Map<String, Object> customer = jdbcTemplate.queryForMap("""
            SELECT ce.customer_id, c.full_name, c.guest_email, c.phone_e164,
                   h.display_name AS healer_name, ce.case_ref
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id = ce.customer_id
            JOIN auralife.healers h ON h.id = ?
            WHERE ce.id = ?
            """, assignment.get("healerId"), caseId);
        String customerName = (String) customer.get("full_name");
        notifications.enqueueCustomerEvent(
            (UUID) customer.get("customer_id"), customerName,
            (String) customer.get("guest_email"), (String) customer.get("phone_e164"),
            caseId, caseId, "CASE_EPISODE", "HEALER_REMOVED",
            "Healer removed", "The healer assignment for case "
                + customer.get("case_ref") + " was ended.",
            "healer-removed:" + assignmentId,
            Map.of("customerName", customerName,
                "caseRef", (String) customer.get("case_ref")));
        return caseDetail(caseId, actorId);
    }

    @Transactional
    public Map<String, Object> updateCaseAssignmentStatus(
        UUID assignmentId,
        CaseAssignmentStatusRequest request,
        UUID actorId
    ) {
        Map<String, Object> assignment = jdbcTemplate.query("""
            SELECT id, case_episode_id, healer_id, assignment_type, status, unassigned_at
            FROM auralife.case_assignment_history
            WHERE id = ?
            FOR UPDATE
            """, (rs, row) -> {
            Map<String, Object> value = new java.util.LinkedHashMap<>();
            value.put("id", rs.getObject("id", UUID.class));
            value.put("caseId", rs.getObject("case_episode_id", UUID.class));
            value.put("healerId", rs.getObject("healer_id", UUID.class));
            value.put("assignmentType", rs.getString("assignment_type"));
            value.put("status", rs.getString("status"));
            value.put("unassignedAt", rs.getObject("unassigned_at", OffsetDateTime.class));
            return value;
        }, assignmentId).stream().findFirst().orElse(null);
        if (assignment == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "HEALER_ASSIGNMENT_NOT_FOUND",
                "The healer assignment was not found.");
        }
        String fromStatus = (String) assignment.get("status");
        String toStatus = request.status().trim().toUpperCase();
        if (assignment.get("unassignedAt") != null || !assignmentStatusTransitionAllowed(
            fromStatus, toStatus)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_ASSIGNMENT_STATUS_TRANSITION",
                "The assignment cannot be changed from " + fromStatus + " to " + toStatus + ".");
        }
        String reason = request.reason().trim();
        boolean ended = List.of("COMPLETED", "CANCELLED").contains(toStatus);
        jdbcTemplate.update("""
            UPDATE auralife.case_assignment_history
            SET status = ?, reason = ?, end_date = CASE WHEN ? THEN COALESCE(end_date, ?) ELSE end_date END,
                unassigned_at = CASE WHEN ? THEN now() ELSE unassigned_at END, updated_at = now()
            WHERE id = ?
            """, toStatus, reason, ended, LocalDate.now(IndiaTime.ZONE), ended, assignmentId);
        recordAssignmentStatusChange(assignmentId, fromStatus, toStatus, actorId, reason);
        if (ended && "PRIMARY".equals(assignment.get("assignmentType"))) {
            jdbcTemplate.update("""
                UPDATE auralife.case_episodes
                SET healer_id = NULL, updated_at = now()
                WHERE id = ? AND healer_id = ?
                """, assignment.get("caseId"), assignment.get("healerId"));
        }
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs(
              actor_user_id, actor_role, action, resource_type, resource_id,
              previous_value, new_value, operation_result, metadata)
            SELECT ?, (SELECT min(r.code) FROM auralife.user_roles ur
                       JOIN auralife.roles r ON r.id=ur.role_id WHERE ur.user_id=?),
                   'CASE_ASSIGNMENT_STATUS_CHANGED', 'CASE_ASSIGNMENT', ?, ?::jsonb,
                   jsonb_build_object('status', ?, 'reason', ?), 'SUCCESS', '{}'::jsonb
            """, actorId, actorId, assignmentId,
            "{\"status\":\"" + fromStatus + "\"}", toStatus, reason);
        if ("REASSIGNMENT_REQUESTED".equals(fromStatus) && "ACTIVE".equals(toStatus)) {
            jdbcTemplate.update("""
                INSERT INTO auralife.notifications(user_id, category, title, body, dedupe_key)
                SELECT h.user_id, 'CASE_ASSIGNMENT', 'Reassignment request declined',
                       'Your reassignment request for case ' || ce.case_ref
                           || ' was declined. Reason: ' || ?,
                       'case-assignment-declined:' || cah.id
                FROM auralife.case_assignment_history cah
                JOIN auralife.healers h ON h.id = cah.healer_id
                JOIN auralife.case_episodes ce ON ce.id = cah.case_episode_id
                WHERE cah.id = ? AND h.user_id IS NOT NULL
                ON CONFLICT (user_id, dedupe_key) DO NOTHING
                """, reason, assignmentId);
        }
        return caseDetail((UUID) assignment.get("caseId"), actorId);
    }

    static boolean assignmentStatusTransitionAllowed(String from, String to) {
        return switch (from) {
            case "PENDING" -> List.of("ACTIVE", "ON_HOLD", "CANCELLED",
                "REASSIGNMENT_REQUESTED").contains(to);
            case "ACTIVE" -> List.of("ON_HOLD", "COMPLETED", "CANCELLED",
                "REASSIGNMENT_REQUESTED").contains(to);
            case "ON_HOLD" -> List.of("ACTIVE", "COMPLETED", "CANCELLED",
                "REASSIGNMENT_REQUESTED").contains(to);
            case "REASSIGNMENT_REQUESTED" -> List.of("ACTIVE", "ON_HOLD",
                "CANCELLED").contains(to);
            default -> false;
        };
    }

    private void recordAssignmentStatusChange(
        UUID assignmentId, String fromStatus, String toStatus, UUID actorId, String reason
    ) {
        jdbcTemplate.update("""
            INSERT INTO auralife.case_assignment_status_history(
                assignment_id, from_status, to_status, changed_by, reason)
            VALUES (?, ?, ?, ?, ?)
            """, assignmentId, fromStatus, toStatus, actorId, reason);
    }

    private String healerAvailabilityIssue(UUID healerId, LocalDate date) {
        int weekday = date.getDayOfWeek().getValue() % 7;
        Integer weekly = jdbcTemplate.queryForObject("""
            SELECT count(*)
            FROM auralife.healer_availability
            WHERE healer_id = ?
              AND active = true
              AND weekday = ?
              AND (effective_from IS NULL OR effective_from <= ?)
              AND (effective_to IS NULL OR effective_to >= ?)
            """, Integer.class, healerId, weekday, date, date);
        Integer daily = jdbcTemplate.queryForObject("""
            SELECT count(*)
            FROM auralife.healer_daily_availability
            WHERE healer_id = ? AND active = true AND available_date = ?
            """, Integer.class, healerId, date);
        Integer holiday = jdbcTemplate.queryForObject("""
            SELECT count(*)
            FROM auralife.holiday_records hr
            WHERE hr.approval_status = 'APPROVED'
              AND hr.start_date <= ? AND COALESCE(hr.end_date, hr.start_date) >= ?
              AND (hr.holiday_type <> 'WEEKLY_OFF' OR hr.recurrence_weekday = ?)
              AND (hr.scope = 'PRACTICE' OR EXISTS (
                    SELECT 1 FROM auralife.holiday_record_healers hrh
                    WHERE hrh.holiday_id = hr.id AND hrh.healer_id = ?
              ))
            """, Integer.class, date, date, weekday, healerId);
        Integer blockingExceptions = jdbcTemplate.queryForObject("""
            SELECT count(*)
            FROM auralife.healer_availability_exceptions
            WHERE healer_id = ? AND available = false
              AND starts_at < ? AND ends_at > ?
            """, Integer.class, healerId,
            date.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime(),
            date.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime());
        if ((weekly == null || weekly == 0) && (daily == null || daily == 0)) {
            return "No active availability is scheduled for the assignment start date.";
        }
        if (holiday != null && holiday > 0) return "The healer has approved leave or a holiday.";
        if (blockingExceptions != null && blockingExceptions > 0) {
            return "The healer has an approved availability block on the assignment start date.";
        }
        return null;
    }

    private static boolean formatSupports(String healerFormat, String requiredFormat) {
        if (!StringUtils.hasText(requiredFormat)) return true;
        if (!StringUtils.hasText(healerFormat)) return false;
        String supported = healerFormat.trim().toUpperCase();
        String required = requiredFormat.trim().toUpperCase();
        return supported.equals(required) || supported.equals("BOTH")
            || supported.equals("DISTANCE_AND_IN_PERSON")
            || supported.equals("ALL");
    }

    static String assignmentStatus(LocalDate startDate, LocalDate endDate) {
        LocalDate today = LocalDate.now(IndiaTime.ZONE);
        if (startDate != null && startDate.isAfter(today)) return "PENDING";
        if (endDate != null && endDate.isBefore(today)) return "COMPLETED";
        return "ACTIVE";
    }

    @Transactional
    public Map<String, Object> addProgressNote(UUID caseId, UUID actorId, CaseProgressNoteRequest request) {
        if (jdbcTemplate.queryForObject("SELECT count(*) FROM auralife.case_episodes WHERE id = ?", Integer.class, caseId) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CASE_NOT_FOUND", "Case was not found.");
        }
        String noteType = StringUtils.hasText(request.noteType()) ? request.noteType() : "PROGRESS";
        UUID noteId = jdbcTemplate.queryForObject("""
            INSERT INTO auralife.case_notes(
              case_episode_id, author_id, note_type, content, shared_with_customer, session_observation)
            VALUES (?, ?, ?, ?, ?, ?)
            RETURNING id
            """, UUID.class, caseId, actorId, noteType, request.content().trim(),
            request.sharedWithCustomer(), request.sessionObservation());
        jdbcTemplate.update("""
            INSERT INTO auralife.case_timeline(
              case_episode_id, event_type, title, description, actor_user_id,
              event_reference, source_type, source_id)
            VALUES (?, 'PROGRESS_UPDATE', 'Progress update', ?, ?, ?, 'CASE_NOTE', ?)
            ON CONFLICT DO NOTHING
            """, caseId, request.sessionObservation()
                ? "Session observation recorded." : "Case progress update recorded.",
            actorId, "case:" + caseId + ":progress:" + noteId, noteId);
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs(actor_user_id,actor_role,action,resource_type,resource_id,new_value,operation_result,metadata)
            VALUES (?,'ADMIN','CASE_PROGRESS_NOTE_CREATED','CASE_EPISODE',?,jsonb_build_object('noteId',?,'noteType',?,'sharedWithCustomer',?,'sessionObservation',?),'SUCCESS','{}'::jsonb)
            """,actorId,caseId,noteId,noteType,request.sharedWithCustomer(),request.sessionObservation());
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("id", noteId);
        result.put("caseEpisodeId", caseId);
        result.put("noteType", noteType);
        result.put("content", request.content().trim());
        result.put("sharedWithCustomer", request.sharedWithCustomer());
        result.put("sessionObservation", request.sessionObservation());
        result.put("createdAt", java.time.Instant.now());
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> caseById(UUID caseId) {
        List<Map<String, Object>> rows = jdbcTemplate.query("""
            SELECT ce.id, ce.case_ref, ce.title, ce.status, ce.primary_ailment, ce.complexity_tag,
                   ce.start_date, ce.completion_date, ce.created_at, ce.updated_at,
                   h.display_name AS healer_name
            FROM auralife.case_episodes ce
            LEFT JOIN auralife.healers h ON h.id = ce.healer_id
            WHERE ce.id = ?
            """, (rs, row) -> caseSummary(rs), caseId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CASE_NOT_FOUND", "Case was not found.");
        }
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> addCaseNote(UUID caseId, UUID authorId, CaseNoteRequest request) {
        if (jdbcTemplate.queryForObject("SELECT count(*) FROM auralife.case_episodes WHERE id = ?", Integer.class, caseId) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CASE_NOT_FOUND", "Case was not found.");
        }
        UUID noteId = jdbcTemplate.queryForObject("""
            INSERT INTO auralife.case_notes (case_episode_id, author_id, note_type, content)
            VALUES (?, ?, ?, ?)
            RETURNING id
            """, UUID.class, caseId, authorId,
            StringUtils.hasText(request.noteType()) ? request.noteType().trim().toUpperCase() : "PROGRESS",
            request.content().trim());
        Map<String, Object> note = new java.util.LinkedHashMap<>();
        note.put("id", noteId);
        note.put("caseEpisodeId", caseId);
        note.put("noteType", StringUtils.hasText(request.noteType()) ? request.noteType().trim().toUpperCase() : "PROGRESS");
        note.put("content", request.content().trim());
        note.put("createdAt", java.time.Instant.now());
        return note;
    }

    @Transactional
    public UUID uploadCaseDocument(UUID customerId, UUID caseId, UUID sessionId, UUID previousDocumentId,
        UUID authorId, MultipartFile file, String title, String category, String description,
        String documentDate, boolean sharedWithCustomer) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_DOCUMENT", "A document or photo is required.");
        }
        if (file.getSize() > 8 * 1024 * 1024) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DOCUMENT_TOO_LARGE", "Maximum file size is 8 MB.");
        }
        if (!documentCategories().contains(category)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DOCUMENT_CATEGORY", "Select a valid document category.");
        }
        if (!StringUtils.hasText(title) || title.trim().length() > 200) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DOCUMENT_TITLE", "Document title is required and must be 200 characters or fewer.");
        }
        if (description != null && description.length() > 1000) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DOCUMENT_DESCRIPTION", "Document description must be 1000 characters or fewer.");
        }
        LocalDate parsedDocumentDate = parseDocumentDate(documentDate);
        if (caseId != null) {
            Integer owned = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM auralife.case_episodes WHERE id = ? AND customer_id = ?
                """, Integer.class, caseId, customerId);
            if (owned == null || owned == 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "CASE_CUSTOMER_MISMATCH",
                    "The document case does not belong to this customer.");
            }
        }
        try {
            String fileName = safeDocumentFileName(file.getOriginalFilename());
            byte[] bytes = file.getBytes();
            String contentType = validateDocumentContent(fileName, bytes);
            if (sessionId != null) {
                Integer belongsToCustomer = jdbcTemplate.queryForObject("""
                    SELECT count(*) FROM auralife.therapy_sessions ts
                    JOIN auralife.appointments a ON a.id = ts.appointment_id
                    WHERE ts.id = ? AND a.customer_id = ? AND (? IS NULL OR a.case_episode_id = ?)
                    """, Integer.class, sessionId, customerId, caseId, caseId);
                if (belongsToCustomer == null || belongsToCustomer == 0) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "SESSION_CUSTOMER_MISMATCH",
                        "The document session does not belong to this customer.");
                }
            }
            UUID versionGroupId = null;
            int versionNumber = 1;
            if (previousDocumentId != null) {
                Map<String, Object> previous = caseDocumentMetadata(previousDocumentId);
                if (!customerId.equals(previous.get("customerId"))
                    || !java.util.Objects.equals(caseId, previous.get("caseEpisodeId"))
                    || !java.util.Objects.equals(sessionId, previous.get("therapySessionId"))) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "DOCUMENT_VERSION_MISMATCH",
                        "A new version must keep the original customer, case and session associations.");
                }
                versionGroupId = (UUID) previous.get("versionGroupId");
                Integer nextVersion = jdbcTemplate.queryForObject("""
                    SELECT COALESCE(MAX(version_number), 0) + 1
                    FROM auralife.case_documents WHERE version_group_id = ? AND archived_at IS NULL
                    """, Integer.class, versionGroupId);
                versionNumber = nextVersion == null ? 1 : nextVersion;
            }
            final UUID groupId = versionGroupId;
            final int nextVersion = versionNumber;
            final UUID newDocumentId = UUID.randomUUID();
            if (groupId != null) {
                UUID duplicateSourceId = pdfVersions.duplicateForCaseDocument(groupId, bytes);
                if (duplicateSourceId != null) {
                    return duplicateSourceId;
                }
            }
            UUID insertedId = jdbcTemplate.queryForObject("""
                INSERT INTO auralife.case_documents
                  (id, customer_id, case_episode_id, uploaded_by, file_name, content_type, file_size, file_data,
                   title, category, description, document_date, therapy_session_id, shared_with_customer,
                   version_group_id, version_number)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """, UUID.class, newDocumentId, customerId, caseId, authorId, fileName, contentType,
                file.getSize(), bytes, title.trim(), category,
                description == null ? null : (StringUtils.hasText(description) ? description.trim() : null),
                parsedDocumentDate, sessionId, sharedWithCustomer, groupId == null ? newDocumentId : groupId, nextVersion);
            pdfVersions.createForCaseDocument(insertedId, authorId, bytes,
                previousDocumentId == null ? "Initial document upload" : "Document regenerated");
            Map<String, Object> payload = new java.util.LinkedHashMap<>();
            payload.put("title", title.trim());
            payload.put("category", category);
            payload.put("description",
                description == null ? null : (StringUtils.hasText(description) ? description.trim() : null));
            payload.put("documentDate", parsedDocumentDate);
            payload.put("sharedWithCustomer", sharedWithCustomer);
            payload.put("versionNumber", nextVersion);
            approvals.submit(new ApprovalSubmitRequest(
                "CASE_DOCUMENT", "UPLOAD_FOR_REVIEW", insertedId, customerId, caseId, sessionId,
                "NORMAL", payload, previousDocumentId == null ? Map.of() : caseDocumentMetadata(previousDocumentId)),
                authorId);
            auditDocument(authorId, previousDocumentId == null ? "DOCUMENT_UPLOADED" : "DOCUMENT_VERSION_UPLOADED",
                insertedId, Map.of("customerId", customerId.toString(), "category", category, "version", nextVersion));
            return insertedId;
        } catch (java.io.IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DOCUMENT_READ_FAILED", "Could not read the uploaded file.");
        }
    }

    @Transactional
    public Map<String, Object> caseDocument(UUID documentId, UUID actorId) {
        List<Map<String, Object>> rows = jdbcTemplate.query("""
            SELECT id, file_name, content_type, file_data
            FROM auralife.case_documents WHERE id = ? AND archived_at IS NULL
            """, (rs, row) -> {
                Map<String, Object> map = new java.util.LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("fileName", rs.getString("file_name"));
                map.put("contentType", rs.getString("content_type"));
                map.put("fileData", rs.getBytes("file_data"));
                return map;
            }, documentId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "Document was not found.");
        }
        auditDocument(actorId, "DOCUMENT_DOWNLOADED", documentId, Map.of());
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> approvedCustomerDocuments(UUID userId) {
        return jdbcTemplate.query("""
            SELECT d.id,d.file_name,d.content_type,d.file_size,d.title,d.category,d.description,
                   d.document_date,d.case_episode_id,ce.case_ref,d.therapy_session_id,d.version_number,d.created_at
            FROM auralife.case_documents d
            JOIN auralife.customers c ON c.id=d.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id=d.case_episode_id
            WHERE c.user_id=? AND d.shared_with_customer=true AND d.archived_at IS NULL
            ORDER BY d.created_at DESC
            """, (rs,row)->documentMetadataRow(rs), userId);
    }

    @Transactional
    public Map<String,Object> customerDocument(UUID userId, UUID documentId) {
        Map<String,Object> file=jdbcTemplate.query("""
            SELECT d.id,d.file_name,d.content_type,d.file_data
            FROM auralife.case_documents d JOIN auralife.customers c ON c.id=d.customer_id
            WHERE d.id=? AND c.user_id=? AND d.shared_with_customer=true AND d.archived_at IS NULL
            """,(rs,row)->Map.<String,Object>of("id",rs.getObject("id",UUID.class),"fileName",rs.getString("file_name"),
                "contentType",rs.getString("content_type"),"fileData",rs.getBytes("file_data")),documentId,userId)
            .stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"DOCUMENT_NOT_FOUND","Approved document was not found."));
        auditDocument(userId,"CUSTOMER_DOCUMENT_DOWNLOADED",documentId,Map.of());
        return file;
    }

    @Transactional(readOnly = true)
    public List<Map<String,Object>> healerDocuments(UUID userId) {
        return jdbcTemplate.query("""
            SELECT DISTINCT d.id,d.file_name,d.content_type,d.file_size,d.title,d.category,d.description,
                   d.document_date,d.case_episode_id,ce.case_ref,d.therapy_session_id,d.version_number,d.created_at
            FROM auralife.case_documents d
            JOIN auralife.case_assignment_history cah ON cah.case_episode_id=d.case_episode_id AND cah.unassigned_at IS NULL
            JOIN auralife.healers h ON h.id=cah.healer_id AND h.user_id=?
            LEFT JOIN auralife.case_episodes ce ON ce.id=d.case_episode_id
            WHERE d.archived_at IS NULL
            ORDER BY d.created_at DESC
            """,(rs,row)->documentMetadataRow(rs),userId);
    }

    @Transactional
    public Map<String,Object> healerDocument(UUID userId,UUID documentId) {
        Map<String,Object> file=jdbcTemplate.query("""
            SELECT d.id,d.file_name,d.content_type,d.file_data
            FROM auralife.case_documents d
            JOIN auralife.case_assignment_history cah ON cah.case_episode_id=d.case_episode_id AND cah.unassigned_at IS NULL
            JOIN auralife.healers h ON h.id=cah.healer_id AND h.user_id=?
            WHERE d.id=? AND d.archived_at IS NULL
            """,(rs,row)->Map.<String,Object>of("id",rs.getObject("id",UUID.class),"fileName",rs.getString("file_name"),
                "contentType",rs.getString("content_type"),"fileData",rs.getBytes("file_data")),userId,documentId)
            .stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"DOCUMENT_NOT_FOUND","Assigned case document was not found."));
        auditDocument(userId,"HEALER_DOCUMENT_DOWNLOADED",documentId,Map.of());
        return file;
    }

    private Map<String,Object> documentMetadataRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        Map<String,Object> row=new java.util.LinkedHashMap<>();
        row.put("id",rs.getObject("id",UUID.class)); row.put("fileName",rs.getString("file_name"));
        row.put("contentType",rs.getString("content_type")); row.put("fileSize",rs.getLong("file_size"));
        row.put("title",rs.getString("title")); row.put("category",rs.getString("category"));
        row.put("description",rs.getString("description")); row.put("documentDate",rs.getObject("document_date",LocalDate.class));
        row.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class)); row.put("caseRef",rs.getString("case_ref"));
        row.put("therapySessionId",rs.getObject("therapy_session_id",UUID.class)); row.put("version",rs.getInt("version_number"));
        row.put("createdAt",rs.getObject("created_at",java.time.OffsetDateTime.class)); return row;
    }

    @Transactional
    public void archiveCaseDocument(UUID documentId, UUID actorId) {
        if (jdbcTemplate.update("""
            UPDATE auralife.case_documents SET archived_at = now(), archived_by = ?, updated_at = now()
            WHERE id = ? AND archived_at IS NULL
            """, actorId, documentId) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "Document was not found.");
        }
        auditDocument(actorId, "DOCUMENT_ARCHIVED", documentId, Map.of());
    }

    @Transactional
    public void updateCaseDocument(UUID documentId, Map<String, Object> request, UUID actorId) {
        String title = request.get("title") instanceof String value ? value.trim() : "";
        String category = request.get("category") instanceof String value ? value : "";
        String description = request.get("description") instanceof String value ? value.trim() : null;
        String documentDate = request.get("documentDate") instanceof String value ? value : null;
        LocalDate parsedDocumentDate = parseDocumentDate(documentDate);
        if (title.isBlank() || title.length() > 200 || !documentCategories().contains(category)
            || (description != null && description.length() > 1000)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DOCUMENT_DETAILS", "Document details are invalid.");
        }
        boolean shared = Boolean.TRUE.equals(request.get("sharedWithCustomer"));
        Map<String,Object> old=jdbcTemplate.query("SELECT title,category,description,document_date,shared_with_customer FROM auralife.case_documents WHERE id=? AND archived_at IS NULL",
            (rs,row)->Map.<String,Object>of("title",rs.getString("title"),"category",rs.getString("category"),
                "description",rs.getString("description")==null?"":rs.getString("description"),
                "documentDate",rs.getObject("document_date")==null?"":rs.getObject("document_date").toString(),
                "sharedWithCustomer",rs.getBoolean("shared_with_customer")),documentId).stream().findFirst()
            .orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"DOCUMENT_NOT_FOUND","Document was not found."));
        int count = jdbcTemplate.update("""
            UPDATE auralife.case_documents
            SET title = ?, category = ?, description = ?, document_date = ?, shared_with_customer = ?, updated_at = now()
            WHERE id = ? AND archived_at IS NULL
            """, title, category, description, parsedDocumentDate, shared, documentId);
        if (count == 0) throw new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "Document was not found.");
        pdfVersions.setCaseDocumentVisibility(documentId, shared);
        Map<String,Object> current=new java.util.LinkedHashMap<>(); current.put("title",title); current.put("category",category);
        current.put("description",description==null?"":description); current.put("documentDate",parsedDocumentDate==null?"":parsedDocumentDate.toString());
        current.put("sharedWithCustomer",shared);
        Map<String,Object> before=new java.util.LinkedHashMap<>(),after=new java.util.LinkedHashMap<>();
        for(String key:current.keySet()) if(!java.util.Objects.equals(old.get(key),current.get(key))){before.put(key,old.get(key));after.put(key,current.get(key));}
        if(!after.isEmpty()) jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs(actor_user_id,actor_role,action,resource_type,resource_id,previous_value,new_value,operation_result,metadata)
            SELECT ?, (SELECT min(r.code) FROM auralife.user_roles ur JOIN auralife.roles r ON r.id=ur.role_id WHERE ur.user_id=?),
              'DOCUMENT_UPDATED','CUSTOMER_DOCUMENT',?,?::jsonb,?::jsonb,'SUCCESS','{}'::jsonb
            """,actorId,actorId,documentId,jsonObject(before),jsonObject(after));
    }

    private Map<String, Object> caseDocumentMetadata(UUID documentId) {
        return jdbcTemplate.query("""
            SELECT customer_id, case_episode_id, therapy_session_id, version_group_id, version_number
            FROM auralife.case_documents WHERE id = ? AND archived_at IS NULL
            """, (rs, row) -> {
                Map<String, Object> data = new java.util.LinkedHashMap<>();
                data.put("customerId", rs.getObject("customer_id", UUID.class));
                data.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                data.put("therapySessionId", rs.getObject("therapy_session_id", UUID.class));
                data.put("versionGroupId", rs.getObject("version_group_id", UUID.class));
                data.put("versionNumber", rs.getInt("version_number"));
                return data;
            }, documentId).stream().findFirst().orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "Document was not found."));
    }

    private static java.util.Set<String> documentCategories() {
        return java.util.Set.of("IDENTITY", "CONSENT", "MEDICAL_WELLNESS", "CASE_RELATED", "SESSION_REPORT",
            "BEFORE_AFTER_PHOTO", "PRESCRIPTION_SUPPORTING", "INVOICE_RECEIPT", "FEEDBACK_RECORDING", "OTHER");
    }

    private static LocalDate parseDocumentDate(String value) {
        if (!StringUtils.hasText(value)) return null;
        try { return LocalDate.parse(value); }
        catch (DateTimeParseException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DOCUMENT_DATE", "Document date must use YYYY-MM-DD.");
        }
    }

    private static String safeDocumentFileName(String originalName) {
        String name = originalName == null ? "document" : originalName.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9._ -]", "_").trim();
        if (name.isBlank() || name.length() > 255 || !name.contains(".")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DOCUMENT_NAME", "Document filename is invalid.");
        }
        return name;
    }

    private static String validateDocumentContent(String fileName, byte[] data) {
        String extension = fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(java.util.Locale.ROOT);
        boolean valid = switch (extension) {
            case "pdf" -> startsWith(data, new byte[] { '%', 'P', 'D', 'F', '-' });
            case "jpg", "jpeg" -> data.length >= 3 && (data[0] & 0xff) == 0xff && (data[1] & 0xff) == 0xd8 && (data[2] & 0xff) == 0xff;
            case "png" -> startsWith(data, new byte[] { (byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10 });
            case "doc" -> startsWith(data, new byte[] { (byte) 0xd0, (byte) 0xcf, 0x11, (byte) 0xe0 });
            case "docx" -> startsWith(data, new byte[] { 'P', 'K', 3, 4 });
            default -> false;
        };
        if (!valid) throw new ApiException(HttpStatus.BAD_REQUEST, "DOCUMENT_TYPE_MISMATCH",
            "Upload a valid PDF, JPG, JPEG, PNG, DOC or DOCX file.");
        return switch (extension) {
            case "pdf" -> "application/pdf";
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "doc" -> "application/msword";
            default -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        };
    }

    private static boolean startsWith(byte[] data, byte[] signature) {
        if (data.length < signature.length) return false;
        for (int i = 0; i < signature.length; i++) if (data[i] != signature[i]) return false;
        return true;
    }

    private void auditDocument(UUID actorId, String action, UUID documentId, Map<String, ?> metadata) {
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs (actor_user_id, action, resource_type, resource_id, metadata)
            VALUES (?, ?, 'CUSTOMER_DOCUMENT', ?, ?::jsonb)
            """, actorId, action, documentId, jsonObject(metadata));
    }

    private static String jsonObject(Map<String, ?> values) {
        StringBuilder json = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            if (!first) json.append(',');
            first = false;
            json.append('"').append(entry.getKey().replace("\\", "\\\\").replace("\"", "\\\"")).append("\":");
            Object value = entry.getValue();
            if (value instanceof Number || value instanceof Boolean) json.append(value);
            else json.append('"').append(String.valueOf(value).replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
        }
        return json.append('}').toString();
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminSessionResponse> sessions(int page, int size) {
        PageRequest request = pageRequest(page, size);
        Long total = jdbcTemplate.queryForObject("SELECT count(*) FROM auralife.therapy_sessions", Long.class);
        List<AdminSessionResponse> content = jdbcTemplate.query("""
            SELECT s.id, s.appointment_id, s.status, s.actual_start_at, s.actual_end_at,
                   s.duration_minutes, c.full_name AS customer_name, p.slug AS program_slug
            FROM auralife.therapy_sessions s
            JOIN auralife.appointments a ON a.id = s.appointment_id
            JOIN auralife.customers c ON c.id = a.customer_id
            JOIN auralife.programs p ON p.id = a.program_id
            ORDER BY s.created_at DESC
            LIMIT ? OFFSET ?
            """, (rs, row) -> new AdminSessionResponse(
                rs.getObject("id", UUID.class), rs.getObject("appointment_id", UUID.class),
                TherapySessionStatus.valueOf(rs.getString("status")),
                offsetDateTime(rs.getObject("actual_start_at")),
                offsetDateTime(rs.getObject("actual_end_at")),
                shortValue(rs.getObject("duration_minutes")),
                rs.getString("customer_name"), rs.getString("program_slug")
            ), request.getPageSize(), request.getOffset());
        return new PageResponse<>(content, request.getPageNumber(), request.getPageSize(), total,
            (int) Math.ceil((double) total / request.getPageSize()));
    }

    @Transactional
    public AdminSessionResponse updateSessionStatus(
        UUID sessionId,
        SessionStatusUpdateRequest request,
        UUID actorId
    ) {
        AdminSessionResponse current = jdbcTemplate.query("""
            SELECT s.id, s.appointment_id, s.status, s.actual_start_at, s.actual_end_at,
                   s.duration_minutes, c.full_name AS customer_name, p.slug AS program_slug
            FROM auralife.therapy_sessions s
            JOIN auralife.appointments a ON a.id = s.appointment_id
            JOIN auralife.customers c ON c.id = a.customer_id
            JOIN auralife.programs p ON p.id = a.program_id
            WHERE s.id = ?
            FOR UPDATE OF s
            """, (rs, row) -> new AdminSessionResponse(
                rs.getObject("id", UUID.class), rs.getObject("appointment_id", UUID.class),
                TherapySessionStatus.valueOf(rs.getString("status")),
                offsetDateTime(rs.getObject("actual_start_at")),
                offsetDateTime(rs.getObject("actual_end_at")),
                shortValue(rs.getObject("duration_minutes")),
                rs.getString("customer_name"), rs.getString("program_slug")
            ), sessionId).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "Session was not found."));
        ensureSessionTransition(current.status(), request.status());
        OffsetDateTime now = OffsetDateTime.now(IndiaTime.ZONE);
        OffsetDateTime start = request.status() == TherapySessionStatus.IN_PROGRESS && current.actualStartAt() == null
            ? now : current.actualStartAt();
        OffsetDateTime end = request.status() == TherapySessionStatus.COMPLETED
            || request.status() == TherapySessionStatus.MISSED ? now : current.actualEndAt();
        jdbcTemplate.update("""
            UPDATE auralife.therapy_sessions
            SET status = ?, actual_start_at = ?, actual_end_at = ?, updated_at = now()
            WHERE id = ?
            """, request.status().name(), start, end, sessionId);
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs (
                actor_user_id, actor_role, action, resource_type, resource_id,
                previous_value, new_value, operation_result, metadata)
            SELECT ?, 'ADMIN', 'SESSION_STATUS_UPDATED', 'THERAPY_SESSION', ?,
                   jsonb_build_object('status', ?),
                   jsonb_build_object('status', ?, 'actualStartAt', ?, 'actualEndAt', ?),
                   'SUCCESS', jsonb_build_object('appointmentId', ?)
            """, actorId, sessionId, current.status().name(), request.status().name(),
            start, end, current.appointmentId());
        return new AdminSessionResponse(
            current.id(), current.appointmentId(), request.status(), start, end,
            current.durationMinutes(), current.customerName(), current.programSlug()
        );
    }

    @Transactional
    public Map<String, Object> createCustomerSession(
        UUID customerId,
        CustomerSessionCreateRequest request,
        UUID actorId
    ) {
        Map<String, Object> booking = jdbcTemplate.query("""
            SELECT a.id, a.status, a.customer_id, a.case_episode_id, a.booking_type,
                   COALESCE(a.duration_minutes,a.trial_duration_minutes,
                       p.session_duration_minutes) AS session_duration_minutes
            FROM auralife.appointments a
            LEFT JOIN auralife.case_episodes ce ON ce.id = a.case_episode_id
            LEFT JOIN auralife.programs p ON p.id = COALESCE(ce.program_id, (
                SELECT hp.program_id FROM auralife.healing_plans hp
                WHERE hp.case_episode_id = ce.id
                ORDER BY hp.updated_at DESC LIMIT 1
            ))
            WHERE a.id = ? AND a.customer_id = ? FOR UPDATE OF a
            """, (rs, row) -> {
                Map<String, Object> result = new java.util.LinkedHashMap<>();
                result.put("id", rs.getObject("id", UUID.class));
                result.put("status", rs.getString("status"));
                result.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                result.put("bookingType", rs.getString("booking_type"));
                result.put("durationMinutes", rs.getObject("session_duration_minutes", Short.class));
                return result;
            }, request.appointmentId(), customerId).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "BOOKING_NOT_FOUND",
                "The booking was not found for this customer."));

        UUID caseId = (UUID) booking.get("caseEpisodeId");
        if (caseId == null) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_CASE_REQUIRED",
                "Link the booking to a case before creating a session.");
        }
        if (!List.of("CONFIRMED", "RESCHEDULED").contains(booking.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT, "BOOKING_NOT_SCHEDULED",
                "Only a confirmed or rescheduled booking can create a session.");
        }
        Integer existing = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.therapy_sessions WHERE appointment_id = ?",
            Integer.class, request.appointmentId());
        if (existing != null && existing > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_ALREADY_EXISTS",
                "A therapy session already exists for this booking.");
        }

        boolean freeTrial = "FREE_TRIAL".equals(booking.get("bookingType"));
        Integer sessionNumber = freeTrial ? null
            : sessionLimits.nextSessionNumber(caseId, sessionLimits.caseEntitlement(caseId));
        UUID sessionId = jdbcTemplate.queryForObject("""
            INSERT INTO auralife.therapy_sessions(
                appointment_id, case_episode_id, session_number, status, duration_minutes)
            VALUES (?, ?, ?, 'SCHEDULED', ?)
            RETURNING id
            """, UUID.class, request.appointmentId(), caseId, sessionNumber,
            booking.get("durationMinutes"));
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs (
                actor_user_id, actor_role, action, resource_type, resource_id,
                new_value, operation_result, metadata)
            VALUES (?, 'ADMIN', 'SESSION_CREATED', 'THERAPY_SESSION', ?,
                    jsonb_build_object('status', 'SCHEDULED'), 'SUCCESS',
                    jsonb_build_object('appointmentId', ?, 'caseEpisodeId', ?,
                        'sessionNumber', ?, 'bookingType', ?))
            """, actorId, sessionId, request.appointmentId(), caseId, sessionNumber,
            booking.get("bookingType"));
        Map<String, Object> createdSession = new java.util.LinkedHashMap<>();
        createdSession.put("id", sessionId);
        createdSession.put("appointmentId", request.appointmentId());
        createdSession.put("caseEpisodeId", caseId);
        createdSession.put("sessionNumber", sessionNumber);
        createdSession.put("bookingType", booking.get("bookingType"));
        createdSession.put("status", "SCHEDULED");
        return createdSession;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminContactMessageResponse> contactMessages(int page, int size) {
        PageRequest request = pageRequest(page, size);
        Long total = jdbcTemplate.queryForObject("SELECT count(*) FROM auralife.contact_messages", Long.class);
        List<AdminContactMessageResponse> content = jdbcTemplate.query("""
            SELECT id, sender_name, sender_email, message, status, created_at
            FROM auralife.contact_messages
            ORDER BY created_at DESC
            LIMIT ? OFFSET ?
            """, (rs, row) -> new AdminContactMessageResponse(
                rs.getObject("id", UUID.class), rs.getString("sender_name"), rs.getString("sender_email"),
                rs.getString("message"), rs.getString("status"), rs.getTimestamp("created_at").toInstant()
            ), request.getPageSize(), request.getOffset());
        return new PageResponse<>(content, request.getPageNumber(), request.getPageSize(), total,
            (int) Math.ceil((double) total / request.getPageSize()));
    }

    @Transactional
    public AdminContactMessageResponse updateContactMessageStatus(
        UUID messageId,
        ContactMessageStatusUpdateRequest request,
        UUID actorId
    ) {
        int updated = jdbcTemplate.update("""
            UPDATE auralife.contact_messages SET status = ?, updated_at = now() WHERE id = ?
            """, request.status(), messageId);
        if (updated == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CONTACT_MESSAGE_NOT_FOUND", "Contact message was not found.");
        }
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs (actor_user_id, action, resource_type, resource_id, metadata)
            VALUES (?, 'CONTACT_MESSAGE_STATUS_UPDATED', 'CONTACT_MESSAGE', ?, jsonb_build_object('status', ?))
            """, actorId, messageId, request.status());
        return jdbcTemplate.queryForObject("""
            SELECT id, sender_name, sender_email, message, status, created_at
            FROM auralife.contact_messages WHERE id = ?
            """, (rs, row) -> new AdminContactMessageResponse(
                rs.getObject("id", UUID.class), rs.getString("sender_name"), rs.getString("sender_email"),
                rs.getString("message"), rs.getString("status"), rs.getTimestamp("created_at").toInstant()
            ), messageId);
    }

    private PageRequest pageRequest(int page, int size) {
        if (page < 0 || size < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Page must be non-negative and size must be positive.");
        }
        return PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE));
    }

    private OffsetDateTime offsetDateTime(Object value) {
        if (value == null) return null;
        if (value instanceof OffsetDateTime dateTime) return IndiaTime.normalize(dateTime);
        if (value instanceof Timestamp timestamp) return IndiaTime.atOffset(timestamp.toInstant());
        throw new IllegalStateException("Unsupported database timestamp value.");
    }

    static Short shortValue(Object value) {
        if (value == null) return null;
        if (value instanceof Number number) return number.shortValue();
        throw new IllegalStateException("Unsupported database duration value.");
    }

    private static List<String> stringArray(Array value) throws SQLException {
        if (value == null) return List.of();
        Object[] values = (Object[]) value.getArray();
        return Arrays.stream(values)
            .filter(java.util.Objects::nonNull)
            .map(String::valueOf)
            .toList();
    }

    private void ensureSessionTransition(TherapySessionStatus current, TherapySessionStatus requested) {
        if (!sessionTransitionAllowed(current, requested)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_SESSION_TRANSITION",
                "The session cannot transition from " + current + " to " + requested + ".");
        }
    }

    static boolean sessionTransitionAllowed(TherapySessionStatus current, TherapySessionStatus requested) {
        return switch (current) {
            case SCHEDULED -> requested == TherapySessionStatus.IN_PROGRESS
                || requested == TherapySessionStatus.RESCHEDULED
                || requested == TherapySessionStatus.CANCELLED || requested == TherapySessionStatus.MISSED;
            case RESCHEDULED -> requested == TherapySessionStatus.SCHEDULED
                || requested == TherapySessionStatus.IN_PROGRESS
                || requested == TherapySessionStatus.CANCELLED || requested == TherapySessionStatus.MISSED;
            case IN_PROGRESS -> requested == TherapySessionStatus.COMPLETED || requested == TherapySessionStatus.MISSED;
            case COMPLETED, MISSED, CANCELLED -> false;
        };
    }
}
