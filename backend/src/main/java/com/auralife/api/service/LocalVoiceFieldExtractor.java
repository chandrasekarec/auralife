package com.auralife.api.service;

import com.auralife.api.dto.PublicProgramResponse;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface LocalVoiceFieldExtractor {
    Optional<Candidate> extract(
        String transcript,
        String locale,
        Map<String, String> currentFields,
        String followUpField,
        List<PublicProgramResponse> programs
    );

    record Candidate(
        String fullName,
        String countryCode,
        String phone,
        String email,
        String city,
        String country,
        String programSlug,
        String sessionType,
        String date,
        String time,
        List<String> ambiguousFields
    ) {
    }
}
