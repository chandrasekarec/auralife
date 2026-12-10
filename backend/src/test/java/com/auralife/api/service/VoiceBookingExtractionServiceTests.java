package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.auralife.api.dto.PublicProgramResponse;
import com.auralife.api.dto.VoiceBookingExtractionRequest;
import com.auralife.api.dto.VoiceBookingExtractionResponse;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class VoiceBookingExtractionServiceTests {
    private final ProgramService programService = mock(ProgramService.class);
    private final LocalVoiceFieldExtractor localVoiceFieldExtractor =
        (transcript, locale, currentFields, followUpField, programs) -> Optional.empty();
    private final VoiceBookingExtractionService service =
        new VoiceBookingExtractionService(programService, localVoiceFieldExtractor);

    @Test
    void extractsEnglishBookingDetailsWithoutConsentOrSubmission() {
        when(programService.listPublished("en")).thenReturn(List.of(program(
            "chakra-balance", "Chakra Balance"
        )));

        VoiceBookingExtractionResponse result = service.extract(new VoiceBookingExtractionRequest(
            "My name is Mira Patel, mobile number is +91 9876543210, email is mira@example.com, "
                + "city is Chennai, country is India, Chakra Balance, online, 2027-05-12 at 10:00 AM",
            "en"
        ));

        assertEquals("Mira Patel", result.fullName());
        assertEquals("+91", result.countryCode());
        assertEquals("9876543210", result.phone());
        assertEquals("mira@example.com", result.email());
        assertEquals("Chennai", result.city());
        assertEquals("India", result.country());
        assertEquals("chakra-balance", result.programSlug());
        assertEquals("ONLINE", result.sessionType());
        assertEquals("2027-05-12", result.date());
        assertEquals("10:00 AM", result.time());
    }

    @Test
    void extractsTamilLabelsSpokenDigitsAndLocalizedTime() {
        when(programService.listPublished("ta")).thenReturn(List.of());

        VoiceBookingExtractionResponse result = service.extract(new VoiceBookingExtractionRequest(
            "என் பெயர் அருண் தொலைபேசி எண் ஒன்பது எட்டு ஏழு ஆறு ஐந்து நான்கு மூன்று இரண்டு ஒன்று பூஜ்ஜியம் "
                + "நகரம் சென்னை நாடு இந்தியா ஆன்லைன் 12/05/2027 காலை 10:00",
            "ta"
        ));

        assertEquals("அருண்", result.fullName());
        assertEquals("+91", result.countryCode());
        assertEquals("9876543210", result.phone());
        assertEquals("சென்னை", result.city());
        assertEquals("இந்தியா", result.country());
        assertEquals("ONLINE", result.sessionType());
        assertEquals("2027-05-12", result.date());
        assertEquals("10:00 AM", result.time());
    }

    @Test
    void ignoresUnrecognizedAndInvalidScheduleDetails() {
        when(programService.listPublished("en")).thenReturn(List.of());

        VoiceBookingExtractionResponse result = service.extract(new VoiceBookingExtractionRequest(
            "Please call me sometime next week at 25:90, maybe on 31/02/2027",
            "en"
        ));

        assertNull(result.fullName());
        assertNull(result.phone());
        assertNull(result.date());
        assertNull(result.time());
        assertEquals(List.of(), result.extractedFields());
    }

    @Test
    void extractsNameWhenSpeechRecognitionReturnsLabelAndValueWithoutIs() {
        when(programService.listPublished("en")).thenReturn(List.of());

        VoiceBookingExtractionResponse result = service.extract(new VoiceBookingExtractionRequest(
            "Name. Test phone number.",
            "en"
        ));

        assertEquals("Test", result.fullName());
        assertNull(result.phone());
        assertEquals(List.of("fullName"), result.extractedFields());
    }

    @Test
    void extractsFieldsFromTheRecognizedVoiceBookingTranscript() {
        when(programService.listPublished("en")).thenReturn(List.of());

        VoiceBookingExtractionResponse result = service.extract(new VoiceBookingExtractionRequest(
            "Name Ramkumar. Number 1234567890. Test ram@gmail.com. City, Bangalore. Country, India. "
                + "Program anything. Date. 7 December 2030. Time. 2:30 PM.",
            "en"
        ));

        assertEquals("Ramkumar", result.fullName());
        assertEquals("+91", result.countryCode());
        assertEquals("1234567890", result.phone());
        assertEquals("ram@gmail.com", result.email());
        assertEquals("Bangalore", result.city());
        assertEquals("India", result.country());
        assertNull(result.programSlug());
        assertNull(result.sessionType());
        assertEquals("2030-12-07", result.date());
        assertEquals("2:30 PM", result.time());
    }

    @Test
    void matchesTheSpokenDiabetesProgramAliasAndOnlineFormat() {
        when(programService.listPublished("en")).thenReturn(List.of(program(
            "diabetes", "Diabetes Wellbeing"
        )));

        VoiceBookingExtractionResponse result = service.extract(new VoiceBookingExtractionRequest(
            "Programme. Diabetics Wellbeing. Session format online.",
            "en"
        ));

        assertEquals("diabetes", result.programSlug());
        assertEquals("ONLINE", result.sessionType());
    }

    @Test
    void asksForTheFirstMissingRequiredBookingField() {
        when(programService.listPublished("en")).thenReturn(List.of());

        VoiceBookingExtractionResponse result = service.extract(new VoiceBookingExtractionRequest(
            "My name is Mira",
            "en"
        ));

        assertEquals("phone", result.followUpField());
    }

    @Test
    void extractsAnUnlabelledAnswerToThePendingFollowUpWithoutOllama() {
        when(programService.listPublished("en")).thenReturn(List.of());

        VoiceBookingExtractionResponse result = service.extract(new VoiceBookingExtractionRequest(
            "Mira Patel", "en", Map.of(), "fullName"
        ));

        assertEquals("Mira Patel", result.fullName());
        assertEquals("phone", result.followUpField());
        assertEquals("RULES", result.provider());
    }

    @Test
    void rejectsUnpublishedAndAmbiguousAiValues() {
        when(programService.listPublished("en")).thenReturn(List.of(program(
            "diabetes", "Diabetes Wellbeing"
        )));
        LocalVoiceFieldExtractor extractor = (transcript, locale, currentFields, followUpField, programs) ->
            Optional.of(new LocalVoiceFieldExtractor.Candidate(
                "Mira Patel", "+91", "9876543210", "not-an-email", "Chennai", "India",
                "unpublished-program", "ONLINE", "2020-01-01", "8:00 PM", List.of("programSlug")
            ));

        VoiceBookingExtractionResponse result = new VoiceBookingExtractionService(programService, extractor)
            .extract(new VoiceBookingExtractionRequest("Details were spoken.", "en"));

        assertNull(result.email());
        assertNull(result.programSlug());
        assertNull(result.date());
        assertNull(result.time());
        assertEquals("programSlug", result.followUpField());
        assertEquals("OLLAMA", result.provider());
    }

    private static PublicProgramResponse program(String slug, String title) {
        return new PublicProgramResponse(
            slug, "en", title, "", null, List.of(), List.of(), null, null, null, null, List.of("ONLINE")
        );
    }
}
