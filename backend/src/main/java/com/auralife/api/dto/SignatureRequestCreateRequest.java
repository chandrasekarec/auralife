package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record SignatureRequestCreateRequest(
    @NotBlank @Pattern(regexp = "CUSTOMER_CONSENT|CUSTOMER_REPORT_ACKNOWLEDGEMENT|HEALER_SIGNATURE|LEAD_PRACTITIONER_APPROVAL|ADMIN_AUTHORIZATION") String documentType,
    @NotBlank @Pattern(regexp = "CUSTOMER_ELECTRONIC_SIGNATURE|HEALER_SIGNATURE|LEAD_PRACTITIONER_APPROVAL_SIGNATURE|ADMIN_AUTHORIZATION_SIGNATURE") String signatureType,
    @NotBlank @Size(max = 240) String documentTitle,
    @NotBlank @Size(max = 32) String documentVersion,
    UUID customerId,
    UUID caseEpisodeId,
    UUID therapySessionId,
    String sourceDocumentType,
    UUID sourceDocumentId,
    Integer sourceDocumentVersion,
    @NotNull Map<String, Object> documentPayload,
    String consentTemplateCode,
    String consentTemplateVersion,
    @NotNull UUID signerUserId,
    @NotBlank @Size(max = 160) String signerFullName,
    OffsetDateTime expiresAt
) {
}
