package com.optimize.elykia.ai.infrastructure.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AiSecretCipherTest {

    @Test
    void encryptsAndDecryptsRoundTripWithUniqueIv() {
        AiSecretCipher cipher = new AiSecretCipher("super-secret-test-key-32-chars!!", "fallback");
        String plain = "sk-proj-1234567890abcdef";
        String enc1 = cipher.encrypt(plain);
        String enc2 = cipher.encrypt(plain);

        assertNotNull(enc1);
        assertTrue(enc1.startsWith("enc:v1:"));
        assertNotEquals(enc1, enc2);
        assertEquals(plain, cipher.decrypt(enc1));
        assertEquals(plain, cipher.decrypt(enc2));
    }

    @Test
    void masksApiKeySafely() {
        assertEquals("sk-••••cdef", AiSecretCipher.mask("sk-proj-1234567890abcdef"));
        assertEquals("••••••", AiSecretCipher.mask("short"));
        assertNull(AiSecretCipher.mask("   "));
    }
}
