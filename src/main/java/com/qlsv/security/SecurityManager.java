package com.qlsv.security;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

/**
 * =================================================================================================
 * [NHÓM 2 - ĐỒ ÁN KẾT THÚC HỌC PHẦN LẬP TRÌNH MẠNG - PTIT]
 * - THÀNH VIÊN PHỤ TRÁCH: PHẠM CÔNG THÀNH (Mã SV: N24DTCN079 - Nhóm Trưởng - Tỷ trọng: 32%)
 * - CÔNG DỤNG FILE: Trung tâm Điều phối Bảo mật Đa lớp (Dual-Cipher Cryptographic Engine & Packet Signer).
 *   Quản lý chuyển đổi trực tuyến giữa chuẩn mã hóa DES (56-bit) và AES-256-GCM, đồng thời cung cấp
 *   dịch vụ ký số và xác thực gói tin RUDP bằng thuật toán HMAC-SHA256.
 * - CHỨC NĂNG CÁC HÀM CHÍNH:
 *   + getCurrentAlgo() / setCurrentAlgo(): Lấy hoặc chuyển đổi thuật toán mã hóa CSDL đang kích hoạt (DES hoặc AES_256).
 *   + encrypt(String data, String passkey): Mã hóa dữ liệu nhạy cảm (Họ tên, Điểm thành phần) theo thuật toán hiện hành.
 *   + decrypt(String ciphertext, String passkey): Giải mã dữ liệu từ CSDL; tự động nhận diện tiền tố "GCM:" của AES-256-GCM
 *     và hỗ trợ giải mã chéo thông minh để không bao giờ lỗi định dạng khi xoay khóa.
 *   + computeHmacSha256(String data): Tính chữ ký số HMAC-SHA256 Base64 với khóa bí mật Master Secret.
 *   + verifyHmacSha256(String data, String signature): Đối chiếu chữ ký HMAC theo thời gian hằng số (MessageDigest.isEqual)
 *     để chống tấn công đo thời gian (Timing Attack).
 * =================================================================================================
 */
public class SecurityManager {

    public enum EncryptionAlgo {
        DES("DES (56-bit Chuẩn Đề Bài)"),
        AES_256("AES-256-GCM (Chuẩn Đại Học Hiện Đại)");

        private final String displayName;

        EncryptionAlgo(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }

        @Override
        public String toString() {
            return displayName;
        }
    }

    private static EncryptionAlgo currentAlgo = EncryptionAlgo.DES;
    private static final String PACKET_HMAC_SECRET = "PTIT_RUDP_HMAC_SHA256_MASTER_SECRET_2025";

    public static EncryptionAlgo getCurrentAlgo() {
        return currentAlgo;
    }

    public static void setCurrentAlgo(EncryptionAlgo algo) {
        if (algo != null) {
            currentAlgo = algo;
        }
    }

    public static String encrypt(String data, String passkey) throws Exception {
        if (data == null) return null;
        if (currentAlgo == EncryptionAlgo.AES_256) {
            return AESEncryption.encrypt(data, passkey);
        } else {
            return DESEncryption.encrypt(data, passkey);
        }
    }

    public static String decrypt(String ciphertext, String passkey) throws Exception {
        if (ciphertext == null) return null;
        if (ciphertext.startsWith("GCM:")) {
            return AESEncryption.decrypt(ciphertext, passkey);
        }
        try {
            if (currentAlgo == EncryptionAlgo.AES_256) {
                return AESEncryption.decrypt(ciphertext, passkey);
            } else {
                return DESEncryption.decrypt(ciphertext, passkey);
            }
        } catch (Exception e) {
            // Automatic fallback between DES and AES so existing records never fail to decrypt
            try {
                return DESEncryption.decrypt(ciphertext, passkey);
            } catch (Exception ex) {
                return AESEncryption.decrypt(ciphertext, passkey);
            }
        }
    }

    /**
     * Ký số gói tin RUDP bằng thuật toán HMAC-SHA256 để chống sửa đổi dữ liệu trên đường truyền (Anti-Tampering).
     */
    public static String computeHmacSha256(String data) {
        return computeHmacSha256(data, PACKET_HMAC_SECRET);
    }

    public static String computeHmacSha256(String data, String secret) {
        if (data == null) return "";
        try {
            Mac sha256Hmac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKey = new SecretKeySpec(
                    (secret != null ? secret : PACKET_HMAC_SECRET).getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"
            );
            sha256Hmac.init(secretKey);
            byte[] macBytes = sha256Hmac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(macBytes);
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Xác thực chữ ký số HMAC-SHA256 theo thời gian hằng số (Constant-time comparison) chống Timing Attack.
     */
    public static boolean verifyHmacSha256(String data, String signature) {
        if (signature == null || signature.isEmpty()) return false;
        String computed = computeHmacSha256(data);
        return MessageDigest.isEqual(
                computed.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8)
        );
    }
}
