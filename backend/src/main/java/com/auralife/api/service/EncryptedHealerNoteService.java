package com.auralife.api.service;

import com.auralife.api.exception.ApiException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class EncryptedHealerNoteService {
    private static final int NONCE_BYTES=12;
    private final String keyBase64;
    private final ObjectMapper mapper;
    private final SecureRandom random=new SecureRandom();

    public EncryptedHealerNoteService(@Value("${app.session-encryption.key-base64:}") String keyBase64,ObjectMapper mapper) {
        this.keyBase64=keyBase64;this.mapper=mapper;
    }

    public byte[] encrypt(Map<String,?> value) {
        byte[] key=key(); byte[] nonce=new byte[NONCE_BYTES];random.nextBytes(nonce);
        try {
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));
            byte[] encrypted=cipher.doFinal(mapper.writeValueAsBytes(value));
            byte[] output=Arrays.copyOf(nonce,nonce.length+encrypted.length);
            System.arraycopy(encrypted,0,output,nonce.length,encrypted.length);return output;
        } catch (Exception e) { throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,"SESSION_ENTRY_ENCRYPTION_FAILED","Session documentation could not be secured."); }
        finally { Arrays.fill(key,(byte)0); }
    }

    @SuppressWarnings("unchecked")
    public Map<String,Object> decrypt(byte[] payload) {
        byte[] key=key();
        try {
            if(payload==null||payload.length<=NONCE_BYTES)throw new IllegalArgumentException("Encrypted payload is invalid.");
            byte[] nonce=Arrays.copyOfRange(payload,0,NONCE_BYTES);
            byte[] ciphertext=Arrays.copyOfRange(payload,NONCE_BYTES,payload.length);
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));
            return mapper.readValue(cipher.doFinal(ciphertext),Map.class);
        } catch (Exception e) { throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,"SESSION_ENTRY_DECRYPTION_FAILED","Session documentation could not be read with the configured encryption key."); }
        finally { Arrays.fill(key,(byte)0); }
    }

    private byte[] key() {
        try {
            byte[] decoded=Base64.getDecoder().decode(keyBase64==null?"":keyBase64.trim());
            if(decoded.length!=16&&decoded.length!=24&&decoded.length!=32)throw new IllegalArgumentException();
            return decoded;
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,"SESSION_ENCRYPTION_KEY_MISSING","Set SESSION_ENTRY_ENCRYPTION_KEY_BASE64 to a base64 encoded AES key (16, 24 or 32 bytes) before using healer documentation.");
        }
    }
}
