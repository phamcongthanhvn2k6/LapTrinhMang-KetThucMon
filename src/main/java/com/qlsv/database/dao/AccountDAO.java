package com.qlsv.database.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import com.qlsv.database.ConnectionPool;
import com.qlsv.model.UserAccount;
import com.qlsv.security.PasswordHasher;
import com.qlsv.util.InputValidator;

/**
 * ============================================================================
 * FILE: AccountDAO.java
 * NGƯỜI PHỤ TRÁCH: Dương Trung Dũng (MSSV: N24DTCN017) - Thành viên
 * ============================================================================
 * Quản lý bảng TaiKhoan và nghiệp vụ Xác thực (LOGIN), Đăng ký (REGISTER_ACCOUNT),
 * Đổi mật khẩu (CHANGE_PASSWORD) bằng PBKDF2WithHmacSHA256 + 16-byte Random Salt.
 * Luôn xóa trắng passwordHash và salt trước khi trả UserAccount qua mạng UDP.
 * ============================================================================
 */
public class AccountDAO {

    public void initDefaultAccounts() {
        String checkAcc = "SELECT COUNT(*) FROM TaiKhoan";
        try (Connection conn = ConnectionPool.getConnection();
             Statement s = conn.createStatement();
             ResultSet rs = s.executeQuery(checkAcc)) {

            if (rs.next() && rs.getInt(1) == 0) {
                insertUserAccount("admin", "admin123", UserAccount.Role.ADMIN, null, "Quản Trị Viên Hệ Thống", "admin@ptit.edu.vn");
                insertUserAccount("giangvien", "ptit123", UserAccount.Role.GIANGVIEN, null, "ThS. Giảng Viên Mạng", "giangvien@ptit.edu.vn");
                insertUserAccount("teacher", "ptit123", UserAccount.Role.GIANGVIEN, null, "Giảng Viên Bộ Môn", "teacher@ptit.edu.vn");
                insertUserAccount("student", "ptit123", UserAccount.Role.HOCSINH, "SV001", "Nguyễn Văn An", "sv001@ptit.edu.vn");
                insertUserAccount("SV001", "ptit123", UserAccount.Role.HOCSINH, "SV001", "Nguyễn Văn An", "sv001@ptit.edu.vn");
            }
        } catch (Exception ignored) {}
    }

