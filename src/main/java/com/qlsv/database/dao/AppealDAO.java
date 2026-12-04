package com.qlsv.database.dao;

import com.qlsv.database.ConnectionPool;
import com.qlsv.model.GradeAppeal;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * ============================================================================
 * FILE: AppealDAO.java
 * NGƯỜI PHỤ TRÁCH: Nguyễn Duy Quang Nhật (MSSV: N24DTCN119) - Thành viên Nòng cốt (20%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Lớp Data Access Object quản lý bảng PhucKhaoDiem trong CSDL SQL, đảm bảo dữ liệu
 *      đơn phúc khảo được lưu trữ bền vững (Persistent) chứ không mất khi tắt Server.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - initDefaultAppealsIfEmpty(): Khởi tạo đơn phúc khảo mẫu nếu bảng PhucKhaoDiem đang trống.
 *    - submitAppeal(): Kiểm tra trùng đơn "CHỜ DUYỆT" cho cùng MaSV + MaMon và INSERT đơn mới.
 *    - getAllAppeals() / getAppealsByStudent(): Truy xuất toàn bộ hoặc lọc riêng đơn của 1 SV.
 *    - resolveAppeal(): Cập nhật trạng thái "ĐÃ DUYỆT NÂNG ĐIỂM" / "TỪ CHỐI" kèm ghi chú GV.
 * ============================================================================
 */
public class AppealDAO {

    public void initDefaultAppealsIfEmpty() {
        String checkSql = "SELECT COUNT(*) FROM PhucKhaoDiem";
        try (Connection conn = ConnectionPool.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(checkSql)) {
            if (rs.next() && rs.getInt(1) == 0) {
                String insertSql = "INSERT INTO PhucKhaoDiem (MaSV, MaMon, LyDo, TrangThai, GhiChuGV, ThoiGian) VALUES (?, ?, ?, ?, ?, ?)";
                try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
                    ps.setString(1, "SV001");
                    ps.setString(2, "INT1339");
                    ps.setString(3, "Em xin phúc khảo bài thi kết thúc học phần môn Lập Trình Mạng.");
                    ps.setString(4, "CHỜ DUYỆT");
                    ps.setString(5, "Đang chờ Hội đồng chuyên môn chấm lại");
                    ps.setString(6, "2025-11-24 08:30:00");
                    ps.executeUpdate();
                }
            }
        } catch (Exception ignored) {}
    }

    public List<GradeAppeal> getAllAppeals() {
        List<GradeAppeal> list = new ArrayList<>();
        String sql = "SELECT AppealId, MaSV, MaMon, LyDo, TrangThai, GhiChuGV, ThoiGian FROM PhucKhaoDiem ORDER BY AppealId DESC";
        try (Connection conn = ConnectionPool.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
        } catch (Exception ignored) {}
        return list;
    }

    public List<GradeAppeal> getAppealsByStudent(String studentId) {
        List<GradeAppeal> list = new ArrayList<>();
        String sql = "SELECT AppealId, MaSV, MaMon, LyDo, TrangThai, GhiChuGV, ThoiGian FROM PhucKhaoDiem WHERE UPPER(MaSV) = UPPER(?) ORDER BY AppealId DESC";
        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, studentId.trim());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        } catch (Exception ignored) {}
        return list;
    }

    public GradeAppeal createAppeal(String studentId, String courseCode, String reason) throws Exception {
        String cleanId = studentId.trim().toUpperCase();
        String cleanCourse = courseCode.trim().toUpperCase();

        String checkDup = "SELECT AppealId FROM PhucKhaoDiem WHERE UPPER(MaSV) = ? AND UPPER(MaMon) = ? AND TrangThai = 'CHỜ DUYỆT'";
        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(checkDup)) {
            ps.setString(1, cleanId);
            ps.setString(2, cleanCourse);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int existingId = rs.getInt("AppealId");
                    throw new IllegalStateException("Sinh viên " + cleanId + " đã có 1 đơn phúc khảo môn " + cleanCourse +
                            " đang ở trạng thái CHỜ DUYỆT (#" + existingId + ")!");
                }
            }
        }

        String nowStr = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
        String insertSql = "INSERT INTO PhucKhaoDiem (MaSV, MaMon, LyDo, TrangThai, GhiChuGV, ThoiGian) VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, cleanId);
            ps.setString(2, cleanCourse);
            ps.setString(3, reason);
            ps.setString(4, "CHỜ DUYỆT");
            ps.setString(5, "Chờ Giảng viên xét duyệt");
            ps.setString(6, nowStr);
            ps.executeUpdate();
            int generatedId = 1;
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    generatedId = keys.getInt(1);
                }
            }
            return new GradeAppeal(generatedId, cleanId, cleanCourse, reason, "CHỜ DUYỆT", "Chờ Giảng viên xét duyệt", nowStr);
        }
    }

    public GradeAppeal resolveAppeal(int appealId, boolean approved, double newProcScore, double newExamScore, String teacherNote) throws Exception {
        String selectSql = "SELECT AppealId, MaSV, MaMon, LyDo, TrangThai, GhiChuGV, ThoiGian FROM PhucKhaoDiem WHERE AppealId = ?";
        GradeAppeal existing = null;
        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(selectSql)) {
            ps.setInt(1, appealId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    existing = mapRow(rs);
                }
            }
        }
        if (existing == null) {
            throw new IllegalArgumentException("Không tìm thấy đơn phúc khảo #" + appealId);
        }
        if (!"CHỜ DUYỆT".equalsIgnoreCase(existing.getStatus())) {
            throw new IllegalStateException("Đơn phúc khảo #" + appealId + " đã được xử lý trước đó (" + existing.getStatus() + ")!");
        }

        String newStatus = approved ? "ĐÃ DUYỆT NÂNG ĐIỂM" : "TỪ CHỐI";
        String updateSql = "UPDATE PhucKhaoDiem SET TrangThai = ?, GhiChuGV = ? WHERE AppealId = ?";
        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(updateSql)) {
            ps.setString(1, newStatus);
            ps.setString(2, teacherNote);
            ps.setInt(3, appealId);
            ps.executeUpdate();
        }
        existing.setStatus(newStatus);
        existing.setTeacherNote(teacherNote);
        return existing;
    }

    private GradeAppeal mapRow(ResultSet rs) throws Exception {
        return new GradeAppeal(
                rs.getInt("AppealId"),
                rs.getString("MaSV"),
                rs.getString("MaMon"),
                rs.getString("LyDo"),
                rs.getString("TrangThai"),
                rs.getString("GhiChuGV"),
                rs.getString("ThoiGian")
        );
    }
}
