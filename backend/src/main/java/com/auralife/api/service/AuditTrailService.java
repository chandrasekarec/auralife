package com.auralife.api.service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditTrailService {
    private static final int MAX_PAGE_SIZE = 100;
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public AuditTrailService(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @Transactional
    public void record(UUID actor, String action, String resourceType, UUID resourceId,
        Map<String, ?> previous, Map<String, ?> next, String reason, String result,
        String requestId, String ip, String userAgent) {
        UUID effectiveActor = authenticatedActor(actor);
        String authenticatedRole = authenticatedRole();
        String correlation=resolveCorrelation(requestId);
        jdbc.update("""
            INSERT INTO auralife.audit_logs(actor_user_id, actor_role, action, resource_type,
                resource_id, previous_value, new_value, change_reason, operation_result,
                action_type, description, request_id, correlation_id, ip_address, user_agent)
            SELECT ?, COALESCE(?, (SELECT r.code FROM auralife.user_roles ur
                       JOIN auralife.roles r ON r.id = ur.role_id WHERE ur.user_id = ?
                       ORDER BY CASE r.code WHEN 'ADMIN' THEN 1
                           WHEN 'LEAD_PRACTITIONER' THEN 2 WHEN 'HEALER' THEN 3
                           WHEN 'CUSTOMER' THEN 4 ELSE 5 END, r.code LIMIT 1)),
                   ?, ?, ?, ?::jsonb, ?::jsonb, ?, ?, ?, ?, ?, ?, ?, ?
            """, effectiveActor, authenticatedRole, effectiveActor, action, resourceType,
            resourceId, json(previous), json(next), cleanReason(reason),
            result == null ? "SUCCESS" : result,
            actionType(action), describe(action), correlation, correlation,
            ip == null || ip.isBlank() ? null : ip, cleanAgent(userAgent));
    }

    private UUID authenticatedActor(UUID requestedActor) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            return requestedActor;
        }
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Authenticated audit actor has an invalid subject.", ex);
        }
    }

    private String authenticatedRole() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt)) return null;
        return authentication.getAuthorities().stream()
            .map(authority -> authority == null ? "" : authority.getAuthority())
            .map(authority -> authority.startsWith("ROLE_")
                ? authority.substring("ROLE_".length()) : authority)
            .filter(role -> role.equals("ADMIN") || role.equals("LEAD_PRACTITIONER")
                || role.equals("HEALER") || role.equals("CUSTOMER"))
            .sorted(java.util.Comparator.comparingInt(role -> switch (role) {
                case "ADMIN" -> 0;
                case "LEAD_PRACTITIONER" -> 1;
                case "HEALER" -> 2;
                default -> 3;
            }))
            .findFirst()
            .orElse(null);
    }

    String cleanReason(String reason) {
        if (reason == null) return null;
        String cleaned = reason.replaceAll("[\\r\\n\\t]", " ").trim()
            .replaceAll("(?i)\\bBearer\\s+\\S+", "Bearer [REDACTED]")
            .replaceAll("\\beyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\b",
                "[REDACTED]")
            .replaceAll("(?i)(password|token|secret|api[_ -]?key)\\s*[:=]\\s*\\S+",
                "$1=[REDACTED]")
            .replaceAll("(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b",
                "[REDACTED]")
            .replaceAll("(?<!\\w)(?:\\+?\\d[\\s().-]*){10,15}(?!\\w)", "[REDACTED]");
        return cleaned.length() > 1000 ? cleaned.substring(0, 1000) : cleaned;
    }

    String actionType(String action) {
        String normalized = action == null ? "" : action.toUpperCase(java.util.Locale.ROOT);
        if (normalized.contains("LOGIN") || normalized.contains("REFRESH")) return "LOGIN";
        if (normalized.contains("LOGOUT")) return "LOGOUT";
        if (normalized.contains("EXPORT") || normalized.contains("DOWNLOADED")
            || normalized.contains("REPORT_GENERATED")) return "EXPORT";
        if (normalized.contains("APPROVED")) return "APPROVE";
        if (normalized.contains("REJECT")) return "REJECT";
        if (normalized.contains("UNASSIGN")) return "UNASSIGN";
        if (normalized.contains("ASSIGN")) return "ASSIGN";
        if (normalized.contains("SUBMIT")) return "SUBMIT";
        if (normalized.contains("UNLOCK")) return "UNLOCK";
        if (normalized.contains("LOCK")) return "LOCK";
        if (normalized.contains("DELETE") || normalized.contains("REMOVED")
            || normalized.contains("ARCHIVED")) return "DELETE";
        if (normalized.contains("CREATE") || normalized.contains("REGISTER")
            || normalized.contains("GENERATED")) return "CREATE";
        if (normalized.contains("STATUS") || normalized.contains("ACTIVAT")
            || normalized.contains("DEACTIVAT") || normalized.contains("CANCEL")
            || normalized.contains("COMPLETED") || normalized.contains("TRANSITION")) {
            return "STATUS_CHANGE";
        }
        if (normalized.contains("UPDATE") || normalized.contains("CHANGED")
            || normalized.contains("CORRECT") || normalized.contains("REOPEN")
            || normalized.contains("RESTOR")) return "UPDATE";
        if (normalized.contains("VIEW") || normalized.contains("ACCESSED")
            || normalized.contains("PREVIEW")) return "VIEW";
        return "UPDATE";
    }

    private String describe(String action) {
        if (action == null || action.isBlank()) return "Audit event";
        String words = action.replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> page(int page, int size, LocalDate from, LocalDate to,
        String module, String action, String role, String result, String search) {
        return page(page, size, from, to, module, action, role, result, search,
            null, null, null, null, null, null, null, null, "createdAt", "DESC", false, null);
    }

    @Transactional(readOnly = true)
    public Map<String,Object> leadOperationalPage(int page,int size,LocalDate from,LocalDate to,
        String module,String action,String result,String search) {
        return page(page, size, from, to, module, action, null, result, search,
            null, null, null, null, null, null, null, null, "createdAt", "DESC", true, null);
    }

    @Transactional(readOnly = true)
    public Map<String,Object> healerOperationalPage(UUID healerUserId, int page, int size,
        LocalDate from, LocalDate to, String module, String action, String result, String search) {
        return page(page, size, from, to, module, action, null, result, search,
            null, null, null, null, null, null, null, null, "createdAt", "DESC", true, healerUserId);
    }

    @Transactional(readOnly = true)
    public Map<String,Object> page(int page, int size, LocalDate from, LocalDate to,
        String module, String action, String role, String result, String search,
        String actionType, String userName, UUID auditId, UUID entityId, UUID customerId,
        UUID caseEpisodeId, UUID sessionId, UUID bookingId) {
        return page(page, size, from, to, module, action, role, result, search, actionType,
            userName, auditId, entityId, customerId, caseEpisodeId, sessionId, bookingId,
            "createdAt", "DESC");
    }

    @Transactional(readOnly = true)
    public Map<String,Object> page(int page, int size, LocalDate from, LocalDate to,
        String module, String action, String role, String result, String search,
        String actionType, String userName, UUID auditId, UUID entityId, UUID customerId,
        UUID caseEpisodeId, UUID sessionId, UUID bookingId, String sortBy, String sortDirection) {
        return page(page, size, from, to, module, action, role, result, search,
            actionType, userName, auditId, entityId, customerId, caseEpisodeId, sessionId,
            bookingId, sortBy, sortDirection, false, null);
    }

    private Map<String,Object> page(int page,int size,LocalDate from,LocalDate to,
        String module,String action,String role,String result,String search,String actionType,
        String userName,UUID auditId,UUID entityId,UUID customerId,UUID caseEpisodeId,
        UUID sessionId,UUID bookingId,String sortBy,String sortDirection,
        boolean operationalOnly,UUID healerUserId) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(MAX_PAGE_SIZE, size));
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        java.util.ArrayList<Object> args = new java.util.ArrayList<>();
        if(operationalOnly) where.append("""
            AND a.resource_type IN ('CASE_EPISODE','CASE','APPOINTMENT','BOOKING','SESSION',
                'THERAPY_SESSION','HEALER_ASSIGNMENT','CASE_ASSIGNMENT','CUSTOMER_DOCUMENT',
                'CASE_DOCUMENT','VOICE_FEEDBACK','SESSION_REPORT','CASE_NOTE')
            AND a.resource_type NOT ILIKE '%PAYMENT%' AND a.resource_type NOT ILIKE '%SECURITY%'
            """);
        if(healerUserId!=null) {
            where.append("""
                AND a.customer_id IN (
                    SELECT ce.customer_id FROM auralife.case_episodes ce
                    JOIN auralife.healers h ON h.id=ce.healer_id WHERE h.user_id=?
                    UNION
                    SELECT ce.customer_id FROM auralife.case_episodes ce
                    JOIN auralife.case_assignment_history cah ON cah.case_episode_id=ce.id
                    JOIN auralife.healers h ON h.id=cah.healer_id WHERE h.user_id=?
                    UNION
                    SELECT ap.customer_id FROM auralife.appointments ap
                    JOIN auralife.healers h ON h.id=ap.healer_id WHERE h.user_id=?
                )
                """);
            args.add(healerUserId); args.add(healerUserId); args.add(healerUserId);
        }
        if (from != null) { where.append(" AND a.created_at >= ? "); args.add(from.atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime()); }
        if (to != null) { where.append(" AND a.created_at < ? "); args.add(to.plusDays(1).atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime()); }
        if (module != null && !module.isBlank()) { where.append(" AND a.resource_type = ? "); args.add(module.trim()); }
        if (action != null && !action.isBlank()) { where.append(" AND a.action = ? "); args.add(action.trim()); }
        if (role != null && !role.isBlank()) { where.append(" AND a.actor_role = ? "); args.add(role.trim()); }
        if (result != null && !result.isBlank()) { where.append(" AND a.operation_result = ? "); args.add(result.trim()); }
        if (actionType != null && !actionType.isBlank()) { where.append(" AND a.action_type = ? "); args.add(actionType.trim()); }
        if (userName != null && !userName.isBlank()) {
            where.append(" AND (h.display_name ILIKE ? OR c.full_name ILIKE ? OR u.email ILIKE ?) ");
            String term = "%" + userName.trim() + "%";
            args.add(term); args.add(term); args.add(term);
        }
        appendIdFilter(where, args, "a.id", auditId);
        appendIdFilter(where, args, "a.resource_id", entityId);
        appendIdFilter(where, args, "a.customer_id", customerId);
        appendIdFilter(where, args, "a.case_episode_id", caseEpisodeId);
        appendIdFilter(where, args, "a.session_id", sessionId);
        appendIdFilter(where, args, "a.booking_id", bookingId);
        if (search != null && !search.isBlank()) {
            where.append("""
                AND (cast(a.id AS text) ILIKE ? OR cast(a.resource_id AS text) ILIKE ?
                    OR cast(a.actor_user_id AS text) ILIKE ? OR u.email ILIKE ?
                    OR h.display_name ILIKE ? OR c.full_name ILIKE ? OR a.action ILIKE ?
                    OR a.description ILIKE ?)
                """);
            String term = "%" + search.trim() + "%";
            for (int i = 0; i < 8; i++) args.add(term);
        }
        String joins = """
            FROM auralife.audit_logs a
            LEFT JOIN auralife.users u ON u.id=a.actor_user_id
            LEFT JOIN auralife.customers c ON c.user_id=u.id
            LEFT JOIN auralife.healers h ON h.user_id=u.id
            """;
        Long total = jdbc.queryForObject("SELECT count(*) " + joins + where,
            Long.class, args.toArray());
        args.add(safeSize); args.add((long) safePage * safeSize);
        String orderColumn = switch (sortBy == null ? "" : sortBy) {
            case "actionType" -> "a.action_type";
            case "action" -> "a.action";
            case "module" -> "a.resource_type";
            case "actor" -> "COALESCE(h.display_name,c.full_name,u.email)";
            case "result" -> "a.operation_result";
            default -> "a.created_at";
        };
        String direction = "ASC".equalsIgnoreCase(sortDirection) ? "ASC" : "DESC";
        List<Map<String, Object>> content = jdbc.query("""
            SELECT a.id, a.actor_user_id, u.email AS actor_email,
                   COALESCE(h.display_name,c.full_name,u.email) AS actor_name,
                   a.actor_role, a.action, a.action_type, a.description,
                   a.resource_type, a.resource_id, a.customer_id, a.case_episode_id,
                   a.session_id, a.booking_id, a.previous_value, a.new_value,
                   a.change_reason, a.operation_result, a.request_id, a.correlation_id,
                   a.ip_address, a.user_agent, a.created_at
            """ + joins + where + " ORDER BY " + orderColumn + " " + direction
                + ", a.created_at DESC, a.id DESC LIMIT ? OFFSET ?",
            (rs, row) -> {
                Map<String, Object> item = new java.util.LinkedHashMap<>();
                item.put("id", rs.getObject("id", UUID.class));
                item.put("actorUserId", rs.getObject("actor_user_id", UUID.class));
                item.put("actorEmail", rs.getString("actor_email"));
                item.put("actorName", rs.getString("actor_name"));
                item.put("actorRole", rs.getString("actor_role"));
                item.put("action", rs.getString("action"));
                item.put("actionType", rs.getString("action_type"));
                item.put("description", rs.getString("description"));
                item.put("module", rs.getString("resource_type"));
                item.put("recordId", rs.getObject("resource_id", UUID.class));
                item.put("customerId", rs.getObject("customer_id", UUID.class));
                item.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                item.put("sessionId", rs.getObject("session_id", UUID.class));
                item.put("bookingId", rs.getObject("booking_id", UUID.class));
                item.put("previousValue", rs.getString("previous_value"));
                item.put("newValue", rs.getString("new_value"));
                item.put("reason", rs.getString("change_reason"));
                item.put("result", rs.getString("operation_result"));
                item.put("requestId", rs.getString("request_id"));
                item.put("correlationId", rs.getString("correlation_id"));
                item.put("ipAddress", rs.getString("ip_address"));
                item.put("userAgent", rs.getString("user_agent"));
                item.put("createdAt", rs.getObject("created_at", java.time.OffsetDateTime.class));
                return item;
            }, args.toArray());
        return Map.of("content", content, "page", safePage, "size", safeSize,
            "totalElements", total == null ? 0L : total,
            "totalPages", total == null ? 0 : (int) Math.ceil((double) total / safeSize));
    }

    private void appendIdFilter(StringBuilder where, List<Object> args, String column, UUID value) {
        if (value != null) {
            where.append(" AND ").append(column).append(" = ? ");
            args.add(value);
        }
    }

    @Transactional(readOnly = true)
    public Map<String,Object> summary() {
        LocalDate today=LocalDate.now(com.auralife.api.time.IndiaTime.ZONE);
        java.time.OffsetDateTime start=today.atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime();
        java.time.OffsetDateTime end=today.plusDays(1).atStartOfDay(com.auralife.api.time.IndiaTime.ZONE).toOffsetDateTime();
        Map<String,Object> totals=jdbc.queryForMap("""
            SELECT count(*) AS total_events,
              count(*) FILTER(WHERE created_at>=? AND created_at<?) AS today_events,
              count(*) FILTER(WHERE operation_result='FAILURE') AS failed_events,
              count(*) FILTER(WHERE resource_type='SECURITY'
                  OR resource_type='AUTHENTICATION' OR action ILIKE '%FAILED%') AS security_events
            FROM auralife.audit_logs
            """,start,end);
        totals.put("modules",jdbc.query("SELECT resource_type,count(*) AS events FROM auralife.audit_logs GROUP BY resource_type ORDER BY events DESC,resource_type",
            (rs,row)->Map.<String,Object>of("module",rs.getString("resource_type"),"events",rs.getLong("events"))));
        totals.put("users",jdbc.query("""
            SELECT a.actor_user_id,u.email,count(*) AS events FROM auralife.audit_logs a
            LEFT JOIN auralife.users u ON u.id=a.actor_user_id GROUP BY a.actor_user_id,u.email
            ORDER BY events DESC LIMIT 12
            """,(rs,row)->{Map<String,Object> item=new java.util.LinkedHashMap<>();item.put("userId",rs.getObject("actor_user_id"));item.put("email",rs.getString("email"));item.put("events",rs.getLong("events"));return item;}));
        totals.put("operations",jdbc.queryForMap("""
            SELECT count(*) FILTER(WHERE action_type='CREATE') AS creates,
              count(*) FILTER(WHERE action_type='UPDATE') AS updates,
              count(*) FILTER(WHERE action_type='DELETE') AS deletes,
              count(*) FILTER(WHERE action ILIKE '%LOGIN%') AS logins,
              count(*) FILTER(WHERE action ILIKE '%LOGOUT%') AS logouts,
              count(*) FILTER(WHERE operation_result='FAILURE') AS failed_actions
            FROM auralife.audit_logs
            """));
        totals.put("recentActivities",jdbc.query("""
            SELECT a.id,a.actor_user_id,COALESCE(h.display_name,c.full_name,u.email) AS actor_name,
                a.actor_role,a.action,a.action_type,a.description,a.resource_type,a.resource_id,
                a.operation_result,a.created_at
            FROM auralife.audit_logs a
            LEFT JOIN auralife.users u ON u.id=a.actor_user_id
            LEFT JOIN auralife.customers c ON c.user_id=u.id
            LEFT JOIN auralife.healers h ON h.user_id=u.id
            ORDER BY a.created_at DESC,a.id DESC LIMIT 12
            """,(rs,row)->{Map<String,Object> item=new java.util.LinkedHashMap<>();item.put("auditId",rs.getObject("id"));item.put("actorUserId",rs.getObject("actor_user_id"));
                item.put("actorName",rs.getString("actor_name"));item.put("actorRole",rs.getString("actor_role"));item.put("action",rs.getString("action"));
                item.put("actionType",rs.getString("action_type"));item.put("description",rs.getString("description"));item.put("module",rs.getString("resource_type"));
                item.put("entityId",rs.getObject("resource_id"));item.put("result",rs.getString("operation_result"));item.put("createdAt",rs.getObject("created_at",java.time.OffsetDateTime.class));return item;}));
        return totals;
    }

    String json(Map<String, ?> value) {
        if (value == null) return "null";
        try { return mapper.writeValueAsString(redactValue(value, null)); }
        catch (JacksonException ex) { throw new IllegalArgumentException("Audit values are not serializable.", ex); }
    }

    private Object redactValue(Object value, String fieldName) {
        if (value == null) return null;
        String normalized = fieldName == null ? "" : fieldName.toLowerCase(java.util.Locale.ROOT);
        if (normalized.matches(".*(password|token|secret|authorization|transcript|transcription|clinical.?note|notes|content|signature|birth.?date|date.?of.?birth|address|postal.?code|credential|api.?key|account.?number|card.?number|ssn|full.?name|first.?name|last.?name|customer.?name|healer.?name).*")) {
            return "[REDACTED]";
        }
        if (value instanceof Map<?, ?> nested) {
            Map<String, Object> safe = new java.util.LinkedHashMap<>();
            nested.forEach((key, nestedValue) ->
                safe.put(String.valueOf(key), redactValue(nestedValue, String.valueOf(key))));
            return safe;
        }
        if (value instanceof Iterable<?> values) {
            java.util.ArrayList<Object> safe = new java.util.ArrayList<>();
            values.forEach(item -> safe.add(redactValue(item, fieldName)));
            return safe;
        }
        if (value.getClass().isArray()) {
            java.util.ArrayList<Object> safe = new java.util.ArrayList<>();
            int length = java.lang.reflect.Array.getLength(value);
            for (int i = 0; i < length; i++) {
                safe.add(redactValue(java.lang.reflect.Array.get(value, i), fieldName));
            }
            return safe;
        }
        if (normalized.contains("phone") || normalized.contains("mobile")) return maskPhone(value);
        if (normalized.contains("email")) return maskEmail(value);
        return value;
    }

    private Object maskPhone(Object value) {
        if(value==null)return null;String text=value.toString();return text.length()<=4?"••••":"••••"+text.substring(text.length()-4);
    }
    private Object maskEmail(Object value) {
        if(value==null)return null;String text=value.toString();int at=text.indexOf('@');
        if(at<1)return "[REDACTED]";return text.substring(0,1)+"***"+text.substring(at);
    }

    private String cleanAgent(String value) {
        if (value == null) return null;
        String cleaned = value.replaceAll("[\\r\\n\\t]", " ").trim();
        return cleaned.length() > 512 ? cleaned.substring(0, 512) : cleaned;
    }

    private String cleanCorrelation(String value) {
        if(value==null)return null;
        String cleaned=value.replaceAll("[^a-zA-Z0-9._:-]","");
        if (cleaned.isBlank()) return null;
        return cleaned.length()>80?cleaned.substring(0,80):cleaned;
    }

    private String resolveCorrelation(String supplied) {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            Object requestId = attributes.getRequest().getAttribute("auditRequestId");
            if (requestId instanceof String value && !value.isBlank()) return value;
        }
        String cleaned = cleanCorrelation(supplied);
        if (cleaned != null) return cleaned;
        return UUID.randomUUID().toString();
    }
}
