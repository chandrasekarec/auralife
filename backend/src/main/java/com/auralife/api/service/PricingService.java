package com.auralife.api.service;

import com.auralife.api.dto.PricingAuthorizationRequest;
import com.auralife.api.dto.PricingAuthorizationResponse;
import com.auralife.api.dto.PricingChangeRequest;
import com.auralife.api.dto.PricingConfigurationRequest;
import com.auralife.api.dto.PricingConfigurationResponse;
import com.auralife.api.dto.PricingHistoryResponse;
import com.auralife.api.exception.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class PricingService {
    private static final List<String> CONFIGURATION_TYPES =
        List.of("SERVICE", "HEALING_PACKAGE", "MAINTENANCE_PACKAGE", "DISCOUNT");
    private static final List<String> SESSION_TYPES =
        List.of("ONLINE", "DISTANCE", "IN_PERSON");

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public PricingService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<PricingConfigurationResponse> list(UUID actorId) {
        requireView(actorId);
        return jdbcTemplate.query("""
            SELECT * FROM auralife.pricing_configurations
            ORDER BY configuration_type, effective_from DESC, name
            """, (rs, rowNum) -> mapConfiguration(rs));
    }

    @Transactional
    public PricingConfigurationResponse create(PricingConfigurationRequest request, UUID actorId) {
        requireWrite(actorId);
        validate(request);
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        UUID id = jdbcTemplate.queryForObject("""
            INSERT INTO auralife.pricing_configurations(
                configuration_type, code, name, description, session_type,
                session_duration_minutes, standard_price, discounted_price, tax_applicable,
                active, effective_from, session_count, validity_days, discount_type,
                discount_value, max_discount_amount, coupon_code, offer_start_at,
                offer_end_at, created_by, updated_by
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            RETURNING id
            """, UUID.class,
            request.configurationType(), code, request.name().trim(), clean(request.description()),
            request.sessionType(), request.sessionDurationMinutes(), request.standardPrice(),
            request.discountedPrice(), request.taxApplicable(), request.active(),
            request.effectiveFrom(), request.sessionCount(), request.validityDays(),
            request.discountType(), request.discountValue(), request.maxDiscountAmount(),
            clean(request.couponCode()), request.offerStartAt(), request.offerEndAt(),
            actorId, actorId);
        PricingConfigurationResponse created = getConfiguration(id);
        history(id, "CREATED", null, created, request.reason(), actorId);
        return created;
    }

    @Transactional
    public PricingConfigurationResponse update(
        UUID id,
        PricingConfigurationRequest request,
        UUID actorId
    ) {
        requireWrite(actorId);
        validate(request);
        PricingConfigurationResponse previous = getConfigurationForUpdate(id);
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        jdbcTemplate.update("""
            UPDATE auralife.pricing_configurations
            SET configuration_type=?, code=?, name=?, description=?, session_type=?,
                session_duration_minutes=?, standard_price=?, discounted_price=?,
                tax_applicable=?, active=?, effective_from=?, session_count=?,
                validity_days=?, discount_type=?, discount_value=?, max_discount_amount=?,
                coupon_code=?, offer_start_at=?, offer_end_at=?, updated_by=?,
                updated_at=now(), version=version+1
            WHERE id=?
            """,
            request.configurationType(), code, request.name().trim(), clean(request.description()),
            request.sessionType(), request.sessionDurationMinutes(), request.standardPrice(),
            request.discountedPrice(), request.taxApplicable(), request.active(),
            request.effectiveFrom(), request.sessionCount(), request.validityDays(),
            request.discountType(), request.discountValue(), request.maxDiscountAmount(),
            clean(request.couponCode()), request.offerStartAt(), request.offerEndAt(),
            actorId, id);
        PricingConfigurationResponse updated = getConfiguration(id);
        history(id, "UPDATED", previous, updated, request.reason(), actorId);
        return updated;
    }

    @Transactional
    public void deactivate(UUID id, PricingChangeRequest request, UUID actorId) {
        requireWrite(actorId);
        PricingConfigurationResponse previous = getConfigurationForUpdate(id);
        jdbcTemplate.update("""
            UPDATE auralife.pricing_configurations
            SET active=false, updated_by=?, updated_at=now(), version=version+1
            WHERE id=?
            """, actorId, id);
        PricingConfigurationResponse updated = getConfiguration(id);
        history(id, "DEACTIVATED", previous, updated, request.reason(), actorId);
    }

    @Transactional(readOnly = true)
    public List<PricingHistoryResponse> history(UUID actorId) {
        requireView(actorId);
        return jdbcTemplate.query("""
            SELECT h.id, h.configuration_id, c.code AS configuration_code,
                   c.name AS configuration_name, h.change_type,
                   h.previous_snapshot::text AS previous_snapshot,
                   h.new_snapshot::text AS new_snapshot, h.reason,
                   h.changed_by, u.email AS changed_by_name, h.changed_at
            FROM auralife.pricing_history h
            JOIN auralife.pricing_configurations c ON c.id=h.configuration_id
            LEFT JOIN auralife.users u ON u.id=h.changed_by
            ORDER BY h.changed_at DESC
            """, (rs, rowNum) -> new PricingHistoryResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("configuration_id", UUID.class),
                rs.getString("configuration_code"),
                rs.getString("configuration_name"),
                rs.getString("change_type"),
                rs.getString("previous_snapshot"),
                rs.getString("new_snapshot"),
                rs.getString("reason"),
                rs.getObject("changed_by", UUID.class),
                rs.getString("changed_by_name"),
                rs.getObject("changed_at", OffsetDateTime.class).toInstant()
            ));
    }

    @Transactional
    public PricingAuthorizationResponse authorizeLead(
        PricingAuthorizationRequest request,
        UUID actorId
    ) {
        requireAdmin(actorId);
        requireLeadRole(request.leadUserId());
        jdbcTemplate.update("""
            INSERT INTO auralife.pricing_authorizations(
                lead_user_id, authorized_by, authorized_at, revoked_at,
                revoked_by, revocation_reason
            )
            VALUES (?, ?, now(), NULL, NULL, NULL)
            ON CONFLICT (lead_user_id) DO UPDATE SET
                authorized_by=EXCLUDED.authorized_by,
                authorized_at=now(),
                revoked_at=NULL,
                revoked_by=NULL,
                revocation_reason=NULL
            """, request.leadUserId(), actorId);
        return getAuthorization(request.leadUserId());
    }

    @Transactional
    public void revokeLead(UUID leadUserId, PricingChangeRequest request, UUID actorId) {
        requireAdmin(actorId);
        int updated = jdbcTemplate.update("""
            UPDATE auralife.pricing_authorizations
            SET revoked_at=now(), revoked_by=?, revocation_reason=?
            WHERE lead_user_id=? AND revoked_at IS NULL
            """, actorId, request.reason(), leadUserId);
        if (updated == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PRICING_AUTHORIZATION_NOT_FOUND",
                "Active lead pricing authorization was not found.");
        }
    }

    @Transactional(readOnly = true)
    public List<PricingAuthorizationResponse> authorizations(UUID actorId) {
        requireAdmin(actorId);
        return jdbcTemplate.query("""
            SELECT a.lead_user_id, u.email AS lead_email, a.authorized_by,
                   au.email AS authorized_by_name, a.authorized_at,
                   a.revoked_at, a.revoked_by, a.revocation_reason
            FROM auralife.pricing_authorizations a
            JOIN auralife.users u ON u.id=a.lead_user_id
            LEFT JOIN auralife.users au ON au.id=a.authorized_by
            ORDER BY a.authorized_at DESC
            """, (rs, rowNum) -> mapAuthorization(rs));
    }

    @Transactional
    public void createBookingSnapshot(UUID appointmentId, String bookingType, String sessionType) {
        PricingSnapshotData snapshot = resolveBookingPrice(bookingType, sessionType);
        createSnapshot("APPOINTMENT", appointmentId, snapshot);
        jdbcTemplate.update("""
            UPDATE auralife.appointments
            SET pricing_snapshot_id=(SELECT id FROM auralife.pricing_snapshots
                WHERE source_type='APPOINTMENT' AND source_id=?)
            WHERE id=?
            """, appointmentId, appointmentId);
    }

    @Transactional
    public BigDecimal createPackageSnapshot(UUID planId, int sessionCount, String sessionType) {
        PricingSnapshotData snapshot = resolvePackagePrice(sessionCount, sessionType);
        createSnapshot("HEALING_PLAN", planId, snapshot);
        jdbcTemplate.update("""
            UPDATE auralife.healing_plans
            SET pricing_snapshot_id=(SELECT id FROM auralife.pricing_snapshots
                WHERE source_type='HEALING_PLAN' AND source_id=?)
            WHERE id=?
            """, planId, planId);
        return snapshot.finalPrice();
    }

    @Transactional
    public BigDecimal createMaintenanceSnapshot(UUID planId, int sessionCount) {
        PricingConfigurationResponse exact = findActive(
            "MAINTENANCE_PACKAGE", null, null, sessionCount);
        PricingSnapshotData snapshot = snapshotFor(exact, findOptionalDiscount());
        createSnapshot("HEALING_PLAN", planId, snapshot);
        jdbcTemplate.update("""
            UPDATE auralife.healing_plans
            SET pricing_snapshot_id=(SELECT id FROM auralife.pricing_snapshots
                WHERE source_type='HEALING_PLAN' AND source_id=?)
            WHERE id=?
            """, planId, planId);
        return snapshot.finalPrice();
    }

    private void createSnapshot(String sourceType, UUID sourceId, PricingSnapshotData snapshot) {
        boolean exists = Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
            SELECT EXISTS (
                SELECT 1 FROM auralife.pricing_snapshots
                WHERE source_type=? AND source_id=?
            )
            """, Boolean.class, sourceType, sourceId));
        if (!exists) {
            jdbcTemplate.update("""
                INSERT INTO auralife.pricing_snapshots(
                    source_type, source_id, configuration_id, snapshot
                )
                VALUES (?, ?, ?, ?::jsonb)
                """, sourceType, sourceId, snapshot.configurationId(), json(snapshot));
        }
    }

    private PricingSnapshotData resolveBookingPrice(String bookingType, String sessionType) {
        if ("FREE_SAMPLE".equals(bookingType) || "THURSDAY_CAMP".equals(bookingType)) {
            return snapshotFor(findActive("SERVICE", "FREE_TRIAL_SESSION", null, null));
        }
        PricingConfigurationResponse service = findActive("SERVICE", null, sessionType, null);
        PricingConfigurationResponse discount = findOptionalDiscount();
        return snapshotFor(service, discount);
    }

    private PricingSnapshotData resolvePackagePrice(int sessionCount, String sessionType) {
        PricingConfigurationResponse exact = findOptional(
            "HEALING_PACKAGE", null, null, sessionCount);
        if (exact != null) {
            return snapshotFor(exact, findOptionalDiscount());
        }
        PricingConfigurationResponse service = findActive("SERVICE", null, sessionType, null);
        BigDecimal total = service.standardPrice()
            .multiply(BigDecimal.valueOf(sessionCount))
            .setScale(2, RoundingMode.HALF_UP);
        BigDecimal discountedTotal = service.discountedPrice() == null
            ? null
            : service.discountedPrice()
                .multiply(BigDecimal.valueOf(sessionCount))
                .setScale(2, RoundingMode.HALF_UP);
        return snapshotFor(service, null, total, discountedTotal, sessionCount, null);
    }

    private PricingConfigurationResponse findActive(
        String type,
        String code,
        String sessionType,
        Integer sessionCount
    ) {
        PricingConfigurationResponse found = findOptional(type, code, sessionType, sessionCount);
        if (found == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                "PRICING_CONFIGURATION_MISSING",
                "No active pricing configuration is available for this request.");
        }
        return found;
    }

    private PricingConfigurationResponse findOptional(
        String type,
        String code,
        String sessionType,
        Integer sessionCount
    ) {
        List<PricingConfigurationResponse> rows = jdbcTemplate.query("""
            SELECT * FROM auralife.pricing_configurations
            WHERE configuration_type=? AND active=true
              AND effective_from<=current_date
              AND (?::varchar IS NULL OR code=?)
              AND (?::varchar IS NULL OR session_type=?)
              AND (?::integer IS NULL OR session_count=?)
            ORDER BY effective_from DESC, updated_at DESC
            LIMIT 1
            """, (rs, rowNum) -> mapConfiguration(rs),
            type, code, code, sessionType, sessionType, sessionCount, sessionCount);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private PricingConfigurationResponse findOptionalDiscount() {
        List<PricingConfigurationResponse> rows = jdbcTemplate.query("""
            SELECT * FROM auralife.pricing_configurations
            WHERE configuration_type='DISCOUNT' AND active=true
              AND effective_from<=current_date
              AND coupon_code IS NULL
              AND (offer_start_at IS NULL OR offer_start_at<=now())
              AND (offer_end_at IS NULL OR offer_end_at>=now())
            ORDER BY effective_from DESC, updated_at DESC
            LIMIT 1
            """, (rs, rowNum) -> mapConfiguration(rs));
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private PricingSnapshotData snapshotFor(PricingConfigurationResponse config) {
        return snapshotFor(config, null);
    }

    private PricingSnapshotData snapshotFor(
        PricingConfigurationResponse config,
        PricingConfigurationResponse discount
    ) {
        return snapshotFor(config, discount, config.standardPrice(),
            config.discountedPrice(), config.sessionCount(), config.validityDays());
    }

    private PricingSnapshotData snapshotFor(
        PricingConfigurationResponse config,
        PricingConfigurationResponse discount,
        BigDecimal basePrice,
        BigDecimal discountedPrice,
        Integer sessionCount,
        Integer validityDays
    ) {
        BigDecimal finalPrice = discountedPrice == null
            ? basePrice
            : discountedPrice;
        if (discount != null) {
            finalPrice = applyDiscount(finalPrice, discount);
        }
        finalPrice = finalPrice.max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        return new PricingSnapshotData(
            config.id(), config.configurationType(), config.code(), config.name(),
            config.sessionType(), config.standardPrice(), config.discountedPrice(),
            basePrice, finalPrice, config.taxApplicable(), config.effectiveFrom(),
            sessionCount, validityDays, discount == null ? null : discount.id(),
            discount == null ? null : discount.discountType(),
            discount == null ? null : discount.discountValue(),
            discount == null ? null : discount.maxDiscountAmount(),
            discount == null ? null : discount.couponCode(),
            discount == null ? null : discount.offerStartAt(),
            discount == null ? null : discount.offerEndAt(),
            Instant.now()
        );
    }

    private BigDecimal applyDiscount(BigDecimal price, PricingConfigurationResponse discount) {
        if ("PERCENTAGE".equals(discount.discountType())) {
            BigDecimal amount = price.multiply(discount.discountValue())
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            if (discount.maxDiscountAmount() != null) {
                amount = amount.min(discount.maxDiscountAmount());
            }
            return price.subtract(amount);
        }
        return price.subtract(discount.discountValue());
    }

    private void history(
        UUID configurationId,
        String changeType,
        PricingConfigurationResponse previous,
        PricingConfigurationResponse current,
        String reason,
        UUID actorId
    ) {
        jdbcTemplate.update("""
            INSERT INTO auralife.pricing_history(
                configuration_id, change_type, previous_snapshot, new_snapshot,
                reason, changed_by
            )
            VALUES (?, ?, ?::jsonb, ?::jsonb, ?, ?)
            """, configurationId, changeType,
            previous == null ? null : json(previous),
            json(current), reason.trim(), actorId);
    }

    private void validate(PricingConfigurationRequest request) {
        String type = request.configurationType();
        if (!CONFIGURATION_TYPES.contains(type)) {
            bad("Configuration type is invalid.");
        }
        if (request.sessionType() != null && !SESSION_TYPES.contains(request.sessionType())) {
            bad("Session type is invalid.");
        }
        if (request.discountedPrice() != null
            && request.discountedPrice().compareTo(request.standardPrice()) > 0) {
            bad("Discounted price cannot exceed standard price.");
        }
        if ("SERVICE".equals(type) && request.sessionType() == null) {
            bad("A service requires a session type.");
        }
        if ("HEALING_PACKAGE".equals(type) || "MAINTENANCE_PACKAGE".equals(type)) {
            if (request.sessionCount() == null || request.validityDays() == null) {
                bad("Package pricing requires session count and validity.");
            }
        }
        if ("DISCOUNT".equals(type)) {
            if (request.discountType() == null || request.discountValue() == null) {
                bad("Discount type and value are required.");
            }
            if ("PERCENTAGE".equals(request.discountType())
                && request.discountValue().compareTo(BigDecimal.valueOf(100)) > 0) {
                bad("Percentage discount cannot exceed 100.");
            }
            if ("FIXED_AMOUNT".equals(request.discountType())
                && request.standardPrice().signum() != 0) {
                bad("Fixed amount discounts must use a zero standard price.");
            }
            if (request.offerStartAt() != null && request.offerEndAt() != null
                && request.offerEndAt().isBefore(request.offerStartAt())) {
                bad("Offer end date cannot be before offer start date.");
            }
            if (request.offerEndAt() != null
                && request.offerEndAt().isBefore(OffsetDateTime.now())) {
                bad("Expired discounts cannot be configured.");
            }
        }
    }

    private PricingConfigurationResponse getConfiguration(UUID id) {
        List<PricingConfigurationResponse> rows = jdbcTemplate.query("""
            SELECT * FROM auralife.pricing_configurations WHERE id=?
            """, (rs, rowNum) -> mapConfiguration(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PRICING_CONFIGURATION_NOT_FOUND",
                "Pricing configuration was not found.");
        }
        return rows.getFirst();
    }

    private PricingConfigurationResponse getConfigurationForUpdate(UUID id) {
        List<PricingConfigurationResponse> rows = jdbcTemplate.query("""
            SELECT * FROM auralife.pricing_configurations WHERE id=? FOR UPDATE
            """, (rs, rowNum) -> mapConfiguration(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PRICING_CONFIGURATION_NOT_FOUND",
                "Pricing configuration was not found.");
        }
        return rows.getFirst();
    }

    private PricingAuthorizationResponse getAuthorization(UUID leadUserId) {
        List<PricingAuthorizationResponse> rows = jdbcTemplate.query("""
            SELECT a.lead_user_id, u.email AS lead_email, a.authorized_by,
                   au.email AS authorized_by_name, a.authorized_at,
                   a.revoked_at, a.revoked_by, a.revocation_reason
            FROM auralife.pricing_authorizations a
            JOIN auralife.users u ON u.id=a.lead_user_id
            LEFT JOIN auralife.users au ON au.id=a.authorized_by
            WHERE a.lead_user_id=?
            """, (rs, rowNum) -> mapAuthorization(rs), leadUserId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PRICING_AUTHORIZATION_NOT_FOUND",
                "Pricing authorization was not found.");
        }
        return rows.getFirst();
    }

    private void requireView(UUID actorId) {
        if (!isAdmin(actorId) && !isAuthorizedLead(actorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "PRICING_ACCESS_DENIED",
                "Pricing access is not authorized.");
        }
    }

    private void requireWrite(UUID actorId) {
        if (!isAdmin(actorId) && !isAuthorizedLead(actorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "PRICING_ACCESS_DENIED",
                "Pricing modification is not authorized.");
        }
    }

    private void requireAdmin(UUID actorId) {
        if (!isAdmin(actorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ADMIN_REQUIRED",
                "Administrator access is required.");
        }
    }

    private boolean isAdmin(UUID actorId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
            SELECT EXISTS (
                SELECT 1 FROM auralife.user_roles ur
                JOIN auralife.roles r ON r.id=ur.role_id
                WHERE ur.user_id=? AND r.code='ADMIN'
            )
            """, Boolean.class, actorId));
    }

    private boolean isAuthorizedLead(UUID actorId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
            SELECT EXISTS (
                SELECT 1 FROM auralife.pricing_authorizations a
                JOIN auralife.user_roles ur ON ur.user_id=a.lead_user_id
                JOIN auralife.roles r ON r.id=ur.role_id
                WHERE a.lead_user_id=? AND a.revoked_at IS NULL
                  AND r.code='LEAD_PRACTITIONER'
            )
            """, Boolean.class, actorId));
    }

    private void requireLeadRole(UUID leadUserId) {
        boolean exists = Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
            SELECT EXISTS (
                SELECT 1 FROM auralife.user_roles ur
                JOIN auralife.roles r ON r.id=ur.role_id
                WHERE ur.user_id=? AND r.code='LEAD_PRACTITIONER'
            )
            """, Boolean.class, leadUserId));
        if (!exists) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "LEAD_PRACTITIONER_NOT_FOUND",
                "The selected user is not a lead practitioner.");
        }
    }

    private PricingConfigurationResponse mapConfiguration(ResultSet rs) throws SQLException {
        return new PricingConfigurationResponse(
            rs.getObject("id", UUID.class),
            rs.getString("configuration_type"),
            rs.getString("code"),
            rs.getString("name"),
            rs.getString("description"),
            rs.getString("session_type"),
            rs.getObject("session_duration_minutes", Integer.class),
            rs.getBigDecimal("standard_price"),
            rs.getBigDecimal("discounted_price"),
            rs.getBoolean("tax_applicable"),
            rs.getBoolean("active"),
            rs.getObject("effective_from", LocalDate.class),
            rs.getObject("session_count", Integer.class),
            rs.getObject("validity_days", Integer.class),
            rs.getString("discount_type"),
            rs.getBigDecimal("discount_value"),
            rs.getBigDecimal("max_discount_amount"),
            rs.getString("coupon_code"),
            rs.getObject("offer_start_at", OffsetDateTime.class),
            rs.getObject("offer_end_at", OffsetDateTime.class),
            rs.getObject("created_by", UUID.class),
            rs.getObject("updated_by", UUID.class),
            rs.getObject("created_at", OffsetDateTime.class).toInstant(),
            rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
            rs.getLong("version")
        );
    }

    private PricingAuthorizationResponse mapAuthorization(ResultSet rs) throws SQLException {
        OffsetDateTime revokedAt = rs.getObject("revoked_at", OffsetDateTime.class);
        return new PricingAuthorizationResponse(
            rs.getObject("lead_user_id", UUID.class),
            rs.getString("lead_email"),
            rs.getString("lead_email"),
            rs.getObject("authorized_by", UUID.class),
            rs.getString("authorized_by_name"),
            rs.getObject("authorized_at", OffsetDateTime.class).toInstant(),
            revokedAt == null ? null : revokedAt.toInstant(),
            rs.getObject("revoked_by", UUID.class),
            rs.getString("revocation_reason")
        );
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                "PRICING_SERIALIZATION_FAILED",
                "Pricing data could not be serialized.");
        }
    }

    private String clean(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private void bad(String message) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PRICING_CONFIGURATION", message);
    }

    private record PricingSnapshotData(
        UUID configurationId,
        String configurationType,
        String code,
        String name,
        String sessionType,
        BigDecimal standardPrice,
        BigDecimal discountedPrice,
        BigDecimal basePrice,
        BigDecimal finalPrice,
        boolean taxApplicable,
        LocalDate effectiveFrom,
        Integer sessionCount,
        Integer validityDays,
        UUID discountConfigurationId,
        String discountType,
        BigDecimal discountValue,
        BigDecimal maxDiscountAmount,
        String couponCode,
        OffsetDateTime offerStartAt,
        OffsetDateTime offerEndAt,
        Instant confirmedAt
    ) {
    }
}
