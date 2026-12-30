package com.biolog.biologserver.auth.apple.service;

import com.biolog.biologserver.auth.apple.config.AppleTokenProperties;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.util.Base64;
import static org.junit.jupiter.api.Assertions.*;

class AppleTokenCipherTests {
    private final AppleTokenCipher cipher = new AppleTokenCipher(new AppleTokenProperties(
            "", "", "", Base64.getEncoder().encodeToString(new byte[32])));

    @Test
    void encryptionUsesUniqueNoncesAndBindsTokenToSubject() {
        String first = cipher.encrypt("subject", "synthetic-refresh");
        String second = cipher.encrypt("subject", "synthetic-refresh");
        assertNotEquals(first, second);
        assertEquals("synthetic-refresh", cipher.decrypt("subject", first));
        assertThrows(ResponseStatusException.class, () -> cipher.decrypt("other-subject", first));
        byte[] tampered = Base64.getDecoder().decode(first);
        tampered[tampered.length - 1] ^= 1;
        assertThrows(ResponseStatusException.class,
                () -> cipher.decrypt("subject", Base64.getEncoder().encodeToString(tampered)));
    }

    @Test
    void missingOrInvalidKeyFailsWithoutExposingCause() {
        AppleTokenCipher invalid = new AppleTokenCipher(new AppleTokenProperties("", "", "", ""));
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> invalid.encrypt("subject", "synthetic-refresh"));
        assertEquals(503, error.getStatusCode().value());
        assertNull(error.getCause());
    }
}
