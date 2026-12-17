package com.auralife.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AttendanceRecordRequest(
    @NotNull AttendanceStatus status,
    @NotBlank @Size(max = 100) String reason,
    @Size(max = 2000) String remarks
) {
    public enum AttendanceStatus {
        ATTENDED,
        CUSTOMER_NO_SHOW,
        HEALER_UNAVAILABLE,
        CUSTOMER_CANCELLED,
        HEALER_CANCELLED
    }
}
