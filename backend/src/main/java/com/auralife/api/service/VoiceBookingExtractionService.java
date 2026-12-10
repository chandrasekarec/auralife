package com.auralife.api.service;

import com.auralife.api.dto.PublicProgramResponse;
import com.auralife.api.dto.VoiceBookingExtractionRequest;
import com.auralife.api.dto.VoiceBookingExtractionResponse;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class VoiceBookingExtractionService {
    private static final Pattern NAME = Pattern.compile(
        "(?iu)(?:my\\s+name\\s+is|name\\s+is|i\\s+am|i'm|name(?:\\s*[:.,-])?|"
            + "என்\\s+பெயர்|என்னுடைய\\s+பெயர்|பெயர்(?:\\s*[:.,-])?)\\s*([^,.;\\n]+)"
    );
    private static final Pattern PHONE = Pattern.compile(
        "(?iu)(?:phone(?:\\s+number)?|mobile(?:\\s+number)?|telephone(?:\\s+number)?|number|"
            + "தொலைபேசி(?:\\s+எண்)?|கைபேசி(?:\\s+எண்)?|மொபைல்(?:\\s+எண்)?)"
            + "\\s*(?:(?:number|is|:|=|எண்)\\s*)?([^,.;\\n]+)"
    );
    private static final Pattern COUNTRY_CODE = Pattern.compile(
        "(?iu)(?:country\\s+code|dialing\\s+code|நாட்டுக்\\s+குறியீடு)\\s*(?:(?:is|:|=)\\s*)?(\\+\\s*\\d{1,3})"
    );
    private static final Pattern EMAIL = Pattern.compile(
        "(?iu)[\\p{L}\\p{N}.!#$%&'*+/=?^_`{|}~-]+@[\\p{L}\\p{N}](?:[\\p{L}\\p{N}-]{0,61}[\\p{L}\\p{N}])?(?:\\.[\\p{L}]{2,})+"
    );
    private static final Pattern CITY = Pattern.compile(
        "(?iu)(?:city|நகரம்)\\s*(?:(?:is|:|=|,)\\s*)?([^,.;\\n]+)"
    );
    private static final Pattern COUNTRY = Pattern.compile(
        "(?iu)(?:country|நாடு)\\s*(?:(?:is|:|=|,)\\s*)?([^,.;\\n]+)"
    );
    private static final Pattern NEXT_FIELD = Pattern.compile(
        "(?iu)\\s+(?:and\\s+)?(?:my\\s+)?(?:name|phone|mobile|telephone|email|city|country|"
            + "program|session|format|date|time)(?:\\s+number)?(?:\\s+code)?(?:\\s+is)?\\s+|"
            + "\\s+(?:என்\\s+பெயர்|தொலைபேசி(?:\\s+எண்)?|கைபேசி(?:\\s+எண்)?|மொபைல்(?:\\s+எண்)?|"
            + "மின்னஞ்சல்|நகரம்|நாடு|தேதி|நேரம்)\\s*|"
            + "\\s+(?:online|remote|distance|in\\s+person|in-person|onsite|ஆன்லைன்|இணையவழி|"
            + "தொலைநிலை|தொலைவழி|நேரில்|நேரடி)(?:\\s|$)"
    );
    private static final Pattern ISO_DATE = Pattern.compile("(?<!\\d)(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})(?!\\d)");
    private static final Pattern NUMERIC_DATE = Pattern.compile("(?<!\\d)(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4})(?!\\d)");
    private static final Pattern TEXT_DATE = Pattern.compile(
        "(?iu)(?<!\\d)(\\d{1,2})(?:st|nd|rd|th)?\\s+"
            + "(January|February|March|April|May|June|July|August|September|October|November|December)"
            + "\\s+(\\d{4})(?!\\d)"
    );
    private static final Pattern TIME = Pattern.compile(
        "(?iu)(?<!\\d)(\\d{1,2})(?::(\\d{2}))?\\s*(a\\.?m\\.?|p\\.?m\\.?|காலை|மாலை|இரவு)?(?!\\d)"
    );
    private static final Map<String, String> SPOKEN_DIGITS = Map.ofEntries(
        Map.entry("zero", "0"), Map.entry("oh", "0"), Map.entry("one", "1"), Map.entry("two", "2"),
        Map.entry("three", "3"), Map.entry("four", "4"), Map.entry("five", "5"), Map.entry("six", "6"),
        Map.entry("seven", "7"), Map.entry("eight", "8"), Map.entry("nine", "9"),
        Map.entry("பூஜ்ஜியம்", "0"), Map.entry("ஒன்று", "1"), Map.entry("இரண்டு", "2"),
        Map.entry("மூன்று", "3"), Map.entry("நான்கு", "4"), Map.entry("ஐந்து", "5"),
        Map.entry("ஆறு", "6"), Map.entry("ஏழு", "7"), Map.entry("எட்டு", "8"), Map.entry("ஒன்பது", "9")
    );
    private static final Map<String, String> COUNTRY_CODES = Map.ofEntries(
        Map.entry("india", "+91"), Map.entry("இந்தியா", "+91"),
        Map.entry("united states", "+1"), Map.entry("usa", "+1"), Map.entry("canada", "+1"),
        Map.entry("united kingdom", "+44"), Map.entry("uk", "+44"),
        Map.entry("australia", "+61"), Map.entry("singapore", "+65"), Map.entry("united arab emirates", "+971"),
        Map.entry("sri lanka", "+94"), Map.entry("இந்திய", "+91")
    );
    private static final List<String> SUPPORTED_TIMES = List.of(
        "9:00 AM", "10:00 AM", "11:00 AM", "1:00 PM", "2:30 PM", "4:00 PM", "5:00 PM"
    );
    private static final Map<String, List<String>> PROGRAM_ALIASES = Map.of(
        "diabetes", List.of("diabetics wellbeing")
    );
    private static final List<String> FIELD_NAMES = List.of(
        "fullName", "countryCode", "phone", "email", "city", "country",
        "programSlug", "sessionType", "date", "time"
    );

    private final ProgramService programService;
    private final LocalVoiceFieldExtractor localVoiceFieldExtractor;

    public VoiceBookingExtractionService(
        ProgramService programService,
        LocalVoiceFieldExtractor localVoiceFieldExtractor
    ) {
        this.programService = programService;
        this.localVoiceFieldExtractor = localVoiceFieldExtractor;
    }

    public VoiceBookingExtractionResponse extract(VoiceBookingExtractionRequest request) {
        String transcript = normalizeDigits(request.transcript()).trim();
        List<PublicProgramResponse> programs = programService.listPublished(request.locale());
        Map<String, String> currentFields = sanitizeCurrentFields(request.currentFields());
        Optional<LocalVoiceFieldExtractor.Candidate> aiCandidate = localVoiceFieldExtractor.extract(
            transcript, request.locale(), currentFields, request.followUpField(), programs
        );
        LocalVoiceFieldExtractor.Candidate candidate = aiCandidate.orElse(null);
        LocalVoiceFieldExtractor.Candidate followUpAnswer = followUpCandidate(
            request.followUpField(), transcript, programs
        );
        candidate = mergeFollowUpAnswer(candidate, followUpAnswer, request.followUpField());
        return buildResponse(
            transcript,
            programs,
            currentFields,
            candidate,
            aiCandidate.isPresent() ? "OLLAMA" : "RULES"
        );
    }

    private static LocalVoiceFieldExtractor.Candidate followUpCandidate(
        String followUpField,
        String transcript,
        List<PublicProgramResponse> programs
    ) {
        if (followUpField == null) return null;
        String directAnswer = clean(transcript);
        String fullName = null;
        String countryCode = null;
        String phone = null;
        String email = null;
        String city = null;
        String country = null;
        String programSlug = null;
        String sessionType = null;
        String date = null;
        String time = null;
        switch (followUpField) {
            case "fullName" -> fullName = firstValid(clean(value(NAME, transcript)), directAnswer);
            case "countryCode" -> {
                Matcher code = Pattern.compile("^\\+?([1-9]\\d{0,3})$").matcher(directAnswer == null ? "" : directAnswer);
                countryCode = code.matches()
                    ? "+" + code.group(1)
                    : COUNTRY_CODES.get(normalizeForMatch(directAnswer));
            }
            case "phone" -> phone = firstValid(clean(value(PHONE, transcript)), directAnswer);
            case "email" -> email = firstValid(value(EMAIL, transcript), directAnswer);
            case "city" -> city = firstValid(clean(value(CITY, transcript)), directAnswer);
            case "country" -> country = firstValid(clean(value(COUNTRY, transcript)), directAnswer);
            case "programSlug" -> programSlug = findProgram(transcript, programs);
            case "sessionType" -> sessionType = findSessionType(transcript);
            case "date" -> date = findDate(transcript);
            case "time" -> time = findTime(transcript);
            default -> {
                return null;
            }
        }
        return new LocalVoiceFieldExtractor.Candidate(
            fullName, countryCode, phone, email, city, country,
            programSlug, sessionType, date, time, List.of()
        );
    }

    private static LocalVoiceFieldExtractor.Candidate mergeFollowUpAnswer(
        LocalVoiceFieldExtractor.Candidate candidate,
        LocalVoiceFieldExtractor.Candidate answer,
        String followUpField
    ) {
        if (answer == null || followUpField == null) return candidate;
        if (candidate == null) return answer;
        List<String> ambiguousFields = candidate.ambiguousFields() == null
            ? List.of()
            : candidate.ambiguousFields();
        if (ambiguousFields.contains(followUpField)) return candidate;
        return new LocalVoiceFieldExtractor.Candidate(
            choose(candidate.fullName(), answer.fullName(), "fullName", followUpField),
            choose(candidate.countryCode(), answer.countryCode(), "countryCode", followUpField),
            choose(candidate.phone(), answer.phone(), "phone", followUpField),
            choose(candidate.email(), answer.email(), "email", followUpField),
            choose(candidate.city(), answer.city(), "city", followUpField),
            choose(candidate.country(), answer.country(), "country", followUpField),
            choose(candidate.programSlug(), answer.programSlug(), "programSlug", followUpField),
            choose(candidate.sessionType(), answer.sessionType(), "sessionType", followUpField),
            choose(candidate.date(), answer.date(), "date", followUpField),
            choose(candidate.time(), answer.time(), "time", followUpField),
            ambiguousFields
        );
    }

    private static String choose(String current, String answer, String field, String followUpField) {
        return field.equals(followUpField) && (current == null || current.isBlank()) ? answer : current;
    }

    private VoiceBookingExtractionResponse buildResponse(
        String transcript,
        List<PublicProgramResponse> programs,
        Map<String, String> currentFields,
        LocalVoiceFieldExtractor.Candidate candidate,
        String provider
    ) {
        String currentCountry = currentFields.get("country");
        List<String> ambiguousFields = candidate == null || candidate.ambiguousFields() == null
            ? List.of()
            : candidate.ambiguousFields();
        String fullName = firstValid(
            ambiguousFields.contains("fullName") || candidate == null ? null : validText(candidate.fullName(), 120),
            ambiguousFields.contains("fullName") ? null : validText(clean(value(NAME, transcript)), 120)
        );
        String email = firstValid(
            ambiguousFields.contains("email") || candidate == null ? null : validEmail(candidate.email()),
            ambiguousFields.contains("email") ? null : validEmail(value(EMAIL, transcript))
        );
        String city = firstValid(
            ambiguousFields.contains("city") || candidate == null ? null : validText(candidate.city(), 100),
            ambiguousFields.contains("city") ? null : validText(clean(value(CITY, transcript)), 100)
        );
        String country = firstValid(
            ambiguousFields.contains("country") || candidate == null ? null : validText(candidate.country(), 100),
            ambiguousFields.contains("country") ? null : validText(clean(value(COUNTRY, transcript)), 100)
        );

        PhoneParts modelPhone = candidate == null
            ? new PhoneParts(null, null)
            : ambiguousFields.contains("phone") || ambiguousFields.contains("countryCode")
                ? new PhoneParts(null, null)
                : parsePhone(candidate.phone(), candidate.countryCode(), firstValid(country, currentCountry));
        PhoneParts rulesPhone = ambiguousFields.contains("phone")
            ? new PhoneParts(null, null)
            : parsePhone(
                value(PHONE, transcript),
                value(COUNTRY_CODE, transcript),
                firstValid(country, currentCountry)
            );
        PhoneParts currentPhone = parsePhone(
            currentFields.get("phone"),
            currentFields.get("countryCode"),
            currentCountry
        );
        String phone = firstValid(modelPhone.number(), rulesPhone.number(), currentPhone.number());
        String countryCode = firstValid(
            ambiguousFields.contains("countryCode") ? null
                : validCountryCode(candidate == null ? null : candidate.countryCode()),
            ambiguousFields.contains("countryCode") ? null : modelPhone.countryCode(),
            ambiguousFields.contains("countryCode") ? null : rulesPhone.countryCode(),
            currentPhone.countryCode()
        );

        String programSlug = firstValid(
            ambiguousFields.contains("programSlug") || candidate == null
                ? null
                : knownProgram(candidate.programSlug(), programs),
            ambiguousFields.contains("programSlug") ? null : findProgram(transcript, programs)
        );
        String effectiveProgram = firstValid(
            programSlug,
            knownProgram(currentFields.get("programSlug"), programs)
        );
        String sessionType = firstValid(
            ambiguousFields.contains("sessionType") || candidate == null
                ? null
                : validSessionType(candidate.sessionType()),
            ambiguousFields.contains("sessionType") ? null : findSessionType(transcript)
        );
        if (effectiveProgram != null && !supportsSessionType(effectiveProgram, sessionType, programs)) {
            sessionType = null;
        }
        if (sessionType == null) {
            sessionType = validSessionType(currentFields.get("sessionType"));
            if (effectiveProgram != null && !supportsSessionType(effectiveProgram, sessionType, programs)) {
                sessionType = null;
            }
        }

        String date = firstValid(
            ambiguousFields.contains("date") || candidate == null ? null : validBookingDate(candidate.date()),
            ambiguousFields.contains("date") ? null : validBookingDate(findDate(transcript))
        );
        if (date == null) date = validBookingDate(currentFields.get("date"));
        String time = firstValid(
            ambiguousFields.contains("time") || candidate == null ? null : validTime(candidate.time()),
            ambiguousFields.contains("time") ? null : validTime(findTime(transcript))
        );
        if (time == null) time = validTime(currentFields.get("time"));

        List<String> extractedFields = new ArrayList<>();
        addIfPresent(extractedFields, "fullName", fullName);
        addIfPresent(extractedFields, "countryCode", countryCode);
        addIfPresent(extractedFields, "phone", phone);
        addIfPresent(extractedFields, "email", email);
        addIfPresent(extractedFields, "city", city);
        addIfPresent(extractedFields, "country", country);
        addIfPresent(extractedFields, "programSlug", programSlug);
        addIfPresent(extractedFields, "sessionType", sessionType);
        addIfPresent(extractedFields, "date", date);
        addIfPresent(extractedFields, "time", time);

        String followUpField = findFollowUpField(
            ambiguousFields,
            firstValid(fullName, validText(currentFields.get("fullName"), 120)),
            countryCode,
            phone,
            effectiveProgram,
            sessionType,
            date,
            time
        );
        return new VoiceBookingExtractionResponse(
            fullName, countryCode, phone, email, city, country,
            programSlug, sessionType, date, time, List.copyOf(extractedFields), provider, followUpField
        );
    }

    private static Map<String, String> sanitizeCurrentFields(Map<String, String> currentFields) {
        Map<String, String> sanitized = new LinkedHashMap<>();
        for (String field : FIELD_NAMES) {
            String value = currentFields.get(field);
            if (value != null && value.length() <= 300 && value.chars().noneMatch(Character::isISOControl)) {
                sanitized.put(field, value.trim());
            }
        }
        return Map.copyOf(sanitized);
    }

    private static String findProgram(String transcript, List<PublicProgramResponse> programs) {
        String normalizedTranscript = normalizeForMatch(transcript);
        return programs.stream()
            .filter(program -> {
                String title = normalizeForMatch(program.title());
                if (title.length() < 3) return false;
                return normalizedTranscript.contains(title)
                    || PROGRAM_ALIASES.getOrDefault(program.slug(), List.of()).stream()
                        .map(VoiceBookingExtractionService::normalizeForMatch)
                        .anyMatch(normalizedTranscript::contains);
            })
            .max(Comparator.comparingInt(program -> normalizeForMatch(program.title()).length()))
            .map(PublicProgramResponse::slug)
            .orElse(null);
    }

    private static String validText(String value, int maxLength) {
        if (value == null) return null;
        String normalized = value.trim();
        return normalized.isBlank() || normalized.length() > maxLength
            || normalized.chars().anyMatch(Character::isISOControl)
                ? null
                : normalized;
    }

    private static String validEmail(String value) {
        String candidate = validText(value, 254);
        return candidate != null && EMAIL.matcher(candidate).matches() ? candidate : null;
    }

    private static String validCountryCode(String value) {
        return value != null && value.matches("\\+[1-9]\\d{0,3}") ? value : null;
    }

    private static String validSessionType(String value) {
        return value != null && List.of("ONLINE", "DISTANCE", "IN_PERSON").contains(value) ? value : null;
    }

    private static String validBookingDate(String value) {
        if (value == null) return null;
        try {
            LocalDate date = LocalDate.parse(value);
            return date.isBefore(LocalDate.now(ZoneId.of("Asia/Kolkata"))) ? null : date.toString();
        } catch (DateTimeException exception) {
            return null;
        }
    }

    private static String validTime(String value) {
        return value != null && SUPPORTED_TIMES.contains(value) ? value : null;
    }

    private static String knownProgram(String slug, List<PublicProgramResponse> programs) {
        if (slug == null) return null;
        return programs.stream().anyMatch(program -> program.slug().equals(slug)) ? slug : null;
    }

    private static boolean supportsSessionType(
        String programSlug,
        String sessionType,
        List<PublicProgramResponse> programs
    ) {
        if (programSlug == null || sessionType == null) return false;
        return programs.stream()
            .filter(program -> program.slug().equals(programSlug))
            .anyMatch(program -> program.sessionTypes().contains(sessionType));
    }

    private static String findFollowUpField(
        List<String> ambiguousFields,
        String fullName,
        String countryCode,
        String phone,
        String programSlug,
        String sessionType,
        String date,
        String time
    ) {
        for (String field : FIELD_NAMES) {
            if (ambiguousFields != null && ambiguousFields.contains(field)) return field;
        }
        if (fullName == null) return "fullName";
        if (phone == null) return "phone";
        if (countryCode == null) return "countryCode";
        if (programSlug == null) return "programSlug";
        if (sessionType == null) return "sessionType";
        if (date == null) return "date";
        if (time == null) return "time";
        return null;
    }

    private static String firstValid(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return null;
    }

    private static String findSessionType(String transcript) {
        String normalized = normalizeForMatch(transcript);
        if (containsAny(normalized, "online", "video call", "ஆன்லைன்", "இணையவழி")) return "ONLINE";
        if (containsAny(normalized, "distance", "remote", "தொலைநிலை", "தொலைவழி")) return "DISTANCE";
        if (containsAny(normalized, "in person", "in-person", "onsite", "நேரில்", "நேரடி")) return "IN_PERSON";
        return null;
    }

    private static String findDate(String transcript) {
        Matcher iso = ISO_DATE.matcher(transcript);
        if (iso.find()) return validDate(iso.group(1), iso.group(2), iso.group(3));

        Matcher numeric = NUMERIC_DATE.matcher(transcript);
        if (numeric.find()) {
            int first = Integer.parseInt(numeric.group(1));
            int second = Integer.parseInt(numeric.group(2));
            int year = Integer.parseInt(numeric.group(3));
            return first > 12
                ? validDate(String.valueOf(year), String.valueOf(second), String.valueOf(first))
                : second > 12
                    ? validDate(String.valueOf(year), String.valueOf(first), String.valueOf(second))
                    : validDate(String.valueOf(year), String.valueOf(second), String.valueOf(first));
        }

        Matcher text = TEXT_DATE.matcher(transcript);
        if (text.find()) {
            int month = Month.valueOf(text.group(2).toUpperCase(Locale.ROOT)).getValue();
            return validDate(text.group(3), String.valueOf(month), text.group(1));
        }
        return null;
    }

    private static String validDate(String year, String month, String day) {
        try {
            return LocalDate.of(Integer.parseInt(year), Integer.parseInt(month), Integer.parseInt(day)).toString();
        } catch (DateTimeException | NumberFormatException exception) {
            return null;
        }
    }

    private static String findTime(String transcript) {
        String withoutDates = ISO_DATE.matcher(transcript).replaceAll(" ");
        withoutDates = NUMERIC_DATE.matcher(withoutDates).replaceAll(" ");
        Matcher matcher = TIME.matcher(withoutDates);
        while (matcher.find()) {
            String marker = matcher.group(3) == null ? "" : matcher.group(3).replace(".", "").toLowerCase(Locale.ROOT);
            if (matcher.group(2) == null && marker.isEmpty()) continue;

            int hour = Integer.parseInt(matcher.group(1));
            int minute = matcher.group(2) == null ? 0 : Integer.parseInt(matcher.group(2));
            boolean afternoon = marker.startsWith("p") || marker.equals("மாலை") || marker.equals("இரவு");
            boolean morning = marker.startsWith("a") || marker.equals("காலை");
            if (hour < 1 || hour > 24 || minute > 59) continue;
            if (hour == 24 && minute == 0) {
                hour = 0;
            } else if (hour == 12) {
                afternoon = !morning;
                if (morning) hour = 0;
            } else if (hour < 12 && afternoon) {
                hour += 12;
            }

            int hour24 = hour;
            int normalizedHour = hour24 % 12 == 0 ? 12 : hour24 % 12;
            String normalized = String.format(
                Locale.ROOT, "%d:%02d %s", normalizedHour, minute, hour24 >= 12 ? "PM" : "AM"
            );
            if (SUPPORTED_TIMES.contains(normalized)) return normalized;
        }
        return null;
    }

    private static PhoneParts parsePhone(String rawPhone, String rawCountryCode, String country) {
        String phoneText = rawPhone == null ? "" : replaceSpokenDigits(rawPhone);
        String digits = phoneText.replaceAll("\\D", "");
        String countryCode = rawCountryCode == null ? null : rawCountryCode.replaceAll("[^+\\d]", "");
        if (countryCode == null && phoneText.stripLeading().startsWith("+")) {
            countryCode = inferCountryCode(digits);
        }
        if (countryCode == null && country != null) {
            countryCode = COUNTRY_CODES.get(normalizeForMatch(country));
        }
        if (countryCode != null && countryCode.startsWith("+") && digits.startsWith(countryCode.substring(1))) {
            digits = digits.substring(countryCode.length() - 1);
        }
        if (digits.length() < 6 || digits.length() > 14) return new PhoneParts(countryCode, null);
        return new PhoneParts(countryCode, digits);
    }

    private static String inferCountryCode(String digits) {
        if (digits.startsWith("1")) return "+1";
        if (digits.startsWith("44")) return "+44";
        if (digits.startsWith("61")) return "+61";
        if (digits.startsWith("65")) return "+65";
        if (digits.startsWith("91")) return "+91";
        if (digits.startsWith("94")) return "+94";
        if (digits.startsWith("971")) return "+971";
        if (digits.startsWith("880")) return "+880";
        return digits.isEmpty() ? null : "+" + digits.charAt(0);
    }

    private static String replaceSpokenDigits(String value) {
        String normalized = value.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> digit : SPOKEN_DIGITS.entrySet()) {
            String token = "(?<![\\p{L}\\p{N}])" + Pattern.quote(digit.getKey()) + "(?![\\p{L}\\p{N}])";
            normalized = normalized.replaceAll(token, digit.getValue());
        }
        return normalized;
    }

    private static String normalizeDigits(String value) {
        StringBuilder normalized = new StringBuilder();
        value.codePoints().forEach(codePoint -> {
            int digit = Character.digit(codePoint, 10);
            if (digit >= 0) {
                normalized.append((char) ('0' + digit));
            } else {
                normalized.appendCodePoint(codePoint);
            }
        });
        return normalized.toString();
    }

    private static String normalizeForMatch(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static String clean(String value) {
        if (value == null) return null;
        String cleaned = NEXT_FIELD.matcher(value).replaceFirst("").trim();
        return cleaned.isBlank() ? null : cleaned;
    }

    private static String value(Pattern pattern, String transcript) {
        Matcher matcher = pattern.matcher(transcript);
        if (!matcher.find()) return null;
        String value = matcher.groupCount() > 0 ? matcher.group(1) : matcher.group();
        Matcher nextField = NEXT_FIELD.matcher(value);
        if (nextField.find()) value = value.substring(0, nextField.start());
        return value.trim().isEmpty() ? null : value.trim();
    }

    private static boolean containsAny(String value, String... candidates) {
        for (String candidate : candidates) {
            if (value.contains(candidate)) return true;
        }
        return false;
    }

    private static void addIfPresent(List<String> fields, String field, String value) {
        if (value != null && !value.isBlank()) fields.add(field);
    }

    private record PhoneParts(String countryCode, String number) {
    }
}
