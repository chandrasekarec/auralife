package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.auralife.api.exception.ApiException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;

class EncryptedHealerNoteServiceTests {
    @Test
    void encryptedSessionNotesRoundTripWithoutPlaintextStorage() {
        String key=Base64.getEncoder().encodeToString(new byte[32]);
        EncryptedHealerNoteService service=new EncryptedHealerNoteService(key,new ObjectMapper());
        Map<String,Object> note=Map.of("healingDocumentation","Private clinical detail","nextSessionRecommendations","Continue next week");

        byte[] encrypted=service.encrypt(note);

        assertNotEquals("Private clinical detail",new String(encrypted,StandardCharsets.UTF_8));
        assertEquals(note,service.decrypt(encrypted));
    }

    @Test
    void missingEncryptionKeyDisablesNoteAccess() {
        EncryptedHealerNoteService service=new EncryptedHealerNoteService("",new ObjectMapper());
        ApiException error=assertThrows(ApiException.class,()->service.encrypt(Map.of("note","private")));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE,error.getStatus());
        assertEquals("SESSION_ENCRYPTION_KEY_MISSING",error.getCode());
    }

    @Test
    void detailedSessionDocumentationHasNoShortNoteLimit() {
        String key=Base64.getEncoder().encodeToString(new byte[32]);
        EncryptedHealerNoteService service=new EncryptedHealerNoteService(key,new ObjectMapper());
        String detailedNote="Detailed observation. ".repeat(1200);
        Map<String,Object> entry=Map.of("conditionBefore",detailedNote,"healerNotes",detailedNote);

        assertEquals(entry,service.decrypt(service.encrypt(entry)));
    }
}