    public void insertUserAccount(String username, String rawPassword, UserAccount.Role role, String studentId, String fullName, String email) {
        String salt = PasswordHasher.generateSalt();
        String hash = PasswordHasher.hashPassword(rawPassword, salt);

        try (Connection conn = ConnectionPool.getConnection()) {
            String updateSql = "UPDATE TaiKhoan SET MatKhauHash = ?, Salt = ?, VaiTro = ?, MaSV = ?, HoTen = ?, Email = ? WHERE LOWER(TenDangNhap) = LOWER(?)";
            try (PreparedStatement psUp = conn.prepareStatement(updateSql)) {
                psUp.setString(1, hash);
                psUp.setString(2, salt);
                psUp.setString(3, role.name());
                psUp.setString(4, studentId);
                psUp.setString(5, fullName);
                psUp.setString(6, email);
                psUp.setString(7, username);
                if (psUp.executeUpdate() > 0) {
                    return;
                }
            }
            String insertSql = "INSERT INTO TaiKhoan (TenDangNhap, MatKhauHash, Salt, VaiTro, MaSV, HoTen, Email) VALUES (?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement ps2 = conn.prepareStatement(insertSql)) {
                ps2.setString(1, username);
                ps2.setString(2, hash);
                ps2.setString(3, salt);
                ps2.setString(4, role.name());
                ps2.setString(5, studentId);
                ps2.setString(6, fullName);
                ps2.setString(7, email);
                ps2.executeUpdate();
            }
        } catch (Exception ignored) {}
    }

    public boolean accountExists(String username) {
        if (username == null || username.trim().isEmpty()) return false;
        String sql = "SELECT COUNT(*) FROM TaiKhoan WHERE LOWER(TenDangNhap) = LOWER(?)";
        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1) > 0;
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    public boolean studentIdAlreadyLinked(String studentId) {
        if (studentId == null || studentId.trim().isEmpty()) return false;
        String sql = "SELECT COUNT(*) FROM TaiKhoan WHERE UPPER(MaSV) = UPPER(?) AND VaiTro = 'HOCSINH'";
        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, studentId.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1) > 0;
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    public boolean studentRecordExists(String studentId) {
        if (studentId == null || studentId.trim().isEmpty()) return false;
        String sql = "SELECT COUNT(*) FROM SinhVien WHERE UPPER(MaSV) = UPPER(?)";
        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, studentId.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1) > 0;
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    public UserAccount registerNewAccount(String username, String rawPassword, UserAccount.Role role,
                                          String studentId, String fullName, String email) throws Exception {
        if (username == null || username.trim().length() < 3) {
            throw new IllegalArgumentException("Tên đăng nhập phải có từ 3 ký tự trở lên!");
        }
        if (rawPassword == null || rawPassword.trim().length() < 6) {
            throw new IllegalArgumentException("Mật khẩu phải có tối thiểu 6 ký tự!");
        }
        String cleanUser = InputValidator.validateAndNormalizeUsername(username);
        if (accountExists(cleanUser)) {
            throw new IllegalArgumentException("Tên đăng nhập '" + cleanUser + "' đã tồn tại trên hệ thống!");
        }

        String salt = PasswordHasher.generateSalt();
        String hash = PasswordHasher.hashPassword(rawPassword.trim(), salt);
        String cleanSvId;
        if (role == UserAccount.Role.GIANGVIEN || role == UserAccount.Role.ADMIN) {
            cleanSvId = "";
        } else {
            cleanSvId = (studentId != null && !studentId.trim().isEmpty())
                    ? InputValidator.normalizeAndValidateStudentId(studentId) : "";
            if (cleanSvId.isEmpty()) {
                throw new IllegalArgumentException("Tài khoản Sinh viên bắt buộc phải nhập Mã Sinh Viên liên kết!");
            }
            if (!studentRecordExists(cleanSvId)) {
                throw new IllegalArgumentException("Mã Sinh Viên '" + cleanSvId + "' chưa tồn tại trong hồ sơ SinhVien của nhà trường!");
            }
            if (studentIdAlreadyLinked(cleanSvId)) {
                throw new IllegalArgumentException("Mã Sinh Viên '" + cleanSvId + "' đã được liên kết với một tài khoản Sinh viên khác trên hệ thống!");
            }
        }
        String cleanName = (fullName != null && !fullName.trim().isEmpty())
                ? InputValidator.normalizeAndValidateFullName(fullName) : cleanUser;
        String defaultDomain = (role == UserAccount.Role.GIANGVIEN || role == UserAccount.Role.ADMIN)
                ? "@ptithcm.edu.vn" : "@student.ptithcm.edu.vn";
        String cleanEmail = (email != null && !email.trim().isEmpty()) ? email.trim() : cleanUser.toLowerCase() + defaultDomain;

        String insertSql = "INSERT INTO TaiKhoan (TenDangNhap, MatKhauHash, Salt, VaiTro, MaSV, HoTen, Email) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(insertSql)) {
            ps.setString(1, cleanUser);
            ps.setString(2, hash);
            ps.setString(3, salt);
            ps.setString(4, role.name());
            ps.setString(5, cleanSvId);
            ps.setString(6, cleanName);
            ps.setString(7, cleanEmail);
            ps.executeUpdate();
        }
        // Tuyệt đối không trả passwordHash và salt về Client qua UDP
        return new UserAccount(cleanUser, "", "", role, cleanSvId, cleanName, cleanEmail);
    }

    public boolean changePassword(String username, String oldPassword, String newPassword) throws Exception {
        if (newPassword == null || newPassword.trim().length() < 6) {
            throw new IllegalArgumentException("Mật khẩu mới phải có ít nhất 6 ký tự!");
        }
        if (oldPassword != null && oldPassword.trim().equals(newPassword.trim())) {
            throw new IllegalArgumentException("Mật khẩu mới không được trùng với mật khẩu hiện tại!");
        }
        UserAccount verified = authenticateUser(username, oldPassword);
        if (verified == null) {
            throw new IllegalArgumentException("Tên đăng nhập hoặc mật khẩu hiện tại không chính xác!");
        }
        String newSalt = PasswordHasher.generateSalt();
        String newHash = PasswordHasher.hashPassword(newPassword.trim(), newSalt);

        String updateSql = "UPDATE TaiKhoan SET MatKhauHash = ?, Salt = ? WHERE LOWER(TenDangNhap) = LOWER(?)";
        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(updateSql)) {
            ps.setString(1, newHash);
            ps.setString(2, newSalt);
            ps.setString(3, username.trim());
            ps.executeUpdate();
        }
        return true;
    }

    public UserAccount authenticateUser(String username, String password) {
        if (username == null || password == null) return null;

        String sql = "SELECT TenDangNhap, MatKhauHash, Salt, VaiTro, MaSV, HoTen, Email FROM TaiKhoan WHERE LOWER(TenDangNhap) = LOWER(?)";
        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, username.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String salt = rs.getString("Salt");
                    String hash = rs.getString("MatKhauHash");
                    if (PasswordHasher.verifyPassword(password.trim(), salt, hash)) {
                        UserAccount.Role role = UserAccount.Role.valueOf(rs.getString("VaiTro"));
                        // Xóa trắng passwordHash và salt để không bao giờ rò rỉ qua mạng UDP
                        return new UserAccount(
                                rs.getString("TenDangNhap"),
                                "",
                                "",
                                role,
                                rs.getString("MaSV"),
                                rs.getString("HoTen"),
                                rs.getString("Email")
                        );
                    }
                    return null;
                }
            }
        } catch (Exception e) {
            System.err.println("Lỗi xác thực: " + e.getMessage());
        }
        return null;
    }

    public List<String[]> getAllAccountsForInspection() {
        List<String[]> list = new ArrayList<>();
        String sql = "SELECT TenDangNhap, VaiTro, MaSV, HoTen, Email, Salt, MatKhauHash FROM TaiKhoan ORDER BY TenDangNhap ASC";
        try (Connection conn = ConnectionPool.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new String[]{
                        rs.getString("TenDangNhap"),
                        rs.getString("VaiTro"),
                        rs.getString("MaSV") != null ? rs.getString("MaSV") : "---",
                        rs.getString("HoTen") != null ? rs.getString("HoTen") : "---",
                        rs.getString("Email") != null ? rs.getString("Email") : "---",
                        rs.getString("Salt"),
                        rs.getString("MatKhauHash")
                });
            }
        } catch (Exception ignored) {}
        return list;
    }
}
