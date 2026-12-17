package com.auralife.api.service;

import com.auralife.api.dto.VoiceTranscriptionResponse;
import com.auralife.api.exception.ApiException;
import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.JsonNode;

@Service
public class LocalWhisperTranscriptionService {
    private static final Logger LOGGER = LoggerFactory.getLogger(LocalWhisperTranscriptionService.class);
    private static final Set<String> ALLOWED_MEDIA_TYPES = Set.of(
        "audio/webm", "audio/ogg", "audio/wav", "audio/x-wav", "audio/mp4", "audio/mpeg"
    );

    private final RestClient client;
    private final boolean enabled;
    private final long maxAudioBytes;

    public LocalWhisperTranscriptionService(
        RestClient.Builder builder,
        @Value("${app.voice.whisper-enabled:false}") boolean enabled,
        @Value("${app.voice.whisper-base-url:http://127.0.0.1:8178}") String baseUrl,
        @Value("${app.voice.whisper-max-audio-bytes:8388608}") long maxAudioBytes,
        @Value("${app.voice.whisper-timeout:PT90S}") Duration timeout
    ) {
        if (enabled) LocalAiEndpoint.requireLoopbackHttp(baseUrl);
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(timeout).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);
        this.client = builder.clone()
            .baseUrl(baseUrl)
            .requestFactory(requestFactory)
            .build();
        this.enabled = enabled;
        this.maxAudioBytes = maxAudioBytes;
    }

    public VoiceTranscriptionResponse transcribe(MultipartFile audio) {
        return transcribe(audio, null);
    }

    public VoiceTranscriptionResponse transcribe(MultipartFile audio, String language) {
        if (!enabled) {
            throw new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "LOCAL_WHISPER_DISABLED",
                "Local Whisper is not enabled on this server."
            );
        }
        if (audio == null || audio.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VOICE_AUDIO_REQUIRED", "Record audio before transcription.");
        }
        if (audio.getSize() > maxAudioBytes) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE, "VOICE_AUDIO_TOO_LARGE", "The voice recording is too large.");
        }
        String mediaType = audio.getContentType() == null
            ? ""
            : audio.getContentType().split(";", 2)[0].trim().toLowerCase();
        if (!ALLOWED_MEDIA_TYPES.contains(mediaType)) {
            throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "VOICE_AUDIO_TYPE_UNSUPPORTED", "Use a supported audio recording.");
        }

        try {
            byte[] data = audio.getBytes();
            if (!hasSupportedAudioSignature(mediaType, data)) {
                throw new ApiException(
                    HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "VOICE_AUDIO_TYPE_UNSUPPORTED",
                    "Use a valid supported audio recording."
                );
            }
            ByteArrayResource resource = new ByteArrayResource(data) {
                @Override
                public String getFilename() {
                    return switch (mediaType) {
                        case "audio/webm" -> "voice-recording.webm";
                        case "audio/ogg" -> "voice-recording.ogg";
                        case "audio/wav", "audio/x-wav" -> "voice-recording.wav";
                        case "audio/mp4" -> "voice-recording.mp4";
                        default -> "voice-recording.mp3";
                    };
                }
            };
            HttpHeaders fileHeaders = new HttpHeaders();
            fileHeaders.setContentType(MediaType.parseMediaType(mediaType));
            MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
            form.add("file", new HttpEntity<>(resource, fileHeaders));
            form.add("response_format", "json");
            form.add("temperature", "0.0");
            if (language != null && !language.isBlank()) form.add("language", language);

            JsonNode result = client.post()
                .uri("/inference")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .retrieve()
                .body(JsonNode.class);
            String transcript = result == null ? "" : result.path("text").asString("").trim();
            if (transcript.isBlank()) {
                throw new ApiException(
                    HttpStatus.UNPROCESSABLE_CONTENT,
                    "VOICE_TRANSCRIPTION_EMPTY",
                    "No speech was recognized. Try again or enter the details manually."
                );
            }
            return new VoiceTranscriptionResponse(transcript, "WHISPER_CPP");
        } catch (IOException exception) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "VOICE_AUDIO_UNREADABLE",
                "The voice recording could not be read. Try recording it again."
            );
        } catch (RestClientException exception) {
            LOGGER.warn(
                "Local Whisper transcription failed ({})",
                exception.getClass().getSimpleName()
            );
            throw new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "LOCAL_WHISPER_UNAVAILABLE",
                "Local Whisper is unavailable. Use browser speech recognition or enter the details manually."
            );
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void validateRecording(String mediaType, byte[] data) {
        if (mediaType == null || !ALLOWED_MEDIA_TYPES.contains(mediaType.split(";", 2)[0].trim().toLowerCase())
                || data == null || data.length < 12 || !hasSupportedAudioSignature(mediaType.split(";", 2)[0].trim().toLowerCase(), data)) {
            throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "VOICE_AUDIO_TYPE_UNSUPPORTED", "Use a valid WebM, OGG, WAV, MP4 or MP3 audio recording.");
        }
    }

    private boolean hasSupportedAudioSignature(String mediaType, byte[] data) {
        if (data.length < 12) return false;
        return switch (mediaType) {
            case "audio/webm" -> data[0] == 0x1A && data[1] == 0x45 && data[2] == (byte) 0xDF && data[3] == (byte) 0xA3;
            case "audio/ogg" -> data[0] == 'O' && data[1] == 'g' && data[2] == 'g' && data[3] == 'S';
            case "audio/wav", "audio/x-wav" -> data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'A' && data[10] == 'V' && data[11] == 'E';
            case "audio/mp4" -> data[4] == 'f' && data[5] == 't' && data[6] == 'y' && data[7] == 'p';
            case "audio/mpeg" -> (data[0] == 'I' && data[1] == 'D' && data[2] == '3')
                || ((data[0] & 0xFF) == 0xFF && (data[1] & 0xE0) == 0xE0);
            default -> false;
        };
    }
}
