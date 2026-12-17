package com.auralife.api.service;

import com.auralife.api.dto.HealerManagementRequest;
import com.auralife.api.exception.ApiException;
import java.io.IOException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.LocalTime;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import com.auralife.api.time.IndiaTime;

@Service
public class HealerManagementService {
    private static final String PROFILE_SELECT = """
        SELECT h.id,h.healer_code,h.user_id,h.full_name,h.display_name,h.biography,h.timezone,h.active,
               h.profile_photo_url,h.professional_designation,h.approved_qualifications,
               h.qualifications_verified,h.languages_supported,h.session_format,
               h.date_of_birth,h.gender,h.mobile_number,h.whatsapp_number,h.personal_email,
               h.preferred_language,
               h.practitioner_type,h.certifications,h.experience_years,h.areas_of_practice,
               h.profile_description,h.distance_healing,h.in_person_healing,
               h.supported_session_types,h.default_session_duration,h.max_daily_sessions,
               h.created_at,h.updated_at,u.email AS login_email,u.status AS account_status,
               u.created_at AS account_created_at,u.last_login_at,
               (SELECT count(DISTINCT cah.case_episode_id)
                FROM auralife.case_assignment_history cah
                WHERE cah.healer_id=h.id AND cah.unassigned_at IS NULL
                  AND cah.status IN ('PENDING','ACTIVE')) AS assigned_case_count
        FROM auralife.healers h
        JOIN auralife.users u ON u.id=h.user_id
        """;
    private static final List<String> DOCUMENT_CATEGORIES = List.of(
        "IDENTITY", "QUALIFICATION", "CERTIFICATION", "TRAINING", "AGREEMENT", "OTHER");
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final AuditTrailService audit;
    private final BookingAvailabilityService availabilityService;

