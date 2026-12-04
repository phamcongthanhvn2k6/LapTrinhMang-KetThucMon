package com.qlsv.network;

import com.qlsv.client.UDPClient;
import com.qlsv.database.DatabaseManager;
import com.qlsv.model.GradeAppeal;
import com.qlsv.model.SqlConfig;
import com.qlsv.model.StudentData;
import com.qlsv.model.StudentResult;
import com.qlsv.model.StudentTranscript;
import com.qlsv.model.UserAccount;
import com.qlsv.security.DESEncryption;
import com.qlsv.security.SecurityManager;
import com.qlsv.server.SessionManager;
import com.qlsv.server.UDPServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class UdpProtocolAndSecurityIntegrationTest {

    private UDPServer server;
    private int port;
    private String dbName;

    @BeforeEach
    void setup() throws Exception {
        DatabaseManager.getInstance().closeConnection();
        DatabaseManager.getInstance().lockDesKey();
        SecurityManager.setCurrentAlgo(SecurityManager.EncryptionAlgo.DES);
        port = 19900 + (int) (System.nanoTime() % 500);
        dbName = "mem_int_" + System.nanoTime();
        server = new UDPServer(port);
        server.start();
        Thread.sleep(200);
    }

    @AfterEach
    void teardown() {
        if (server != null) {
            server.stop();
        }
        DatabaseManager.getInstance().lockDesKey();
        DatabaseManager.getInstance().closeConnection();
        SecurityManager.setCurrentAlgo(SecurityManager.EncryptionAlgo.DES);
    }

    private void connectH2AndUnlock(UDPClient client) throws Exception {
        SqlConfig h2 = new SqlConfig(SqlConfig.DbType.H2_EMBEDDED, "localhost", 0, dbName, "sa", "");
        UDPPacket resp = client.connectDatabase(h2);
        assertNotNull(resp);
        assertTrue(resp.isSuccess(), resp.getMessage());
        DatabaseManager.getInstance().verifyAndUnlockKey("QLSV_KEY");
    }

    @Test
    void serverStartsWithoutAutoConnectingDbAndPingFailsOnDeadPort() throws Exception {
        assertFalse(DatabaseManager.getInstance().isConnected());

        try (UDPClient deadClient = new UDPClient("127.0.0.1", 19999)) {
            Exception timeout = assertThrows(Exception.class, deadClient::pingServer);
            assertTrue(timeout.getMessage().contains("Hết thời gian chờ") || timeout.getMessage().contains("timed out"));
        }

        try (UDPClient client = new UDPClient("127.0.0.1", port)) {
            assertTrue(client.pingServer());
            assertFalse(client.isServerDbConnected());
        }
    }

    @Test
    void connectDbRejectsInvalidSqlCredentialsWithoutSilentH2Fallback() throws Exception {
        try (UDPClient client = new UDPClient("127.0.0.1", port)) {
            SqlConfig invalidPg = new SqlConfig(
                    SqlConfig.DbType.POSTGRESQL, "127.0.0.1", 19998, "no_such_db", "bad_user", "bad_pass");
            UDPPacket resp = client.connectDatabase(invalidPg);
            assertNotNull(resp);
            assertFalse(resp.isSuccess());
            assertFalse(DatabaseManager.getInstance().isConnected());
            assertFalse(client.isServerDbConnected());
        }
    }

    @Test
    void writeBlockedWhileDesLockedThenUnlockedAndVerifiedStandardDes() throws Exception {
        try (UDPClient client = new UDPClient("127.0.0.1", port)) {
            SqlConfig h2 = new SqlConfig(SqlConfig.DbType.H2_EMBEDDED, "localhost", 0, dbName, "sa", "");
            assertTrue(client.connectDatabase(h2).isSuccess());
            assertFalse(DatabaseManager.getInstance().isDesKeyUnlocked());

            UserAccount gv = client.login("giangvien", "ptit123");
            assertNotNull(gv);

            // Must refuse write while Server DES key is locked
            Exception lockedErr = assertThrows(Exception.class, () ->
                    client.sendStudentData(new StudentData("SV100", "Trần Quốc Bảo", 9.0, 8.0, 7.0)));
            assertTrue(lockedErr.getMessage().contains("KHÓA BẢO MẬT DES"));

            // Unlock cleanly on empty/seed DB
            DatabaseManager.getInstance().verifyAndUnlockKey("QLSV_KEY");
            assertTrue(DatabaseManager.getInstance().isDesKeyUnlocked());

            StudentResult saved = client.sendStudentData(new StudentData("SV100", "Trần Quốc Bảo", 9.0, 8.0, 7.0));
            assertEquals(8.00, saved.getAverageScore(), 0.01);

            // Verify raw encrypted record uses standard DES/ECB/PKCS5Padding
            List<DatabaseManager.EncryptedRecord> recs = DatabaseManager.getInstance().getAllRecordsForInspection();
            DatabaseManager.EncryptedRecord sv100 = recs.stream()
                    .filter(r -> "SV100".equals(r.maSV)).findFirst().orElseThrow();
            assertEquals("Trần Quốc Bảo", DESEncryption.decrypt(sv100.hoTenEncrypted, "QLSV_KEY"));

            // Re-lock and verify wrong key fails cleanly without flipping unlocked state
            DatabaseManager.getInstance().lockDesKey();
            assertThrows(Exception.class, () -> DatabaseManager.getInstance().verifyAndUnlockKey("WRONGKEY"));
            assertFalse(DatabaseManager.getInstance().isDesKeyUnlocked());

            // Unlock with AES-256 mode when rotated
            DatabaseManager.getInstance().verifyAndUnlockKey("QLSV_KEY");
            DatabaseManager.getInstance().rotateEncryptionForAllRecords("AES_MASTER_KEY_256",
                    SecurityManager.EncryptionAlgo.AES_256);
            DatabaseManager.getInstance().lockDesKey();
            DatabaseManager.getInstance().verifyAndUnlockKey("AES_MASTER_KEY_256");
            assertTrue(DatabaseManager.getInstance().isDesKeyUnlocked());
        }
    }

    @Test
    void authScrubsPasswordHashSaltAndBlocksBackdoors() throws Exception {
        try (UDPClient client = new UDPClient("127.0.0.1", port)) {
            connectH2AndUnlock(client);

            // 1. Backdoor SV999/ptit123 must NOT log in
            assertThrows(Exception.class, () -> client.login("SV999", "ptit123"));

            // 2. Backdoor invite code "ptit123" must NOT allow GIANGVIEN registration
            SessionManager.getInstance().clearSpamState("127.0.0.1");
            Exception gvRegErr = assertThrows(Exception.class, () ->
                    client.registerAccount("rogue_gv", "SecretPass1", "GIANGVIEN", "", "Rogue", "r@ptit.edu.vn", "ptit123"));
            assertTrue(gvRegErr.getMessage().contains("BẢO MẬT PHÂN QUYỀN"));

            // 3. Student registration must require existing MaSV in SinhVien
            SessionManager.getInstance().clearSpamState("127.0.0.1");
            Exception svRegErr = assertThrows(Exception.class, () ->
                    client.registerAccount("rogue_sv", "SecretPass1", "HOCSINH", "NO_SUCH_SV", "Fake SV", "f@ptit.edu.vn", ""));
            assertTrue(svRegErr.getMessage().contains("chưa tồn tại trong hồ sơ SinhVien"));

            // 4. LOGIN_RESPONSE must strip passwordHash and salt
            UserAccount gv = client.login("giangvien", "ptit123");
            assertEquals("", gv.getPasswordHash());
            assertEquals("", gv.getSalt());
        }
    }

    @Test
    void appealsMaterialsAndGradeLockPersistInSqlAndLargeListChunksExceed64Kb() throws Exception {
        try (UDPClient gvClient = new UDPClient("127.0.0.1", port);
             UDPClient svClient = new UDPClient("127.0.0.1", port)) {
            connectH2AndUnlock(gvClient);
            gvClient.login("giangvien", "ptit123");

            // Large batch > 64KB chunked test (220 students -> JSON > 64KB raw, chunked safely over UDP)
            List<StudentData> batch = new ArrayList<>();
            for (int i = 1; i <= 220; i++) {
                char c1 = (char) ('A' + ((i - 1) / 26));
                char c2 = (char) ('A' + ((i - 1) % 26));
                batch.add(new StudentData(String.format("SV%03d", i), "Nguyễn Văn Mẫu " + c1 + c2, 8.0, 8.5, 9.0));
            }
            int imported = gvClient.importStudentsFromExcel(batch);
            assertEquals(220, imported);

            List<StudentResult> all = gvClient.getAllStudents();
            assertEquals(220, all.size());

            // 1. Multi-chunk MATERIAL_CHUNK transfer + SQL persistence
            String multiChunkSyllabus = "NOI_DUNG_DE_CUONG_INT1339_PTIT_RUDP".repeat(120);
            gvClient.uploadCourseMaterial("INT1339", multiChunkSyllabus);
            assertTrue(gvClient.toggleGradeLock(true));

            svClient.login("student", "ptit123");
            SessionManager.getInstance().clearSpamState("SV001");
            svClient.submitGradeAppeal("SV001", "INT1340", "Xin chấm phúc khảo lại bài thi An toàn thông tin.");

            // Unlock gradebook so we don't pollute anything else
            gvClient.toggleGradeLock(false);

            // Verify persisted directly in SQL even on a fresh DAO query (survives server RAM wipe)
            List<GradeAppeal> persistedAppeals = DatabaseManager.getInstance().getGradeAppealsByStudent("SV001");
            assertTrue(persistedAppeals.stream().anyMatch(a -> "INT1340".equals(a.getCourseCode())));
            assertEquals(multiChunkSyllabus, DatabaseManager.getInstance().getCourseMaterial("INT1339"));
            assertEquals(multiChunkSyllabus, svClient.downloadCourseMaterialChunked("INT1339", null));

            // 2. Wire-level CHUNK_FRAME test (>55KB even after GZIP via high-entropy pseudo-random text)
            StringBuilder highEntropy = new StringBuilder(68_000);
            java.util.Random rng = new java.util.Random(42L);
            for (int i = 0; i < 66_000; i++) {
                highEntropy.append((char) ('A' + rng.nextInt(26)));
            }
            String wirePayload = highEntropy.toString();
            gvClient.uploadCourseMaterial("INT1340", wirePayload);
            assertEquals(wirePayload, DatabaseManager.getInstance().getCourseMaterial("INT1340"));

            // 3. Unknown course material returns null rather than silently returning INT1339
            assertNull(DatabaseManager.getInstance().getCourseMaterial("INT9999"));
        }
    }

    @Test
    void multiDialectSqlBuildersProduceValidQueriesForSqlServerAndStandardDialects() {
        String mssqlStudents = com.qlsv.database.dao.StudentDAO.buildPagedStudentsSql(SqlConfig.DbType.SQL_SERVER);
        assertTrue(mssqlStudents.contains("OFFSET ? ROWS FETCH NEXT ? ROWS ONLY"));
        assertFalse(mssqlStudents.contains("LIMIT ?"));

        String mysqlStudents = com.qlsv.database.dao.StudentDAO.buildPagedStudentsSql(SqlConfig.DbType.MYSQL);
        assertTrue(mysqlStudents.contains("LIMIT ? OFFSET ?"));

        String mssqlAudit = com.qlsv.database.dao.AuditDAO.buildRecentAuditSql(SqlConfig.DbType.SQL_SERVER);
        assertTrue(mssqlAudit.contains("SELECT TOP (?)"));

        String h2Audit = com.qlsv.database.dao.AuditDAO.buildRecentAuditSql(SqlConfig.DbType.H2_EMBEDDED);
        assertTrue(h2Audit.contains("LIMIT ?"));
    }

    @Test
    void databaseSwitchResetsKeysAndSessionsUnseededCourseUpdatesCleanlyAndInvalidChunkReturnsError() throws Exception {
        try (UDPClient client = new UDPClient("127.0.0.1", port)) {
            connectH2AndUnlock(client);
            UserAccount gv = client.login("giangvien", "ptit123");
            assertNotNull(gv);
            String oldToken = client.getSessionToken();
            assertNotNull(SessionManager.getInstance().getSession(oldToken));

            // Ensure SV001 exists and INT1408 (outside initial 5-course seed) updates cleanly
            client.sendStudentData(new StudentData("SV001", "Nguyễn Văn An", 8.0, 8.5, 9.0));
            StudentTranscript transcript = client.updateCourseGrade("SV001", "INT1408", 8.0, 9.0);
            assertNotNull(transcript);
            assertTrue(transcript.getGrades().stream().anyMatch(c -> "INT1408".equals(c.getCourseCode())));

            // Lock gradebook on DB #1
            assertTrue(client.toggleGradeLock(true));
            assertTrue(SessionManager.getInstance().isGradebookLocked());

            // Switch to DB #2 -> must re-lock DES key, clear old sessions, and sync gradebookLocked state
            SqlConfig secondDb = new SqlConfig(SqlConfig.DbType.H2_EMBEDDED, "localhost", 0, dbName + "_second", "sa", "");
            UDPPacket switchResp = client.connectDatabase(secondDb);
            assertTrue(switchResp.isSuccess(), switchResp.getMessage());
            assertFalse(DatabaseManager.getInstance().isDesKeyUnlocked());
            assertNull(SessionManager.getInstance().getSession(oldToken));
            assertFalse(SessionManager.getInstance().isGradebookLocked());

            // Out-of-bounds CHUNK_FRAME index must return ERROR packet cleanly instead of throwing inside UDPServer
            try (DatagramSocket rawSocket = new DatagramSocket()) {
                rawSocket.setSoTimeout(3000);
                UDPPacket badChunk = UDPPacket.createChunkFrame("bad-xfer", 5, 2, "abc");
                byte[] bytes = badChunk.toBytes();
                rawSocket.send(new DatagramPacket(bytes, bytes.length, InetAddress.getByName("127.0.0.1"), port));

                byte[] buf = new byte[8192];
                DatagramPacket rx = new DatagramPacket(buf, buf.length);
                rawSocket.receive(rx);
                UDPPacket err = UDPPacket.fromBytes(rx.getData(), rx.getLength());
                assertNotNull(err);
                assertEquals(PacketType.ERROR, err.getType());
                assertTrue(err.getMessage().contains("CHUNK_FRAME"));
            }
        }
    }
}
