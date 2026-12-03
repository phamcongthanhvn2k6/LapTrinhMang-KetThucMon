package com.qlsv.database;

import com.qlsv.database.dao.*;
import com.qlsv.model.*;
import com.qlsv.security.SecurityManager;

import java.sql.*;
import java.util.List;
import java.util.Map;

/**
 * ============================================================================
 * FILE: DatabaseManager.java
 * NGƯỜI PHỤ TRÁCH: Hồ Quốc Khải (MSSV: N24DTCN042) - Thành viên
 * ============================================================================
 * Facade trung tâm điều phối HikariCP ConnectionPool, các lớp DAO và
 * Cổng khóa giải mã DES/AES (ensureDesKeyUnlocked).
 * Không hardcode khóa giải mã trong mã nguồn; Quản trị viên tự nhập khóa trên ServerGUI.
 * ============================================================================
 */
public class DatabaseManager {

    private static DatabaseManager instance;
    private SqlConfig currentConfig;
    private volatile String desKey = null;
    private volatile boolean desKeyUnlocked = false;

    private final StudentDAO studentDAO = new StudentDAO();
    private final SubjectDAO subjectDAO = new SubjectDAO();
    private final TranscriptDAO transcriptDAO = new TranscriptDAO();
    private final AccountDAO accountDAO = new AccountDAO();
    private final AuditDAO auditDAO = new AuditDAO();
    private final AppealDAO appealDAO = new AppealDAO();
    private final MaterialDAO materialDAO = new MaterialDAO();
    private final ConfigDAO configDAO = new ConfigDAO();

    private DatabaseManager() {
    }

    public static synchronized DatabaseManager getInstance() {
        if (instance == null) {
            instance = new DatabaseManager();
        }
        return instance;
    }

    public String getDesKey() {
        return desKey;
    }

    public synchronized void setDesKey(String desKey) {
        if (desKey != null && !desKey.trim().isEmpty()) {
            this.desKey = desKey.trim();
        } else {
            this.desKey = null;
        }
    }

    public boolean isDesKeyUnlocked() {
        return desKeyUnlocked && desKey != null && !desKey.isEmpty();
    }

    public synchronized void setDesKeyUnlocked(boolean unlocked) {
        this.desKeyUnlocked = unlocked && this.desKey != null && !this.desKey.isEmpty();
    }

    public synchronized void lockDesKey() {
        this.desKeyUnlocked = false;
    }

    public void ensureDesKeyUnlocked() throws Exception {
        if (!isDesKeyUnlocked()) {
            throw new Exception("CHƯA MỞ KHÓA BẢO MẬT DES TRÊN SERVER: Quản trị viên cần nhập Khóa DES (8 ký tự) trên Máy chủ để mở khóa giải mã & ghi CSDL!");
        }
    }

    /**
     * Xác thực khóa nhập từ ServerGUI một cách nguyên tử (atomic):
     * Chỉ mở khóa sau khi kiểm tra hợp lệ định dạng và giải mã thử thành công toàn bộ bản ghi hiện có.
     */
    public synchronized List<EncryptedRecord> verifyAndUnlockKey(String candidateKey) throws Exception {
        if (!isConnected()) {
            throw new Exception("CSDL chưa được kết nối!");
        }
        SecurityManager.validateKeyForCurrentAlgo(candidateKey);

        List<EncryptedRecord> records = studentDAO.getAllRecordsForInspection(candidateKey);
        int failCount = 0;
        String firstErr = null;
        for (EncryptedRecord rec : records) {
            if (rec.diemTB < 0) {
                failCount++;
                if (firstErr == null) {
                    firstErr = rec.hoTenDecrypted;
                }
            }
        }
        if (failCount > 0) {
            this.desKeyUnlocked = false;
            throw new Exception("Khóa giải mã không hợp lệ trên " + failCount + " bản ghi (" + firstErr + ")!");
        }

        this.desKey = candidateKey;
        this.desKeyUnlocked = true;
        return records;
    }