    public HealerManagementService(JdbcTemplate jdbc, PasswordEncoder passwordEncoder,
        AuditTrailService audit, BookingAvailabilityService availabilityService) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.availabilityService = availabilityService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> dashboard() {
        LocalDate today = LocalDate.now(IndiaTime.ZONE);
        OffsetDateTime start = today.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        OffsetDateTime end = today.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        Map<String, Object> summary = jdbc.queryForMap("""
            SELECT count(*) AS total_healers,
                   count(*) FILTER (WHERE h.active AND u.status='ACTIVE') AS active_healers,
                   count(*) FILTER (WHERE NOT h.active OR u.status<>'ACTIVE') AS inactive_healers,
                   count(*) FILTER (WHERE u.status='PENDING_ACTIVATION') AS pending_approval,
                   (SELECT count(DISTINCT cah.case_episode_id)
                    FROM auralife.case_assignment_history cah
                    JOIN auralife.case_episodes ce ON ce.id=cah.case_episode_id
                    WHERE cah.unassigned_at IS NULL AND cah.status='ACTIVE'
                      AND ce.status='ACTIVE') AS assigned_active_cases,
                   (SELECT count(*) FROM auralife.appointments a
                    WHERE a.status IN ('CONFIRMED','RESCHEDULED')
                      AND a.scheduled_start_at>=? AND a.scheduled_start_at<?)
                    AS todays_scheduled_sessions
            FROM auralife.healers h
            JOIN auralife.users u ON u.id=h.user_id
            """, start, end);
        List<Map<String, Object>> activeHealers = jdbc.queryForList("""
            SELECT h.id,h.default_session_duration
            FROM auralife.healers h JOIN auralife.users u ON u.id=h.user_id
            WHERE h.active=true AND u.status='ACTIVE'
            """);
        long available = activeHealers.stream()
            .filter(healer -> hasAvailableSlot(
                (UUID) healer.get("id"),
                ((Number) healer.get("default_session_duration")).intValue(),
                today
            )).count();
        summary.put("currently_available", available);
        summary.put("currently_unavailable", activeHealers.size() - available);
        return summary;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> directory(String search, String status, String sessionFormat,
        String language, Integer minExperience, String qualification, Boolean available,
        Integer minAssignedCases) {
        if (StringUtils.hasText(status)
            && !List.of("ACTIVE", "INACTIVE").contains(status.trim().toUpperCase(java.util.Locale.ROOT))) {
            throw bad("INVALID_HEALER_STATUS_FILTER", "Status filter must be ACTIVE or INACTIVE.");
        }
        if (StringUtils.hasText(sessionFormat)
            && !List.of("DISTANCE", "IN_PERSON").contains(
                sessionFormat.trim().toUpperCase(java.util.Locale.ROOT))) {
            throw bad("INVALID_HEALER_SESSION_FORMAT", "Choose DISTANCE or IN_PERSON.");
        }
        if (minExperience != null && (minExperience < 0 || minExperience > 80)) {
            throw bad("INVALID_HEALER_EXPERIENCE_FILTER", "Experience filter must be between 0 and 80 years.");
        }
        if (minAssignedCases != null && minAssignedCases < 0) {
            throw bad("INVALID_HEALER_CASE_COUNT_FILTER", "Assigned case count cannot be negative.");
        }
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (StringUtils.hasText(search)) {
            where.append("""
                 AND (h.display_name ILIKE ? OR h.full_name ILIKE ? OR h.healer_code ILIKE ?
                      OR h.id::text ILIKE ? OR COALESCE(h.mobile_number,'') ILIKE ?
                      OR COALESCE(h.personal_email,'') ILIKE ? OR u.email ILIKE ?)
                """);
            String term = "%" + search.trim() + "%";
            for (int index = 0; index < 7; index++) args.add(term);
        }
        String normalizedStatus = status == null ? "" : status.trim().toUpperCase(java.util.Locale.ROOT);
        if ("ACTIVE".equals(normalizedStatus)) {
            where.append(" AND h.active=true AND u.status='ACTIVE' ");
        } else if ("INACTIVE".equals(normalizedStatus)) {
            where.append(" AND (h.active=false OR u.status<>'ACTIVE') ");
        }
        if (StringUtils.hasText(sessionFormat)) {
            where.append(" AND h.supported_session_types ILIKE ? ");
            args.add("%" + sessionFormat.trim() + "%");
        }
        if (StringUtils.hasText(language)) {
            where.append(" AND (h.preferred_language ILIKE ? OR array_to_string(h.languages_supported, ',') ILIKE ?) ");
            args.add("%" + language.trim() + "%");
            args.add("%" + language.trim() + "%");
        }
        if (minExperience != null) {
            where.append(" AND h.experience_years>=? ");
            args.add(minExperience);
        }
        if (StringUtils.hasText(qualification)) {
            where.append(" AND array_to_string(h.approved_qualifications, ',') ILIKE ? ");
            args.add("%" + qualification.trim() + "%");
        }
        if (minAssignedCases != null && minAssignedCases >= 0) {
            where.append("""
                 AND (SELECT count(DISTINCT cah.case_episode_id)
                      FROM auralife.case_assignment_history cah
                      WHERE cah.healer_id=h.id AND cah.unassigned_at IS NULL
                        AND cah.status IN ('PENDING','ACTIVE'))>=?
                """);
            args.add(minAssignedCases);
        }
        List<Map<String, Object>> items = jdbc.query(PROFILE_SELECT + where
                + " ORDER BY h.active DESC,h.display_name",
            (rs, row) -> profileRow(rs), args.toArray());
        LocalDate today = LocalDate.now(IndiaTime.ZONE);
        items.forEach(item -> item.put("currentlyAvailable", hasCurrentAvailability(item, today)));
        if (available != null) items.removeIf(item -> !available.equals(item.get("currentlyAvailable")));
        return Map.of("items", items);
    }

    @Transactional
    public Map<String, Object> create(HealerManagementRequest request, UUID actorId) {
        if (!StringUtils.hasText(request.initialPassword())
            || request.initialPassword().length() < 12
            || request.initialPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw bad("HEALER_PASSWORD_REQUIRED",
                "Set an initial password of 12 or more characters that uses at most 72 UTF-8 bytes.");
        }
        validateProfile(request);
        String email = request.email().trim();
        String normalizedEmail = email.toLowerCase(java.util.Locale.ROOT);
        if (Boolean.TRUE.equals(jdbc.queryForObject(
            "SELECT EXISTS(SELECT 1 FROM auralife.users WHERE email_normalized=?)",
            Boolean.class, normalizedEmail))) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_REGISTERED",
                "An account with this email already exists.");
        }
        UUID userId;
        UUID healerId;
        try {
            userId = jdbc.queryForObject("""
                INSERT INTO auralife.users(email,email_normalized,password_hash,status)
                VALUES (?,?,?,'PENDING_ACTIVATION') RETURNING id
                """, UUID.class, email, normalizedEmail,
                passwordEncoder.encode(request.initialPassword()));
            Integer roleRows = jdbc.update("""
                INSERT INTO auralife.user_roles(user_id,role_id)
                SELECT ?,id FROM auralife.roles WHERE code='HEALER'
                """, userId);
            if (roleRows == null || roleRows != 1) {
                throw new ApiException(HttpStatus.CONFLICT, "HEALER_ROLE_NOT_CONFIGURED",
                    "The HEALER role is not configured.");
            }
            healerId = insertHealer(userId, request);
        } catch (DataIntegrityViolationException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "HEALER_ACCOUNT_CONFLICT",
                "The healer account could not be created because the email is already in use.");
        }
        Map<String, Object> created = profile(healerId);
        audit.record(actorId, "HEALER_CREATED", "HEALER", healerId, Map.of(),
            Map.of("healerCode", created.get("healerCode"), "accountUserId", userId),
            null, "SUCCESS", null, null, null);
        return created;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> profile(UUID healerId) {
        Map<String, Object> result = jdbc.query(PROFILE_SELECT + " WHERE h.id=?",
                (rs, row) -> profileRow(rs), healerId)
            .stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "HEALER_NOT_FOUND",
                "The healer profile was not found."));
        result.put("currentlyAvailable", hasCurrentAvailability(result,
            LocalDate.now(IndiaTime.ZONE)));
        result.put("performance", performance(healerId));
        result.put("assignments", jdbc.queryForList("""
            SELECT cah.id AS assignment_id,cah.case_episode_id AS case_id,ce.case_ref,
                   ce.title AS case_title,ce.status AS case_status,c.id AS customer_id,
                   c.full_name AS customer_name,cah.assigned_at,cah.start_date,cah.end_date,
                   cah.status AS assignment_status,cah.reason,cah.assignment_notes,
                   cah.assigned_by
            FROM auralife.case_assignment_history cah
            JOIN auralife.case_episodes ce ON ce.id=cah.case_episode_id
            JOIN auralife.customers c ON c.id=ce.customer_id
            WHERE cah.healer_id=?
            ORDER BY cah.assigned_at DESC
            LIMIT 200
            """, healerId));
        result.put("bookings", jdbc.queryForList("""
            SELECT a.id,a.booking_reference,a.customer_id,c.full_name AS customer_name,
                   a.case_episode_id AS case_id,ce.case_ref,a.status,a.booking_type,
                   a.session_type,a.scheduled_start_at,a.scheduled_end_at,a.duration_minutes,
                   ts.status AS session_status
            FROM auralife.appointments a
            JOIN auralife.customers c ON c.id=a.customer_id
            LEFT JOIN auralife.case_episodes ce ON ce.id=a.case_episode_id
            LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
            WHERE a.healer_id=?
            ORDER BY COALESCE(a.scheduled_start_at,a.requested_start_at) DESC
            LIMIT 200
            """, healerId));
        return result;
    }

    @Transactional
    public Map<String, Object> update(UUID healerId, HealerManagementRequest request,
        UUID actorId) {
        validateProfile(request);
        Map<String, Object> before = profile(healerId);
        UUID userId = (UUID) before.get("userId");
        String email = request.email().trim();
        String normalizedEmail = email.toLowerCase(java.util.Locale.ROOT);
        Boolean duplicate = jdbc.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM auralife.users
                         WHERE email_normalized=? AND id<>?)
            """, Boolean.class, normalizedEmail, userId);
        if (Boolean.TRUE.equals(duplicate)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_REGISTERED",
                "An account with this email already exists.");
        }
        updateHealer(healerId, request);
        jdbc.update("""
            UPDATE auralife.users SET email=?,email_normalized=?,updated_at=now()
            WHERE id=?
            """, email, normalizedEmail, userId);
        Map<String, Object> after = profile(healerId);
        audit.record(actorId, "HEALER_PROFILE_UPDATED", "HEALER", healerId,
            Map.of("displayName", before.get("displayName")),
            Map.of("displayName", after.get("displayName"),
                "designation", after.get("professionalDesignation")),
            null, "SUCCESS", null, null, null);
        return after;
    }

    @Transactional
    public Map<String, Object> updateStatus(UUID healerId, boolean active, UUID actorId) {
        Map<String, Object> before = jdbc.query(PROFILE_SELECT + " WHERE h.id=?",
                (rs, row) -> profileRow(rs), healerId)
            .stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "HEALER_NOT_FOUND",
                "The healer profile was not found."));
        jdbc.update("UPDATE auralife.healers SET active=?,updated_at=now() WHERE id=?",
            active, healerId);
        jdbc.update("""
            UPDATE auralife.users
            SET status=?,email_verified_at=CASE WHEN ?='ACTIVE'
                THEN COALESCE(email_verified_at,now()) ELSE email_verified_at END,
                updated_at=now()
            WHERE id=?
            """, active ? "ACTIVE" : "DISABLED", active ? "ACTIVE" : "DISABLED",
            before.get("userId"));
        audit.record(actorId, active ? "HEALER_ACTIVATED" : "HEALER_DEACTIVATED",
            "HEALER", healerId, Map.of("active", before.get("active")),
            Map.of("active", active), null, "SUCCESS", null, null, null);
        return profile(healerId);
    }

    @Transactional
    public Map<String, Object> resetPassword(UUID healerId, String password, UUID actorId) {
        if (password == null || password.length() < 12 || password.length() > 72
            || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw bad("INVALID_HEALER_PASSWORD",
                "The new password must be 12 or more characters and use at most 72 UTF-8 bytes.");
        }
        Map<String, Object> existing = jdbc.query(PROFILE_SELECT + " WHERE h.id=?",
                (rs, row) -> profileRow(rs), healerId)
            .stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "HEALER_NOT_FOUND",
                "The healer profile was not found."));
        UUID userId = (UUID) existing.get("userId");
        jdbc.update("""
            UPDATE auralife.users SET password_hash=?,updated_at=now() WHERE id=?
            """, passwordEncoder.encode(password), userId);
        jdbc.update("""
            UPDATE auralife.refresh_tokens SET revoked_at=now()
            WHERE user_id=? AND revoked_at IS NULL
            """, userId);
        audit.record(actorId, "HEALER_PASSWORD_RESET", "HEALER", healerId,
            Map.of(), Map.of("accountUserId", userId), null, "SUCCESS",
            null, null, null);
        return Map.of("updated", true);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> documents(UUID healerId) {
        requireHealer(healerId);
        return jdbc.query("""
            SELECT id,document_name,category,file_name,content_type,file_size,expires_on,
                   verification_status,verified_by,uploaded_by,uploaded_at,verified_at
            FROM auralife.healer_documents
            WHERE healer_id=?
            ORDER BY uploaded_at DESC
            """, (rs, row) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", rs.getObject("id", UUID.class));
            item.put("documentName", rs.getString("document_name"));
            item.put("category", rs.getString("category"));
            item.put("fileName", rs.getString("file_name"));
            item.put("contentType", rs.getString("content_type"));
            item.put("fileSize", rs.getLong("file_size"));
            item.put("expiresOn", rs.getObject("expires_on", LocalDate.class));
            item.put("verificationStatus", rs.getString("verification_status"));
            item.put("verifiedBy", rs.getObject("verified_by", UUID.class));
            item.put("uploadedBy", rs.getObject("uploaded_by", UUID.class));
            item.put("uploadedAt", rs.getObject("uploaded_at", OffsetDateTime.class));
            item.put("verifiedAt", rs.getObject("verified_at", OffsetDateTime.class));
            return item;
        }, healerId);
    }

    @Transactional
    public Map<String, Object> uploadDocument(UUID healerId, MultipartFile file,
        String documentName, String category, LocalDate expiresOn, UUID actorId) {
        requireHealer(healerId);
        if (file == null || file.isEmpty() || file.getSize() > 10 * 1024 * 1024) {
            throw bad("INVALID_HEALER_DOCUMENT", "Choose a document no larger than 10 MB.");
        }
        if (!StringUtils.hasText(documentName) || documentName.trim().length() > 255) {
            throw bad("INVALID_HEALER_DOCUMENT_NAME", "Enter a document name of at most 255 characters.");
        }
        String cleanCategory = category == null ? "" : category.trim().toUpperCase(java.util.Locale.ROOT);
        if (!DOCUMENT_CATEGORIES.contains(cleanCategory)) {
            throw bad("INVALID_HEALER_DOCUMENT_CATEGORY", "Choose a supported document category.");
        }
        String contentType = file.getContentType();
        if (contentType == null
            || !List.of("application/pdf", "image/jpeg", "image/png").contains(contentType)) {
            throw bad("INVALID_HEALER_DOCUMENT_TYPE", "Only PDF, JPEG, and PNG documents are accepted.");
        }
        String fileName = safeFileName(file.getOriginalFilename());
        byte[] fileData;
        try {
            fileData = file.getBytes();
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "HEALER_DOCUMENT_READ_FAILED",
                "The uploaded document could not be read.");
        }
        if (!matchesFileSignature(contentType, fileData)) {
            throw bad("INVALID_HEALER_DOCUMENT_CONTENT",
                "The document content does not match its declared file type.");
        }
        UUID documentId = jdbc.queryForObject("""
            INSERT INTO auralife.healer_documents(
                healer_id,document_name,category,file_name,content_type,file_size,file_data,
                expires_on,uploaded_by)
            VALUES (?,?,?,?,?,?,?,?,?) RETURNING id
            """, UUID.class, healerId, documentName.trim(), cleanCategory, fileName,
            contentType, fileData.length, fileData, expiresOn, actorId);
        audit.record(actorId, "HEALER_DOCUMENT_UPLOADED", "HEALER_DOCUMENT", documentId,
            Map.of(), Map.of("healerId", healerId, "category", cleanCategory),
            null, "SUCCESS", null, null, null);
        return documents(healerId).stream()
            .filter(document -> documentId.equals(document.get("id")))
            .findFirst().orElseThrow();
    }

    @Transactional
    public Map<String, Object> documentFile(UUID healerId, UUID documentId, UUID actorId) {
        Map<String, Object> file = jdbc.query("""
            SELECT file_name,file_data FROM auralife.healer_documents
            WHERE id=? AND healer_id=?
            """, (rs, row) -> {
            Map<String, Object> documentFile = new LinkedHashMap<>();
            documentFile.put("fileName", safeFileName(rs.getString("file_name")));
            documentFile.put("fileData", rs.getBytes("file_data"));
            return documentFile;
        }, documentId, healerId).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "HEALER_DOCUMENT_NOT_FOUND",
                "The healer document was not found."));
        audit.record(actorId, "HEALER_DOCUMENT_DOWNLOADED", "HEALER_DOCUMENT",
        documentId, Map.of(), Map.of("healerId", healerId),
        null, "SUCCESS", null, null, null);
        return file;
    }

    @Transactional
    public Map<String, Object> verifyDocument(UUID healerId, UUID documentId, String status,
        UUID actorId) {
        String normalized = status == null ? "" : status.trim().toUpperCase(java.util.Locale.ROOT);
        if (!List.of("VERIFIED", "REJECTED", "EXPIRED").contains(normalized)) {
            throw bad("INVALID_DOCUMENT_VERIFICATION_STATUS",
                "Document status must be VERIFIED, REJECTED, or EXPIRED.");
        }
        int updated = jdbc.update("""
            UPDATE auralife.healer_documents
            SET verification_status=?,verified_by=?,verified_at=now()
            WHERE id=? AND healer_id=?
            """, normalized, actorId, documentId, healerId);
        if (updated != 1) {
            throw new ApiException(HttpStatus.NOT_FOUND, "HEALER_DOCUMENT_NOT_FOUND",
                "The healer document was not found.");
        }
        jdbc.update("""
            UPDATE auralife.healers
            SET qualifications_verified=EXISTS (
                SELECT 1 FROM auralife.healer_documents
                WHERE healer_id=? AND category IN ('QUALIFICATION','CERTIFICATION')
                  AND verification_status='VERIFIED'
            ),updated_at=now()
            WHERE id=?
            """, healerId, healerId);
        audit.record(actorId, "HEALER_DOCUMENT_VERIFIED", "HEALER_DOCUMENT", documentId,
            Map.of(), Map.of("status", normalized, "healerId", healerId),
            null, "SUCCESS", null, null, null);
        return documents(healerId).stream()
            .filter(document -> documentId.equals(document.get("id")))
            .findFirst().orElseThrow();
    }

    private UUID insertHealer(UUID userId, HealerManagementRequest request) {
        return jdbc.queryForObject("""
            INSERT INTO auralife.healers(
                user_id,healer_code,full_name,display_name,biography,timezone,active,profile_photo_url,
                professional_designation,approved_qualifications,qualifications_verified,
                languages_supported,session_format,date_of_birth,gender,mobile_number,
                whatsapp_number,personal_email,preferred_language,practitioner_type,certifications,
                experience_years,areas_of_practice,profile_description,distance_healing,
                in_person_healing,supported_session_types,default_session_duration,
                max_daily_sessions)
            VALUES (?, 'ALH-'||upper(substr(replace(gen_random_uuid()::text,'-',''),1,12)),
                ?,?,?,?,false,?,?,string_to_array(NULLIF(?,'') ,','),false,
                string_to_array(NULLIF(?,'') ,','),?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            RETURNING id
            """, UUID.class, userId, request.fullName().trim(), displayName(request),
            blankToNull(request.biography()),
            IndiaTime.ZONE_ID, blankToNull(request.profilePhotoUrl()),
            blankToNull(request.designation()), csv(request.qualifications()),
            csv(request.languagesSupported()), legacySessionFormat(request), request.dateOfBirth(),
            blankToNull(request.gender()), blankToNull(request.mobileNumber()),
            blankToNull(request.whatsappNumber()), blankToNull(request.personalEmail()),
            blankToNull(request.preferredLanguage()),
            blankToNull(request.practitionerType()), blankToNull(request.certifications()),
            request.experienceYears(), blankToNull(request.areasOfPractice()),
            blankToNull(request.profileDescription()), request.distanceHealing(),
            request.inPersonHealing(), sessionTypes(request), request.defaultSessionDuration(),
            request.maxDailySessions());
    }

    private void updateHealer(UUID healerId, HealerManagementRequest request) {
        jdbc.update("""
            UPDATE auralife.healers
            SET full_name=?,display_name=?,biography=?,profile_photo_url=?,professional_designation=?,
                approved_qualifications=string_to_array(NULLIF(?,'') ,','),
                languages_supported=string_to_array(NULLIF(?,'') ,','),
                session_format=?,date_of_birth=?,gender=?,mobile_number=?,whatsapp_number=?,
                personal_email=?,
                preferred_language=?,practitioner_type=?,certifications=?,experience_years=?,
                areas_of_practice=?,profile_description=?,distance_healing=?,in_person_healing=?,
                supported_session_types=?,default_session_duration=?,max_daily_sessions=?,
                updated_at=now()
            WHERE id=?
            """, request.fullName().trim(), displayName(request), blankToNull(request.biography()),
            blankToNull(request.profilePhotoUrl()), blankToNull(request.designation()),
            csv(request.qualifications()), csv(request.languagesSupported()),
            legacySessionFormat(request), request.dateOfBirth(), blankToNull(request.gender()),
            blankToNull(request.mobileNumber()), blankToNull(request.whatsappNumber()),
            blankToNull(request.personalEmail()), blankToNull(request.preferredLanguage()),
            blankToNull(request.practitionerType()),
            blankToNull(request.certifications()), request.experienceYears(),
            blankToNull(request.areasOfPractice()), blankToNull(request.profileDescription()),
            request.distanceHealing(), request.inPersonHealing(), sessionTypes(request),
            request.defaultSessionDuration(), request.maxDailySessions(), healerId);
    }

    private Map<String, Object> profileRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", rs.getObject("id", UUID.class));
        item.put("healerCode", rs.getString("healer_code"));
        item.put("userId", rs.getObject("user_id", UUID.class));
        item.put("fullName", rs.getString("full_name"));
        item.put("displayName", rs.getString("display_name"));
        item.put("biography", rs.getString("biography"));
        item.put("timezone", rs.getString("timezone"));
        item.put("active", rs.getBoolean("active"));
        item.put("profilePhotoUrl", rs.getString("profile_photo_url"));
        item.put("professionalDesignation", rs.getString("professional_designation"));
        item.put("qualifications", arrayText(rs.getArray("approved_qualifications")));
        item.put("qualificationsVerified", rs.getBoolean("qualifications_verified"));
        item.put("languagesSupported", arrayText(rs.getArray("languages_supported")));
        item.put("sessionFormat", rs.getString("session_format"));
        item.put("dateOfBirth", rs.getObject("date_of_birth", LocalDate.class));
        item.put("gender", rs.getString("gender"));
        item.put("mobileNumber", rs.getString("mobile_number"));
        item.put("whatsappNumber", rs.getString("whatsapp_number"));
        item.put("personalEmail", rs.getString("personal_email"));
        item.put("preferredLanguage", rs.getString("preferred_language"));
        item.put("loginEmail", rs.getString("login_email"));
        item.put("practitionerType", rs.getString("practitioner_type"));
        item.put("certifications", rs.getString("certifications"));
        item.put("experienceYears", rs.getInt("experience_years"));
        item.put("areasOfPractice", rs.getString("areas_of_practice"));
        item.put("profileDescription", rs.getString("profile_description"));
        item.put("distanceHealing", rs.getBoolean("distance_healing"));
        item.put("inPersonHealing", rs.getBoolean("in_person_healing"));
        item.put("supportedSessionTypes", rs.getString("supported_session_types"));
        item.put("defaultSessionDuration", rs.getInt("default_session_duration"));
        item.put("maxDailySessions", rs.getInt("max_daily_sessions"));
        item.put("accountStatus", rs.getString("account_status"));
        item.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
        item.put("accountCreatedAt", rs.getObject("account_created_at", OffsetDateTime.class));
        item.put("lastLoginAt", rs.getObject("last_login_at", OffsetDateTime.class));
        item.put("assignedCaseCount", rs.getLong("assigned_case_count"));
        return item;
    }

    private Map<String, Object> performance(UUID healerId) {
        Map<String, Object> metrics = jdbc.queryForMap("""
            SELECT
              (SELECT count(DISTINCT cah.case_episode_id)
               FROM auralife.case_assignment_history cah
               WHERE cah.healer_id=? AND cah.unassigned_at IS NULL
                 AND cah.status IN ('PENDING','ACTIVE')) AS total_assigned_cases,
              (SELECT count(DISTINCT cah.case_episode_id)
               FROM auralife.case_assignment_history cah
               JOIN auralife.case_episodes ce ON ce.id=cah.case_episode_id
               WHERE cah.healer_id=? AND cah.unassigned_at IS NULL
                 AND cah.status='ACTIVE' AND ce.status='ACTIVE') AS active_cases,
              (SELECT count(*) FROM auralife.therapy_sessions ts
               JOIN auralife.appointments a ON a.id=ts.appointment_id
               WHERE a.healer_id=? AND ts.status='COMPLETED') AS completed_sessions,
              (SELECT count(*) FROM auralife.appointments a
               WHERE a.healer_id=? AND a.status IN ('CONFIRMED','RESCHEDULED')
                 AND a.scheduled_start_at>now()) AS upcoming_sessions,
              (SELECT count(*) FROM auralife.appointment_attendance_records ar
               WHERE ar.healer_id=? AND ar.attendance_status='CUSTOMER_NO_SHOW')
                AS customer_no_show_count,
              (SELECT count(*) FROM auralife.appointment_schedule_change_history sh
               JOIN auralife.appointments a ON a.id=sh.appointment_id
               WHERE a.healer_id=?) AS rescheduling_count,
              (SELECT count(*) FROM auralife.appointments a
               WHERE a.healer_id=? AND a.status IN ('COMPLETED','NO_SHOW')) AS eligible_sessions,
              (SELECT count(*) FROM auralife.appointments a
               WHERE a.healer_id=? AND a.status='COMPLETED') AS completed_bookings
            """, healerId, healerId, healerId, healerId, healerId, healerId, healerId, healerId);
        long eligible = ((Number) metrics.get("eligible_sessions")).longValue();
        long completed = ((Number) metrics.get("completed_bookings")).longValue();
        metrics.put("session_completion_rate",
            eligible == 0 ? 0 : Math.round(completed * 1000.0 / eligible) / 10.0);
        metrics.remove("eligible_sessions");
        metrics.remove("completed_bookings");
        return metrics;
    }

    private void validateProfile(HealerManagementRequest request) {
        if (request.dateOfBirth() != null && request.dateOfBirth().isAfter(LocalDate.now())) {
            throw bad("INVALID_HEALER_DATE_OF_BIRTH", "Date of birth cannot be in the future.");
        }
        if (!request.distanceHealing() && !request.inPersonHealing()) {
            throw bad("HEALER_SESSION_FORMAT_REQUIRED",
                "Select at least one supported session format.");
        }
    }

    private boolean hasAvailableSlot(UUID healerId, int durationMinutes, LocalDate date) {
        OffsetDateTime now = OffsetDateTime.now(IndiaTime.ZONE);
        return availabilityService.availability(healerId, date, date).stream()
            .filter(day -> day.active() && day.remainingCapacity() > 0)
            .flatMap(day -> day.timeSlots().stream())
            .map(LocalTime::parse)
            .filter(time -> date.atTime(time).atZone(IndiaTime.ZONE).toOffsetDateTime().isAfter(now))
            .anyMatch(time -> availabilityService.validateBookingSlot(
                healerId,
                date.atTime(time).atZone(IndiaTime.ZONE).toOffsetDateTime(),
                durationMinutes,
                null
            ));
    }

    private boolean hasCurrentAvailability(Map<String, Object> profile, LocalDate date) {
        if (!Boolean.TRUE.equals(profile.get("active"))
            || !"ACTIVE".equals(profile.get("accountStatus"))) return false;
        return hasAvailableSlot((UUID) profile.get("id"),
            ((Number) profile.get("defaultSessionDuration")).intValue(), date);
    }

    private void requireHealer(UUID healerId) {
        if (!Boolean.TRUE.equals(jdbc.queryForObject(
            "SELECT EXISTS(SELECT 1 FROM auralife.healers WHERE id=?)",
            Boolean.class, healerId))) {
            throw new ApiException(HttpStatus.NOT_FOUND, "HEALER_NOT_FOUND",
                "The healer profile was not found.");
        }
    }

    private String arrayText(java.sql.Array array) throws java.sql.SQLException {
        if (array == null) return "";
        Object value = array.getArray();
        if (value instanceof Object[] values) {
            return java.util.Arrays.stream(values).map(String::valueOf)
                .collect(java.util.stream.Collectors.joining(", "));
        }
        return "";
    }

    private String displayName(HealerManagementRequest request) {
        return StringUtils.hasText(request.professionalDisplayName())
            ? request.professionalDisplayName().trim() : request.fullName().trim();
    }

    private String legacySessionFormat(HealerManagementRequest request) {
        if (request.distanceHealing() && request.inPersonHealing()) return "BOTH";
        return request.inPersonHealing() ? "IN_PERSON" : "DISTANCE";
    }

    private String sessionTypes(HealerManagementRequest request) {
        if (StringUtils.hasText(request.supportedSessionTypes())) {
            return request.supportedSessionTypes().trim();
        }
        if (request.distanceHealing() && request.inPersonHealing()) return "DISTANCE,IN_PERSON";
        return request.inPersonHealing() ? "IN_PERSON" : "DISTANCE";
    }

    private String csv(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s*,\\s*", ",");
    }

    private String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private String safeFileName(String fileName) {
        String safe = fileName == null ? "healer-document" : fileName
            .replaceAll("[\\r\\n\\\\/\";]", "_").trim();
        if (safe.isBlank()) return "healer-document";
        return safe.length() > 200 ? safe.substring(0, 200) : safe;
    }

    private boolean matchesFileSignature(String contentType, byte[] data) {
        return switch (contentType) {
            case "application/pdf" -> data.length >= 5
                && data[0] == '%' && data[1] == 'P' && data[2] == 'D'
                && data[3] == 'F' && data[4] == '-';
            case "image/png" -> data.length >= 8
                && (data[0] & 0xff) == 0x89 && data[1] == 'P' && data[2] == 'N'
                && data[3] == 'G' && (data[4] & 0xff) == 0x0d
                && (data[5] & 0xff) == 0x0a && (data[6] & 0xff) == 0x1a
                && (data[7] & 0xff) == 0x0a;
            case "image/jpeg" -> data.length >= 3
                && (data[0] & 0xff) == 0xff && (data[1] & 0xff) == 0xd8
                && (data[2] & 0xff) == 0xff;
            default -> false;
        };
    }

    private ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }
}
