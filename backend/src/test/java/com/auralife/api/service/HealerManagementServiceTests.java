package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.auralife.api.dto.HealerManagementRequest;
import com.auralife.api.exception.ApiException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class HealerManagementServiceTests {
    private final HealerManagementService service =
        new HealerManagementService(null, null, null, null);

    @Test
    void healerAccountRequiresAnInitialPassword() {
        ApiException error = assertThrows(ApiException.class,
            () -> service.create(request("short"), UUID.randomUUID()));

        assertEquals("HEALER_PASSWORD_REQUIRED", error.getCode());
    }

    @Test
    void healerPasswordMustFitTheAuthenticationHashByteLimit() {
        ApiException error = assertThrows(ApiException.class,
            () -> service.create(request("\uD83D\uDE00".repeat(19)), UUID.randomUUID()));

        assertEquals("HEALER_PASSWORD_REQUIRED", error.getCode());
    }

    private HealerManagementRequest request(String password) {
        return new HealerManagementRequest(
            "Test Healer", null, null, null, null, null, null, "healer@example.test", null,
            null, null, null, null, null, 0, null, null, null, null,
            true, false, "DISTANCE", 60, 6, password
        );
    }
}
