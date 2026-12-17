package com.auralife.api.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.auralife.api.exception.ApiException;
import com.auralife.api.time.IndiaTime;

@Service
public class HealerPayoutService {
    private final JdbcTemplate jdbc;
    private final RecordLifecycleService lifecycle;
    public HealerPayoutService(JdbcTemplate jdbc, RecordLifecycleService lifecycle) {
        this.jdbc = jdbc;
        this.lifecycle = lifecycle;
    }

    public Map<String, Object> dashboard(LocalDate from, LocalDate to) {
        return dashboard(from, to, null, null, null);
    }

    public Map<String, Object> dashboard(
        LocalDate from, LocalDate to, UUID healerId, String sessionType, String sessionStatus
    ) {
        LocalDate today = LocalDate.now(IndiaTime.ZONE);
        LocalDate start = from == null ? today.withDayOfMonth(1) : from;
        LocalDate end = to == null ? today : to;
        if (end.isBefore(start)) {
            throw bad("PAYOUT_PERIOD_INVALID", "The dashboard end date must be on or after the start date.");
        }
        String normalizedStatus = sessionStatus == null || sessionStatus.isBlank()
            ? null : sessionStatus.trim().toUpperCase();
        if (normalizedStatus != null && !List.of(
            "SCHEDULED", "IN_PROGRESS", "COMPLETED", "MISSED", "CANCELLED", "RESCHEDULED"
        ).contains(normalizedStatus)) {
            throw bad("SESSION_STATUS_INVALID", "Select a valid session status.");
        }
        if (sessionType != null && !sessionType.isBlank()
                && !List.of("DISTANCE", "IN_PERSON", "ONLINE").contains(sessionType.trim().toUpperCase())) {
            throw bad("SESSION_TYPE_INVALID", "Select a valid session type.");
        }
        Map<String, Object> totals = jdbc.queryForMap("""
            SELECT (SELECT count(*) FROM auralife.healers) AS total_healers,
              (SELECT count(*) FROM auralife.healers WHERE active) AS active_healers,
              (SELECT count(*) FROM auralife.therapy_sessions ts JOIN auralife.appointments a ON a.id=ts.appointment_id
                WHERE a.healer_id IS NOT NULL AND (CAST(? AS uuid) IS NULL OR a.healer_id=?)
                  AND (CAST(? AS varchar) IS NULL OR a.session_type=?) AND
                  (CAST(? AS varchar) IS NULL OR ts.status=? OR (?='RESCHEDULED' AND a.status='RESCHEDULED')
                    OR (?='CANCELLED' AND a.status='CANCELLED')) AND
                  (coalesce(ts.actual_end_at,a.scheduled_start_at,a.requested_start_at) AT TIME ZONE 'Asia/Kolkata')::date BETWEEN ? AND ?) AS assigned_sessions,
              (SELECT count(*) FROM auralife.therapy_sessions ts JOIN auralife.appointments a ON a.id=ts.appointment_id
                WHERE ts.status='COMPLETED' AND (CAST(? AS uuid) IS NULL OR a.healer_id=?)
                  AND (CAST(? AS varchar) IS NULL OR a.session_type=?) AND
                  (CAST(? AS varchar) IS NULL OR ts.status=? OR (?='RESCHEDULED' AND a.status='RESCHEDULED')
                    OR (?='CANCELLED' AND a.status='CANCELLED')) AND
                  (coalesce(ts.actual_end_at,a.scheduled_start_at,a.requested_start_at) AT TIME ZONE 'Asia/Kolkata')::date BETWEEN ? AND ?) AS completed_sessions,
              (SELECT count(*) FROM auralife.therapy_sessions ts JOIN auralife.appointments a ON a.id=ts.appointment_id
                WHERE ts.status='SCHEDULED' AND (CAST(? AS uuid) IS NULL OR a.healer_id=?)
                  AND (CAST(? AS varchar) IS NULL OR a.session_type=?) AND
                  (CAST(? AS varchar) IS NULL OR ts.status=? OR (?='RESCHEDULED' AND a.status='RESCHEDULED')
                    OR (?='CANCELLED' AND a.status='CANCELLED')) AND
                  (coalesce(a.scheduled_start_at,a.requested_start_at) AT TIME ZONE 'Asia/Kolkata')::date BETWEEN ? AND ?) AS pending_sessions,
              (SELECT count(*) FROM auralife.therapy_sessions ts JOIN auralife.appointments a ON a.id=ts.appointment_id
                WHERE ts.status='MISSED' AND (CAST(? AS uuid) IS NULL OR a.healer_id=?)
                  AND (CAST(? AS varchar) IS NULL OR a.session_type=?) AND
                  (CAST(? AS varchar) IS NULL OR ts.status=? OR (?='RESCHEDULED' AND a.status='RESCHEDULED')
                    OR (?='CANCELLED' AND a.status='CANCELLED')) AND
                  (coalesce(a.scheduled_start_at,a.requested_start_at) AT TIME ZONE 'Asia/Kolkata')::date BETWEEN ? AND ?) AS missed_sessions,
              (SELECT count(*) FROM auralife.therapy_sessions ts JOIN auralife.appointments a ON a.id=ts.appointment_id
                WHERE (ts.status='CANCELLED' OR a.status='CANCELLED') AND (CAST(? AS uuid) IS NULL OR a.healer_id=?)
                  AND (CAST(? AS varchar) IS NULL OR a.session_type=?) AND
                  (CAST(? AS varchar) IS NULL OR ts.status=? OR (?='RESCHEDULED' AND a.status='RESCHEDULED')
                    OR (?='CANCELLED' AND a.status='CANCELLED')) AND
                  (coalesce(a.scheduled_start_at,a.requested_start_at) AT TIME ZONE 'Asia/Kolkata')::date BETWEEN ? AND ?) AS cancelled_sessions,
              (SELECT count(*) FROM auralife.therapy_sessions ts JOIN auralife.appointments a ON a.id=ts.appointment_id
                WHERE a.status='RESCHEDULED' AND (CAST(? AS uuid) IS NULL OR a.healer_id=?)
                  AND (CAST(? AS varchar) IS NULL OR a.session_type=?) AND
                  (CAST(? AS varchar) IS NULL OR ts.status=? OR (?='RESCHEDULED' AND a.status='RESCHEDULED')
                    OR (?='CANCELLED' AND a.status='CANCELLED')) AND
                  (coalesce(a.scheduled_start_at,a.requested_start_at) AT TIME ZONE 'Asia/Kolkata')::date BETWEEN ? AND ?) AS rescheduled_sessions,
              coalesce((SELECT sum(net_amount) FROM auralife.healer_payouts
                WHERE status IN ('DRAFT','PENDING_APPROVAL','APPROVED','PROCESSING','ON_HOLD')
                  AND (CAST(? AS uuid) IS NULL OR healer_id=?) AND period_end >= ? AND period_start <= ?),0) AS pending_payout,
              coalesce((SELECT sum(net_amount) FROM auralife.healer_payouts
                WHERE status='PAID' AND (CAST(? AS uuid) IS NULL OR healer_id=?)
                  AND payment_date BETWEEN ? AND ?),0) AS paid_amount,
              coalesce((SELECT sum(net_amount) FROM auralife.healer_payouts
                WHERE status IN ('APPROVED','PROCESSING') AND (CAST(? AS uuid) IS NULL OR healer_id=?)
                  AND period_end >= ? AND period_start <= ?),0) AS upcoming_payout
            """,
            healerId, healerId, sessionType, sessionType, normalizedStatus, normalizedStatus, normalizedStatus, normalizedStatus, start, end,
            healerId, healerId, sessionType, sessionType, normalizedStatus, normalizedStatus, normalizedStatus, normalizedStatus, start, end,
            healerId, healerId, sessionType, sessionType, normalizedStatus, normalizedStatus, normalizedStatus, normalizedStatus, start, end,
            healerId, healerId, sessionType, sessionType, normalizedStatus, normalizedStatus, normalizedStatus, normalizedStatus, start, end,
            healerId, healerId, sessionType, sessionType, normalizedStatus, normalizedStatus, normalizedStatus, normalizedStatus, start, end,
            healerId, healerId, sessionType, sessionType, normalizedStatus, normalizedStatus, normalizedStatus, normalizedStatus, start, end,
            healerId, healerId, sessionType, sessionType, normalizedStatus, normalizedStatus, normalizedStatus, normalizedStatus, start, end,
            healerId, healerId, start, end, healerId, healerId, start, end,
            healerId, healerId, start, end);
        return totals;
    }

