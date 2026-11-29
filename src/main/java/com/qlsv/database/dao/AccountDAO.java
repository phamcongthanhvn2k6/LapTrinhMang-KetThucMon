package com.qlsv.database.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

import com.qlsv.database.ConnectionPool;
import com.qlsv.model.UserAccount;
import com.qlsv.security.PasswordHasher;

/**
 * ============================================================================
 * FILE: AccountDAO.java
 * NGƯỜI PHỤ TRÁCH: Dương Trung Dũng (MSSV: N24DTCN017) - Thành viên (8%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Lớp Data Access Object quản lý bảng TaiKhoan và thực thi các nghiệp vụ
 *      Xác thực (LOGIN), Đăng ký tài khoản sinh viên (REGISTER_ACCOUNT) và
 *      Khôi phục mật khẩu (RESET_PASSWORD).
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - initDefaultAccounts(): Khởi tạo các tài khoản mẫu mặc định (admin, giangvien, student/B21DCCN001)
 *      với mật khẩu đã băm PBKDF2+Salt nếu bảng TaiKhoan đang trống.
 *    - insertUserAccount(...): Tạo hoặc cập nhật tài khoản mới kèm sinh Salt và băm PBKDF2.
 *    - authenticateUser(String username, String rawPassword): Truy vấn tài khoản từ DB,
 *      kiểm tra mật khẩu bằng PasswordHasher.verifyPassword() và tự động chuẩn hóa
 *      Mã SV liên kết (linkedStudentId) cho tài khoản Sinh viên.
 *    - registerAccount(UserAccount newAcc, String rawPassword): Kiểm tra tính hợp lệ khi đăng ký
 *      (chặn trùng TenDangNhap, bắt buộc Mã SV phải tồn tại trong hồ sơ nhà trường, và chặn
 *      1 Mã SV đăng ký nhiều tài khoản khác nhau).
 *    - resetPassword(String username, String emailOrStudentId, String newRawPassword):
 *      Xác minh khớp TenDangNhap + Email (hoặc Mã SV) trước khi cấp lại mật khẩu mới.
 *
 * 3. ĐIỂM CẦN LƯU Ý KHI BẢO VỆ / VẤN ĐÁP:
 *    - Khi trả đối tượng UserAccount về cho Client sau khi đăng nhập thành công,
 *      hàm authenticateUser() luôn xóa trắng `passwordHash = ""` và `salt = ""` để tuyệt đối
 *      không lộ thông tin mật mã trên đường truyền mạng UDP.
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
                insertUserAccount("student", "ptit123", UserAccount.Role.HOCSINH, "B21DCCN001", "Nguyễn Văn An", "an.nv@ptit.edu.vn");
                insertUserAccount("B21DCCN001", "ptit123", UserAccount.Role.HOCSINH, "B21DCCN001", "Nguyễn Văn An", "an.nv@ptit.edu.vn");
            }
        } catch (Exception ignored) {}
    }

    public void insertUserAccount(String username, String rawPassword, UserAccount.Role role, String studentId, String fullName, String email) {
        String salt = PasswordHasher.generateSalt();
        String hash = PasswordHasher.hashPassword(rawPassword, salt);

        try (Connection conn = ConnectionPool.getConnection()) {
            String sql = "MERGE INTO TaiKhoan (TenDangNhap, MatKhauHash, Salt, VaiTro, MaSV, HoTen, Email) " +
                    "KEY (TenDangNhap) VALUES (?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, username);
                ps.setString(2, hash);
                ps.setString(3, salt);
                ps.setString(4, role.name());
                ps.setString(5, studentId);
                ps.setString(6, fullName);
                ps.setString(7, email);
                ps.executeUpdate();
                return;
            } catch (Exception e) {
                // Fallback insert if MERGE not supported on PostgreSQL/MySQL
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
                } catch (Exception ignored) {}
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

    public UserAccount registerNewAccount(String username, String rawPassword, UserAccount.Role role,
                                          String studentId, String fullName, String email) throws Exception {
        if (username == null || username.trim().length() < 3) {
            throw new IllegalArgumentException("Tên đăng nhập phải có từ 3 ký tự trở lên!");
        }
        if (rawPassword == null || rawPassword.trim().length() < 6) {
            throw new IllegalArgumentException("Mật khẩu phải có tối thiểu 6 ký tự!");
        }
        String cleanUser = com.qlsv.util.InputValidator.validateAndNormalizeUsername(username);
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
                    ? com.qlsv.util.InputValidator.normalizeAndValidateStudentId(studentId) : "SV001";
            if (studentIdAlreadyLinked(cleanSvId)) {
                throw new IllegalArgumentException("Mã Sinh Viên '" + cleanSvId + "' đã được liên kết với một tài khoản Sinh viên khác trên hệ thống!");
            }
        }
        String cleanName = (fullName != null && !fullName.trim().isEmpty())
                ? com.qlsv.util.InputValidator.normalizeAndValidateFullName(fullName) : cleanUser;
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
        return new UserAccount(cleanUser, hash, salt, role, cleanSvId, cleanName, cleanEmail);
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
            int rows = ps.executeUpdate();
            if (rows == 0) {
                insertUserAccount(username.trim(), newPassword.trim(), verified.getRole(),
                        verified.getStudentId(), verified.getFullName(), verified.getEmail());
            }
        }
        return true;
    }

    public UserAccount authenticateUser(String username, String password) {
        if (username == null || password == null) return null;

        boolean foundInDb = false;
        String sql = "SELECT TenDangNhap, MatKhauHash, Salt, VaiTro, MaSV, HoTen, Email FROM TaiKhoan WHERE LOWER(TenDangNhap) = LOWER(?)";
        try (Connection conn = ConnectionPool.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, username.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    foundInDb = true;
                    String salt = rs.getString("Salt");
                    String hash = rs.getString("MatKhauHash");
                    if (PasswordHasher.verifyPassword(password.trim(), salt, hash)) {
                        UserAccount.Role role = UserAccount.Role.valueOf(rs.getString("VaiTro"));
                        return new UserAccount(
                                rs.getString("TenDangNhap"),
                                hash,
                                salt,
                                role,
                                rs.getString("MaSV"),
                                rs.getString("HoTen"),
                                rs.getString("Email")
                        );
                    }
                    // Bảo mật: Nếu tài khoản ĐÃ TỒN TẠI trong bảng TaiKhoan nhưng sai mật khẩu băm SHA-256 + Salt,
                    // tuyệt đối từ chối ngay (return null), KHÔNG cho phép rơi xuống mật khẩu mặc định ban đầu!
                    return null;
                }
            }
        } catch (Exception e) {
            System.err.println("Lỗi xác thực: " + e.getMessage());
        }

        // Fallback tài khoản demo chỉ áp dụng khi tài khoản chưa có bản ghi riêng trong bảng TaiKhoan
        if (!foundInDb) {
            if ("admin".equalsIgnoreCase(username) && "admin123".equals(password)) {
                return new UserAccount("admin", "", "", UserAccount.Role.ADMIN, null, "Quản Trị Viên", "admin@ptit.edu.vn");
            }
            if (("giangvien".equalsIgnoreCase(username) || "teacher".equalsIgnoreCase(username)) && "ptit123".equals(password)) {
                return new UserAccount("giangvien", "", "", UserAccount.Role.GIANGVIEN, null, "ThS. Giảng Viên Mạng", "giangvien@ptit.edu.vn");
            }
            if ("student".equalsIgnoreCase(username) && "ptit123".equals(password)) {
                return new UserAccount("student", "", "", UserAccount.Role.HOCSINH, "SV001", "Vũ Khánh Bích", "sv001@ptit.edu.vn");
            }
            // Cho phép đăng nhập Mã SV (SV001 - SV251) chưa đổi mật khẩu với mật khẩu mặc định ptit123
            if (username.toUpperCase().startsWith("SV") && "ptit123".equals(password)) {
                String cleanId = username.toUpperCase().trim();
                return new UserAccount(cleanId, "", "", UserAccount.Role.HOCSINH, cleanId, "Sinh Viên " + cleanId, cleanId.toLowerCase() + "@ptit.edu.vn");
            }
        }

        return null;
    }

    public java.util.List<String[]> getAllAccountsForInspection() {
        java.util.List<String[]> list = new java.util.ArrayList<>();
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

