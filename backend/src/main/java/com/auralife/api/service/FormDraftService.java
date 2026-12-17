package com.auralife.api.service;

import com.auralife.api.dto.DraftSaveRequest;
import com.auralife.api.dto.DraftView;
import com.auralife.api.entity.Customer;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.CustomerRepository;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
public class FormDraftService {
    private static final int MAX_PAYLOAD_LENGTH = 32_768;
    private static final Pattern FORM_KEY_PATTERN =
        Pattern.compile("^[a-z0-9][a-z0-9._-]{0,99}$");
    private static final Pattern SENSITIVE_FIELD_PATTERN = Pattern.compile(
        "password|token|secret|credit.?card|debit.?card|card.?number|cvv|cvc|authorization",
        Pattern.CASE_INSENSITIVE
    );
    private static final String FIND_DRAFT_SQL = """
        SELECT form_key, entity_id, payload::text AS payload, version, created_at, updated_at
        FROM auralife.form_drafts
        WHERE owner_user_id = ? AND form_key = ?
          AND entity_id IS NOT DISTINCT FROM ?::uuid
        """;
    private static final String SAVE_DRAFT_SQL = """
        INSERT INTO auralife.form_drafts AS draft (
            owner_user_id, form_key, entity_id, payload, version, created_by, updated_by
        )
        VALUES (?, ?, ?::uuid, ?::jsonb, 1, ?, ?)
        ON CONFLICT (
            owner_user_id,
            form_key,
            (COALESCE(entity_id, '00000000-0000-0000-0000-000000000000'::uuid))
        )
        DO UPDATE SET
            payload = EXCLUDED.payload,
            version = draft.version + 1,
            updated_by = EXCLUDED.updated_by,
            updated_at = now()
        WHERE draft.version = ?
        RETURNING form_key, entity_id, payload::text AS payload, version, created_at, updated_at
        """;

    private final JdbcTemplate jdbc;
    private final CustomerRepository customers;
    private final ObjectMapper objectMapper;

    public FormDraftService(
        JdbcTemplate jdbc,
        CustomerRepository customers,
        ObjectMapper objectMapper
    ) {
        this.jdbc = jdbc;
        this.customers = customers;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public Optional<DraftView> get(
        UUID userId,
        List<String> roles,
        String formKey,
        UUID entityId
    ) {
        validateScope(userId, roles, formKey, entityId);
        List<Map<String, Object>> rows = jdbc.queryForList(
            FIND_DRAFT_SQL, userId, formKey, entityId);
        return rows.stream().findFirst().map(this::toDraftView);
    }

    @Transactional
    public DraftView save(UUID userId, List<String> roles, DraftSaveRequest request) {
        validateScope(userId, roles, request.formKey(), request.entityId());
        if (request.version() < 0 || containsSensitiveField(request.payload())) {
            throw invalidDraft();
        }

        String serializedPayload;
        try {
            serializedPayload = objectMapper.writeValueAsString(request.payload());
        } catch (JacksonException exception) {
            throw invalidDraft();
        }
        if (serializedPayload.length() > MAX_PAYLOAD_LENGTH) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "DRAFT_TOO_LARGE",
                "The draft exceeds the maximum supported size."
            );
        }

        List<Map<String, Object>> rows = jdbc.queryForList(
            SAVE_DRAFT_SQL,
            userId,
            request.formKey(),
            request.entityId(),
            serializedPayload,
            userId,
            userId,
            request.version()
        );
        if (rows.isEmpty()) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "DRAFT_VERSION_CONFLICT",
                "This draft changed in another tab. Reload the latest draft before saving."
            );
        }
        return toDraftView(rows.get(0));
    }

    @Transactional
    public void discard(
        UUID userId,
        List<String> roles,
        String formKey,
        UUID entityId,
        int version
    ) {
        validateScope(userId, roles, formKey, entityId);
        if (version < 1) {
            throw invalidDraft();
        }

        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT version FROM auralife.form_drafts
            WHERE owner_user_id = ? AND form_key = ?
              AND entity_id IS NOT DISTINCT FROM ?::uuid
            FOR UPDATE
            """, userId, formKey, entityId);
        if (rows.isEmpty()) {
            return;
        }
        int currentVersion = ((Number) rows.get(0).get("version")).intValue();
        if (currentVersion != version) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "DRAFT_VERSION_CONFLICT",
                "This draft changed in another tab. Reload the latest draft before discarding."
            );
        }
        jdbc.update("""
            DELETE FROM auralife.form_drafts
            WHERE owner_user_id = ? AND form_key = ?
              AND entity_id IS NOT DISTINCT FROM ?::uuid AND version = ?
            """, userId, formKey, entityId, version);
    }

    private void validateScope(UUID userId, List<String> roles, String formKey, UUID entityId) {
        if (formKey == null || !FORM_KEY_PATTERN.matcher(formKey).matches()) {
            throw invalidDraft();
        }
        if (entityId == null) {
            return;
        }
        if (roles != null && roles.contains("CUSTOMER")) {
            Customer customer = customers.findByUserId(userId).orElseThrow(() ->
                new ApiException(HttpStatus.FORBIDDEN, "DRAFT_SCOPE_FORBIDDEN",
                    "This draft is not available to your account."));
            if (!customer.getId().equals(entityId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "DRAFT_SCOPE_FORBIDDEN",
                    "This draft is not available to your account.");
            }
            return;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "DRAFT_SCOPE_FORBIDDEN",
            "Drafts linked to this record are not available to your account.");
    }

    private boolean containsSensitiveField(Object value) {
        if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() instanceof String key
                    && SENSITIVE_FIELD_PATTERN.matcher(key.toLowerCase(Locale.ROOT)).find()) {
                    return true;
                }
                if (containsSensitiveField(entry.getValue())) {
                    return true;
                }
            }
        } else if (value instanceof Iterable<?> values) {
            for (Object item : values) {
                if (containsSensitiveField(item)) {
                    return true;
                }
            }
        }
        return false;
    }

    private DraftView toDraftView(Map<String, Object> row) {
        try {
            Map<String, Object> payload = objectMapper.readValue(
                (String) row.get("payload"),
                new TypeReference<Map<String, Object>>() { }
            );
            return new DraftView(
                (String) row.get("form_key"),
                (UUID) row.get("entity_id"),
                payload,
                ((Number) row.get("version")).intValue(),
                (java.time.OffsetDateTime) row.get("created_at"),
                (java.time.OffsetDateTime) row.get("updated_at")
            );
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored form draft could not be read.", exception);
        }
    }

    private ApiException invalidDraft() {
        return new ApiException(
            HttpStatus.BAD_REQUEST,
            "INVALID_DRAFT",
            "The draft contains invalid or unsupported data."
        );
    }
}
