package com.qlsv.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class AESEncryptionTest {

    @Test
    void aes256GcmRoundTripAndWrongKeyRejection() throws Exception {
        String original = "Nguyễn Văn An - Điểm TB 9.5";
        String key = "THIEN_MA_AES_KEY";

        String encrypted = AESEncryption.encrypt(original, key);
        assertTrue(encrypted.startsWith("GCM:"));
        assertEquals(original, AESEncryption.decrypt(encrypted, key));

        assertThrows(Exception.class, () -> AESEncryption.decrypt(encrypted, "WRONG_KEY_999"));
    }
}
