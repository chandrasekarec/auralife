package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

class DualPdfReportRendererTests {
    private final DualPdfReportRenderer renderer = new DualPdfReportRenderer();

    @Test
    void customerReportProducesValidMultiPagePdf() throws Exception {
        byte[] pdf = renderer.renderCustomer(source(), metadata());
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertTrue(document.getNumberOfPages() >= 3);
        }
    }

    @Test
    void customerReportExcludesPractitionerObservations() throws Exception {
        byte[] pdf = renderer.renderCustomer(source(), metadata());
        try (PDDocument document = Loader.loadPDF(pdf)) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Felt calmer"));
            assertFalse(text.contains("Calm and attentive throughout."));
        }
    }

    @Test
    void internalReportProducesValidConfidentialPdf() throws Exception {
        byte[] pdf = renderer.renderInternal(source(20), metadata());
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertTrue(document.getNumberOfPages() >= 4);
        }
    }

    private Map<String, Object> source() {
        return source(1);
    }

    private Map<String, Object> source(int sessionCount) {
        Map<String, Object> assessment = Map.of(
            "id", UUID.randomUUID(),
            "status", "APPROVED",
            "payload", Map.of(
                "primaryConcern", "Sleep quality and daily stress",
                "reportedSymptoms", "நிறைவற்ற தூக்கம் மற்றும் மன அழுத்தம்",
                "clientExpectations", "A calmer routine",
                "initialPractitionerObservations", "The client reports a regular schedule."
            )
        );
        Map<String, Object> progress = Map.of(
            "id", UUID.randomUUID(),
            "status", "APPROVED",
            "payload", Map.of(
                "overallProgressSummary", "The client reports a steadier routine.",
                "changesReported", "Improved sleep pattern"
            )
        );
        List<Map<String, Object>> sessions = new java.util.ArrayList<>();
        List<Map<String, Object>> sessionOptions = new java.util.ArrayList<>();
        for (int index = 1; index <= sessionCount; index++) {
            UUID sessionId = UUID.randomUUID();
            sessions.add(Map.of(
                "id", UUID.randomUUID(),
                "therapySessionId", sessionId,
                "status", "APPROVED",
                "payload", Map.of(
                    "conditionBefore", "Restlessness",
                    "practitionerObservations", "Calm and attentive throughout.",
                    "healingActivities", "Guided relaxation",
                    "clientFeedbackAfter", "Felt calmer",
                    "recommendations", "Continue a gentle evening routine."
                )
            ));
            sessionOptions.add(Map.of(
                "sessionId", sessionId,
                "sessionNumber", index,
                "sessionDate", "2026-01-" + String.format("%02d", index),
                "status", "COMPLETED",
                "healerName", "Meenakshi Sundar"
            ));
        }
        return Map.of(
            "case", Map.of(
                "customerName", "Customer Example",
                "customerId", UUID.randomUUID(),
                "caseRef", "CASE-TEST-001",
                "caseTitle", "Wellness Journey",
                "startDate", "2026-01-01",
                "healerName", "Meenakshi Sundar",
                "healerDesignation", "Senior Healing Practitioner",
                "primaryConcern", "Sleep quality"
            ),
            "assessment", assessment,
            "progress", progress,
            "sessions", sessions,
            "sessionOptions", sessionOptions,
            "followUps", List.of(),
            "statusHistory", List.of(),
            "auditHistory", List.of()
        );
    }

    private Map<String, Object> metadata() {
        return Map.of(
            "documentVersion", "v1",
            "generatedAt", OffsetDateTime.now(),
            "status", "DRAFT",
            "generatedByEmail", "practitioner@example.com",
            "submittedByEmail", "",
            "reviewedByEmail", "",
            "approvedByEmail", "",
            "reviewComments", ""
        );
    }
}
