package com.auralife.api.service;

import com.auralife.api.dto.AdminProgramResponse;
import com.auralife.api.dto.ProgramTranslationInput;
import com.auralife.api.dto.ProgramUpsertRequest;
import com.auralife.api.dto.PublicProgramResponse;
import com.auralife.api.entity.Program;
import com.auralife.api.entity.ProgramTranslation;
import com.auralife.api.entity.SessionType;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.ProgramRepository;
import com.auralife.api.repository.ProgramTranslationRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProgramService {
    private static final Set<String> SUPPORTED_LOCALES = Set.of("en", "ta", "ta-latn", "tanglish");

    private final ProgramRepository programRepository;
    private final ProgramTranslationRepository translationRepository;

    public ProgramService(ProgramRepository programRepository, ProgramTranslationRepository translationRepository) {
        this.programRepository = programRepository;
        this.translationRepository = translationRepository;
    }

    @Transactional(readOnly = true)
    public List<PublicProgramResponse> listPublished(String locale) {
        String normalizedLocale = normalizeLocale(locale);
        List<PublicProgramResponse> results = new ArrayList<>();
        for (Program program : programRepository.findByActiveTrueAndPublishedTrueOrderBySlugAsc()) {
            translationRepository.findByIdProgramIdAndIdLocale(program.getId(), normalizedLocale)
                .or(() -> translationRepository.findByIdProgramIdAndIdLocale(program.getId(), "en"))
                .ifPresent(translation -> results.add(PublicProgramResponse.from(program, translation)));
        }
        return List.copyOf(results);
    }

    @Transactional(readOnly = true)
    public PublicProgramResponse getPublished(String slug, String locale) {
        String normalizedLocale = normalizeLocale(locale);
        Program program = programRepository.findBySlugAndActiveTrueAndPublishedTrue(slug)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PROGRAM_NOT_FOUND", "Published program was not found."));
        ProgramTranslation translation = translationRepository.findByIdProgramIdAndIdLocale(program.getId(), normalizedLocale)
            .or(() -> translationRepository.findByIdProgramIdAndIdLocale(program.getId(), "en"))
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND,
                "PROGRAM_TRANSLATION_NOT_FOUND",
                "The program does not have content in the requested language."
            ));
        return PublicProgramResponse.from(program, translation);
    }

    @Transactional(readOnly = true)
    public List<AdminProgramResponse> listAll() {
        return programRepository.findAllByOrderBySlugAsc().stream().map(this::toAdminResponse).toList();
    }

    @Transactional
    public AdminProgramResponse create(ProgramUpsertRequest request) {
        validateRequest(request);
        if (programRepository.existsBySlug(request.slug())) {
            throw new ApiException(HttpStatus.CONFLICT, "PROGRAM_SLUG_EXISTS", "A program with this slug already exists.");
        }
        Program program = new Program(request.slug());
        updateFields(program, request);
        program = programRepository.saveAndFlush(program);
        replaceTranslations(program, request.translations());
        return toAdminResponse(program);
    }

    @Transactional
    public AdminProgramResponse update(UUID programId, ProgramUpsertRequest request) {
        validateRequest(request);
        Program program = programRepository.findById(programId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PROGRAM_NOT_FOUND", "Program was not found."));
        if (programRepository.existsBySlugAndIdNot(request.slug(), programId)) {
            throw new ApiException(HttpStatus.CONFLICT, "PROGRAM_SLUG_EXISTS", "A program with this slug already exists.");
        }
        updateFields(program, request);
        programRepository.saveAndFlush(program);
        replaceTranslations(program, request.translations());
        return toAdminResponse(program);
    }

    private void validateRequest(ProgramUpsertRequest request) {
        if ((request.priceAmount() == null) != (request.currency() == null)) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "INVALID_PRICE_CONFIGURATION",
                "Set both priceAmount and currency, or leave both unset."
            );
        }
        request.translations().keySet().forEach(this::normalizeLocale);
        if (request.published() && !request.translations().containsKey("en")) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "ENGLISH_TRANSLATION_REQUIRED",
                "An English translation is required before publishing a program."
            );
        }
    }

    private String normalizeLocale(String locale) {
        String normalized = locale == null ? "en" : locale.trim().toLowerCase(Locale.ROOT);
        if (!SUPPORTED_LOCALES.contains(normalized)) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "UNSUPPORTED_LOCALE",
                "Supported locales are en, ta, ta-Latn, and tanglish."
            );
        }
        return normalized;
    }

    private void updateFields(Program program, ProgramUpsertRequest request) {
        program.setSlug(request.slug());
        program.setPriceAmount(request.priceAmount());
        program.setCurrency(request.currency());
        program.setSessionCount(request.sessionCount());
        program.setSessionDurationMinutes(request.sessionDurationMinutes());
        program.setActive(request.active());
        program.setPublished(request.published());
        Set<SessionType> sessionTypes = program.getSessionTypes();
        sessionTypes.clear();
        sessionTypes.addAll(request.sessionTypes());
    }

    private void replaceTranslations(Program program, Map<String, ProgramTranslationInput> translations) {
        translationRepository.deleteByProgramId(program.getId());
        translations.forEach((locale, input) -> translationRepository.save(new ProgramTranslation(
            program,
            normalizeLocale(locale),
            input.title().trim(),
            input.description().trim(),
            input.intendedAudience() == null ? null : input.intendedAudience().trim(),
            input.objectives(),
            input.sessionProcess()
        )));
    }

    private AdminProgramResponse toAdminResponse(Program program) {
        List<ProgramTranslation> translations = translationRepository.findByIdProgramId(program.getId());
        return AdminProgramResponse.from(program, translations);
    }
}
