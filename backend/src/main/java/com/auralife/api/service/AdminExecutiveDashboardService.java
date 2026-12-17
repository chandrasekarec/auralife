package com.auralife.api.service;

import com.auralife.api.exception.ApiException;
import com.auralife.api.time.IndiaTime;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminExecutiveDashboardService {
    private final JdbcTemplate jdbc;
    public AdminExecutiveDashboardService(JdbcTemplate jdbc) { this.jdbc=jdbc; }

    @Transactional(readOnly=true)
    public Map<String,Object> dashboard(LocalDate from,LocalDate to) {
        LocalDate end=to==null?LocalDate.now(IndiaTime.ZONE):to;
        LocalDate start=from==null?end.minusDays(29):from;
        if(end.isBefore(start)) throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_DATE_RANGE","End date must be on or after start date.");
        long days=java.time.temporal.ChronoUnit.DAYS.between(start,end)+1;
        LocalDate previousEnd=start.minusDays(1), previousStart=previousEnd.minusDays(days-1);
        Map<String,Object> current=period(start,end);
        Map<String,Object> previous=period(previousStart,previousEnd);
        Map<String,Object> changes=new LinkedHashMap<>();
        for(String key:List.of("newCustomers","activeCustomers","newCases","completedCases","bookings","completedSessions","revenueCollected","refunds","netRevenue","feedbackCount","trialAttendees")) {
            BigDecimal now=decimal(current.get(key)),before=decimal(previous.get(key));
            changes.put(key,before.signum()==0?null:now.subtract(before).multiply(BigDecimal.valueOf(100)).divide(before.abs(),1,java.math.RoundingMode.HALF_UP));
        }
        current.put("previousPeriod",previous);
        current.put("changePercent",changes);
        current.put("range",Map.of("from",start,"to",end,"previousFrom",previousStart,"previousTo",previousEnd));
        current.put("refreshedAt",OffsetDateTime.now(IndiaTime.ZONE));
        current.put("healerWorkload",workload(start,end));
        current.put("todaySnapshot",todaySnapshot());
        current.put("bookingAnalytics",bookingAnalytics(start,end));
        current.put("sessionAnalytics",sessionAnalytics(start,end));
        current.put("caseAnalytics",caseAnalytics(start,end));
        current.put("approvalAnalytics",approvalAnalytics(start,end));
        current.put("communicationAnalytics",communicationAnalytics(start,end));
        current.put("packageAnalytics",packageAnalytics(start,end));
        current.put("trends",trends(start,end));
        current.put("alerts",alerts());
        current.put("customers",scalar("SELECT count(*) FROM auralife.customers"));
        current.put("upcomingSessions",scalar("SELECT count(*) FROM auralife.appointments WHERE status IN ('CONFIRMED','RESCHEDULED') AND scheduled_start_at >= now()"));
        current.put("activeCases",scalar("SELECT count(*) FROM auralife.case_episodes WHERE status='ACTIVE'"));
        current.put("totalCases",scalar("SELECT count(*) FROM auralife.case_episodes"));
        current.put("completedCasesLifetime",scalar("SELECT count(DISTINCT case_episode_id) FROM auralife.case_status_history WHERE to_status='COMPLETED'"));
        current.put("completedCases",scalar("SELECT count(DISTINCT case_episode_id) FROM auralife.case_status_history WHERE to_status='COMPLETED' AND changed_at >= ? AND changed_at < ?",(Object[]) bounds(start,end)));
        current.put("outstandingPayments",money("""
            SELECT COALESCE((SELECT sum(GREATEST(i.total_amount-COALESCE(p.paid,0)+COALESCE(r.refunded,0),0))
                FROM auralife.invoices i
                LEFT JOIN LATERAL (SELECT sum(amount) AS paid FROM auralife.payments WHERE invoice_id=i.id AND status='PAID') p ON true
                LEFT JOIN LATERAL (SELECT sum(amount) AS refunded FROM auralife.refund_requests WHERE invoice_id=i.id AND status='COMPLETED') r ON true
                WHERE i.status<>'CANCELLED'),0)
            """));
        current.put("pendingInvoices",scalar("SELECT count(*) FROM auralife.invoices WHERE status IN ('UNPAID','PARTIALLY_PAID','OVERDUE')"));
        current.put("pendingApprovals",scalar("""
            SELECT (SELECT count(*) FROM auralife.appointments WHERE status='PENDING')
              + (SELECT count(*) FROM auralife.case_episodes WHERE status='PENDING_REVIEW')
              + (SELECT count(*) FROM auralife.approval_submissions
                 WHERE status IN ('SUBMITTED_FOR_REVIEW','UNDER_REVIEW','CHANGES_REQUESTED','RESUBMITTED'))
            """));
        current.put("missedSessions",scalar("SELECT count(*) FROM auralife.therapy_sessions WHERE status='MISSED' AND actual_end_at >= ? AND actual_end_at < ?",(Object[]) bounds(start,end)));
        current.put("activePackages",scalar("SELECT count(*) FROM auralife.healing_plans WHERE status='ACTIVE'"));
        current.put("maintenancePackages",scalar("SELECT count(*) FROM auralife.maintenance_packages WHERE status='ACTIVE'"));
        current.put("notificationsSent",scalar("SELECT count(*) FROM auralife.notification_deliveries WHERE status='SENT' AND sent_at >= ? AND sent_at < ?",(Object[]) bounds(start,end)));
        current.put("notificationsFailed",scalar("SELECT count(*) FROM auralife.notification_deliveries WHERE status='FAILED' AND created_at >= ? AND created_at < ?",(Object[]) bounds(start,end)));
        return current;
    }

    private Map<String,Object> period(LocalDate from,LocalDate to) {
        OffsetDateTime[] b=bounds(from,to);
        Map<String,Object> m=new LinkedHashMap<>();
        m.put("newCustomers",scalar("SELECT count(*) FROM auralife.customers WHERE created_at >= ? AND created_at < ?",b[0],b[1]));
        m.put("activeCustomers",scalar("SELECT count(DISTINCT a.customer_id) FROM auralife.appointments a JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id WHERE ts.status='COMPLETED' AND ts.actual_end_at >= ? AND ts.actual_end_at < ?",b[0],b[1]));
        m.put("newCases",scalar("SELECT count(*) FROM auralife.case_episodes WHERE created_at >= ? AND created_at < ?",b[0],b[1]));
        m.put("completedCases",scalar("SELECT count(DISTINCT case_episode_id) FROM auralife.case_status_history WHERE to_status='COMPLETED' AND changed_at >= ? AND changed_at < ?",b[0],b[1]));
        m.put("bookings",scalar("SELECT count(*) FROM auralife.appointments WHERE created_at >= ? AND created_at < ?",b[0],b[1]));
        m.put("completedSessions",scalar("SELECT count(*) FROM auralife.therapy_sessions WHERE status='COMPLETED' AND actual_end_at >= ? AND actual_end_at < ?",b[0],b[1]));
        m.put("totalBookings",scalar("SELECT count(*) FROM auralife.appointments WHERE created_at >= ? AND created_at < ?",b[0],b[1]));
        m.put("revenueCollected",money("SELECT COALESCE(sum(amount),0) FROM auralife.payments WHERE status='PAID' AND paid_at >= ? AND paid_at < ?",b[0],b[1]));
        m.put("invoicedAmount",money("SELECT COALESCE(sum(total_amount),0) FROM auralife.invoices WHERE invoice_date >= ? AND invoice_date < ?",
            from,to.plusDays(1)));
        m.put("refunds",money("SELECT COALESCE(sum(amount),0) FROM auralife.refund_requests WHERE status='COMPLETED' AND completed_at >= ? AND completed_at < ?",b[0],b[1]));
        m.put("netRevenue",decimal(m.get("revenueCollected")).subtract(decimal(m.get("refunds"))));
        m.put("feedbackCount",scalar("SELECT count(*) FROM auralife.voice_feedback WHERE submitted_at >= ? AND submitted_at < ?",b[0],b[1]));
        m.put("averageRelief",money("SELECT COALESCE(avg(discomfort_average),0) FROM auralife.voice_feedback WHERE submitted_at >= ? AND submitted_at < ?",b[0],b[1]));
        m.put("trialAttendees",scalar("SELECT count(*) FROM auralife.appointments WHERE booking_type='THURSDAY_CAMP' AND status='COMPLETED' AND created_at >= ? AND created_at < ?",b[0],b[1]));
        return m;
    }


    private List<Map<String,Object>> workload(LocalDate from,LocalDate to) {
        OffsetDateTime[] b=bounds(from,to);
        return jdbc.query("""
            SELECT h.id,h.display_name,
              count(ts.id) FILTER(WHERE ts.status='COMPLETED' AND ts.actual_end_at>=? AND ts.actual_end_at<?) AS completed,
              count(ts.id) FILTER(WHERE ts.status='COMPLETED') AS lifetime,
              count(a.id) FILTER(WHERE a.status IN ('CONFIRMED','RESCHEDULED') AND a.scheduled_start_at>=now()) AS upcoming
            FROM auralife.healers h LEFT JOIN auralife.appointments a ON a.healer_id=h.id
              LEFT JOIN auralife.therapy_sessions ts ON ts.appointment_id=a.id
            WHERE h.active=true GROUP BY h.id,h.display_name ORDER BY h.display_name
            """,(rs,row)->{
                Map<String,Object> healer=new LinkedHashMap<>();
                healer.put("healerId",rs.getObject("id"));
                healer.put("name",rs.getString("display_name"));
                healer.put("completedSessions",rs.getLong("completed"));
                healer.put("lifetimeSessions",rs.getLong("lifetime"));
                healer.put("upcomingSessions",rs.getLong("upcoming"));
                return healer;
            },b[0],b[1]);
    }

    private Map<String,Object> todaySnapshot() {
        LocalDate today=LocalDate.now(IndiaTime.ZONE);
        OffsetDateTime[] b=bounds(today,today);
        Map<String,Object> snapshot=new LinkedHashMap<>();
        snapshot.put("date",today);
        snapshot.put("timezone","Asia/Kolkata");
        snapshot.put("bookings",scalar("SELECT count(*) FROM auralife.appointments WHERE created_at >= ? AND created_at < ?",b[0],b[1]));
        snapshot.put("confirmedSessions",scalar("""
            SELECT count(*) FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            WHERE ts.status='SCHEDULED' AND a.scheduled_start_at >= ? AND a.scheduled_start_at < ?
            """,b[0],b[1]));
        snapshot.put("completedSessions",scalar("SELECT count(*) FROM auralife.therapy_sessions WHERE status='COMPLETED' AND actual_end_at >= ? AND actual_end_at < ?",b[0],b[1]));
        snapshot.put("remainingSessions",scalar("""
            SELECT count(*) FROM auralife.therapy_sessions ts
            JOIN auralife.appointments a ON a.id=ts.appointment_id
            WHERE ts.status IN ('SCHEDULED','IN_PROGRESS') AND a.scheduled_start_at >= ?
            """,b[1]));
        snapshot.put("pendingBookings",scalar("SELECT count(*) FROM auralife.appointments WHERE status='PENDING'"));
        snapshot.put("activeHealers",scalar("SELECT count(*) FROM auralife.healers WHERE active=true"));
        snapshot.put("pendingReviews",scalar("SELECT count(*) FROM auralife.approval_submissions WHERE status IN ('SUBMITTED_FOR_REVIEW','UNDER_REVIEW','CHANGES_REQUESTED','RESUBMITTED')"));
        snapshot.put("urgentAlerts",alerts().size());
        return snapshot;
    }

    private Map<String,Object> bookingAnalytics(LocalDate from,LocalDate to) {
        OffsetDateTime[] b=bounds(from,to);
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("total",scalar("SELECT count(*) FROM auralife.appointments WHERE created_at >= ? AND created_at < ?",b[0],b[1]));
        result.put("confirmed",scalar("SELECT count(*) FROM auralife.appointments WHERE status='CONFIRMED' AND created_at >= ? AND created_at < ?",b[0],b[1]));
        result.put("pending",scalar("SELECT count(*) FROM auralife.appointments WHERE status='PENDING' AND created_at >= ? AND created_at < ?",b[0],b[1]));
        result.put("rescheduled",scalar("SELECT count(*) FROM auralife.appointments WHERE status='RESCHEDULED' AND created_at >= ? AND created_at < ?",b[0],b[1]));
        result.put("cancelled",scalar("SELECT count(*) FROM auralife.appointments WHERE status='CANCELLED' AND created_at >= ? AND created_at < ?",b[0],b[1]));
        result.put("upcoming",scalar("SELECT count(*) FROM auralife.appointments WHERE status IN ('CONFIRMED','RESCHEDULED') AND scheduled_start_at >= now()"));
        return result;
    }

    private Map<String,Object> sessionAnalytics(LocalDate from,LocalDate to) {
        OffsetDateTime[] b=bounds(from,to);
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("scheduled",scalar("SELECT count(*) FROM auralife.therapy_sessions WHERE status='SCHEDULED' AND created_at >= ? AND created_at < ?",b[0],b[1]));
        result.put("inProgress",scalar("SELECT count(*) FROM auralife.therapy_sessions WHERE status='IN_PROGRESS'"));
        result.put("completed",scalar("SELECT count(*) FROM auralife.therapy_sessions WHERE status='COMPLETED' AND actual_end_at >= ? AND actual_end_at < ?",b[0],b[1]));
        result.put("cancelled",scalar("SELECT count(*) FROM auralife.therapy_sessions WHERE status='CANCELLED' AND updated_at >= ? AND updated_at < ?",b[0],b[1]));
        result.put("missed",scalar("SELECT count(*) FROM auralife.therapy_sessions WHERE status='MISSED' AND updated_at >= ? AND updated_at < ?",b[0],b[1]));
        long completed=(long)result.get("completed");
        long scheduled=scalar("SELECT count(*) FROM auralife.therapy_sessions WHERE created_at >= ? AND created_at < ?",b[0],b[1]);
        result.put("completionRate",scheduled==0?null:BigDecimal.valueOf(completed*100L).divide(BigDecimal.valueOf(scheduled),1,java.math.RoundingMode.HALF_UP));
        return result;
    }

    private Map<String,Object> caseAnalytics(LocalDate from,LocalDate to) {
        OffsetDateTime[] b=bounds(from,to);
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("total",scalar("SELECT count(*) FROM auralife.case_episodes"));
        result.put("newCases",scalar("SELECT count(*) FROM auralife.case_episodes WHERE created_at >= ? AND created_at < ?",b[0],b[1]));
        result.put("active",scalar("SELECT count(*) FROM auralife.case_episodes WHERE status='ACTIVE'"));
        result.put("pendingReview",scalar("SELECT count(*) FROM auralife.case_episodes WHERE status='PENDING_REVIEW'"));
        result.put("onHold",scalar("SELECT count(*) FROM auralife.case_episodes WHERE status='ON_HOLD'"));
        result.put("completed",scalar("SELECT count(DISTINCT case_episode_id) FROM auralife.case_status_history WHERE to_status='COMPLETED'"));
        result.put("reopened",scalar("SELECT count(*) FROM auralife.case_status_history WHERE to_status='ACTIVE'"));
        result.put("highPriority",scalar("SELECT count(*) FROM auralife.case_episodes WHERE priority='HIGH'"));
        result.put("urgentPriority",scalar("SELECT count(*) FROM auralife.case_episodes WHERE priority='URGENT'"));
        return result;
    }

    private Map<String,Object> approvalAnalytics(LocalDate from,LocalDate to) {
        OffsetDateTime[] b=bounds(from,to);
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("pending",scalar("SELECT count(*) FROM auralife.approval_submissions WHERE status IN ('SUBMITTED_FOR_REVIEW','UNDER_REVIEW','CHANGES_REQUESTED','RESUBMITTED')"));
        result.put("submitted",scalar("SELECT count(*) FROM auralife.approval_submissions WHERE status='SUBMITTED_FOR_REVIEW'"));
        result.put("underReview",scalar("SELECT count(*) FROM auralife.approval_submissions WHERE status='UNDER_REVIEW'"));
        result.put("overdue",scalar("SELECT count(*) FROM auralife.approval_submissions WHERE status IN ('SUBMITTED_FOR_REVIEW','UNDER_REVIEW','CHANGES_REQUESTED','RESUBMITTED') AND due_at < now()"));
        result.put("changesRequested",scalar("SELECT count(*) FROM auralife.approval_submissions WHERE status='CHANGES_REQUESTED'"));
        result.put("approved",scalar("SELECT count(*) FROM auralife.approval_submissions WHERE status='APPROVED' AND approved_at >= ? AND approved_at < ?",b[0],b[1]));
        result.put("rejected",scalar("SELECT count(*) FROM auralife.approval_submissions WHERE status='REJECTED' AND rejected_at >= ? AND rejected_at < ?",b[0],b[1]));
        result.put("averageTurnaroundHours",scalarDecimal("""
            SELECT COALESCE(avg(EXTRACT(EPOCH FROM (approved_at-submitted_at))/3600),0)
            FROM auralife.approval_submissions
            WHERE status='APPROVED' AND approved_at >= ? AND approved_at < ?
            """,b[0],b[1]));
        return result;
    }

    private Map<String,Object> communicationAnalytics(LocalDate from,LocalDate to) {
        OffsetDateTime[] b=bounds(from,to);
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("scheduled",scalar("SELECT count(*) FROM auralife.notification_deliveries WHERE status='QUEUED' AND next_attempt_at >= ? AND next_attempt_at < ?",b[0],b[1]));
        result.put("sent",scalar("SELECT count(*) FROM auralife.notification_deliveries WHERE status='SENT' AND sent_at >= ? AND sent_at < ?",b[0],b[1]));
        result.put("failed",scalar("SELECT count(*) FROM auralife.notification_deliveries WHERE status='FAILED' AND created_at >= ? AND created_at < ?",b[0],b[1]));
        result.put("whatsappSent",scalar("SELECT count(*) FROM auralife.notification_deliveries WHERE channel='WHATSAPP' AND status='SENT' AND sent_at >= ? AND sent_at < ?",b[0],b[1]));
        result.put("smsSent",scalar("SELECT count(*) FROM auralife.notification_deliveries WHERE channel='SMS' AND status='SENT' AND sent_at >= ? AND sent_at < ?",b[0],b[1]));
        result.put("feedbackResponses",scalar("SELECT count(*) FROM auralife.voice_feedback WHERE submitted_at >= ? AND submitted_at < ?",b[0],b[1]));
        long delivered=(long)result.get("sent"), failed=(long)result.get("failed");
        long denominator=delivered+failed;
        result.put("deliveryRate",denominator==0?null:BigDecimal.valueOf(delivered*100L).divide(BigDecimal.valueOf(denominator),1,java.math.RoundingMode.HALF_UP));
        return result;
    }

    private Map<String,Object> packageAnalytics(LocalDate from,LocalDate to) {
        OffsetDateTime[] b=bounds(from,to);
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("activeHealingPackages",scalar("SELECT count(*) FROM auralife.healing_plans WHERE status='ACTIVE'"));
        result.put("activeMaintenancePackages",scalar("SELECT count(*) FROM auralife.maintenance_packages WHERE status='ACTIVE'"));
        result.put("nearingExpiry",scalar("SELECT count(*) FROM auralife.maintenance_packages WHERE status='ACTIVE' AND expiry_date >= current_date AND expiry_date <= current_date+30"));
        result.put("expired",scalar("SELECT count(*) FROM auralife.maintenance_packages WHERE status='EXPIRED' OR (status='ACTIVE' AND expiry_date < current_date)"));
        result.put("lowBalance",scalar("SELECT count(*) FROM auralife.maintenance_packages WHERE status='ACTIVE' AND (entitlement_sessions-used_sessions)<=2"));
        result.put("newPackages",scalar("SELECT count(*) FROM auralife.maintenance_packages WHERE created_at >= ? AND created_at < ?",b[0],b[1]));
        return result;
    }

    private List<Map<String,Object>> trends(LocalDate from,LocalDate to) {
        List<Map<String,Object>> result=new java.util.ArrayList<>();
        for(LocalDate day=from;!day.isAfter(to);day=day.plusDays(1)) {
            OffsetDateTime[] b=bounds(day,day);
            Map<String,Object> point=new LinkedHashMap<>();
            point.put("date",day);
            point.put("customers",scalar("SELECT count(*) FROM auralife.customers WHERE created_at >= ? AND created_at < ?",b[0],b[1]));
            point.put("bookings",scalar("SELECT count(*) FROM auralife.appointments WHERE created_at >= ? AND created_at < ?",b[0],b[1]));
            point.put("completedSessions",scalar("SELECT count(*) FROM auralife.therapy_sessions WHERE status='COMPLETED' AND actual_end_at >= ? AND actual_end_at < ?",b[0],b[1]));
            point.put("collected",money("SELECT COALESCE(sum(amount),0) FROM auralife.payments WHERE status='PAID' AND paid_at >= ? AND paid_at < ?",b[0],b[1]));
            result.add(point);
        }
        return result;
    }

    private List<Map<String,Object>> alerts() {
        LocalDate today=LocalDate.now(IndiaTime.ZONE);
        OffsetDateTime[] todayBounds=bounds(today,today);
        List<Map<String,Object>> result=new java.util.ArrayList<>();
        addAlert(result,"PENDING_CASE_APPROVALS","HIGH","Pending case reviews",
            scalar("SELECT count(*) FROM auralife.case_episodes WHERE status='PENDING_REVIEW'"),
            "Review pending healing cases","Approvals");
        addAlert(result,"OVERDUE_REVIEW_TASKS","HIGH","Overdue reviewer tasks",
            scalar("SELECT count(*) FROM auralife.approval_submissions WHERE status IN ('SUBMITTED_FOR_REVIEW','UNDER_REVIEW','CHANGES_REQUESTED','RESUBMITTED') AND due_at < now()"),
            "Open and resolve overdue reviews","Approvals");
        addAlert(result,"UNASSIGNED_ACTIVE_CASES","HIGH","Unassigned active cases",
            scalar("SELECT count(*) FROM auralife.case_episodes WHERE status='ACTIVE' AND healer_id IS NULL"),
            "Assign a healer to active cases","Healer Assignments");
        addAlert(result,"BOOKINGS_AWAITING_CONFIRMATION","MEDIUM","Bookings awaiting confirmation",
            scalar("SELECT count(*) FROM auralife.appointments WHERE status='PENDING'"),
            "Confirm or reschedule pending bookings","Bookings");
        addAlert(result,"TODAY_REMAINING_SESSIONS","MEDIUM","Sessions remaining today",
            scalar("SELECT count(*) FROM auralife.therapy_sessions ts JOIN auralife.appointments a ON a.id=ts.appointment_id WHERE ts.status IN ('SCHEDULED','IN_PROGRESS') AND a.scheduled_start_at >= ? AND a.scheduled_start_at < ?",todayBounds[0],todayBounds[1]),
            "Review today's schedule","Calendar");
        addAlert(result,"PACKAGES_NEARING_EXPIRY","MEDIUM","Maintenance packages nearing expiry",
            scalar("SELECT count(*) FROM auralife.maintenance_packages WHERE status='ACTIVE' AND expiry_date >= current_date AND expiry_date <= current_date+30"),
            "Review renewals and low-balance packages","Maintenance packages");
        addAlert(result,"OVERDUE_PAYMENTS","HIGH","Overdue outstanding invoices",
            scalar("SELECT count(*) FROM auralife.invoices WHERE status<>'CANCELLED' AND due_date IS NOT NULL AND due_date < current_date"),
            "Follow up with outstanding customers","Billing & payment ledger");
        addAlert(result,"FAILED_COMMUNICATIONS","MEDIUM","Failed WhatsApp/SMS deliveries",
            scalar("SELECT count(*) FROM auralife.notification_deliveries WHERE status='FAILED' AND channel IN ('WHATSAPP','SMS')"),
            "Retry or inspect failed communications","Notifications");
        return result;
    }

    private void addAlert(List<Map<String,Object>> alerts,String type,String priority,String title,long count,String action,String target) {
        if(count<=0) return;
        Map<String,Object> alert=new LinkedHashMap<>();
        alert.put("type",type);
        alert.put("priority",priority);
        alert.put("title",title);
        alert.put("count",count);
        alert.put("recommendedAction",action);
        alert.put("target",target);
        alerts.add(alert);
    }

    private BigDecimal scalarDecimal(String sql,Object...args) {
        BigDecimal value=jdbc.queryForObject(sql,BigDecimal.class,args);
        return value==null?BigDecimal.ZERO:value.setScale(1,java.math.RoundingMode.HALF_UP);
    }
    private OffsetDateTime[] bounds(LocalDate from,LocalDate to){return new OffsetDateTime[]{from.atStartOfDay(IndiaTime.ZONE).toOffsetDateTime(),to.plusDays(1).atStartOfDay(IndiaTime.ZONE).toOffsetDateTime()};}
    private long scalar(String sql,Object... args){Long value=jdbc.queryForObject(sql,Long.class,args);return value==null?0:value;}
    private BigDecimal money(String sql,Object...args){BigDecimal value=jdbc.queryForObject(sql,BigDecimal.class,args);return value==null?BigDecimal.ZERO:value;}
    private BigDecimal decimal(Object v){
        if(v==null) return BigDecimal.ZERO;
        return v instanceof BigDecimal b?b:new BigDecimal(v.toString());
    }
}
