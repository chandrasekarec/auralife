package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class AdminWorkspaceServiceTests {
    @Test
    void mapsJdbcIntegerAndShortDurations() {
        assertEquals(Short.valueOf((short) 45), AdminWorkspaceService.shortValue(Integer.valueOf(45)));
        assertEquals(Short.valueOf((short) 30), AdminWorkspaceService.shortValue(Short.valueOf((short) 30)));
    }

    @Test
    void preservesNullDuration() {
        assertNull(AdminWorkspaceService.shortValue(null));
    }
}
