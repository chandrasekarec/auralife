package com.auralife.api.service;

import com.auralife.api.dto.ClinicalDocumentationRequest;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.HealerRepository;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
public class ClinicalDocumentationService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final HealerRepository healers;
    private final AuditTrailService audit;
    private final AdminWorkspaceService workspace;
    private final LocalWhisperTranscriptionService whisper;

    public ClinicalDocumentationService(JdbcTemplate jdbc, ObjectMapper mapper,
        HealerRepository healers, AuditTrailService audit,
        AdminWorkspaceService workspace, LocalWhisperTranscriptionService whisper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.healers = healers;
        this.audit = audit;
        this.workspace = workspace;
        this.whisper = whisper;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> healerCase(UUID userId, UUID caseId) {
        requireAssignedCase(userId, caseId);
        Map<String, Object> detail = detail(caseId);
        detail.put("documents", workspace.healerDocuments(userId).stream()
            .filter(document -> caseId.equals(document.get("caseEpisodeId")))
            .toList());
        return detail;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> reviewCase(UUID caseId) {
        requireCase(caseId);
        return detail(caseId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> reportSource(UUID caseId) {
        requireCase(caseId);
        return detail(caseId);
    }

    @Transactional
    public Map<String, Object> saveAssessment(UUID userId, UUID caseId,
        ClinicalDocumentationRequest request) {
        requireAssignedCase(userId, caseId);
        return saveRecord(caseId, null, "INITIAL_ASSESSMENT", userId, request);
    }

    @Transactional
    public Map<String, Object> saveSession(UUID userId, UUID caseId, UUID sessionId,
        ClinicalDocumentationRequest request) {
        requireAssignedCase(userId, caseId);
        validateSession(caseId, sessionId);
        return saveRecord(caseId, sessionId, "SESSION_NOTE", userId, request);
    }

    @Transactional
    public Map<String, Object> saveProgress(UUID userId, UUID caseId,
        ClinicalDocumentationRequest request) {
        requireAssignedCase(userId, caseId);
        return saveRecord(caseId, null, "PROGRESS_SUMMARY", userId, request);
    }

    @Transactional
    public Map<String, Object> approve(UUID caseId, UUID recordId, UUID actorId) {
        requireCase(caseId);
        Map<String, Object> record = jdbc.query("""
            SELECT id,status,payload::text FROM auralife.clinical_documentation_records
            WHERE id=? AND case_episode_id=? AND is_current=true
            """, (rs, row) -> recordIdentity(rs), recordId, caseId)
            .stream().findFirst().orElseThrow(() ->
                bad("CLINICAL_DOCUMENT_NOT_FOUND", "The current clinical document was not found."));
        if (!"PENDING_REVIEW".equals(record.get("status"))) {
            throw bad("CLINICAL_DOCUMENT_NOT_SUBMITTED",
                "Only a document submitted for review can be approved.");
        }
        jdbc.update("""
            UPDATE auralife.clinical_documentation_records
            SET status='APPROVED', approved_by=?, approved_at=now(), updated_at=now()
            WHERE id=? AND is_current=true
            """, actorId, recordId);
        audit.record(actorId, "CLINICAL_DOCUMENT_APPROVED", "CLINICAL_DOCUMENTATION",
            recordId, Map.of("status", "PENDING_REVIEW"),
            Map.of("status", "APPROVED", "caseId", caseId), null, "SUCCESS",
            null, null, null);
        return detail(caseId);
    }

    @Transactional
    public Map<String, Object> transcribe(UUID userId, UUID caseId, UUID sessionId,
        String language, boolean consentAccepted, MultipartFile audio) {
        requireAssignedCase(userId, caseId);
        if (sessionId != null) validateSession(caseId, sessionId);
        String lang = language == null ? "EN" : language.trim().toUpperCase(Locale.ROOT);
        if (!List.of("EN", "TA", "HI").contains(lang)) {
            throw bad("VOICE_LANGUAGE_INVALID", "Choose English, Tamil or Hindi.");
        }
        String whisperLanguage = switch (lang) {
            case "TA" -> "ta";
            case "HI" -> "hi";
            default -> "en";
        };
        var transcription = whisper.transcribe(audio, whisperLanguage);
        if (consentAccepted) {
            try {
                Integer retentionDays = jdbc.queryForObject("""
                    SELECT COALESCE(
                      NULLIF(regexp_replace(value, '[^0-9]', '', 'g'), '')::integer,
                      30
                    )
                    FROM auralife.practice_settings
                    WHERE key='clinical_voice_retention_days'
                    """, Integer.class);
                byte[] bytes = audio.getBytes();
                String contentType = audio.getContentType() == null
                    ? "audio/webm" : audio.getContentType().split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
                jdbc.update("""
                    INSERT INTO auralife.clinical_voice_recordings(
                        case_episode_id, therapy_session_id, recorded_by, language,
                        audio_data, audio_content_type, consent_accepted, retention_until)
                    VALUES (?, ?, ?, ?, ?, ?, true, now() + (? * interval '1 day'))
                    """, caseId, sessionId, userId, lang, bytes, contentType,
                    Math.max(1, Math.min(retentionDays == null ? 30 : retentionDays, 365)));
            } catch (IOException ex) {
                throw bad("VOICE_AUDIO_UNREADABLE", "The voice recording could not be read.");
            }
        }
        return Map.of("text", transcription.transcript(), "provider", transcription.provider(),
            "language", lang, "originalRecordingRetained", consentAccepted);
    }

    @Transactional
    public UUID uploadDocument(UUID userId, UUID caseId, UUID sessionId,
        MultipartFile file, String title, String category, String description,
        String documentDate, boolean sharedWithCustomer) {
        requireAssignedCase(userId, caseId);
        UUID customerId = jdbc.queryForObject("""
            SELECT customer_id FROM auralife.case_episodes WHERE id=?
            """, UUID.class, caseId);
        return workspace.uploadCaseDocument(customerId, caseId, sessionId, null,
            userId, file, title, category, description, documentDate, sharedWithCustomer);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> document(UUID userId, UUID documentId) {
        return workspace.healerDocument(userId, documentId);
    }

    @Transactional(readOnly = true)
    public byte[] reportPdf(UUID userId, UUID caseId, String reportType, UUID sessionId) {
        requireAssignedCase(userId, caseId);
        return report(caseId, reportType, sessionId);
    }

    @Transactional(readOnly = true)
    public byte[] reviewReportPdf(UUID caseId, String reportType, UUID sessionId) {
        requireCase(caseId);
        return report(caseId, reportType, sessionId);
    }

    @Scheduled(cron = "0 30 2 * * *")
    @Transactional
    public void purgeExpiredVoiceRecordings() {
        jdbc.update("""
            DELETE FROM auralife.clinical_voice_recordings
            WHERE retention_until < now()
            """);
    }

    private Map<String, Object> saveRecord(UUID caseId, UUID sessionId,
        String entryType, UUID actorId, ClinicalDocumentationRequest request) {
        if (!List.of("DRAFT", "PENDING_REVIEW").contains(request.status())) {
            throw bad("CLINICAL_DOCUMENT_STATUS_INVALID", "Use DRAFT or PENDING_REVIEW.");
        }
        Map<String, Object> current = currentRecord(caseId, sessionId, entryType);
        if (current != null && !"DRAFT".equals(current.get("status"))
            && !StringUtils.hasText(request.correctionReason())) {
            throw bad("CORRECTION_REASON_REQUIRED",
                "A correction reason is required when changing a submitted or approved document.");
        }
        if (current != null) {
            jdbc.update("""
                UPDATE auralife.clinical_documentation_records
                SET is_current=false, updated_at=now()
                WHERE id=? AND is_current=true
                """, current.get("id"));
        }
        UUID previousId = current == null ? null : (UUID) current.get("id");
        UUID groupId = current == null ? UUID.randomUUID() : (UUID) current.get("versionGroupId");
        int version = current == null ? 1 : ((Integer) current.get("versionNumber")) + 1;
        UUID recordId = jdbc.queryForObject("""
            INSERT INTO auralife.clinical_documentation_records(
                case_episode_id, therapy_session_id, entry_type, status, payload,
                version_group_id, version_number, previous_version_id, is_current,
                created_by)
            VALUES (?, ?, ?, ?, ?::jsonb, ?, ?, ?, true, ?)
            RETURNING id
            """, UUID.class, caseId, sessionId, entryType, request.status(),
            json(request.payload()), groupId, version, previousId, actorId);
        audit.record(actorId, "CLINICAL_DOCUMENT_SAVED", "CLINICAL_DOCUMENTATION",
            recordId, current == null ? Map.of() : Map.of("status", current.get("status"),
                "payload", current.get("payload")),
            Map.of("caseId", caseId, "entryType", entryType, "status", request.status(),
                "version", version), request.correctionReason(), "SUCCESS",
            null, null, null);
        return detail(caseId);
    }

    private Map<String, Object> detail(UUID caseId) {
        Map<String, Object> caseData = jdbc.query("""
            SELECT ce.id,ce.case_ref,ce.title,ce.status,ce.start_date,ce.priority,
                   ce.primary_wellness_concern,ce.background_information,
                   c.id AS customer_id,c.full_name,c.phone_e164,c.guest_email,
                   h.display_name AS healer_name,h.professional_designation
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id=ce.customer_id
            LEFT JOIN auralife.healers h ON h.id=ce.healer_id
            WHERE ce.id=?
            """, (rs, row) -> {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("caseEpisodeId", rs.getObject("id", UUID.class));
                map.put("caseRef", rs.getString("case_ref"));
                map.put("caseTitle", rs.getString("title"));
                map.put("caseStatus", rs.getString("status"));
                map.put("startDate", rs.getObject("start_date"));
                map.put("priority", rs.getString("priority"));
                map.put("primaryConcern", rs.getString("primary_wellness_concern"));
                map.put("backgroundInformation", rs.getString("background_information"));
                map.put("customerId", rs.getObject("customer_id", UUID.class));
                map.put("customerName", rs.getString("full_name"));
                map.put("customerPhone", rs.getString("phone_e164"));
                map.put("customerEmail", rs.getString("guest_email"));
                map.put("healerName", rs.getString("healer_name"));
                map.put("healerDesignation", rs.getString("professional_designation"));
                return map;
            }, caseId).stream().findFirst()
            .orElseThrow(() -> bad("CASE_NOT_FOUND", "The healing case was not found."));

        List<Map<String, Object>> records = jdbc.query("""
            SELECT id,case_episode_id,therapy_session_id,entry_type,status,payload::text,
                   version_group_id,version_number,previous_version_id,is_current,
                   created_by,approved_by,approved_at,created_at,updated_at
            FROM auralife.clinical_documentation_records
            WHERE case_episode_id=? AND is_current=true
            ORDER BY entry_type, created_at
            """, (rs, row) -> recordRow(rs), caseId);
        Map<String, Object> assessment = records.stream()
            .filter(item -> "INITIAL_ASSESSMENT".equals(item.get("entryType")))
            .findFirst().orElse(null);
        Map<String, Object> progress = records.stream()
            .filter(item -> "PROGRESS_SUMMARY".equals(item.get("entryType")))
            .findFirst().orElse(null);
        List<Map<String, Object>> sessions = records.stream()
            .filter(item -> "SESSION_NOTE".equals(item.get("entryType")))
            .toList();
        List<Map<String, Object>> sessionOptions = jdbc.query("""
            SELECT ts.id,ts.status,
                   COALESCE(ts.actual_start_at,a.scheduled_start_at,a.requested_start_at)
                       AS session_date,
                   a.session_type,h.display_name,
                   (SELECT count(*) FROM auralife.therapy_sessions tx
                    JOIN auralife.appointments ax ON ax.id=tx.appointment_id
                    WHERE ax.case_episode_id=? AND
                      (COALESCE(ax.scheduled_start_at,ax.requested_start_at),tx.id) <=
                      (COALESCE(a.scheduled_start_at,a.requested_start_at),ts.id)) AS session_number
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            LEFT JOIN auralife.healers h ON h.id=a.healer_id
            WHERE a.case_episode_id=? ORDER BY a.scheduled_start_at,a.requested_start_at,ts.id
            """, (rs, row) -> {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("sessionId", rs.getObject("id", UUID.class));
                map.put("status", rs.getString("status"));
                map.put("sessionDate", rs.getObject("session_date"));
                map.put("sessionFormat", rs.getString("session_type"));
                map.put("healerName", rs.getString("display_name"));
                map.put("sessionNumber", rs.getInt("session_number"));
                return map;
            }, caseId, caseId);

        List<Map<String, Object>> history = jdbc.query("""
            SELECT id,entry_type,status,version_number,previous_version_id,
                   created_by,approved_by,approved_at,created_at,updated_at
            FROM auralife.clinical_documentation_records
            WHERE case_episode_id=? ORDER BY created_at DESC, version_number DESC
            """, (rs, row) -> {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("entryType", rs.getString("entry_type"));
                map.put("status", rs.getString("status"));
                map.put("versionNumber", rs.getInt("version_number"));
                map.put("previousVersionId", rs.getObject("previous_version_id", UUID.class));
                map.put("createdBy", rs.getObject("created_by", UUID.class));
                map.put("approvedBy", rs.getObject("approved_by", UUID.class));
                map.put("approvedAt", rs.getObject("approved_at", OffsetDateTime.class));
                map.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                map.put("updatedAt", rs.getObject("updated_at", OffsetDateTime.class));
                return map;
            }, caseId);
        List<Map<String, Object>> auditHistory = jdbc.query("""
            SELECT id,actor_user_id,action,resource_id,previous_value,new_value,
                   change_reason,operation_result,created_at
            FROM auralife.audit_logs
            WHERE resource_type='CLINICAL_DOCUMENTATION'
              AND resource_id IN (
                  SELECT id FROM auralife.clinical_documentation_records WHERE case_episode_id=?
              )
            ORDER BY created_at DESC
            """, (rs, row) -> {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("id", rs.getObject("id", UUID.class));
                map.put("actorUserId", rs.getObject("actor_user_id", UUID.class));
                map.put("action", rs.getString("action"));
                map.put("resourceId", rs.getObject("resource_id", UUID.class));
                map.put("previousValue", rs.getString("previous_value"));
                map.put("newValue", rs.getString("new_value"));
                map.put("reason", rs.getString("change_reason"));
                map.put("result", rs.getString("operation_result"));
                map.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                return map;
            }, caseId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("case", caseData);
        result.put("assessment", assessment);
        result.put("sessions", sessions);
        result.put("sessionOptions", sessionOptions);
        result.put("progress", progress);
        result.put("history", history);
        result.put("auditHistory", auditHistory);
        return result;
    }

    private Map<String, Object> currentRecord(UUID caseId, UUID sessionId,
        String entryType) {
        String sql = sessionId == null ? """
            SELECT id,entry_type,status,payload::text,version_group_id,version_number
            FROM auralife.clinical_documentation_records
            WHERE case_episode_id=? AND entry_type=? AND is_current=true
            """ : """
            SELECT id,entry_type,status,payload::text,version_group_id,version_number
            FROM auralife.clinical_documentation_records
            WHERE case_episode_id=? AND therapy_session_id=? AND entry_type=? AND is_current=true
            """;
        Object[] args = sessionId == null
            ? new Object[] { caseId, entryType }
            : new Object[] { caseId, sessionId, entryType };
        return jdbc.query(sql, (rs, row) -> {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", rs.getObject("id", UUID.class));
            map.put("status", rs.getString("status"));
            map.put("payload", parsePayload(rs.getString("payload")));
            map.put("versionGroupId", rs.getObject("version_group_id", UUID.class));
            map.put("versionNumber", rs.getInt("version_number"));
            return map;
        }, args).stream().findFirst().orElse(null);
    }

    private Map<String, Object> recordRow(ResultSet rs) throws SQLException {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", rs.getObject("id", UUID.class));
        map.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
        map.put("therapySessionId", rs.getObject("therapy_session_id", UUID.class));
        map.put("entryType", rs.getString("entry_type"));
        map.put("status", rs.getString("status"));
        map.put("payload", parsePayload(rs.getString("payload")));
        map.put("versionGroupId", rs.getObject("version_group_id", UUID.class));
        map.put("versionNumber", rs.getInt("version_number"));
        map.put("previousVersionId", rs.getObject("previous_version_id", UUID.class));
        map.put("isCurrent", rs.getBoolean("is_current"));
        map.put("createdBy", rs.getObject("created_by", UUID.class));
        map.put("approvedBy", rs.getObject("approved_by", UUID.class));
        map.put("approvedAt", rs.getObject("approved_at", OffsetDateTime.class));
        map.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
        map.put("updatedAt", rs.getObject("updated_at", OffsetDateTime.class));
        return map;
    }

    private Map<String, Object> recordIdentity(ResultSet rs) throws SQLException {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", rs.getObject("id", UUID.class));
        map.put("status", rs.getString("status"));
        map.put("payload", parsePayload(rs.getString("payload")));
        return map;
    }

    private void requireAssignedCase(UUID userId, UUID caseId) {
        UUID healerId = healers.findByUserId(userId).orElseThrow(() ->
            forbidden("HEALER_PROFILE_NOT_FOUND",
                "No active healer profile is linked to this login."))
            .getId();
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.case_assignment_history
            WHERE case_episode_id=? AND healer_id=? AND unassigned_at IS NULL
            """, Integer.class, caseId, healerId);
        if (count == null || count == 0) {
            throw forbidden("CASE_NOT_ASSIGNED",
                "This healer is not authorized to access the case.");
        }
    }

    private void requireCase(UUID caseId) {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.case_episodes WHERE id=?
            """, Integer.class, caseId);
        if (count == null || count == 0) {
            throw bad("CASE_NOT_FOUND", "The healing case was not found.");
        }
    }

    private void validateSession(UUID caseId, UUID sessionId) {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            WHERE ts.id=? AND a.case_episode_id=?
            """, Integer.class, sessionId, caseId);
        if (count == null || count == 0) {
            throw bad("SESSION_CASE_MISMATCH",
                "The session does not belong to this healing case.");
        }
    }

    private byte[] report(UUID caseId, String reportType, UUID sessionId) {
        Map<String, Object> data = detail(caseId);
        String type = reportType == null ? "CASE" : reportType.toUpperCase(Locale.ROOT);
        List<Map<String, Object>> records = new ArrayList<>();
        Map<String, Object> assessment = mapValue(data.get("assessment"));
        Map<String, Object> progress = mapValue(data.get("progress"));
        List<Map<String, Object>> sessions = mapList(data.get("sessions"));
        if ("SESSION".equals(type)) {
            if (sessionId == null) throw bad("SESSION_REQUIRED", "Choose a session report.");
            records.addAll(sessions.stream()
                .filter(item -> sessionId.equals(item.get("therapySessionId")))
                .toList());
        } else if ("CASE".equals(type) || "HISTORY".equals(type)) {
            if (assessment != null) records.add(assessment);
            if (progress != null) records.add(progress);
            records.addAll(sessions);
        } else {
            throw bad("REPORT_TYPE_INVALID", "Use SESSION, CASE or HISTORY.");
        }
        if (records.isEmpty()) {
            throw bad("APPROVED_REPORT_NOT_FOUND",
                "No approved clinical documentation is available for this report.");
        }
        for (Map<String, Object> record : records) {
            if (!"APPROVED".equals(record.get("status"))) {
                throw bad("REPORT_NOT_APPROVED",
                    "Approved clinical documentation is required before report download.");
            }
        }
        Map<String, Object> caseData = mapValue(data.get("case"));
        List<String> lines = new ArrayList<>();
        lines.add("AURALIFE · CLINICAL DOCUMENTATION");
        lines.add("Customer: " + caseData.get("customerName"));
        lines.add("Customer ID: " + caseData.get("customerId"));
        lines.add("Case / Episode: " + caseData.get("caseRef") + " · " + caseData.get("caseTitle"));
        lines.add("Case ID: " + caseData.get("caseEpisodeId"));
        lines.add("Assigned healer: " + caseData.get("healerName"));
        lines.add("Report date: " + OffsetDateTime.now());
        lines.add("");
        lines.add("Initial assessment");
        if (assessment != null) appendPayload(lines, mapValue(assessment.get("payload")));
        else lines.add("No approved initial assessment.");
        lines.add("");
        lines.add("Session-wise documentation");
        for (Map<String, Object> session : sessions) {
            if ("SESSION".equals(type) && !sessionId.equals(session.get("therapySessionId"))) continue;
            lines.add("Session: " + session.get("therapySessionId"));
            appendPayload(lines, mapValue(session.get("payload")));
            lines.add("");
        }
        lines.add("Progress summary");
        if (progress != null) appendPayload(lines, mapValue(progress.get("payload")));
        else lines.add("No approved progress summary.");
        if ("HISTORY".equals(type)) {
            lines.add("");
            lines.add("Consolidated version history");
            List<Map<String, Object>> history = mapList(data.get("history"));
            for (Map<String, Object> version : history) {
                lines.add(String.valueOf(version.get("entryType")) + " v"
                    + version.get("versionNumber") + " · " + version.get("status")
                    + " · " + version.get("createdAt"));
            }
        }
        lines.add("");
        lines.add("This wellness documentation records client statements and practitioner observations.");
        lines.add("It does not provide a medical diagnosis or guaranteed outcome.");
        return pdf(lines, "AuraLife " + type.toLowerCase(Locale.ROOT) + " clinical report");
    }

    private void appendPayload(List<String> lines, Map<String, Object> payload) {
        if (payload == null || payload.isEmpty()) {
            lines.add("No structured details recorded.");
            return;
        }
        payload.forEach((key, value) -> {
            if (value == null || value.toString().isBlank()) return;
            lines.add(humanize(key) + ": " + value);
        });
    }

    private byte[] pdf(List<String> lines, String title) {
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            List<String> wrapped = new ArrayList<>();
            for (String line : lines) {
                String safe = line.replaceAll("[^\\x20-\\x7E]", "?");
                if (safe.isBlank()) {
                    wrapped.add("");
                    continue;
                }
                while (safe.length() > 92) {
                    int split = safe.lastIndexOf(' ', 92);
                    if (split <= 0) split = 92;
                    wrapped.add(safe.substring(0, split));
                    safe = safe.substring(split).trim();
                }
                wrapped.add(safe);
            }
            int pageCapacity = 42;
            int pages = Math.max(1, (int) Math.ceil(wrapped.size() / (double) pageCapacity));
            for (int pageNumber = 1, start = 0; start < wrapped.size() || pageNumber == 1;
                 pageNumber++, start += pageCapacity) {
                PDPage page = new PDPage(PDRectangle.A4);
                document.addPage(page);
                try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                    stream.beginText();
                    stream.setFont(bold, 16);
                    stream.newLineAtOffset(54, 790);
                    stream.showText(title);
                    stream.endText();
                    stream.beginText();
                    stream.setFont(regular, 10);
                    stream.newLineAtOffset(54, 760);
                    for (int index = start;
                         index < Math.min(start + pageCapacity, wrapped.size()); index++) {
                        stream.showText(wrapped.get(index));
                        stream.newLineAtOffset(0, -15);
                    }
                    stream.endText();
                    stream.beginText();
                    stream.setFont(regular, 9);
                    stream.newLineAtOffset(54, 38);
                    stream.showText("AuraLife · Confidential wellness documentation · Page "
                        + pageNumber + " of " + pages);
                    stream.endText();
                }
                if (start + pageCapacity >= wrapped.size()) break;
            }
            document.save(output);
            return output.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("The clinical report PDF could not be generated.", ex);
        }
    }

    private String humanize(String key) {
        String spaced = key.replaceAll("([a-z])([A-Z])", "$1 $2")
            .replace('_', ' ').trim();
        return spaced.isBlank() ? key : Character.toUpperCase(spaced.charAt(0))
            + spaced.substring(1);
    }

    private Map<String, Object> parsePayload(String value) {
        if (!StringUtils.hasText(value)) return Map.of();
        try {
            return mapper.readValue(value, new TypeReference<Map<String, Object>>() {});
        } catch (JacksonException ex) {
            throw new IllegalStateException("Stored clinical documentation is invalid.", ex);
        }
    }

    private static Map<String, Object> mapValue(Object value) {
        if (!(value instanceof Map<?, ?> source)) return Map.of();
        Map<String, Object> result = new LinkedHashMap<>();
        source.forEach((key, item) -> result.put(String.valueOf(key), item));
        return result;
    }

    private static List<Map<String, Object>> mapList(Object value) {
        if (!(value instanceof List<?> source)) return new ArrayList<>();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : source) {
            if (item instanceof Map<?, ?> map) {
                Map<String, Object> converted = new LinkedHashMap<>();
                map.forEach((key, entry) -> converted.put(String.valueOf(key), entry));
                result.add(converted);
            }
        }
        return result;
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value == null ? Map.of() : value);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Clinical documentation could not be serialized.", ex);
        }
    }

    private ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    private ApiException forbidden(String code, String message) {
        return new ApiException(HttpStatus.FORBIDDEN, code, message);
    }
}