    public Map<String, Object> performance(
        UUID healerId, LocalDate from, LocalDate to
    ) {
        LocalDate today = LocalDate.now(IndiaTime.ZONE);
        LocalDate end = to == null ? today : to;
        LocalDate start = from == null ? end.minusMonths(12).withDayOfMonth(1) : from;
        if (end.isBefore(start)) {
            throw bad("PERFORMANCE_PERIOD_INVALID", "The performance end date must be on or after the start date.");
        }
        Map<String, Object> profile = jdbc.query("""
            SELECT h.id AS healer_id, h.healer_code, h.display_name,
              count(ts.id) AS assigned_sessions,
              count(ts.id) FILTER (WHERE ts.status='COMPLETED') AS completed_sessions,
              count(ts.id) FILTER (WHERE ts.status='SCHEDULED') AS pending_sessions,
              count(ts.id) FILTER (WHERE ts.status='MISSED') AS missed_sessions,
              count(ts.id) FILTER (WHERE a.status='RESCHEDULED') AS rescheduled_sessions,
              count(ts.id) FILTER (WHERE ts.status='CANCELLED' OR a.status='CANCELLED') AS cancelled_sessions,
              count(ts.id) FILTER (WHERE ts.status='COMPLETED' AND a.scheduled_end_at IS NOT NULL
                AND ts.actual_end_at IS NOT NULL AND ts.actual_end_at <= a.scheduled_end_at) AS on_time_completed,
              count(ts.id) FILTER (WHERE ts.status='COMPLETED' AND a.scheduled_end_at IS NOT NULL
                AND ts.actual_end_at IS NOT NULL) AS on_time_eligible,
              count(ts.id) FILTER (WHERE ts.status='COMPLETED' AND sr.submitted_at IS NOT NULL) AS documented_completed,
              count(ts.id) FILTER (WHERE ts.status='COMPLETED' AND sr.submitted_at IS NULL) AS pending_documentation,
              count(ts.id) FILTER (WHERE ts.status='COMPLETED') AS documentation_eligible
            FROM auralife.healers h
            LEFT JOIN auralife.appointments a ON a.healer_id=h.id
              AND (coalesce(a.scheduled_start_at,a.requested_start_at) AT TIME ZONE 'Asia/Kolkata')::date BETWEEN ? AND ?
            LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
            LEFT JOIN auralife.session_reports sr ON sr.therapy_session_id=ts.id
            WHERE h.id=?
            GROUP BY h.id, h.healer_code, h.display_name
            """, rs -> {
                if (!rs.next()) return null;
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("healerId", rs.getObject("healer_id", UUID.class));
                row.put("healerCode", rs.getString("healer_code"));
                row.put("healerName", rs.getString("display_name"));
                row.put("assignedSessions", rs.getLong("assigned_sessions"));
                row.put("completedSessions", rs.getLong("completed_sessions"));
                row.put("pendingSessions", rs.getLong("pending_sessions"));
                row.put("missedSessions", rs.getLong("missed_sessions"));
                row.put("rescheduledSessions", rs.getLong("rescheduled_sessions"));
                row.put("cancelledSessions", rs.getLong("cancelled_sessions"));
                row.put("onTimeCompleted", rs.getLong("on_time_completed"));
                row.put("onTimeEligible", rs.getLong("on_time_eligible"));
                row.put("documentedCompleted", rs.getLong("documented_completed"));
                row.put("pendingDocumentation", rs.getLong("pending_documentation"));
                row.put("documentationEligible", rs.getLong("documentation_eligible"));
                row.put("periodStart", start);
                row.put("periodEnd", end);
                return row;
            }, start, end, healerId);
        if (profile == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "HEALER_NOT_FOUND", "Healer not found.");
        }
        long assigned = ((Number) profile.get("assignedSessions")).longValue();
        long completed = ((Number) profile.get("completedSessions")).longValue();
        long onTimeEligible = ((Number) profile.get("onTimeEligible")).longValue();
        long documentationEligible = ((Number) profile.get("documentationEligible")).longValue();
        profile.put("completionRate", percent(completed, assigned));
        profile.put("onTimeCompletionRate", percent(
            ((Number) profile.get("onTimeCompleted")).longValue(), onTimeEligible));
        profile.put("reportSubmissionRate", percent(
            ((Number) profile.get("documentedCompleted")).longValue(), documentationEligible));
        profile.put("activeCustomers", jdbc.queryForObject("""
            SELECT count(DISTINCT ce.customer_id)
            FROM auralife.case_assignment_history cah
            JOIN auralife.case_episodes ce ON ce.id=cah.case_episode_id
            WHERE cah.healer_id=? AND cah.status='ACTIVE' AND cah.unassigned_at IS NULL
              AND ce.status IN ('ACTIVE','ON_HOLD','REOPENED')
            """, Long.class, healerId));
        profile.put("activeCases", jdbc.queryForObject("""
            SELECT count(DISTINCT ce.id)
            FROM auralife.case_assignment_history cah
            JOIN auralife.case_episodes ce ON ce.id=cah.case_episode_id
            WHERE cah.healer_id=? AND cah.status='ACTIVE' AND cah.unassigned_at IS NULL
              AND ce.status IN ('ACTIVE','ON_HOLD','REOPENED')
            """, Long.class, healerId));
        Map<String, Object> feedback = jdbc.queryForMap("""
            SELECT
              (SELECT count(*) FROM auralife.customer_portal_feedback cpf
                JOIN auralife.therapy_sessions ts ON ts.id=cpf.therapy_session_id
                JOIN auralife.appointments a ON a.id=ts.appointment_id
                WHERE a.healer_id=? AND cpf.submitted_at::date BETWEEN ? AND ?) +
              (SELECT count(*) FROM auralife.voice_feedback vf
                WHERE vf.healer_id=? AND vf.submitted_at::date BETWEEN ? AND ?) AS feedback_count
            """, healerId, start, end, healerId, start, end);
        profile.put("feedbackCount", feedback.get("feedback_count"));
        profile.put("averageFeedbackRating", null);
        profile.put("dailyActivity", activity(healerId, start.isAfter(end.minusDays(29)) ? start : end.minusDays(29), end, "day"));
        profile.put("weeklyPerformance", activity(healerId, start.isAfter(end.minusWeeks(11)) ? start : end.minusWeeks(11), end, "week"));
        profile.put("monthlyPerformance", activity(healerId, start, end, "month"));
        profile.put("historicalPerformance", activity(healerId, LocalDate.of(2000, 1, 1), end, "month"));
        return profile;
    }

    public Map<String, Object> ownPerformance(UUID userId, LocalDate from, LocalDate to) {
        UUID healerId = jdbc.query("""
            SELECT id FROM auralife.healers WHERE user_id=?
            """, rs -> rs.next() ? rs.getObject(1, UUID.class) : null, userId);
        if (healerId == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "HEALER_PROFILE_REQUIRED",
                "A healer profile is required.");
        }
        return performance(healerId, from, to);
    }

    public List<Map<String, Object>> rates(UUID healerId) {
        return jdbc.queryForList("""
            SELECT r.*, h.display_name AS healer_name FROM auralife.healer_compensation_rates r
            JOIN auralife.healers h ON h.id=r.healer_id
            WHERE (CAST(? AS uuid) IS NULL OR r.healer_id=?) ORDER BY r.effective_from DESC, h.display_name
            """, healerId, healerId);
    }

    private List<Map<String, Object>> activity(
        UUID healerId, LocalDate from, LocalDate to, String granularity
    ) {
        if (!List.of("day", "week", "month").contains(granularity)) {
            throw new IllegalArgumentException("Unsupported performance interval.");
        }
        return jdbc.queryForList("""
            SELECT date_trunc(?, coalesce(ts.actual_end_at,a.scheduled_start_at,a.requested_start_at)
                AT TIME ZONE 'Asia/Kolkata')::date AS period_start,
              count(ts.id) AS assigned_sessions,
              count(ts.id) FILTER (WHERE ts.status='COMPLETED') AS completed_sessions,
              count(ts.id) FILTER (WHERE ts.status='MISSED') AS missed_sessions
            FROM auralife.appointments a
            LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
            WHERE a.healer_id=?
              AND (coalesce(ts.actual_end_at,a.scheduled_start_at,a.requested_start_at)
                AT TIME ZONE 'Asia/Kolkata')::date BETWEEN ? AND ?
            GROUP BY 1 ORDER BY 1
            """, granularity, healerId, from, to);
    }

    private BigDecimal percent(long numerator, long denominator) {
        if (denominator == 0) return null;
        return BigDecimal.valueOf(numerator)
            .multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(denominator), 2, java.math.RoundingMode.HALF_UP);
    }

    @Transactional
    public Map<String, Object> createRate(Map<String, Object> body, UUID actorId) {
        UUID healerId = uuid(body, "healerId");
        String model = text(body, "compensationModel");
        model = model == null ? null : model.toUpperCase();
        String type = text(body, "sessionType");
        type = type == null ? null : type.toUpperCase();
        BigDecimal amount;
        try {
            amount = new BigDecimal(String.valueOf(body.get("rateAmount")))
                .setScale(2, java.math.RoundingMode.UNNECESSARY);
            if (amount.precision() > 12) throw new ArithmeticException("rate exceeds precision");
        }
        catch (RuntimeException ex) { throw bad("RATE_INVALID", "Enter a valid compensation rate."); }
        LocalDate from = date(body, "effectiveFrom", true);
        String toText = text(body, "effectiveTo");
        LocalDate to = StringUtils.hasText(toText) ? date(body, "effectiveTo", false) : null;
        if (amount.signum() < 0 || model == null
                || !List.of("FIXED", "DISTANCE", "IN_PERSON", "PACKAGE", "CUSTOM").contains(model)
                || (type != null && !List.of("DISTANCE", "IN_PERSON", "ONLINE").contains(type))) {
            throw bad("RATE_INVALID", "The compensation model, session type or rate is invalid.");
        }
        if (("DISTANCE".equals(model) && !"DISTANCE".equals(type))
                || ("IN_PERSON".equals(model) && !"IN_PERSON".equals(type))) {
            throw bad("RATE_INVALID", "Distance and in-person models must match their session type.");
        }
        if (to != null && to.isBefore(from)) throw bad("RATE_DATES_INVALID", "The effective end date must not precede the start date.");
        UUID configuredHealer = jdbc.query("""
            SELECT id FROM auralife.healers WHERE id=? FOR UPDATE
            """, rs -> rs.next() ? rs.getObject(1, UUID.class) : null, healerId);
        if (configuredHealer == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "HEALER_NOT_FOUND", "Healer not found.");
        }
        Integer overlappingRates = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.healer_compensation_rates
            WHERE healer_id=? AND active=true
              AND session_type IS NOT DISTINCT FROM CAST(? AS varchar)
              AND (compensation_model='PACKAGE')=(?='PACKAGE')
              AND effective_from <= coalesce(CAST(? AS date),'infinity'::date)
              AND coalesce(effective_to,'infinity'::date) >= ?
            """, Integer.class, healerId, type, model, to, from);
        if (overlappingRates != null && overlappingRates > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "RATE_PERIOD_OVERLAP",
                "An active compensation rate already covers part of this healer, session type and policy period.");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO auralife.healer_compensation_rates(id, healer_id, compensation_model, session_type,
                rate_amount, effective_from, effective_to, active, created_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """, id, healerId, model, type, amount, from, to, !Boolean.FALSE.equals(body.get("active")), actorId);
        return jdbc.queryForMap("SELECT * FROM auralife.healer_compensation_rates WHERE id=?", id);
    }

    @Transactional
    public Map<String, Object> generate(UUID healerId, LocalDate from, LocalDate to, UUID actorId) {
        if (healerId == null || from == null || to == null) {
            throw bad("PAYOUT_PERIOD_REQUIRED", "Select a healer and complete payout period.");
        }
        if (to.isBefore(from)) throw bad("PAYOUT_PERIOD_INVALID", "Payout period end must be on or after the start date.");
        UUID lockedHealerId = jdbc.query("""
            SELECT id FROM auralife.healers WHERE id=? FOR UPDATE
            """, rs -> rs.next() ? rs.getObject(1, UUID.class) : null, healerId);
        if (lockedHealerId == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "HEALER_NOT_FOUND", "Healer not found.");
        }
        UUID existingPayoutId = jdbc.query("""
            SELECT id FROM auralife.healer_payouts
            WHERE healer_id=? AND period_start=? AND period_end=?
            ORDER BY created_at DESC LIMIT 1
            """, rs -> rs.next() ? rs.getObject(1, UUID.class) : null, healerId, from, to);
        if (existingPayoutId != null) return detail(existingPayoutId);
        List<Map<String, Object>> eligible = jdbc.queryForList("""
            SELECT ts.id AS session_id, a.healer_id, (coalesce(ts.actual_end_at,a.scheduled_start_at) AT TIME ZONE 'Asia/Kolkata')::date AS session_date,
                   a.session_type AS session_type, r.id AS rate_id, r.rate_amount
            FROM auralife.therapy_sessions ts JOIN auralife.appointments a ON a.id=ts.appointment_id
            JOIN LATERAL (
                SELECT id, rate_amount FROM auralife.healer_compensation_rates r
                WHERE r.healer_id=a.healer_id AND r.active=true
                  AND r.effective_from <= (coalesce(ts.actual_end_at,a.scheduled_start_at) AT TIME ZONE 'Asia/Kolkata')::date
                  AND (r.effective_to IS NULL OR r.effective_to >= (coalesce(ts.actual_end_at,a.scheduled_start_at) AT TIME ZONE 'Asia/Kolkata')::date)
                  AND (r.session_type IS NULL OR r.session_type=a.session_type)
                  AND ((r.compensation_model='PACKAGE' AND a.maintenance_package_id IS NOT NULL)
                    OR (r.compensation_model<>'PACKAGE' AND a.maintenance_package_id IS NULL))
                ORDER BY (r.session_type IS NOT NULL) DESC, r.effective_from DESC, r.created_at DESC LIMIT 1
            ) r ON true
            WHERE a.healer_id=? AND ts.status='COMPLETED'
              AND (coalesce(ts.actual_end_at,a.scheduled_start_at) AT TIME ZONE 'Asia/Kolkata')::date BETWEEN ? AND ?
              AND NOT EXISTS (SELECT 1 FROM auralife.healer_payout_lines l WHERE l.therapy_session_id=ts.id)
            ORDER BY session_date, ts.id
            """, healerId, from, to);
        if (eligible.isEmpty()) throw new ApiException(HttpStatus.CONFLICT, "NO_ELIGIBLE_SESSIONS", "No completed, unpaid sessions with an effective compensation rate were found for this period.");
        BigDecimal gross = BigDecimal.ZERO;
        for (Map<String, Object> row : eligible) gross = gross.add((BigDecimal) row.get("rate_amount"));
        UUID payoutId = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO auralife.healer_payouts(id, healer_id, period_start, period_end, gross_amount, net_amount, status, generated_by)
            VALUES (?, ?, ?, ?, ?, ?, 'DRAFT', ?)
            """, payoutId, healerId, from, to, gross, gross, actorId);
        for (Map<String, Object> row : eligible) {
            jdbc.update("""
                INSERT INTO auralife.healer_payout_lines(payout_id, therapy_session_id, compensation_rate_id,
                    session_date, session_type, rate_amount) VALUES (?, ?, ?, ?, ?, ?)
                """, payoutId, row.get("session_id"), row.get("rate_id"), row.get("session_date"), row.get("session_type"), row.get("rate_amount"));
        }
        Map<String, Object> draftPayload = new LinkedHashMap<>();
        draftPayload.put("healerId", healerId);
        draftPayload.put("periodStart", from);
        draftPayload.put("periodEnd", to);
        draftPayload.put("grossAmount", gross);
        draftPayload.put("lines", eligible);
        lifecycle.saveDraft("HEALER_PAYOUT", payoutId, actorId, draftPayload,
            "Payout statement generated.");
        jdbc.update("INSERT INTO auralife.healer_payout_history(payout_id,to_status,actor_id,reason) VALUES (?,'DRAFT',?,'Payout generated')", payoutId, actorId);
        return detail(payoutId);
    }

    public Map<String, Object> list(int page, int size) {
        validatePage(page, size);
        Long total = jdbc.queryForObject("SELECT count(*) FROM auralife.healer_payouts", Long.class);
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT p.*, h.display_name AS healer_name,
              rl.status AS lifecycle_status,
              (SELECT count(*) FROM auralife.healer_payout_lines l WHERE l.payout_id=p.id) AS eligible_sessions
            FROM auralife.healer_payouts p JOIN auralife.healers h ON h.id=p.healer_id
            LEFT JOIN auralife.record_lifecycles rl
              ON rl.record_type='HEALER_PAYOUT' AND rl.record_id=p.id
            ORDER BY p.created_at DESC
            LIMIT ? OFFSET ?
            """, size, (long) page * size);
        return pageResult(rows, page, size, total == null ? 0 : total);
    }

    public Map<String, Object> detail(UUID payoutId) {
        Map<String, Object> header = jdbc.query("""
            SELECT p.*, h.display_name AS healer_name,rl.status AS lifecycle_status
            FROM auralife.healer_payouts p
            JOIN auralife.healers h ON h.id=p.healer_id
            LEFT JOIN auralife.record_lifecycles rl
              ON rl.record_type='HEALER_PAYOUT' AND rl.record_id=p.id
            WHERE p.id=?
            """, rs -> {
                if (!rs.next()) return null;
                Map<String, Object> value = new LinkedHashMap<>();
                value.put("id", rs.getObject("id", UUID.class)); value.put("payoutRef", rs.getString("payout_ref"));
                value.put("healerId", rs.getObject("healer_id", UUID.class)); value.put("healerName", rs.getString("healer_name"));
                value.put("periodStart", rs.getObject("period_start", LocalDate.class)); value.put("periodEnd", rs.getObject("period_end", LocalDate.class));
                value.put("grossAmount", rs.getBigDecimal("gross_amount")); value.put("adjustments", rs.getBigDecimal("adjustments"));
                value.put("deductions", rs.getBigDecimal("deductions")); value.put("netAmount", rs.getBigDecimal("net_amount"));
                value.put("status", rs.getString("status")); value.put("paymentDate", rs.getObject("payment_date", LocalDate.class));
                value.put("paymentReference", rs.getString("payment_reference"));
                value.put("lifecycleStatus", rs.getString("lifecycle_status"));
                return value;
            }, payoutId);
        if (header == null) throw new ApiException(HttpStatus.NOT_FOUND, "PAYOUT_NOT_FOUND", "Payout not found.");
        header.put("lines", jdbc.queryForList("""
            SELECT l.*, ts.status AS session_status, a.booking_reference, c.full_name AS customer_name,
                   c.id AS customer_id, r.compensation_model
            FROM auralife.healer_payout_lines l JOIN auralife.therapy_sessions ts ON ts.id=l.therapy_session_id
            JOIN auralife.appointments a ON a.id=ts.appointment_id JOIN auralife.customers c ON c.id=a.customer_id
            JOIN auralife.healer_compensation_rates r ON r.id=l.compensation_rate_id WHERE l.payout_id=?
            ORDER BY l.session_date, l.therapy_session_id
            """, payoutId));
        header.put("adjustmentLines", jdbc.queryForList("""
            SELECT pa.id,pa.amount,pa.adjustment_type,pa.reason,pa.notes,
                   pa.created_by,created.email AS created_by_email,
                   pa.approved_by,approved.email AS approved_by_email,
                   pa.created_at,pa.approved_at
            FROM auralife.healer_payout_adjustments pa
            LEFT JOIN auralife.users created ON created.id=pa.created_by
            LEFT JOIN auralife.users approved ON approved.id=pa.approved_by
            WHERE pa.payout_id=? ORDER BY pa.created_at,pa.id
            """, payoutId));
        Map<String, Object> lifecycleDetail = lifecycle.detailIfExists("HEALER_PAYOUT", payoutId);
        if (lifecycleDetail != null) header.put("lifecycle", lifecycleDetail);
        return header;
    }

    @Transactional
    public Map<String, Object> transition(UUID payoutId, String target, String reason, String paymentReference, UUID actorId) {
        if (target == null) throw bad("PAYOUT_STATUS_REQUIRED", "A payout status is required.");
        target = target.trim().toUpperCase();
        if (paymentReference != null && paymentReference.length() > 160) {
            throw bad("PAYMENT_REFERENCE_INVALID", "Payment references cannot exceed 160 characters.");
        }
        String current = jdbc.query("SELECT status FROM auralife.healer_payouts WHERE id=? FOR UPDATE", rs -> rs.next() ? rs.getString(1) : null, payoutId);
        if (current == null) throw new ApiException(HttpStatus.NOT_FOUND, "PAYOUT_NOT_FOUND", "Payout not found.");
        boolean valid = switch (target) {
            case "PENDING_APPROVAL" -> current.equals("DRAFT");
            case "APPROVED" -> current.equals("PENDING_APPROVAL") || current.equals("ON_HOLD");
            case "REJECTED", "ON_HOLD" -> current.equals("PENDING_APPROVAL");
            case "DRAFT" -> current.equals("PENDING_APPROVAL");
            case "PROCESSING" -> current.equals("APPROVED");
            case "PAID" -> (current.equals("APPROVED") || current.equals("PROCESSING")) && StringUtils.hasText(paymentReference);
            default -> false;
        };
        if (!valid) throw new ApiException(HttpStatus.CONFLICT, "PAYOUT_TRANSITION_INVALID", "The requested payout status transition is not permitted.");
        if ("DRAFT".equals(target) && !StringUtils.hasText(reason)) {
            throw bad("PAYOUT_RETURN_REASON_REQUIRED", "A reason is required when returning a payout for correction.");
        }
        if (("REJECTED".equals(target) || "ON_HOLD".equals(target)) && !StringUtils.hasText(reason)) {
            throw bad("PAYOUT_REASON_REQUIRED", "A reason is required for this payout status.");
        }
        if ("PENDING_APPROVAL".equals(target)) {
            Map<String, Object> snapshot = new LinkedHashMap<>(detail(payoutId));
            snapshot.remove("lifecycle");
            lifecycle.submit("HEALER_PAYOUT", payoutId, actorId, snapshot,
                "Payout submitted for approval.");
        } else if ("APPROVED".equals(target) || "REJECTED".equals(target)) {
            if ("APPROVED".equals(target)) {
                jdbc.update("""
                    UPDATE auralife.healer_payout_adjustments
                    SET approved_by=?, approved_at=now()
                    WHERE payout_id=? AND approved_by IS NULL
                    """, actorId, payoutId);
            }
            lifecycle.lock("HEALER_PAYOUT", payoutId, actorId, reason);
        } else if ("DRAFT".equals(target)) {
            lifecycle.returnForCorrection("HEALER_PAYOUT", payoutId, actorId,
                reason, reason);
        }
        jdbc.update("UPDATE auralife.healer_payouts SET status=?, approved_by=CASE WHEN ?='APPROVED' THEN ? ELSE approved_by END, approved_at=CASE WHEN ?='APPROVED' THEN now() ELSE approved_at END, payment_date=CASE WHEN ?='PAID' THEN ? ELSE payment_date END, payment_reference=CASE WHEN ?='PAID' THEN ? ELSE payment_reference END, updated_at=now() WHERE id=?",
            target, target, actorId, target, target, LocalDate.now(IndiaTime.ZONE), target,
            paymentReference == null ? null : paymentReference.trim(), payoutId);
        jdbc.update("INSERT INTO auralife.healer_payout_history(payout_id,from_status,to_status,actor_id,reason) VALUES (?,?,?,?,?)", payoutId, current, target, actorId, reason);
        return detail(payoutId);
    }

    @Transactional
    public Map<String, Object> addAdjustment(UUID payoutId, BigDecimal amount, String type, String reason, String notes, UUID actorId) {
        String status = jdbc.query("SELECT status FROM auralife.healer_payouts WHERE id=? FOR UPDATE", rs -> rs.next() ? rs.getString(1) : null, payoutId);
        if (status == null) throw new ApiException(HttpStatus.NOT_FOUND, "PAYOUT_NOT_FOUND", "Payout not found.");
        if (!"DRAFT".equals(status)) throw new ApiException(HttpStatus.CONFLICT, "PAYOUT_IMMUTABLE", "Submitted and approved payouts are immutable. Create a separate reversal or correction adjustment.");
        if (type != null) type = type.trim().toUpperCase();
        if (amount == null || amount.signum() == 0 || type == null
                || !List.of("BONUS", "INCENTIVE", "ADJUSTMENT", "DEDUCTION", "REVERSAL", "CORRECTION").contains(type)
                || !StringUtils.hasText(reason) || reason.trim().length() > 500) {
            throw bad("ADJUSTMENT_INVALID", "Provide a non-zero amount, valid adjustment type and reason.");
        }
        try {
            amount = amount.setScale(2, java.math.RoundingMode.UNNECESSARY);
            if (amount.precision() > 12) throw new ArithmeticException("amount exceeds precision");
        } catch (ArithmeticException ex) {
            throw bad("ADJUSTMENT_INVALID", "Adjustment amounts must fit a 12-digit total with up to two decimal places.");
        }
        if ("DEDUCTION".equals(type) && amount.signum() < 0) {
            throw bad("ADJUSTMENT_INVALID", "Enter deductions as a positive amount.");
        }
        BigDecimal net = jdbc.queryForObject(
            "SELECT net_amount FROM auralife.healer_payouts WHERE id=?", BigDecimal.class, payoutId);
        BigDecimal projected = "DEDUCTION".equals(type)
            ? net.subtract(amount) : net.add(amount);
        if (projected.signum() < 0) {
            throw bad("DEDUCTION_EXCEEDS_PAYABLE", "A deduction cannot exceed the current net payable.");
        }
        jdbc.update("INSERT INTO auralife.healer_payout_adjustments(payout_id,amount,adjustment_type,reason,notes,created_by) VALUES(?,?,?,?,?,?)", payoutId, amount, type, reason.trim(), notes, actorId);
        if ("DEDUCTION".equals(type)) {
            jdbc.update("UPDATE auralife.healer_payouts SET deductions=deductions+?, net_amount=net_amount-?, updated_at=now() WHERE id=?", amount, amount, payoutId);
        } else {
            jdbc.update("UPDATE auralife.healer_payouts SET adjustments=adjustments+?, net_amount=net_amount+?, updated_at=now() WHERE id=?", amount, amount, payoutId);
        }
        Map<String,Object> snapshot = new LinkedHashMap<>(detail(payoutId));
        snapshot.remove("lifecycle");
        lifecycle.saveDraft("HEALER_PAYOUT", payoutId, actorId, snapshot,
            "Payout adjustment added: " + reason.trim());
        return detail(payoutId);
    }

    public Map<String, Object> ownPayouts(UUID userId) {
        return ownPayouts(userId, 0, 0, 50);
    }

    public Map<String, Object> ownPayouts(UUID userId, int page, int size) {
        return ownPayouts(userId, page, page, size);
    }

    public Map<String, Object> ownPayouts(UUID userId, int page, int sessionPage, int size) {
        validatePage(page, size);
        validatePage(sessionPage, size);
        UUID healerId = jdbc.query("SELECT id FROM auralife.healers WHERE user_id=?", rs -> rs.next() ? rs.getObject(1, UUID.class) : null, userId);
        if (healerId == null) throw new ApiException(HttpStatus.FORBIDDEN, "HEALER_PROFILE_REQUIRED", "A healer profile is required.");
        Map<String, Object> result = new LinkedHashMap<>();
        Long payoutCount = jdbc.queryForObject(
            "SELECT count(*) FROM auralife.healer_payouts WHERE healer_id=?", Long.class, healerId);
        result.put("payouts", jdbc.queryForList("""
            SELECT p.id,p.payout_ref,p.period_start,p.period_end,p.gross_amount,p.adjustments,p.deductions,
                   p.net_amount,p.status,p.payment_date,p.payment_reference,rl.status AS lifecycle_status,
                   (SELECT count(*) FROM auralife.healer_payout_lines l WHERE l.payout_id=p.id) AS session_count
            FROM auralife.healer_payouts p
            LEFT JOIN auralife.record_lifecycles rl
              ON rl.record_type='HEALER_PAYOUT' AND rl.record_id=p.id
            WHERE p.healer_id=? ORDER BY p.period_start DESC
            LIMIT ? OFFSET ?
            """, healerId, size, (long) page * size));
        result.put("payoutPage", pageMetadata(page, size, payoutCount == null ? 0 : payoutCount));
        Long sessionCount = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            WHERE a.healer_id=? AND ts.status='COMPLETED'
            """, Long.class, healerId);
        result.put("sessions", jdbc.queryForList("""
            SELECT ts.id AS therapy_session_id,
                   (coalesce(ts.actual_end_at,a.scheduled_start_at,a.requested_start_at)
                     AT TIME ZONE 'Asia/Kolkata')::date AS session_date,
                   a.session_type, r.rate_amount, a.booking_reference, ts.status AS session_status,
                   c.id AS customer_id, l.payout_id, p.payout_ref, p.status AS payout_status
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            JOIN auralife.customers c ON c.id=a.customer_id
            LEFT JOIN auralife.healer_payout_lines l ON l.therapy_session_id=ts.id
            LEFT JOIN auralife.healer_payouts p ON p.id=l.payout_id
            LEFT JOIN LATERAL (
                SELECT r.rate_amount
                FROM auralife.healer_compensation_rates r
                WHERE r.healer_id=a.healer_id AND r.active=true
                  AND r.effective_from <= (coalesce(ts.actual_end_at,a.scheduled_start_at)
                    AT TIME ZONE 'Asia/Kolkata')::date
                  AND (r.effective_to IS NULL OR r.effective_to >=
                    (coalesce(ts.actual_end_at,a.scheduled_start_at) AT TIME ZONE 'Asia/Kolkata')::date)
                  AND (r.session_type IS NULL OR r.session_type=a.session_type)
                  AND ((r.compensation_model='PACKAGE' AND a.maintenance_package_id IS NOT NULL)
                    OR (r.compensation_model<>'PACKAGE' AND a.maintenance_package_id IS NULL))
                ORDER BY (r.session_type IS NOT NULL) DESC, r.effective_from DESC, r.created_at DESC
                LIMIT 1
            ) r ON true
            WHERE a.healer_id=? AND ts.status='COMPLETED'
            ORDER BY session_date DESC, ts.id
            LIMIT ? OFFSET ?
            """, healerId, size, (long) sessionPage * size));
        result.put("sessionPage", pageMetadata(sessionPage, size, sessionCount == null ? 0 : sessionCount));
        return result;
    }

    private Map<String, Object> pageResult(List<?> content, int page, int size, long total) {
        Map<String, Object> result = pageMetadata(page, size, total);
        result.put("content", content);
        return result;
    }

    private Map<String, Object> pageMetadata(int page, int size, long total) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("page", page);
        result.put("size", size);
        result.put("totalElements", total);
        result.put("totalPages", total == 0 ? 0 : (total + size - 1) / size);
        return result;
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw bad("PAGINATION_INVALID", "Page must be non-negative and page size must be between 1 and 100.");
        }
    }

    public Map<String, Object> ownDetail(UUID payoutId, UUID userId) {
        Integer allowed = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.healer_payouts p JOIN auralife.healers h ON h.id=p.healer_id
            WHERE p.id=? AND h.user_id=?
            """, Integer.class, payoutId, userId);
        if (allowed == null || allowed == 0) throw new ApiException(HttpStatus.NOT_FOUND, "PAYOUT_NOT_FOUND", "Payout not found.");
        return detail(payoutId);
    }

    @Transactional
    public Map<String, Object> raiseClarification(UUID payoutId, String message, UUID userId) {
        if (!StringUtils.hasText(message) || message.trim().length() > 2000) {
            throw bad("PAYOUT_CLARIFICATION_INVALID", "Provide a clarification message up to 2000 characters.");
        }
        UUID healerId = jdbc.query("""
            SELECT h.id FROM auralife.healers h
            JOIN auralife.healer_payouts p ON p.healer_id=h.id
            WHERE h.user_id=? AND p.id=?
            """, rs -> rs.next() ? rs.getObject(1, UUID.class) : null, userId, payoutId);
        if (healerId == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PAYOUT_NOT_FOUND", "Payout not found.");
        }
        UUID requestId = UUID.randomUUID();
        String cleanedMessage = message.trim();
        jdbc.update("""
            INSERT INTO auralife.healer_payout_clarification_requests(
                id,payout_id,healer_id,created_by,message
            ) VALUES (?,?,?,?,?)
            """, requestId, payoutId, healerId, userId, cleanedMessage);
        jdbc.update("""
            INSERT INTO auralife.healer_payout_clarification_history(
                clarification_id,to_status,actor_id,note
            ) VALUES (?,'OPEN',?,?)
            """, requestId, userId, cleanedMessage);
        return clarification(requestId);
    }

    public List<Map<String, Object>> ownClarifications(UUID userId) {
        return jdbc.queryForList("""
            SELECT r.id,r.payout_id,p.payout_ref,r.message,r.status,r.response,
                   r.created_at,r.updated_at,r.resolved_at
            FROM auralife.healer_payout_clarification_requests r
            JOIN auralife.healer_payouts p ON p.id=r.payout_id
            JOIN auralife.healers h ON h.id=r.healer_id
            WHERE h.user_id=?
            ORDER BY r.created_at DESC,r.id
            """, userId);
    }

    public List<Map<String, Object>> clarifications(String status) {
        String normalized = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        if (normalized != null && !List.of("OPEN", "IN_REVIEW", "RESOLVED", "CLOSED").contains(normalized)) {
            throw bad("PAYOUT_CLARIFICATION_STATUS_INVALID", "Select a valid clarification status.");
        }
        return jdbc.queryForList("""
            SELECT r.id,r.payout_id,p.payout_ref,r.healer_id,h.display_name AS healer_name,
                   r.created_by,u.email AS created_by_email,r.message,r.status,r.response,
                   r.resolved_by,r.created_at,r.updated_at,r.resolved_at
            FROM auralife.healer_payout_clarification_requests r
            JOIN auralife.healer_payouts p ON p.id=r.payout_id
            JOIN auralife.healers h ON h.id=r.healer_id
            JOIN auralife.users u ON u.id=r.created_by
            WHERE (CAST(? AS varchar) IS NULL OR r.status=?)
            ORDER BY r.created_at DESC,r.id
            """, normalized, normalized);
    }

    @Transactional
    public Map<String, Object> updateClarification(
        UUID requestId, String targetStatus, String response, UUID actorId
    ) {
        String target = targetStatus == null ? null : targetStatus.trim().toUpperCase();
        if (target == null || !List.of("IN_REVIEW", "RESOLVED", "CLOSED").contains(target)) {
            throw bad("PAYOUT_CLARIFICATION_STATUS_INVALID", "Choose an allowed clarification status.");
        }
        if (("RESOLVED".equals(target) || "CLOSED".equals(target)) && !StringUtils.hasText(response)) {
            throw bad("PAYOUT_CLARIFICATION_RESPONSE_REQUIRED", "Provide a response before closing this request.");
        }
        String current = jdbc.query("""
            SELECT status FROM auralife.healer_payout_clarification_requests
            WHERE id=? FOR UPDATE
            """, rs -> rs.next() ? rs.getString(1) : null, requestId);
        if (current == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PAYOUT_CLARIFICATION_NOT_FOUND",
                "Payout clarification request not found.");
        }
        boolean valid = switch (target) {
            case "IN_REVIEW" -> current.equals("OPEN");
            case "RESOLVED" -> current.equals("OPEN") || current.equals("IN_REVIEW");
            case "CLOSED" -> current.equals("OPEN") || current.equals("IN_REVIEW") || current.equals("RESOLVED");
            default -> false;
        };
        if (!valid) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYOUT_CLARIFICATION_TRANSITION_INVALID",
                "The requested clarification status transition is not permitted.");
        }
        String cleanedResponse = StringUtils.hasText(response) ? response.trim() : null;
        if (cleanedResponse != null && cleanedResponse.length() > 2000) {
            throw bad("PAYOUT_CLARIFICATION_RESPONSE_INVALID", "Responses cannot exceed 2000 characters.");
        }
        jdbc.update("""
            UPDATE auralife.healer_payout_clarification_requests
            SET status=?,response=coalesce(?,response),
                resolved_by=CASE WHEN ? IN ('RESOLVED','CLOSED') THEN ? ELSE resolved_by END,
                resolved_at=CASE WHEN ? IN ('RESOLVED','CLOSED') THEN now() ELSE resolved_at END,
                updated_at=now()
            WHERE id=?
            """, target, cleanedResponse, target, actorId, target, requestId);
        jdbc.update("""
            INSERT INTO auralife.healer_payout_clarification_history(
                clarification_id,from_status,to_status,actor_id,note
            ) VALUES (?,?,?,?,?)
            """, requestId, current, target, actorId, cleanedResponse);
        return clarification(requestId);
    }

    private Map<String, Object> clarification(UUID requestId) {
        Map<String, Object> row = jdbc.query("""
            SELECT r.*,p.payout_ref,h.display_name AS healer_name
            FROM auralife.healer_payout_clarification_requests r
            JOIN auralife.healer_payouts p ON p.id=r.payout_id
            JOIN auralife.healers h ON h.id=r.healer_id
            WHERE r.id=?
            """, rs -> {
                if (!rs.next()) return null;
                Map<String,Object> value = new LinkedHashMap<>();
                value.put("id", rs.getObject("id", UUID.class));
                value.put("payoutId", rs.getObject("payout_id", UUID.class));
                value.put("payoutRef", rs.getString("payout_ref"));
                value.put("healerId", rs.getObject("healer_id", UUID.class));
                value.put("healerName", rs.getString("healer_name"));
                value.put("message", rs.getString("message"));
                value.put("status", rs.getString("status"));
                value.put("response", rs.getString("response"));
                value.put("createdAt", rs.getObject("created_at"));
                value.put("updatedAt", rs.getObject("updated_at"));
                value.put("resolvedAt", rs.getObject("resolved_at"));
                return value;
            }, requestId);
        if (row == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PAYOUT_CLARIFICATION_NOT_FOUND",
                "Payout clarification request not found.");
        }
        row.put("history", jdbc.queryForList("""
            SELECT from_status,to_status,actor_id,note,created_at
            FROM auralife.healer_payout_clarification_history
            WHERE clarification_id=? ORDER BY created_at,id
            """, requestId));
        return row;
    }

    private UUID uuid(Map<String,Object> body,String key) { try { return UUID.fromString(String.valueOf(body.get(key))); } catch (RuntimeException ex) { throw bad("RATE_INVALID", "Select a healer."); } }
    private String text(Map<String,Object> body,String key) { Object v=body.get(key); return v==null||!StringUtils.hasText(v.toString())?null:v.toString().trim(); }
    private LocalDate date(Map<String,Object> body, String key, boolean required) {
        String value = text(body, key);
        if (value == null && !required) return null;
        try {
            if (value == null) throw new java.time.format.DateTimeParseException("missing date", "", 0);
            return LocalDate.parse(value);
        } catch (java.time.format.DateTimeParseException ex) {
            throw bad("RATE_DATES_INVALID", "Provide a valid effective date.");
        }
    }
    private ApiException bad(String code,String message) { return new ApiException(HttpStatus.BAD_REQUEST,code,message); }
}
