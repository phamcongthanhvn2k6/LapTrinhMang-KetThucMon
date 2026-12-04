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
 * NGƯỜI PHỤ TRÁCH: Cao Thành Long (MSSV: N24DTCN050) - Thành viên
 * ============================================================================
 * Quản lý Bảng điểm Đa học phần Tín chỉ (BangDiem & MonHoc) tách biệt độc lập
 * với điểm 3 môn Toán, Văn, Anh trên bảng SinhVien (Đề tài 12).
 * ============================================================================
 */
public class TranscriptDAO {

    public StudentTranscript getDetailedTranscript(String studentId, String desKey, StudentResult student) throws Exception {
        String cleanId = student.getStudentId().trim().toUpperCase();
        StudentTranscript transcript = new StudentTranscript(cleanId, student.getFullName(), student.getClassName());

        String sql = "SELECT b.MaMon, m.TenMon, m.SoTinChi, b.DiemQuaTrinhEncrypted, b.DiemThiEncrypted " +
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
                    double midterm = Double.parseDouble(SecurityManager.decrypt(rs.getString("DiemQuaTrinhEncrypted"), desKey));
                    double finalExam = Double.parseDouble(SecurityManager.decrypt(rs.getString("DiemThiEncrypted"), desKey));
                    transcript.addCourseGrade(new CourseGrade(code, name, credits, midterm, finalExam));
                }
            }
        }

        if (!hasRecords) {
            double math = student.getScoreMath();
            double lit = student.getScoreLiterature();
            double eng = student.getScoreEnglish();
            double avg = student.getAverageScore();

            Object[][] sampleData = {
                    {"INT1306", "Cấu Trúc Dữ Liệu & Giải Thuật", 3, clampScore(math), clampScore(avg)},
                    {"INT1310", "Cơ Sở Dữ Liệu SQL", 3, clampScore(lit), clampScore(eng)},
                    {"INT1332", "Kiến Trúc Máy Tính", 3, 8.5, 8.8},
                    {"INT1339", "Lập Trình Mạng", 3, clampScore(lit), clampScore(eng)},
                    {"INT1340", "Mã Hóa & An Toàn Thông Tin", 3, clampScore(lit * 0.95), clampScore(eng * 0.95)}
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

                    CourseGrade cg = new CourseGrade(code, name, credits, mid, fin);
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
            }
        }

        return transcript;
    }

    private static double clampScore(double val) {
        return Math.round(Math.max(4.0, Math.min(10.0, val)) * 100.0) / 100.0;
    }

    /**
     * Cập nhật điểm riêng một học phần trong bảng BangDiem (không ghi đè điểm Toán/Văn/Anh của SinhVien).
     */
    public StudentTranscript updateCourseGrade(String studentId, String courseCode, double processScore, double examScore,
                                               String desKey, StudentResult student) throws Exception {
        String cleanId = studentId.trim().toUpperCase();
        String cleanCourse = courseCode.trim().toUpperCase();
        getDetailedTranscript(cleanId, desKey, student);

        CourseGrade updatedCg = new CourseGrade(cleanCourse, cleanCourse, 3, processScore, examScore);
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
                int rows = ps.executeUpdate();
                if (rows == 0) {
                    try (PreparedStatement psEnsureCourse = conn.prepareStatement(
                            "SELECT COUNT(*) FROM MonHoc WHERE MaMon = ?")) {
                        psEnsureCourse.setString(1, cleanCourse);
                        try (ResultSet rs = psEnsureCourse.executeQuery()) {
                            if (rs.next() && rs.getInt(1) == 0) {
                                try (PreparedStatement psMc = conn.prepareStatement(
                                        "INSERT INTO MonHoc (MaMon, TenMon, SoTinChi) VALUES (?, ?, ?)")) {
                                    psMc.setString(1, cleanCourse);
                                    psMc.setString(2, "Học phần " + cleanCourse);
                                    psMc.setInt(3, 3);
                                    psMc.executeUpdate();
                                }
                            }
                        }
                    }
                    String insertBd = "INSERT INTO BangDiem (MaSV, MaMon, DiemQuaTrinhEncrypted, DiemThiEncrypted, DiemTongKet, DiemChu, DiemHe4) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?)";
                    try (PreparedStatement psIn = conn.prepareStatement(insertBd)) {
                        psIn.setString(1, cleanId);
                        psIn.setString(2, cleanCourse);
                        psIn.setString(3, encProc);
                        psIn.setString(4, encExam);
                        psIn.setDouble(5, updatedCg.getTotalScore());
                        psIn.setString(6, updatedCg.getLetterGrade());
                        psIn.setDouble(7, updatedCg.getGpa4());
                        psIn.executeUpdate();
                    }
                }
            }
        }

        return getDetailedTranscript(cleanId, desKey, student);
    }
}
