package com.auralife.api.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.util.Matrix;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class DualPdfReportRenderer {
    private static final float MARGIN = 48;
    private static final float PAGE_WIDTH = PDRectangle.A4.getWidth();
    private static final float PAGE_HEIGHT = PDRectangle.A4.getHeight();
    private static final float CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2);
    private static final float HEADER_Y = 798;
    private static final float[] GREEN = { 0.10f, 0.36f, 0.28f };
    private static final float[] GOLD = { 0.72f, 0.56f, 0.26f };
    private static final float[] INK = { 0.10f, 0.15f, 0.13f };
    private static final float[] MUTED = { 0.35f, 0.40f, 0.37f };
    private static final float[] PALE = { 0.92f, 0.96f, 0.94f };
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy");
    private static final DateTimeFormatter TIMESTAMP =
        DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm");

    public byte[] renderCustomer(Map<String, Object> data,
        Map<String, Object> metadata) {
        return render(data, metadata, false);
    }

    public byte[] renderInternal(Map<String, Object> data,
        Map<String, Object> metadata) {
        return render(data, metadata, true);
    }

    private byte[] render(Map<String, Object> data, Map<String, Object> metadata,
        boolean internal) {
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDFont font = loadFont(document);
            Layout layout = new Layout(document, font, internal, metadata);
            layout.cover(data);
            if (internal) layout.internal(data, metadata);
            else layout.customer(data, metadata);
            layout.finish();
            document.getDocumentInformation().setTitle(internal
                ? "AuraLife Internal Case Documentation Report"
                : "AuraLife Healing Journey Report");
            document.getDocumentInformation().setAuthor("AuraLife");
            document.getDocumentInformation().setSubject(internal
                ? "Confidential internal case documentation"
                : "Customer-facing wellness journey report");
            document.getDocumentInformation().setCreationDate(Calendar.getInstance());
            document.save(output);
            return output.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("The premium PDF report could not be generated.", ex);
        }
    }

    private PDFont loadFont(PDDocument document) throws IOException {
        ClassPathResource resource = new ClassPathResource("fonts/NotoSansTamil-Regular.ttf");
        try (InputStream stream = resource.getInputStream()) {
            return PDType0Font.load(document, stream, true);
        }
    }

    private static final class Layout {
        private final PDDocument document;
        private final PDFont font;
        private final boolean internal;
        private final Map<String, Object> metadata;
        private PDPage page;
        private PDPageContentStream stream;
        private float y;
        private int pageNumber;

        private Layout(PDDocument document, PDFont font, boolean internal,
            Map<String, Object> metadata) {
            this.document = document;
            this.font = font;
            this.internal = internal;
            this.metadata = metadata;
        }

        private void cover(Map<String, Object> data) throws IOException {
            newPage(true);
            setColor(GREEN);
            stream.addRect(0, 0, PAGE_WIDTH, PAGE_HEIGHT);
            stream.fill();
            setColor(GOLD);
            stream.addRect(0, 0, PAGE_WIDTH, 18);
            stream.fill();
            drawLogo(PAGE_WIDTH - 118, PAGE_HEIGHT - 92, 1.15f);
            text("AURALIFE", 54, PAGE_HEIGHT - 112, 13, GOLD);
            text(internal ? "INTERNAL CASE DOCUMENTATION" : "HEALING JOURNEY REPORT",
                54, PAGE_HEIGHT - 210, 28, new float[] { 1f, 1f, 1f });
            text(internal
                    ? "Confidential practitioner documentation"
                    : "A clear, caring view of your wellness journey",
                54, PAGE_HEIGHT - 248, 13, new float[] { 0.82f, 0.90f, 0.86f });
            Map<String, Object> caseData = map(data.get("case"));
            text(value(caseData.get("customerName"), "Customer"), 54, 380, 24,
                new float[] { 1f, 1f, 1f });
            text("Customer ID  " + value(caseData.get("customerId"), "Not recorded"),
                54, 342, 11, new float[] { 0.82f, 0.90f, 0.86f });
            text("Healing Case / Episode  " + value(caseData.get("caseRef"), "Not recorded"),
                54, 320, 11, new float[] { 0.82f, 0.90f, 0.86f });
            text("Generated " + timestamp(metadata.get("generatedAt")), 54, 100, 10,
                new float[] { 0.82f, 0.90f, 0.86f });
            text("Document version " + value(metadata.get("documentVersion"), "v1"),
                54, 82, 10, new float[] { 0.82f, 0.90f, 0.86f });
            if (internal) {
                text("CONFIDENTIAL - INTERNAL USE ONLY", 54, 62, 10, GOLD);
            }
            finishPage();
        }

        private void customer(Map<String, Object> data,
            Map<String, Object> metadata) throws IOException {
            newPage(false);
            heading("Healing Journey Overview");
            Map<String, Object> caseData = map(data.get("case"));
            keyValue("Customer", value(caseData.get("customerName"), "Not recorded"));
            keyValue("Customer ID", value(caseData.get("customerId"), "Not recorded"));
            keyValue("Healing Case / Episode",
                value(caseData.get("caseRef"), "Not recorded"));
            keyValue("Case start date", date(caseData.get("startDate")));
            keyValue("Report generated", timestamp(metadata.get("generatedAt")));
            keyValue("Document version",
                value(metadata.get("documentVersion"), "v1"));
            section("Initial Client-Reported Concerns");
            Map<String, Object> assessment = map(data.get("assessment"));
            Map<String, Object> assessmentPayload = payload(assessment);
            paragraph(first(
                assessmentPayload.get("reportedSymptoms"),
                assessmentPayload.get("primaryConcern"),
                caseData.get("primaryConcern"),
                "No approved concern summary was recorded."));
            if (notBlank(assessmentPayload.get("clientExpectations"))) {
                labelValue("Client goals and expectations",
                    value(assessmentPayload.get("clientExpectations"), ""));
            }

            section("Healing Journey");
            Map<String, Object> progress = map(data.get("progress"));
            Map<String, Object> progressPayload = payload(progress);
            paragraph(first(
                progressPayload.get("currentReportedCondition"),
                progressPayload.get("changesReported"),
                "Your journey is documented using the approved information available at the time of this report."));

            List<Map<String, Object>> sessions = list(data.get("sessionOptions"));
            long completed = sessions.stream()
                .filter(item -> "COMPLETED".equals(item.get("status"))).count();
            progressBar("Completed sessions", completed, sessions.size());
            keyValue("Scheduled sessions", String.valueOf(sessions.size()));
            keyValue("Completed sessions", String.valueOf(completed));

            section("Session-wise Progress");
            List<Map<String, Object>> sessionRecords = list(data.get("sessions"));
            List<String[]> rows = new ArrayList<>();
            for (Map<String, Object> session : sessions) {
                Map<String, Object> record = sessionRecords.stream()
                    .filter(item -> session.get("sessionId").equals(item.get("therapySessionId")))
                    .findFirst().orElse(Map.of());
                Map<String, Object> recordPayload = payload(record);
                rows.add(new String[] {
                    value(session.get("sessionNumber"), "-"),
                    date(session.get("sessionDate")),
                    readable(session.get("status")),
                    first(recordPayload.get("clientFeedbackAfter"),
                        "No approved client feedback recorded.")
                });
            }
            table(List.of("Session", "Date", "Status", "Client-reported progress"),
                rows, new float[] { 52, 88, 82, 258 });

            section("Client-Reported Improvements and Feedback");
            paragraph(first(progressPayload.get("changesReported"),
                progressPayload.get("currentReportedCondition"),
                "No approved client-reported improvement summary was recorded."));
            List<String> feedback = new ArrayList<>();
            for (Map<String, Object> record : sessionRecords) {
                Map<String, Object> recordPayload = payload(record);
                if (notBlank(recordPayload.get("clientFeedbackAfter"))) {
                    feedback.add(value(recordPayload.get("clientFeedbackAfter"), ""));
                }
            }
            if (feedback.isEmpty()) {
                paragraph("No approved client feedback was recorded.");
            } else {
                bulletList(feedback);
            }

            section("Wellness Progress Summary");
            paragraph(first(progressPayload.get("changesReported"),
                progressPayload.get("currentReportedCondition"),
                "No approved overall progress summary was recorded."));

            section("General Wellness Recommendations");
            bulletList(List.of(
                "Maintain regular rest, hydration and gentle daily routines that suit your wellbeing.",
                "Continue any follow-up guidance shared by your practitioner and discuss changes promptly.",
                "For new, worsening or medically concerning symptoms, consult a qualified healthcare professional.",
                "Keep a simple record of your own observations so future sessions can build on your experience."
            ));
            paragraph("For follow-up, discuss your current observations and any questions "
                + "with your practitioner at your next scheduled session.");

            section("Practitioner and Closing");
            keyValue("Practitioner",
                value(caseData.get("healerName"), "Not recorded"));
            keyValue("Designation",
                value(caseData.get("healerDesignation"), "Healing Practitioner"));
            paragraph("Thank you for trusting AuraLife with your wellness journey. "
                + "This report reflects the approved information recorded for this healing case "
                + "and is intended to support your understanding and follow-up.");
            paragraph("This wellness report does not provide a medical diagnosis, cure or "
                + "guaranteed treatment outcome. It is not a substitute for qualified medical care.");
            signatureBlock(metadata);
            finishPage();
        }

        private void internal(Map<String, Object> data,
            Map<String, Object> metadata) throws IOException {
            newPage(false);
            heading("Confidential Internal Case Documentation");
            Map<String, Object> caseData = map(data.get("case"));
            keyValue("Customer", value(caseData.get("customerName"), "Not recorded"));
            keyValue("Customer ID", value(caseData.get("customerId"), "Not recorded"));
            keyValue("Case / Episode", value(caseData.get("caseRef"), "Not recorded"));
            keyValue("Case title", value(caseData.get("caseTitle"), "Not recorded"));
            keyValue("Case start date", date(caseData.get("startDate")));
            keyValue("Assigned healer", value(caseData.get("healerName"), "Not recorded"));
            keyValue("Healer designation",
                value(caseData.get("healerDesignation"), "Healing Practitioner"));
            keyValue("Generated", timestamp(metadata.get("generatedAt")));
            keyValue("Document version",
                value(metadata.get("documentVersion"), "v1"));

            section("Initial Assessment");
            Map<String, Object> assessment = map(data.get("assessment"));
            Map<String, Object> assessmentPayload = payload(assessment);
            subsection("Client statements");
            for (String key : List.of("primaryConcern", "reportedSymptoms",
                "problemDuration", "personalHistory", "previousTreatments",
                "clientExpectations")) {
                labelValue(humanize(key), value(assessmentPayload.get(key), ""));
            }
            subsection("Practitioner observations");
            labelValue("Initial practitioner observations",
                value(assessmentPayload.get("initialPractitionerObservations"), ""));
            labelValue("Additional notes", value(assessmentPayload.get("additionalNotes"), ""));

            section("Chronological Session History");
            List<Map<String, Object>> sessionOptions = list(data.get("sessionOptions"));
            List<String[]> sessionRows = new ArrayList<>();
            for (Map<String, Object> session : sessionOptions) {
                sessionRows.add(new String[] {
                    value(session.get("sessionNumber"), "-"),
                    date(session.get("sessionDate")),
                    readable(session.get("status")),
                    value(session.get("healerName"), "Not recorded")
                });
            }
            table(List.of("Session", "Date", "Status", "Healer"), sessionRows,
                new float[] { 58, 110, 110, 202 });

            section("Detailed Session-wise Practitioner Notes");
            List<Map<String, Object>> sessionRecords = list(data.get("sessions"));
            for (Map<String, Object> session : sessionOptions) {
                subsection("Session " + value(session.get("sessionNumber"), "-")
                    + " - " + date(session.get("sessionDate")));
                Map<String, Object> record = sessionRecords.stream()
                    .filter(item -> session.get("sessionId").equals(item.get("therapySessionId")))
                    .findFirst().orElse(Map.of());
                Map<String, Object> payload = payload(record);
                labelValue("Client-reported condition before",
                    value(payload.get("conditionBefore"), ""));
                labelValue("Client feedback after",
                    value(payload.get("clientFeedbackAfter"), ""));
                labelValue("Progress compared",
                    value(payload.get("progressCompared"), ""));
                labelValue("Practitioner observations",
                    value(payload.get("practitionerObservations"), ""));
                labelValue("Healing activities recorded",
                    value(payload.get("healingActivities"), ""));
                labelValue("Recommendations and follow-up",
                    value(payload.get("recommendations"), ""));
                labelValue("Next session plan",
                    value(payload.get("nextSessionPlan"), ""));
                if (payload.isEmpty()) {
                    paragraph("No approved session note is available for this session.");
                }
            }

            section("Follow-up Requirements");
            List<Map<String, Object>> followUps = list(data.get("followUps"));
            if (followUps.isEmpty()) {
                paragraph("No follow-up requirement is currently recorded.");
            } else {
                List<String[]> followUpRows = new ArrayList<>();
                for (Map<String, Object> followUp : followUps) {
                    followUpRows.add(new String[] {
                        date(followUp.get("followUpDate")),
                        readable(followUp.get("status")),
                        value(followUp.get("nextSessionRecommendations"), ""),
                        value(followUp.get("notes"), "")
                    });
                }
                table(List.of("Date", "Status", "Recommendation", "Internal notes"),
                    followUpRows, new float[] { 78, 72, 170, 160 });
            }

            section("Missed and Rescheduled Session History");
            List<Map<String, Object>> statusHistory = list(data.get("statusHistory"));
            List<String[]> changes = new ArrayList<>();
            for (Map<String, Object> item : statusHistory) {
                String from = readable(item.get("previousStatus"));
                String to = readable(item.get("newStatus"));
                if ("RESCHEDULED".equals(item.get("newStatus"))
                    || "MISSED".equals(item.get("newStatus"))
                    || "RESCHEDULED".equals(item.get("previousStatus"))) {
                    changes.add(new String[] {
                        timestamp(item.get("changedAt")),
                        from + " -> " + to,
                        value(item.get("reason"), "No reason recorded.")
                    });
                }
            }
            if (changes.isEmpty()) {
                paragraph("No missed or rescheduled session history was recorded.");
            } else {
                table(List.of("Changed", "Status", "Reason"), changes,
                    new float[] { 136, 120, 224 });
            }

            section("Internal Review and Approval");
            keyValue("Report status", readable(metadata.get("status")));
            keyValue("Generated by", value(metadata.get("generatedByEmail"), "Not recorded"));
            keyValue("Submitted by", value(metadata.get("submittedByEmail"), "Not submitted"));
            keyValue("Reviewed by", value(metadata.get("reviewedByEmail"), "Not reviewed"));
            keyValue("Reviewed at", timestamp(metadata.get("reviewedAt")));
            keyValue("Approved by", value(metadata.get("approvedByEmail"), "Not approved"));
            keyValue("Approved at", timestamp(metadata.get("approvedAt")));
            labelValue("Lead Practitioner review comments",
                value(metadata.get("reviewComments"), "No review comments recorded."));

            section("Documentation Audit History");
            List<Map<String, Object>> audit = list(data.get("auditHistory"));
            if (audit.isEmpty()) {
                paragraph("No documentation audit history was recorded.");
            } else {
                List<String[]> auditRows = new ArrayList<>();
                for (Map<String, Object> item : audit) {
                    auditRows.add(new String[] {
                        timestamp(item.get("createdAt")),
                        readable(item.get("action")),
                        value(item.get("result"), ""),
                        value(item.get("reason"), "")
                    });
                }
                table(List.of("Timestamp", "Action", "Result", "Reason"), auditRows,
                    new float[] { 122, 130, 74, 154 });
            }
            finishPage();
        }

        private void newPage(boolean cover) throws IOException {
            if (stream != null) stream.close();
            page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            pageNumber++;
            stream = new PDPageContentStream(document, page);
            y = HEADER_Y;
            if (!cover) {
                setColor(GREEN);
                stream.addRect(MARGIN, PAGE_HEIGHT - 52, CONTENT_WIDTH, 2);
                stream.fill();
                text("AURALIFE", MARGIN, PAGE_HEIGHT - 38, 10, GREEN);
                text(internal ? "CONFIDENTIAL - INTERNAL USE ONLY" : "HEALING JOURNEY REPORT",
                    PAGE_WIDTH - MARGIN - 180, PAGE_HEIGHT - 38, 8, MUTED);
                y = PAGE_HEIGHT - 82;
            }
        }

        private void finishPage() throws IOException {
            if (stream == null) return;
            if (internal && pageNumber > 1) {
                watermark();
            }

            setColor(MUTED);
            stream.addRect(MARGIN, 48, CONTENT_WIDTH, 0.5f);
            stream.fill();
            text("AuraLife - " + (internal ? "Confidential internal documentation" : "Healing Journey Report"),
                MARGIN, 34, 8, MUTED);
            text("Page " + pageNumber, PAGE_WIDTH - MARGIN - 44, 34, 8, MUTED);
            stream.close();
            stream = null;
        }

        private void signatureBlock(Map<String, Object> metadata) throws IOException {
            Map<String, Object> signature = map(metadata.get("signature"));
            if (signature.isEmpty()) return;
            section("Electronic Signature");
            keyValue("Signer", value(signature.get("signerName"), "Not recorded"));
            keyValue("Designation",
                value(signature.get("signerDesignation"), "Customer"));
            keyValue("Signed", timestamp(signature.get("signedAt")));
            keyValue("Document version",
                value(signature.get("documentVersion"), "v1"));
            keyValue("Verification reference",
                value(signature.get("verificationReference"), "Not recorded"));
            keyValue("Signature status",
                value(signature.get("status"), "VERIFIED"));
            if ("DRAWN".equals(signature.get("captureMethod"))) {
                try {
                    byte[] bytes = java.util.Base64.getDecoder().decode(
                        value(signature.get("signatureImageBase64"), ""));
                    if (bytes.length > 0) {
                        org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject image =
                            org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
                                .createFromByteArray(document, bytes, "signature");
                        ensure(82);
                        stream.drawImage(image, MARGIN, y - 62, 180, 58);
                        y -= 82;
                    }
                } catch (IllegalArgumentException ex) {
                    paragraph("The drawn signature image could not be rendered.");
                }
            } else {
                labelValue("Typed signature",
                    value(signature.get("typedSignature"), ""));
            }
            paragraph("Basic electronic signature. This does not by itself "
                + "constitute a certified digital signature.");
        }

        private void finish() throws IOException {
            if (stream != null) finishPage();
        }

        private void watermark() throws IOException {
            stream.beginText();
            stream.setFont(font, 18);
            stream.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(35), 120, 390));
            stream.setNonStrokingColor(0.88f, 0.91f, 0.89f);
            stream.showText("CONFIDENTIAL - INTERNAL USE ONLY");
            stream.endText();
        }

        private void heading(String value) throws IOException {
            ensure(42);
            text(value, MARGIN, y, 20, GREEN);
            y -= 32;
            setColor(GOLD);
            stream.addRect(MARGIN, y, 74, 2);
            stream.fill();
            y -= 24;
        }

        private void section(String value) throws IOException {
            ensure(48);
            y -= 8;
            text(value, MARGIN, y, 14, GREEN);
            y -= 22;
            setColor(PALE);
            stream.addRect(MARGIN, y, CONTENT_WIDTH, 1);
            stream.fill();
            y -= 14;
        }

        private void subsection(String value) throws IOException {
            ensure(34);
            text(value, MARGIN, y, 11, GOLD);
            y -= 20;
        }

        private void paragraph(String value) throws IOException {
            for (String line : wrap(value, 10, CONTENT_WIDTH)) {
                ensure(16);
                text(line, MARGIN, y, 10, INK);
                y -= 15;
            }
            y -= 8;
        }

        private void labelValue(String label, String value) throws IOException {
            if (value == null || value.isBlank()) return;
            ensure(40);
            text(label, MARGIN, y, 9, MUTED);
            y -= 14;
            for (String line : wrap(value, 10, CONTENT_WIDTH)) {
                ensure(16);
                text(line, MARGIN, y, 10, INK);
                y -= 15;
            }
            y -= 8;
        }

        private void keyValue(String label, String value) throws IOException {
            ensure(22);
            text(label, MARGIN, y, 9, MUTED);
            text(value, MARGIN + 142, y, 10, INK);
            y -= 20;
        }

        private void bulletList(List<String> values) throws IOException {
            for (String value : values) {
                List<String> lines = wrap(value, 10, CONTENT_WIDTH - 18);
                for (int i = 0; i < lines.size(); i++) {
                    ensure(16);
                    text(i == 0 ? "- " + lines.get(i) : "  " + lines.get(i),
                        MARGIN, y, 10, INK);
                    y -= 15;
                }
                y -= 4;
            }
        }

        private void progressBar(String label, long completed, long total) throws IOException {
            ensure(52);
            text(label, MARGIN, y, 10, INK);
            y -= 16;
            float barWidth = 260;
            setColor(PALE);
            stream.addRect(MARGIN, y, barWidth, 10);
            stream.fill();
            float ratio = total == 0 ? 0 : (float) completed / total;
            setColor(GOLD);
            stream.addRect(MARGIN, y, barWidth * Math.max(0, Math.min(1, ratio)), 10);
            stream.fill();
            text(completed + " / " + total, MARGIN + barWidth + 12, y - 1, 9, MUTED);
            y -= 28;
        }

        private void table(List<String> headers, List<String[]> rows,
            float[] widths) throws IOException {
            if (rows.isEmpty()) {
                paragraph("No approved information was recorded.");
                return;
            }
            float[] headerWidths = widths;
            boolean headerDrawn = false;
            for (String[] row : rows) {
                List<List<String>> cells = new ArrayList<>();
                float rowHeight = 22;
                for (int column = 0; column < row.length; column++) {
                    List<String> lines = wrap(row[column], 8.5f,
                        headerWidths[column] - 10);
                    cells.add(lines);
                    rowHeight = Math.max(rowHeight, lines.size() * 11 + 10);
                }
                boolean pageChanged = ensure(rowHeight + 34);
                if (pageChanged) headerDrawn = false;
                if (!headerDrawn) {
                    drawTableHeader(headers, headerWidths);
                    headerDrawn = true;
                }
                drawTableRow(cells, headerWidths, rowHeight);
                y -= rowHeight;
            }
            y -= 14;
        }

        private void drawTableHeader(List<String> headers, float[] widths)
            throws IOException {
            ensure(30);
            float x = MARGIN;
            setColor(GREEN);
            stream.addRect(MARGIN, y - 22, CONTENT_WIDTH, 22);
            stream.fill();
            for (int i = 0; i < headers.size(); i++) {
                text(headers.get(i), x + 5, y - 15, 8,
                    new float[] { 1f, 1f, 1f });
                x += widths[i];
            }
            y -= 22;
        }

        private void drawTableRow(List<List<String>> cells, float[] widths,
            float rowHeight) throws IOException {
            float x = MARGIN;
            setColor(PALE);
            stream.addRect(MARGIN, y - rowHeight + 2, CONTENT_WIDTH, rowHeight);
            stream.fill();
            setColor(new float[] { 0.82f, 0.87f, 0.84f });
            stream.addRect(MARGIN, y - rowHeight + 2, CONTENT_WIDTH, 0.5f);
            stream.fill();
            for (int column = 0; column < cells.size(); column++) {
                float lineY = y - 14;
                for (String line : cells.get(column)) {
                    text(line, x + 5, lineY, 8.5f, INK);
                    lineY -= 11;
                }
                x += widths[column];
            }
        }

        private boolean ensure(float needed) throws IOException {
            if (y - needed < 70) {
                finishPage();
                newPage(false);
                return true;
            }
            return false;
        }

        private void text(String value, float x, float textY, float size,
            float[] color) throws IOException {
            stream.beginText();
            stream.setFont(font, size);
            stream.setNonStrokingColor(color[0], color[1], color[2]);
            stream.newLineAtOffset(x, textY);
            stream.showText(value == null ? "" : value);
            stream.endText();
        }

        private void setColor(float[] color) throws IOException {
            stream.setNonStrokingColor(color[0], color[1], color[2]);
        }

        private List<String> wrap(String value, float size, float width)
            throws IOException {
            String safe = value == null ? "" : value.replace('\r', ' ').replace('\n', ' ').trim();
            if (safe.isBlank()) return List.of("");
            List<String> lines = new ArrayList<>();
            StringBuilder line = new StringBuilder();
            for (String word : safe.split("\\s+")) {
                String candidate = line.length() == 0 ? word : line + " " + word;
                if (font.getStringWidth(candidate) / 1000f * size <= width) {
                    line.setLength(0);
                    line.append(candidate);
                } else {
                    if (line.length() > 0) {
                        lines.add(line.toString());
                        line.setLength(0);
                    }
                    StringBuilder chunk = new StringBuilder();
                    for (int i = 0; i < word.length(); i++) {
                        String next = chunk.toString() + word.charAt(i);
                        if (font.getStringWidth(next) / 1000f * size > width
                            && chunk.length() > 0) {
                            lines.add(chunk.toString());
                            chunk.setLength(0);
                        }
                        chunk.append(word.charAt(i));
                    }
                    line.append(chunk);
                }
            }
            if (line.length() > 0) lines.add(line.toString());
            return lines;
        }

        private void drawLogo(float x, float yPos, float scale) throws IOException {
            setColor(GOLD);
            stream.addRect(x, yPos, 34 * scale, 34 * scale);
            stream.fill();
            setColor(GREEN);
            stream.addRect(x + 7 * scale, yPos + 7 * scale,
                20 * scale, 20 * scale);
            stream.fill();
            setColor(new float[] { 1f, 1f, 1f });
            stream.addRect(x + 14 * scale, yPos + 14 * scale,
                6 * scale, 6 * scale);
            stream.fill();
        }

        private static Map<String, Object> map(Object value) {
            if (value instanceof Map<?, ?> map) {
                Map<String, Object> result = new LinkedHashMap<>();
                map.forEach((key, item) -> result.put(String.valueOf(key), item));
                return result;
            }
            return Map.of();
        }

        private static List<Map<String, Object>> list(Object value) {
            if (!(value instanceof List<?> items)) return List.of();
            List<Map<String, Object>> result = new ArrayList<>();
            for (Object item : items) {
                if (item instanceof Map<?, ?> map) result.add(map(map));
            }
            return result;
        }

        private static Map<String, Object> payload(Map<String, Object> record) {
            return map(record.get("payload"));
        }

        private static String first(Object... values) {
            for (Object value : values) {
                if (notBlank(value)) return value(value, "");
            }
            return "";
        }

        private static boolean notBlank(Object value) {
            return value != null && !value.toString().isBlank();
        }

        private static String value(Object value, String fallback) {
            if (value == null || value.toString().isBlank()) return fallback;
            return value.toString();
        }

        private static String readable(Object value) {
            if (value == null || value.toString().isBlank()) return "Not recorded";
            String normalized = value.toString().replace('_', ' ')
                .toLowerCase(Locale.ROOT);
            return normalized.isEmpty() ? normalized
                : Character.toUpperCase(normalized.charAt(0)) + normalized.substring(1);
        }

        private static String humanize(String key) {
            String spaced = key.replaceAll("([a-z])([A-Z])", "$1 $2")
                .replace('_', ' ').trim();
            return spaced.isBlank() ? key : Character.toUpperCase(spaced.charAt(0))
                + spaced.substring(1);
        }

        private static String date(Object value) {
            if (value == null) return "Not recorded";
            try {
                if (value instanceof java.time.LocalDate localDate) {
                    return localDate.format(DATE);
                }
                return java.time.LocalDate.parse(value.toString()).format(DATE);
            } catch (Exception ex) {
                return value.toString();
            }
        }

        private static String timestamp(Object value) {
            if (value == null) return "Not recorded";
            try {
                OffsetDateTime dateTime = value instanceof OffsetDateTime offset
                    ? offset : OffsetDateTime.parse(value.toString());
                return dateTime.atZoneSameInstant(ZoneId.of("Asia/Kolkata"))
                    .format(TIMESTAMP);
            } catch (Exception ex) {
                return value.toString();
            }
        }
    }
}