    /**
     * Kết nối nghiêm ngặt tới CSDL được chỉ định (dùng cho gói CONNECT_DB từ Client).
     * Nếu sai host/port/username/password sẽ ném lỗi rõ ràng về Client, không fallback âm thầm.
     */
    public synchronized boolean connect(SqlConfig config) throws Exception {
        return connect(config, false);
    }

    /**
     * Kết nối tới CSDL với tùy chọn Auto-Fallback sang H2 Embedded (chỉ dùng cho nút Nạp nhanh Cloud).
     */
    public synchronized boolean connect(SqlConfig config, boolean allowFallbackToH2) throws Exception {
        lockDesKey();
        SecurityManager.setCurrentAlgo(SecurityManager.EncryptionAlgo.DES);
        com.qlsv.server.SessionManager.getInstance().clearAllSessions();
        this.currentConfig = config;
        try {
            ConnectionPool.init(config);
            try (Connection conn = ConnectionPool.getConnection()) {
                createTablesIfNotExists(conn, config.getDbType());
            }
        } catch (Exception ex) {
            ConnectionPool.closePool();
            if (allowFallbackToH2 && config.getDbType() != SqlConfig.DbType.H2_EMBEDDED) {
                System.err.println("[AUTO-FALLBACK DB] Kết nối " + config.getDbType() + " thất bại (" + ex.getMessage() + "), chuyển sang H2 Embedded dự phòng...");
                SqlConfig fallbackConfig = new SqlConfig(SqlConfig.DbType.H2_EMBEDDED, "localhost", 0, "qlsv_h2", "sa", "");
                this.currentConfig = fallbackConfig;
                ConnectionPool.init(fallbackConfig);
                try (Connection conn = ConnectionPool.getConnection()) {
                    createTablesIfNotExists(conn, fallbackConfig.getDbType());
                }
            } else {
                throw ex;
            }
        }

        subjectDAO.initDefaultSubjects();
        accountDAO.initDefaultAccounts();
        appealDAO.initDefaultAppealsIfEmpty();
        materialDAO.initDefaultMaterialsIfEmpty();
        com.qlsv.server.SessionManager.getInstance().setGradebookLocked(getPersistedGradebookLocked(), "system");
        return true;
    }

    public SqlConfig getCurrentConfig() {
        return currentConfig;
    }

    public String getConnectionSummary() {
        if (!isConnected() || currentConfig == null) {
            return "Chưa kết nối";
        }
        return currentConfig.getDbType() + " (" + currentConfig.getHost() + ":" + currentConfig.getPort() + "/" + currentConfig.getDatabaseName() + ")";
    }

