package com.auralife.api.service;

import com.auralife.api.exception.ApiException;
import com.auralife.api.time.IndiaTime;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.core.type.TypeReference;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClinicalJourneyAnalyticsService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public ClinicalJourneyAnalyticsService(JdbcTemplate jdbc,ObjectMapper mapper) {
        this.jdbc=jdbc;
        this.mapper=mapper;
    }

    @Transactional(readOnly=true)
    public Map<String,Object> clinical(LocalDate from,LocalDate to,UUID customerId,UUID caseId,
        UUID healerId,String status,String sessionType,String sessionStatus,String search,
        String sortBy,String sortDirection,int page,int size) {
        return clinicalScoped(from,to,customerId,caseId,healerId,status,sessionType,
            sessionStatus,search,sortBy,sortDirection,page,size,null);
    }

    @Transactional(readOnly=true)
    public Map<String,Object> healerClinical(UUID userId,LocalDate from,LocalDate to,
        UUID customerId,UUID caseId,String status,String sessionType,String sessionStatus,
        String search,String sortBy,String sortDirection,int page,int size) {
        List<UUID> healerIds=jdbc.query("""
            SELECT id FROM auralife.healers WHERE user_id=? AND active=true
            """,(rs,row)->rs.getObject("id",UUID.class),userId);
        if(healerIds.isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN,"HEALER_PROFILE_NOT_FOUND",
                "No active healer profile is linked to this login.");
        }
        return clinicalScoped(from,to,customerId,caseId,healerIds.get(0),status,
            sessionType,sessionStatus,search,sortBy,sortDirection,page,size,
            healerIds.get(0));
    }

    private Map<String,Object> clinicalScoped(LocalDate from,LocalDate to,
        UUID customerId,UUID caseId,UUID healerId,String status,String sessionType,
        String sessionStatus,String search,String sortBy,String sortDirection,int page,
        int size,UUID accessHealerId) {
        LocalDate end=to==null?LocalDate.now(IndiaTime.ZONE):to;
        LocalDate start=from==null?end.minusDays(29):from;
        if(end.isBefore(start)) throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_DATE_RANGE","End date must be on or after start date.");
        int safePage=Math.max(page,0),safeSize=Math.max(1,Math.min(size,100));
        long offset=(long)safePage*safeSize;
        String sortColumn=switch(sortBy==null?"":sortBy) {
            case "customerName" -> "c.full_name";
            case "status" -> "ce.status";
            case "completedSessions" -> "completed_sessions";
            case "latestAssessmentAt" -> "latest_assessment_at";
            default -> "ce.start_date";
        };
        String direction="asc".equalsIgnoreCase(sortDirection)?"ASC":"DESC";
        OffsetDateTime lo=start.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime(),hi=end.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        Map<String,Object> result=new LinkedHashMap<>(); result.put("range",Map.of("from",start,"to",end));
        String filters="""
          AND (?::uuid IS NULL OR ce.customer_id=?)
          AND (?::uuid IS NULL OR ce.id=?)
          AND (?::uuid IS NULL OR EXISTS (SELECT 1 FROM auralife.case_assignment_history fh
               WHERE fh.case_episode_id=ce.id AND fh.healer_id=? AND fh.unassigned_at IS NULL))
          AND (?::uuid IS NULL OR EXISTS (SELECT 1 FROM auralife.case_assignment_history ah
               WHERE ah.case_episode_id=ce.id AND ah.healer_id=? AND ah.unassigned_at IS NULL))
          AND (?::varchar IS NULL OR ce.status=?)
          AND (?::varchar IS NULL OR ce.title ILIKE '%'||?||'%' OR c.full_name ILIKE '%'||?||'%'
               OR ce.case_ref ILIKE '%'||?||'%'
               OR COALESCE(ce.primary_wellness_concern,ce.primary_ailment,'') ILIKE '%'||?||'%'
               OR c.id::text ILIKE '%'||?||'%')
          AND (?::varchar IS NULL OR EXISTS (SELECT 1 FROM auralife.therapy_sessions st
               JOIN auralife.appointments sa ON sa.id=st.appointment_id
               WHERE st.case_episode_id=ce.id AND sa.session_type=?))
          AND (?::varchar IS NULL OR EXISTS (SELECT 1 FROM auralife.therapy_sessions st
               WHERE st.case_episode_id=ce.id AND st.status=?))
          """;
        Object[] caseFilterArgs={end,start,customerId,customerId,caseId,caseId,healerId,healerId,
            accessHealerId,accessHealerId,status,status,search,search,search,search,search,
            search,sessionType,sessionType,sessionStatus,sessionStatus};
        result.put("summary",clinicalSummary(caseFilterArgs,filters,lo,hi,start,end,
            sessionType,sessionStatus));
        String caseSql="""
          SELECT ce.id,ce.case_ref,ce.title,COALESCE(ce.primary_wellness_concern,ce.primary_ailment) AS primary_ailment,ce.start_date,ce.completion_date,ce.status,c.id AS customer_id,c.full_name AS customer_name,ce.healer_id,
            h.display_name AS healer_name,COALESCE((SELECT p.session_count FROM auralife.healing_plans hp
              JOIN auralife.programs p ON p.id=hp.program_id WHERE hp.case_episode_id=ce.id
              ORDER BY hp.created_at DESC LIMIT 1),0) AS planned_sessions,
            (SELECT count(*) FROM auralife.appointments a JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
             WHERE a.case_episode_id=ce.id AND ts.status='COMPLETED') AS completed_sessions,
            GREATEST(
              (SELECT max(vf.submitted_at) FROM auralife.voice_feedback vf WHERE vf.case_episode_id=ce.id),
              (SELECT max(cn.recorded_at) FROM auralife.case_notes cn
               WHERE cn.case_episode_id=ce.id AND cn.is_current=true
                 AND cn.entry_type IN ('BASELINE','SESSION_UPDATE','OBSERVATION','FINAL_ASSESSMENT')
                 AND COALESCE(cn.progress_payload->>'progressPending','false')<>'true')
            ) AS latest_assessment_at,
            EXISTS(SELECT 1 FROM auralife.case_notes final_note
              WHERE final_note.case_episode_id=ce.id AND final_note.entry_type='FINAL_ASSESSMENT'
                AND final_note.is_current=true AND final_note.approval_status='APPROVED')
              AS final_assessment_completed,
            (SELECT vf.discomfort_average FROM auralife.voice_feedback vf
             WHERE vf.case_episode_id=ce.id AND vf.discomfort_average IS NOT NULL
             ORDER BY vf.submitted_at LIMIT 1) AS baseline_self_report,
            (SELECT vf.discomfort_average FROM auralife.voice_feedback vf
             WHERE vf.case_episode_id=ce.id AND vf.discomfort_average IS NOT NULL
             ORDER BY vf.submitted_at DESC LIMIT 1) AS latest_self_report,
            (SELECT jsonb_agg(jsonb_build_object('date',vf.submitted_at,'score',vf.discomfort_average) ORDER BY vf.submitted_at)
             FROM auralife.voice_feedback vf WHERE vf.case_episode_id=ce.id) AS self_report_history,
            (SELECT jsonb_agg(jsonb_build_object('date',vf.submitted_at,'indicators',vf.discomfort_scores) ORDER BY vf.submitted_at)
             FROM auralife.voice_feedback vf WHERE vf.case_episode_id=ce.id) AS indicator_history,
            (SELECT jsonb_agg(jsonb_build_object('date',cn.recorded_at,'entryType',cn.entry_type,
                'sessionNumber',ts.session_number,'measurements',cn.progress_payload->'measurements',
                'content',cn.content,'customerFeedback',cn.progress_payload->>'customerFeedback',
                'observations',cn.progress_payload->>'practitionerObservations',
                'satisfaction',cn.progress_payload->'customerSatisfactionScore')
                ORDER BY cn.recorded_at)
             FROM auralife.case_notes cn
             LEFT JOIN auralife.therapy_sessions ts ON ts.id=cn.therapy_session_id
             WHERE cn.case_episode_id=ce.id AND cn.is_current=true) AS progress_history,
            (SELECT jsonb_agg(jsonb_build_object('date',vf.submitted_at,'language',vf.language,
                'comments',COALESCE(vf.transcript_corrected,vf.transcript_original,vf.transcript_english,vf.transcript_tamil),
                'indicators',vf.discomfort_scores,'score',vf.discomfort_average)
                ORDER BY vf.submitted_at)
             FROM auralife.voice_feedback vf WHERE vf.case_episode_id=ce.id) AS feedback_history
          FROM auralife.case_episodes ce JOIN auralife.customers c ON c.id=ce.customer_id
          LEFT JOIN auralife.healers h ON h.id=ce.healer_id
          WHERE ce.start_date<=? AND (ce.completion_date IS NULL OR ce.completion_date>=?)
          """+filters+" ORDER BY "+sortColumn+" "+direction+" NULLS LAST,c.full_name LIMIT ? OFFSET ?";
        Integer totalCases=jdbc.queryForObject("""
          SELECT count(*) FROM auralife.case_episodes ce
          JOIN auralife.customers c ON c.id=ce.customer_id
          WHERE ce.start_date<=? AND (ce.completion_date IS NULL OR ce.completion_date>=?)
          """+filters,Integer.class,caseFilterArgs);
        result.put("pagination",Map.of("page",safePage,"size",safeSize,"total",totalCases==null?0:totalCases,
            "totalPages",totalCases==null||totalCases==0?0:(totalCases+safeSize-1)/safeSize));
        result.put("cases",jdbc.query(caseSql,(rs,row)->{
              Map<String,Object> m=new LinkedHashMap<>();m.put("caseId",rs.getObject("id",UUID.class));m.put("caseRef",rs.getString("case_ref"));m.put("title",rs.getString("title"));m.put("primaryConcern",rs.getString("primary_ailment"));m.put("startDate",rs.getObject("start_date",LocalDate.class));m.put("completionDate",rs.getObject("completion_date",LocalDate.class));m.put("status",rs.getString("status"));m.put("customerId",rs.getObject("customer_id",UUID.class));m.put("customerName",rs.getString("customer_name"));m.put("healerId",rs.getObject("healer_id",UUID.class));m.put("healerName",rs.getString("healer_name"));m.put("plannedSessions",rs.getInt("planned_sessions"));m.put("completedSessions",rs.getInt("completed_sessions"));m.put("latestAssessmentAt",rs.getObject("latest_assessment_at",OffsetDateTime.class));m.put("finalAssessmentCompleted",rs.getBoolean("final_assessment_completed"));m.put("baselineSelfReportedScore",rs.getBigDecimal("baseline_self_report"));m.put("latestSelfReportedScore",rs.getBigDecimal("latest_self_report"));m.put("selfReportedHistory",rs.getString("self_report_history"));m.put("indicatorHistory",rs.getString("indicator_history"));m.put("progressHistory",rs.getString("progress_history"));m.put("feedbackHistory",rs.getString("feedback_history"));return m;
          },concat(caseFilterArgs,new Object[]{safeSize,offset})));
        result.put("healerOperations",jdbc.query("""
          SELECT h.id,h.display_name,
            count(DISTINCT ce.id) FILTER(WHERE ce.status='ACTIVE') AS assigned_cases,
            count(DISTINCT ts.id) AS completed_sessions,
            count(DISTINCT ts.id) FILTER(WHERE
              EXISTS(SELECT 1 FROM auralife.case_notes cn WHERE cn.therapy_session_id=ts.id
                AND cn.is_current=true AND cn.entry_type IN ('SESSION_UPDATE','BASELINE')
                AND COALESCE(cn.progress_payload->>'progressPending','false')<>'true')
              OR EXISTS(SELECT 1 FROM auralife.clinical_session_logs csl
                WHERE csl.therapy_session_id=ts.id)
              OR EXISTS(SELECT 1 FROM auralife.healer_session_entries hse
                WHERE hse.therapy_session_id=ts.id AND hse.status='COMPLETED')) AS progress_entries,
            count(DISTINCT ts.id) FILTER(WHERE
              EXISTS(SELECT 1 FROM auralife.session_reports sr
                WHERE sr.therapy_session_id=ts.id AND sr.submitted_at IS NOT NULL)
              OR EXISTS(SELECT 1 FROM auralife.healer_session_entries hse
                WHERE hse.therapy_session_id=ts.id AND hse.status='COMPLETED')) AS documented_sessions,
            count(DISTINCT ts.id) FILTER(WHERE
              EXISTS(SELECT 1 FROM auralife.voice_feedback vf WHERE vf.therapy_session_id=ts.id)
              OR EXISTS(SELECT 1 FROM auralife.case_notes cn WHERE cn.therapy_session_id=ts.id
                AND cn.is_current=true AND cn.entry_type='CUSTOMER_FEEDBACK')) AS feedback_sessions,
            count(DISTINCT ts.id) FILTER(WHERE
              NOT EXISTS(SELECT 1 FROM auralife.session_reports sr
                WHERE sr.therapy_session_id=ts.id AND sr.submitted_at IS NOT NULL)
              AND NOT EXISTS(SELECT 1 FROM auralife.healer_session_entries hse
                WHERE hse.therapy_session_id=ts.id AND hse.status='COMPLETED')) AS pending_reports,
            count(DISTINCT ce.id) FILTER(WHERE ce.status='ACTIVE' AND
              GREATEST(
                COALESCE((SELECT max(cn.recorded_at) FROM auralife.case_notes cn
                  WHERE cn.case_episode_id=ce.id AND cn.is_current=true
                    AND cn.entry_type IN ('BASELINE','SESSION_UPDATE','OBSERVATION','FINAL_ASSESSMENT')
                    AND COALESCE(cn.progress_payload->>'progressPending','false')<>'true'),
                  ce.start_date::timestamp AT TIME ZONE 'Asia/Kolkata'),
                COALESCE((SELECT max(vf.submitted_at) FROM auralife.voice_feedback vf
                  WHERE vf.case_episode_id=ce.id),
                  ce.start_date::timestamp AT TIME ZONE 'Asia/Kolkata'))
                < now()-interval '30 days') AS case_review_requirements
          FROM auralife.healers h
          LEFT JOIN auralife.case_episodes ce ON EXISTS(
            SELECT 1 FROM auralife.case_assignment_history assigned
            WHERE assigned.case_episode_id=ce.id AND assigned.healer_id=h.id
              AND assigned.unassigned_at IS NULL)
          LEFT JOIN auralife.appointments a ON a.case_episode_id=ce.id AND a.healer_id=h.id
          LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
            AND ts.status='COMPLETED'
            AND COALESCE(ts.actual_end_at,a.scheduled_start_at)>=?
            AND COALESCE(ts.actual_end_at,a.scheduled_start_at)<?
          WHERE h.active=true AND (?::uuid IS NULL OR h.id=?)
          GROUP BY h.id,h.display_name ORDER BY h.display_name
          """,(rs,row)->{
                Map<String,Object> item=new LinkedHashMap<>();
                item.put("healerId",rs.getObject("id"));
                item.put("name",rs.getString("display_name"));
                long completed=rs.getLong("completed_sessions");
                item.put("assignedCases",rs.getLong("assigned_cases"));
                item.put("completedSessions",completed);
                item.put("progressEntries",rs.getLong("progress_entries"));
                item.put("documentationCompletionRate",completed==0?0:
                    Math.round(1000d*rs.getLong("documented_sessions")/completed)/10d);
                item.put("progressEntryCompletionRate",completed==0?0:
                    Math.round(1000d*rs.getLong("progress_entries")/completed)/10d);
                item.put("customerFeedbackCollectionRate",completed==0?0:
                    Math.round(1000d*rs.getLong("feedback_sessions")/completed)/10d);
                item.put("pendingProgressEntries",completed-rs.getLong("progress_entries"));
                item.put("pendingSessionReports",rs.getLong("pending_reports"));
                item.put("caseReviewRequirements",rs.getLong("case_review_requirements"));
                return item;
            },lo,hi,accessHealerId,accessHealerId));
        appendVisualAnalytics(result,caseFilterArgs,filters,start,end,lo,hi,
            sessionType,sessionStatus);
        return result;
    }

    private void appendVisualAnalytics(Map<String,Object> result,Object[] caseArgs,
        String filters,LocalDate start,LocalDate end,OffsetDateTime lo,OffsetDateTime hi,
        String sessionType,String sessionStatus) {
        String scopedCases="""
          SELECT ce.id,ce.status,ce.start_date,ce.completion_date,ce.created_at,ce.healer_id,
            c.full_name,ce.case_ref
          FROM auralife.case_episodes ce
          JOIN auralife.customers c ON c.id=ce.customer_id
          WHERE ce.start_date<=? AND (ce.completion_date IS NULL OR ce.completion_date>=?)
          """+filters;
        result.put("caseStatusDistribution",jdbc.query("""
          SELECT ce.status,count(*) AS case_count
          FROM auralife.case_episodes ce JOIN auralife.customers c ON c.id=ce.customer_id
          WHERE ce.start_date<=? AND (ce.completion_date IS NULL OR ce.completion_date>=?)
          """+filters+" GROUP BY ce.status ORDER BY ce.status",
            (rs,row)->Map.<String,Object>of("status",rs.getString("status"),
                "count",rs.getLong("case_count")),caseArgs));
        result.put("sessionDocumentation",jdbc.queryForMap("""
          WITH scoped_cases AS (
          """+scopedCases+"""
          ), sessions AS (
            SELECT ts.id,ts.status,
              (EXISTS(SELECT 1 FROM auralife.case_notes cn WHERE cn.therapy_session_id=ts.id
                AND cn.is_current=true AND cn.entry_type IN ('SESSION_UPDATE','BASELINE')
                AND COALESCE(cn.progress_payload->>'progressPending','false')<>'true')
               OR EXISTS(SELECT 1 FROM auralife.clinical_session_logs csl
                WHERE csl.therapy_session_id=ts.id)
               OR EXISTS(SELECT 1 FROM auralife.healer_session_entries hse
                WHERE hse.therapy_session_id=ts.id AND hse.status='COMPLETED')) AS has_progress,
              (EXISTS(SELECT 1 FROM auralife.voice_feedback vf WHERE vf.therapy_session_id=ts.id)
               OR EXISTS(SELECT 1 FROM auralife.case_notes cn WHERE cn.therapy_session_id=ts.id
                AND cn.is_current=true AND cn.entry_type='CUSTOMER_FEEDBACK')) AS has_feedback,
              EXISTS(SELECT 1 FROM auralife.session_reports sr WHERE sr.therapy_session_id=ts.id
                AND sr.submitted_at IS NOT NULL) AS has_report
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            JOIN scoped_cases sc ON sc.id=ts.case_episode_id
            WHERE COALESCE(ts.actual_end_at,a.scheduled_start_at)>=?
              AND COALESCE(ts.actual_end_at,a.scheduled_start_at)<?
              AND (?::varchar IS NULL OR a.session_type=?)
              AND (?::varchar IS NULL OR ts.status=?)
          )
          SELECT count(*) AS total_sessions,
            count(*) FILTER(WHERE status='COMPLETED') AS completed_sessions,
            count(*) FILTER(WHERE status='COMPLETED' AND has_progress) AS progress_entries,
            count(*) FILTER(WHERE status='COMPLETED' AND NOT has_feedback) AS missing_feedback,
            count(*) FILTER(WHERE status='COMPLETED' AND has_feedback) AS feedback_sessions,
            count(*) FILTER(WHERE status='COMPLETED' AND has_report) AS submitted_reports,
            count(*) FILTER(WHERE status='COMPLETED' AND NOT has_report) AS pending_reports
          FROM sessions
          """,concat(caseArgs,new Object[]{lo,hi,sessionType,sessionType,sessionStatus,sessionStatus})));
        result.put("sessionProgressTrend",jdbc.query("""
          WITH scoped_cases AS (
          """+scopedCases+"""
          )
          SELECT ts.id AS session_id,ts.case_episode_id,sc.case_ref,sc.full_name AS customer_name,
            ts.session_number,ts.status,COALESCE(ts.actual_end_at,a.scheduled_start_at) AS session_date,
            a.session_type,sc.healer_id,
            EXISTS(SELECT 1 FROM auralife.case_notes cn WHERE cn.therapy_session_id=ts.id
              AND cn.is_current=true AND cn.entry_type IN ('SESSION_UPDATE','BASELINE')
              AND COALESCE(cn.progress_payload->>'progressPending','false')<>'true')
              OR EXISTS(SELECT 1 FROM auralife.clinical_session_logs csl WHERE csl.therapy_session_id=ts.id)
              OR EXISTS(SELECT 1 FROM auralife.healer_session_entries hse
                WHERE hse.therapy_session_id=ts.id AND hse.status='COMPLETED') AS progress_available,
            EXISTS(SELECT 1 FROM auralife.voice_feedback vf WHERE vf.therapy_session_id=ts.id)
              OR EXISTS(SELECT 1 FROM auralife.case_notes cn WHERE cn.therapy_session_id=ts.id
                AND cn.is_current=true AND cn.entry_type='CUSTOMER_FEEDBACK') AS feedback_available,
            EXISTS(SELECT 1 FROM auralife.session_reports sr WHERE sr.therapy_session_id=ts.id
              AND sr.submitted_at IS NOT NULL)
              OR EXISTS(SELECT 1 FROM auralife.healer_session_entries hse
                WHERE hse.therapy_session_id=ts.id AND hse.status='COMPLETED') AS report_available,
            (SELECT vf.discomfort_average FROM auralife.voice_feedback vf
              WHERE vf.therapy_session_id=ts.id ORDER BY vf.submitted_at DESC LIMIT 1) AS self_reported_score
          FROM auralife.therapy_sessions ts
          JOIN auralife.appointments a ON a.id=ts.appointment_id
          JOIN scoped_cases sc ON sc.id=ts.case_episode_id
          WHERE COALESCE(ts.actual_end_at,a.scheduled_start_at)>=?
            AND COALESCE(ts.actual_end_at,a.scheduled_start_at)<?
            AND (?::varchar IS NULL OR a.session_type=?)
            AND (?::varchar IS NULL OR ts.status=?)
          ORDER BY session_date,sc.case_ref,ts.session_number
          LIMIT 500
          """,(rs,row)->{
                Map<String,Object> item=new LinkedHashMap<>();
                item.put("sessionId",rs.getObject("session_id",UUID.class));
                item.put("caseId",rs.getObject("case_episode_id",UUID.class));
                item.put("caseRef",rs.getString("case_ref"));
                item.put("customerName",rs.getString("customer_name"));
                item.put("sessionNumber",rs.getObject("session_number"));
                item.put("status",rs.getString("status"));
                item.put("date",rs.getObject("session_date",OffsetDateTime.class));
                item.put("sessionType",rs.getString("session_type"));
                item.put("healerId",rs.getObject("healer_id",UUID.class));
                item.put("progressAvailable",rs.getBoolean("progress_available"));
                item.put("feedbackAvailable",rs.getBoolean("feedback_available"));
                item.put("reportAvailable",rs.getBoolean("report_available"));
                item.put("selfReportedScore",rs.getBigDecimal("self_reported_score"));
                return item;
            },concat(caseArgs,new Object[]{lo,hi,sessionType,sessionType,sessionStatus,sessionStatus})));
        result.put("monthlyCaseActivity",jdbc.query("""
          WITH months AS (
            SELECT generate_series(date_trunc('month',?::date),date_trunc('month',?::date),
              interval '1 month')::date AS month
          ), scoped_cases AS (
          """+scopedCases+"""
          )
          SELECT m.month,
            count(DISTINCT sc.id) FILTER(WHERE (sc.created_at AT TIME ZONE 'Asia/Kolkata')>=m.month
              AND (sc.created_at AT TIME ZONE 'Asia/Kolkata')<m.month+interval '1 month') AS new_cases,
            count(DISTINCT sc.id) FILTER(WHERE sc.status='COMPLETED'
              AND sc.completion_date>=m.month
              AND sc.completion_date<m.month+interval '1 month') AS completed_cases,
            count(DISTINCT ts.id) FILTER(WHERE ts.status='COMPLETED'
              AND (COALESCE(ts.actual_end_at,a.scheduled_start_at) AT TIME ZONE 'Asia/Kolkata')>=m.month
              AND (COALESCE(ts.actual_end_at,a.scheduled_start_at) AT TIME ZONE 'Asia/Kolkata')<m.month+interval '1 month') AS completed_sessions
          FROM months m LEFT JOIN scoped_cases sc ON true
          LEFT JOIN auralife.therapy_sessions ts ON ts.case_episode_id=sc.id
          LEFT JOIN auralife.appointments a ON a.id=ts.appointment_id
          GROUP BY m.month ORDER BY m.month
          """,(rs,row)->Map.<String,Object>of("month",rs.getObject("month",LocalDate.class),
                "newCases",rs.getLong("new_cases"),"completedCases",rs.getLong("completed_cases"),
                "completedSessions",rs.getLong("completed_sessions")),
            concat(new Object[]{start,end},caseArgs)));
        result.put("feedbackTrends",jdbc.query("""
          WITH scoped_cases AS (
          """+scopedCases+"""
          )
          SELECT date_trunc('month',vf.submitted_at AT TIME ZONE 'Asia/Kolkata')::date AS month,
            count(*) AS submissions,
            count(*) FILTER(WHERE vf.language='EN') AS english_submissions,
            count(*) FILTER(WHERE vf.language='TA') AS tamil_submissions
          FROM auralife.voice_feedback vf
          JOIN scoped_cases sc ON sc.id=vf.case_episode_id
          WHERE vf.submitted_at>=? AND vf.submitted_at<?
          GROUP BY date_trunc('month',vf.submitted_at AT TIME ZONE 'Asia/Kolkata')::date
          ORDER BY month
          """,(rs,row)->{
                Map<String,Object> item=new LinkedHashMap<>();
                item.put("month",rs.getObject("month",LocalDate.class));
                item.put("submissions",rs.getLong("submissions"));
                item.put("englishSubmissions",rs.getLong("english_submissions"));
                item.put("tamilSubmissions",rs.getLong("tamil_submissions"));
                return item;
            },concat(caseArgs,new Object[]{lo,hi})));
        result.put("insights",buildInsights(result));
    }

    private List<Map<String,Object>> buildInsights(Map<String,Object> analytics) {
        List<Map<String,Object>> insights=new java.util.ArrayList<>();
        Object rawSessions=analytics.get("sessionProgressTrend");
        if(rawSessions instanceof List<?> sessions) {
            Map<Object,List<Map<?,?>>> missingProgressByCase=new LinkedHashMap<>();
            for(Object raw:sessions) {
                if(!(raw instanceof Map<?,?> session)
                    || !"COMPLETED".equals(session.get("status"))) continue;
                if(Boolean.FALSE.equals(session.get("feedbackAvailable"))) {
                    Map<String,Object> evidence=new LinkedHashMap<>();
                    evidence.put("sessionId",session.get("sessionId"));
                    evidence.put("caseId",session.get("caseId"));
                    evidence.put("caseRef",session.get("caseRef"));
                    evidence.put("sessionNumber",session.get("sessionNumber"));
                    addInsight(insights,"CUSTOMER_FEEDBACK_PENDING","Customer feedback pending",
                        "A completed session has no customer feedback record.",session.get("date"),evidence);
                }
                if(Boolean.FALSE.equals(session.get("progressAvailable"))) {
                    missingProgressByCase.computeIfAbsent(session.get("caseId"),ignored->
                        new java.util.ArrayList<>()).add((Map<?,?>)session);
                }
            }
            for(List<Map<?,?>> missing:missingProgressByCase.values()) {
                if(missing.size()<2) continue;
                Map<?,?> latest=missing.get(missing.size()-1);
                Map<String,Object> evidence=new LinkedHashMap<>();
                evidence.put("caseId",latest.get("caseId"));
                evidence.put("caseRef",latest.get("caseRef"));
                evidence.put("customerName",latest.get("customerName"));
                evidence.put("sessionsWithoutProgress",missing.size());
                addInsight(insights,"MULTIPLE_SESSIONS_WITHOUT_PROGRESS",
                    "Multiple sessions lack progress entries",
                    "Review the session documentation for this case.",
                    latest.get("date"),evidence);
            }
        }
        Object rawCases=analytics.get("cases");
        if(rawCases instanceof List<?> cases) {
            for(Object raw:cases) {
                if(!(raw instanceof Map<?,?> item)) continue;
                Object caseId=item.get("caseId");
                String caseRef=String.valueOf(item.get("caseRef"));
                String status=String.valueOf(item.get("status"));
                Number planned=item.get("plannedSessions") instanceof Number n?n:null;
                Number completed=item.get("completedSessions") instanceof Number n?n:null;
                Map<String,Object> evidence=new LinkedHashMap<>();
                evidence.put("caseId",caseId);
                evidence.put("caseRef",caseRef);
                evidence.put("customerName",item.get("customerName"));
                evidence.put("baselineSelfReportedScore",item.get("baselineSelfReportedScore"));
                evidence.put("latestSelfReportedScore",item.get("latestSelfReportedScore"));
                if(item.get("baselineSelfReportedScore") instanceof Number baseline
                    && item.get("latestSelfReportedScore") instanceof Number latest
                    && latest.doubleValue()>baseline.doubleValue()) {
                    addInsight(insights,"INCREASED_SELF_REPORTED_SEVERITY",
                        "Self-reported discomfort increased",
                        "The latest self-reported discomfort score is higher than this episode's baseline; practitioner review may be appropriate.",
                        item.get("latestAssessmentAt"),evidence);
                }
                if("COMPLETED".equals(status)
                    && !Boolean.TRUE.equals(item.get("finalAssessmentCompleted"))) {
                    addInsight(insights,"FINAL_ASSESSMENT_PENDING",
                        "Final assessment pending",
                        "A final assessment has not yet been approved for this completed case.",
                        item.get("completionDate"),evidence);
                }
                if("ACTIVE".equals(status) && planned!=null && completed!=null
                    && planned.intValue()>0 && completed.intValue()>=planned.intValue()-1) {
                    evidence.put("plannedSessions",planned);
                    evidence.put("completedSessions",completed);
                    addInsight(insights,"CASE_APPROACHING_PACKAGE_COMPLETION",
                        "Case approaching package completion",
                        "Completed sessions are close to the planned session count.",
                        item.get("latestAssessmentAt"),evidence);
                }
                Object latestDate=item.get("latestAssessmentAt");
                if("ACTIVE".equals(status)) {
                    java.time.Instant recorded=latestDate instanceof OffsetDateTime timestamp
                        ?timestamp.toInstant():null;
                    if(recorded==null || recorded.isBefore(
                        OffsetDateTime.now(IndiaTime.ZONE).minusDays(30).toInstant())) {
                        addInsight(insights,"PROGRESS_NOT_UPDATED","Progress assessment not updated",
                            "No progress or customer feedback assessment is recorded in the last 30 days.",
                            latestDate==null?item.get("startDate"):latestDate,evidence);
                    }
                }
                List<Map<String,Object>> feedback=jsonRowsFromValue(item.get("feedbackHistory"));
                List<Double> scores=feedback.stream().map(entry->entry.get("score"))
                    .filter(Number.class::isInstance).map(Number.class::cast)
                    .map(number -> number == null ? 0.0 : number.doubleValue()).toList();
                if(scores.size()>=3 && scores.stream().allMatch(score->score.equals(scores.get(0)))) {
                    addInsight(insights,"NO_SELF_REPORTED_SCORE_CHANGE",
                        "No change in repeated self-reported scores",
                        "The same discomfort score appears in at least three feedback records for this episode.",
                        item.get("latestAssessmentAt"),evidence);
                }
            }
        }
        return insights;
    }

    private List<Map<String,Object>> jsonRowsFromValue(Object value) {
        if(!(value instanceof String json) || json.isBlank()) return List.of();
        try {
            return mapper.readValue(json,new TypeReference<List<Map<String,Object>>>() {});
        } catch (JacksonException ex) {
            throw new IllegalStateException("Clinical feedback history returned invalid JSON.",ex);
        }
    }

    private void addInsight(List<Map<String,Object>> insights,String type,String title,
        String detail,Object date,Map<String,Object> evidence) {
        Map<String,Object> insight=new LinkedHashMap<>();
        insight.put("type",type);
        insight.put("title",title);
        insight.put("detail",detail);
        insight.put("date",date);
        insight.put("evidence",evidence);
        insights.add(insight);
    }

    private Map<String,Object> clinicalSummary(Object[] caseArgs,String filters,
        OffsetDateTime from,OffsetDateTime to,LocalDate rangeStart,LocalDate rangeEnd,
        String sessionType,String sessionStatus) {
        String sql="""
          WITH scoped_cases AS (
            SELECT ce.id,ce.status,ce.start_date,ce.completion_date
            FROM auralife.case_episodes ce
            JOIN auralife.customers c ON c.id=ce.customer_id
            WHERE ce.start_date<=? AND (ce.completion_date IS NULL OR ce.completion_date>=?)
          """+filters+"""
          ),
          scoped_sessions AS (
            SELECT ts.id,ts.case_episode_id,ts.status,
              (EXISTS(SELECT 1 FROM auralife.case_notes cn
                 WHERE cn.therapy_session_id=ts.id AND cn.is_current=true
                   AND cn.entry_type IN ('SESSION_UPDATE','BASELINE')
                   AND COALESCE(cn.progress_payload->>'progressPending','false')<>'true')
               OR EXISTS(SELECT 1 FROM auralife.clinical_session_logs csl
                 WHERE csl.therapy_session_id=ts.id)
               OR EXISTS(SELECT 1 FROM auralife.healer_session_entries hse
                 WHERE hse.therapy_session_id=ts.id AND hse.status='COMPLETED')) AS progress_available,
              (EXISTS(SELECT 1 FROM auralife.voice_feedback vf
                 WHERE vf.therapy_session_id=ts.id)
               OR EXISTS(SELECT 1 FROM auralife.case_notes cn
                 WHERE cn.therapy_session_id=ts.id AND cn.is_current=true
                   AND (cn.entry_type='CUSTOMER_FEEDBACK'
                     OR nullif(trim(cn.progress_payload->>'customerFeedback'),'') IS NOT NULL))) AS feedback_available,
              (EXISTS(SELECT 1 FROM auralife.session_reports sr
                 WHERE sr.therapy_session_id=ts.id AND sr.submitted_at IS NOT NULL)
               OR EXISTS(SELECT 1 FROM auralife.healer_session_entries hse
                 WHERE hse.therapy_session_id=ts.id AND hse.status='COMPLETED')) AS report_available
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            JOIN scoped_cases sc ON sc.id=ts.case_episode_id
            WHERE COALESCE(ts.actual_end_at,a.scheduled_start_at)>=?
              AND COALESCE(ts.actual_end_at,a.scheduled_start_at)<?
              AND (?::varchar IS NULL OR a.session_type=?)
              AND (?::varchar IS NULL OR ts.status=?)
          )
          SELECT
            (SELECT count(*) FROM scoped_cases WHERE status='ACTIVE') AS active_cases,
            (SELECT count(*) FROM scoped_cases WHERE status='COMPLETED'
              AND completion_date BETWEEN ? AND ?) AS completed_cases,
            (SELECT count(*) FROM scoped_sessions WHERE status='COMPLETED') AS sessions_conducted,
            (SELECT count(*) FROM scoped_cases sc WHERE sc.status='COMPLETED'
              AND NOT EXISTS(SELECT 1 FROM auralife.case_notes cn
                WHERE cn.case_episode_id=sc.id AND cn.is_current=true
                  AND cn.entry_type='FINAL_ASSESSMENT'
                  AND cn.approval_status='APPROVED'))
              AS cases_awaiting_final_assessment,
            (SELECT count(*) FROM scoped_sessions WHERE status='COMPLETED'
              AND NOT progress_available) AS sessions_pending_progress_entry,
            (SELECT count(*) FROM auralife.voice_feedback vf
              JOIN scoped_cases sc ON sc.id=vf.case_episode_id
              WHERE vf.submitted_at>=? AND vf.submitted_at<?) AS feedback_records,
            (SELECT count(*) FROM scoped_cases sc WHERE
              (SELECT f.discomfort_average FROM auralife.voice_feedback f
                WHERE f.case_episode_id=sc.id ORDER BY f.submitted_at LIMIT 1) >
              (SELECT l.discomfort_average FROM auralife.voice_feedback l
                WHERE l.case_episode_id=sc.id ORDER BY l.submitted_at DESC LIMIT 1))
              AS positive_self_reported_changes,
            (SELECT count(*) FROM scoped_cases sc WHERE sc.status='ACTIVE' AND
              GREATEST(
                COALESCE((SELECT max(cn.recorded_at) FROM auralife.case_notes cn
                  WHERE cn.case_episode_id=sc.id AND cn.is_current=true
                    AND cn.entry_type IN ('BASELINE','SESSION_UPDATE','OBSERVATION','FINAL_ASSESSMENT')
                    AND COALESCE(cn.progress_payload->>'progressPending','false')<>'true'),
                  sc.start_date::timestamp AT TIME ZONE 'Asia/Kolkata'),
                COALESCE((SELECT max(vf.submitted_at) FROM auralife.voice_feedback vf
                  WHERE vf.case_episode_id=sc.id),
                  sc.start_date::timestamp AT TIME ZONE 'Asia/Kolkata'))
                < now()-interval '30 days') AS cases_requiring_review,
            COALESCE((SELECT round(100.0*count(*) FILTER(WHERE feedback_available)
              / NULLIF(count(*) FILTER(WHERE status='COMPLETED'),0),1)
              FROM scoped_sessions),0) AS feedback_completion_rate,
            (SELECT count(*) FROM scoped_sessions) AS total_sessions,
            (SELECT count(*) FROM scoped_sessions WHERE report_available) AS documented_sessions
          """;
        Object[] args=concat(caseArgs,new Object[]{from,to,sessionType,sessionType,
            sessionStatus,sessionStatus,rangeStart,rangeEnd,from,to});
        return jdbc.queryForMap(sql,args);
    }

    @Transactional(readOnly=true)
    public Map<String,Object> journey(LocalDate from,LocalDate to) {
        LocalDate end=to==null?LocalDate.now(IndiaTime.ZONE):to;LocalDate start=from==null?end.minusDays(29):from;
        if(end.isBefore(start))throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_DATE_RANGE","End date must be on or after start date.");
        OffsetDateTime lo=start.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime(),hi=end.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime();
        Map<String,Object> result=new LinkedHashMap<>();result.put("range",Map.of("from",start,"to",end));
        result.put("lifecycleSummary",jdbc.queryForMap("""
          WITH registered AS (
            SELECT count(*) AS total FROM auralife.customers
            WHERE created_at>=? AND created_at<?),
          activity AS (
            SELECT
              count(DISTINCT c.id) FILTER(WHERE ce.status='ACTIVE') AS active_customers,
              count(DISTINCT ce.id) FILTER(WHERE ce.status='ACTIVE') AS active_cases,
              count(DISTINCT hp.customer_id) FILTER(WHERE hp.status='ACTIVE') AS customers_with_active_packages,
              count(DISTINCT mp.customer_id) FILTER(WHERE mp.status='ACTIVE') AS customers_in_maintenance,
              count(DISTINCT c.id) FILTER(WHERE EXISTS (
                SELECT 1 FROM auralife.appointments a2
                JOIN auralife.therapy_sessions ts2 ON ts2.appointment_id=a2.id
                WHERE a2.customer_id=c.id AND ts2.status='COMPLETED'
                GROUP BY a2.customer_id HAVING count(DISTINCT ts2.id)>=2
              )) AS repeat_customers,
              count(DISTINCT c.id) FILTER(WHERE NOT EXISTS (
                SELECT 1 FROM auralife.appointments a2
                JOIN auralife.therapy_sessions ts2 ON ts2.appointment_id=a2.id
                WHERE a2.customer_id=c.id AND ts2.status='COMPLETED'
                  AND ts2.actual_end_at>=now()-interval '90 days'
              ) AND EXISTS (
                SELECT 1 FROM auralife.appointments a2
                JOIN auralife.therapy_sessions ts2 ON ts2.appointment_id=a2.id
                WHERE a2.customer_id=c.id AND ts2.status='COMPLETED'
              )) AS inactive_customers,
              count(DISTINCT c.id) FILTER(WHERE EXISTS (
                SELECT 1 FROM auralife.appointments a2
                JOIN auralife.therapy_sessions ts2 ON ts2.appointment_id=a2.id
                WHERE a2.customer_id=c.id AND ts2.status='COMPLETED'
                  AND ts2.actual_end_at>=now()-interval '30 days'
                  AND ts2.actual_end_at<now()
              ) AND EXISTS (
                SELECT 1 FROM auralife.appointments a2
                JOIN auralife.therapy_sessions ts2 ON ts2.appointment_id=a2.id
                WHERE a2.customer_id=c.id AND ts2.status='COMPLETED'
                  AND ts2.actual_end_at<now()-interval '90 days'
              )) AS reactivated_customers
            FROM auralife.customers c
            LEFT JOIN auralife.case_episodes ce ON ce.customer_id=c.id
            LEFT JOIN auralife.healing_plans hp ON hp.customer_id=c.id
            LEFT JOIN auralife.maintenance_packages mp ON mp.customer_id=c.id
          )
          SELECT (SELECT count(*) FROM auralife.customers) AS total_registered_customers,
            registered.total AS new_customers,
            activity.active_customers, activity.active_cases,
            activity.customers_with_active_packages, activity.customers_in_maintenance,
            activity.repeat_customers, activity.inactive_customers, activity.reactivated_customers
          FROM registered CROSS JOIN activity
          """,lo,hi));
        result.put("funnel",jdbc.queryForMap("""
          SELECT count(DISTINCT c.id) FILTER(WHERE c.created_at>=? AND c.created_at<?) AS new_customers,
            count(DISTINCT a.customer_id) FILTER(WHERE a.created_at>=? AND a.created_at<?) AS customers_with_booking,
            count(DISTINCT a.customer_id) FILTER(WHERE a.booking_type IN ('THURSDAY_CAMP','FREE_SAMPLE') AND ts.status='COMPLETED' AND ts.actual_end_at>=? AND ts.actual_end_at<?) AS trial_attendees,
            count(DISTINCT hp.customer_id) FILTER(WHERE hp.status='ACTIVE' AND hp.created_at>=? AND hp.created_at<?) AS customers_with_active_package,
            count(DISTINCT ce.customer_id) FILTER(WHERE ce.created_at>=? AND ce.created_at<?) AS customers_with_new_case
          FROM auralife.customers c LEFT JOIN auralife.appointments a ON a.customer_id=c.id
          LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
          LEFT JOIN auralife.healing_plans hp ON hp.customer_id=c.id LEFT JOIN auralife.case_episodes ce ON ce.customer_id=c.id
          """,lo,hi,lo,hi,lo,hi,lo,hi,lo,hi));
        result.put("engagement",jdbc.queryForMap("""
          SELECT count(DISTINCT a.customer_id) FILTER(WHERE ts.status='COMPLETED' AND ts.actual_end_at>=? AND ts.actual_end_at<?) AS attended_customers,
            count(*) FILTER(WHERE ts.status='COMPLETED' AND ts.actual_end_at>=? AND ts.actual_end_at<?) AS completed_sessions,
            count(*) FILTER(WHERE a.status='CANCELLED' AND a.updated_at>=? AND a.updated_at<?) AS cancelled_bookings,
            count(*) FILTER(WHERE ts.status='MISSED' AND a.scheduled_start_at>=? AND a.scheduled_start_at<?) AS missed_sessions,
            count(DISTINCT c.id) FILTER(WHERE last_activity.last_at < now()-interval '90 days') AS inactive_customers
          FROM auralife.customers c LEFT JOIN auralife.appointments a ON a.customer_id=c.id
          LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
          LEFT JOIN LATERAL(SELECT max(ts2.actual_end_at) AS last_at FROM auralife.appointments a2 JOIN auralife.therapy_sessions ts2 ON ts2.appointment_id=a2.id WHERE a2.customer_id=c.id AND ts2.status='COMPLETED') last_activity ON true
          """,lo,hi,lo,hi,lo,hi,lo,hi));
        result.put("packageUtilization",jdbc.query("""
          SELECT hp.id,hp.customer_id,c.full_name,p.slug AS package_name,COALESCE(p.session_count,0) AS sessions_included,
            count(ts.id) FILTER(WHERE ts.status='COMPLETED') AS sessions_used,
            GREATEST(COALESCE(p.session_count,0)-count(ts.id) FILTER(WHERE ts.status='COMPLETED'),0) AS sessions_remaining,
            hp.status,hp.lifecycle_stage,hp.maintenance_plan
          FROM auralife.healing_plans hp JOIN auralife.customers c ON c.id=hp.customer_id
          LEFT JOIN auralife.programs p ON p.id=hp.program_id
          LEFT JOIN auralife.appointments a ON a.case_episode_id=hp.case_episode_id
          LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
          GROUP BY hp.id,hp.customer_id,c.full_name,p.slug,p.session_count,hp.status,hp.lifecycle_stage,hp.maintenance_plan
          ORDER BY hp.updated_at DESC LIMIT 300
          """,(rs,row)->Map.<String,Object>of("packageId",rs.getObject("id"),"customerId",rs.getObject("customer_id"),"customerName",rs.getString("full_name"),"packageName",rs.getString("package_name")==null?"":rs.getString("package_name"),"sessionsIncluded",rs.getInt("sessions_included"),"sessionsUsed",rs.getLong("sessions_used"),"sessionsRemaining",rs.getLong("sessions_remaining"),"status",rs.getString("status"),"lifecycleStage",rs.getString("lifecycle_stage"),"maintenancePlan",rs.getString("maintenance_plan")==null?"":rs.getString("maintenance_plan"))));
        result.put("caseCompletionTrends",jdbc.query("""
          SELECT date_trunc('month',completion_date)::date AS month,count(*) AS completed_cases
          FROM auralife.case_episodes WHERE status='COMPLETED' AND completion_date BETWEEN ? AND ?
          GROUP BY date_trunc('month',completion_date)::date ORDER BY month
          """,(rs,row)->Map.<String,Object>of("month",rs.getObject("month",LocalDate.class),"completedCases",rs.getLong("completed_cases")),start,end));
        result.put("followUpOpportunities",jdbc.query("""
          SELECT c.id,c.full_name,max(ts.actual_end_at) AS last_session_at,count(DISTINCT ce.id) FILTER(WHERE ce.status='ACTIVE') AS active_cases
          FROM auralife.customers c JOIN auralife.appointments a ON a.customer_id=c.id
          JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id AND ts.status='COMPLETED'
          LEFT JOIN auralife.case_episodes ce ON ce.customer_id=c.id
          GROUP BY c.id,c.full_name HAVING max(ts.actual_end_at)<now()-interval '60 days'
          ORDER BY last_session_at LIMIT 200
          """,(rs,row)->Map.<String,Object>of("customerId",rs.getObject("id"),"customerName",rs.getString("full_name"),"lastSessionAt",rs.getObject("last_session_at",OffsetDateTime.class),"activeCases",rs.getLong("active_cases"))));
        result.put("retention",jdbc.queryForMap("""
          WITH
          repeat_base AS (
            SELECT count(DISTINCT customer_id) AS customers
            FROM auralife.appointments
            WHERE status IN ('COMPLETED','CONFIRMED','RESCHEDULED')
          ),
          repeat_customers AS (
            SELECT count(*) AS customers FROM (
              SELECT a.customer_id
              FROM auralife.appointments a
              JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
              WHERE ts.status='COMPLETED'
              GROUP BY a.customer_id HAVING count(DISTINCT ts.id)>=2
            ) repeated
          ),
          initial AS (
            SELECT count(DISTINCT customer_id) AS customers
            FROM auralife.healing_plans
            WHERE status IN ('ACTIVE','PAUSED')
          ),
          maintenance AS (
            SELECT count(DISTINCT customer_id) AS customers
            FROM auralife.maintenance_packages
            WHERE status IN ('ACTIVE','FULLY_UTILIZED','ON_HOLD')
          ),
          inactive AS (
            SELECT count(DISTINCT c.id) AS customers
            FROM auralife.customers c
            WHERE EXISTS (
              SELECT 1 FROM auralife.appointments a
              JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
              WHERE a.customer_id=c.id AND ts.status='COMPLETED'
            )
            AND NOT EXISTS (
              SELECT 1 FROM auralife.appointments a
              JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
              WHERE a.customer_id=c.id AND ts.status='COMPLETED'
                AND ts.actual_end_at>=now()-interval '90 days'
            )
          ),
          reactivated AS (
            SELECT count(DISTINCT c.id) AS customers
            FROM auralife.customers c
            WHERE EXISTS (
              SELECT 1 FROM auralife.appointments a
              JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
              WHERE a.customer_id=c.id AND ts.status='COMPLETED'
                AND ts.actual_end_at<now()-interval '90 days'
            )
            AND EXISTS (
              SELECT 1 FROM auralife.appointments a
              JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
              WHERE a.customer_id=c.id AND ts.status='COMPLETED'
                AND ts.actual_end_at>=now()-interval '30 days'
            )
          ),
          retention_30 AS (
            SELECT round(100.0*count(DISTINCT c.id) FILTER(WHERE EXISTS (
              SELECT 1 FROM auralife.appointments a
              JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
              WHERE a.customer_id=c.id AND ts.status='COMPLETED'
                AND ts.actual_end_at>=c.created_at+interval '30 days'
                AND ts.actual_end_at<c.created_at+interval '60 days'
            ))/NULLIF(count(DISTINCT c.id),0),1) AS rate
            FROM auralife.customers c
            WHERE c.created_at<=now()-interval '60 days'
          ),
          retention_60 AS (
            SELECT round(100.0*count(DISTINCT c.id) FILTER(WHERE EXISTS (
              SELECT 1 FROM auralife.appointments a
              JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
              WHERE a.customer_id=c.id AND ts.status='COMPLETED'
                AND ts.actual_end_at>=c.created_at+interval '60 days'
                AND ts.actual_end_at<c.created_at+interval '90 days'
            ))/NULLIF(count(DISTINCT c.id),0),1) AS rate
            FROM auralife.customers c
            WHERE c.created_at<=now()-interval '90 days'
          ),
          retention_90 AS (
            SELECT round(100.0*count(DISTINCT c.id) FILTER(WHERE EXISTS (
              SELECT 1 FROM auralife.appointments a
              JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
              WHERE a.customer_id=c.id AND ts.status='COMPLETED'
                AND ts.actual_end_at>=c.created_at+interval '90 days'
            ))/NULLIF(count(DISTINCT c.id),0),1) AS rate
            FROM auralife.customers c
            WHERE c.created_at<=now()-interval '90 days'
          )
          SELECT
            round(100.0*repeat_customers.customers/NULLIF(repeat_base.customers,0),1) AS repeat_booking_rate,
            round(100.0*maintenance.customers/NULLIF(initial.customers,0),1) AS maintenance_conversion_rate,
            round(100.0*reactivated.customers/NULLIF(inactive.customers,0),1) AS reactivation_rate,
            round(100.0*inactive.customers/(SELECT count(*) FROM auralife.customers),1) AS inactivity_rate,
            retention_30.rate AS retention_30_day,
            retention_60.rate AS retention_60_day,
            retention_90.rate AS retention_90_day,
            repeat_customers.customers AS repeat_customers,
            initial.customers AS initial_package_customers,
            maintenance.customers AS maintenance_customers,
            reactivated.customers AS reactivated_customers,
            inactive.customers AS inactive_customers
          FROM repeat_base CROSS JOIN repeat_customers CROSS JOIN initial
          CROSS JOIN maintenance CROSS JOIN inactive CROSS JOIN reactivated
          CROSS JOIN retention_30 CROSS JOIN retention_60 CROSS JOIN retention_90
          """));
        result.put("sessionEngagement",jdbc.queryForMap("""
          WITH session_gaps AS (
            SELECT ts.status, a.id AS appointment_id, a.customer_id,
              ts.actual_end_at - lag(ts.actual_end_at)
                OVER(PARTITION BY a.customer_id ORDER BY ts.actual_end_at) AS session_gap
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            WHERE COALESCE(ts.actual_end_at,a.scheduled_start_at,a.requested_start_at)>=?
              AND COALESCE(ts.actual_end_at,a.scheduled_start_at,a.requested_start_at)<?
          )
          SELECT
            count(*) AS total_scheduled_sessions,
            count(*) FILTER(WHERE status='COMPLETED') AS completed_sessions,
            count(*) FILTER(WHERE status='MISSED') AS missed_sessions,
            count(*) FILTER(WHERE status='CANCELLED') AS cancelled_sessions,
            count(*) FILTER(WHERE EXISTS (
              SELECT 1 FROM auralife.appointment_status_history ash
              WHERE ash.appointment_id=session_gaps.appointment_id
                AND ash.new_status='RESCHEDULED'
            )) AS rescheduled_sessions,
            count(DISTINCT customer_id) FILTER(WHERE status IN ('SCHEDULED','IN_PROGRESS','COMPLETED','MISSED','CANCELLED')) AS customers_with_sessions,
            round(100.0*count(*) FILTER(WHERE status='COMPLETED')/
              NULLIF(count(*) FILTER(WHERE status IN ('COMPLETED','MISSED','CANCELLED')),0),1) AS attendance_rate,
            round(100.0*count(*) FILTER(WHERE status='COMPLETED')/NULLIF(count(*),0),1) AS session_completion_rate,
            coalesce(round(avg(EXTRACT(EPOCH FROM session_gap))/86400.0,1),0) AS average_gap_days
          FROM session_gaps
          """,lo,hi));
        result.put("episodeAnalytics",jdbc.queryForMap("""
          SELECT
            count(*) AS total_episodes,
            count(*) FILTER(WHERE ce.created_at>=? AND ce.created_at<?) AS new_episodes,
            count(*) FILTER(WHERE ce.status='ACTIVE') AS active_episodes,
            count(*) FILTER(WHERE ce.status='COMPLETED') AS completed_episodes,
            count(*) FILTER(WHERE ce.status='PAUSED') AS paused_episodes,
            count(*) FILTER(WHERE ce.status='CLOSED') AS closed_episodes,
            coalesce(round(avg(EXTRACT(EPOCH FROM (
              COALESCE(ce.completion_date::timestamp,now())-ce.start_date::timestamp
            ))/86400.0),1),0) AS average_episode_duration_days,
            coalesce(round(avg((
              SELECT count(*) FROM auralife.therapy_sessions ts
              JOIN auralife.appointments a ON a.id=ts.appointment_id
              WHERE ts.case_episode_id=ce.id AND ts.status='COMPLETED'
            )),1),0) AS average_completed_sessions_per_episode
          FROM auralife.case_episodes ce
          """,lo,hi));
        result.put("customerSegments",jdbc.query("""
          SELECT c.id AS customer_id,c.full_name,
            CASE
              WHEN max(ts.actual_end_at) IS NULL THEN 'New Customer'
              WHEN max(ts.actual_end_at)>=now()-interval '30 days'
                AND count(DISTINCT ts.id) FILTER(WHERE ts.status='COMPLETED')>=5 THEN 'Highly Engaged'
              WHEN EXISTS(SELECT 1 FROM auralife.case_episodes ce
                WHERE ce.customer_id=c.id AND ce.status='ACTIVE') THEN 'Active Journey'
              WHEN EXISTS(SELECT 1 FROM auralife.healing_plans hp
                JOIN auralife.programs p ON p.id=hp.program_id
                JOIN auralife.appointments a ON a.case_episode_id=hp.case_episode_id
                JOIN auralife.therapy_sessions consumed ON consumed.appointment_id=a.id
                WHERE hp.customer_id=c.id AND hp.status='ACTIVE'
                GROUP BY hp.id,p.session_count
                HAVING p.session_count>0
                  AND p.session_count-count(DISTINCT consumed.id) FILTER(WHERE consumed.status='COMPLETED')<=2)
                THEN 'Package Near Completion'
              WHEN max(ts.actual_end_at)<now()-interval '90 days' THEN 'Inactive'
              ELSE 'Awaiting Next Booking'
            END AS segment
          FROM auralife.customers c
          LEFT JOIN auralife.appointments a ON a.customer_id=c.id
          LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
          GROUP BY c.id,c.full_name
          ORDER BY c.full_name
          LIMIT 500
          """,(rs,row)->Map.<String,Object>of("customerId",rs.getObject("customer_id"),"customerName",rs.getString("full_name"),"segment",rs.getString("segment"))));
        return result;
    }

    @Transactional(readOnly=true)
    public String journeyCsv(LocalDate from,LocalDate to) {
        Map<String,Object> analytics=journey(from,to);
        StringBuilder csv=new StringBuilder();
        csv.append("section,metric,value\r\n");
        appendCsvMap(csv,"lifecycle",analytics.get("lifecycleSummary"));
        appendCsvMap(csv,"retention",analytics.get("retention"));
        appendCsvMap(csv,"session engagement",analytics.get("sessionEngagement"));
        appendCsvMap(csv,"episode analytics",analytics.get("episodeAnalytics"));
        csv.append("\r\npackage utilization,customer,package,sessions included,sessions used,sessions remaining,status,lifecycle stage\r\n");
        Object rawPackages=analytics.get("packageUtilization");
        if(rawPackages instanceof List<?> packages) {
            for(Object raw:packages) {
                if(!(raw instanceof Map<?,?> item)) continue;
                csv.append("package,")
                    .append(csv(item.get("customerName"))).append(',')
                    .append(csv(item.get("packageName"))).append(',')
                    .append(csv(item.get("sessionsIncluded"))).append(',')
                    .append(csv(item.get("sessionsUsed"))).append(',')
                    .append(csv(item.get("sessionsRemaining"))).append(',')
                    .append(csv(item.get("status"))).append(',')
                    .append(csv(item.get("lifecycleStage"))).append("\r\n");
            }
        }
        csv.append("\r\ncustomer segments,customer id,customer name,segment\r\n");
        Object rawSegments=analytics.get("customerSegments");
        if(rawSegments instanceof List<?> segments) {
            for(Object raw:segments) {
                if(!(raw instanceof Map<?,?> item)) continue;
                csv.append("customer,")
                    .append(csv(item.get("customerId"))).append(',')
                    .append(csv(item.get("customerName"))).append(',')
                    .append(csv(item.get("segment"))).append("\r\n");
            }
        }
        return "\uFEFF"+csv;
    }

    private void appendCsvMap(StringBuilder csv,String section,Object raw) {
        if(!(raw instanceof Map<?,?> values)) return;
        for(Map.Entry<?,?> entry:values.entrySet()) {
            csv.append(csv(section)).append(',').append(csv(entry.getKey())).append(',')
                .append(csv(entry.getValue())).append("\r\n");
        }
    }

    private String csv(Object value) {
        String text=value==null?"":String.valueOf(value);
        return "\"" + text.replace("\"","\"\"").replace("\r"," ").replace("\n"," ") + "\"";
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> customerTimeline(UUID customerId) {
        Integer exists=jdbc.queryForObject("SELECT count(*) FROM auralife.customers WHERE id=?",Integer.class,customerId);
        if(exists==null||exists==0)throw new ApiException(HttpStatus.NOT_FOUND,"CUSTOMER_NOT_FOUND","Customer was not found.");
        return jdbc.query("""
          SELECT event_at,event_type,title,description,entity_id FROM (
            SELECT c.created_at AS event_at,'CUSTOMER_CREATED' AS event_type,'Customer profile created' AS title,
              'Customer registered with AuraLife.' AS description,c.id AS entity_id FROM auralife.customers c WHERE c.id=?
            UNION ALL
            SELECT ce.created_at,'CASE_CREATED','Healing case created',ce.title,ce.id FROM auralife.case_episodes ce WHERE ce.customer_id=?
            UNION ALL
            SELECT csh.changed_at,'CASE_STATUS',csh.from_status||' → '||csh.to_status,COALESCE(csh.reason,''),csh.case_episode_id
              FROM auralife.case_status_history csh JOIN auralife.case_episodes ce ON ce.id=csh.case_episode_id WHERE ce.customer_id=?
            UNION ALL
            SELECT a.created_at,'BOOKING_CREATED','Booking created',a.booking_reference,a.id FROM auralife.appointments a WHERE a.customer_id=?
            UNION ALL
            SELECT ash.changed_at,'BOOKING_STATUS',COALESCE(ash.previous_status,'NEW')||' → '||ash.new_status,'Booking status changed.',ash.appointment_id
              FROM auralife.appointment_status_history ash JOIN auralife.appointments a ON a.id=ash.appointment_id WHERE a.customer_id=?
            UNION ALL
            SELECT ts.actual_end_at,'SESSION_'||ts.status,'Session '||lower(ts.status),a.booking_reference,ts.id
              FROM auralife.therapy_sessions ts JOIN auralife.appointments a ON a.id=ts.appointment_id
              WHERE a.customer_id=? AND ts.actual_end_at IS NOT NULL
            UNION ALL
            SELECT hp.created_at,'PACKAGE_STAGE',hp.lifecycle_stage,'Package lifecycle started or changed.',hp.id
              FROM auralife.healing_plans hp WHERE hp.customer_id=?
            UNION ALL
            SELECT vf.submitted_at,'CUSTOMER_FEEDBACK','Customer feedback submitted','Self-reported wellness feedback.',vf.id
              FROM auralife.voice_feedback vf JOIN auralife.case_episodes ce ON ce.id=vf.case_episode_id WHERE ce.customer_id=?
          ) events ORDER BY event_at DESC LIMIT 500
          """,(rs,row)->Map.<String,Object>of("date",rs.getObject("event_at",OffsetDateTime.class),"type",rs.getString("event_type"),"title",rs.getString("title"),"description",rs.getString("description")==null?"":rs.getString("description"),"entityId",rs.getObject("entity_id")),
            customerId,customerId,customerId,customerId,customerId,customerId,customerId,customerId);
    }

    private Object[] concat(Object[] a,Object[] b){Object[] c=java.util.Arrays.copyOf(a,a.length+b.length);System.arraycopy(b,0,c,a.length,b.length);return c;}
}
