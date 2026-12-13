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
import com.auralife.api.dto.CaseProgressNoteRequest;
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
import java.sql.Timestamp;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.math.BigDecimal;
import java.time.LocalDate;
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

    public AdminWorkspaceService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public AdminDashboardResponse dashboard() {
        return jdbcTemplate.queryForObject("""
            SELECT
              (SELECT count(*) FROM auralife.customers) AS customers,
              (SELECT count(*) FROM auralife.appointments WHERE status = 'PENDING') AS pending_appointments,
              (SELECT count(*) FROM auralife.appointments WHERE status IN ('CONFIRMED', 'RESCHEDULED')) AS confirmed_appointments,
              (SELECT count(*) FROM auralife.therapy_sessions WHERE status = 'COMPLETED') AS completed_sessions,
              (SELECT count(*) FROM auralife.contact_messages WHERE status <> 'CLOSED') AS open_contact_messages
            """, (rs, row) -> new AdminDashboardResponse(
                rs.getLong("customers"), rs.getLong("pending_appointments"),
                rs.getLong("confirmed_appointments"), rs.getLong("completed_sessions"),
                rs.getLong("open_contact_messages")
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
    public void blockHoliday(LocalDate date, String reason) {
        jdbcTemplate.update("""
            INSERT INTO auralife.holiday_dates (holiday_date, reason)
            VALUES (?, ?)
            ON CONFLICT (holiday_date) DO UPDATE SET reason = excluded.reason
            """, date, reason);
    }

    @Transactional
    public void unblockHoliday(LocalDate date) {
        jdbcTemplate.update("DELETE FROM auralife.holiday_dates WHERE holiday_date = ?", date);
    }

    @Transactional
    public Map<String, Object> startNewCaseEpisode(
        UUID customerId,
        UUID healerId,
        String primaryAilment,
        String complexityTag
    ) {
        Integer customerCount = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM auralife.customers WHERE id = ?", Integer.class, customerId);
        if (customerCount == null || customerCount == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CUSTOMER_NOT_FOUND", "Customer was not found.");
        }
        if (healerId != null) {
            Integer healerCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM auralife.healers WHERE id = ? AND active = true",
                Integer.class,
                healerId
            );
            if (healerCount == null || healerCount == 0) {
                throw new ApiException(HttpStatus.NOT_FOUND, "ACTIVE_HEALER_NOT_FOUND",
                    "Active healer was not found.");
            }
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
            jdbcTemplate.update("""
                INSERT INTO auralife.case_assignment_history
                  (case_episode_id, healer_id, reason)
                VALUES (?, ?, 'Initial case assignment')
                """, episodeId, healerId);
        }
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
              description, primary_wellness_concern, primary_ailment, customer_goals,
              background_information, preferred_session_format, preferred_language,
              special_instructions, additional_notes, priority, status, start_date,
              healer_id, created_by
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            RETURNING id
            """, UUID.class, request.customerId(), caseRef, request.title().trim(),
            request.wellnessCategoryId(), request.wellnessSubcategoryId(), request.programId(),
            request.description(), request.primaryWellnessConcern(), request.primaryWellnessConcern(),
            request.customerGoals(), request.backgroundInformation(),
            StringUtils.hasText(request.preferredSessionFormat()) ? request.preferredSessionFormat() : "DISTANCE",
            StringUtils.hasText(request.preferredLanguage()) ? request.preferredLanguage() : "English",
            request.specialInstructions(), request.additionalNotes(), priority, status,
            request.startDate() == null ? java.time.LocalDate.now(IndiaTime.ZONE) : request.startDate(),
            request.healerId(), actorId);

        jdbcTemplate.update("""
            INSERT INTO auralife.case_status_history(case_episode_id, from_status, to_status, changed_by, reason)
            VALUES (?, NULL, ?, ?, 'Initial case creation')
            """, caseId, status, actorId);
        jdbcTemplate.update("""
            INSERT INTO auralife.case_timeline(case_episode_id, event_type, title, description, actor_user_id)
            VALUES (?, 'CASE_CREATED', 'Case created', ?, ?)
            """, caseId, "Case " + caseRef + " was created.", actorId);
        if (request.healerId() != null) {
            jdbcTemplate.update("""
                INSERT INTO auralife.case_assignment_history(case_episode_id, healer_id, assigned_by, reason)
                VALUES (?, ?, ?, 'Initial case assignment')
                """, caseId, request.healerId(), actorId);
            jdbcTemplate.update("""
                INSERT INTO auralife.case_timeline(case_episode_id, event_type, title, actor_user_id)
                VALUES (?, 'HEALER_ASSIGNED', 'Healer assigned', ?)
                """, caseId, actorId);
        }
        return caseDetail(caseId, actorId);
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
            INSERT INTO auralife.case_timeline(case_episode_id, event_type, title, description, actor_user_id)
            VALUES (?, 'CASE_UPDATED', 'Case details updated', 'Restricted case details were modified.', ?)
            """, caseId, actorId);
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
            SELECT id, display_name
            FROM auralife.healers
            WHERE active = true
            ORDER BY display_name
            """, (rs, row) -> new AdminHealerResponse(
            rs.getObject("id", UUID.class), rs.getString("display_name"), IndiaTime.ZONE_ID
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
            SELECT ce.id, ce.case_ref, ce.status, ce.primary_ailment, ce.complexity_tag,
                   ce.start_date, ce.completion_date, ce.created_at, ce.updated_at,
                   h.display_name AS healer_name
            FROM auralife.case_episodes ce
            LEFT JOIN auralife.healers h ON h.id = ce.healer_id
            WHERE ce.customer_id = ?
            ORDER BY ce.start_date DESC, ce.created_at DESC
            """, (rs, row) -> caseSummary(rs), customerId);

        List<Map<String, Object>> bookings = jdbcTemplate.query("""
            SELECT a.id, a.booking_reference, a.status, a.requested_start_at, a.scheduled_start_at,
                   a.scheduled_end_at, a.case_episode_id, p.slug AS program_slug
            FROM auralife.appointments a
            LEFT JOIN auralife.programs p ON p.id = a.program_id
            WHERE a.customer_id = ?
            ORDER BY COALESCE(a.scheduled_start_at, a.requested_start_at) DESC
            """, (rs, row) -> {
                Map<String, Object> map = new java.util.LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("bookingReference", rs.getString("booking_reference"));
                map.put("status", rs.getString("status"));
                map.put("requestedStartAt", rs.getObject("requested_start_at", OffsetDateTime.class));
                map.put("scheduledStartAt", rs.getObject("scheduled_start_at", OffsetDateTime.class));
                map.put("scheduledEndAt", rs.getObject("scheduled_end_at", OffsetDateTime.class));
                map.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                map.put("programSlug", rs.getString("program_slug"));
                return map;
            }, customerId);

        List<Map<String, Object>> sessions = jdbcTemplate.query("""
            SELECT ts.id, ts.status, ts.actual_start_at, ts.actual_end_at, ts.duration_minutes,
                   a.id AS appointment_id, a.booking_reference, a.case_episode_id
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id = ts.appointment_id
            WHERE a.customer_id = ?
            ORDER BY COALESCE(ts.actual_start_at, a.scheduled_start_at, a.requested_start_at) DESC
            """, (rs, row) -> {
                Map<String, Object> map = new java.util.LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("appointmentId", rs.getObject("appointment_id", UUID.class));
                map.put("bookingReference", rs.getString("booking_reference"));
                map.put("status", rs.getString("status"));
                map.put("actualStartAt", rs.getObject("actual_start_at", OffsetDateTime.class));
                map.put("actualEndAt", rs.getObject("actual_end_at", OffsetDateTime.class));
                map.put("durationMinutes", rs.getObject("duration_minutes", Short.class));
                map.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                return map;
            }, customerId);

        List<Map<String, Object>> healers = jdbcTemplate.query("""
            SELECT cah.id, cah.case_episode_id, h.id AS healer_id, h.display_name,
                   cah.assigned_at, cah.unassigned_at, cah.reason
            FROM auralife.case_assignment_history cah
            JOIN auralife.healers h ON h.id = cah.healer_id
            JOIN auralife.case_episodes ce ON ce.id = cah.case_episode_id
            WHERE ce.customer_id = ?
            ORDER BY cah.assigned_at DESC
            """, (rs, row) -> {
                Map<String, Object> map = new java.util.LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                map.put("healerId", rs.getObject("healer_id", UUID.class));
                map.put("healerName", rs.getString("display_name"));
                map.put("assignedAt", rs.getObject("assigned_at", OffsetDateTime.class));
                map.put("unassignedAt", rs.getObject("unassigned_at", OffsetDateTime.class));
                map.put("reason", rs.getString("reason"));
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
            SELECT id, case_episode_id, file_name, content_type, file_size, created_at
            FROM auralife.case_documents
            WHERE customer_id = ?
            ORDER BY created_at DESC
            """, (rs, row) -> {
                Map<String, Object> map = new java.util.LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                map.put("fileName", rs.getString("file_name"));
                map.put("contentType", rs.getString("content_type"));
                map.put("fileSize", rs.getLong("file_size"));
                map.put("createdAt", rs.getTimestamp("created_at").toInstant());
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
        return map;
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
            SET status = ?, completion_date = CASE WHEN ? IN ('COMPLETED','CANCELLED','ARCHIVED') THEN COALESCE(completion_date, current_date) ELSE NULL END,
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
            INSERT INTO auralife.case_timeline(case_episode_id, event_type, title, description)
            VALUES (?, 'STATUS_CHANGED', 'Case status changed', ?)
            """, caseId, oldStatus + " to " + request.status());
        return caseById(caseId);
    }

    @Transactional
    public Map<String, Object> updateCaseStatus(UUID caseId, String status, String reason, UUID actorId) {
        String oldStatus = jdbcTemplate.queryForObject(
            "SELECT status FROM auralife.case_episodes WHERE id = ?", String.class, caseId);
        int updated = jdbcTemplate.update("""
            UPDATE auralife.case_episodes
            SET status = ?, completion_date = CASE WHEN ? IN ('COMPLETED','CANCELLED','ARCHIVED') THEN COALESCE(completion_date, current_date) ELSE NULL END,
                updated_at = now()
            WHERE id = ?
            """, status, status, caseId);
        if (updated == 0) throw new ApiException(HttpStatus.NOT_FOUND, "CASE_NOT_FOUND", "Case was not found.");
        jdbcTemplate.update("""
            INSERT INTO auralife.case_status_history(case_episode_id, from_status, to_status, changed_by, reason)
            VALUES (?, ?, ?, ?, ?)
            """, caseId, oldStatus, status, actorId, reason);
        jdbcTemplate.update("""
            INSERT INTO auralife.case_timeline(case_episode_id, event_type, title, description, actor_user_id)
            VALUES (?, 'STATUS_CHANGED', 'Case status changed',
                    ?, ?)
            """, caseId, oldStatus + " to " + status, actorId);
        return caseDetail(caseId, actorId);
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
                    item.put("customerGoals", rs.getString("customer_goals"));
                    item.put("backgroundInformation", rs.getString("background_information"));
                    item.put("preferredSessionFormat", rs.getString("preferred_session_format"));
                    item.put("preferredLanguage", rs.getString("preferred_language"));
                    item.put("specialInstructions", rs.getString("special_instructions"));
                    item.put("additionalNotes", rs.getString("additional_notes"));
                    item.put("healerId", rs.getObject("healer_id", UUID.class));
                    item.put("healerName", rs.getString("healer_name"));
                    item.put("createdBy", rs.getObject("created_by", UUID.class));
                    item.put("createdAt", rs.getTimestamp("created_at").toInstant());
                    item.put("updatedAt", rs.getTimestamp("updated_at").toInstant());
                    return item;
                }, caseId);
            if (!core.isEmpty()) detail.putAll(core.get(0));
            detail.put("timeline", jdbcTemplate.query("""
                SELECT id, event_type, title, COALESCE(description,''), event_at, actor_user_id, metadata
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
                       cah.assigned_by, cah.reason
                FROM auralife.case_assignment_history cah
                JOIN auralife.healers h ON h.id = cah.healer_id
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
                    item.put("reason", rs.getString("reason"));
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
                WHERE case_episode_id = ?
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

    @Transactional
    public Map<String, Object> assignCaseHealers(UUID caseId, CaseAssignmentRequest request, UUID actorId) {
        if (jdbcTemplate.queryForObject("SELECT count(*) FROM auralife.case_episodes WHERE id = ?", Integer.class, caseId) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CASE_NOT_FOUND", "Case was not found.");
        }
        jdbcTemplate.update("""
            UPDATE auralife.case_assignment_history
            SET unassigned_at = COALESCE(unassigned_at, now())
            WHERE case_episode_id = ? AND unassigned_at IS NULL
            """, caseId);
        for (UUID healerId : request.healerIds()) {
            Integer active = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM auralife.healers WHERE id = ? AND active = true",
                Integer.class, healerId);
            if (active == null || active == 0) {
                throw new ApiException(HttpStatus.NOT_FOUND, "ACTIVE_HEALER_NOT_FOUND", "An active healer was not found.");
            }
            jdbcTemplate.update("""
                INSERT INTO auralife.case_assignment_history(
                  case_episode_id, healer_id, assigned_by, reason)
                VALUES (?, ?, ?, ?)
                """, caseId, healerId, actorId,
                StringUtils.hasText(request.reason()) ? request.reason().trim() : "Healer assignment updated");
        }
        jdbcTemplate.update("""
            UPDATE auralife.case_episodes SET healer_id = ?, updated_at = now() WHERE id = ?
            """, request.healerIds().get(0), caseId);
        jdbcTemplate.update("""
            INSERT INTO auralife.case_timeline(case_episode_id, event_type, title, description, actor_user_id)
            VALUES (?, 'HEALER_ASSIGNED', 'Healer assignment updated',
                    'The case healer assignment was changed.', ?)
            """, caseId, actorId);
        return caseDetail(caseId, actorId);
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
              case_episode_id, event_type, title, description, actor_user_id)
            VALUES (?, 'PROGRESS_UPDATE', 'Progress update', ?, ?)
            """, caseId, request.sessionObservation() ? "Session observation recorded." : "Case progress update recorded.", actorId);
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
            SELECT ce.id, ce.case_ref, ce.status, ce.primary_ailment, ce.complexity_tag,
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
    public UUID uploadCaseDocument(UUID customerId, UUID caseId, UUID authorId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_DOCUMENT", "A document or photo is required.");
        }
        if (file.getSize() > 10 * 1024 * 1024) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DOCUMENT_TOO_LARGE", "Maximum file size is 10 MB.");
        }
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
            String contentType = StringUtils.hasText(file.getContentType()) ? file.getContentType() : "application/octet-stream";
            String fileName = file.getOriginalFilename() == null ? "document" : file.getOriginalFilename();
            if (fileName.length() > 255) fileName = fileName.substring(0, 255);
            return jdbcTemplate.queryForObject("""
                INSERT INTO auralife.case_documents
                  (customer_id, case_episode_id, uploaded_by, file_name, content_type, file_size, file_data)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """, UUID.class, customerId, caseId, authorId, fileName, contentType,
                file.getSize(), file.getBytes());
        } catch (java.io.IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DOCUMENT_READ_FAILED", "Could not read the uploaded file.");
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> caseDocument(UUID documentId) {
        List<Map<String, Object>> rows = jdbcTemplate.query("""
            SELECT id, file_name, content_type, file_data
            FROM auralife.case_documents WHERE id = ?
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
        return rows.get(0);
    }

    @Transactional
    public void deleteCaseDocument(UUID documentId) {
        if (jdbcTemplate.update("DELETE FROM auralife.case_documents WHERE id = ?", documentId) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "Document was not found.");
        }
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
            INSERT INTO auralife.audit_logs (actor_user_id, action, resource_type, resource_id, metadata)
            VALUES (?, 'SESSION_STATUS_UPDATED', 'THERAPY_SESSION', ?, jsonb_build_object('status', ?))
            """, actorId, sessionId, request.status().name());
        return new AdminSessionResponse(
            current.id(), current.appointmentId(), request.status(), start, end,
            current.durationMinutes(), current.customerName(), current.programSlug()
        );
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

    private void ensureSessionTransition(TherapySessionStatus current, TherapySessionStatus requested) {
        boolean allowed = switch (current) {
            case SCHEDULED -> requested == TherapySessionStatus.IN_PROGRESS
                || requested == TherapySessionStatus.CANCELLED || requested == TherapySessionStatus.MISSED;
            case IN_PROGRESS -> requested == TherapySessionStatus.COMPLETED || requested == TherapySessionStatus.MISSED;
            case COMPLETED, MISSED, CANCELLED -> false;
        };
        if (!allowed) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_SESSION_TRANSITION",
                "The session cannot transition from " + current + " to " + requested + ".");
        }
    }
}
