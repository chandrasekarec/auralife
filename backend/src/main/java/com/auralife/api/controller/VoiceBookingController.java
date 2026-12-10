package com.auralife.api.controller;

import com.auralife.api.dto.VoiceBookingExtractionRequest;
import com.auralife.api.dto.VoiceBookingExtractionResponse;
import com.auralife.api.dto.VoiceTranscriptionResponse;
import com.auralife.api.service.VoiceBookingExtractionService;
import com.auralife.api.service.LocalWhisperTranscriptionService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/appointments")
public class VoiceBookingController {
    private final VoiceBookingExtractionService extractionService;
    private final LocalWhisperTranscriptionService transcriptionService;

    public VoiceBookingController(
        VoiceBookingExtractionService extractionService,
        LocalWhisperTranscriptionService transcriptionService
    ) {
        this.extractionService = extractionService;
        this.transcriptionService = transcriptionService;
    }

    @PostMapping("/voice-extract")
    public VoiceBookingExtractionResponse extractBookingFields(
        @Valid @RequestBody VoiceBookingExtractionRequest request
    ) {
        return extractionService.extract(request);
    }

    @PostMapping(value = "/voice-transcribe", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public VoiceTranscriptionResponse transcribeLocally(@RequestPart("audio") MultipartFile audio) {
        return transcriptionService.transcribe(audio);
    }
}
