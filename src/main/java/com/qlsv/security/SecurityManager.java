package com.qlsv.security;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

/**
 * =================================================================================================
 * [NHÓM 2 - ĐỒ ÁN KẾT THÚC HỌC PHẦN LẬP TRÌNH MẠNG - PTIT]
 * - THÀNH VIÊN PHỤ TRÁCH: PHẠM CÔNG THÀNH (Mã SV: N24DTCN079 - Nhóm Trưởng - Tỷ trọng: 30%)
 * - CÔNG DỤNG FILE: Trung tâm Điều phối Bảo mật Đa lớp (Dual-Cipher Cryptographic Engine & Packet Signer).
 *   Quản lý chuyển đổi giữa chuẩn mã hóa DES (56-bit) và AES-256-GCM, đồng thời cung cấp
 *   dịch vụ ký số và xác thực gói tin RUDP bằng thuật toán HMAC-SHA256.
 * =================================================================================================
 */
public class SecurityManager {

    public enum EncryptionAlgo {
        DES("DES (56-bit Chuẩn Đề Bài)"),
        AES_256("AES-256-GCM (Mở Rộng Hiện Đại)");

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

    private static volatile EncryptionAlgo currentAlgo = EncryptionAlgo.DES;
    private static final String DEFAULT_DEV_HMAC_SECRET = "PTIT_RUDP_HMAC_DEV_ONLY_KEY";

    private static String resolveHmacSecret() {
        String prop = System.getProperty("qlsv.hmac.secret");
        if (prop != null && !prop.isBlank()) {
            return prop.trim();
        }
        String env = System.getenv("QLSV_HMAC_SECRET");
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        return DEFAULT_DEV_HMAC_SECRET;
    }

    public static EncryptionAlgo getCurrentAlgo() {
        return currentAlgo;
    }

    public static void setCurrentAlgo(EncryptionAlgo algo) {
        if (algo != null) {
            currentAlgo = algo;
        }
    }

    public static void validateKeyForCurrentAlgo(String rawKey) throws IllegalArgumentException {
        if (currentAlgo == EncryptionAlgo.DES) {
            DESEncryption.validateStrictEightByteKey(rawKey);
        } else {
            if (rawKey == null || rawKey.trim().length() < 8) {
                throw new IllegalArgumentException("Khóa AES-256-GCM phải có độ dài tối thiểu 8 ký tự!");
            }
        }
    }

    public static String encrypt(String data, String passkey) throws Exception {
        if (data == null) return null;
        if (currentAlgo == EncryptionAlgo.AES_256) {
            return AESEncryption.encrypt(data, passkey);
        }
        return DESEncryption.encrypt(data, passkey);
    }

    /**
     * Giải mã bản mã theo đúng chuẩn của dữ liệu:
     * - Bản mã bắt đầu bằng "GCM:" luôn giải mã bằng AES-256-GCM.
     * - Bản mã không có "GCM:" trong chế độ DES giải mã nghiêm ngặt bằng DES (không fallback ẩn lỗi sai khóa).
     */
    public static String decrypt(String ciphertext, String passkey) throws Exception {
        if (ciphertext == null) return null;
        if (ciphertext.startsWith("GCM:")) {
            return AESEncryption.decrypt(ciphertext, passkey);
        }
        if (currentAlgo == EncryptionAlgo.AES_256) {
            try {
                return AESEncryption.decrypt(ciphertext, passkey);
            } catch (Exception aesEx) {
                if (passkey != null && passkey.getBytes(StandardCharsets.UTF_8).length == DESEncryption.DES_KEY_LENGTH_BYTES) {
                    return DESEncryption.decrypt(ciphertext, passkey);
                }
                throw aesEx;
            }
        }
        return DESEncryption.decrypt(ciphertext, passkey);
    }

    public static String computeHmacSha256(String data) {
        return computeHmacSha256(data, resolveHmacSecret());
    }

    public static String computeHmacSha256(String data, String secret) {
        if (data == null) return "";
        try {
            Mac sha256Hmac = Mac.getInstance("HmacSHA256");
            String keyMaterial = (secret != null && !secret.isEmpty()) ? secret : resolveHmacSecret();
            SecretKeySpec secretKey = new SecretKeySpec(
                    keyMaterial.getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"
            );
            sha256Hmac.init(secretKey);
            byte[] macBytes = sha256Hmac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(macBytes);
        } catch (Exception e) {
            return "";
        }
    }

    public static boolean verifyHmacSha256(String data, String signature) {
        if (signature == null || signature.isEmpty()) return false;
        String computed = computeHmacSha256(data);
        return MessageDigest.isEqual(
                computed.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8)
        );
    }
}
