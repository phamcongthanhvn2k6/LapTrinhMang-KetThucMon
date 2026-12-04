package com.qlsv.database.dao;

import com.qlsv.database.ConnectionPool;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

/**
 * ============================================================================
 * FILE: ConfigDAO.java
 * NGƯỜI PHỤ TRÁCH: Hồ Quốc Khải (MSSV: N24DTCN042) - Thành viên (12%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Lớp Data Access Object quản lý bảng CauHinhHeThong trong CSDL SQL, lưu trữ bền vững
 *      các cờ cấu hình runtime như trạng thái Khóa/Mở khóa sổ điểm học kỳ (`gradebook_locked`)
 *      để không bị mất trạng thái khi khởi động lại Server.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - getConfig(key, defaultVal): Đọc giá trị cấu hình từ bảng CauHinhHeThong.
 *    - setConfig(key, value): Thực hiện Upsert (UPDATE nếu đã tồn tại, INSERT nếu chưa có)
 *      tương thích đa hệ quản trị SQL (H2, PostgreSQL, MySQL, SQL Server, SQLite).
 * ============================================================================
 */
public class ConfigDAO {

    public String getConfig(String key, String defaultVal) {
        String sql = "SELECT ConfigValue FROM CauHinhHeThong WHERE ConfigKey = ?";
        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getString("ConfigValue");
                }
            }
        } catch (Exception ignored) {}
        return defaultVal;
    }

    public void setConfig(String key, String value) {
        try (Connection conn = ConnectionPool.getConnection()) {
            String updateSql = "UPDATE CauHinhHeThong SET ConfigValue = ? WHERE ConfigKey = ?";
            try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                ps.setString(1, value);
                ps.setString(2, key);
                if (ps.executeUpdate() > 0) {
                    return;
                }
            }
            String insertSql = "INSERT INTO CauHinhHeThong (ConfigKey, ConfigValue) VALUES (?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
                ps.setString(1, key);
                ps.setString(2, value);
                ps.executeUpdate();
            }
        } catch (Exception ignored) {}
    }
}
