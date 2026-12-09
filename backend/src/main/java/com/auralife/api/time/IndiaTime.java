package com.auralife.api.time;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

public final class IndiaTime {
    public static final String ZONE_ID = "Asia/Kolkata";
    public static final ZoneId ZONE = ZoneId.of(ZONE_ID);
    public static final ZoneOffset OFFSET = ZoneOffset.ofHoursMinutes(5, 30);

    private IndiaTime() {
    }

    public static OffsetDateTime atOffset(Instant value) {
        return value.atZone(ZONE).toOffsetDateTime();
    }

    public static OffsetDateTime normalize(OffsetDateTime value) {
        return value.withOffsetSameInstant(OFFSET);
    }
}
