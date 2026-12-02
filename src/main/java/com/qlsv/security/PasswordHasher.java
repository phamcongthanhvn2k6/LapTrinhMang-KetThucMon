package com.qlsv.security;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.KeySpec;
import java.util.Base64;

/**
 * ============================================================================
 * FILE: PasswordHasher.java
 * NGƯỜI PHỤ TRÁCH: Dương Trung Dũng (MSSV: N24DTCN017) - Thành viên (7%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Cung cấp dịch vụ Băm mật khẩu một chiều (One-Way Password Hashing) theo chuẩn
 *      công nghiệp PBKDF2WithHmacSHA256 kết hợp muối ngẫu nhiên (Cryptographic Salt 16-byte)
 *      với 31,000 vòng lặp (Iterations) nhằm chống tấn công Từ điển và Rainbow Table.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - generateSalt(): Sinh ngẫu nhiên mảng 16 bytes bằng SecureRandom và mã hóa Base64
 *      để mỗi tài khoản có một chuỗi Salt riêng biệt.
 *    - hashPassword(String password, String salt): Thực thi thuật toán dẫn xuất khóa
 *      PBKDF2WithHmacSHA256 (31,000 vòng lặp, độ dài khóa 256-bit) tạo chuỗi Hash Base64.
 *    - verifyPassword(String password, String salt, String expectedHash): Băm lại mật khẩu
 *      người dùng nhập vào cùng với Salt lưu trong DB và đối chiếu với expectedHash.
 *
 * 3. ĐIỂM CẦN LƯU Ý KHI BẢO VỆ / VẤN ĐÁP:
 *    - Tại sao dùng PBKDF2 + Salt thay vì MD5 hoặc SHA-256 thuần?
 *      Vì MD5/SHA-256 tính toán quá nhanh nên dễ bị GPU dò bằng bảng băm sẵn (Rainbow Table).
 *      PBKDF2 với 31,000 vòng lặp làm chậm quá trình dò mật khẩu và Salt ngẫu nhiên 16-byte
 *      đảm bảo 2 người dùng đặt cùng mật khẩu "ptit123" vẫn có 2 chuỗi Hash hoàn toàn khác nhau.
 * ============================================================================
 */
public class PasswordHasher {

    private static final int ITERATIONS = 31000;
    private static final int KEY_LENGTH = 256;

    public static String generateSalt() {
        SecureRandom random = new SecureRandom();
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt);
    }

    public static String hashPassword(String password, String salt) {
        try {
            byte[] saltBytes = Base64.getDecoder().decode(salt);
            KeySpec spec = new PBEKeySpec(password.toCharArray(), saltBytes, ITERATIONS, KEY_LENGTH);
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] hash = factory.generateSecret(spec).getEncoded();
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new RuntimeException("Lỗi băm mật khẩu PBKDF2: " + e.getMessage(), e);
        }
    }

    public static boolean verifyPassword(String password, String salt, String expectedHash) {
        if (password == null || salt == null || expectedHash == null) return false;
        String computedHash = hashPassword(password, salt);
        return computedHash.equals(expectedHash);
    }
}
