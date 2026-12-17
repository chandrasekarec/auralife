package com.auralife.api.service;

import com.auralife.api.dto.CustomerNoteCategoryRequest;
import com.auralife.api.dto.CustomerNoteUpsertRequest;
import com.auralife.api.exception.ApiException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class CustomerNoteService {
    private static final String NOTE_SELECT = """
        SELECT cn.id, cn.customer_id, cn.note_scope, cn.title, cn.category_id,
               cat.name AS category, cn.content, cn.case_episode_id, ce.case_ref,
               cn.therapy_session_id, cn.related_booking_id, a.booking_reference,
               cn.author_id, COALESCE(h.display_name, u.email, 'Former staff') AS created_by,
               cn.created_at, cn.updated_at, cn.modified_by, cn.note_revision,
               COALESCE(modifier.email, 'Former staff') AS modified_by_name,
               cn.shared_with_customer, cn.customer_visibility_approved, cn.priority,
               cn.archived_at
        FROM auralife.case_notes cn
        JOIN auralife.customer_note_categories cat ON cat.id = cn.category_id
        LEFT JOIN auralife.case_episodes ce ON ce.id = cn.case_episode_id
        LEFT JOIN auralife.therapy_sessions ts ON ts.id = cn.therapy_session_id
        LEFT JOIN auralife.appointments a ON a.id = cn.related_booking_id
        LEFT JOIN auralife.users u ON u.id = cn.author_id
        LEFT JOIN auralife.healers h ON h.user_id = cn.author_id
        LEFT JOIN auralife.users modifier ON modifier.id = cn.modified_by
        """;

    private final JdbcTemplate jdbc;

    public CustomerNoteService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> adminNotes(
        UUID customerId, String search, String scope, UUID categoryId, UUID caseId,
        UUID sessionId, UUID creatorId, LocalDate from, LocalDate to,
        String visibility, boolean includeArchived
    ) {
        requireCustomer(customerId);
        StringBuilder sql = new StringBuilder(NOTE_SELECT)
            .append(" WHERE cn.customer_id = ? AND cn.is_current = true");
        List<Object> parameters = new ArrayList<>();
        parameters.add(customerId);
        appendFilters(sql, parameters, search, scope, categoryId, caseId, sessionId,
            creatorId, from, to, visibility, includeArchived);
        sql.append(" ORDER BY cn.created_at DESC, cn.id");

        List<Map<String, Object>> notes = jdbc.query(sql.toString(), (rs, row) -> noteRow(rs), parameters.toArray());
        Map<String, Object> summary = jdbc.queryForMap("""
            SELECT count(*) AS total,
                   count(*) FILTER (WHERE note_scope = 'CUSTOMER') AS "customerNotes",
                   count(*) FILTER (WHERE note_scope = 'CASE') AS "caseNotes",
                   count(*) FILTER (WHERE note_scope = 'SESSION') AS "sessionNotes",
                   count(*) FILTER (WHERE NOT (shared_with_customer AND customer_visibility_approved)) AS "internalNotes",
                   count(*) FILTER (WHERE shared_with_customer AND customer_visibility_approved) AS "sharedNotes"
            FROM auralife.case_notes
            WHERE customer_id = ? AND is_current = true AND archived_at IS NULL
            """, customerId);
        return Map.of("notes", notes, "summary", summary);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> healerNotes(
        UUID customerId, UUID userId, String search, String scope, UUID categoryId,
        UUID caseId, UUID sessionId, UUID creatorId, LocalDate from, LocalDate to,
        String visibility
    ) {
        requireCustomer(customerId);
        StringBuilder sql = new StringBuilder(NOTE_SELECT)
            .append("""
                 WHERE cn.customer_id = ? AND cn.is_current = true AND cn.archived_at IS NULL
                   AND cn.note_scope IN ('CASE', 'SESSION')
                   AND EXISTS (
                       SELECT 1 FROM auralife.case_assignment_history cah
                       JOIN auralife.healers assigned_healer ON assigned_healer.id = cah.healer_id
                       WHERE cah.case_episode_id = cn.case_episode_id
                         AND assigned_healer.user_id = ? AND cah.unassigned_at IS NULL
                   )
                   AND (cat.name <> 'Administrative Notes' OR cn.author_id = ?)
                """);
        List<Object> parameters = new ArrayList<>(List.of(customerId, userId, userId));
        appendFilters(sql, parameters, search, scope, categoryId, caseId, sessionId,
            creatorId, from, to, visibility, false);
        sql.append(" ORDER BY cn.created_at DESC, cn.id");
        return jdbc.query(sql.toString(), (rs, row) -> noteRow(rs), parameters.toArray());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> customerSharedNotes(UUID userId) {
        UUID customerId = customerIdForUser(userId);
        return jdbc.query(NOTE_SELECT + """
             WHERE cn.customer_id = ? AND cn.is_current = true AND cn.archived_at IS NULL
               AND cn.shared_with_customer = true AND cn.customer_visibility_approved = true
               AND NOT cn.session_observation
               AND cn.entry_type NOT IN ('OBSERVATION', 'BASELINE')
               AND cat.name NOT IN ('Healer Observation', 'Administrative Notes')
             ORDER BY cn.created_at DESC, cn.id
            """, (rs, row) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("title", rs.getString("title"));
            item.put("scope", rs.getString("note_scope"));
            item.put("category", rs.getString("category"));
            item.put("content", rs.getString("content"));
            item.put("caseRef", rs.getString("case_ref"));
            item.put("therapySessionId", rs.getObject("therapy_session_id", UUID.class));
            item.put("bookingReference", rs.getString("booking_reference"));
            item.put("createdAt", rs.getObject("created_at", java.time.OffsetDateTime.class));
            item.put("priority", rs.getString("priority"));
            return item;
        }, customerId);
    }

    @Transactional
    public Map<String, Object> createAdminNote(
        UUID customerId, UUID actorId, CustomerNoteUpsertRequest request
    ) {
        requireCustomer(customerId);
        NoteLinks links = validateLinks(customerId, request);
        requireActiveCategory(request.categoryId());
        boolean shared = "SHARED".equals(request.visibility());
        if (shared) requireCustomerSafeCategory(request.categoryId());
        UUID noteId = jdbc.queryForObject("""
            INSERT INTO auralife.case_notes(
                customer_id, case_episode_id, therapy_session_id, related_booking_id,
                note_scope, title, category_id, content, author_id, note_type, entry_type,
                shared_with_customer, customer_visibility_approved,
                customer_visibility_approved_by, customer_visibility_approved_at, priority
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'GENERAL', ?, ?, ?, CASE WHEN ? THEN now() END, ?)
            RETURNING id
            """, UUID.class, customerId, links.caseId(), links.sessionId(), links.bookingId(),
            request.scope(), request.title().trim(), request.categoryId(), request.content().trim(),
            actorId, links.sessionId() == null ? "GENERAL" : "SESSION_NOTE",
            shared, shared, shared ? actorId : null, shared, request.priority());
        recordHistory(noteId, actorId, "CREATED");
        return findNote(customerId, noteId);
    }

    @Transactional
    public Map<String, Object> createHealerNote(
        UUID customerId, UUID actorId, CustomerNoteUpsertRequest request
    ) {
        requireCustomer(customerId);
        if ("CUSTOMER".equals(request.scope())) {
            throw bad("NOTE_SCOPE_INVALID", "Healers can create case or session notes only.");
        }
        if ("SHARED".equals(request.visibility())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOTE_VISIBILITY_ADMIN_ONLY",
                "Only an administrator can approve customer-visible notes.");
        }
        NoteLinks links = validateLinks(customerId, request);
        if (links.caseId() == null || !isAssignedCase(links.caseId(), actorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "CASE_NOT_ASSIGNED",
                "This healer is not authorized to create notes for the selected case.");
        }
        requireActiveCategory(request.categoryId());
        UUID noteId = jdbc.queryForObject("""
            INSERT INTO auralife.case_notes(
                customer_id, case_episode_id, therapy_session_id, related_booking_id,
                note_scope, title, category_id, content, author_id, note_type, entry_type,
                shared_with_customer, customer_visibility_approved, priority
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'GENERAL', false, false, ?)
            RETURNING id
            """, UUID.class, customerId, links.caseId(), links.sessionId(), links.bookingId(),
            request.scope(), request.title().trim(), request.categoryId(), request.content().trim(),
            actorId, links.sessionId() == null ? "GENERAL" : "SESSION_NOTE", request.priority());
        recordHistory(noteId, actorId, "CREATED");
        return findNote(customerId, noteId);
    }

    @Transactional
    public Map<String, Object> updateNote(
        UUID customerId, UUID noteId, UUID actorId, CustomerNoteUpsertRequest request
    ) {
        Map<String, Object> current = lockNote(customerId, noteId);
        if (current.get("archivedAt") != null) {
            throw new ApiException(HttpStatus.CONFLICT, "NOTE_ARCHIVED", "Archived notes cannot be edited.");
        }
        if ("BASELINE".equals(current.get("entryType"))
            && !"DRAFT".equals(current.get("approvalStatus"))) {
            throw new ApiException(HttpStatus.CONFLICT, "NOTE_IMMUTABLE",
                "Submitted baseline observations are immutable; create a correction instead.");
        }
        NoteLinks links = validateLinks(customerId, request);
        requireSameLinks(current, request.scope(), links);
        requireActiveCategory(request.categoryId());
        boolean shared = "SHARED".equals(request.visibility());
        if (shared) requireCustomerSafeCategory(request.categoryId());
        int changed = jdbc.update("""
            UPDATE auralife.case_notes
            SET title = ?, category_id = ?, content = ?, shared_with_customer = ?,
                customer_visibility_approved = ?, customer_visibility_approved_by = ?,
                customer_visibility_approved_at = CASE WHEN ? THEN now() ELSE NULL END,
                priority = ?, modified_by = ?, updated_at = now(),
                note_revision = note_revision + 1
            WHERE id = ? AND customer_id = ? AND is_current = true AND archived_at IS NULL
            """, request.title().trim(), request.categoryId(), request.content().trim(),
            shared, shared, shared ? actorId : null, shared, request.priority(),
            actorId, noteId, customerId);
        if (changed == 0) throw notFound();
        recordHistory(noteId, actorId, "UPDATED");
        return findNote(customerId, noteId);
    }

    @Transactional
    public void archiveNote(UUID customerId, UUID noteId, UUID actorId) {
        Map<String, Object> current = lockNote(customerId, noteId);
        if (current.get("archivedAt") != null) {
            throw new ApiException(HttpStatus.CONFLICT, "NOTE_ARCHIVED", "This note is already archived.");
        }
        if ("BASELINE".equals(current.get("entryType"))
            && !"DRAFT".equals(current.get("approvalStatus"))) {
            throw new ApiException(HttpStatus.CONFLICT, "NOTE_IMMUTABLE",
                "Submitted baseline observations cannot be archived.");
        }
        jdbc.update("""
            UPDATE auralife.case_notes
            SET archived_at = now(), modified_by = ?, updated_at = now(),
                note_revision = note_revision + 1
            WHERE id = ? AND customer_id = ? AND is_current = true AND archived_at IS NULL
            """, actorId, noteId, customerId);
        recordHistory(noteId, actorId, "ARCHIVED");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> history(UUID customerId, UUID noteId) {
        requireCustomer(customerId);
        requireNoteOwnership(customerId, noteId);
        return jdbc.query("""
            WITH note_group AS (
                SELECT version_group_id
                FROM auralife.case_notes
                WHERE customer_id = ? AND id = ?
            ), revisions AS (
                SELECT h.id, h.note_id, h.revision, h.action, h.actor_id,
                       h.snapshot, h.recorded_at
                FROM auralife.customer_note_history h
                JOIN auralife.case_notes cn ON cn.id = h.note_id
                JOIN note_group ng ON ng.version_group_id = cn.version_group_id
                UNION ALL
                SELECT cn.id, cn.id, cn.version_number,
                       CASE WHEN cn.previous_version_id IS NULL THEN 'CREATED' ELSE 'UPDATED' END,
                       cn.author_id,
                       jsonb_build_object(
                           'title', cn.title,
                           'categoryId', cn.category_id,
                           'content', cn.content,
                           'scope', cn.note_scope,
                           'caseEpisodeId', cn.case_episode_id,
                           'therapySessionId', cn.therapy_session_id,
                           'relatedBookingId', cn.related_booking_id,
                           'visibility', CASE
                               WHEN cn.shared_with_customer AND cn.customer_visibility_approved THEN 'SHARED'
                               ELSE 'INTERNAL'
                           END,
                           'priority', cn.priority,
                           'archivedAt', cn.archived_at
                       ),
                       cn.recorded_at
                FROM auralife.case_notes cn
                JOIN note_group ng ON ng.version_group_id = cn.version_group_id
                WHERE NOT EXISTS (
                    SELECT 1 FROM auralife.customer_note_history existing
                    WHERE existing.note_id = cn.id
                )
            )
            SELECT r.id, r.note_id, r.revision, r.action, r.actor_id,
                   COALESCE(u.email, 'Former staff') AS actor, r.snapshot, r.recorded_at
            FROM revisions r
            LEFT JOIN auralife.users u ON u.id = r.actor_id
            ORDER BY r.recorded_at DESC, r.revision DESC
            """, (rs, row) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", rs.getObject("id", UUID.class));
            item.put("noteId", rs.getObject("note_id", UUID.class));
            item.put("revision", rs.getInt("revision"));
            item.put("action", rs.getString("action"));
            item.put("actorId", rs.getObject("actor_id", UUID.class));
            item.put("actor", rs.getString("actor"));
            item.put("snapshot", rs.getString("snapshot"));
            item.put("recordedAt", rs.getObject("recorded_at", java.time.OffsetDateTime.class));
            return item;
        }, customerId, noteId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> categories(boolean includeInactive) {
        return jdbc.query("""
            SELECT id, name, active, created_at, updated_at
            FROM auralife.customer_note_categories
            WHERE ? OR active = true
            ORDER BY active DESC, name
            """, (rs, row) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", rs.getObject("id", UUID.class));
            item.put("name", rs.getString("name"));
            item.put("active", rs.getBoolean("active"));
            item.put("createdAt", rs.getObject("created_at", java.time.OffsetDateTime.class));
            item.put("updatedAt", rs.getObject("updated_at", java.time.OffsetDateTime.class));
            return item;
        }, includeInactive);
    }

    @Transactional
    public Map<String, Object> createCategory(CustomerNoteCategoryRequest request, UUID actorId) {
        String name = request.name().trim();
        try {
            UUID id = jdbc.queryForObject("""
                INSERT INTO auralife.customer_note_categories(name, active, created_by)
                VALUES (?, COALESCE(?, true), ?)
                RETURNING id
                """, UUID.class, name, request.active(), actorId);
            return category(id);
        } catch (org.springframework.dao.DuplicateKeyException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "NOTE_CATEGORY_EXISTS",
                "A note category with this name already exists.");
        }
    }

    @Transactional
    public Map<String, Object> updateCategory(
        UUID categoryId, CustomerNoteCategoryRequest request
    ) {
        int changed;
        try {
            changed = jdbc.update("""
                UPDATE auralife.customer_note_categories
                SET name = ?, active = COALESCE(?, active), updated_at = now()
                WHERE id = ?
                """, request.name().trim(), request.active(), categoryId);
        } catch (org.springframework.dao.DuplicateKeyException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "NOTE_CATEGORY_EXISTS",
                "A note category with this name already exists.");
        }
        if (changed == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOTE_CATEGORY_NOT_FOUND",
                "Note category was not found.");
        }
        return category(categoryId);
    }

    private void appendFilters(
        StringBuilder sql, List<Object> parameters, String search, String scope,
        UUID categoryId, UUID caseId, UUID sessionId, UUID creatorId,
        LocalDate from, LocalDate to, String visibility, boolean includeArchived
    ) {
        if (!includeArchived) sql.append(" AND cn.archived_at IS NULL");
        if (StringUtils.hasText(search)) {
            sql.append(" AND (cn.title ILIKE ? OR cn.content ILIKE ?)");
            String pattern = "%" + search.trim() + "%";
            parameters.add(pattern);
            parameters.add(pattern);
        }
        if (StringUtils.hasText(scope)) {
            requireOneOf(scope, "CUSTOMER", "CASE", "SESSION");
            sql.append(" AND cn.note_scope = ?");
            parameters.add(scope);
        }
        if (categoryId != null) {
            sql.append(" AND cn.category_id = ?");
            parameters.add(categoryId);
        }
        if (caseId != null) {
            sql.append(" AND cn.case_episode_id = ?");
            parameters.add(caseId);
        }
        if (sessionId != null) {
            sql.append(" AND cn.therapy_session_id = ?");
            parameters.add(sessionId);
        }
        if (creatorId != null) {
            sql.append(" AND cn.author_id = ?");
            parameters.add(creatorId);
        }
        if (from != null) {
            sql.append(" AND cn.created_at >= ?::date");
            parameters.add(from);
        }
        if (to != null) {
            sql.append(" AND cn.created_at < (?::date + interval '1 day')");
            parameters.add(to);
        }
        if (StringUtils.hasText(visibility)) {
            requireOneOf(visibility, "INTERNAL", "SHARED");
            sql.append(" AND (cn.shared_with_customer AND cn.customer_visibility_approved) = ?");
            parameters.add("SHARED".equals(visibility));
        }
    }

    private NoteLinks validateLinks(UUID customerId, CustomerNoteUpsertRequest request) {
        UUID caseId = request.caseEpisodeId();
        UUID sessionId = request.therapySessionId();
        UUID bookingId = request.relatedBookingId();
        switch (request.scope()) {
            case "CUSTOMER" -> {
                if (caseId != null || sessionId != null) {
                    throw bad("NOTE_LINK_INVALID", "Customer-level notes cannot be linked to a case or session.");
                }
            }
            case "CASE" -> {
                if (caseId == null || sessionId != null) {
                    throw bad("NOTE_CASE_REQUIRED", "Select a case for a case-level note.");
                }
                requireCaseOwnership(customerId, caseId);
            }
            case "SESSION" -> {
                if (sessionId == null) {
                    throw bad("NOTE_SESSION_REQUIRED", "Select a session for a session-level note.");
                }
                UUID sessionCase = jdbc.query("""
                    SELECT ts.case_episode_id
                    FROM auralife.therapy_sessions ts
                    JOIN auralife.appointments a ON a.id = ts.appointment_id
                    WHERE ts.id = ? AND a.customer_id = ?
                    """, rs -> rs.next() ? rs.getObject(1, UUID.class) : null, sessionId, customerId);
                if (sessionCase == null) {
                    throw bad("NOTE_SESSION_INVALID", "The selected session does not belong to this customer.");
                }
                if (caseId != null && !caseId.equals(sessionCase)) {
                    throw bad("NOTE_CASE_SESSION_MISMATCH", "The selected session belongs to another case.");
                }
                caseId = sessionCase;
            }
            default -> throw bad("NOTE_SCOPE_INVALID", "Choose a valid note level.");
        }
        if (bookingId != null) {
            Integer validBooking = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.appointments
                WHERE id = ? AND customer_id = ?
                  AND (case_episode_id IS NULL OR ?::uuid IS NULL OR case_episode_id = ?)
                """, Integer.class, bookingId, customerId, caseId, caseId);
            if (validBooking == null || validBooking == 0) {
                throw bad("NOTE_BOOKING_INVALID", "The selected booking is not linked to this customer or case.");
            }
        }
        return new NoteLinks(caseId, sessionId, bookingId);
    }

    private void requireSameLinks(Map<String, Object> current, String scope, NoteLinks links) {
        if (!scope.equals(current.get("scope"))
            || !sameId(links.caseId(), current.get("caseEpisodeId"))
            || !sameId(links.sessionId(), current.get("therapySessionId"))
            || !sameId(links.bookingId(), current.get("relatedBookingId"))) {
            throw bad("NOTE_LINK_IMMUTABLE",
                "A note's customer, case, session, and booking links cannot be changed after creation.");
        }
    }

    private boolean isAssignedCase(UUID caseId, UUID userId) {
        Integer assigned = jdbc.queryForObject("""
            SELECT count(*)
            FROM auralife.case_assignment_history cah
            JOIN auralife.healers h ON h.id = cah.healer_id
            WHERE cah.case_episode_id = ? AND h.user_id = ? AND cah.unassigned_at IS NULL
            """, Integer.class, caseId, userId);
        return assigned != null && assigned > 0;
    }

    private void requireCaseOwnership(UUID customerId, UUID caseId) {
        Integer ownsCase = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.case_episodes WHERE id = ? AND customer_id = ?
            """, Integer.class, caseId, customerId);
        if (ownsCase == null || ownsCase == 0) {
            throw bad("NOTE_CASE_INVALID", "The selected case does not belong to this customer.");
        }
    }

    private void requireActiveCategory(UUID categoryId) {
        Integer active = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.customer_note_categories WHERE id = ? AND active = true
            """, Integer.class, categoryId);
        if (active == null || active == 0) {
            throw bad("NOTE_CATEGORY_INVALID", "Select an active note category.");
        }
    }

    private void requireCustomerSafeCategory(UUID categoryId) {
        String category = jdbc.query("""
            SELECT name FROM auralife.customer_note_categories WHERE id = ?
            """, rs -> rs.next() ? rs.getString(1) : null, categoryId);
        if ("Healer Observation".equals(category) || "Administrative Notes".equals(category)) {
            throw bad("NOTE_CATEGORY_PRIVATE",
                "Healer observations and administrative notes must remain internal.");
        }
    }

    private UUID customerIdForUser(UUID userId) {
        UUID customerId = jdbc.query("""
            SELECT id FROM auralife.customers WHERE user_id = ?
            """, rs -> rs.next() ? rs.getObject(1, UUID.class) : null, userId);
        if (customerId == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "CUSTOMER_PROFILE_REQUIRED",
                "A customer account is required to access shared notes.");
        }
        return customerId;
    }

    private void requireCustomer(UUID customerId) {
        Integer exists = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.customers WHERE id = ?
            """, Integer.class, customerId);
        if (exists == null || exists == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CUSTOMER_NOT_FOUND", "Customer was not found.");
        }
    }

    private Map<String, Object> findNote(UUID customerId, UUID noteId) {
        Map<String, Object> note = jdbc.query(NOTE_SELECT + """
             WHERE cn.customer_id = ? AND cn.id = ?
            """, rs -> rs.next() ? noteRow(rs) : null, customerId, noteId);
        if (note == null) throw notFound();
        return note;
    }

    private Map<String, Object> lockNote(UUID customerId, UUID noteId) {
        Map<String, Object> result = jdbc.query("""
            SELECT cn.id, cn.note_scope, cn.case_episode_id, cn.therapy_session_id,
                   cn.related_booking_id, cn.archived_at, cn.entry_type, cn.approval_status
            FROM auralife.case_notes cn
            WHERE cn.customer_id = ? AND cn.id = ? AND cn.is_current = true
            FOR UPDATE
            """, rs -> {
            if (!rs.next()) return null;
            Map<String, Object> rowData = new LinkedHashMap<>();
            rowData.put("id", rs.getObject("id", UUID.class));
            rowData.put("scope", rs.getString("note_scope"));
            rowData.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
            rowData.put("therapySessionId", rs.getObject("therapy_session_id", UUID.class));
            rowData.put("relatedBookingId", rs.getObject("related_booking_id", UUID.class));
            rowData.put("archivedAt", rs.getObject("archived_at", java.time.OffsetDateTime.class));
            rowData.put("entryType", rs.getString("entry_type"));
            rowData.put("approvalStatus", rs.getString("approval_status"));
            return rowData;
        }, customerId, noteId);
        if (result == null) throw notFound();
        return result;
    }

    private void requireNoteOwnership(UUID customerId, UUID noteId) {
        Integer exists = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.case_notes WHERE customer_id = ? AND id = ?
            """, Integer.class, customerId, noteId);
        if (exists == null || exists == 0) throw notFound();
    }

    private void recordHistory(UUID noteId, UUID actorId, String action) {
        jdbc.update("""
            INSERT INTO auralife.customer_note_history(
                note_id, revision, action, actor_id, snapshot, recorded_at
            )
            SELECT id, note_revision, ?, ?, jsonb_build_object(
                'title', title,
                'categoryId', category_id,
                'content', content,
                'scope', note_scope,
                'caseEpisodeId', case_episode_id,
                'therapySessionId', therapy_session_id,
                'relatedBookingId', related_booking_id,
                'visibility', CASE
                    WHEN shared_with_customer AND customer_visibility_approved THEN 'SHARED'
                    ELSE 'INTERNAL'
                END,
                'priority', priority,
                'archivedAt', archived_at
            ), now()
            FROM auralife.case_notes WHERE id = ?
            """, action, actorId, noteId);
    }

    private Map<String, Object> category(UUID categoryId) {
        Map<String, Object> result = jdbc.query("""
            SELECT id, name, active, created_at, updated_at
            FROM auralife.customer_note_categories WHERE id = ?
            """, rs -> {
            if (!rs.next()) return null;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", rs.getObject("id", UUID.class));
            item.put("name", rs.getString("name"));
            item.put("active", rs.getBoolean("active"));
            item.put("createdAt", rs.getObject("created_at", java.time.OffsetDateTime.class));
            item.put("updatedAt", rs.getObject("updated_at", java.time.OffsetDateTime.class));
            return item;
        }, categoryId);
        if (result == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOTE_CATEGORY_NOT_FOUND",
                "Note category was not found.");
        }
        return result;
    }

    private Map<String, Object> noteRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", rs.getObject("id", UUID.class));
        item.put("customerId", rs.getObject("customer_id", UUID.class));
        item.put("scope", rs.getString("note_scope"));
        item.put("title", rs.getString("title"));
        item.put("categoryId", rs.getObject("category_id", UUID.class));
        item.put("category", rs.getString("category"));
        item.put("content", rs.getString("content"));
        item.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
        item.put("caseRef", rs.getString("case_ref"));
        item.put("therapySessionId", rs.getObject("therapy_session_id", UUID.class));
        item.put("relatedBookingId", rs.getObject("related_booking_id", UUID.class));
        item.put("bookingReference", rs.getString("booking_reference"));
        item.put("createdById", rs.getObject("author_id", UUID.class));
        item.put("createdBy", rs.getString("created_by"));
        item.put("createdAt", rs.getObject("created_at", java.time.OffsetDateTime.class));
        item.put("updatedAt", rs.getObject("updated_at", java.time.OffsetDateTime.class));
        item.put("modifiedBy", rs.getObject("modified_by", UUID.class));
        item.put("modifiedByName", rs.getString("modified_by_name"));
        item.put("revision", rs.getInt("note_revision"));
        item.put("visibility", rs.getBoolean("shared_with_customer")
            && rs.getBoolean("customer_visibility_approved") ? "SHARED" : "INTERNAL");
        item.put("priority", rs.getString("priority"));
        item.put("archivedAt", rs.getObject("archived_at", java.time.OffsetDateTime.class));
        return item;
    }

    private static boolean sameId(UUID expected, Object actual) {
        return expected == null ? actual == null : expected.equals(actual);
    }

    private static void requireOneOf(String value, String... allowed) {
        for (String item : allowed) if (item.equals(value)) return;
        throw bad("NOTE_FILTER_INVALID", "One of the note filters is invalid.");
    }

    private static ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOTE_NOT_FOUND", "Note was not found.");
    }

    private record NoteLinks(UUID caseId, UUID sessionId, UUID bookingId) {}
}