    private void createTablesIfNotExists(Connection connection, SqlConfig.DbType dbType) throws SQLException {
        if (connection == null) return;

        String autoIncId;
        String longTextType = "TEXT";
        String tsType = "TIMESTAMP";
        switch (dbType) {
            case POSTGRESQL:
                autoIncId = "SERIAL PRIMARY KEY";
                break;
            case MYSQL:
                autoIncId = "INT AUTO_INCREMENT PRIMARY KEY";
                break;
            case SQLITE_EMBEDDED:
                autoIncId = "INTEGER PRIMARY KEY AUTOINCREMENT";
                break;
            case SQL_SERVER:
                autoIncId = "INT IDENTITY(1,1) PRIMARY KEY";
                longTextType = "NVARCHAR(MAX)";
                tsType = "DATETIME2";
                break;
            case H2_EMBEDDED:
            default:
                autoIncId = "IDENTITY PRIMARY KEY";
                break;
        }

        try (Statement stmt = connection.createStatement()) {
            execCreateTableIfAbsent(stmt, dbType, "SinhVien",
                    "MaSV VARCHAR(50) PRIMARY KEY, " +
                    "HoTenEncrypted VARCHAR(500) NOT NULL, " +
                    "DiemToanEncrypted VARCHAR(200) NOT NULL, " +
                    "DiemVanEncrypted VARCHAR(200) NOT NULL, " +
                    "DiemAnhEncrypted VARCHAR(200) NOT NULL, " +
                    "DiemTB DOUBLE PRECISION, " +
                    "CreatedAt " + tsType + " DEFAULT CURRENT_TIMESTAMP");

            execCreateTableIfAbsent(stmt, dbType, "MonHoc",
                    "MaMon VARCHAR(20) PRIMARY KEY, " +
                    "TenMon VARCHAR(150) NOT NULL, " +
                    "SoTinChi INT DEFAULT 3");

            execCreateTableIfAbsent(stmt, dbType, "BangDiem",
                    "Id " + autoIncId + ", " +
                    "MaSV VARCHAR(50) NOT NULL, " +
                    "MaMon VARCHAR(20) NOT NULL, " +
                    "HocKy VARCHAR(20) DEFAULT 'HK1 2024-2025', " +
                    "DiemQuaTrinhEncrypted VARCHAR(200) NOT NULL, " +
                    "DiemThiEncrypted VARCHAR(200) NOT NULL, " +
                    "DiemTongKet DOUBLE PRECISION, " +
                    "DiemChu VARCHAR(5), " +
                    "DiemHe4 DOUBLE PRECISION");

            execCreateTableIfAbsent(stmt, dbType, "TaiKhoan",
                    "TenDangNhap VARCHAR(50) PRIMARY KEY, " +
                    "MatKhauHash VARCHAR(250) NOT NULL, " +
                    "Salt VARCHAR(100) NOT NULL, " +
                    "VaiTro VARCHAR(20) NOT NULL, " +
                    "MaSV VARCHAR(50), " +
                    "HoTen VARCHAR(100), " +
                    "Email VARCHAR(100)");

            execCreateTableIfAbsent(stmt, dbType, "LichSuAudit",
                    "Id " + autoIncId + ", " +
                    "TenDangNhap VARCHAR(50), " +
                    "HanhDong VARCHAR(50) NOT NULL, " +
                    "ChiTiet VARCHAR(500), " +
                    "DiaChiIP VARCHAR(50), " +
                    "ThoiGian " + tsType + " DEFAULT CURRENT_TIMESTAMP");

            execCreateTableIfAbsent(stmt, dbType, "PhucKhaoDiem",
                    "AppealId " + autoIncId + ", " +
                    "MaSV VARCHAR(50) NOT NULL, " +
                    "MaMon VARCHAR(20) NOT NULL, " +
                    "LyDo VARCHAR(500) NOT NULL, " +
                    "TrangThai VARCHAR(50) NOT NULL, " +
                    "GhiChuGV VARCHAR(500), " +
                    "ThoiGian VARCHAR(50)");

            execCreateTableIfAbsent(stmt, dbType, "TaiLieuMonHoc",
                    "MaMon VARCHAR(20) PRIMARY KEY, " +
                    "NoiDung " + longTextType + " NOT NULL, " +
                    "UpdatedBy VARCHAR(50), " +
                    "UpdatedAt " + tsType + " DEFAULT CURRENT_TIMESTAMP");

            execCreateTableIfAbsent(stmt, dbType, "CauHinhHeThong",
                    "ConfigKey VARCHAR(100) PRIMARY KEY, " +
                    "ConfigValue VARCHAR(500) NOT NULL");
        }
    }

    private void execCreateTableIfAbsent(Statement stmt, SqlConfig.DbType dbType, String tableName, String columnsSql) throws SQLException {
        if (dbType == SqlConfig.DbType.SQL_SERVER) {
            stmt.executeUpdate("IF OBJECT_ID('" + tableName + "','U') IS NULL CREATE TABLE " + tableName + " (" + columnsSql + ")");
        } else {
            stmt.executeUpdate("CREATE TABLE IF NOT EXISTS " + tableName + " (" + columnsSql + ")");
        }
    }

    public void insertUserAccount(String username, String rawPassword, UserAccount.Role role, String studentId, String fullName, String email) {
        accountDAO.insertUserAccount(username, rawPassword, role, studentId, fullName, email);
    }

    public UserAccount authenticateUser(String username, String password) {
        return accountDAO.authenticateUser(username, password);
    }

