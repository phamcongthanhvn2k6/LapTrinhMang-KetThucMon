package com.qlsv.security;

import javax.crypto.BadPaddingException;
import javax.crypto.Cipher;
import javax.crypto.IllegalBlockSizeException;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.DESKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * =================================================================================================
 * [NHÓM 2 - ĐỒ ÁN KẾT THÚC HỌC PHẦN LẬP TRÌNH MẠNG - PTIT]
 * - THÀNH VIÊN PHỤ TRÁCH: PHẠM CÔNG THÀNH (Mã SV: N24DTCN079 - Nhóm Trưởng - Tỷ trọng: 30%)
 * - CÔNG DỤNG FILE: Cài đặt thuật toán mã hóa khối đối xứng chuẩn DES (DES/ECB/PKCS5Padding + Base64)
 *   với khóa đúng 8 bytes UTF-8 (64-bit) nhập trực tiếp từ giao diện Server.
 * =================================================================================================
 */
public class DESEncryption {

    public static final int DES_KEY_LENGTH_BYTES = 8;
    private static final String TRANSFORMATION = "DES/ECB/PKCS5Padding";

    /**
     * Kiểm tra khóa DES nhập từ giao diện phải đúng 8 bytes UTF-8 (8 ký tự ASCII) theo chuẩn DES 64-bit.
     */
    public static void validateStrictEightByteKey(String rawKey) throws IllegalArgumentException {
        if (rawKey == null || rawKey.isEmpty()) {
            throw new IllegalArgumentException("Khóa DES chưa được nhập (yêu cầu đúng 8 ký tự / 8 bytes UTF-8).");
        }
        byte[] keyBytes = rawKey.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length != DES_KEY_LENGTH_BYTES) {
            throw new IllegalArgumentException(
                    "Khóa DES phải đúng 8 bytes UTF-8 (8 ký tự ASCII). Độ dài hiện tại: " + keyBytes.length + " bytes."
            );
        }
    }

    private static SecretKey buildSecretKey(String rawKey) throws Exception {
        validateStrictEightByteKey(rawKey);
        DESKeySpec desKeySpec = new DESKeySpec(rawKey.getBytes(StandardCharsets.UTF_8));
        SecretKeyFactory keyFactory = SecretKeyFactory.getInstance("DES");
        return keyFactory.generateSecret(desKeySpec);
    }

    /**
     * Mã hóa chuỗi UTF-8 bằng chuẩn DES/ECB/PKCS5Padding và trả về Base64.
     */
    public static String encrypt(String plainText, String key) throws Exception {
        if (plainText == null) {
            throw new IllegalArgumentException("Dữ liệu cần mã hóa DES không được null.");
        }
        if (plainText.isEmpty()) {
            return plainText;
        }
        SecretKey secretKey = buildSecretKey(key);
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, secretKey);

        byte[] encryptedBytes = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(encryptedBytes);
    }

    /**
     * Giải mã chuỗi Base64 bằng DES/ECB/PKCS5Padding; ném rõ lỗi khi sai khóa hoặc sai Base64.
     */
    public static String decrypt(String cipherText, String key) throws Exception {
        if (cipherText == null || cipherText.isEmpty()) {
            return cipherText;
        }
        SecretKey secretKey = buildSecretKey(key);
        byte[] decodedBytes;
        try {
            decodedBytes = Base64.getDecoder().decode(cipherText.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Dữ liệu mã hóa không đúng định dạng Base64: " + ex.getMessage(), ex);
        }

        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, secretKey);
        try {
            byte[] decryptedBytes = cipher.doFinal(decodedBytes);
            return new String(decryptedBytes, StandardCharsets.UTF_8);
        } catch (BadPaddingException ex) {
            throw new BadPaddingException("Giải mã DES thất bại (BadPaddingException): Khóa DES không đúng hoặc dữ liệu bị thay đổi.");
        } catch (IllegalBlockSizeException ex) {
            throw new IllegalBlockSizeException("Giải mã DES thất bại (IllegalBlockSizeException): Kích thước khối dữ liệu không hợp lệ.");
        }
    }
}
