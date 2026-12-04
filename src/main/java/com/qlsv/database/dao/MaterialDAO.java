package com.qlsv.database.dao;

import com.qlsv.database.ConnectionPool;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * ============================================================================
 * FILE: MaterialDAO.java
 * NGƯỜI PHỤ TRÁCH: Hồ Quốc Khải (MSSV: N24DTCN042) - Thành viên (12%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Lớp Data Access Object quản lý bảng TaiLieuMonHoc trong CSDL SQL, lưu trữ bền vững
 *      nội dung Đề cương ôn tập học phần phục vụ chức năng Truyền tệp phân mảnh RUDP Chunking.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - initDefaultMaterialsIfEmpty(): Nạp sẵn đề cương chuẩn môn INT1339 và INT1340 nếu bảng trống.
 *    - getMaterialContent(courseCode): Truy xuất nội dung đề cương để Server cắt mảnh RUDP gửi xuống Client.
 *    - upsertMaterial(courseCode, content, updatedBy): Cho phép Giảng viên cập nhật hoặc đăng mới đề cương.
 * ============================================================================
 */
public class MaterialDAO {

    private static final String DEFAULT_INT1339 =
            "======================================================================\n" +
            "   HỌC VIỆN CÔNG NGHỆ BƯU CHÍNH VIỄN THÔNG (PTIT) - KHOA CNTT 1\n" +
            "   ĐỀ CƯƠNG CHI TIẾT & TÀI LIỆU ÔN TẬP HỌC PHẦN: LẬP TRÌNH MẠNG\n" +
            "   Mã học phần: INT1339  |  Số tín chỉ: 03 (2 LT + 1 TH)\n" +
            "======================================================================\n\n" +
            "1. MỤC TIÊU HỌC PHẦN:\n" +
            "   - Nắm vững kiến trúc phân tầng TCP/IP, lập trình Socket TCP & UDP.\n" +
            "   - Thiết kế giao thức truyền thông tin cậy RUDP (Sequence, ACK, ARQ, GZIP).\n" +
            "   - Bảo mật dữ liệu đường truyền với HMAC-SHA256, DES và AES-256-GCM.\n\n" +
            "2. NỘI DUNG ÔN TẬP TRỌNG TÂM:\n" +
            "   - Chương 1: Quản lý luồng I/O và Đa luồng (ThreadPoolExecutor, SwingWorker).\n" +
            "   - Chương 2: Lập trình DatagramSocket & DatagramPacket (UDP Unicast/Push).\n" +
            "   - Chương 3: Cơ chế chống mất gói Stop-and-Wait ARQ & Idempotent Cache.\n" +
            "   - Chương 4: Tích hợp JDBC HikariCP & An toàn dữ liệu CSDL phân tán.\n";

    private static final String DEFAULT_INT1340 =
            "======================================================================\n" +
            "   ĐỀ CƯƠNG HỌC PHẦN: MÃ HÓA & AN TOÀN THÔNG TIN (INT1340 - 3 TÍN CHỈ)\n" +
            "======================================================================\n" +
            "- Trọng tâm 1: Mã hóa khối đối xứng DES (56-bit) & AES-256-GCM (128-bit Tag).\n" +
            "- Trọng tâm 2: Hàm băm mật mã SHA-256, PBKDF2 & Mã xác thực HMAC-SHA256.\n" +
            "- Trọng tâm 3: Phòng chống Replay Attack, Brute-Force & Lưu vết Audit Trail.\n";

    private static final String DEFAULT_INT1310 =
            "======================================================================\n" +
            "   ĐỀ CƯƠNG HỌC PHẦN: CƠ SỞ DỮ LIỆU SQL (INT1310 - 3 TÍN CHỈ)\n" +
            "======================================================================\n" +
            "- Thiết kế lược đồ ERD chuẩn 3NF, Giao dịch ACID (Commit / Rollback).\n" +
            "- Tối ưu truy vấn phân trang LIMIT/OFFSET và quản lý HikariCP Connection Pool.\n";

    public void initDefaultMaterialsIfEmpty() {
        try (Connection conn = ConnectionPool.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM TaiLieuMonHoc")) {
            if (rs.next() && rs.getInt(1) == 0) {
                saveMaterial("INT1339", DEFAULT_INT1339, "system");
                saveMaterial("INT1340", DEFAULT_INT1340, "system");
                saveMaterial("INT1310", DEFAULT_INT1310, "system");
            }
        } catch (Exception ignored) {}
    }

    public String getMaterial(String courseCode) {
        String clean = (courseCode != null) ? courseCode.trim().toUpperCase() : "INT1339";
        String sql = "SELECT NoiDung FROM TaiLieuMonHoc WHERE MaMon = ?";
        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, clean);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getString("NoiDung");
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    public void saveMaterial(String courseCode, String content, String updatedBy) throws Exception {
        String clean = courseCode.trim().toUpperCase();
        String user = (updatedBy != null && !updatedBy.isBlank()) ? updatedBy : "system";
        try (Connection conn = ConnectionPool.getConnection()) {
            String updateSql = "UPDATE TaiLieuMonHoc SET NoiDung = ?, UpdatedBy = ?, UpdatedAt = CURRENT_TIMESTAMP WHERE MaMon = ?";
            try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                ps.setString(1, content);
                ps.setString(2, user);
                ps.setString(3, clean);
                if (ps.executeUpdate() > 0) {
                    return;
                }
            }
            String insertSql = "INSERT INTO TaiLieuMonHoc (MaMon, NoiDung, UpdatedBy) VALUES (?, ?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
                ps.setString(1, clean);
                ps.setString(2, content);
                ps.setString(3, user);
                ps.executeUpdate();
            }
        }
    }
}