    public UserAccount registerNewAccount(String username, String rawPassword, UserAccount.Role role,
                                          String studentId, String fullName, String email) throws Exception {
        if (!isConnected()) {
            throw new Exception("CSDL chưa được kết nối!");
        }
        return accountDAO.registerNewAccount(username, rawPassword, role, studentId, fullName, email);
    }

    public boolean changePassword(String username, String oldPassword, String newPassword) throws Exception {
        if (!isConnected()) {
            throw new Exception("CSDL chưa được kết nối!");
        }
        return accountDAO.changePassword(username, oldPassword, newPassword);
    }

    public List<String[]> getAllAccountsForInspection() {
        if (!isConnected()) {
            return List.of();
        }
        return accountDAO.getAllAccountsForInspection();
    }

    public void logAudit(String username, String action, String details, String ip) {
        auditDAO.logAudit(username, action, details, ip);
    }

    public List<AuditDAO.AuditEntry> getRecentAuditLogs(int limit) {
        return auditDAO.getRecentAuditLogs(limit);
    }

    // Persistent Appeals, Course Materials & System Config
    public List<GradeAppeal> getAllGradeAppeals() {
        if (!isConnected()) return List.of();
        return appealDAO.getAllAppeals();
    }

    public List<GradeAppeal> getGradeAppealsByStudent(String studentId) {
        if (!isConnected()) return List.of();
        return appealDAO.getAppealsByStudent(studentId);
    }

    public GradeAppeal createGradeAppeal(String studentId, String courseCode, String reason) throws Exception {
        if (!isConnected()) throw new Exception("CSDL chưa được kết nối!");
        return appealDAO.createAppeal(studentId, courseCode, reason);
    }

    public GradeAppeal resolveGradeAppeal(int appealId, boolean approved, double newProcScore, double newExamScore, String teacherNote) throws Exception {
        if (!isConnected()) throw new Exception("CSDL chưa được kết nối!");
        return appealDAO.resolveAppeal(appealId, approved, newProcScore, newExamScore, teacherNote);
    }

    public String getCourseMaterial(String courseCode) {
        if (!isConnected()) return null;
        return materialDAO.getMaterial(courseCode);
    }

    public void saveCourseMaterial(String courseCode, String content, String updatedBy) throws Exception {
        if (!isConnected()) throw new Exception("CSDL chưa được kết nối!");
        materialDAO.saveMaterial(courseCode, content, updatedBy);
    }

    public boolean getPersistedGradebookLocked() {
        if (!isConnected()) return false;
        return Boolean.parseBoolean(configDAO.getConfig("gradebook_locked", "false"));
    }

    public void setPersistedGradebookLocked(boolean locked) {
        if (isConnected()) {
            configDAO.setConfig("gradebook_locked", String.valueOf(locked));
        }
    }

    public StudentTranscript getDetailedTranscript(String studentId) throws Exception {
        if (!isConnected()) {
            throw new Exception("CSDL chưa được kết nối!");
        }
        ensureDesKeyUnlocked();
        StudentResult student = getStudentDecrypted(studentId);
        return transcriptDAO.getDetailedTranscript(studentId, desKey, student);
    }

    public StudentTranscript updateCourseGrade(String studentId, String courseCode, double processScore, double examScore) throws Exception {
        if (!isConnected()) {
            throw new Exception("CSDL chưa được kết nối!");
        }
        ensureDesKeyUnlocked();
        StudentResult student = getStudentDecrypted(studentId);
        return transcriptDAO.updateCourseGrade(studentId, courseCode, processScore, examScore, desKey, student);
    }

    public synchronized int rotateEncryptionForAllRecords(String newKey, SecurityManager.EncryptionAlgo newAlgo) throws Exception {
        if (!isConnected()) {
            throw new Exception("CSDL chưa được kết nối!");
        }
        ensureDesKeyUnlocked();
        String cleanNewKey = (newKey != null && !newKey.trim().isEmpty()) ? newKey.trim() : this.desKey;
        if (newAlgo == SecurityManager.EncryptionAlgo.DES) {
            com.qlsv.security.DESEncryption.validateStrictEightByteKey(cleanNewKey);
        } else if (cleanNewKey.length() < 8) {
            throw new IllegalArgumentException("Khóa AES-256-GCM phải có ít nhất 8 ký tự!");
        }
        int count = studentDAO.rotateKeyAndReEncryptAll(this.desKey, cleanNewKey, newAlgo);
        this.desKey = cleanNewKey;
        return count;
    }

