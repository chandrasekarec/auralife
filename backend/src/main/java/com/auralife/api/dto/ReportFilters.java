package com.auralife.api.dto;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public record ReportFilters(
    LocalDate from,
    LocalDate to,
    UUID customerId,
    UUID episodeId,
    UUID healerId,
    String customerName,
    String sessionStatus,
    String bookingStatus,
    String packageType,
    String communicationChannel,
    String paymentStatus,
    String status
) {
    public Map<String, Object> toMap() {
        Map<String, Object> values = new LinkedHashMap<>();
        put(values, "from", from);
        put(values, "to", to);
        put(values, "customerId", customerId);
        put(values, "episodeId", episodeId);
        put(values, "healerId", healerId);
        put(values, "customerName", customerName);
        put(values, "sessionStatus", sessionStatus);
        put(values, "bookingStatus", bookingStatus);
        put(values, "packageType", packageType);
        put(values, "communicationChannel", communicationChannel);
        put(values, "paymentStatus", paymentStatus);
        put(values, "status", status);
        return values;
    }

    private static void put(Map<String, Object> values, String key, Object value) {
        if (value != null) values.put(key, value);
    }
}
