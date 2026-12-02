package com.qlsv;

import com.qlsv.model.CourseGrade;
import com.qlsv.model.GradeAppeal;
import com.qlsv.model.StudentResult;
import com.qlsv.model.StudentTranscript;
import com.qlsv.network.UDPPacket;
import com.qlsv.security.DESEncryption;
import com.qlsv.security.PasswordHasher;
import com.qlsv.security.SecurityManager;
import com.qlsv.server.SessionManager;
import com.qlsv.util.InputValidator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ValidationAndBusinessLogicTest {

    @Test
    void inputValidatorNormalizesAndRejectsInvalidInputs() {
        assertEquals("SV001", InputValidator.normalizeAndValidateStudentId("  sv001 "));
        assertEquals("Nguyễn Văn An", InputValidator.normalizeAndValidateFullName("  Nguyễn   Văn   An "));
        assertEquals(8.75, InputValidator.parseAndValidateScore("8,75", "Điểm"), 1e-6);

        assertThrows(IllegalArgumentException.class, () -> InputValidator.normalizeAndValidateStudentId("sv@01!"));
        assertThrows(IllegalArgumentException.class, () -> InputValidator.parseAndValidateScore("10,5", "Điểm"));
        assertEquals("INT1339", InputValidator.normalizeAndValidateCourseCode(" int1339 "));
        assertEquals("sv_thanh079", InputValidator.validateAndNormalizeUsername(" SV_Thanh079 "));

        String sanitizedReason = InputValidator.validateAndSanitizeReasonOrNote(
                "Em xin phúc khảo câu 1 | câu 2", "Lý do phúc khảo", 5, 300);
        assertFalse(sanitizedReason.contains("|"));
    }

    @Test
    void topic12ThreeSubjectMeanAndCreditCourseRulesWorkIndependently() {
        StudentResult r = new StudentResult("SV001", "Nguyễn Văn An", 9.0, 8.0, 7.0);
        assertEquals(8.00, r.getAverageScore(), 0.001);
        assertEquals("Giỏi", r.getAcademicRank());

        CourseGrade bannedByAttendance = new CourseGrade("INT1339", "Lập trình mạng", 3, 0.0, 9.0, 9.0);
        assertEquals("F", bannedByAttendance.getLetterGrade());
        assertEquals(0.0, bannedByAttendance.getGpa4(), 0.001);
        assertFalse(bannedByAttendance.isPassed());

        CourseGrade failedFinal = new CourseGrade("INT1310", "Cơ sở dữ liệu", 3, 10.0, 10.0, 3.5);
        assertEquals("F", failedFinal.getLetterGrade());
        assertEquals(0.0, failedFinal.getGpa4(), 0.001);
        assertFalse(failedFinal.isPassed());

        StudentTranscript transcript = new StudentTranscript("SV001", "Vũ Khánh Bích", "D21CQCN01-N");
        transcript.addCourseGrade(new CourseGrade("INT1339", "Lập Trình Mạng", 3, 9.0, 8.5, 9.0));
        transcript.addCourseGrade(new CourseGrade("INT1340", "An Toàn Thông Tin", 3, 8.0, 8.0, 8.5));
        transcript.addCourseGrade(failedFinal);
        assertEquals(9, transcript.getRegisteredCredits());
        assertEquals(6, transcript.getTotalCredits());
    }

    @Test
    void cryptoHmacAntiReplayAndRateLimitingWorkProperly() throws Exception {
        SecurityManager.EncryptionAlgo prev = SecurityManager.getCurrentAlgo();
        try {
            SecurityManager.setCurrentAlgo(SecurityManager.EncryptionAlgo.AES_256);
            String encAes = SecurityManager.encrypt("Vũ Khánh Bích", "QLSV_KEY");
            assertTrue(encAes.startsWith("GCM:"));
            assertEquals("Vũ Khánh Bích", SecurityManager.decrypt(encAes, "QLSV_KEY"));

            SecurityManager.setCurrentAlgo(SecurityManager.EncryptionAlgo.DES);
            assertEquals("Vũ Khánh Bích", SecurityManager.decrypt(encAes, "QLSV_KEY"));

            String salt = PasswordHasher.generateSalt();
            String hash = PasswordHasher.hashPassword("ptit123456", salt);
            assertTrue(PasswordHasher.verifyPassword("ptit123456", salt, hash));
            assertFalse(PasswordHasher.verifyPassword("wrongpass", salt, hash));

            UDPPacket pkt = UDPPacket.createAddStudent("{\"studentId\":\"SV001\"}", "token123");
            pkt.toBytes();
            assertTrue(pkt.verifyIntegrity());
            pkt.setPayload("{\"studentId\":\"SV001\",\"hackedScore\":10.0}");
            assertFalse(pkt.verifyIntegrity());

            UDPPacket tokenPkt = UDPPacket.createAddStudent("{\"studentId\":\"SV001\"}", "valid-teacher-token");
            tokenPkt.toBytes();
            tokenPkt.setToken("hijacked-admin-token");
            assertFalse(tokenPkt.verifyIntegrity());

            UDPPacket respPkt = UDPPacket.createLoginResponse(false, "Sai mật khẩu", null, null);
            respPkt.toBytes();
            respPkt.setSuccess(true);
            assertFalse(respPkt.verifyIntegrity());

            UDPPacket unsigned = UDPPacket.createAddStudent("{}", "t");
            unsigned.setHmacSignature("");
            assertFalse(unsigned.verifyIntegrity());
            unsigned.setTimestamp(0L);
            assertFalse(unsigned.isReplayValid());

            GradeAppeal appeal = new GradeAppeal(101, "SV001", "INT1339", "Phúc khảo", "CHỜ DUYỆT", "", "2026-11-24");
            appeal.setStatus("ĐÃ DUYỆT NÂNG ĐIỂM");
            assertEquals("ĐÃ DUYỆT NÂNG ĐIỂM", appeal.getStatus());

            SessionManager sm = SessionManager.getInstance();
            String testKey = "10.0.0.99:bot-token";
            sm.clearSpamState(testKey);
            for (int i = 1; i <= SessionManager.MAX_MUTATIONS_PER_10_SEC; i++) {
                assertNull(sm.checkPacketSpamLimit(testKey, true));
            }
            assertNotNull(sm.checkPacketSpamLimit(testKey, true));
            sm.clearSpamState(testKey);

            DESEncryption.validateStrictEightByteKey("PTIT2026");
        } finally {
            SecurityManager.setCurrentAlgo(prev);
        }
    }
}
