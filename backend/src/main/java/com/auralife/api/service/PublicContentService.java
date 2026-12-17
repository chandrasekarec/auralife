package com.auralife.api.service;

import com.auralife.api.dto.ContactMessageRequest;
import com.auralife.api.dto.ContactMessageResponse;
import com.auralife.api.dto.PublicChakraResponse;
import com.auralife.api.dto.PublicConditionResponse;
import com.auralife.api.dto.PublicFaqResponse;
import com.auralife.api.dto.PublicHealerResponse;
import com.auralife.api.dto.PublicSiteContentResponse;
import com.auralife.api.dto.PublicTestimonialResponse;
import com.auralife.api.dto.TestimonialRequest;
import com.auralife.api.exception.ApiException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class PublicContentService {
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final String testimonialConsentVersion;

    public PublicContentService(
        JdbcTemplate jdbcTemplate,
        ObjectMapper objectMapper,
        @Value("${app.policies.testimonial-version:}") String testimonialConsentVersion
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.testimonialConsentVersion = testimonialConsentVersion;
    }

    @Transactional(readOnly = true)
    public List<PublicConditionResponse> conditions(String locale) {
        String requestedLocale = normalizeLocale(locale);
        return jdbcTemplate.query("""
            SELECT s.slug, s.category, COALESCE(requested.name, english.name) AS name,
                   COALESCE(requested.description, english.description) AS description,
                   s.sort_order, p.slug AS program_slug
            FROM auralife.support_areas s
            JOIN auralife.support_area_translations english
              ON english.support_area_id = s.id AND english.locale = 'en'
            LEFT JOIN auralife.support_area_translations requested
              ON requested.support_area_id = s.id AND requested.locale = ?
            LEFT JOIN auralife.program_support_areas psa ON psa.support_area_id = s.id
            LEFT JOIN auralife.programs p ON p.id = psa.program_id AND p.active = true AND p.published = true
            WHERE s.published = true
            ORDER BY s.sort_order, s.slug
            """, (rs, row) -> new PublicConditionResponse(
                rs.getString("slug"), rs.getString("category"), rs.getString("name"),
                rs.getString("description"), rs.getInt("sort_order"), rs.getString("program_slug")
            ), requestedLocale);
    }

    @Transactional(readOnly = true)
    public List<PublicChakraResponse> chakras(String locale) {
        String requestedLocale = normalizeLocale(locale);
        return jdbcTemplate.query("""
            SELECT c.id, c.slug, c.color, c.sort_order,
                   COALESCE(requested.name, english.name) AS name,
                   COALESCE(requested.location, english.location) AS location,
                   COALESCE(requested.description, english.description) AS description
            FROM auralife.chakras c
            JOIN auralife.chakra_translations english
              ON english.chakra_id = c.id AND english.locale = 'en'
            LEFT JOIN auralife.chakra_translations requested
              ON requested.chakra_id = c.id AND requested.locale = ?
            WHERE c.active = true
            ORDER BY c.sort_order
            """, (rs, row) -> new PublicChakraResponse(
                rs.getObject("id", UUID.class), rs.getString("slug"), rs.getString("color"),
                rs.getInt("sort_order"), rs.getString("name"), rs.getString("location"),
                rs.getString("description")
            ), requestedLocale);
    }

    @Transactional(readOnly = true)
    public List<PublicFaqResponse> faqs(String pageKey, String locale) {
        String requestedLocale = normalizeLocale(locale);
        return jdbcTemplate.query("""
            SELECT f.id, f.page_key, COALESCE(requested.question, english.question) AS question,
                   COALESCE(requested.answer, english.answer) AS answer, f.sort_order
            FROM auralife.faqs f
            JOIN auralife.faq_translations english
              ON english.faq_id = f.id AND english.locale = 'en'
            LEFT JOIN auralife.faq_translations requested
              ON requested.faq_id = f.id AND requested.locale = ?
            WHERE f.active = true AND f.published = true AND f.page_key = ?
            ORDER BY f.sort_order, f.id
            """, (rs, row) -> new PublicFaqResponse(
                rs.getObject("id", UUID.class), rs.getString("page_key"),
                rs.getString("question"), rs.getString("answer"), rs.getInt("sort_order")
            ), requestedLocale, pageKey);
    }

    @Transactional(readOnly = true)
    public List<PublicTestimonialResponse> testimonials(String locale) {
        String requestedLocale = normalizeLocale(locale);
        return jdbcTemplate.query("""
            SELECT id, locale, display_name, content, rating, approved_at
            FROM auralife.testimonials
            WHERE published = true AND approved_at IS NOT NULL AND locale = ?
            ORDER BY approved_at DESC
            """, (rs, row) -> new PublicTestimonialResponse(
                rs.getObject("id", UUID.class), rs.getString("locale"), rs.getString("display_name"),
                rs.getString("content"), rs.getObject("rating") == null ? null : ((Number) rs.getObject("rating")).intValue(),
                rs.getTimestamp("approved_at") == null ? null : rs.getTimestamp("approved_at").toInstant()
            ), requestedLocale);
    }

    @Transactional(readOnly = true)
    public List<PublicHealerResponse> healers() {
        return jdbcTemplate.query("""
            SELECT display_name, biography
            FROM auralife.healers
            WHERE active = true
            ORDER BY created_at
            """, (rs, row) -> new PublicHealerResponse(rs.getString("display_name"), rs.getString("biography")));
    }

    @Transactional(readOnly = true)
    public List<PublicSiteContentResponse> siteContent(String locale) {
        String requestedLocale = normalizeLocale(locale);
        return jdbcTemplate.query("""
            SELECT content_key, locale, content::text AS content_json
            FROM auralife.site_content
            WHERE published = true AND locale = ?
            ORDER BY content_key
            """, (rs, row) -> {
            try {
                Map<String, Object> content = objectMapper.readValue(
                    rs.getString("content_json"),
                    objectMapper.getTypeFactory().constructMapType(LinkedHashMap.class, String.class, Object.class)
                );
                return new PublicSiteContentResponse(rs.getString("content_key"), rs.getString("locale"), content);
            } catch (JacksonException exception) {
                throw new IllegalStateException("Published site content contains invalid JSON.", exception);
            }
        }, requestedLocale);
    }

    @Transactional
    public UUID submitTestimonial(TestimonialRequest request) {
        if (testimonialConsentVersion == null || testimonialConsentVersion.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "TESTIMONIAL_POLICY_NOT_CONFIGURED",
                "Testimonial consent policy must be configured before accepting submissions.");
        }
        String locale = normalizeLocale(request.locale());
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
            INSERT INTO auralife.testimonials
                (id, locale, display_name, content, rating, consent_version, consented_at, published, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, now(), false, now(), now())
            """, id, locale, clean(request.displayName()), request.content().trim(), request.rating(), testimonialConsentVersion);
        return id;
    }

    @Transactional
    public ContactMessageResponse createContactMessage(ContactMessageRequest request) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
            INSERT INTO auralife.contact_messages (id, sender_name, sender_email, message, status, created_at, updated_at)
            VALUES (?, ?, ?, ?, 'NEW', now(), now())
            """, id, request.name().trim(), clean(request.email()), request.message().trim());
        return new ContactMessageResponse(id, "NEW", "Your message has been received.");
    }

    private String normalizeLocale(String locale) {
        String normalized = locale == null ? "en" : locale.trim().toLowerCase(Locale.ROOT);
        if (!List.of("en", "ta", "ta-latn", "tanglish", "hi").contains(normalized)) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "UNSUPPORTED_LOCALE",
                "Supported locales are en, ta, ta-Latn, tanglish, and hi."
            );
        }
        return normalized;
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
