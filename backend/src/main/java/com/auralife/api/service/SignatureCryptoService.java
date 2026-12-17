package com.auralife.api.service;

import com.auralife.api.exception.ApiException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class SignatureCryptoService {
    private static final int NONCE_BYTES = 12;
    private final String keyBase64;
    private final SecureRandom random = new SecureRandom();

    public SignatureCryptoService(
        @Value("${app.signature-encryption.key-base64:}") String keyBase64) {
        this.keyBase64 = keyBase64;
    }

    public byte[] encrypt(byte[] value) {
        byte[] key = key();
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                new GCMParameterSpec(128, nonce));
            byte[] encrypted = cipher.doFinal(value);
            byte[] output = Arrays.copyOf(nonce, nonce.length + encrypted.length);
            System.arraycopy(encrypted, 0, output, nonce.length, encrypted.length);
            return output;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                "SIGNATURE_ENCRYPTION_FAILED", "The signature could not be secured.");
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    public byte[] decrypt(byte[] payload) {
        byte[] key = key();
        try {
            if (payload == null || payload.length <= NONCE_BYTES) {
                throw new IllegalArgumentException("Invalid signature payload.");
            }
            byte[] nonce = Arrays.copyOfRange(payload, 0, NONCE_BYTES);
            byte[] ciphertext = Arrays.copyOfRange(payload, NONCE_BYTES, payload.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                new GCMParameterSpec(128, nonce));
            return cipher.doFinal(ciphertext);
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                "SIGNATURE_DECRYPTION_FAILED", "The signature could not be read.");
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    private byte[] key() {
        try {
            byte[] decoded = Base64.getDecoder().decode(
                keyBase64 == null ? "" : keyBase64.trim());
            if (decoded.length != 16 && decoded.length != 24 && decoded.length != 32) {
                throw new IllegalArgumentException();
            }
            return decoded;
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                "SIGNATURE_ENCRYPTION_KEY_MISSING",
                "Configure SIGNATURE_ENCRYPTION_KEY_BASE64 before signing.");
        }
    }
}
