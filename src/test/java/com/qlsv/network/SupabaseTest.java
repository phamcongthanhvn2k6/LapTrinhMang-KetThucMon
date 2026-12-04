package com.qlsv.network;

import com.qlsv.database.DatabaseConfigLoader;
import com.qlsv.database.DatabaseManager;
import com.qlsv.model.PageResult;
import com.qlsv.model.SqlConfig;
import com.qlsv.model.StudentData;
import com.qlsv.model.StudentResult;

/**
 * Manual diagnostic runner for verifying a configured PostgreSQL/Supabase database.
 * Reads credentials from environment variables (`QLSV_DB_HOST`, `QLSV_DB_PORT`,
 * `QLSV_DB_NAME`, `QLSV_DB_USER`, `QLSV_DB_PASS`) or `db.properties` — never hardcodes secrets.
 */
public class SupabaseTest {
    public static void main(String[] args) {
        System.out.println("========== KIỂM TRA KẾT NỐI CSDL ĐÁM MÂY (EXTERNAL CONFIG) ==========");

        String host = System.getenv("QLSV_DB_HOST");
        String portStr = System.getenv("QLSV_DB_PORT");
        String dbName = System.getenv("QLSV_DB_NAME");
        String user = System.getenv("QLSV_DB_USER");
        String pass = System.getenv("QLSV_DB_PASS");
        String desKey = System.getenv("QLSV_DES_KEY");

        SqlConfig config;
        if (host != null && !host.isBlank() && user != null && pass != null) {
            int port = (portStr != null && !portStr.isBlank()) ? Integer.parseInt(portStr.trim()) : 6543;
            config = new SqlConfig(SqlConfig.DbType.POSTGRESQL, host.trim(), port,
                    (dbName != null && !dbName.isBlank()) ? dbName.trim() : "postgres",
                    user.trim(), pass);
        } else {
            config = DatabaseConfigLoader.loadConfig();
        }

        if (desKey == null || desKey.isBlank()) {
            System.err.println("Vui lòng đặt biến môi trường QLSV_DES_KEY (đúng 8 bytes) trước khi chạy kiểm tra.");
            return;
        }

        try {
            if (DatabaseManager.getInstance().connect(config)) {
                DatabaseManager.getInstance().verifyAndUnlockKey(desKey);
                System.out.println("===> KẾT NỐI THÀNH CÔNG VỚI CONFIG: " + config);

                StudentData student = new StudentData("SV888", "Nguyễn Văn Kiểm Thử", 9.0, 9.5, 10.0);
                StudentResult result = DatabaseManager.getInstance().saveStudentEncryptedAndCalculateResult(student);
                System.out.printf("Đã lưu CSDL thành công: Mã SV=%s | ĐTB=%.2f%n", result.getStudentId(), result.getAverageScore());

                PageResult<StudentResult> p1 = DatabaseManager.getInstance().getStudentsPaged(1, 20);
                System.out.printf("===> TEST PHÂN TRANG: Trang %d/%d | Tổng số SV: %d%n",
                        p1.getCurrentPage(), p1.getTotalPages(), p1.getTotalItems());
            }
        } catch (Exception e) {
            System.err.println("Kết nối/Kiểm tra thất bại: " + e.getMessage());
        } finally {
            DatabaseManager.getInstance().closeConnection();
        }
    }
}
