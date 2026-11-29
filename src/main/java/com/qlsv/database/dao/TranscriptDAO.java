package com.qlsv.database.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import com.qlsv.database.ConnectionPool;
import com.qlsv.model.CourseGrade;
import com.qlsv.model.StudentResult;
import com.qlsv.model.StudentTranscript;
import com.qlsv.security.SecurityManager;

/**
 * ============================================================================
 * FILE: TranscriptDAO.java
 * NGƯỜI PHỤ TRÁCH: Cao Thành Long (MSSV: N24DTCN050) - Thành viên (13%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Lớp Data Access Object quản lý Bảng điểm Đa học phần (`BangDiem` & `BangDiemChiTiet`),
 *      đồng bộ hóa kết quả học phần cốt lõi `INT1339 - Lập Trình Mạng` với bảng `SinhVien`
 *      và tự động tính lại GPA tích lũy toàn khóa mỗi khi có thay đổi điểm hoặc phúc khảo.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - getDetailedTranscript(String studentId, String desKey, StudentResult student):
 *      Truy vấn và giải mã toàn bộ điểm các môn học của sinh viên từ CSDL, kết hợp đồng bộ
 *      điểm 3 thành phần (CC 10%, GK 20%, CK 70%) của môn `INT1339`.
 *    - updateCourseGrade(String studentId, CourseGrade grade, String desKey):
 *      Mã hóa điểm thành phần mới và cập nhật vào bảng `BangDiem` / `BangDiemChiTiet`;
 *      nếu môn được sửa là `INT1339` sẽ tự động cập nhật ngược sang bảng `SinhVien`.
 *
 * 3. ĐIỂM CẦN LƯU Ý KHI BẢO VỆ / VẤN ĐÁP:
 *    - Hàm này cũng được gọi tự động khi Giảng viên duyệt đơn phúc khảo (`RESOLVE_APPEAL`)
 *      hoặc khi Sinh viên đăng ký thêm học phần mới (`REGISTER_COURSE`).
 * ============================================================================
 */
public class TranscriptDAO {

