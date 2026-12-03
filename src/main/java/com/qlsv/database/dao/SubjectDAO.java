package com.qlsv.database.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

import com.qlsv.database.ConnectionPool;

/**
 * ============================================================================
 * FILE: SubjectDAO.java
 * NGƯỜI PHỤ TRÁCH: Hồ Quốc Khải (MSSV: N24DTCN042) - Thành viên (12%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Lớp Data Access Object quản lý danh mục Học phần đào tạo (`MonHoc`) của Học viện PTIT.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - initDefaultSubjects(): Kiểm tra bảng `MonHoc` khi khởi động Server; nếu trống sẽ tự động
 *      nạp 5 học phần chuẩn ngành CNTT (mỗi môn 3 tín chỉ):
 *      + INT1339: Lập Trình Mạng (3 TC)
 *      + INT1340: Mã Hóa & An Toàn Thông Tin (3 TC)
 *      + INT1310: Cơ Sở Dữ Liệu SQL (3 TC)
 *      + INT1306: Cấu Trúc Dữ Liệu & Giải Thuật (3 TC)
 *      + INT1332: Kiến Trúc Máy Tính (3 TC)
 *
 * 3. ĐIỂM CẦN LƯU Ý KHI BẢO VỆ / VẤN ĐÁP:
 *    - Cột `SoTinChi` trong bảng `MonHoc` được dùng làm trọng số khi tính Điểm trung bình
 *      tích lũy đa học phần (Credit-Weighted GPA) trong `TranscriptDAO` và `StudentResult`.
 * ============================================================================
 */
public class SubjectDAO {

    public void initDefaultSubjects() {
        String checkCourse = "SELECT COUNT(*) FROM MonHoc";
        try (Connection conn = ConnectionPool.getConnection();
             Statement s = conn.createStatement();
             ResultSet rs = s.executeQuery(checkCourse)) {

            if (rs.next() && rs.getInt(1) == 0) {
                String insertCourse = "INSERT INTO MonHoc (MaMon, TenMon, SoTinChi) VALUES (?, ?, ?)";
                try (PreparedStatement ps = conn.prepareStatement(insertCourse)) {
                    Object[][] courses = {
                            {"INT1339", "Lập Trình Mạng", 3},
                            {"INT1340", "Mã Hóa & An Toàn Thông Tin", 3},
                            {"INT1310", "Cơ Sở Dữ Liệu SQL", 3},
                            {"INT1306", "Cấu Trúc Dữ Liệu & Giải Thuật", 3},
                            {"INT1332", "Kiến Trúc Máy Tính", 3},
                            {"INT1319", "Hệ điều hành (Operating Systems)", 3},
                            {"INT1358", "Cơ sở dữ liệu phân tán", 3},
                            {"INT1408", "Trí tuệ nhân tạo ứng dụng", 3},
                            {"BAS1224", "Tiếng Anh chuyên ngành CNTT", 2},
                            {"SKD1102", "Kỹ năng làm việc nhóm & Thuyết trình", 2}
                    };
                    for (Object[] c : courses) {
                        ps.setString(1, (String) c[0]);
                        ps.setString(2, (String) c[1]);
                        ps.setInt(3, (Integer) c[2]);
                        ps.executeUpdate();
                    }
                }
            }
        } catch (Exception ignored) {}
    }
}

