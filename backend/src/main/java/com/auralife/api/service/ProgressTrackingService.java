package com.auralife.api.service;

import com.auralife.api.dto.ApprovalSubmitRequest;
import com.auralife.api.dto.ProgressEntryRequest;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.CustomerRepository;
import com.auralife.api.repository.HealerRepository;
import com.auralife.api.time.IndiaTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
public class ProgressTrackingService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final ApprovalWorkflowService approvals;
    private final AuditTrailService audit;
    private final CustomerRepository customers;
    private final HealerRepository healers;

    public ProgressTrackingService(JdbcTemplate jdbc, ObjectMapper mapper,
        ApprovalWorkflowService approvals, AuditTrailService audit,
        CustomerRepository customers, HealerRepository healers) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.approvals = approvals;
        this.audit = audit;
        this.customers = customers;
        this.healers = healers;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> adminProgress(UUID caseId, LocalDate from, LocalDate to,
        String metricCategory, Integer sessionNumber, String recordedBy,
        Boolean customerFeedback, Boolean practitionerObservations) {
        requireCase(caseId);
        return progress(caseId, false, from, to, metricCategory, sessionNumber,
            recordedBy, customerFeedback, practitionerObservations);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> healerProgress(UUID userId, UUID caseId, LocalDate from,
        LocalDate to, String metricCategory, Integer sessionNumber, String recordedBy,
        Boolean customerFeedback, Boolean practitionerObservations) {
        requireAssignedCase(userId, caseId);
        return progress(caseId, false, from, to, metricCategory, sessionNumber,
            recordedBy, customerFeedback, practitionerObservations);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> customerProgress(UUID userId, UUID caseId) {
        UUID customerId = customers.findByUserId(userId)
            .orElseThrow(() -> forbidden("CUSTOMER_PROFILE_NOT_FOUND",
                "No customer profile is linked to this login."))
            .getId();
        Integer owned = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.case_episodes
            WHERE id=? AND customer_id=?
            """, Integer.class, caseId, customerId);
        if (owned == null || owned == 0) {
            throw forbidden("CASE_NOT_OWNED", "This case is not linked to your account.");
        }
        return progress(caseId, true, null, null, null, null, null, null, null);
    }

    @Transactional(readOnly = true)
    public byte[] adminReportPdf(UUID caseId) {
        requireCase(caseId);
        return reportPdf(caseId, null, "EN", false);
    }

    @Transactional(readOnly = true)
    public byte[] adminReportPdf(UUID caseId, UUID actorId, String language) {
        requireCase(caseId);
        return reportPdf(caseId, actorId, language, false);
    }

    @Transactional(readOnly = true)
    public byte[] healerReportPdf(UUID userId, UUID caseId) {
        requireAssignedCase(userId, caseId);
        return reportPdf(caseId, userId, "EN", false);
    }

    @Transactional(readOnly = true)
    public byte[] healerReportPdf(UUID userId, UUID caseId, String language) {
        requireAssignedCase(userId, caseId);
        return reportPdf(caseId, userId, language, false);
    }

    @Transactional(readOnly = true)
    public byte[] customerReportPdf(UUID userId, UUID caseId, String language) {
        UUID customerId=customers.findByUserId(userId)
            .orElseThrow(() -> forbidden("CUSTOMER_PROFILE_NOT_FOUND",
                "No customer profile is linked to this login."))
            .getId();
        Integer owned=jdbc.queryForObject("""
            SELECT count(*) FROM auralife.case_episodes
            WHERE id=? AND customer_id=?
            """,Integer.class,caseId,customerId);
        if(owned==null||owned==0)
            throw forbidden("CASE_NOT_OWNED","This case is not linked to your account.");
        return reportPdf(caseId,userId,language,true);
    }

    @Transactional
    public Map<String, Object> createEntry(UUID caseId, UUID actorId,
        ProgressEntryRequest request) {
        requireCase(caseId);
        validateSession(caseId, request.therapySessionId(), request.entryType());
        validateSupportingDocuments(caseId, request.supportingDocumentIds());
        validateMeasurements(request.measurements());
        if ("SESSION_UPDATE".equals(request.entryType())) {
            Integer existing = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.case_notes
                WHERE case_episode_id=? AND therapy_session_id=?
                  AND entry_type='SESSION_UPDATE' AND is_current=true
                """, Integer.class, caseId, request.therapySessionId());
            if (existing != null && existing > 0) {
                throw bad("SESSION_PROGRESS_ALREADY_EXISTS",
                    "This completed session already has a progress record. Edit that record instead.");
            }
        }
        if ("FINAL_ASSESSMENT".equals(request.entryType())) {
            Integer existing = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.case_notes
                WHERE case_episode_id=? AND entry_type='FINAL_ASSESSMENT'
                  AND is_current=true
                """, Integer.class, caseId);
            if (existing != null && existing > 0) {
                throw bad("FINAL_ASSESSMENT_ALREADY_EXISTS",
                    "This case already has a final assessment. Edit that assessment instead.");
            }
        }
        Map<String, Object> payload = payload(request);
        String noteType = switch (request.entryType()) {
            case "OBSERVATION" -> "OBSERVATION";
            case "CUSTOMER_FEEDBACK" -> "CUSTOMER_FEEDBACK";
            default -> "PROGRESS";
        };
        UUID id = jdbc.queryForObject("""
            INSERT INTO auralife.case_notes(
                case_episode_id, author_id, note_type, content, entry_type,
                therapy_session_id, recorded_at, progress_payload, version_group_id,
                version_number, is_current, approval_status, shared_with_customer,
                session_observation
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, gen_random_uuid(), 1, true,
                'DRAFT', ?, ?)
            RETURNING id
            """, UUID.class, caseId, actorId, noteType, request.content().trim(),
            request.entryType(), request.therapySessionId(),
            request.recordedAt() == null ? OffsetDateTime.now() : request.recordedAt(),
            json(payload), request.sharedWithCustomer(),
            request.entryType().equals("OBSERVATION")
                || request.entryType().equals("SESSION_UPDATE"));
        audit.record(actorId, "CASE_PROGRESS_ENTRY_CREATED", "CASE_NOTE", id,
            Map.of(), Map.of("caseId", caseId, "entryType", request.entryType()),
            null, "SUCCESS", null, null, null);
        jdbc.update("""
            INSERT INTO auralife.case_timeline(
                case_episode_id, event_type, title, description, actor_user_id,
                event_reference, source_type, source_id)
            VALUES (?, 'PROGRESS_UPDATE', 'Progress entry created', ?, ?, ?, 'CASE_NOTE', ?)
            ON CONFLICT DO NOTHING
            """, caseId, request.entryType().replace("_", " ").toLowerCase(), actorId,
            "case:" + caseId + ":progress:" + id, id);
        return entryDetail(caseId, id);
    }

    @Transactional
    public Map<String, Object> createHealerEntry(UUID userId, UUID caseId,
        ProgressEntryRequest request) {
        requireAssignedCase(userId, caseId);
        return createEntry(caseId, userId, request);
    }

    @Transactional
    public Map<String, Object> createFinalAssessment(UUID caseId, UUID actorId,
        ProgressEntryRequest request) {
        requireCase(caseId);
        if (!"FINAL_ASSESSMENT".equals(request.entryType())) {
            throw bad("FINAL_ASSESSMENT_TYPE_REQUIRED",
                "A final assessment entry type is required.");
        }
        Map<String, Object> context = caseContext(caseId);
        int total = ((Number) context.get("packageTotal")).intValue();
        int completed = ((Number) context.get("completedSessions")).intValue();
        if (total > 0 && completed < total) {
            throw bad("FINAL_ASSESSMENT_NOT_READY",
                "The final assessment is available after the healing package sessions are completed.");
        }
        return createEntry(caseId, actorId, request);
    }

    @Transactional
    public Map<String, Object> editEntry(UUID caseId, UUID entryId, UUID actorId,
        ProgressEntryRequest request) {
        requireCase(caseId);
        Map<String, Object> current = jdbc.query("""
            SELECT id,entry_type,therapy_session_id,version_group_id,version_number,
                   approval_status,approval_submission_id
            FROM auralife.case_notes
            WHERE id=? AND case_episode_id=? AND is_current=true
            """, (rs, row) -> mapVersion(rs), entryId, caseId).stream().findFirst()
            .orElseThrow(() -> bad("PROGRESS_ENTRY_NOT_FOUND",
                "The current progress entry was not found."));
        if (!request.entryType().equals(current.get("entryType"))) {
            throw bad("PROGRESS_ENTRY_TYPE_CHANGED",
                "The progress entry type cannot be changed.");
        }
        String status = (String) current.get("approvalStatus");
        if ("BASELINE".equals(request.entryType()) && !"DRAFT".equals(status)) {
            throw bad("BASELINE_IMMUTABLE",
                "A submitted baseline assessment cannot be changed.");
        }
        if (!java.util.Objects.equals(request.therapySessionId(),
            current.get("therapySessionId"))) {
            throw bad("PROGRESS_SESSION_LINK_IMMUTABLE",
                "The session linked to a progress entry cannot be changed.");
        }
        if (List.of("PENDING_REVIEW", "UNDER_REVIEW", "CHANGES_REQUESTED", "APPROVED")
            .contains(status)
            && !StringUtils.hasText(request.correctionReason())) {
            throw bad("CORRECTION_REASON_REQUIRED",
                "A correction reason is required for a submitted or approved record.");
        }
        validateSession(caseId, request.therapySessionId(), request.entryType());
        validateSupportingDocuments(caseId, request.supportingDocumentIds());
        validateMeasurements(request.measurements());
        Map<String, Object> payload = payload(request);
        jdbc.update("""
            UPDATE auralife.case_notes SET is_current=false, updated_at=now()
            WHERE id=? AND case_episode_id=? AND is_current=true
            """, entryId, caseId);
        UUID newId = jdbc.queryForObject("""
            INSERT INTO auralife.case_notes(
                case_episode_id, author_id, note_type, content, entry_type,
                therapy_session_id, recorded_at, progress_payload, version_group_id,
                version_number, previous_version_id, is_current, approval_status,
                shared_with_customer, session_observation, correction_reason,
                approval_submission_id
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, true, 'DRAFT', ?, ?, ?, ?)
            RETURNING id
            """, UUID.class, caseId, actorId,
            request.entryType().equals("OBSERVATION") ? "OBSERVATION"
                : request.entryType().equals("CUSTOMER_FEEDBACK")
                    ? "CUSTOMER_FEEDBACK" : "PROGRESS",
            request.content().trim(), request.entryType(), request.therapySessionId(),
            request.recordedAt() == null ? OffsetDateTime.now() : request.recordedAt(),
            json(payload), current.get("versionGroupId"),
            ((Number) current.get("versionNumber")).intValue() + 1,
            entryId, request.sharedWithCustomer(),
            request.entryType().equals("OBSERVATION")
                || request.entryType().equals("SESSION_UPDATE"),
            request.correctionReason(),
            "CHANGES_REQUESTED".equals(status)
                ? current.get("approvalSubmissionId") : null);
        audit.record(actorId, "CASE_PROGRESS_ENTRY_VERSIONED", "CASE_NOTE", newId,
            Map.of("previousEntryId", entryId),
            Map.of("caseId", caseId, "entryType", request.entryType()),
            request.correctionReason(), "SUCCESS", null, null, null);
        return entryDetail(caseId, newId);
    }

    @Transactional
    public Map<String, Object> editHealerEntry(UUID userId, UUID caseId, UUID entryId,
        ProgressEntryRequest request) {
        requireAssignedCase(userId, caseId);
        return editEntry(caseId, entryId, userId, request);
    }

    @Transactional
    public Map<String, Object> submitEntry(UUID caseId, UUID entryId, UUID actorId) {
        requireCase(caseId);
        Map<String, Object> entry = jdbc.query("""
            SELECT cn.id,cn.entry_type,cn.progress_payload::text,cn.therapy_session_id,
                   cn.approval_status,cn.approval_submission_id,ce.customer_id
            FROM auralife.case_notes cn
            JOIN auralife.case_episodes ce ON ce.id=cn.case_episode_id
            WHERE cn.id=? AND cn.case_episode_id=? AND cn.is_current=true
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("entryType", rs.getString("entry_type"));
                item.put("payload", parsePayload(rs.getString("progress_payload")));
                item.put("therapySessionId", rs.getObject("therapy_session_id", UUID.class));
                item.put("approvalStatus", rs.getString("approval_status"));
                item.put("approvalSubmissionId",
                    rs.getObject("approval_submission_id", UUID.class));
                item.put("customerId", rs.getObject("customer_id", UUID.class));
                return item;
            }, entryId, caseId).stream().findFirst()
            .orElseThrow(() -> bad("PROGRESS_ENTRY_NOT_FOUND",
                "The current progress entry was not found."));
        String action = switch ((String) entry.get("entryType")) {
            case "OBSERVATION" -> "PRACTITIONER_OBSERVATION";
            case "CUSTOMER_FEEDBACK" -> "CUSTOMER_WELLNESS_REPORT";
            case "FINAL_ASSESSMENT" -> "FINAL_CASE_ASSESSMENT";
            default -> "PROGRESS_CHART_UPDATE";
        };
        ApprovalSubmitRequest submitRequest = new ApprovalSubmitRequest(
            "CASE_NOTE", action, entryId,
            (UUID) entry.get("customerId"), caseId,
            (UUID) entry.get("therapySessionId"), "NORMAL",
            mapValue(entry.get("payload")),
            Map.of());
        UUID previousSubmission = (UUID) entry.get("approvalSubmissionId");
        if (previousSubmission != null && "DRAFT".equals(entry.get("approvalStatus"))) {
            return approvals.resubmit(previousSubmission, actorId,
                submitRequest.payload());
        }
        return approvals.submit(submitRequest, actorId);
    }

    @Transactional
    public Map<String, Object> submitHealerEntry(UUID userId, UUID caseId, UUID entryId) {
        requireAssignedCase(userId, caseId);
        return submitEntry(caseId, entryId, userId);
    }

    @Transactional
    public Map<String, Object> submitFinalAssessment(UUID caseId, UUID entryId,
        UUID actorId) {
        requireCase(caseId);
        String entryType = jdbc.query("""
            SELECT entry_type FROM auralife.case_notes
            WHERE id=? AND case_episode_id=? AND is_current=true
            """, (rs, row) -> rs.getString("entry_type"), entryId, caseId)
            .stream().findFirst()
            .orElseThrow(() -> bad("PROGRESS_ENTRY_NOT_FOUND",
                "The final assessment was not found."));
        if (!"FINAL_ASSESSMENT".equals(entryType)) {
            throw bad("FINAL_ASSESSMENT_TYPE_REQUIRED",
                "Only a final assessment can be submitted from this endpoint.");
        }
        return submitEntry(caseId, entryId, actorId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> history(UUID caseId, UUID entryId) {
        requireCase(caseId);
        UUID versionGroupId = jdbc.query("""
            SELECT version_group_id FROM auralife.case_notes
            WHERE id=? AND case_episode_id=?
            """, (rs, row) -> rs.getObject("version_group_id", UUID.class),
            entryId, caseId).stream().findFirst()
            .orElseThrow(() -> bad("PROGRESS_ENTRY_NOT_FOUND",
                "The progress entry was not found."));
        return jdbc.query("""
            SELECT cn.id,cn.entry_type,cn.content,cn.recorded_at,cn.version_number,
                   cn.is_current,cn.approval_status,cn.correction_reason,
                   cn.progress_payload::text,u.email AS author
            FROM auralife.case_notes cn
            LEFT JOIN auralife.users u ON u.id=cn.author_id
            WHERE cn.case_episode_id=? AND cn.version_group_id=?
            ORDER BY cn.version_number DESC
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("entryType", rs.getString("entry_type"));
                item.put("content", rs.getString("content"));
                item.put("recordedAt", rs.getObject("recorded_at", OffsetDateTime.class));
                item.put("versionNumber", rs.getInt("version_number"));
                item.put("current", rs.getBoolean("is_current"));
                item.put("approvalStatus", rs.getString("approval_status"));
                item.put("approvalSubmissionId",
                    rs.getObject("approval_submission_id", UUID.class));
                item.put("correctionReason", rs.getString("correction_reason"));
                item.put("author", rs.getString("author"));
                item.put("progressPayload", parsePayload(rs.getString("progress_payload")));
                return item;
            }, caseId, versionGroupId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> healerHistory(UUID userId, UUID caseId,
        UUID entryId) {
        requireAssignedCase(userId, caseId);
        return history(caseId, entryId);
    }

    private Map<String, Object> progress(UUID caseId, boolean customerView,
        LocalDate from, LocalDate to, String metricCategory, Integer sessionNumber,
        String recordedBy, Boolean customerFeedback, Boolean practitionerObservations) {
        Map<String, Object> caseData = caseContext(caseId);
        List<Map<String, Object>> allEntries = loadEntries(caseId, customerView);
        List<Map<String, Object>> entries = allEntries;
        entries = filterEntries(entries, from, to, metricCategory, sessionNumber,
            recordedBy, customerFeedback, practitionerObservations);
        if (customerView) {
            entries = entries.stream().map(this::customerSafeEntry).toList();
            allEntries = allEntries.stream().map(this::customerSafeEntry).toList();
        }
        List<Map<String, Object>> timeline = sessionTimeline(caseId, customerView);
        Map<String, Object> baseline = allEntries.stream()
            .filter(item -> "BASELINE".equals(item.get("entryType")))
            .findFirst().orElse(null);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("case", caseData);
        result.put("baseline", baseline);
        result.put("entries", entries);
        result.put("sessionTimeline", timeline);
        Map<String, Object> charts = charts(entries, caseData, timeline, allEntries);
        result.put("charts", charts);
        result.put("summary", summary(entries, caseData,
            mapList(charts.get("baselineVsLatest")), baseline));
        result.put("alerts", customerView ? List.of()
            :             progressAlerts(allEntries, timeline, caseData));
        result.put("customerView", customerView);
        return result;
    }

    private byte[] reportPdf(UUID caseId, UUID actorId, String language, boolean customerView) {
        String reportLanguage=language==null?"EN":language.trim().toUpperCase(Locale.ROOT);
        if(!List.of("EN","TA").contains(reportLanguage))
            throw bad("UNSUPPORTED_REPORT_LANGUAGE","Progress reports support English or Tamil.");
        boolean tamil="TA".equals(reportLanguage);
        Map<String, Object> data = progress(caseId, customerView, null, null, null, null,
            null, null, null);
        Map<String, Object> caseData = mapValue(data.get("case"));
        List<Map<String, Object>> entries =
            mapList(data.get("entries"));
        String practitioner=customerView
            ?(caseData.get("healerName")==null?null:String.valueOf(caseData.get("healerName")))
            :actorId==null?null:jdbc.query("""
                SELECT email FROM auralife.users WHERE id=?
                """,(rs,row)->rs.getString("email"),actorId).stream().findFirst().orElse(null);
        List<String> lines = new ArrayList<>();
        lines.add(tamil?"ஆரா லைஃப் முன்னேற்ற அறிக்கை":"AuraLife Case Progress Report");
        lines.add(label(tamil,"Customer","வாடிக்கையாளர்")+": "+caseData.get("customerName"));
        lines.add(label(tamil,"Customer ID","வாடிக்கையாளர் அடையாள எண்")+": "+caseData.get("customerId"));
        lines.add(label(tamil,"Case ID","வழக்கு அடையாள எண்")+": " + caseData.get("id"));
        lines.add(label(tamil,"Case reference","வழக்கு குறிப்பு")+": " + caseData.get("caseRef"));
        lines.add(label(tamil,"Episode title","சிகிச்சைத் தொடர் தலைப்பு")+": " + caseData.get("title"));
        lines.add(label(tamil,"Primary concern","முதன்மை நலம் சார்ந்த கவலை")+": " + caseData.get("primaryConcern"));
        lines.add(label(tamil,"Assigned healer","ஒதுக்கப்பட்ட பயிற்சியாளர்")+": "+caseData.get("healerName"));
        lines.add(label(tamil,"Case start date","வழக்கு தொடங்கிய தேதி")+": " + caseData.get("startDate"));
        lines.add(label(tamil,"Current status","தற்போதைய நிலை")+": " + caseData.get("status"));
        lines.add(label(tamil,"Authorized practitioner","அங்கீகரிக்கப்பட்ட பயிற்சியாளர்")+": "
            +(practitioner==null?"—":practitioner));
        lines.add("");
        lines.add(label(tamil,"Recorded baseline assessment","தொடக்க மதிப்பீடு"));
        Map<String, Object> baseline = mapValue(data.get("baseline"));
        if (baseline == null) {
            lines.add(tamil?"தொடக்க மதிப்பீடு பதிவு செய்யப்படவில்லை.":"No baseline assessment is currently recorded.");
        } else {
            lines.add(label(tamil,"Recorded at","பதிவு செய்த நேரம்")+": " + baseline.get("recordedAt"));
            lines.add(label(tamil,"Content","குறிப்புகள்")+": " + baseline.get("content"));
            lines.add(label(tamil,"Assessment methodology","மதிப்பீட்டு முறை")+": "
                + payload(baseline).get("assessmentMethodology"));
        }
        lines.add("");
        lines.add(label(tamil,"Recorded progress timeline","பதிவு செய்யப்பட்ட முன்னேற்ற வரலாறு"));
        if (entries.isEmpty()) {
            lines.add(tamil?"முன்னேற்றப் பதிவுகள் எதுவும் இல்லை.":"No progress records are currently available.");
        } else {
            for (Map<String, Object> entry : entries) {
                lines.add(entry.get("recordedAt") + " | "
                    + entry.get("entryType") + " | "
                    + entry.get("approvalStatus"));
                lines.add("  " + entry.get("content"));
                Map<String,Object> entryPayload=payload(entry);
                for(Map<String,Object> metric:measurements(entryPayload))
                    lines.add("  "+metric.get("label")+": "+metric.get("value")
                        +" ("+metric.get("scale")+")");
                if(hasText(entryPayload.get("customerFeedback")))
                    lines.add("  "+label(tamil,"Customer feedback","வாடிக்கையாளர் கருத்து")+": "
                        +entryPayload.get("customerFeedback"));
                if(hasText(entryPayload.get("practitionerObservations")))
                    lines.add("  "+label(tamil,"Practitioner observations","பயிற்சியாளர் குறிப்புகள்")+": "
                        +entryPayload.get("practitionerObservations"));
                if (entryPayload.get("customerSatisfactionScore") != null)
                    lines.add("  " + label(tamil, "Customer satisfaction (0–10)",
                        "வாடிக்கையாளர் திருப்தி (0–10)") + ": "
                        + entryPayload.get("customerSatisfactionScore"));
                if (hasText(entryPayload.get("practitionerRemarks")))
                    lines.add("  " + label(tamil, "Practitioner remarks",
                        "பயிற்சியாளர் குறிப்புகள்") + ": "
                        + entryPayload.get("practitionerRemarks"));
            }
        }
        lines.add("");
        lines.add(label(tamil,"Customer feedback","வாடிக்கையாளர் கருத்து"));
        List<Map<String,Object>> voiceFeedback=jdbc.query("""
            SELECT submitted_at,language,
              COALESCE(transcript_corrected,transcript_original,transcript_english,transcript_tamil) AS comments,
              discomfort_average,discomfort_scores::text AS indicators
            FROM auralife.voice_feedback
            WHERE case_episode_id=?
            ORDER BY submitted_at
            """,(rs,row)->{
                Map<String,Object> item=new LinkedHashMap<>();
                item.put("date",rs.getObject("submitted_at",OffsetDateTime.class));
                item.put("language",rs.getString("language"));
                item.put("comments",rs.getString("comments"));
                item.put("score",rs.getBigDecimal("discomfort_average"));
                item.put("indicators",parsePayload(rs.getString("indicators")));
                return item;
            },caseId);
        if(voiceFeedback.isEmpty()) {
            lines.add(tamil?"வாடிக்கையாளர் குரல் கருத்துப் பதிவுகள் இல்லை."
                :"No customer voice feedback records are available.");
        } else {
            for(Map<String,Object> feedback:voiceFeedback) {
                lines.add(feedback.get("date")+" | "+feedback.get("language")
                    +" | "+label(tamil,"Self-reported discomfort","சுயமாகக் கூறிய அசௌகரியம்")
                    +": "+feedback.get("score"));
                if(feedback.get("indicators") instanceof Map<?,?> indicators) {
                    for(Map.Entry<?,?> indicator:indicators.entrySet()) {
                        lines.add("  "+String.valueOf(indicator.getKey()).replace('_',' ')
                            +": "+indicator.getValue());
                    }
                }
                if(hasText(feedback.get("comments")))
                    lines.add("  "+feedback.get("comments"));
            }
        }
        if(!customerView) {
            lines.add("");
            lines.add(label(tamil,"Session reports and practitioner observations",
                "அமர்வு அறிக்கைகள் மற்றும் பயிற்சியாளர் குறிப்புகள்"));
            List<Map<String,Object>> reports=jdbc.query("""
                SELECT ts.session_number,sr.submitted_at,sr.healer_observations,
                  sr.customer_feedback,sr.outcome
                FROM auralife.session_reports sr
                JOIN auralife.therapy_sessions ts ON ts.id=sr.therapy_session_id
                WHERE ts.case_episode_id=? AND sr.submitted_at IS NOT NULL
                ORDER BY ts.session_number,sr.submitted_at
                """,(rs,row)->{
                    Map<String,Object> item=new LinkedHashMap<>();
                    item.put("sessionNumber",rs.getObject("session_number"));
                    item.put("submittedAt",rs.getObject("submitted_at",OffsetDateTime.class));
                    item.put("observations",rs.getString("healer_observations"));
                    item.put("feedback",rs.getString("customer_feedback"));
                    item.put("outcome",rs.getString("outcome"));
                    return item;
                },caseId);
            for(Map<String,Object> report:reports) {
                lines.add("S"+report.get("sessionNumber")+" | "+report.get("submittedAt"));
                if(hasText(report.get("observations")))
                    lines.add("  "+label(tamil,"Observations","கவனிப்புகள்")+": "+report.get("observations"));
                if(hasText(report.get("feedback")))
                    lines.add("  "+label(tamil,"Customer feedback","வாடிக்கையாளர் கருத்து")+": "+report.get("feedback"));
                if(hasText(report.get("outcome")))
                    lines.add("  "+label(tamil,"Session outcome","அமர்வு முடிவு")+": "+report.get("outcome"));
            }
        }
        lines.add("");
        lines.add(label(tamil,"Initial vs latest comparison","தொடக்க மற்றும் சமீபத்திய மதிப்பீடு ஒப்பீடு"));
        List<Map<String, Object>> comparisons =
            mapList(mapValue(data.get("charts")).get("baselineVsLatest"));
        if (comparisons.isEmpty()) {
            lines.add(tamil?"ஒப்பீட்டிற்குப் போதுமான பதிவுகள் இல்லை.":"Insufficient recorded data for a comparison.");
        } else {
            for (Map<String, Object> comparison : comparisons) {
                lines.add(comparison.get("label") + ": initial "
                    + comparison.get("initialValue") + ", latest "
                    + comparison.get("latestValue") + ", absolute difference "
                    + comparison.get("absoluteDifference") + ", direction "
                    + comparison.get("changeDirection"));
            }
        }
        lines.add("");
        lines.add(label(tamil,"Symptom and wellness progress charts (separate scales)",
            "அறிகுறி மற்றும் நலன் முன்னேற்ற வரைபடங்கள் (தனித்தனி அளவுகள்)"));
        for(Map<String,Object> comparison:comparisons) {
            lines.add(String.valueOf(comparison.get("label"))+" ("+comparison.get("scale")+")");
            lines.add(label(tamil,"Day 1","முதல் நாள்")+": "
                +chartBar(comparison.get("initialValue"),comparison.get("scale"))+" "
                +comparison.get("initialValue"));
            lines.add(label(tamil,"Current","தற்போது")+": "
                +chartBar(comparison.get("latestValue"),comparison.get("scale"))+" "
                +comparison.get("latestValue"));
        }
        lines.add("");
        lines.add(label(tamil,"Latest assessment","சமீபத்திய மதிப்பீடு"));
        Map<String,Object> finalAssessment=entries.stream()
            .filter(entry->"SESSION_UPDATE".equals(entry.get("entryType"))
                ||"OBSERVATION".equals(entry.get("entryType"))
                ||"FINAL_ASSESSMENT".equals(entry.get("entryType")))
            .findFirst().orElse(null);
        if(finalAssessment==null) {
            lines.add(tamil?"தொடக்க மதிப்பீட்டிற்குப் பிந்தைய முன்னேற்ற மதிப்பீடு இல்லை."
                :"No progress assessment after the baseline is recorded.");
        } else {
            lines.add(finalAssessment.get("recordedAt")+" | "+finalAssessment.get("entryType"));
            lines.add(String.valueOf(finalAssessment.get("content")));
        }
        lines.add("");
        lines.add(label(tamil,"Practitioner remarks","பயிற்சியாளர் குறிப்புகள்"));
        lines.add(tamil?"இந்த அறிக்கை பதிவு செய்யப்பட்ட நலன் சார்ந்த தகவல்களை மட்டுமே வழங்குகிறது."
            :"This report contains recorded wellness information only.");
        lines.add(tamil?"இது மருத்துவ நோயறிதலோ அல்லது உறுதியான பலன் குறித்த கூற்றோ அல்ல."
            :"It does not provide a medical diagnosis or guarantee an outcome.");
        lines.add(label(tamil,"Report generated","அறிக்கை உருவாக்கப்பட்ட நேரம்")+": "
            +OffsetDateTime.now(IndiaTime.ZONE));

        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream();
             InputStream fontStream=ProgressTrackingService.class.getResourceAsStream(
                 "/fonts/NotoSansTamil-Regular.ttf")) {
            if(fontStream==null) throw new IllegalStateException("The Tamil report font resource was not found.");
            PDType0Font regular=PDType0Font.load(document,fontStream,true);
            List<String> wrapped = new ArrayList<>();
            for (String line : lines) {
                if (line.isBlank()) {
                    wrapped.add("");
                    continue;
                }
                String remaining = line;
                while (remaining.length() > 92) {
                    int split = remaining.lastIndexOf(' ', 92);
                    if (split <= 0) split = 92;
                    wrapped.add(remaining.substring(0, split));
                    remaining = remaining.substring(split).trim();
                }
                wrapped.add(remaining);
            }
            int pageCapacity = 42;
            for (int start = 0; start < wrapped.size(); start += pageCapacity) {
                PDPage page = new PDPage(PDRectangle.A4);
                document.addPage(page);
                try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                    stream.beginText();
                    stream.setFont(regular, 16);
                    stream.newLineAtOffset(54, 790);
                    stream.showText(start == 0
                        ? (tamil?"ஆரா லைஃப் முன்னேற்ற அறிக்கை":"AuraLife Case Progress Report")
                        : (tamil?"ஆரா லைஃப் முன்னேற்ற அறிக்கை - தொடர்ச்சி"
                            :"AuraLife Case Progress Report - continued"));
                    stream.endText();
                    stream.beginText();
                    stream.setFont(regular, 10);
                    stream.newLineAtOffset(54, 760);
                    for (int index = start;
                         index < Math.min(start + pageCapacity, wrapped.size());
                         index++) {
                        stream.showText(wrapped.get(index));
                        stream.newLineAtOffset(0, -15);
                    }
                    stream.endText();
                }
            }

            document.save(output);
            return output.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("The progress report PDF could not be generated.", ex);
        }
    }

    private String label(boolean tamil,String english,String tamilText) {
        return tamil?tamilText:english;
    }

    private String chartBar(Object value,Object scale) {
        if(!(value instanceof Number score)||!(scale instanceof Map<?,?> details)
            ||!(details.get("min") instanceof Number minimum)
            ||!(details.get("max") instanceof Number maximum)
            ||maximum.doubleValue()<=minimum.doubleValue()) return "";
        double normalized=(score.doubleValue()-minimum.doubleValue())
            /(maximum.doubleValue()-minimum.doubleValue());
        int filled=(int)Math.round(Math.max(0,Math.min(1,normalized))*20);
        return "["+"#".repeat(filled)+" ".repeat(20-filled)+"]";
    }

    private Map<String, Object> charts(List<Map<String, Object>> entries,
        Map<String, Object> caseData, List<Map<String, Object>> timeline,
        List<Map<String, Object>> comparisonEntries) {
        Map<String, Object> charts = new LinkedHashMap<>();
        charts.put("symptomTrend", metricSeries(entries, "SYMPTOM"));
        charts.put("wellbeingTrend", metricSeries(entries, "WELLBEING"));
        charts.put("sessionTimeline", timeline);
        charts.put("baselineVsLatest", baselineVsLatest(comparisonEntries));
        charts.put("summary", summaryChart(entries, caseData));
        return charts;
    }

    private List<Map<String, Object>> metricSeries(List<Map<String, Object>> entries,
        String category) {
        Map<String, Map<String, Object>> grouped = new LinkedHashMap<>();
        for (Map<String, Object> entry : entries) {
            Map<String, Object> payload = payload(entry);
            for (Map<String, Object> metric : measurements(payload)) {
                if (!category.equals(String.valueOf(metric.get("category")))) continue;
                String key = String.valueOf(metric.get("metricKey"));
                String scale = json(metric.get("scale"));
                String groupKey = key + ":" + scale;
                Map<String, Object> series = grouped.computeIfAbsent(groupKey, ignored -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("metricKey", key);
                    item.put("label", metric.get("label"));
                    item.put("category", category);
                    item.put("scale", metric.get("scale"));
                    item.put("direction", metric.get("direction"));
                    item.put("reporter", metric.get("reporter"));
                    item.put("points", new ArrayList<Map<String, Object>>());
                    return item;
                });
                Number value = number(metric.get("value"));
                if (value == null) continue;
                Map<String, Object> point = new LinkedHashMap<>();
                point.put("date", entry.get("recordedAt"));
                point.put("value", value);
                point.put("entryId", entry.get("id"));
                point.put("reporter", metric.get("reporter"));
                mapList(series.get("points")).add(point);
            }
        }
        grouped.values().forEach(series -> mapList(series.get("points"))
            .sort(Comparator.comparing(point ->
                point.get("date") instanceof OffsetDateTime date
                    ? date : OffsetDateTime.MIN)));
        return grouped.values().stream().toList();
    }

    private List<Map<String, Object>> baselineVsLatest(List<Map<String, Object>> entries) {
        Map<String, Object> baseline = entries.stream()
            .filter(item -> "BASELINE".equals(item.get("entryType"))).findFirst().orElse(null);
        if (baseline == null) return List.of();
        Map<String, Map<String, Object>> baselineMetrics = metricMap(payload(baseline));
        Map<String, Map<String, Object>> latestMetrics = new LinkedHashMap<>();
        for (Map<String, Object> entry : entries) {
            if ("BASELINE".equals(entry.get("entryType"))) continue;
            for (Map<String, Object> metric : measurements(payload(entry))) {
                String key = String.valueOf(metric.get("metricKey")) + ":"
                    + json(metric.get("scale"));
                latestMetrics.putIfAbsent(key, metric);
            }
        }
        List<Map<String, Object>> comparisons = new ArrayList<>();
        for (Map.Entry<String, Map<String, Object>> item : baselineMetrics.entrySet()) {
            Map<String, Object> latest = latestMetrics.get(item.getKey());
            Number initial = number(item.getValue().get("value"));
            Number current = latest == null ? null : number(latest.get("value"));
            double difference = initial == null || current == null
                ? Double.NaN : current.doubleValue() - initial.doubleValue();
            String direction = String.valueOf(item.getValue().get("direction"));
            double signedImprovement = initial == null || current == null
                ? Double.NaN : "LOWER_IS_BETTER".equals(direction)
                ? -difference : "HIGHER_IS_BETTER".equals(direction)
                    ? difference : Double.NaN;
            Map<String, Object> comparison = new LinkedHashMap<>();
            comparison.put("metricKey", item.getValue().get("metricKey"));
            comparison.put("label", item.getValue().get("label"));
            comparison.put("category", item.getValue().get("category"));
            comparison.put("scale", item.getValue().get("scale"));
            comparison.put("direction", item.getValue().get("direction"));
            comparison.put("initialValue", initial);
            comparison.put("latestValue", current);
            comparison.put("absoluteDifference",
                Double.isFinite(difference) ? difference : null);
            Double improvementPercent = initial == null || current == null ? null
                : improvementPercent(initial.doubleValue(), current.doubleValue(), direction);
            if (improvementPercent != null)
                comparison.put("percentageDifference", improvementPercent);
            comparison.put("changeDirection",
                !Double.isFinite(signedImprovement) ? "NOT_AVAILABLE"
                    : signedImprovement == 0 ? "NO_CHANGE"
                    : signedImprovement > 0 ? "IMPROVED" : "WORSENED");
            comparisons.add(comparison);
        }
        return comparisons;
    }

    static Double improvementPercent(double baseline, double current, String direction) {
        if (baseline == 0 || !Double.isFinite(baseline) || !Double.isFinite(current)) {
            return null;
        }
        double improvement = switch (direction) {
            case "LOWER_IS_BETTER" -> baseline - current;
            case "HIGHER_IS_BETTER" -> current - baseline;
            default -> Double.NaN;
        };
        return Double.isFinite(improvement) ? improvement / baseline * 100 : null;
    }

    private Map<String, Map<String, Object>> metricMap(Map<String, Object> payload) {
        Map<String, Map<String, Object>> metrics = new LinkedHashMap<>();
        for (Map<String, Object> metric : measurements(payload)) {
            String key = String.valueOf(metric.get("metricKey")) + ":"
                + json(metric.get("scale"));
            metrics.put(key, metric);
        }
        return metrics;
    }

    private Map<String, Object> summary(List<Map<String, Object>> entries,
        Map<String, Object> caseData, List<Map<String, Object>> comparisons,
        Map<String, Object> baseline) {
        int completedSessions = ((Number) caseData.get("completedSessions")).intValue();
        long updates = entries.stream()
            .filter(item -> "SESSION_UPDATE".equals(item.get("entryType"))
                && !Boolean.TRUE.equals(payload(item).get("progressPending"))).count();
        long feedback = entries.stream()
            .filter(item -> "CUSTOMER_FEEDBACK".equals(item.get("entryType"))
                || hasText(payload(item).get("customerFeedback"))).count();
        long observations = entries.stream()
            .filter(item -> "OBSERVATION".equals(item.get("entryType"))
                || hasText(payload(item).get("practitionerObservations"))).count();
        OffsetDateTime latest = latestOffsetDateTime(entries, "recordedAt");
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("completedSessions", completedSessions);
        summary.put("totalSessions", caseData.get("packageTotal"));
        summary.put("remainingSessions", caseData.get("remainingSessions"));
        summary.put("progressUpdates", updates);
        summary.put("customerFeedbackSubmissions", feedback);
        summary.put("practitionerObservations", observations);
        summary.put("totalProgressRecords", entries.size());
        summary.put("latestAssessmentDate", latest);
        summary.put("baselineAssessmentDate", baseline == null
            ? null : baseline.get("recordedAt"));
        List<Map<String, Object>> sessionUpdates = entries.stream()
            .filter(item -> "SESSION_UPDATE".equals(item.get("entryType"))
                && !Boolean.TRUE.equals(payload(item).get("progressPending")))
            .toList();
        summary.put("lastProgressUpdate", latestOffsetDateTime(sessionUpdates, "recordedAt"));
        summary.put("progressTrend", comparisons.stream()
            .filter(item -> String.valueOf(item.get("metricKey"))
                .toLowerCase(Locale.ROOT).contains("severity"))
            .map(item -> item.get("changeDirection"))
            .filter(java.util.Objects::nonNull).findFirst().orElse("NOT_AVAILABLE"));
        summary.put("currentCaseStatus", caseData.get("status"));
        return summary;
    }

    private Map<String, Object> summaryChart(List<Map<String, Object>> entries,
        Map<String, Object> caseData) {
        Map<String, Object> chart = new LinkedHashMap<>();
        chart.put("progressUpdates", entries.stream()
            .filter(item -> "SESSION_UPDATE".equals(item.get("entryType"))
                && !Boolean.TRUE.equals(payload(item).get("progressPending"))).count());
        chart.put("customerFeedback", entries.stream()
            .filter(item -> "CUSTOMER_FEEDBACK".equals(item.get("entryType"))).count());
        chart.put("practitionerObservations", entries.stream()
            .filter(item -> "OBSERVATION".equals(item.get("entryType"))).count());
        chart.put("currentCaseStatus", caseData.get("status"));
        return chart;
    }

    private List<Map<String, Object>> progressAlerts(
        List<Map<String, Object>> entries, List<Map<String, Object>> timeline,
        Map<String, Object> caseData) {
        List<Map<String, Object>> alerts = new ArrayList<>();
        for (Map<String, Object> session : timeline) {
            if (!"COMPLETED".equals(session.get("status"))) continue;
            if (!Boolean.TRUE.equals(session.get("progressUpdateAvailable"))) {
                alerts.add(alert("PROGRESS_INFORMATION_PENDING", "INFO",
                    "Progress information is pending for session "
                        + session.get("sessionNumber") + ".",
                    session.get("sessionId")));
            }
            if (!Boolean.TRUE.equals(session.get("customerFeedbackAvailable"))) {
                alerts.add(alert("CUSTOMER_FEEDBACK_PENDING", "INFO",
                    "Customer feedback is pending for session "
                        + session.get("sessionNumber") + ".",
                    session.get("sessionId")));
            }
        }

        List<Double> severityScores = entries.stream()
            .filter(entry -> "SESSION_UPDATE".equals(entry.get("entryType"))
                && !Boolean.TRUE.equals(payload(entry).get("progressPending")))
            .sorted(Comparator.comparing(entry ->
                (OffsetDateTime) entry.get("recordedAt"),
                Comparator.nullsFirst(Comparator.naturalOrder())))
            .flatMap(entry -> measurements(payload(entry)).stream())
            .filter(metric -> String.valueOf(metric.get("metricKey"))
                .toLowerCase(Locale.ROOT).contains("severity"))
            .filter(metric -> "LOWER_IS_BETTER".equals(metric.get("direction")))
            .map(metric -> number(metric.get("value")))
            .filter(java.util.Objects::nonNull)
            .map(number -> number == null ? 0.0 : number.doubleValue())
            .toList();
        if (severityScores.size() >= 2
            && severityScores.get(severityScores.size() - 1)
                > severityScores.get(severityScores.size() - 2)) {
            alerts.add(alert("INCREASED_SYMPTOM_SEVERITY", "INFO",
                "The latest recorded symptom severity is higher than the previous assessment.",
                null));
        }
        int consecutiveNonImproving = 0;
        for (int index = 1; index < severityScores.size(); index++) {
            if (severityScores.get(index) >= severityScores.get(index - 1)) {
                consecutiveNonImproving++;
            } else {
                consecutiveNonImproving = 0;
            }
        }
        if (consecutiveNonImproving >= 2) {
            alerts.add(alert("NO_IMPROVEMENT_OVER_ASSESSMENTS", "INFO",
                "Recorded symptom severity has not improved across multiple assessments.",
                null));
        }

        int remaining = ((Number) caseData.get("remainingSessions")).intValue();
        int completed = ((Number) caseData.get("completedSessions")).intValue();
        int total = ((Number) caseData.get("packageTotal")).intValue();
        if (remaining > 0 && remaining <= 2) {
            alerts.add(alert("PACKAGE_NEARING_COMPLETION", "INFO",
                "The healing package is nearing completion (" + remaining
                    + " session" + (remaining == 1 ? "" : "s") + " remaining).",
                null));
        }
        boolean hasFinalAssessment = entries.stream()
            .anyMatch(entry -> "FINAL_ASSESSMENT".equals(entry.get("entryType"))
                && "APPROVED".equals(entry.get("approvalStatus")));
        if (total > 0 && completed >= total && !hasFinalAssessment) {
            alerts.add(alert("FINAL_ASSESSMENT_PENDING", "INFO",
                "The package is complete; a lead practitioner final assessment is pending.",
                null));
        }
        alerts.forEach(item -> item.put("clinicalDisclaimer",
            "Informational only; this alert is not a diagnosis or treatment recommendation."));
        return alerts;
    }

    private Map<String, Object> alert(String code, String severity, String message,
        Object sessionId) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("code", code);
        item.put("severity", severity);
        item.put("message", message);
        if (sessionId != null) item.put("sessionId", sessionId);
        return item;
    }

    private List<Map<String, Object>> loadEntries(UUID caseId, boolean customerView) {
        String visibility = customerView
            ? " AND cn.approval_status='APPROVED' AND cn.shared_with_customer=true "
            : "";
        return jdbc.query("""
            SELECT cn.id,cn.case_episode_id,cn.entry_type,cn.content,cn.recorded_at,
                   cn.therapy_session_id,cn.version_number,cn.approval_status,
                   cn.shared_with_customer,cn.progress_payload::text,
                   u.email AS author,ts.session_number,a.session_type,
                   h.display_name AS healer_name
            FROM auralife.case_notes cn
            LEFT JOIN auralife.users u ON u.id=cn.author_id
            LEFT JOIN auralife.therapy_sessions ts ON ts.id=cn.therapy_session_id
            LEFT JOIN auralife.appointments a ON a.id=ts.appointment_id
            LEFT JOIN auralife.healers h ON h.id=a.healer_id
            WHERE cn.case_episode_id=? AND cn.is_current=true
            """ + visibility + """
            ORDER BY cn.recorded_at DESC
            """, (rs, row) -> mapEntry(rs), caseId);
    }

    private List<Map<String, Object>> filterEntries(List<Map<String, Object>> entries,
        LocalDate from, LocalDate to, String metricCategory, Integer sessionNumber,
        String recordedBy, Boolean customerFeedback, Boolean practitionerObservations) {
        return entries.stream().filter(entry -> {
            OffsetDateTime date = (OffsetDateTime) entry.get("recordedAt");
            if (date != null && from != null
                && date.toLocalDate().isBefore(from)) return false;
            if (date != null && to != null
                && date.toLocalDate().isAfter(to)) return false;
            if (sessionNumber != null) {
                Object actual = entry.get("sessionNumber");
                if (!(actual instanceof Number number)
                    || sessionNumber != number.intValue()) return false;
            }
            if (StringUtils.hasText(recordedBy)
                && !String.valueOf(entry.get("author")).toLowerCase(Locale.ROOT)
                    .contains(recordedBy.toLowerCase(Locale.ROOT))) return false;
            if (StringUtils.hasText(metricCategory)
                && measurements(payload(entry)).stream().noneMatch(metric ->
                    metricCategory.equalsIgnoreCase(String.valueOf(metric.get("category")))))
                return false;
            if (customerFeedback != null
                && customerFeedback != hasText(payload(entry).get("customerFeedback"))
                && customerFeedback != "CUSTOMER_FEEDBACK".equals(entry.get("entryType")))
                return false;
            if (practitionerObservations != null
                && practitionerObservations
                    != hasText(payload(entry).get("practitionerObservations"))
                && practitionerObservations != "OBSERVATION".equals(entry.get("entryType")))
                return false;
            return true;
        }).toList();
    }

    private List<Map<String, Object>> sessionTimeline(UUID caseId, boolean customerView) {
        String visibility = customerView
            ? " AND cn.approval_status='APPROVED' AND cn.shared_with_customer=true "
            : "";
        return jdbc.query("""
            SELECT ts.id,ts.session_number,ts.status,ts.actual_end_at,
                   a.scheduled_start_at,a.session_type,h.display_name AS healer_name,
                   EXISTS(SELECT 1 FROM auralife.case_notes cn
                          WHERE cn.therapy_session_id=ts.id
                            AND cn.entry_type='SESSION_UPDATE'
                            AND cn.is_current=true
                            AND COALESCE(cn.progress_payload->>'progressPending','false')<>'true'
                            """ + visibility + ") AS progress_available,"
            + """
                   EXISTS(SELECT 1 FROM auralife.case_notes cn
                          WHERE cn.therapy_session_id=ts.id
                            AND cn.entry_type='SESSION_UPDATE'
                            AND cn.is_current=true
                            AND COALESCE(cn.progress_payload->>'progressPending','false')='true'
                            """ + visibility + ") AS progress_pending,"
            + """
                   EXISTS(SELECT 1 FROM auralife.case_notes cn
                          WHERE cn.therapy_session_id=ts.id
                            AND cn.is_current=true
                            AND (cn.entry_type='CUSTOMER_FEEDBACK'
                              OR (cn.entry_type='SESSION_UPDATE'
                                AND NULLIF(BTRIM(cn.progress_payload->>'customerFeedback'),'') IS NOT NULL))
                            """ + visibility + ") AS feedback_available,"
            + """
                   EXISTS(SELECT 1 FROM auralife.case_notes cn
                          WHERE cn.therapy_session_id=ts.id
                            AND cn.is_current=true
                            AND (cn.entry_type='OBSERVATION'
                              OR (cn.entry_type='SESSION_UPDATE'
                                AND NULLIF(BTRIM(cn.progress_payload->>'practitionerObservations'),'') IS NOT NULL))
                            """ + visibility + ") AS observation_available,"
            + """
                   EXISTS(SELECT 1 FROM auralife.session_reports sr
                          WHERE sr.therapy_session_id=ts.id) AS report_available
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            LEFT JOIN auralife.healers h ON h.id=a.healer_id
            WHERE ts.case_episode_id=?
            ORDER BY COALESCE(ts.actual_end_at,a.scheduled_start_at) ASC
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("sessionId", rs.getObject("id", UUID.class));
                item.put("sessionNumber", rs.getObject("session_number", Short.class));
                item.put("status", rs.getString("status"));
                item.put("sessionDate",
                    rs.getObject("actual_end_at", OffsetDateTime.class) != null
                        ? rs.getObject("actual_end_at", OffsetDateTime.class)
                        : rs.getObject("scheduled_start_at", OffsetDateTime.class));
                item.put("progressUpdateAvailable", rs.getBoolean("progress_available"));
                item.put("progressAssessmentPending", rs.getBoolean("progress_pending"));
                item.put("customerFeedbackAvailable", rs.getBoolean("feedback_available"));
                item.put("practitionerObservationAvailable",
                    rs.getBoolean("observation_available"));
                item.put("sessionReportAvailable", rs.getBoolean("report_available"));
                item.put("sessionType", rs.getString("session_type"));
                item.put("healerName", rs.getString("healer_name"));
                return item;
            }, caseId);
    }

    private Map<String, Object> caseContext(UUID caseId) {
        return jdbc.query("""
            SELECT ce.id,ce.case_ref,ce.title,ce.primary_wellness_concern,
                   ce.primary_ailment,ce.start_date,ce.status,
                   COALESCE(p.session_count,18) AS package_total,
                   (SELECT count(*) FROM auralife.therapy_sessions ts
                    WHERE ts.case_episode_id=ce.id AND ts.status='COMPLETED') AS completed_sessions,
                   h.display_name AS healer_name,c.id AS customer_id,c.full_name AS customer_name
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id=ce.customer_id
            LEFT JOIN auralife.healing_plans hp ON hp.case_episode_id=ce.id
            LEFT JOIN auralife.programs p ON p.id=COALESCE(ce.program_id,hp.program_id)
            LEFT JOIN auralife.healers h ON h.id=ce.healer_id
            WHERE ce.id=?
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("caseRef", rs.getString("case_ref"));
                item.put("title", rs.getString("title"));
                item.put("primaryConcern",
                    rs.getString("primary_wellness_concern") != null
                        ? rs.getString("primary_wellness_concern")
                        : rs.getString("primary_ailment"));
                item.put("startDate", rs.getObject("start_date", LocalDate.class));
                item.put("status", rs.getString("status"));
                int packageTotal = Math.max(0, rs.getInt("package_total"));
                int completedSessions = rs.getInt("completed_sessions");
                item.put("packageTotal", packageTotal);
                item.put("completedSessions", completedSessions);
                item.put("remainingSessions", Math.max(0, packageTotal - completedSessions));
                item.put("healerName", rs.getString("healer_name"));
                item.put("customerId",rs.getObject("customer_id",UUID.class));
                item.put("customerName",rs.getString("customer_name"));
                return item;
            }, caseId).stream().findFirst()
            .orElseThrow(() -> bad("CASE_NOT_FOUND", "The case was not found."));
    }

    private Map<String, Object> entryDetail(UUID caseId, UUID entryId) {
        return loadEntries(caseId, false).stream()
            .filter(item -> entryId.equals(item.get("id"))).findFirst()
            .orElseThrow(() -> bad("PROGRESS_ENTRY_NOT_FOUND",
                "The progress entry was not found."));
    }

    private Map<String, Object> mapEntry(ResultSet rs) throws SQLException {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", rs.getObject("id", UUID.class));
        item.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
        item.put("entryType", rs.getString("entry_type"));
        item.put("content", rs.getString("content"));
        item.put("recordedAt", rs.getObject("recorded_at", OffsetDateTime.class));
        item.put("therapySessionId", rs.getObject("therapy_session_id", UUID.class));
        item.put("sessionNumber", rs.getObject("session_number", Short.class));
        item.put("versionNumber", rs.getInt("version_number"));
        item.put("approvalStatus", rs.getString("approval_status"));
        item.put("sharedWithCustomer", rs.getBoolean("shared_with_customer"));
        item.put("author", rs.getString("author"));
        item.put("sessionType", rs.getString("session_type"));
        item.put("healerName", rs.getString("healer_name"));
        item.put("progressPayload", parsePayload(rs.getString("progress_payload")));
        return item;
    }

    private Map<String, Object> mapVersion(ResultSet rs) throws SQLException {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("entryType", rs.getString("entry_type"));
        item.put("therapySessionId", rs.getObject("therapy_session_id", UUID.class));
        item.put("versionGroupId", rs.getObject("version_group_id", UUID.class));
        item.put("versionNumber", rs.getInt("version_number"));
        item.put("approvalStatus", rs.getString("approval_status"));
        item.put("approvalSubmissionId",
            rs.getObject("approval_submission_id", UUID.class));
        return item;
    }

    private Map<String, Object> customerSafeEntry(Map<String, Object> entry) {
        Map<String, Object> safe = new LinkedHashMap<>(entry);
        Map<String, Object> payload = new LinkedHashMap<>(payload(entry));
        List<String> visible = stringList(payload.get("customerVisibleMetrics"));
        if (!visible.contains("primaryConcern")) payload.remove("primaryConcern");
        if (!visible.contains("customerReportedSymptoms"))
            payload.remove("customerReportedSymptoms");
        if (!visible.contains("symptomFrequency")) payload.remove("symptomFrequency");
        if (!visible.contains("functionalImpact")) payload.remove("functionalImpact");
        if (!visible.contains("initialWellbeing")) payload.remove("initialWellbeing");
        if (!visible.contains("customerReportedExperience"))
            payload.remove("customerReportedExperience");
        if (!visible.contains("symptomChanges")) payload.remove("symptomChanges");
        if (!visible.contains("improvementOrWorsening"))
            payload.remove("improvementOrWorsening");
        if (!visible.contains("customerFeedback")) payload.remove("customerFeedback");
        if (!visible.contains("practitionerObservations"))
            payload.remove("practitionerObservations");
        if (!visible.contains("practitionerRemarks")) payload.remove("practitionerRemarks");
        if (!visible.contains("customerSatisfactionScore"))
            payload.remove("customerSatisfactionScore");
        if (!visible.contains("followUpRequirements"))
            payload.remove("followUpRequirements");
        if (!visible.contains("assessmentMethodology"))
            payload.remove("assessmentMethodology");
        if (!visible.contains("measurements")) payload.remove("measurements");
        payload.remove("progressPending");
        payload.remove("supportingDocumentIds");
        safe.put("progressPayload", payload);
        safe.remove("author");
        return safe;
    }

    private Map<String, Object> payload(ProgressEntryRequest request) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("primaryConcern", request.primaryConcern());
        payload.put("customerReportedSymptoms", request.customerReportedSymptoms());
        payload.put("symptomFrequency", request.symptomFrequency());
        payload.put("functionalImpact", request.functionalImpact());
        payload.put("initialWellbeing", request.initialWellbeing());
        payload.put("assessmentMethodology", request.assessmentMethodology());
        payload.put("customerReportedExperience", request.customerReportedExperience());
        payload.put("symptomChanges", request.symptomChanges());
        payload.put("improvementOrWorsening", request.improvementOrWorsening());
        payload.put("customerFeedback", request.customerFeedback());
        payload.put("practitionerObservations", request.practitionerObservations());
        payload.put("followUpRequirements", request.followUpRequirements());
        payload.put("customerSatisfactionScore", request.customerSatisfactionScore());
        payload.put("practitionerRemarks", request.practitionerRemarks());
        payload.put("supportingDocumentIds",
            request.supportingDocumentIds() == null
                ? List.of() : request.supportingDocumentIds());
        payload.put("measurements",
            request.measurements() == null ? List.of() : request.measurements());
        payload.put("customerVisibleMetrics",
            request.customerVisibleMetrics() == null
                ? List.of() : request.customerVisibleMetrics());
        return payload;
    }

    private void validateMeasurements(List<Map<String, Object>> measurements) {
        if (measurements == null) return;
        java.util.Set<String> keys = new java.util.HashSet<>();
        for (Map<String, Object> metric : measurements) {
            if (metric == null) {
                throw bad("INVALID_PROGRESS_MEASUREMENT",
                    "Progress measurements cannot contain empty items.");
            }
            Object keyValue = metric.get("metricKey");
            String key = keyValue instanceof String value && StringUtils.hasText(value) ? value : null;
            if (key == null || !keys.add(key)) {
                throw bad("INVALID_PROGRESS_MEASUREMENT",
                    "Each progress measurement requires a unique metric key.");
            }
            Number value = number(metric.get("value"));
            Map<String, Object> scale = null;
            if (metric.get("scale") instanceof Map<?, ?> rawScale) {
                Map<String, Object> mutableScale = new LinkedHashMap<>();
                for (Map.Entry<?, ?> scaleEntry : rawScale.entrySet()) {
                    mutableScale.put(String.valueOf(scaleEntry.getKey()), scaleEntry.getValue());
                }
                scale = mutableScale;
            }
            Number minimum = scale == null ? null : number(scale.get("min"));
            Number maximum = scale == null ? null : number(scale.get("max"));
            String direction = String.valueOf(metric.get("direction"));
            String reporter = String.valueOf(metric.get("reporter"));
            if (value == null || !Double.isFinite(value.doubleValue())
                || minimum == null || maximum == null
                || !Double.isFinite(minimum.doubleValue())
                || !Double.isFinite(maximum.doubleValue())
                || minimum.doubleValue() < 0
                || maximum.doubleValue() <= minimum.doubleValue()
                || value.doubleValue() < minimum.doubleValue()
                || value.doubleValue() > maximum.doubleValue()
                || !List.of("LOWER_IS_BETTER", "HIGHER_IS_BETTER").contains(direction)
                || !List.of("CUSTOMER", "HEALER").contains(reporter)
                || !StringUtils.hasText(String.valueOf(metric.get("label")))
                || !List.of("SYMPTOM", "WELLBEING")
                    .contains(String.valueOf(metric.get("category")).toUpperCase(Locale.ROOT))) {
                throw bad("INVALID_PROGRESS_MEASUREMENT",
                    "Progress measurements must have a valid score, scale, category, direction, and reporter.");
            }
            String expectedDirection = switch (key.toLowerCase(Locale.ROOT)) {
                case "symptomseverity", "severity", "stresslevel" -> "LOWER_IS_BETTER";
                case "physicalcomfort", "emotionalwellbeing", "sleepquality", "energylevel" ->
                    "HIGHER_IS_BETTER";
                default -> null;
            };
            if (expectedDirection != null && !expectedDirection.equals(direction)) {
                throw bad("INVALID_PROGRESS_MEASUREMENT_DIRECTION",
                    "The direction does not match the selected wellness metric.");
            }
            if (("symptomSeverity".equalsIgnoreCase(key)
                    || "severity".equalsIgnoreCase(key))
                && (minimum.doubleValue() != 0 || maximum.doubleValue() != 10)) {
                throw bad("INVALID_SYMPTOM_SEVERITY_SCALE",
                    "Symptom severity must use a 0 to 10 scale.");
            }
        }
    }

    private Map<String, Object> payload(Map<String, Object> entry) {
        Object value = entry.get("progressPayload");
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            map.forEach((key, item) -> result.put(String.valueOf(key), item));
            return result;
        }
        return Map.of();
    }

    private List<Map<String, Object>> measurements(Map<String, Object> payload) {
        Object value = payload.get("measurements");
        if (!(value instanceof List<?> list)) return List.of();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : list) {
            if (item instanceof Map<?, ?> map) {
                Map<String, Object> metric = new LinkedHashMap<>();
                map.forEach((key, entry) -> metric.put(String.valueOf(key), entry));
                result.add(metric);
            }
        }
        return result;
    }

    private List<String> stringList(Object value) {
        if (!(value instanceof List<?> list)) return List.of();
        return list.stream().map(String::valueOf).toList();
    }

    private void validateSession(UUID caseId, UUID sessionId, String entryType) {
        if (sessionId == null) {
            if ("SESSION_UPDATE".equals(entryType)) {
                throw bad("SESSION_ID_REQUIRED",
                    "A completed session ID is required for a session update.");
            }

            return;
        }
        Map<String, Object> session = jdbc.query("""
            SELECT ts.case_episode_id,ts.status
            FROM auralife.therapy_sessions ts WHERE ts.id=?
            """, (rs, row) -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("caseId", rs.getObject("case_episode_id", UUID.class));
                item.put("status", rs.getString("status"));
                return item;
            }, sessionId).stream().findFirst()
            .orElseThrow(() -> bad("SESSION_NOT_FOUND", "The session was not found."));
        if (!caseId.equals(session.get("caseId"))) {
            throw bad("SESSION_CASE_MISMATCH",
                "The session does not belong to the selected case.");
        }
        if ("SESSION_UPDATE".equals(entryType)
            && !"COMPLETED".equals(session.get("status"))) {
            throw bad("SESSION_NOT_COMPLETED",
                "Progress updates require a completed session.");
        }
    }

    private void validateSupportingDocuments(UUID caseId, List<UUID> documentIds) {
        if (documentIds == null || documentIds.isEmpty()) return;
        for (UUID documentId : documentIds) {
            Integer count = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.case_documents
                WHERE id=? AND case_episode_id=?
                """, Integer.class, documentId, caseId);
            if (count == null || count == 0) {
                throw bad("DOCUMENT_CASE_MISMATCH",
                    "A supporting document does not belong to the selected case.");
            }
        }
    }

    private void requireAssignedCase(UUID userId, UUID caseId) {
        UUID healerId = healers.findByUserId(userId)
            .orElseThrow(() -> forbidden("HEALER_PROFILE_NOT_FOUND",
                "No active healer profile is linked to this login."))
            .getId();
        Integer assigned = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.case_assignment_history
            WHERE case_episode_id=? AND healer_id=? AND unassigned_at IS NULL
            """, Integer.class, caseId, healerId);
        if (assigned == null || assigned == 0) {
            throw forbidden("CASE_NOT_ASSIGNED",
                "This healer is not authorized to access the case.");
        }
    }

    private void requireCase(UUID caseId) {
        Integer count = jdbc.queryForObject(
            "SELECT count(*) FROM auralife.case_episodes WHERE id=?",
            Integer.class, caseId);
        if (count == null || count == 0) {
            throw bad("CASE_NOT_FOUND", "The case was not found.");
        }
    }

    private Map<String, Object> parsePayload(String value) {
        if (!StringUtils.hasText(value)) return Map.of();
        try {
            return mapper.readValue(value, new TypeReference<Map<String, Object>>() {});
        } catch (JacksonException ex) {
            throw new IllegalStateException("Stored progress payload is invalid.", ex);
        }
    }

    private static OffsetDateTime latestOffsetDateTime(List<Map<String, Object>> entries,
        String key) {
        OffsetDateTime latest = null;
        for (Map<String, Object> entry : entries) {
            Object value = entry.get(key);
            if (value instanceof OffsetDateTime date
                && (latest == null || date.isAfter(latest))) {
                latest = date;
            }
        }
        return latest;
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
            throw new IllegalStateException("Progress payload could not be serialized.", ex);
        }
    }

    private Number number(Object value) {
        if (value instanceof Number number) return number;
        try {
            return value == null ? null : Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private boolean hasText(Object value) {
        return value != null && StringUtils.hasText(String.valueOf(value));
    }

    private ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    private ApiException forbidden(String code, String message) {
        return new ApiException(HttpStatus.FORBIDDEN, code, message);
    }
}
