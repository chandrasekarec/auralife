package com.auralife.api.phone;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber;
import com.auralife.api.exception.ApiException;
import org.springframework.http.HttpStatus;

public final class PhoneNumberSupport {
    private static final PhoneNumberUtil PHONE = PhoneNumberUtil.getInstance();

    private PhoneNumberSupport() {
    }

    public static String normalizeE164(String value) {
        if (value == null) {
            throw invalid();
        }
        try {
            PhoneNumber parsed = PHONE.parse(value.trim(), "IN");
            if (!PHONE.isValidNumber(parsed)) {
                throw invalid();
            }
            return PHONE.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164);
        } catch (NumberParseException exception) {
            throw invalid();
        }
    }

    private static ApiException invalid() {
        return new ApiException(
            HttpStatus.BAD_REQUEST,
            "INVALID_PHONE_NUMBER",
            "Enter a valid international phone number for the selected country."
        );
    }
}
