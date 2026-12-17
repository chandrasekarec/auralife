package com.auralife.api.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class SignaturePdfRenderer {
    private static final float MARGIN = 48;
    private static final float WIDTH = PDRectangle.A4.getWidth() - (MARGIN * 2);
    private static final DateTimeFormatter TIMESTAMP =
        DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm 'IST'");

    public byte[] render(Map<String, Object> document,
        Map<String, Object> signature) {
        try (PDDocument pdf = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDFont font = font(pdf);
            PDPage page = new PDPage(PDRectangle.A4);
            pdf.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(pdf, page)) {
                float y = 790;
                y = text(stream, font, "AURALIFE - ELECTRONIC SIGNATURE",
                    MARGIN, y, 18, true);
                y = text(stream, font, value(document.get("documentTitle"),
                    "Signed document"), MARGIN, y, 14, true);
                y = text(stream, font, "Document version "
                    + value(document.get("documentVersion"), "v1"),
                    MARGIN, y, 10, false);
                y = text(stream, font, "Signature status "
                    + value(signature.get("status"), "VERIFIED"),
                    MARGIN, y, 10, false);
                y -= 18;

                Map<String, Object> payload = map(document.get("documentPayload"));
                for (Map.Entry<String, Object> entry : payload.entrySet()) {
                    y = text(stream, font, humanize(entry.getKey()),
                        MARGIN, y, 9, true);
                    for (String line : wrap(font, value(entry.getValue(), ""),
                        10, WIDTH)) {
                        y = text(stream, font, line, MARGIN, y, 10, false);
                    }
                    y -= 8;
                    if (y < 150) break;
                }

                y = text(stream, font, "ELECTRONIC SIGNATURE",
                    MARGIN, y, 13, true);
                y = text(stream, font, "Signer: "
                    + value(signature.get("signerName"), ""), MARGIN, y, 10, false);
                y = text(stream, font, "Designation: "
                    + value(signature.get("signerDesignation"), ""),
                    MARGIN, y, 10, false);
                y = text(stream, font, "Signed: " + timestamp(signature.get("signedAt")),
                    MARGIN, y, 10, false);
                y = text(stream, font, "Verification reference: "
                    + value(signature.get("verificationReference"), ""),
                    MARGIN, y, 10, false);
                y = text(stream, font, "Document hash: "
                    + value(document.get("documentHash"), ""),
                    MARGIN, y, 9, false);

                if ("DRAWN".equals(signature.get("captureMethod"))) {
                    byte[] imageBytes = Base64.getDecoder().decode(
                        value(signature.get("signatureImageBase64"), ""));
                    PDImageXObject image = PDImageXObject.createFromByteArray(
                        pdf, imageBytes, "signature");
                    stream.drawImage(image, MARGIN, y - 64, 180, 58);
                    y -= 82;
                } else {
                    y = text(stream, font, "Typed signature: "
                        + value(signature.get("typedSignature"), ""),
                        MARGIN, y, 11, true);
                }
                text(stream, font,
                    "Basic electronic signature. This does not by itself "
                        + "constitute a certified digital signature.",
                    MARGIN, 38, 8, false);
            }
            pdf.getDocumentInformation().setTitle(
                value(document.get("documentTitle"), "AuraLife signed document"));
            pdf.getDocumentInformation().setAuthor("AuraLife");
            pdf.save(output);
            return output.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException(
                "The signed document PDF could not be generated.", ex);
        }
    }

    private PDFont font(PDDocument document) throws IOException {
        ClassPathResource resource = new ClassPathResource(
            "fonts/NotoSansTamil-Regular.ttf");
        try (InputStream stream = resource.getInputStream()) {
            return PDType0Font.load(document, stream, true);
        }
    }

    private float text(PDPageContentStream stream, PDFont font, String text,
        float x, float y, float size, boolean bold) throws IOException {
        stream.beginText();
        stream.setFont(font, size);
        stream.newLineAtOffset(x, y);
        stream.showText(text == null ? "" : text);
        stream.endText();
        return y - (bold ? 22 : 17);
    }

    private List<String> wrap(PDFont font, String value, float size, float width)
        throws IOException {
        List<String> lines = new ArrayList<>();
        String safe = value == null ? "" : value.replace('\n', ' ').trim();
        if (safe.isBlank()) return List.of("");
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
                line.append(word);
            }
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines;
    }

    private String timestamp(Object value) {
        if (value == null) return "Not recorded";
        try {
            OffsetDateTime date = value instanceof OffsetDateTime offset
                ? offset : OffsetDateTime.parse(value.toString());
            return date.atZoneSameInstant(ZoneId.of("Asia/Kolkata"))
                .format(TIMESTAMP);
        } catch (Exception ex) {
            return value.toString();
        }
    }

    private String humanize(String key) {
        String spaced = key.replaceAll("([a-z])([A-Z])", "$1 $2")
            .replace('_', ' ').trim();
        return spaced.isBlank() ? key
            : Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }

    private String value(Object value, String fallback) {
        return value == null || value.toString().isBlank()
            ? fallback : value.toString();
    }

    private Map<String, Object> map(Object value) {
        if (!(value instanceof Map<?, ?> source)) return Map.of();
        java.util.LinkedHashMap<String, Object> result =
            new java.util.LinkedHashMap<>();
        source.forEach((key, item) -> result.put(String.valueOf(key), item));
        return result;
    }
}
