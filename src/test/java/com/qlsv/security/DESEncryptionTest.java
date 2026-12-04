package com.qlsv.security;

import com.qlsv.model.StudentData;
import com.qlsv.model.StudentResult;
import org.junit.jupiter.api.Test;

import javax.crypto.BadPaddingException;

import static org.junit.jupiter.api.Assertions.*;

public class DESEncryptionTest {

    @Test
    void standardDesRoundTripWorksForAnyValid8ByteKey() throws Exception {
        String originalText = "Nguyễn Văn A - 8.5";
        String key1 = "QLSV_KEY";
        String key2 = "PTIT2026";

        String encrypted1 = DESEncryption.encrypt(originalText, key1);
        assertEquals(originalText, DESEncryption.decrypt(encrypted1, key1));

        String encrypted2 = DESEncryption.encrypt(originalText, key2);
        assertNotEquals(encrypted1, encrypted2);
        assertEquals(originalText, DESEncryption.decrypt(encrypted2, key2));
    }

    @Test
    void strict8ByteKeyValidationRejectsWrongLength() {
        assertDoesNotThrow(() -> DESEncryption.validateStrictEightByteKey("QLSV_KEY"));
        assertThrows(IllegalArgumentException.class, () -> DESEncryption.validateStrictEightByteKey(null));
        assertThrows(IllegalArgumentException.class, () -> DESEncryption.validateStrictEightByteKey("SHORT"));
        assertThrows(IllegalArgumentException.class, () -> DESEncryption.validateStrictEightByteKey("TOO_LONG_KEY"));
    }

    @Test
    void decryptWithWrongKeyRejectsCiphertext() throws Exception {
        String encrypted = DESEncryption.encrypt("Nguyễn Văn An", "QLSV_KEY");
        // Note: Standard 56-bit DES ignores the LSB parity bit per byte ('Y'=0x59 vs 'X'=0x58 share key),
        // so changing bit 1 ('Z'=0x5A) changes the effective 56-bit DES key.
        assertThrows(BadPaddingException.class, () -> DESEncryption.decrypt(encrypted, "QLSV_KEZ"));
    }

    @Test
    void studentAverageCalculationUsesEqualThreeSubjectMean() {
        StudentData student = new StudentData("SV001", "Trần Thị B", 8.0, 7.5, 9.0);
        double avg = StudentResult.calculateAverageScore(
                student.getScoreMath(), student.getScoreLiterature(), student.getScoreEnglish());
        StudentResult result = new StudentResult(
                student.getStudentId(), student.getFullName(),
                student.getScoreMath(), student.getScoreLiterature(), student.getScoreEnglish());
        assertEquals(8.17, avg, 0.001);
        assertEquals(8.17, result.getAverageScore(), 0.001);
    }
}
