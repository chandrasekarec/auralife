package com.auralife.api.service;

import com.auralife.api.dto.AdminChakraResponse;
import com.auralife.api.dto.AdminConditionResponse;
import com.auralife.api.dto.AdminFaqResponse;
import com.auralife.api.dto.AdminTestimonialResponse;
import com.auralife.api.dto.ChakraUpsertRequest;
import com.auralife.api.dto.ConditionUpsertRequest;
import com.auralife.api.dto.FaqUpsertRequest;
import com.auralife.api.dto.SiteContentUpsertRequest;
import com.auralife.api.dto.TestimonialModerationRequest;
import com.auralife.api.exception.ApiException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class AdminContentService {
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public AdminContentService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<AdminConditionResponse> conditions() {
        return jdbcTemplate.query("""
            SELECT s.id, s.slug, s.category, t.name, t.description, s.sort_order, s.published
            FROM auralife.support_areas s
            LEFT JOIN auralife.support_area_translations t
              ON t.support_area_id = s.id AND t.locale = 'en'
            ORDER BY s.sort_order, s.slug
            """, (rs, row) -> new AdminConditionResponse(
            rs.getObject("id", UUID.class), rs.getString("slug"), rs.getString("category"),
            rs.getString("name"), rs.getString("description"), rs.getInt("sort_order"),
            rs.getBoolean("published")
        ));
    }

    @Transactional
    public AdminConditionResponse createCondition(ConditionUpsertRequest request, UUID actorId) {
        ensureConditionSlugAvailable(request.slug(), null);
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
            INSERT INTO auralife.support_areas (id, slug, category, published, sort_order, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, now(), now())
            """, id, request.slug(), request.category(), request.published(), request.sortOrder());
        saveConditionTranslation(id, request);
        audit(actorId, "CONDITION_CREATED", "SUPPORT_AREA", id);
        return condition(id);
    }

    @Transactional
    public AdminConditionResponse updateCondition(UUID id, ConditionUpsertRequest request, UUID actorId) {
        ensureConditionSlugAvailable(request.slug(), id);
        int updated = jdbcTemplate.update("""
            UPDATE auralife.support_areas
            SET slug = ?, category = ?, published = ?, sort_order = ?, updated_at = now()
            WHERE id = ?
            """, request.slug(), request.category(), request.published(), request.sortOrder(), id);
        if (updated == 0) notFound("CONDITION_NOT_FOUND", "Condition was not found.");
        saveConditionTranslation(id, request);
        audit(actorId, "CONDITION_UPDATED", "SUPPORT_AREA", id);
        return condition(id);
    }

    @Transactional
    public void deactivateCondition(UUID id, UUID actorId) {
        int updated = jdbcTemplate.update("UPDATE auralife.support_areas SET published = false, updated_at = now() WHERE id = ?", id);
        if (updated == 0) notFound("CONDITION_NOT_FOUND", "Condition was not found.");
        audit(actorId, "CONDITION_UNPUBLISHED", "SUPPORT_AREA", id);
    }

    @Transactional(readOnly = true)
    public List<AdminChakraResponse> chakras() {
        return jdbcTemplate.query("""
            SELECT c.id, c.slug, c.color, c.sort_order, t.name, t.location, t.description, c.active
            FROM auralife.chakras c
            LEFT JOIN auralife.chakra_translations t ON t.chakra_id = c.id AND t.locale = 'en'
            ORDER BY c.sort_order
            """, (rs, row) -> new AdminChakraResponse(
            rs.getObject("id", UUID.class), rs.getString("slug"), rs.getString("color"),
            rs.getInt("sort_order"), rs.getString("name"), rs.getString("location"),
            rs.getString("description"), rs.getBoolean("active")
        ));
    }

    @Transactional
    public AdminChakraResponse createChakra(ChakraUpsertRequest request, UUID actorId) {
        ensureChakraUnique(request, null);
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
            INSERT INTO auralife.chakras (id, slug, color, sort_order, active, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, now(), now())
            """, id, request.slug(), request.color().toUpperCase(), request.sortOrder(), request.active());
        saveChakraTranslation(id, request);
        audit(actorId, "CHAKRA_CREATED", "CHAKRA", id);
        return chakra(id);
    }

    @Transactional
    public AdminChakraResponse updateChakra(UUID id, ChakraUpsertRequest request, UUID actorId) {
        ensureChakraUnique(request, id);
        int updated = jdbcTemplate.update("""
            UPDATE auralife.chakras
            SET slug = ?, color = ?, sort_order = ?, active = ?, updated_at = now()
            WHERE id = ?
            """, request.slug(), request.color().toUpperCase(), request.sortOrder(), request.active(), id);
        if (updated == 0) notFound("CHAKRA_NOT_FOUND", "Chakra was not found.");
        saveChakraTranslation(id, request);
        audit(actorId, "CHAKRA_UPDATED", "CHAKRA", id);
        return chakra(id);
    }

    @Transactional
    public void deactivateChakra(UUID id, UUID actorId) {
        int updated = jdbcTemplate.update("UPDATE auralife.chakras SET active = false, updated_at = now() WHERE id = ?", id);
        if (updated == 0) notFound("CHAKRA_NOT_FOUND", "Chakra was not found.");
        audit(actorId, "CHAKRA_DEACTIVATED", "CHAKRA", id);
    }

    @Transactional(readOnly = true)
    public List<AdminFaqResponse> faqs() {
        return jdbcTemplate.query("""
            SELECT f.id, f.page_key, t.locale, t.question, t.answer, f.sort_order, f.active, f.published
            FROM auralife.faqs f
            JOIN auralife.faq_translations t ON t.faq_id = f.id
            ORDER BY f.page_key, f.sort_order, t.locale
            """, (rs, row) -> new AdminFaqResponse(
            rs.getObject("id", UUID.class), rs.getString("page_key"), rs.getString("locale"),
            rs.getString("question"), rs.getString("answer"), rs.getInt("sort_order"),
            rs.getBoolean("active"), rs.getBoolean("published")
        ));
    }

    @Transactional
    public AdminFaqResponse createFaq(FaqUpsertRequest request, UUID actorId) {
        validateFaqPublish(request, null);
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
            INSERT INTO auralife.faqs (id, page_key, sort_order, active, published, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, now(), now())
            """, id, request.pageKey(), request.sortOrder(), request.active(), request.published());
        saveFaqTranslation(id, request);
        audit(actorId, "FAQ_CREATED", "FAQ", id);
        return faq(id, request.locale());
    }

    @Transactional
    public AdminFaqResponse updateFaq(UUID id, FaqUpsertRequest request, UUID actorId) {
        validateFaqPublish(request, id);
        int updated = jdbcTemplate.update("""
            UPDATE auralife.faqs
            SET page_key = ?, sort_order = ?, active = ?, published = ?, updated_at = now()
            WHERE id = ?
            """, request.pageKey(), request.sortOrder(), request.active(), request.published(), id);
        if (updated == 0) notFound("FAQ_NOT_FOUND", "FAQ was not found.");
        saveFaqTranslation(id, request);
        audit(actorId, "FAQ_UPDATED", "FAQ", id);
        return faq(id, request.locale());
    }

    @Transactional
    public void deactivateFaq(UUID id, UUID actorId) {
        int updated = jdbcTemplate.update("UPDATE auralife.faqs SET active = false, published = false, updated_at = now() WHERE id = ?", id);
        if (updated == 0) notFound("FAQ_NOT_FOUND", "FAQ was not found.");
        audit(actorId, "FAQ_DEACTIVATED", "FAQ", id);
    }

    @Transactional(readOnly = true)
    public List<AdminTestimonialResponse> testimonials() {
        return jdbcTemplate.query("""
            SELECT id, locale, display_name, content, rating, approved_at, published, created_at
            FROM auralife.testimonials
            ORDER BY created_at DESC
            """, (rs, row) -> new AdminTestimonialResponse(
            rs.getObject("id", UUID.class), rs.getString("locale"), rs.getString("display_name"),
            rs.getString("content"), rs.getObject("rating") == null ? null : ((Number) rs.getObject("rating")).intValue(),
            rs.getTimestamp("approved_at") != null, rs.getBoolean("published"),
            rs.getTimestamp("created_at").toInstant()
        ));
    }

    @Transactional
    public AdminTestimonialResponse moderateTestimonial(
        UUID id,
        TestimonialModerationRequest request,
        UUID actorId
    ) {
        if (request.published() && !request.approved()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TESTIMONIAL_APPROVAL_REQUIRED",
                "A testimonial must be approved before it can be published.");
        }
        int updated = jdbcTemplate.update("""
            UPDATE auralife.testimonials
            SET approved_by = CASE WHEN ? THEN ? ELSE NULL END,
                approved_at = CASE WHEN ? THEN COALESCE(approved_at, now()) ELSE NULL END,
                published = ? AND ?
            WHERE id = ?
            """, request.approved(), actorId, request.approved(), request.published(), request.approved(), id);
        if (updated == 0) notFound("TESTIMONIAL_NOT_FOUND", "Testimonial was not found.");
        audit(actorId, request.published() ? "TESTIMONIAL_PUBLISHED" : "TESTIMONIAL_MODERATED", "TESTIMONIAL", id);
        return testimonials().stream().filter(item -> item.id().equals(id)).findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TESTIMONIAL_NOT_FOUND", "Testimonial was not found."));
    }

    @Transactional
    public void saveSiteContent(SiteContentUpsertRequest request, UUID actorId) {
        if (request.content() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SITE_CONTENT_REQUIRED", "Content must be a JSON object.");
        }
        try {
            String json = objectMapper.writeValueAsString(request.content());
            jdbcTemplate.update("""
                INSERT INTO auralife.site_content (content_key, locale, content, published, updated_at)
                VALUES (?, ?, ?::jsonb, ?, now())
                ON CONFLICT (content_key, locale) DO UPDATE
                SET content = EXCLUDED.content, published = EXCLUDED.published, updated_at = now()
                """, request.contentKey(), request.locale(), json, request.published());
        } catch (JacksonException exception) {
            throw new IllegalArgumentException("Site content could not be serialized as JSON.", exception);
        }
        audit(actorId, "SITE_CONTENT_UPDATED", "SITE_CONTENT", null);
    }

    private void saveConditionTranslation(UUID id, ConditionUpsertRequest request) {
        jdbcTemplate.update("""
            INSERT INTO auralife.support_area_translations (support_area_id, locale, name, description)
            VALUES (?, 'en', ?, ?)
            ON CONFLICT (support_area_id, locale) DO UPDATE
            SET name = EXCLUDED.name, description = EXCLUDED.description
            """, id, request.name().trim(), request.description().trim());
    }

    private void saveChakraTranslation(UUID id, ChakraUpsertRequest request) {
        jdbcTemplate.update("""
            INSERT INTO auralife.chakra_translations (chakra_id, locale, name, location, description)
            VALUES (?, 'en', ?, ?, ?)
            ON CONFLICT (chakra_id, locale) DO UPDATE
            SET name = EXCLUDED.name, location = EXCLUDED.location, description = EXCLUDED.description
            """, id, request.name().trim(), clean(request.location()), request.description().trim());
    }

    private void saveFaqTranslation(UUID id, FaqUpsertRequest request) {
        jdbcTemplate.update("""
            INSERT INTO auralife.faq_translations (faq_id, locale, question, answer)
            VALUES (?, ?, ?, ?)
            ON CONFLICT (faq_id, locale) DO UPDATE
            SET question = EXCLUDED.question, answer = EXCLUDED.answer
            """, id, request.locale(), request.question().trim(), request.answer().trim());
    }

    private AdminConditionResponse condition(UUID id) {
        return jdbcTemplate.queryForObject("""
            SELECT s.id, s.slug, s.category, t.name, t.description, s.sort_order, s.published
            FROM auralife.support_areas s
            LEFT JOIN auralife.support_area_translations t ON t.support_area_id = s.id AND t.locale = 'en'
            WHERE s.id = ?
            """, (rs, row) -> new AdminConditionResponse(
            rs.getObject("id", UUID.class), rs.getString("slug"), rs.getString("category"),
            rs.getString("name"), rs.getString("description"), rs.getInt("sort_order"), rs.getBoolean("published")
        ), id);
    }

    private AdminChakraResponse chakra(UUID id) {
        return jdbcTemplate.queryForObject("""
            SELECT c.id, c.slug, c.color, c.sort_order, t.name, t.location, t.description, c.active
            FROM auralife.chakras c LEFT JOIN auralife.chakra_translations t
              ON t.chakra_id = c.id AND t.locale = 'en'
            WHERE c.id = ?
            """, (rs, row) -> new AdminChakraResponse(
            rs.getObject("id", UUID.class), rs.getString("slug"), rs.getString("color"),
            rs.getInt("sort_order"), rs.getString("name"), rs.getString("location"),
            rs.getString("description"), rs.getBoolean("active")
        ), id);
    }

    private AdminFaqResponse faq(UUID id, String locale) {
        return jdbcTemplate.queryForObject("""
            SELECT f.id, f.page_key, t.locale, t.question, t.answer, f.sort_order, f.active, f.published
            FROM auralife.faqs f JOIN auralife.faq_translations t ON t.faq_id = f.id
            WHERE f.id = ? AND t.locale = ?
            """, (rs, row) -> new AdminFaqResponse(
            rs.getObject("id", UUID.class), rs.getString("page_key"), rs.getString("locale"),
            rs.getString("question"), rs.getString("answer"), rs.getInt("sort_order"),
            rs.getBoolean("active"), rs.getBoolean("published")
        ), id, locale);
    }

    private void validateFaqPublish(FaqUpsertRequest request, UUID id) {
        if (request.published() && !request.active()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FAQ_MUST_BE_ACTIVE", "An inactive FAQ cannot be published.");
        }
        if (request.published() && !request.locale().equals("en")) {
            boolean hasEnglish = id != null && Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM auralife.faq_translations WHERE faq_id = ? AND locale = 'en'
                )
                """, Boolean.class, id));
            if (!hasEnglish) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "FAQ_ENGLISH_REQUIRED",
                    "Add an English translation before publishing a translated FAQ.");
            }
        }
    }

    private void ensureConditionSlugAvailable(String slug, UUID currentId) {
        Boolean exists = currentId == null
            ? jdbcTemplate.queryForObject("SELECT EXISTS (SELECT 1 FROM auralife.support_areas WHERE slug = ?)", Boolean.class, slug)
            : jdbcTemplate.queryForObject("SELECT EXISTS (SELECT 1 FROM auralife.support_areas WHERE slug = ? AND id <> ?)", Boolean.class, slug, currentId);
        if (Boolean.TRUE.equals(exists)) conflict("CONDITION_SLUG_EXISTS", "A condition with this slug already exists.");
    }

    private void ensureChakraUnique(ChakraUpsertRequest request, UUID currentId) {
        Boolean slugExists = currentId == null
            ? jdbcTemplate.queryForObject("SELECT EXISTS (SELECT 1 FROM auralife.chakras WHERE slug = ?)", Boolean.class, request.slug())
            : jdbcTemplate.queryForObject("SELECT EXISTS (SELECT 1 FROM auralife.chakras WHERE slug = ? AND id <> ?)", Boolean.class, request.slug(), currentId);
        Boolean orderExists = currentId == null
            ? jdbcTemplate.queryForObject("SELECT EXISTS (SELECT 1 FROM auralife.chakras WHERE sort_order = ?)", Boolean.class, request.sortOrder())
            : jdbcTemplate.queryForObject("SELECT EXISTS (SELECT 1 FROM auralife.chakras WHERE sort_order = ? AND id <> ?)", Boolean.class, request.sortOrder(), currentId);
        if (Boolean.TRUE.equals(slugExists)) conflict("CHAKRA_SLUG_EXISTS", "A chakra with this slug already exists.");
        if (Boolean.TRUE.equals(orderExists)) conflict("CHAKRA_ORDER_EXISTS", "Another chakra already uses this display order.");
    }

    private void audit(UUID actorId, String action, String resourceType, UUID resourceId) {
        jdbcTemplate.update("""
            INSERT INTO auralife.audit_logs (actor_user_id, action, resource_type, resource_id)
            VALUES (?, ?, ?, ?)
            """, actorId, action, resourceType, resourceId);
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void conflict(String code, String message) {
        throw new ApiException(HttpStatus.CONFLICT, code, message);
    }

    private void notFound(String code, String message) {
        throw new ApiException(HttpStatus.NOT_FOUND, code, message);
    }
}
