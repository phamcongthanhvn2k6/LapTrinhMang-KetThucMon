package com.qlsv.model;

import java.io.Serializable;

/**
 * ============================================================================
 * FILE: UserAccount.java
 * NGƯỜI PHỤ TRÁCH: Dương Trung Dũng (MSSV: N24DTCN017) - Thành viên (7%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Lớp Model đại diện cho Tài khoản Người dùng trong hệ thống phân quyền RBAC
 *      gồm 3 vai trò (Role): ADMIN (Quản trị viên), GIANGVIEN (Giảng viên),
 *      và HOCSINH (Học sinh / Sinh viên).
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM / THUỘC TÍNH:
 *    - enum Role: Định nghĩa 3 cấp độ quyền hạn truy cập hệ thống.
 *    - username: Tên đăng nhập duy nhất (Primary Key của bảng TaiKhoan).
 *    - passwordHash & salt: Chuỗi băm mật khẩu PBKDF2-HMAC-SHA256 và muối 16-byte.
 *    - studentId: Mã sinh viên liên kết (dùng cho cơ chế Anti-IDOR để khóa quyền Sinh viên
 *      chỉ được phép xem đúng hồ sơ điểm của mã sinh viên này).
 *    - fullName, email: Họ tên hiển thị và Email dùng để xác minh khi Quên mật khẩu.
 *
 * 3. ĐIỂM CẦN LƯU Ý KHI BẢO VỆ / VẤN ĐÁP:
 *    - Thuộc tính `studentId` là cầu nối giữa bảng `TaiKhoan` và bảng `SinhVien`.
 *      Mỗi mã sinh viên chỉ được phép liên kết với tối đa 1 tài khoản tự đăng ký.
 * ============================================================================
 */
public class UserAccount implements Serializable {
    private static final long serialVersionUID = 1L;

    public enum Role {
        ADMIN("Quản trị viên"),
        GIANGVIEN("Giảng viên"),
        HOCSINH("Học sinh / Sinh viên");

        private final String displayName;
        Role(String displayName) {
            this.displayName = displayName;
        }
        public String getDisplayName() {
            return displayName;
        }
    }

    private String username;
    private String passwordHash;
    private String salt;
    private Role role;
    private String studentId; // If HOCSINH
    private String fullName;
    private String email;

    public UserAccount() {
    }

    public UserAccount(String username, String passwordHash, String salt, Role role, String studentId, String fullName, String email) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.salt = salt;
        this.role = role;
        this.studentId = studentId;
        this.fullName = fullName;
        this.email = email;
    }

    public UserAccount(String username, String fullName, Role role, String studentId) {
        this.username = username;
        this.fullName = fullName;
        this.role = role;
        this.studentId = studentId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getSalt() {
        return salt;
    }

    public void setSalt(String salt) {
        this.salt = salt;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public String getStudentId() {
        return studentId;
    }

    public void setStudentId(String studentId) {
        this.studentId = studentId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }
}