    public int restoreEncryptedSnapshot(List<EncryptedRecord> records) throws Exception {
        if (!isConnected()) {
            throw new Exception("CSDL chưa được kết nối!");
        }
        ensureDesKeyUnlocked();
        return studentDAO.restoreEncryptedSnapshot(records);
    }

    public int saveStudentBatch(List<StudentData> list) throws Exception {
        if (!isConnected()) {
            throw new Exception("CSDL chưa được kết nối!");
        }
        ensureDesKeyUnlocked();
        return studentDAO.saveStudentBatch(list, desKey);
    }

    public StudentResult saveStudentEncryptedAndCalculateResult(StudentData student) throws Exception {
        if (!isConnected()) {
            throw new Exception("CSDL chưa được kết nối!");
        }
        ensureDesKeyUnlocked();
        return studentDAO.saveStudentEncryptedAndCalculateResult(student, desKey);
    }

    public StudentResult getStudentDecrypted(String studentId) throws Exception {
        if (!isConnected()) {
            throw new Exception("CSDL chưa được kết nối!");
        }
        ensureDesKeyUnlocked();
        return studentDAO.getStudentDecrypted(studentId, desKey);
    }

    public boolean deleteStudent(String studentId) throws Exception {
        if (!isConnected()) {
            throw new Exception("CSDL chưa được kết nối!");
        }
        ensureDesKeyUnlocked();
        return studentDAO.deleteStudent(studentId);
    }

    public List<StudentResult> getAllStudentsDecrypted() throws Exception {
        if (!isConnected()) {
            return List.of();
        }
        ensureDesKeyUnlocked();
        return studentDAO.getAllStudentsDecrypted(desKey);
    }

    public List<StudentResult> searchStudents(String query) throws Exception {
        if (!isConnected()) {
            return List.of();
        }
        ensureDesKeyUnlocked();
        return studentDAO.searchStudents(query, desKey);
    }

    public PageResult<StudentResult> getStudentsPaged(int page, int pageSize) throws Exception {
        if (!isConnected()) {
            return new PageResult<>(List.of(), page, pageSize, 0);
        }
        ensureDesKeyUnlocked();
        return studentDAO.getStudentsPaged(page, pageSize, desKey);
    }

    public PageResult<StudentResult> searchStudentsPaged(String query, int page, int pageSize) throws Exception {
        if (!isConnected()) {
            return new PageResult<>(List.of(), page, pageSize, 0);
        }
        ensureDesKeyUnlocked();
        return studentDAO.searchStudentsPaged(query, page, pageSize, desKey);
    }

    public Map<String, Integer> getRankStatistics() throws Exception {
        ensureDesKeyUnlocked();
        return studentDAO.getRankStatistics(desKey);
    }

    public static class EncryptedRecord {
        public String maSV;
        public String hoTenEncrypted;
        public String diemToanEncrypted;
        public String diemVanEncrypted;
        public String diemAnhEncrypted;
        public String hoTenDecrypted;
        public double diemToanDecrypted = -1.0;
        public double diemVanDecrypted = -1.0;
        public double diemAnhDecrypted = -1.0;
        public double diemTB;
    }

    public List<EncryptedRecord> getAllRecordsForInspection() throws Exception {
        if (!isConnected()) {
            return List.of();
        }
        ensureDesKeyUnlocked();
        return studentDAO.getAllRecordsForInspection(desKey);
    }

    public boolean isConnected() {
        return ConnectionPool.isInitialized();
    }

    public Connection getConnection() throws SQLException {
        return ConnectionPool.getConnection();
    }

    public synchronized void closeConnection() {
        ConnectionPool.closePool();
        this.currentConfig = null;
        this.desKeyUnlocked = false;
    }
}
