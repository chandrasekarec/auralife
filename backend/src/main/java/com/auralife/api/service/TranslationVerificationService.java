package com.auralife.api.service;

import com.auralife.api.dto.TranslationDashboardResponse;
import com.auralife.api.dto.TranslationGlossaryResponse;
import com.auralife.api.dto.TranslationLanguageResponse;
import com.auralife.api.dto.TranslationLanguageUpsertRequest;
import com.auralife.api.dto.TranslationResourceResponse;
import com.auralife.api.dto.TranslationResourceUpsertRequest;
import com.auralife.api.dto.TranslationReviewRequest;
import com.auralife.api.exception.ApiException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class TranslationVerificationService {
    private static final Set<String> SUPPORTED_LOCALES = Set.of("en", "ta", "tx", "hi");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{[A-Za-z][A-Za-z0-9_]*\\}");
    private static final Pattern BROKEN_UNICODE = Pattern.compile("[\\uFFFD]");
    private static final Pattern FORMATTING = Pattern.compile(
        "\\d{1,2}[/-]\\d{1,2}[/-]\\d{4}|₹\\s?\\d+(?:[.,]\\d+)*(?:\\.\\d{2})?"
    );

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public TranslationVerificationService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<TranslationResourceResponse> list(
        String moduleName,
        String verificationStatus,
        String locale,
        String search
    ) {
        return resources().stream()
            .filter(resource -> moduleName == null || moduleName.isBlank()
                || resource.moduleName().equalsIgnoreCase(moduleName))
            .filter(resource -> verificationStatus == null || verificationStatus.isBlank()
                || resource.verificationStatus().equalsIgnoreCase(verificationStatus))
            .filter(resource -> locale == null || locale.isBlank()
                || resource.translations().containsKey(locale))
            .filter(resource -> search == null || search.isBlank()
                || resource.translationKey().toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))
                || resource.englishSource().toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))
                || resource.translations().values().stream().anyMatch(value ->
                    value.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))))
            .toList();
    }

    @Transactional
    public TranslationResourceResponse upsert(
        TranslationResourceUpsertRequest request,
        UUID actorId,
        String reviewerName
    ) {
        validateLocales(request.translations());
        validatePlaceholders(request.englishSource(), request.translations());
        String translationStatus = request.translationStatus() == null
            ? "PENDING_TRANSLATION" : request.translationStatus();
        String verificationStatus = request.verificationStatus() == null
            ? "PENDING_VERIFICATION" : request.verificationStatus();
        UUID assignedReviewer = request.reviewerId() == null ? actorId : request.reviewerId();
        String assignedReviewerName = request.reviewerName() == null
            || request.reviewerName().isBlank() ? reviewerName : request.reviewerName();
        String json = writeJson(request.translations());
        int updated = jdbcTemplate.update("""
            UPDATE auralife.translation_resources
            SET english_source = ?, translations = ?::jsonb, module_name = ?,
                translation_status = ?, verification_status = ?, reviewer_id = ?,
                reviewer_name = ?, correction_comment = NULL,
                last_updated_at = now(), updated_at = now()
            WHERE translation_key = ?
            """, request.englishSource(), json, request.moduleName(), translationStatus,
            verificationStatus, assignedReviewer, assignedReviewerName, request.translationKey());
        if (updated == 0) {
            jdbcTemplate.update("""
                INSERT INTO auralife.translation_resources(
                    translation_key, english_source, translations, module_name,
                    translation_status, verification_status, reviewer_id, reviewer_name
                ) VALUES (?, ?, ?::jsonb, ?, ?, ?, ?, ?)
                """, request.translationKey(), request.englishSource(), json, request.moduleName(),
                translationStatus, verificationStatus, assignedReviewer, assignedReviewerName);
        }
        recordHistory(request.translationKey(), actorId, reviewerName, "UPDATED",
            null, verificationStatus, "Translation resource updated.");
        return resource(request.translationKey());
    }

    @Transactional
    public TranslationResourceResponse review(
        String key,
        TranslationReviewRequest request,
        UUID actorId,
        String reviewerName
    ) {
        TranslationResourceResponse resource = resource(key);
        Map<String, String> translations = new HashMap<>(resource.translations());
        translations.put(request.locale(), request.translation());
        validatePlaceholders(resource.englishSource(), translations);
        String status = request.verificationStatus() == null
            ? "PENDING_VERIFICATION" : request.verificationStatus();
        jdbcTemplate.update("""
            UPDATE auralife.translation_resources
            SET translations = ?::jsonb, translation_status = 'PENDING_VERIFICATION',
                verification_status = ?, reviewer_id = ?, reviewer_name = ?,
                correction_comment = ?, last_updated_at = now(), updated_at = now()
            WHERE translation_key = ?
            """, writeJson(translations), status, actorId, reviewerName,
            request.comment(), key);
        recordHistory(key, actorId, reviewerName, "REVIEWED",
            resource.verificationStatus(), status, request.comment());
        return resource(key);
    }

    @Transactional
    public TranslationResourceResponse approve(
        String key,
        UUID actorId,
        String reviewerName,
        String comment
    ) {
        return changeStatus(key, actorId, reviewerName, "VERIFIED", "VERIFIED", comment);
    }

    @Transactional
    public TranslationResourceResponse reject(
        String key,
        UUID actorId,
        String reviewerName,
        String comment
    ) {
        return changeStatus(key, actorId, reviewerName, "REJECTED", "REJECTED", comment);
    }

    @Transactional
    public TranslationResourceResponse suggestCorrection(
        String key,
        TranslationReviewRequest request,
        UUID actorId,
        String reviewerName
    ) {
        TranslationResourceResponse resource = resource(key);
        Map<String, String> translations = new HashMap<>(resource.translations());
        translations.put(request.locale(), request.translation());
        validatePlaceholders(resource.englishSource(), translations);
        jdbcTemplate.update("""
            UPDATE auralife.translation_resources
            SET translations = ?::jsonb, translation_status = 'NEEDS_CORRECTION',
                verification_status = 'NEEDS_CORRECTION', reviewer_id = ?,
                reviewer_name = ?, correction_comment = ?, last_updated_at = now(),
                updated_at = now()
            WHERE translation_key = ?
            """, writeJson(translations), actorId, reviewerName, request.comment(), key);
        recordHistory(key, actorId, reviewerName, "NEEDS_CORRECTION",
            resource.verificationStatus(), "NEEDS_CORRECTION", request.comment());
        return resource(key);
    }

    @Transactional(readOnly = true)
    public TranslationDashboardResponse dashboard() {
        List<TranslationResourceResponse> resources = resources();
        int total = resources.size();
        int verified = (int) resources.stream()
            .filter(resource -> "VERIFIED".equals(resource.verificationStatus())).count();
        int pending = (int) resources.stream()
            .filter(resource -> "PENDING_VERIFICATION".equals(resource.verificationStatus())
                || "NEEDS_CORRECTION".equals(resource.verificationStatus())).count();
        int rejected = (int) resources.stream()
            .filter(resource -> "REJECTED".equals(resource.verificationStatus())).count();
        int missing = (int) resources.stream()
            .flatMap(resource -> SUPPORTED_LOCALES.stream()
                .filter(locale -> !"en".equals(locale))
                .filter(locale -> blank(resource.translations().get(locale))))
            .count();

        Map<String, Double> coverage = new LinkedHashMap<>();
        for (String locale : List.of("en", "ta", "tx", "hi")) {
            long present = resources.stream().filter(resource ->
                "en".equals(locale)
                    ? !blank(resource.englishSource())
                    : !blank(resource.translations().get(locale))).count();
            coverage.put(locale, total == 0 ? 100.0 : round(present * 100.0 / total));
        }

        List<TranslationDashboardResponse.ModuleReport> modules = resources.stream()
            .collect(Collectors.groupingBy(resource ->
                resource == null ? "" : resource.moduleName()))
            .entrySet().stream()
            .map(entry -> {
                List<TranslationResourceResponse> moduleResources = entry.getValue();
                int moduleVerified = (int) moduleResources.stream()
                    .filter(resource -> "VERIFIED".equals(resource.verificationStatus())).count();
                int modulePending = (int) moduleResources.stream()
                    .filter(resource -> "PENDING_VERIFICATION".equals(resource.verificationStatus())
                        || "NEEDS_CORRECTION".equals(resource.verificationStatus())).count();
                int moduleRejected = (int) moduleResources.stream()
                    .filter(resource -> "REJECTED".equals(resource.verificationStatus())).count();
                double moduleCoverage = moduleResources.isEmpty() ? 100.0
                    : round(moduleVerified * 100.0 / moduleResources.size());
                return new TranslationDashboardResponse.ModuleReport(entry.getKey(),
                    moduleResources.size(), moduleVerified, modulePending, moduleRejected,
                    moduleCoverage);
            })
            .sorted((left, right) -> left.moduleName().compareTo(right.moduleName()))
            .toList();

        return new TranslationDashboardResponse(total, verified, pending, rejected, missing,
            coverage, qualityIssues(resources), modules);
    }

    @Transactional(readOnly = true)
    public List<TranslationGlossaryResponse> glossary() {
        return jdbcTemplate.query("""
            SELECT term_key, english_term, tamil_term, hindi_term, tanglish_term
            FROM auralife.translation_glossary ORDER BY english_term
            """, (rs, row) -> new TranslationGlossaryResponse(
            rs.getString("term_key"), rs.getString("english_term"),
            rs.getString("tamil_term"), rs.getString("hindi_term"),
            rs.getString("tanglish_term")
        ));
    }

    @Transactional(readOnly = true)
    public List<TranslationLanguageResponse> languages() {
        return jdbcTemplate.query("""
            SELECT locale, display_name, enabled, is_default
            FROM auralife.translation_languages ORDER BY is_default DESC, locale
            """, (rs, row) -> new TranslationLanguageResponse(
            rs.getString("locale"), rs.getString("display_name"),
            rs.getBoolean("enabled"), rs.getBoolean("is_default")
        ));
    }

    @Transactional
    public TranslationLanguageResponse updateLanguage(TranslationLanguageUpsertRequest request) {
        if (!SUPPORTED_LOCALES.contains(request.locale())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_LOCALE",
                "Unsupported translation locale.");
        }
        if (request.isDefault()) {
            jdbcTemplate.update("""
                UPDATE auralife.translation_languages
                SET is_default = false, updated_at = now()
                WHERE is_default = true
                """);
        }
        jdbcTemplate.update("""
            UPDATE auralife.translation_languages
            SET display_name = ?, enabled = ?, is_default = ?, updated_at = now()
            WHERE locale = ?
            """, request.displayName(), request.enabled(), request.isDefault(), request.locale());
        return languages().stream()
            .filter(language -> language.locale().equals(request.locale()))
            .findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "LANGUAGE_NOT_FOUND",
                "Translation language was not found."));
    }

    @Transactional(readOnly = true)
    public Map<String, String> publicTranslations(String locale) {
        String normalized = normalizeLocale(locale);
        Map<String, String> result = new LinkedHashMap<>();
        resources().stream()
            .filter(resource -> "VERIFIED".equals(resource.verificationStatus()))
            .forEach(resource -> {
                String value = "en".equals(normalized)
                    ? resource.englishSource() : resource.translations().get(normalized);
                if (!blank(value)) result.put(resource.translationKey(), value);
            });
        return result;
    }

    private TranslationResourceResponse changeStatus(
        String key,
        UUID actorId,
        String reviewerName,
        String translationStatus,
        String verificationStatus,
        String comment
    ) {
        TranslationResourceResponse previous = resource(key);
        jdbcTemplate.update("""
            UPDATE auralife.translation_resources
            SET translation_status = ?, verification_status = ?, reviewer_id = ?,
                reviewer_name = ?, correction_comment = ?, last_updated_at = now(),
                updated_at = now()
            WHERE translation_key = ?
            """, translationStatus, verificationStatus, actorId, reviewerName, comment, key);
        recordHistory(key, actorId, reviewerName, verificationStatus,
            previous.verificationStatus(), verificationStatus, comment);
        return resource(key);
    }

    private void recordHistory(
        String key,
        UUID actorId,
        String reviewerName,
        String action,
        String previousStatus,
        String nextStatus,
        String comment
    ) {
        jdbcTemplate.update("""
            INSERT INTO auralife.translation_review_history(
                translation_key, reviewer_id, reviewer_name, action, comment,
                previous_status, next_status
            ) VALUES (?, ?, ?, ?, ?, ?, ?)
            """, key, actorId, reviewerName, action, comment, previousStatus, nextStatus);
    }

    private List<TranslationResourceResponse> resources() {
        return jdbcTemplate.query("""
            SELECT translation_key, english_source, translations, module_name,
                translation_status, verification_status, reviewer_id, reviewer_name,
                correction_comment, last_updated_at
            FROM auralife.translation_resources
            ORDER BY module_name, translation_key
            """, (rs, row) -> new TranslationResourceResponse(
            rs.getString("translation_key"), rs.getString("english_source"),
            readMap(rs.getString("translations")), rs.getString("module_name"),
            rs.getString("translation_status"), rs.getString("verification_status"),
            rs.getObject("reviewer_id", UUID.class), rs.getString("reviewer_name"),
            rs.getString("correction_comment"), rs.getObject("last_updated_at", Instant.class)
        ));
    }

    private TranslationResourceResponse resource(String key) {
        List<TranslationResourceResponse> matches = jdbcTemplate.query("""
            SELECT translation_key, english_source, translations, module_name,
                translation_status, verification_status, reviewer_id, reviewer_name,
                correction_comment, last_updated_at
            FROM auralife.translation_resources WHERE translation_key = ?
            """, (rs, row) -> new TranslationResourceResponse(
            rs.getString("translation_key"), rs.getString("english_source"),
            readMap(rs.getString("translations")), rs.getString("module_name"),
            rs.getString("translation_status"), rs.getString("verification_status"),
            rs.getObject("reviewer_id", UUID.class), rs.getString("reviewer_name"),
            rs.getString("correction_comment"), rs.getObject("last_updated_at", Instant.class)
        ), key);
        if (matches.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "TRANSLATION_NOT_FOUND",
                "Translation resource was not found.");
        }
        return matches.get(0);
    }

    private void validateLocales(Map<String, String> translations) {
        translations.keySet().forEach(locale -> {
            if (!SUPPORTED_LOCALES.contains(locale)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_LOCALE",
                    "Unsupported translation locale: " + locale);
            }
        });
    }

    private void validatePlaceholders(String source, Map<String, String> translations) {
        Set<String> sourcePlaceholders = placeholders(source);
        translations.forEach((locale, translation) -> {
            if (!sourcePlaceholders.equals(placeholders(translation))) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PLACEHOLDERS",
                    "Placeholder set does not match the English source for locale " + locale + ".");
            }
        });
    }

    private List<String> qualityIssues(List<TranslationResourceResponse> resources) {
        List<String> issues = new ArrayList<>();
        List<TranslationGlossaryResponse> terms = glossary();
        resources.forEach(resource -> {
            if (blank(resource.englishSource())) {
                issues.add(resource.translationKey() + ": English source is empty.");
            }
            for (String locale : List.of("ta", "tx", "hi")) {
                String translation = resource.translations().get(locale);
                if (blank(translation)) {
                    issues.add(resource.translationKey() + ": " + locale + " translation is missing.");
                } else {
                    if (translation.equals(resource.englishSource())) {
                        issues.add(resource.translationKey() + ": " + locale
                            + " is untranslated English text.");
                    }
                    if (!placeholders(resource.englishSource()).equals(placeholders(translation))) {
                        issues.add(resource.translationKey() + ": " + locale
                            + " has invalid placeholders.");
                    }
                    if (BROKEN_UNICODE.matcher(translation).find()) {
                        issues.add(resource.translationKey() + ": " + locale
                            + " contains broken Unicode.");
                    }
                    if (translation.length() > 160 || resource.englishSource().length() > 160) {
                        issues.add(resource.translationKey() + ": UI overflow risk "
                            + "for " + locale + ".");
                    }
                    if (!formatTokens(resource.englishSource()).equals(formatTokens(translation))) {
                        issues.add(resource.translationKey() + ": " + locale
                            + " has inconsistent date or currency formatting.");
                    }
                    terms.forEach(term -> {
                        if (resource.englishSource().toLowerCase(Locale.ROOT)
                            .contains(term.englishTerm().toLowerCase(Locale.ROOT))) {
                            String approved = switch (locale) {
                                case "ta" -> term.tamilTerm();
                                case "hi" -> term.hindiTerm();
                                case "tx" -> term.tanglishTerm();
                                default -> term.englishTerm();
                            };
                            if (!blank(approved) && !translation.toLowerCase(Locale.ROOT)
                                .contains(approved.toLowerCase(Locale.ROOT))) {
                                issues.add(resource.translationKey() + ": " + locale
                                    + " uses inconsistent terminology for "
                                    + term.englishTerm() + ".");
                            }
                        }
                    });
                }
            }
        });
        return issues;
    }

    private static Set<String> placeholders(String text) {
        if (blank(text)) return Set.of();
        Set<String> values = new HashSet<>();
        Matcher matcher = PLACEHOLDER.matcher(text);
        while (matcher.find()) values.add(matcher.group());
        return values;
    }

    private static Set<String> formatTokens(String text) {
        if (blank(text)) return Set.of();
        Set<String> values = new HashSet<>();
        Matcher matcher = FORMATTING.matcher(text);
        while (matcher.find()) values.add(matcher.group());
        return values;
    }

    private static boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static double round(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static String normalizeLocale(String locale) {
        String normalized = locale == null ? "en" : locale.trim().toLowerCase(Locale.ROOT);
        if (!SUPPORTED_LOCALES.contains(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_LOCALE",
                "Unsupported translation locale.");
        }
        return normalized;
    }

    private String writeJson(Map<String, String> value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "TRANSLATION_JSON_ERROR",
                "Translation JSON could not be serialized.");
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> readMap(String json) {
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (JacksonException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "TRANSLATION_JSON_ERROR",
                "Translation JSON could not be read.");
        }
    }
}
