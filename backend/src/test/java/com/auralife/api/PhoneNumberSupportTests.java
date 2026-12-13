package com.auralife.api;

import com.auralife.api.exception.ApiException;
import com.auralife.api.phone.PhoneNumberSupport;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PhoneNumberSupportTests {
    @Test
    void normalizesIndiaAndInternationalNumbersToE164() {
        assertEquals("+919876543210", PhoneNumberSupport.normalizeE164("+919876543210"));
        assertEquals("+12025550123", PhoneNumberSupport.normalizeE164("+12025550123"));
        assertEquals("+442079460123", PhoneNumberSupport.normalizeE164("+442079460123"));
        assertEquals("+971501234567", PhoneNumberSupport.normalizeE164("+971501234567"));
        assertEquals("+6591234567", PhoneNumberSupport.normalizeE164("+6591234567"));
    }

    @Test
    void rejectsInvalidNumbers() {
        assertThrows(ApiException.class, () -> PhoneNumberSupport.normalizeE164("+91123"));
        assertThrows(ApiException.class, () -> PhoneNumberSupport.normalizeE164("not-a-phone"));
    }
}
