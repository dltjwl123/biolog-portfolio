package com.biolog.biologserver.auth.apple.service;

import com.biolog.biologserver.auth.apple.config.AppleTokenProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

@Component
public class AppleTokenCipher {
    private final AppleTokenProperties properties;
    private final SecureRandom random = new SecureRandom();

    public AppleTokenCipher(AppleTokenProperties properties) {
        this.properties = properties;
    }

    public void requireConfigured() {
        try {
            encryptionKey();
        } catch (Exception exception) {
            throw unavailable();
        }
    }

    public String encrypt(String subject, String token) {
        try {
            byte[] nonce = new byte[12];
            random.nextBytes(nonce);
            Cipher cipher = cipher(Cipher.ENCRYPT_MODE, subject, nonce);
            byte[] ciphertext = cipher.doFinal(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(nonce.length + ciphertext.length)
                    .put(nonce).put(ciphertext).array());
        } catch (Exception exception) {
            throw unavailable();
        }
    }

    public String decrypt(String subject, String encrypted) {
        try {
            byte[] bytes = Base64.getDecoder().decode(encrypted);
            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            byte[] nonce = new byte[12];
            buffer.get(nonce);
            byte[] ciphertext = new byte[buffer.remaining()];
            buffer.get(ciphertext);
            return new String(cipher(Cipher.DECRYPT_MODE, subject, nonce).doFinal(ciphertext),
                    StandardCharsets.UTF_8);
        } catch (Exception exception) {
            throw unavailable();
        }
    }

    private Cipher cipher(int mode, String subject, byte[] nonce) throws Exception {
        byte[] key = encryptionKey();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        cipher.updateAAD(subject.getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    private byte[] encryptionKey() {
        byte[] key = Base64.getDecoder().decode(properties.encryptionKey());
        if (key.length != 32) {
            throw new IllegalArgumentException();
        }
        return key;
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Apple 인증 정보 암호화 설정을 확인해주세요.");
    }
}