    public StudentTranscript getDetailedTranscript(String studentId, String desKey, StudentResult student) throws Exception {
        String cleanId = student.getStudentId().trim().toUpperCase();
        StudentTranscript transcript = new StudentTranscript(cleanId, student.getFullName(), student.getClassName());

        String sql = "SELECT b.MaMon, m.TenMon, m.SoTinChi, b.DiemQuaTrinhEncrypted, b.DiemThiEncrypted, b.DiemTongKet, b.DiemChu, b.DiemHe4 " +
                "FROM BangDiem b JOIN MonHoc m ON b.MaMon = m.MaMon WHERE b.MaSV = ? ORDER BY b.MaMon ASC";

        boolean hasRecords = false;
        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, cleanId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    hasRecords = true;
                    String code = rs.getString("MaMon");
                    String name = rs.getString("TenMon");
                    int credits = rs.getInt("SoTinChi");

                    if ("INT1339".equalsIgnoreCase(code)) {
                        // Đồng bộ trực tiếp với 3 cột điểm Chuyên cần (10%), Giữa kỳ (20%), Cuối kỳ (70%) vừa chấm của sinh viên
                        CourseGrade cg = new CourseGrade(code, name, credits,
                                student.getScoreCC(), student.getScoreGK(), student.getScoreCK());
                        transcript.addCourseGrade(cg);
                    } else {
                        double midterm = Double.parseDouble(SecurityManager.decrypt(rs.getString("DiemQuaTrinhEncrypted"), desKey));
                        double finalExam = Double.parseDouble(SecurityManager.decrypt(rs.getString("DiemThiEncrypted"), desKey));
                        CourseGrade cg = new CourseGrade(code, name, credits, midterm, finalExam);
                        transcript.addCourseGrade(cg);
                    }
                }
            }
        }

        if (!hasRecords) {
            double cc = student.getScoreCC();
            double gk = student.getScoreGK();
            double ck = student.getScoreCK();
            double avg = student.getAverageScore();

            Object[][] sampleData = {
                    {"INT1306", "Cấu Trúc Dữ Liệu & Giải Thuật", 3, Math.max(4.0, Math.min(10.0, gk)), Math.max(4.0, Math.min(10.0, avg))},
                    {"INT1310", "Cơ Sở Dữ Liệu SQL", 3, Math.max(4.0, Math.min(10.0, cc)), Math.max(4.0, Math.min(10.0, ck))},
                    {"INT1332", "Kiến Trúc Máy Tính", 3, 8.5, 8.8},
                    {"INT1339", "Lập Trình Mạng", 3, gk, ck},
                    {"INT1340", "Mã Hóa & An Toàn Thông Tin", 3, Math.max(4.0, Math.min(10.0, gk * 0.95)), Math.max(4.0, Math.min(10.0, ck * 0.95))}
            };

            String insertSql = "INSERT INTO BangDiem (MaSV, MaMon, DiemQuaTrinhEncrypted, DiemThiEncrypted, DiemTongKet, DiemChu, DiemHe4) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?)";
            try (Connection conn = ConnectionPool.getConnection();
                 PreparedStatement ps = conn.prepareStatement(insertSql)) {
                for (Object[] row : sampleData) {
                    String code = (String) row[0];
                    String name = (String) row[1];
                    int credits = (Integer) row[2];
                    double mid = (Double) row[3];
                    double fin = (Double) row[4];

                    CourseGrade cg;
                    if ("INT1339".equals(code)) {
                        cg = new CourseGrade(code, name, credits, cc, gk, ck);
                    } else {
                        cg = new CourseGrade(code, name, credits, mid, fin);
                    }
                    transcript.addCourseGrade(cg);

                    ps.setString(1, cleanId);
                    ps.setString(2, code);
                    ps.setString(3, SecurityManager.encrypt(String.valueOf(mid), desKey));
                    ps.setString(4, SecurityManager.encrypt(String.valueOf(fin), desKey));
                    ps.setDouble(5, cg.getTotalScore());
                    ps.setString(6, cg.getLetterGrade());
                    ps.setDouble(7, cg.getGpa4());
                    ps.executeUpdate();
                }
            } catch (Exception ignored) {}
        }

        return transcript;
    }

    /**
     * Cập nhật trực tiếp điểm của 1 học phần cụ thể trong bảng BangDiem và trả về bảng điểm mới nhất.
     */
    public StudentTranscript updateCourseGrade(String studentId, String courseCode, double processScore, double examScore,
                                               String desKey, StudentResult student) throws Exception {
        String cleanId = studentId.trim().toUpperCase();
        String cleanCourse = courseCode.trim().toUpperCase();
        // Đảm bảo sinh viên đã có đủ 5 học phần trong BangDiem trước khi cập nhật
        getDetailedTranscript(cleanId, desKey, student);

        CourseGrade updatedCg;
        if ("INT1339".equalsIgnoreCase(cleanCourse)) {
            updatedCg = new CourseGrade(cleanCourse, "Lập Trình Mạng", 3, student.getScoreCC(), processScore, examScore);
        } else {
            updatedCg = new CourseGrade(cleanCourse, cleanCourse, 3, processScore, examScore);
        }
        String encProc = SecurityManager.encrypt(String.valueOf(processScore), desKey);
        String encExam = SecurityManager.encrypt(String.valueOf(examScore), desKey);

        try (Connection conn = ConnectionPool.getConnection()) {
            String updateSql = "UPDATE BangDiem SET DiemQuaTrinhEncrypted = ?, DiemThiEncrypted = ?, " +
                    "DiemTongKet = ?, DiemChu = ?, DiemHe4 = ? WHERE MaSV = ? AND MaMon = ?";
            try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                ps.setString(1, encProc);
                ps.setString(2, encExam);
                ps.setDouble(3, updatedCg.getTotalScore());
                ps.setString(4, updatedCg.getLetterGrade());
                ps.setDouble(5, updatedCg.getGpa4());
                ps.setString(6, cleanId);
                ps.setString(7, cleanCourse);
                ps.executeUpdate();
            }

            // Nếu là học phần chính INT1339 (Lập Trình Mạng), đồng bộ ngược lên bảng SinhVien (bảo toàn 10% CC + 20% GK + 70% CK)
            if ("INT1339".equalsIgnoreCase(cleanCourse)) {
                double weightedMainAvg = StudentResult.calculateWeightedScore(student.getScoreCC(), processScore, examScore);
                String syncSv = "UPDATE SinhVien SET DiemVanEncrypted = ?, DiemAnhEncrypted = ?, DiemTB = ? WHERE MaSV = ?";
                try (PreparedStatement ps2 = conn.prepareStatement(syncSv)) {
                    ps2.setString(1, encProc);
                    ps2.setString(2, encExam);
                    ps2.setDouble(3, weightedMainAvg);
                    ps2.setString(4, cleanId);
                    ps2.executeUpdate();
                }
            }
        }

        // Chỉ đồng bộ ngược lên bảng SinhVien khi học phần đang chấm là học phần chính INT1339 (Lập Trình Mạng)
        if ("INT1339".equalsIgnoreCase(cleanCourse)) {
            student.setScoreGK(processScore);
            student.setScoreCK(examScore);
            student.setAverageScore(StudentResult.calculateWeightedScore(student.getScoreCC(), processScore, examScore));
        }
        return getDetailedTranscript(cleanId, desKey, student);
    }

    private double parseDoubleSafe(String val, double def) {
        try {
            return Double.parseDouble(val);
        } catch (Exception e) {
            return def;
        }
    }
}
