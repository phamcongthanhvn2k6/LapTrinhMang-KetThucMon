package com.qlsv.network;

import com.qlsv.client.UDPClient;
import com.qlsv.database.DatabaseManager;
import com.qlsv.model.SqlConfig;
import com.qlsv.model.StudentData;
import com.qlsv.model.StudentResult;
import com.qlsv.model.UserAccount;
import com.qlsv.server.UDPServer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class FullSystemIntegrationTest {

    @Test
    void fullTopic12EndToEndFlowWithH2AndDes() throws Exception {
        DatabaseManager.getInstance().closeConnection();
        int testPort = 19877;
        UDPServer server = new UDPServer(testPort);
        server.start();
        Thread.sleep(300);

        try (UDPClient client = new UDPClient("127.0.0.1", testPort)) {
            assertFalse(DatabaseManager.getInstance().isConnected(), "Server must NOT auto-connect DB on startup");
            assertTrue(client.pingServer());
            assertFalse(client.isServerDbConnected());

            SqlConfig h2Config = new SqlConfig(
                    SqlConfig.DbType.H2_EMBEDDED,
                    "localhost", 0, "mem_full_sys_" + System.nanoTime(), "sa", "");
            UDPPacket dbResp = client.connectDatabase(h2Config);
            assertNotNull(dbResp);
            assertTrue(dbResp.isSuccess(), dbResp.getMessage());

            DatabaseManager.getInstance().verifyAndUnlockKey("QLSV_KEY");
            assertTrue(DatabaseManager.getInstance().isDesKeyUnlocked());

            UserAccount gv = client.login("giangvien", "ptit123");
            assertNotNull(gv);
            assertEquals(UserAccount.Role.GIANGVIEN, gv.getRole());

            StudentResult r1 = client.sendStudentData(new StudentData("SV001", "Nguyễn Văn An", 9.0, 8.0, 7.0));
            StudentResult r2 = client.sendStudentData(new StudentData("SV002", "Lê Thị Bình", 6.5, 7.5, 8.5));
            StudentResult r3 = client.sendStudentData(new StudentData("SV003", "Phạm Minh Cường", 10.0, 9.0, 9.5));

            assertEquals(8.00, r1.getAverageScore(), 0.01);
            assertEquals(7.50, r2.getAverageScore(), 0.01);
            assertEquals(9.50, r3.getAverageScore(), 0.01);

            List<DatabaseManager.EncryptedRecord> records = DatabaseManager.getInstance().getAllRecordsForInspection();
            assertEquals(3, records.size());
            for (DatabaseManager.EncryptedRecord rec : records) {
                assertNotEquals(rec.hoTenEncrypted, rec.hoTenDecrypted);
                assertNotEquals("9.0", rec.diemToanEncrypted);
            }
        } finally {
            server.stop();
            DatabaseManager.getInstance().closeConnection();
        }
    }
}
