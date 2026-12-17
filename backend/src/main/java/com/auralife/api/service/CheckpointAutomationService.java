package com.auralife.api.service;

import com.auralife.api.dto.CheckpointRuleRequest;
import com.auralife.api.dto.CheckpointReviewDecisionRequest;
import com.auralife.api.dto.CheckpointSubmissionRequest;
import com.auralife.api.dto.MaintenanceDecisionRequest;
import com.auralife.api.exception.ApiException;
import com.auralife.api.time.IndiaTime;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
public class CheckpointAutomationService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final AuditTrailService audit;
    private final NotificationService notifications;
    private final RecordLifecycleService lifecycle;

    public CheckpointAutomationService(JdbcTemplate jdbc, ObjectMapper mapper,
        AuditTrailService audit, NotificationService notifications,
        RecordLifecycleService lifecycle) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.audit = audit;
        this.notifications = notifications;
        this.lifecycle = lifecycle;
    }

    @Transactional(readOnly = true)
    public Map<String,Object> adminDashboard() {
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("summary", jdbc.queryForMap("""
            SELECT
              (SELECT count(*) FROM auralife.case_episodes WHERE status='ACTIVE') AS active_episodes,
              (SELECT count(*) FROM auralife.healing_checkpoints WHERE review_status IN ('SCHEDULED','PENDING')
                AND scheduled_date=current_date) AS due_today,
              (SELECT count(*) FROM auralife.healing_checkpoints WHERE review_status IN ('SCHEDULED','PENDING','OVERDUE')
                AND scheduled_date<current_date) AS overdue,
              (SELECT count(*) FROM auralife.healing_checkpoints WHERE review_status='PENDING') AS pending_reviews,
              (SELECT count(*) FROM auralife.healing_checkpoints WHERE checkpoint_type='FINAL_REVIEW'
                AND review_status IN ('SCHEDULED','PENDING','OVERDUE')) AS final_reviews_pending,
              (SELECT count(*) FROM auralife.maintenance_recommendations
                WHERE eligibility_status='ELIGIBLE' AND recommendation_status='PENDING') AS maintenance_eligible,
              (SELECT count(*) FROM auralife.maintenance_packages WHERE status='ACTIVE') AS active_packages,
              (SELECT count(*) FROM auralife.maintenance_packages WHERE status='ACTIVE'
                AND expires_at<=now()+interval '30 days') AS expiring_packages,
              (SELECT count(*) FROM auralife.automation_job_runs WHERE status='FAILED') AS failed_jobs
            """));
        result.put("dueCheckpoints", checkpointRows("""
            WHERE (hc.review_status IN ('SCHEDULED','PENDING') AND hc.scheduled_date<=current_date)
              OR EXISTS (SELECT 1 FROM auralife.record_lifecycles rl
                WHERE rl.record_type='CHECKPOINT_REVIEW' AND rl.record_id=hc.id
                  AND rl.status='SUBMITTED')
            ORDER BY hc.scheduled_date, c.full_name LIMIT 100
            """));
        result.put("maintenanceRecommendations", maintenanceRows("""
            WHERE mr.recommendation_status='PENDING'
            ORDER BY mr.created_at DESC LIMIT 100
            """));
        result.put("activePackages", jdbc.query("""
            SELECT mp.id,mp.package_type,mp.entitlement_sessions,mp.used_sessions,
              mp.entitlement_sessions-mp.used_sessions AS remaining_sessions,
              mp.valid_from,mp.expires_at,c.full_name AS customer_name,ce.case_ref
            FROM auralife.maintenance_packages mp
            JOIN auralife.customers c ON c.id=mp.customer_id
            JOIN auralife.case_episodes ce ON ce.id=mp.case_episode_id
            WHERE mp.status='ACTIVE' ORDER BY mp.expires_at LIMIT 100
            """, (rs,row)->{
                Map<String,Object> item=new LinkedHashMap<>();
                item.put("id",rs.getObject("id",UUID.class));
                item.put("packageType",rs.getString("package_type"));
                item.put("entitlementSessions",rs.getInt("entitlement_sessions"));
                item.put("usedSessions",rs.getInt("used_sessions"));
                item.put("remainingSessions",rs.getInt("remaining_sessions"));
                item.put("validFrom",rs.getObject("valid_from",OffsetDateTime.class));
                item.put("expiresAt",rs.getObject("expires_at",OffsetDateTime.class));
                item.put("customerName",rs.getString("customer_name"));
                item.put("caseRef",rs.getString("case_ref"));
                return item;
            }));
        result.put("failedJobs", jdbc.query("""
            SELECT id,job_type,entity_type,entity_id,status,attempt_count,error_message,started_at,completed_at
            FROM auralife.automation_job_runs WHERE status='FAILED'
            ORDER BY started_at DESC LIMIT 100
            """, (rs,row)->{
                Map<String,Object> item = new LinkedHashMap<>();
                item.put("id",rs.getObject("id",UUID.class));
                item.put("jobType",rs.getString("job_type"));
                item.put("entityType",rs.getString("entity_type"));
                item.put("entityId",rs.getObject("entity_id",UUID.class));
                item.put("status",rs.getString("status"));
                item.put("attemptCount",rs.getInt("attempt_count"));
                item.put("errorMessage",rs.getString("error_message"));
                item.put("startedAt",rs.getObject("started_at",OffsetDateTime.class));
                item.put("completedAt",rs.getObject("completed_at",OffsetDateTime.class));
                return item;
            }));
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String,Object> leadDashboard() {
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("summary", jdbc.queryForMap("""
            SELECT
              (SELECT count(*) FROM auralife.healing_checkpoints
                WHERE review_status IN ('SCHEDULED','PENDING','OVERDUE')) AS pending_checkpoints,
              (SELECT count(*) FROM auralife.healing_checkpoints
                WHERE review_status IN ('SCHEDULED','PENDING','OVERDUE') AND scheduled_date<current_date) AS overdue,
              (SELECT count(*) FROM auralife.maintenance_recommendations
                WHERE recommendation_status='PENDING') AS awaiting_approval,
              (SELECT count(*) FROM auralife.case_episodes ce
                WHERE ce.status='ACTIVE' AND
                  (SELECT count(*) FROM auralife.therapy_sessions ts
                    WHERE ts.case_episode_id=ce.id AND ts.status='COMPLETED') >= 15) AS approaching_completion
            """));
        result.put("checkpoints", checkpointRows("""
            WHERE hc.review_status IN ('SCHEDULED','PENDING','OVERDUE')
              OR EXISTS (SELECT 1 FROM auralife.record_lifecycles rl
                WHERE rl.record_type='CHECKPOINT_REVIEW' AND rl.record_id=hc.id
                  AND rl.status='SUBMITTED')
            ORDER BY hc.scheduled_date LIMIT 100
            """));
        result.put("recommendations", maintenanceRows("""
            WHERE mr.recommendation_status='PENDING'
            ORDER BY mr.created_at DESC LIMIT 100
            """));
        result.put("healerPerformance", jdbc.query("""
            SELECT h.id,h.display_name,
              count(*) FILTER (WHERE hc.review_status='COMPLETED') AS completed_reviews,
              count(*) FILTER (WHERE hc.review_status IN ('SCHEDULED','PENDING','OVERDUE')
                AND hc.scheduled_date<current_date) AS overdue_reviews
            FROM auralife.healers h
            LEFT JOIN auralife.case_episodes ce ON ce.healer_id=h.id
            LEFT JOIN auralife.healing_checkpoints hc ON hc.case_episode_id=ce.id
            WHERE h.active=true GROUP BY h.id,h.display_name ORDER BY h.display_name
            """, (rs,row)->Map.of(
                "healerId",rs.getObject("id",UUID.class),
                "healerName",rs.getString("display_name"),
                "completedReviews",rs.getLong("completed_reviews"),
                "overdueReviews",rs.getLong("overdue_reviews"))));
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String,Object>> healerCheckpoints(UUID userId) {
        return checkpointRows("""
            WHERE h.user_id=? AND (hc.review_status IN ('SCHEDULED','PENDING','OVERDUE')
              OR EXISTS (SELECT 1 FROM auralife.record_lifecycles rl
                WHERE rl.record_type='CHECKPOINT_REVIEW' AND rl.record_id=hc.id
                  AND rl.status='DRAFT'))
            ORDER BY hc.scheduled_date LIMIT 100
            """, userId);
    }

    @Transactional(readOnly = true)
    public Map<String,Object> customerProgress(UUID userId) {
        UUID customerId = jdbc.queryForObject(
            "SELECT id FROM auralife.customers WHERE user_id=?", UUID.class, userId);
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("checkpoints", checkpointRows("""
            WHERE hc.customer_id=? ORDER BY hc.scheduled_date DESC LIMIT 100
            """, customerId));
        result.put("episodes", jdbc.query("""
            SELECT ce.id,ce.case_ref,ce.status,
              COALESCE((SELECT count(*) FROM auralife.appointments a
                WHERE a.case_episode_id=ce.id AND a.status<> 'CANCELLED'),0) AS allocated,
              COALESCE((SELECT count(*) FROM auralife.therapy_sessions ts
                WHERE ts.case_episode_id=ce.id AND ts.status='COMPLETED'),0) AS completed,
              COALESCE((SELECT count(*) FROM auralife.therapy_sessions ts
                WHERE ts.case_episode_id=ce.id AND ts.status='MISSED'),0) AS missed,
              COALESCE((SELECT count(*) FROM auralife.therapy_sessions ts
                WHERE ts.case_episode_id=ce.id AND ts.status='RESCHEDULED'),0) AS rescheduled,
              (SELECT count(*) FROM auralife.healing_checkpoints hc
                WHERE hc.case_episode_id=ce.id AND hc.review_status='COMPLETED') AS completed_checkpoints,
              (SELECT count(*) FROM auralife.healing_checkpoints hc
                WHERE hc.case_episode_id=ce.id) AS total_checkpoints,
              (SELECT max(hc.actual_review_date) FROM auralife.healing_checkpoints hc
                WHERE hc.case_episode_id=ce.id AND hc.review_status='COMPLETED') AS latest_review,
              (SELECT min(hc.scheduled_date) FROM auralife.healing_checkpoints hc
                WHERE hc.case_episode_id=ce.id
                  AND hc.review_status IN ('SCHEDULED','PENDING','OVERDUE')) AS next_checkpoint
            FROM auralife.case_episodes ce WHERE ce.customer_id=? ORDER BY ce.start_date DESC
            """, (rs,row)->{
                Map<String,Object> item=new LinkedHashMap<>();
                int allocated=rs.getInt("allocated");
                int completed=rs.getInt("completed");
                int totalCheckpoints=rs.getInt("total_checkpoints");
                int completedCheckpoints=rs.getInt("completed_checkpoints");
                item.put("id",rs.getObject("id",UUID.class));
                item.put("caseRef",rs.getString("case_ref"));
                item.put("status",rs.getString("status"));
                item.put("totalAllocatedSessions",allocated);
                item.put("completedSessions",completed);
                item.put("remainingSessions",Math.max(allocated-completed,0));
                item.put("missedSessions",rs.getInt("missed"));
                item.put("rescheduledSessions",rs.getInt("rescheduled"));
                item.put("checkpointCompletionPercentage",totalCheckpoints==0?0:
                    Math.round(completedCheckpoints*100f/totalCheckpoints));
                item.put("latestProgressReview",rs.getObject("latest_review",LocalDate.class));
                item.put("nextCheckpointDueDate",rs.getObject("next_checkpoint",LocalDate.class));
                return item;
            }, customerId));
        result.put("maintenancePackages", jdbc.query("""
            SELECT mp.id,mp.package_type,mp.entitlement_sessions,mp.used_sessions,
                   mp.status,mp.valid_from,mp.expires_at,
                   mp.entitlement_sessions-mp.used_sessions AS remaining_sessions
            FROM auralife.maintenance_packages mp
            WHERE mp.customer_id=? ORDER BY mp.created_at DESC
            """, (rs,row)->{
                Map<String,Object> item = new LinkedHashMap<>();
                item.put("id",rs.getObject("id",UUID.class));
                item.put("packageType",rs.getString("package_type"));
                item.put("entitlementSessions",rs.getInt("entitlement_sessions"));
                item.put("usedSessions",rs.getInt("used_sessions"));
                item.put("remainingSessions",rs.getInt("remaining_sessions"));
                item.put("status",rs.getString("status"));
                item.put("validFrom",rs.getObject("valid_from",OffsetDateTime.class));
                item.put("expiresAt",rs.getObject("expires_at",OffsetDateTime.class));
                return item;
            }, customerId));
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String,Object>> rules() {
        return jdbc.query("""
            SELECT id,name,checkpoint_type,trigger_condition,session_milestone,
                   session_milestones,completion_percentage,day_offset,
                   notification_schedule,mandatory,active,sequence_order
            FROM auralife.checkpoint_rules ORDER BY sequence_order,name
            """, (rs,row)->{
                Map<String,Object> item = new LinkedHashMap<>();
                item.put("id",rs.getObject("id",UUID.class));
                item.put("name",rs.getString("name"));
                item.put("checkpointType",rs.getString("checkpoint_type"));
                item.put("triggerCondition",rs.getString("trigger_condition"));
                item.put("sessionMilestone",rs.getObject("session_milestone",Integer.class));
                item.put("sessionMilestones",readJsonList(rs.getString("session_milestones")));
                item.put("completionPercentage",rs.getObject("completion_percentage",Integer.class));
                item.put("dayOffset",rs.getObject("day_offset",Integer.class));
                item.put("notificationSchedule",readJsonMap(rs.getString("notification_schedule")));
                item.put("mandatory",rs.getBoolean("mandatory"));
                item.put("active",rs.getBoolean("active"));
                item.put("sequenceOrder",rs.getInt("sequence_order"));
                return item;
            });
    }

    @Transactional
    public Map<String,Object> upsertRule(UUID ruleId, CheckpointRuleRequest request, UUID actorId) {
        validateRule(request);
        String milestones = json(request.sessionMilestones() == null
            ? List.of() : request.sessionMilestones());
        String schedule = json(request.notificationSchedule() == null
            ? Map.of() : request.notificationSchedule());
        if (ruleId == null) {
            UUID id = jdbc.queryForObject("""
                INSERT INTO auralife.checkpoint_rules(name,checkpoint_type,trigger_condition,
                    session_milestone,session_milestones,completion_percentage,day_offset,
                    notification_schedule,mandatory,active,sequence_order,created_by,updated_by)
                VALUES (?::text,?::text,?::text,?,?,?::jsonb,?,?,?::jsonb,?,?,?,?)
                RETURNING id
                """, UUID.class, request.name().trim(), request.checkpointType(),
                request.triggerCondition(), request.sessionMilestone(), milestones,
                request.completionPercentage(), request.dayOffset(), schedule,
                request.mandatory(), request.active(), request.sequenceOrder() == null
                    ? 0 : request.sequenceOrder(), actorId, actorId);
            audit.record(actorId,"CHECKPOINT_RULE_CREATED","CHECKPOINT_RULE",id,
                Map.of(),Map.of("name",request.name()),"Admin automation configuration","SUCCESS",
                null,null,null);
            return Map.of("id",id,"status","CREATED");
        }
        Map<String,Object> previous = jdbc.queryForMap(
            "SELECT * FROM auralife.checkpoint_rules WHERE id=?", ruleId);
        int updated = jdbc.update("""
            UPDATE auralife.checkpoint_rules SET name=?,checkpoint_type=?,trigger_condition=?,
              session_milestone=?,session_milestones=?::jsonb,completion_percentage=?,
              day_offset=?,notification_schedule=?::jsonb,mandatory=?,active=?,
              sequence_order=?,updated_by=?,updated_at=now() WHERE id=?
            """, request.name().trim(), request.checkpointType(), request.triggerCondition(),
            request.sessionMilestone(), milestones, request.completionPercentage(),
            request.dayOffset(), schedule, request.mandatory(), request.active(),
            request.sequenceOrder() == null ? 0 : request.sequenceOrder(), actorId, ruleId);
        if (updated != 1) throw notFound("CHECKPOINT_RULE_NOT_FOUND","Checkpoint rule was not found.");
        audit.record(actorId,"CHECKPOINT_RULE_UPDATED","CHECKPOINT_RULE",ruleId,
            previous,Map.of("name",request.name(),"active",request.active()),
            "Admin automation configuration","SUCCESS",null,null,null);
        return Map.of("id",ruleId,"status","UPDATED");
    }

    @Transactional
    public Map<String,Object> generateForCase(UUID caseId, UUID actorId) {
        Map<String,Object> caseRow = jdbc.queryForMap("""
            SELECT ce.id,ce.customer_id,ce.status,ce.start_date,ce.completion_date,
              COALESCE((SELECT count(*) FROM auralife.appointments a
                WHERE a.case_episode_id=ce.id AND a.status<> 'CANCELLED'),0) AS allocated,
              COALESCE((SELECT count(*) FROM auralife.therapy_sessions ts
                WHERE ts.case_episode_id=ce.id AND ts.status='COMPLETED'),0) AS completed,
              COALESCE((SELECT count(*) FROM auralife.therapy_sessions ts
                WHERE ts.case_episode_id=ce.id AND ts.status='MISSED'),0) AS missed,
              COALESCE((SELECT count(*) FROM auralife.therapy_sessions ts
                WHERE ts.case_episode_id=ce.id AND ts.status='RESCHEDULED'),0) AS rescheduled
            FROM auralife.case_episodes ce WHERE ce.id=?
            """, caseId);
        int allocated = ((Number)caseRow.get("allocated")).intValue();
        int completed = ((Number)caseRow.get("completed")).intValue();
        int missed = ((Number)caseRow.get("missed")).intValue();
        int rescheduled = ((Number)caseRow.get("rescheduled")).intValue();
        LocalDate start = (LocalDate)caseRow.get("start_date");
        LocalDate completion = (LocalDate)caseRow.get("completion_date");
        UUID customerId = (UUID)caseRow.get("customer_id");
        String caseStatus = (String)caseRow.get("status");
        List<Map<String,Object>> ruleRows = jdbc.query("""
            SELECT id,checkpoint_type,trigger_condition,session_milestone,
              session_milestones,completion_percentage,day_offset
            FROM auralife.checkpoint_rules WHERE active=true
            ORDER BY sequence_order
            """, (rs,row)->{
                Map<String,Object> item = new LinkedHashMap<>();
                item.put("id",rs.getObject("id",UUID.class));
                item.put("checkpointType",rs.getString("checkpoint_type"));
                item.put("triggerCondition",rs.getString("trigger_condition"));
                item.put("sessionMilestone",rs.getObject("session_milestone",Integer.class));
                item.put("sessionMilestones",readJsonList(rs.getString("session_milestones")));
                item.put("completionPercentage",rs.getObject("completion_percentage",Integer.class));
                item.put("dayOffset",rs.getObject("day_offset",Integer.class));
                return item;
            });
        int generated = 0;
        for (Map<String,Object> rule : ruleRows) {
            String trigger = (String)rule.get("triggerCondition");
            if ("SESSION_MILESTONE".equals(trigger)) {
                List<Integer> milestones = milestones(rule);
                for (Integer milestone : milestones) {
                    if (completed >= milestone) {
                        generated += createCheckpoint(customerId,caseId,(UUID)rule.get("id"),
                            (String)rule.get("checkpointType"),milestone,
                            sessionDate(caseId,milestone,start),actorId);
                    }
                }
            } else if ("PERCENTAGE".equals(trigger)) {
                Integer percentage = (Integer)rule.get("completionPercentage");
                if (percentage != null && allocated > 0) {
                    int target = (int)Math.ceil(allocated * percentage / 100.0);
                    if (completed >= target) {
                        generated += createCheckpoint(customerId,caseId,(UUID)rule.get("id"),
                            (String)rule.get("checkpointType"),target,
                            sessionDate(caseId,target,start),actorId);
                    }
                }
            } else if ("BEFORE_CLOSURE".equals(trigger)
                && ("COMPLETED".equals(caseStatus) || (allocated > 0 && completed >= allocated))) {
                generated += createCheckpoint(customerId,caseId,(UUID)rule.get("id"),
                    (String)rule.get("checkpointType"),null,
                    completion == null ? LocalDate.now(IndiaTime.ZONE) : completion,actorId);
            } else if ("DAYS_AFTER_COMPLETION".equals(trigger) && completion != null) {
                Integer offset = (Integer)rule.get("dayOffset");
                LocalDate due = completion.plusDays(offset == null ? 0 : offset);
                if (!due.isAfter(LocalDate.now(IndiaTime.ZONE))) {
                    generated += createCheckpoint(customerId,caseId,(UUID)rule.get("id"),
                        (String)rule.get("checkpointType"),null,due,actorId);
                }
            }
        }
        return Map.of("caseId",caseId,"generated",generated,"completedSessions",completed,
            "missedSessions",missed,"rescheduledSessions",rescheduled,
            "allocatedSessions",allocated);
    }

    @Scheduled(cron="${app.automation.checkpoint-cron:0 15 1 * * *}", zone="Asia/Kolkata")
    @Transactional
    public void runScheduledGeneration() {
        if (!automationEnabled("CHECKPOINT_AUTOMATION")) return;
        String key = "checkpoint-generation:" + LocalDate.now(IndiaTime.ZONE);
        UUID jobId = startJob("CHECKPOINT_GENERATION",key,"SYSTEM",null);
        if (jobId == null) return;
        try {
            int generated = 0;
            for (UUID caseId : jdbc.queryForList(
                "SELECT id FROM auralife.case_episodes WHERE status IN ('ACTIVE','COMPLETED')",
                UUID.class)) {
                try {
                    generated += ((Number)generateForCase(caseId,null).get("generated")).intValue();
                } catch (Exception exception) {
                    logJobFailure(caseId, exception);
                }
            }
            completeJob(jobId,generated);
        } catch (Exception exception) {
            failJob(jobId,exception);
        }
    }

    @Scheduled(cron="${app.automation.reminder-cron:0 30 8 * * *}", zone="Asia/Kolkata")
    @Transactional
    public void enqueueCheckpointReminders() {
        if (!automationEnabled("CHECKPOINT_AUTOMATION")) return;
        LocalDate today = LocalDate.now(IndiaTime.ZONE);
        for (Map<String,Object> row : jdbc.query("""
            SELECT hc.id,hc.customer_id,hc.case_episode_id,hc.scheduled_date,
                   hc.checkpoint_type,cr.notification_schedule,c.phone_e164,c.guest_email,
                   c.preferred_communication_channel
            FROM auralife.healing_checkpoints hc
            JOIN auralife.checkpoint_rules cr ON cr.id=hc.rule_id
            JOIN auralife.customers c ON c.id=hc.customer_id
            WHERE hc.review_status IN ('SCHEDULED','PENDING','OVERDUE')
            """, (rs,row)->{
                Map<String,Object> item = new LinkedHashMap<>();
                item.put("id",rs.getObject("id",UUID.class));
                item.put("customerId",rs.getObject("customer_id",UUID.class));
                item.put("caseId",rs.getObject("case_episode_id",UUID.class));
                item.put("scheduledDate",rs.getObject("scheduled_date",LocalDate.class));
                item.put("checkpointType",rs.getString("checkpoint_type"));
                item.put("schedule",readJsonMap(rs.getString("notification_schedule")));
                item.put("phone",rs.getString("phone_e164"));
                item.put("email",rs.getString("guest_email"));
                item.put("channel",rs.getString("preferred_communication_channel"));
                return item;
            })) {
            LocalDate scheduled = (LocalDate)row.get("scheduledDate");
            Map<String,Object> schedule = mapValue(row.get("schedule"));
            if (!scheduled.isBefore(today)) {
                for (Number offset : numberList(schedule.get("upcomingDays"))) {
                    if (scheduled.minusDays(offset.longValue()).equals(today)) {
                        enqueueReminder(row,"UPCOMING_CHECKPOINT",today);
                    }
                }
            } else {
                for (Number offset : numberList(schedule.get("overdueDays"))) {
                    if (scheduled.plusDays(offset.longValue()).equals(today)) {
                        enqueueReminder(row,"OVERDUE_CHECKPOINT",today);
                    }
                }
            }
        }
    }

    @Transactional
    public Map<String,Object> submitCheckpoint(UUID checkpointId, UUID actorId,
        CheckpointSubmissionRequest request, boolean healerOnly) {
        if (healerOnly) {
            Integer count = jdbc.queryForObject("""
                SELECT count(*) FROM auralife.healing_checkpoints hc
                JOIN auralife.case_episodes ce ON ce.id=hc.case_episode_id
                JOIN auralife.healers h ON h.id=ce.healer_id
                WHERE hc.id=? AND h.user_id=?
                """, Integer.class, checkpointId, actorId);
            if (count == null || count == 0) throw forbidden("CHECKPOINT_NOT_ASSIGNED",
                "This checkpoint is not assigned to the authenticated healer.");
        }
        Map<String,Object> before = jdbc.queryForMap(
            "SELECT * FROM auralife.healing_checkpoints WHERE id=?", checkpointId);
        LocalDate actual = request.actualReviewDate();
        if (actual == null && "COMPLETED".equals(request.reviewStatus())) {
            actual = LocalDate.now(IndiaTime.ZONE);
        }
        int updated = jdbc.update("""
            UPDATE auralife.healing_checkpoints SET customer_feedback=?,healer_observations=?,
              progress_summary=?,review_status=?,next_recommended_action=?,
              actual_review_date=?,updated_by=?,updated_at=now() WHERE id=?
            """, request.customerFeedback(), request.healerObservations(), request.progressSummary(),
            request.reviewStatus(), request.nextRecommendedAction(), actual, actorId, checkpointId);
        if (updated != 1) throw notFound("CHECKPOINT_NOT_FOUND","Checkpoint was not found.");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("customerFeedback", request.customerFeedback());
        payload.put("healerObservations", request.healerObservations());
        payload.put("progressSummary", request.progressSummary());
        payload.put("reviewStatus", request.reviewStatus());
        payload.put("nextRecommendedAction", request.nextRecommendedAction());
        payload.put("actualReviewDate", actual);
        lifecycle.saveDraft("CHECKPOINT_REVIEW", checkpointId, actorId, payload,
            "Checkpoint review saved.");
        if ("COMPLETED".equals(request.reviewStatus())) {
            lifecycle.submit("CHECKPOINT_REVIEW", checkpointId, actorId, payload,
                "Checkpoint submitted for review.");
        }
        audit.record(actorId,"CHECKPOINT_UPDATED","HEALING_CHECKPOINT",checkpointId,
            before,Map.of("reviewStatus",request.reviewStatus(),"actualReviewDate",actual),
            "Checkpoint review submitted","SUCCESS",null,null,null);
        return Map.of("id",checkpointId,"status",request.reviewStatus());
    }

    @Transactional
    public Map<String,Object> decideCheckpoint(UUID checkpointId, UUID actorId,
        CheckpointReviewDecisionRequest request) {
        Integer authorized = jdbc.queryForObject("""
            SELECT count(*) FROM auralife.user_roles ur
            JOIN auralife.roles r ON r.id=ur.role_id
            WHERE ur.user_id=? AND r.code IN ('ADMIN','LEAD_PRACTITIONER')
            """, Integer.class, actorId);
        if (authorized == null || authorized == 0) {
            throw forbidden("CHECKPOINT_REVIEW_NOT_ALLOWED",
                "Only an administrator or lead practitioner can review a checkpoint.");
        }
        jdbc.queryForMap("""
            SELECT id,review_status FROM auralife.healing_checkpoints
            WHERE id=? FOR UPDATE
            """, checkpointId);
        Map<String,Object> lifecycleState = lifecycle.detailIfExists(
            "CHECKPOINT_REVIEW", checkpointId);
        if (lifecycleState == null || !"SUBMITTED".equals(lifecycleState.get("status"))) {
            throw conflict("CHECKPOINT_NOT_SUBMITTED",
                "Only a submitted checkpoint can be reviewed.");
        }
        if ("APPROVE".equals(request.decision())) {
            lifecycle.lock("CHECKPOINT_REVIEW", checkpointId, actorId, request.comments());
        } else {
            if (request.reason() == null || request.reason().isBlank()) {
                throw badRequest("RETURN_REASON_REQUIRED",
                    "A reason is required when returning a checkpoint for correction.");
            }
            lifecycle.returnForCorrection("CHECKPOINT_REVIEW", checkpointId,
                actorId, request.reason(), request.comments());
            jdbc.update("""
                UPDATE auralife.healing_checkpoints SET review_status='PENDING',
                    updated_by=?,updated_at=now() WHERE id=?
                """, actorId, checkpointId);
        }
        audit.record(actorId, "CHECKPOINT_" + request.decision(),
            "HEALING_CHECKPOINT", checkpointId,
            Map.of("lifecycleStatus", "SUBMITTED"),
            Map.of("lifecycleStatus", "APPROVE".equals(request.decision())
                ? "LOCKED" : "DRAFT"),
            request.reason() == null ? request.comments() : request.reason(),
            "SUCCESS", null, null, null);
        return lifecycle.detail("CHECKPOINT_REVIEW", checkpointId);
    }

    @Transactional
    public Map<String,Object> evaluateMaintenance(UUID caseId, UUID actorId) {
        Map<String,Object> caseRow = jdbc.queryForMap("""
            SELECT ce.id,ce.customer_id,ce.status,ce.consent_accepted,
              (SELECT count(*) FROM auralife.therapy_sessions ts
                WHERE ts.case_episode_id=ce.id AND ts.status='COMPLETED') AS completed,
              EXISTS(SELECT 1 FROM auralife.maintenance_packages mp
                WHERE mp.case_episode_id=ce.id AND mp.status='ACTIVE') AS already_active,
              EXISTS(SELECT 1 FROM auralife.healing_checkpoints hc
                WHERE hc.case_episode_id=ce.id AND hc.checkpoint_type='FINAL_REVIEW'
                  AND hc.review_status='COMPLETED') AS final_review,
              EXISTS(SELECT 1 FROM auralife.payments p
                WHERE p.customer_id=ce.customer_id AND p.status='PENDING') AS outstanding,
              EXISTS(SELECT 1 FROM auralife.healing_plans hp
                WHERE hp.case_episode_id=ce.id AND hp.outstanding_balance>0) AS plan_outstanding
            FROM auralife.case_episodes ce WHERE ce.id=?
            """, caseId);
        UUID ruleId = jdbc.queryForObject("""
            SELECT id FROM auralife.maintenance_eligibility_rules
            WHERE active=true ORDER BY sequence_order LIMIT 1
            """, UUID.class);
        List<Map<String,Object>> existingRecommendations = jdbc.queryForList("""
            SELECT mr.id,mr.eligibility_status,mr.reason,rl.status AS lifecycle_status
            FROM auralife.maintenance_recommendations mr
            LEFT JOIN auralife.record_lifecycles rl
              ON rl.record_type='MAINTENANCE_RECOMMENDATION' AND rl.record_id=mr.id
            WHERE mr.case_episode_id=? AND mr.rule_id=?
            """, caseId, ruleId);
        if (!existingRecommendations.isEmpty()) {
            Map<String,Object> existing = existingRecommendations.get(0);
            if (List.of("SUBMITTED", "LOCKED").contains(existing.get("lifecycle_status"))) {
                return Map.of("id", existing.get("id"),
                    "eligibilityStatus", existing.get("eligibility_status"),
                    "reason", existing.get("reason"),
                    "lifecycleStatus", existing.get("lifecycle_status"));
            }
        }
        Map<String,Object> rule = jdbc.queryForMap(
            "SELECT * FROM auralife.maintenance_eligibility_rules WHERE id=?", ruleId);
        int completed = ((Number)caseRow.get("completed")).intValue();
        boolean alreadyActive = (Boolean)caseRow.get("already_active");
        boolean finalReview = (Boolean)caseRow.get("final_review");
        boolean outstanding = (Boolean)caseRow.get("outstanding")
            || (Boolean)caseRow.get("plan_outstanding");
        boolean consent = (Boolean)caseRow.get("consent_accepted");
        String status;
        String reason;
        if (alreadyActive) {
            status = "ALREADY_ACTIVE"; reason = "A maintenance package is already active.";
        } else if (completed < ((Number)rule.get("minimum_completed_sessions")).intValue()
            || !"COMPLETED".equals(caseRow.get("status")) && !"MAINTENANCE".equals(caseRow.get("status"))) {
            status = "NOT_ELIGIBLE"; reason = "Episode status or completed regular-session milestone has not been reached.";
        } else if ((Boolean)rule.get("require_final_review") && !finalReview) {
            status = "PENDING_REVIEW"; reason = "Final review is pending.";
        } else if ((Boolean)rule.get("require_no_outstanding_payment") && outstanding) {
            status = "PENDING_REVIEW"; reason = "Outstanding payment requires review.";
        } else if ((Boolean)rule.get("require_customer_consent") && !consent) {
            status = "PENDING_REVIEW"; reason = "Customer consent is pending.";
        } else {
            status = "ELIGIBLE"; reason = "Maintenance eligibility criteria are satisfied.";
        }
        UUID recommendationId = jdbc.queryForObject("""
            INSERT INTO auralife.maintenance_recommendations(
              customer_id,case_episode_id,rule_id,eligibility_status,
              recommendation_status,reason,created_by)
            VALUES (?,?,?,?,'PENDING',?,?)
            ON CONFLICT (case_episode_id,rule_id) DO UPDATE SET
              eligibility_status=EXCLUDED.eligibility_status,
              reason=EXCLUDED.reason,created_by=coalesce(
                  auralife.maintenance_recommendations.created_by,EXCLUDED.created_by),
              updated_at=now()
            RETURNING id
            """, UUID.class, caseRow.get("customer_id"),caseId,ruleId,status,reason,actorId);
        Map<String,Object> recommendationPayload = new LinkedHashMap<>();
        recommendationPayload.put("customerId", caseRow.get("customer_id"));
        recommendationPayload.put("caseEpisodeId", caseId);
        recommendationPayload.put("eligibilityStatus", status);
        recommendationPayload.put("reason", reason);
        lifecycle.saveDraft("MAINTENANCE_RECOMMENDATION", recommendationId, actorId,
            recommendationPayload, "Maintenance recommendation generated.");
        lifecycle.submit("MAINTENANCE_RECOMMENDATION", recommendationId, actorId,
            recommendationPayload, null);
        if ("ELIGIBLE".equals(status)) {
            enqueueMaintenanceNotification((UUID)caseRow.get("customer_id"),caseId,
                recommendationId,"MAINTENANCE_ELIGIBLE");
        }
        audit.record(actorId,"MAINTENANCE_RECOMMENDATION_GENERATED",
            "MAINTENANCE_RECOMMENDATION",recommendationId,Map.of(),Map.of("eligibilityStatus",status),
            reason,"SUCCESS",null,null,null);
        return Map.of("id",recommendationId,"eligibilityStatus",status,"reason",reason);
    }

    @Transactional
    public Map<String,Object> decideMaintenance(UUID recommendationId,
        MaintenanceDecisionRequest request, UUID actorId) {
        Map<String,Object> row = jdbc.queryForMap("""
            SELECT id,customer_id,case_episode_id,recommendation_status
            FROM auralife.maintenance_recommendations WHERE id=? FOR UPDATE
            """, recommendationId);
        if (!"PENDING".equals(row.get("recommendation_status"))) {
            throw conflict("MAINTENANCE_ALREADY_REVIEWED","Maintenance recommendation was already reviewed.");
        }
        Map<String,Object> lifecycleState = lifecycle.detailIfExists(
            "MAINTENANCE_RECOMMENDATION", recommendationId);
        if (lifecycleState == null) {
            Map<String,Object> payload = Map.of("customerId", row.get("customer_id"),
                "caseEpisodeId", row.get("case_episode_id"));
            lifecycle.saveDraft("MAINTENANCE_RECOMMENDATION", recommendationId,
                actorId, payload, "Maintenance recommendation submitted.");
            lifecycle.submit("MAINTENANCE_RECOMMENDATION", recommendationId,
                actorId, payload, null);
        }
        boolean returning = "RETURN_FOR_CORRECTION".equals(request.decision());
        String decisionStatus = returning ? "PENDING" : request.decision();
        jdbc.update("""
            UPDATE auralife.maintenance_recommendations SET recommendation_status=?,
              reviewed_by=?,reviewed_at=now(),reason=?,updated_at=now() WHERE id=?
            """, decisionStatus, actorId, request.reason(), recommendationId);
        if ("APPROVED".equals(request.decision())) {
            lifecycle.lock("MAINTENANCE_RECOMMENDATION", recommendationId,
                actorId, request.reason());
            createNextPackage((UUID)row.get("customer_id"),(UUID)row.get("case_episode_id"),
                recommendationId,actorId);
        } else if (returning) {
            lifecycle.returnForCorrection("MAINTENANCE_RECOMMENDATION",
                recommendationId, actorId, request.reason());
        } else {
            lifecycle.lock("MAINTENANCE_RECOMMENDATION", recommendationId,
                actorId, request.reason());
        }
        audit.record(actorId,"MAINTENANCE_"+request.decision(),"MAINTENANCE_RECOMMENDATION",
            recommendationId,Map.of("status","PENDING"),
            Map.of("status",request.decision()),request.reason(),"SUCCESS",null,null,null);
        return Map.of("id",recommendationId,"status",request.decision());
    }

    @Transactional
    public Map<String,Object> activateMaintenancePackage(UUID packageId, UUID paymentId,
        UUID actorId) {
        Map<String,Object> packageRow = jdbc.queryForMap("""
            SELECT mp.id,mp.customer_id,mp.case_episode_id,mp.status,mp.healing_plan_id,
              mp.validity_days,mp.activation_date,mp.expiry_date
            FROM auralife.maintenance_packages mp
            WHERE mp.id=?
            """, packageId);
        if (!"PENDING_PAYMENT".equals(packageRow.get("status"))) {
            throw conflict("PACKAGE_NOT_PENDING","Package is not awaiting payment confirmation.");
        }
        Map<String,Object> payment = jdbc.queryForMap("""
            SELECT id,status,customer_id,healing_plan_id,paid_at
            FROM auralife.payments WHERE id=?
            """, paymentId);
        if (!"PAID".equals(payment.get("status"))
            || !packageRow.get("customer_id").equals(payment.get("customer_id"))
            || (packageRow.get("healing_plan_id") != null
                && !packageRow.get("healing_plan_id").equals(payment.get("healing_plan_id")))) {
            throw conflict("PAYMENT_NOT_CONFIRMED","A confirmed payment for this customer and package is required.");
        }
        int validityDays = ((Number)packageRow.get("validity_days")).intValue();
        jdbc.update("""
            UPDATE auralife.maintenance_packages SET status='ACTIVE',payment_id=?,
              payment_confirmed_at=COALESCE(?,now()),
              activation_date=COALESCE(activation_date,current_date),
              expiry_date=COALESCE(expiry_date,COALESCE(activation_date,current_date)+?),
              valid_from=COALESCE(valid_from,COALESCE(activation_date,current_date)::timestamptz),
              expires_at=COALESCE(expires_at,
                (COALESCE(activation_date,current_date)+?)::timestamptz),
              activated_by=?,activated_at=now(),
              updated_at=now() WHERE id=? AND status='PENDING_PAYMENT'
            """, paymentId,payment.get("paid_at"),validityDays,validityDays,actorId,packageId);
        audit.record(actorId,"MAINTENANCE_PACKAGE_ACTIVATED","MAINTENANCE_PACKAGE",packageId,
            Map.of("status","PENDING_PAYMENT"),Map.of("status","ACTIVE","paymentId",paymentId),
            "Confirmed payment verified","SUCCESS",null,null,null);
        return Map.of("id",packageId,"status","ACTIVE");
    }

    @Transactional
    public Map<String,Object> recordMaintenanceSession(UUID packageId, UUID therapySessionId,
        UUID actorId) {
        Map<String,Object> packageRow = jdbc.queryForMap("""
            SELECT mp.id,mp.case_episode_id,mp.status,mp.entitlement_sessions,
              mp.used_sessions,mp.expires_at,mp.expiry_date,mp.activation_date
            FROM auralife.maintenance_packages mp WHERE mp.id=? FOR UPDATE
            """, packageId);
        boolean admin = Boolean.TRUE.equals(jdbc.queryForObject("""
            SELECT EXISTS (
              SELECT 1 FROM auralife.user_roles ur
              JOIN auralife.roles r ON r.id=ur.role_id
              WHERE ur.user_id=? AND r.code='ADMIN'
            )
            """, Boolean.class, actorId));
        boolean assignedHealer = Boolean.TRUE.equals(jdbc.queryForObject("""
            SELECT EXISTS (
              SELECT 1 FROM auralife.maintenance_packages mp
              JOIN auralife.case_episodes ce ON ce.id=mp.case_episode_id
              JOIN auralife.healers h ON h.id=ce.healer_id
              WHERE mp.id=? AND h.user_id=?
            )
            """, Boolean.class, packageId, actorId));
        if (!admin && !assignedHealer) {
            throw new ApiException(HttpStatus.FORBIDDEN, "MAINTENANCE_PACKAGE_ACCESS_DENIED",
                "Only an administrator or the healer assigned to the original case can record session completion.");
        }
        if (!"ACTIVE".equals(packageRow.get("status"))
            || (packageRow.get("expiry_date") != null
                && dateValue(packageRow.get("expiry_date"))
                    .isBefore(java.time.LocalDate.now(IndiaTime.ZONE)))
            || (packageRow.get("activation_date") != null
                && dateValue(packageRow.get("activation_date"))
                    .isAfter(java.time.LocalDate.now(IndiaTime.ZONE)))) {
            throw conflict("PACKAGE_NOT_ACTIVE","Maintenance package is not active.");
        }
        int used = ((Number)packageRow.get("used_sessions")).intValue();
        int entitlement = ((Number)packageRow.get("entitlement_sessions")).intValue();
        Map<String,Object> session = jdbc.queryForMap("""
            SELECT ts.id,ts.case_episode_id,ts.session_number,ts.appointment_id,
              a.booking_type,a.maintenance_package_id,a.maintenance_session_number,
              EXISTS (SELECT 1 FROM auralife.healing_plan_sessions hps
                WHERE hps.appointment_id=a.id AND hps.status<>'CANCELLED') AS regular_package
            FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            WHERE ts.id=? AND ts.status='COMPLETED'
            """, therapySessionId);
        if (!packageRow.get("case_episode_id").equals(session.get("case_episode_id"))) {
            throw conflict("SESSION_CASE_MISMATCH","The session does not belong to this episode.");
        }
        if (Set.of("FREE_SAMPLE","FREE_TRIAL","THURSDAY_CAMP").contains(session.get("booking_type"))
            || Boolean.TRUE.equals(session.get("regular_package"))) {
            throw conflict("SESSION_NOT_ELIGIBLE_FOR_MAINTENANCE",
                "Free trial and regular healing package sessions cannot consume maintenance sessions.");
        }
        if (session.get("maintenance_package_id") != null
            && !packageId.equals(session.get("maintenance_package_id"))) {
            throw conflict("SESSION_ALREADY_ALLOCATED","The booking is already assigned to another maintenance package.");
        }
        Map<String,Object> prior = jdbc.query("""
            SELECT package_id,reversed_at FROM auralife.maintenance_package_sessions
            WHERE therapy_session_id=?
            """, (rs,row) -> {
                Map<String,Object> value=new LinkedHashMap<>();
                value.put("packageId",rs.getObject("package_id",UUID.class));
                value.put("reversedAt",rs.getObject("reversed_at"));
                return value;
            }, therapySessionId).stream().findFirst().orElse(null);
        if (prior != null && packageId.equals(prior.get("packageId"))
            && prior.get("reversedAt") == null) {
            return Map.of("packageId",packageId,"usedSessions",used,
                "remainingSessions",entitlement-used);
        }
        if (used >= entitlement) {
            throw conflict("PACKAGE_ENTITLEMENT_EXCEEDED","No maintenance sessions remain.");
        }
        jdbc.update("""
            UPDATE auralife.appointments SET maintenance_package_id=?
            ,maintenance_session_number=COALESCE(maintenance_session_number,?)
            WHERE id=? AND (maintenance_package_id IS NULL OR maintenance_package_id=?)
            """, packageId,used+1,session.get("appointment_id"),packageId);
        Object maintenanceSequence = session.get("maintenance_session_number");
        if (maintenanceSequence == null) maintenanceSequence = used + 1;
        int inserted = jdbc.update("""
            INSERT INTO auralife.maintenance_package_sessions(
              package_id,therapy_session_id,session_number,recorded_by)
            VALUES (?,?,?,?)
            ON CONFLICT (therapy_session_id) DO UPDATE SET
              used_at=now(),reversed_at=NULL,recorded_by=EXCLUDED.recorded_by
            WHERE auralife.maintenance_package_sessions.package_id=EXCLUDED.package_id
              AND auralife.maintenance_package_sessions.reversed_at IS NOT NULL
            """, packageId,therapySessionId,maintenanceSequence,actorId);
        if (inserted != 1) throw conflict("SESSION_ALREADY_USED","The session is already allocated.");
        jdbc.update("""
            UPDATE auralife.maintenance_packages
            SET used_sessions=used_sessions+1,
              status=CASE WHEN used_sessions+1>=entitlement_sessions
                THEN 'FULLY_UTILIZED' ELSE status END,updated_at=now()
            WHERE id=?
            """, packageId);
        jdbc.update("""
            INSERT INTO auralife.maintenance_package_events(
              package_id,event_type,actor_user_id,reason,previous_value,new_value)
            VALUES (?,'SESSION_CONSUMED',?,'Authorized completed therapy session',
              jsonb_build_object('usedSessions',?),
              jsonb_build_object('usedSessions',?,'therapySessionId',?))
            """,packageId,actorId,used,used+1,therapySessionId);
        audit.record(actorId,"MAINTENANCE_SESSION_USED","MAINTENANCE_PACKAGE",packageId,
            Map.of("usedSessions",used),Map.of("usedSessions",used+1),
            "Maintenance entitlement usage recorded","SUCCESS",null,null,null);
        return Map.of("packageId",packageId,"usedSessions",used+1,
            "remainingSessions",entitlement-used-1);
    }

    @Transactional
    public void setAutomationEnabled(String key, boolean enabled, UUID actorId) {
        jdbc.update("""
            INSERT INTO auralife.automation_controls(key,enabled,updated_by,updated_at)
            VALUES (?, ?, ?, now())
            ON CONFLICT (key) DO UPDATE SET enabled=EXCLUDED.enabled,
              updated_by=EXCLUDED.updated_by,updated_at=now()
            """, key, enabled, actorId);
        audit.record(actorId,"AUTOMATION_CONTROL_UPDATED","AUTOMATION_CONTROL",
            null,Map.of(),Map.of("key",key,"enabled",enabled),"Automation control changed",
            "SUCCESS",null,null,null);
    }

    @Transactional
    public Map<String,Object> retryFailedJob(UUID jobId, UUID actorId) {
        Map<String,Object> job = jdbc.queryForMap(
            "SELECT id,job_type,entity_type,entity_id FROM auralife.automation_job_runs WHERE id=? AND status='FAILED'",
            jobId);
        UUID retryId = startJob((String)job.get("job_type"),
            "retry:"+jobId+":"+UUID.randomUUID(),(String)job.get("entity_type"),
            (UUID)job.get("entity_id"));
        if (retryId == null) throw conflict("RETRY_ALREADY_RUNNING","Retry job is already running.");
        try {
            if ("CHECKPOINT_GENERATION".equals(job.get("job_type"))) {
                for (UUID caseId : jdbc.queryForList(
                    "SELECT id FROM auralife.case_episodes WHERE status IN ('ACTIVE','COMPLETED')",
                    UUID.class)) {
                    generateForCase(caseId,actorId);
                }
            }
            completeJob(retryId,0);
            audit.record(actorId,"AUTOMATION_JOB_RETRIED","AUTOMATION_JOB",retryId,
                Map.of("failedJobId",jobId),Map.of("status","SUCCEEDED"),
                "Manual retry","SUCCESS",null,null,null);
            return Map.of("id",retryId,"status","SUCCEEDED");
        } catch (Exception exception) {
            failJob(retryId,exception);
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public List<Map<String,Object>> report(String reportType) {
        return switch (reportType.toUpperCase()) {
            case "OVERDUE_REVIEWS" -> checkpointRows("""
                WHERE hc.review_status IN ('SCHEDULED','PENDING','OVERDUE')
                  AND hc.scheduled_date<current_date ORDER BY hc.scheduled_date
                """);
            case "MAINTENANCE_ELIGIBILITY" -> maintenanceRows("""
                WHERE 1=1 ORDER BY mr.created_at DESC
                """);
            case "MAINTENANCE_UTILIZATION" -> jdbc.query("""
                SELECT mp.id,mp.package_type,mp.entitlement_sessions,mp.used_sessions,
                  mp.entitlement_sessions-mp.used_sessions AS remaining_sessions,
                  mp.status,mp.expires_at,c.full_name
                FROM auralife.maintenance_packages mp
                JOIN auralife.customers c ON c.id=mp.customer_id
                ORDER BY mp.created_at DESC
                """, (rs,row)->Map.of("id",rs.getObject("id",UUID.class),
                    "packageType",rs.getString("package_type"),
                    "entitlementSessions",rs.getInt("entitlement_sessions"),
                    "usedSessions",rs.getInt("used_sessions"),
                    "remainingSessions",rs.getInt("remaining_sessions"),
                    "status",rs.getString("status"),
                    "expiresAt",rs.getObject("expires_at",OffsetDateTime.class),
                    "customerName",rs.getString("full_name")));
            case "CHECKPOINT_COMPLETION" -> checkpointRows(
                "WHERE 1=1 ORDER BY hc.scheduled_date DESC");
            case "EPISODE_PROGRESS" -> jdbc.query("""
                SELECT ce.id,ce.case_ref,c.full_name AS customer_name,
                  count(DISTINCT a.id) FILTER (WHERE a.status<> 'CANCELLED') AS allocated,
                  count(DISTINCT ts.id) FILTER (WHERE ts.status='COMPLETED') AS completed,
                  count(DISTINCT ts.id) FILTER (WHERE ts.status='MISSED') AS missed,
                  count(DISTINCT ts.id) FILTER (WHERE ts.status='RESCHEDULED') AS rescheduled
                FROM auralife.case_episodes ce
                JOIN auralife.customers c ON c.id=ce.customer_id
                LEFT JOIN auralife.appointments a ON a.case_episode_id=ce.id
                LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
                GROUP BY ce.id,ce.case_ref,c.full_name ORDER BY ce.start_date DESC
                """, (rs,row)->Map.of("caseEpisodeId",rs.getObject("id",UUID.class),
                    "caseRef",rs.getString("case_ref"),"customerName",rs.getString("customer_name"),
                    "allocatedSessions",rs.getLong("allocated"),
                    "completedSessions",rs.getLong("completed"),
                    "missedSessions",rs.getLong("missed"),
                    "rescheduledSessions",rs.getLong("rescheduled")));
            case "MAINTENANCE_EXPIRY" -> jdbc.query("""
                SELECT mp.id,mp.package_type,mp.status,mp.expires_at,c.full_name AS customer_name
                FROM auralife.maintenance_packages mp
                JOIN auralife.customers c ON c.id=mp.customer_id
                WHERE mp.status='ACTIVE' ORDER BY mp.expires_at
                """, (rs,row)->Map.of("id",rs.getObject("id",UUID.class),
                    "packageType",rs.getString("package_type"),"status",rs.getString("status"),
                    "expiresAt",rs.getObject("expires_at",OffsetDateTime.class),
                    "customerName",rs.getString("customer_name")));
            default -> checkpointRows("WHERE 1=1 ORDER BY hc.scheduled_date DESC");
        };
    }

    private int createCheckpoint(UUID customerId, UUID caseId, UUID ruleId,
        String type, Integer sessionNumber, LocalDate scheduledDate, UUID actorId) {
        if (scheduledDate == null) scheduledDate = LocalDate.now(IndiaTime.ZONE);
        String key = "checkpoint:"+caseId+":"+ruleId+":"+ (sessionNumber == null ? 0 : sessionNumber);
        String status = scheduledDate.isBefore(LocalDate.now(IndiaTime.ZONE)) ? "OVERDUE" : "SCHEDULED";
        int inserted = jdbc.update("""
            INSERT INTO auralife.healing_checkpoints(
              customer_id,case_episode_id,rule_id,checkpoint_type,related_session_number,
              scheduled_date,review_status,idempotency_key,created_by,updated_by)
            VALUES (?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT (idempotency_key) DO NOTHING
            """, customerId,caseId,ruleId,type,sessionNumber,scheduledDate,status,key,actorId,actorId);
        if (inserted == 1) {
            UUID id = jdbc.queryForObject(
                "SELECT id FROM auralife.healing_checkpoints WHERE idempotency_key=?",UUID.class,key);
            audit.record(actorId,"CHECKPOINT_GENERATED","HEALING_CHECKPOINT",id,
                Map.of(),Map.of("checkpointType",type,"scheduledDate",scheduledDate),
                "Automated checkpoint generation","SUCCESS",null,null,null);
        }
        return inserted;
    }

    private void createNextPackage(UUID customerId, UUID caseId, UUID recommendationId,
        UUID actorId) {
        List<Map<String,Object>> sequence = jdbc.query("""
            SELECT package_type,package_name,entitlement_sessions,validity_days
            FROM auralife.maintenance_package_sequence
            WHERE active=true ORDER BY sequence_position
            """, (rs,row)->{
                Map<String,Object> item=new LinkedHashMap<>();
                item.put("packageType",rs.getString("package_type"));
                item.put("packageName",rs.getString("package_name"));
                item.put("entitlementSessions",rs.getInt("entitlement_sessions"));
                item.put("validityDays",rs.getInt("validity_days"));
                return item;
            });
        List<String> existing = jdbc.queryForList("""
            SELECT package_type FROM auralife.maintenance_packages
            WHERE case_episode_id=? AND status<> 'CANCELLED'
            """, String.class, caseId);
        for (Map<String,Object> item : sequence) {
            if (!existing.contains(item.get("packageType"))) {
                UUID packageId = UUID.randomUUID();
                String packageReference="MP-"+packageId.toString().replace("-","")
                    .substring(0,12).toUpperCase();
                int inserted = jdbc.update("""
                    INSERT INTO auralife.maintenance_packages(
                      id,package_reference,package_name,customer_id,case_episode_id,
                      recommendation_id,package_type,entitlement_sessions,status,
                      created_by,validity_days)
                    VALUES (?,?,?,?,?,?,?,?,'PENDING_PAYMENT',?,?)
                    ON CONFLICT DO NOTHING
                    """, packageId,packageReference,item.get("packageName"),customerId,
                    caseId,recommendationId,item.get("packageType"),
                    item.get("entitlementSessions"),actorId,item.get("validityDays"));
                if (inserted == 0) continue;
                audit.record(actorId,"MAINTENANCE_PACKAGE_CREATED","MAINTENANCE_PACKAGE",
                    packageId,Map.of(),Map.of("packageType",item.get("packageType")),
                    "Approved recommendation generated package","SUCCESS",null,null,null);
                return;
            }
        }
        throw conflict("MAINTENANCE_SEQUENCE_COMPLETE","The configured maintenance package sequence is complete.");
    }

    private UUID startJob(String jobType,String key,String entityType,UUID entityId) {
        if (!automationEnabled("CHECKPOINT_AUTOMATION") && "CHECKPOINT_GENERATION".equals(jobType)) return null;
        UUID id = insertReturningUuid("""
            INSERT INTO auralife.automation_job_runs(
              job_type,idempotency_key,entity_type,entity_id,status,attempt_count)
            VALUES (?, ?, ?, ?, 'RUNNING', 1)
            ON CONFLICT (idempotency_key) DO NOTHING
            RETURNING id
            """, jobType,key,entityType,entityId);
        return id;
    }

    private void completeJob(UUID jobId,int generated) {
        jdbc.update("""
            UPDATE auralife.automation_job_runs SET status='SUCCEEDED',
              error_message=?,completed_at=now(),updated_at=now() WHERE id=?
            """, "generated="+generated, jobId);
    }

    private void failJob(UUID jobId,Exception exception) {
        jdbc.update("""
            UPDATE auralife.automation_job_runs SET status='FAILED',
              error_message=?,completed_at=now(),updated_at=now() WHERE id=?
            """, exception.getMessage(),jobId);
    }

    private void logJobFailure(UUID caseId,Exception exception) {
        UUID id = insertReturningUuid("""
            INSERT INTO auralife.automation_job_runs(
              job_type,idempotency_key,entity_type,entity_id,status,error_message,
              attempt_count,completed_at)
            VALUES ('CASE_CHECKPOINT_GENERATION',?, 'CASE_EPISODE', ?, 'FAILED', ?, 1, now())
            ON CONFLICT (idempotency_key) DO NOTHING
            RETURNING id
            ""","case-checkpoint:"+caseId+":"+LocalDate.now(IndiaTime.ZONE),
            caseId,exception.getMessage());
        if (id != null) audit.record(null,"AUTOMATION_JOB_FAILED","AUTOMATION_JOB",id,
            Map.of(),Map.of("error",exception.getMessage()),"Case generation failure",
            "FAILURE",null,null,null);
    }

    private boolean automationEnabled(String key) {
        Boolean enabled = jdbc.queryForObject(
            "SELECT enabled FROM auralife.automation_controls WHERE key=?",Boolean.class,key);
        return enabled != null && enabled;
    }

    private void enqueueReminder(Map<String,Object> row,String eventType,LocalDate date) {
        UUID checkpointId=(UUID)row.get("id");
        UUID customerId=(UUID)row.get("customerId");
        UUID caseId=(UUID)row.get("caseId");
        String channel=channel((String)row.get("channel"));
        String recipient=recipient(channel,row);
        if (recipient == null) return;
        notifications.enqueueAutomationNotification(customerId,caseId,checkpointId,channel,
            eventType,recipient,"AuraLife checkpoint reminder",
            "Your AuraLife checkpoint review is " + eventType.toLowerCase().replace('_',' ') + ".",
            "checkpoint-reminder:"+checkpointId+":"+eventType+":"+date);
    }

    private void enqueueMaintenanceNotification(UUID customerId,UUID caseId,UUID entityId,
        String eventType) {
        Map<String,Object> customer=jdbc.queryForMap(
            "SELECT phone_e164,guest_email,preferred_communication_channel FROM auralife.customers WHERE id=?",
            customerId);
        String channel=channel((String)customer.get("preferred_communication_channel"));
        Map<String,Object> recipientRow=new LinkedHashMap<>();
        recipientRow.put("email",customer.get("guest_email"));
        recipientRow.put("phone",customer.get("phone_e164"));
        String recipient=recipient(channel,recipientRow);
        if (recipient == null) return;
        notifications.enqueueAutomationNotification(customerId,caseId,entityId,channel,
            eventType,recipient,"AuraLife maintenance eligibility",
            "Your AuraLife maintenance eligibility has been reviewed.",
            "maintenance:"+entityId+":"+eventType);
    }

    private String channel(String preferred) {
        if (preferred == null) return "EMAIL";
        return switch (preferred.toUpperCase()) {
            case "WHATSAPP" -> "WHATSAPP";
            case "SMS" -> "SMS";
            default -> "EMAIL";
        };
    }

    private String recipient(String channel,Map<String,Object> row) {
        String value = "EMAIL".equals(channel) ? (String)row.get("email")
            : (String)row.get("phone");
        if (value == null || value.isBlank()) return null;
        return value;
    }

    private LocalDate sessionDate(UUID caseId,Integer sessionNumber,LocalDate fallback) {
        LocalDate date=jdbc.query("""
            SELECT ts.actual_end_at FROM auralife.therapy_sessions ts
            WHERE ts.case_episode_id=? AND ts.session_number=? AND ts.status='COMPLETED'
            """, rs->rs.next()?rs.getObject("actual_end_at",OffsetDateTime.class).toLocalDate():null,
            caseId,sessionNumber);
        return date == null ? fallback : date;
    }

    private List<Integer> milestones(Map<String,Object> rule) {
        List<Integer> values = integerList(rule.get("sessionMilestones"));
        if (values == null || values.isEmpty()) {
            Integer single=(Integer)rule.get("sessionMilestone");
            return single == null ? List.of() : List.of(single);
        }
        return values;
    }

    private List<Map<String,Object>> checkpointRows(String where,Object... args) {
        String sql = """
            SELECT hc.id,hc.customer_id,hc.case_episode_id,hc.checkpoint_type,
              hc.related_session_number,hc.scheduled_date,hc.actual_review_date,
              hc.customer_feedback,hc.healer_observations,hc.progress_summary,
              hc.review_status,hc.next_recommended_action,c.full_name AS customer_name,
              ce.case_ref,h.display_name AS healer_name,rl.status AS lifecycle_status
            FROM auralife.healing_checkpoints hc
            JOIN auralife.customers c ON c.id=hc.customer_id
            JOIN auralife.case_episodes ce ON ce.id=hc.case_episode_id
            LEFT JOIN auralife.healers h ON h.id=ce.healer_id
            LEFT JOIN auralife.record_lifecycles rl
              ON rl.record_type='CHECKPOINT_REVIEW' AND rl.record_id=hc.id
            """ + where;
        List<Map<String,Object>> rows = jdbc.query(sql,(rs,row)->{
            Map<String,Object> item=new LinkedHashMap<>();
            item.put("id",rs.getObject("id",UUID.class));
            item.put("customerId",rs.getObject("customer_id",UUID.class));
            item.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));
            item.put("checkpointType",rs.getString("checkpoint_type"));
            item.put("relatedSessionNumber",rs.getObject("related_session_number",Integer.class));
            item.put("scheduledDate",rs.getObject("scheduled_date",LocalDate.class));
            item.put("actualReviewDate",rs.getObject("actual_review_date",LocalDate.class));
            item.put("customerFeedback",rs.getString("customer_feedback"));
            item.put("healerObservations",rs.getString("healer_observations"));
            item.put("progressSummary",rs.getString("progress_summary"));
            item.put("reviewStatus",rs.getString("review_status"));
            item.put("lifecycleStatus",rs.getString("lifecycle_status"));
            item.put("nextRecommendedAction",rs.getString("next_recommended_action"));
            item.put("customerName",rs.getString("customer_name"));
            item.put("caseRef",rs.getString("case_ref"));
            item.put("healerName",rs.getString("healer_name"));
            return item;
        },args);
        attachLifecycleHistory(rows, "CHECKPOINT_REVIEW");
        return rows;
    }

    private List<Map<String,Object>> maintenanceRows(String where,Object... args) {
        String sql = """
            SELECT mr.id,mr.customer_id,mr.case_episode_id,mr.eligibility_status,
              mr.recommendation_status,mr.reason,mr.created_at,c.full_name AS customer_name,
              ce.case_ref,rl.status AS lifecycle_status
            FROM auralife.maintenance_recommendations mr
            JOIN auralife.customers c ON c.id=mr.customer_id
            JOIN auralife.case_episodes ce ON ce.id=mr.case_episode_id
            LEFT JOIN auralife.record_lifecycles rl
              ON rl.record_type='MAINTENANCE_RECOMMENDATION' AND rl.record_id=mr.id
            """ + where;
        List<Map<String,Object>> rows = jdbc.query(sql,(rs,row)->{
            Map<String,Object> item=new LinkedHashMap<>();
            item.put("id",rs.getObject("id",UUID.class));
            item.put("customerId",rs.getObject("customer_id",UUID.class));
            item.put("caseEpisodeId",rs.getObject("case_episode_id",UUID.class));
            item.put("eligibilityStatus",rs.getString("eligibility_status"));
            item.put("recommendationStatus",rs.getString("recommendation_status"));
            item.put("lifecycleStatus",rs.getString("lifecycle_status"));
            item.put("reason",rs.getString("reason"));
            item.put("createdAt",rs.getObject("created_at",OffsetDateTime.class));
            item.put("customerName",rs.getString("customer_name"));
            item.put("caseRef",rs.getString("case_ref"));
            return item;
        },args);
        attachLifecycleHistory(rows, "MAINTENANCE_RECOMMENDATION");
        return rows;
    }

    private void attachLifecycleHistory(List<Map<String,Object>> rows, String recordType) {
        if (rows.isEmpty()) return;
        String placeholders = String.join(",", java.util.Collections.nCopies(rows.size(), "?"));
        List<Object> queryArgs = new ArrayList<>();
        queryArgs.add(recordType);
        for (Map<String,Object> row : rows) queryArgs.add(row.get("id"));
        Map<UUID,List<Map<String,Object>>> historyByRecord = new LinkedHashMap<>();
        jdbc.query("""
            SELECT h.related_entity_id,h.id,h.old_status,h.new_status,h.reason,h.comments,
              h.created_at,h.action_by,u.email AS actor_email
            FROM auralife.record_lifecycle_history h
            JOIN auralife.users u ON u.id=h.action_by
            WHERE h.record_type=? AND h.related_entity_id IN (""" + placeholders + """
            ) ORDER BY h.created_at,h.id
            """, (rs,row)->{
                UUID recordId = rs.getObject("related_entity_id",UUID.class);
                Map<String,Object> event = new LinkedHashMap<>();
                event.put("id",rs.getObject("id",UUID.class));
                event.put("oldStatus",rs.getString("old_status"));
                event.put("newStatus",rs.getString("new_status"));
                event.put("reason",rs.getString("reason"));
                event.put("comments",rs.getString("comments"));
                event.put("timestamp",rs.getObject("created_at",OffsetDateTime.class));
                event.put("actionBy",rs.getObject("action_by",UUID.class));
                event.put("actor",rs.getString("actor_email"));
                historyByRecord.computeIfAbsent(recordId, ignored -> new ArrayList<>()).add(event);
                return recordId;
            },queryArgs.toArray());
        for (Map<String,Object> row : rows) {
            UUID id = (UUID)row.get("id");
            row.put("lifecycleHistory",historyByRecord.getOrDefault(id,List.of()));
        }
    }

    private void validateRule(CheckpointRuleRequest request) {
        if ("SESSION_MILESTONE".equals(request.triggerCondition())
            && request.sessionMilestone() == null
            && (request.sessionMilestones() == null || request.sessionMilestones().isEmpty())) {
            throw badRequest("SESSION_MILESTONE_REQUIRED","A session milestone is required.");
        }
        if ("PERCENTAGE".equals(request.triggerCondition())
            && request.completionPercentage() == null) {
            throw badRequest("PERCENTAGE_REQUIRED","A completion percentage is required.");
        }
        if ("DAYS_AFTER_COMPLETION".equals(request.triggerCondition())
            && request.dayOffset() == null) {
            throw badRequest("DAY_OFFSET_REQUIRED","A day offset is required.");
        }
    }

    private List<Number> numberList(Object value) {
        if (!(value instanceof List<?> list)) return List.of();
        List<Number> numbers=new ArrayList<>();
        for(Object item:list) if(item instanceof Number number) numbers.add(number);
        return numbers;
    }

    private List<Integer> readJsonList(String value) {
        if(value==null||value.isBlank())return List.of();
        try { return integerList(mapper.readValue(value, new TypeReference<List<Integer>>() {})); }
        catch(JacksonException exception) { throw new IllegalArgumentException("Invalid JSON list.",exception); }
    }

    private Map<String,Object> readJsonMap(String value) {
        if(value==null||value.isBlank())return Map.of();
        try { return mapValue(mapper.readValue(value, new TypeReference<Map<String,Object>>() {})); }
        catch(JacksonException exception) { throw new IllegalArgumentException("Invalid JSON object.",exception); }
    }

    private String json(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch(JacksonException exception) { throw new IllegalArgumentException("Invalid JSON.",exception); }
    }

    private static Map<String,Object> mapValue(Object value) {
        if (!(value instanceof Map<?, ?> source)) return Map.of();
        Map<String,Object> result = new LinkedHashMap<>();
        source.forEach((key,item) -> result.put(String.valueOf(key),item));
        return result;
    }

    private static List<Integer> integerList(Object value) {
        if (!(value instanceof List<?> source)) return List.of();
        List<Integer> result = new ArrayList<>();
        for (Object item : source) if (item instanceof Number number) result.add(number.intValue());
        return result;
    }

    private java.time.LocalDate dateValue(Object value) {
        if (value instanceof java.time.LocalDate date) return date;
        if (value instanceof java.sql.Date date) return date.toLocalDate();
        if (value instanceof OffsetDateTime dateTime) return dateTime.toLocalDate();
        throw new IllegalArgumentException("Maintenance package date has an unsupported database type.");
    }

    private UUID insertReturningUuid(String sql,Object... args) {
        return jdbc.query(sql, rs -> rs.next()
            ? rs.getObject("id",UUID.class) : null, args);
    }

    private ApiException notFound(String code,String message) {
        return new ApiException(HttpStatus.NOT_FOUND,code,message);
    }
    private ApiException badRequest(String code,String message) {
        return new ApiException(HttpStatus.BAD_REQUEST,code,message);
    }
    private ApiException conflict(String code,String message) {
        return new ApiException(HttpStatus.CONFLICT,code,message);
    }
    private ApiException forbidden(String code,String message) {
        return new ApiException(HttpStatus.FORBIDDEN,code,message);
    }
}
