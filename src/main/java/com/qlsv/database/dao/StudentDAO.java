package com.qlsv.database.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.qlsv.database.ConnectionPool;
import com.qlsv.database.DatabaseManager;
import com.qlsv.model.PageResult;
import com.qlsv.model.StudentData;
import com.qlsv.model.StudentResult;
import com.qlsv.security.SecurityManager;
import com.qlsv.util.InputValidator;

/**
 * ============================================================================
 * FILE: StudentDAO.java
 * NGƯỜI PHỤ TRÁCH: Hồ Quốc Khải (MSSV: N24DTCN042) - Thành viên
 * ============================================================================
 * DAO bảng SinhVien: Mã hóa DES/AES-256-GCM khi lưu vào SQL; đọc lại bản mã
 * từ SQL, giải mã bằng khóa trên Server rồi tính Điểm trung bình (Toán+Văn+Anh)/3.
 * ============================================================================
 */
public class StudentDAO {

    /**
     * Mã hóa dữ liệu sinh viên, lưu vào SQL, sau đó đọc lại từ SQL để giải mã và tính ĐTB.
     */
    public StudentResult saveStudentEncryptedAndCalculateResult(StudentData student, String desKey) throws Exception {
        InputValidator.validateAndNormalizeStudentData(student);
        String cleanId = student.getStudentId().trim().toUpperCase();
        try (Connection conn = ConnectionPool.getConnection()) {
            boolean origAuto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                upsertStudentOnConnection(conn, student, desKey);
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(origAuto);
            }
        }
        // Đọc lại từ SQL -> Giải mã bằng khóa DES trên Server -> Tính ĐTB rồi mới trả về Client
        return getStudentDecrypted(cleanId, desKey);
    }

    private void upsertStudentOnConnection(Connection conn, StudentData student, String desKey) throws Exception {
        String cleanId = student.getStudentId().trim().toUpperCase();
        String encFullName = SecurityManager.encrypt(student.getFullName(), desKey);
        String encToan = SecurityManager.encrypt(String.valueOf(student.getScoreMath()), desKey);
        String encVan = SecurityManager.encrypt(String.valueOf(student.getScoreLiterature()), desKey);
        String encAnh = SecurityManager.encrypt(String.valueOf(student.getScoreEnglish()), desKey);

        double avgScore = StudentResult.calculateAverageScore(
                student.getScoreMath(),
                student.getScoreLiterature(),
                student.getScoreEnglish()
        );

        String checkSql = "SELECT COUNT(*) FROM SinhVien WHERE MaSV = ?";
        boolean exists = false;
        try (PreparedStatement checkStmt = conn.prepareStatement(checkSql)) {
            checkStmt.setString(1, cleanId);
            try (ResultSet rs = checkStmt.executeQuery()) {
                if (rs.next() && rs.getInt(1) > 0) {
                    exists = true;
                }
            }
        }

        if (exists) {
            String updateSql = "UPDATE SinhVien SET HoTenEncrypted = ?, DiemToanEncrypted = ?, " +
                    "DiemVanEncrypted = ?, DiemAnhEncrypted = ?, DiemTB = ? WHERE MaSV = ?";
            try (PreparedStatement stmt = conn.prepareStatement(updateSql)) {
                stmt.setString(1, encFullName);
                stmt.setString(2, encToan);
                stmt.setString(3, encVan);
                stmt.setString(4, encAnh);
                stmt.setDouble(5, avgScore);
                stmt.setString(6, cleanId);
                stmt.executeUpdate();
            }
        } else {
            String insertSql = "INSERT INTO SinhVien (MaSV, HoTenEncrypted, DiemToanEncrypted, DiemVanEncrypted, DiemAnhEncrypted, DiemTB) " +
                    "VALUES (?, ?, ?, ?, ?, ?)";
            try (PreparedStatement stmt = conn.prepareStatement(insertSql)) {
                stmt.setString(1, cleanId);
                stmt.setString(2, encFullName);
                stmt.setString(3, encToan);
                stmt.setString(4, encVan);
                stmt.setString(5, encAnh);
                stmt.setDouble(6, avgScore);
                stmt.executeUpdate();
            }
        }
    }

    public int saveStudentBatch(List<StudentData> list, String desKey) throws Exception {
        if (list == null || list.isEmpty()) return 0;
        for (StudentData s : list) {
            InputValidator.validateAndNormalizeStudentData(s);
        }

        int count = 0;
        try (Connection conn = ConnectionPool.getConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                for (StudentData s : list) {
                    upsertStudentOnConnection(conn, s, desKey);
                    count++;
                }
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(originalAutoCommit);
            }
        }
        return count;
    }

    private StudentResult mapDecryptedRow(ResultSet rs, String desKey) throws Exception {
        String id = rs.getString("MaSV");
        String encFullName = rs.getString("HoTenEncrypted");
        String encToan = rs.getString("DiemToanEncrypted");
        String encVan = rs.getString("DiemVanEncrypted");
        String encAnh = rs.getString("DiemAnhEncrypted");

        String fullName = SecurityManager.decrypt(encFullName, desKey);
        double scoreMath = Double.parseDouble(SecurityManager.decrypt(encToan, desKey));
        double scoreVan = Double.parseDouble(SecurityManager.decrypt(encVan, desKey));
        double scoreAnh = Double.parseDouble(SecurityManager.decrypt(encAnh, desKey));

        return new StudentResult(id, fullName, scoreMath, scoreVan, scoreAnh);
    }

    public StudentResult getStudentDecrypted(String studentId, String desKey) throws Exception {
        String cleanId = (studentId != null) ? studentId.trim().toUpperCase() : "";
        String querySql = "SELECT MaSV, HoTenEncrypted, DiemToanEncrypted, DiemVanEncrypted, DiemAnhEncrypted " +
                "FROM SinhVien WHERE MaSV = ?";
        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement stmt = conn.prepareStatement(querySql)) {
            stmt.setString(1, cleanId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return mapDecryptedRow(rs, desKey);
                }
            }
        }
        throw new Exception("Không tìm thấy sinh viên có mã: " + cleanId);
    }

    public boolean deleteStudent(String studentId) throws Exception {
        String cleanId = (studentId != null) ? studentId.trim().toUpperCase() : "";
        try (Connection conn = ConnectionPool.getConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement stmt2 = conn.prepareStatement("DELETE FROM BangDiem WHERE MaSV = ?")) {
                    stmt2.setString(1, cleanId);
                    stmt2.executeUpdate();
                }

                String sql = "DELETE FROM SinhVien WHERE MaSV = ?";
                try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                    stmt.setString(1, cleanId);
                    int rows = stmt.executeUpdate();
                    conn.commit();
                    return rows > 0;
                }
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(originalAutoCommit);
            }
        }
    }

    public List<StudentResult> getAllStudentsDecrypted(String desKey) throws Exception {
        List<StudentResult> list = new ArrayList<>();
        String sql = "SELECT MaSV, HoTenEncrypted, DiemToanEncrypted, DiemVanEncrypted, DiemAnhEncrypted FROM SinhVien ORDER BY MaSV ASC";

        try (Connection conn = ConnectionPool.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            while (rs.next()) {
                list.add(mapDecryptedRow(rs, desKey));
            }
        }
        return list;
    }

    public List<StudentResult> searchStudents(String query, String desKey) throws Exception {
        List<StudentResult> all = getAllStudentsDecrypted(desKey);
        if (query == null || query.trim().isEmpty()) {
            return all;
        }
        String q = query.trim().toLowerCase();
        List<StudentResult> filtered = new ArrayList<>();
        for (StudentResult r : all) {
            if (r.getStudentId().toLowerCase().contains(q) ||
                    r.getFullName().toLowerCase().contains(q) ||
                    r.getAcademicRank().toLowerCase().contains(q) ||
                    r.getAcademicStatus().toLowerCase().contains(q)) {
                filtered.add(r);
            }
        }
        return filtered;
    }

    public static String buildPagedStudentsSql(com.qlsv.model.SqlConfig.DbType dbType) {
        if (dbType == com.qlsv.model.SqlConfig.DbType.SQL_SERVER) {
            return "SELECT MaSV, HoTenEncrypted, DiemToanEncrypted, DiemVanEncrypted, DiemAnhEncrypted " +
                    "FROM SinhVien ORDER BY MaSV ASC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        }
        return "SELECT MaSV, HoTenEncrypted, DiemToanEncrypted, DiemVanEncrypted, DiemAnhEncrypted " +
                "FROM SinhVien ORDER BY MaSV ASC LIMIT ? OFFSET ?";
    }

    public PageResult<StudentResult> getStudentsPaged(int page, int pageSize, String desKey) throws Exception {
        if (page < 1) page = 1;
        if (pageSize <= 0) pageSize = 20;

        int totalCount = 0;
        String countSql = "SELECT COUNT(*) FROM SinhVien";
        try (Connection conn = ConnectionPool.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(countSql)) {
            if (rs.next()) {
                totalCount = rs.getInt(1);
            }
        }

        int offset = (page - 1) * pageSize;
        List<StudentResult> list = new ArrayList<>();
        com.qlsv.model.SqlConfig cfg = ConnectionPool.getCurrentConfig();
        com.qlsv.model.SqlConfig.DbType dbType = cfg != null ? cfg.getDbType() : com.qlsv.model.SqlConfig.DbType.H2_EMBEDDED;
        String sql = buildPagedStudentsSql(dbType);

        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            if (dbType == com.qlsv.model.SqlConfig.DbType.SQL_SERVER) {
                stmt.setInt(1, offset);
                stmt.setInt(2, pageSize);
            } else {
                stmt.setInt(1, pageSize);
                stmt.setInt(2, offset);
            }
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    list.add(mapDecryptedRow(rs, desKey));
                }
            }
        }
        return new PageResult<>(list, page, pageSize, totalCount);
    }

    public PageResult<StudentResult> searchStudentsPaged(String query, int page, int pageSize, String desKey) throws Exception {
        if (query == null || query.trim().isEmpty()) {
            return getStudentsPaged(page, pageSize, desKey);
        }
        List<StudentResult> filtered = searchStudents(query, desKey);
        if (page < 1) page = 1;
        if (pageSize <= 0) pageSize = 20;

        int fromIndex = Math.min((page - 1) * pageSize, filtered.size());
        int toIndex = Math.min(fromIndex + pageSize, filtered.size());
        List<StudentResult> sub = new ArrayList<>(filtered.subList(fromIndex, toIndex));
        return new PageResult<>(sub, page, pageSize, filtered.size());
    }

    public Map<String, Integer> getRankStatistics(String desKey) throws Exception {
        Map<String, Integer> map = new HashMap<>();
        map.put("Xuất sắc", 0);
        map.put("Giỏi", 0);
        map.put("Khá", 0);
        map.put("Trung bình", 0);
        map.put("Yếu", 0);

        List<StudentResult> list = getAllStudentsDecrypted(desKey);
        for (StudentResult r : list) {
            String rank = r.getAcademicRank();
            map.put(rank, map.getOrDefault(rank, 0) + 1);
        }
        return map;
    }

    public List<DatabaseManager.EncryptedRecord> getAllRecordsForInspection(String desKey) throws Exception {
        List<DatabaseManager.EncryptedRecord> list = new ArrayList<>();
        String sql = "SELECT MaSV, HoTenEncrypted, DiemToanEncrypted, DiemVanEncrypted, DiemAnhEncrypted FROM SinhVien ORDER BY MaSV ASC";

        try (Connection conn = ConnectionPool.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            while (rs.next()) {
                DatabaseManager.EncryptedRecord rec = new DatabaseManager.EncryptedRecord();
                rec.maSV = rs.getString("MaSV");
                rec.hoTenEncrypted = rs.getString("HoTenEncrypted");
                rec.diemToanEncrypted = rs.getString("DiemToanEncrypted");
                rec.diemVanEncrypted = rs.getString("DiemVanEncrypted");
                rec.diemAnhEncrypted = rs.getString("DiemAnhEncrypted");

                try {
                    rec.hoTenDecrypted = SecurityManager.decrypt(rec.hoTenEncrypted, desKey);
                    double math = Double.parseDouble(SecurityManager.decrypt(rec.diemToanEncrypted, desKey));
                    double lit = Double.parseDouble(SecurityManager.decrypt(rec.diemVanEncrypted, desKey));
                    double eng = Double.parseDouble(SecurityManager.decrypt(rec.diemAnhEncrypted, desKey));
                    rec.diemToanDecrypted = math;
                    rec.diemVanDecrypted = lit;
                    rec.diemAnhDecrypted = eng;
                    rec.diemTB = StudentResult.calculateAverageScore(math, lit, eng);
                } catch (Exception ex) {
                    rec.hoTenDecrypted = "[GIẢI MÃ THẤT BẠI: " + ex.getMessage() + "]";
                    rec.diemToanDecrypted = -1.0;
                    rec.diemVanDecrypted = -1.0;
                    rec.diemAnhDecrypted = -1.0;
                    rec.diemTB = -1.0;
                }
                list.add(rec);
            }
        }
        return list;
    }

    /**
     * Xoay khóa mật mã và tái mã hóa toàn bộ bảng SinhVien + BangDiem trong 1 giao dịch ACID.
     * Giải mã toàn bộ với oldAlgo/oldKey trước, rồi mới chuyển thuật toán để tránh lỗi giải mã chéo.
     */
    public int rotateKeyAndReEncryptAll(String oldKey, String newKey, SecurityManager.EncryptionAlgo newAlgo) throws Exception {
        SecurityManager.EncryptionAlgo previousAlgo = SecurityManager.getCurrentAlgo();
        List<StudentResult> allStudents = getAllStudentsDecrypted(oldKey);

        List<Object[]> bangDiemPlain = new ArrayList<>();
        try (Connection conn = ConnectionPool.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT Id, DiemQuaTrinhEncrypted, DiemThiEncrypted FROM BangDiem")) {
            while (rs.next()) {
                int id = rs.getInt("Id");
                String qt = SecurityManager.decrypt(rs.getString("DiemQuaTrinhEncrypted"), oldKey);
                String thi = SecurityManager.decrypt(rs.getString("DiemThiEncrypted"), oldKey);
                bangDiemPlain.add(new Object[]{id, qt, thi});
            }
        }

        SecurityManager.setCurrentAlgo(newAlgo);
        int rotatedCount = 0;
        try (Connection conn = ConnectionPool.getConnection()) {
            boolean origAuto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                String updateSql = "UPDATE SinhVien SET HoTenEncrypted = ?, DiemToanEncrypted = ?, DiemVanEncrypted = ?, DiemAnhEncrypted = ?, DiemTB = ? WHERE MaSV = ?";
                try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                    for (StudentResult s : allStudents) {
                        ps.setString(1, SecurityManager.encrypt(s.getFullName(), newKey));
                        ps.setString(2, SecurityManager.encrypt(String.valueOf(s.getScoreMath()), newKey));
                        ps.setString(3, SecurityManager.encrypt(String.valueOf(s.getScoreLiterature()), newKey));
                        ps.setString(4, SecurityManager.encrypt(String.valueOf(s.getScoreEnglish()), newKey));
                        ps.setDouble(5, s.getAverageScore());
                        ps.setString(6, s.getStudentId());
                        ps.addBatch();
                        rotatedCount++;
                    }
                    ps.executeBatch();
                }

                String updateBdSql = "UPDATE BangDiem SET DiemQuaTrinhEncrypted = ?, DiemThiEncrypted = ? WHERE Id = ?";
                try (PreparedStatement psBd = conn.prepareStatement(updateBdSql)) {
                    for (Object[] row : bangDiemPlain) {
                        psBd.setString(1, SecurityManager.encrypt((String) row[1], newKey));
                        psBd.setString(2, SecurityManager.encrypt((String) row[2], newKey));
                        psBd.setInt(3, (Integer) row[0]);
                        psBd.addBatch();
                    }
                    psBd.executeBatch();
                }
                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                SecurityManager.setCurrentAlgo(previousAlgo);
                throw ex;
            } finally {
                conn.setAutoCommit(origAuto);
            }
        }
        return rotatedCount;
    }

    public int restoreEncryptedSnapshot(List<DatabaseManager.EncryptedRecord> records) throws Exception {
        if (records == null || records.isEmpty()) return 0;
        int restored = 0;
        try (Connection conn = ConnectionPool.getConnection()) {
            boolean origAuto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                String updateSql = "UPDATE SinhVien SET HoTenEncrypted = ?, DiemToanEncrypted = ?, " +
                        "DiemVanEncrypted = ?, DiemAnhEncrypted = ?, DiemTB = ? WHERE MaSV = ?";
                String insertSql = "INSERT INTO SinhVien (MaSV, HoTenEncrypted, DiemToanEncrypted, DiemVanEncrypted, DiemAnhEncrypted, DiemTB) " +
                        "VALUES (?, ?, ?, ?, ?, ?)";
                for (DatabaseManager.EncryptedRecord r : records) {
                    if (r.maSV == null || r.maSV.trim().isEmpty()) continue;
                    int rows;
                    try (PreparedStatement psUp = conn.prepareStatement(updateSql)) {
                        psUp.setString(1, r.hoTenEncrypted);
                        psUp.setString(2, r.diemToanEncrypted);
                        psUp.setString(3, r.diemVanEncrypted);
                        psUp.setString(4, r.diemAnhEncrypted);
                        psUp.setDouble(5, r.diemTB);
                        psUp.setString(6, r.maSV.trim().toUpperCase());
                        rows = psUp.executeUpdate();
                    }
                    if (rows == 0) {
                        try (PreparedStatement psIn = conn.prepareStatement(insertSql)) {
                            psIn.setString(1, r.maSV.trim().toUpperCase());
                            psIn.setString(2, r.hoTenEncrypted);
                            psIn.setString(3, r.diemToanEncrypted);
                            psIn.setString(4, r.diemVanEncrypted);
                            psIn.setString(5, r.diemAnhEncrypted);
                            psIn.setDouble(6, r.diemTB);
                            psIn.executeUpdate();
                        }
                    }
                    restored++;
                }
                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(origAuto);
            }
        }
        return restored;
    }
}
