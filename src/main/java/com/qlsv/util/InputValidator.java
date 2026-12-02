package com.qlsv.util;

import java.util.regex.Pattern;

import com.qlsv.model.StudentData;

/**
 * ============================================================================
 * FILE: InputValidator.java
 * NGƯỜI PHỤ TRÁCH: Nguyễn Quang Hoàng (MSSV: N24DTCN032) - Thành viên Nòng cốt (18%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Bộ Kiểm tra & Chuẩn hóa Dữ liệu Đầu vào Tập trung (Centralized Client & Server-side
 *      Input Validation & Sanitization).
 *    - Bảo vệ hệ thống khỏi dữ liệu rác, lỗi định dạng dấu phẩy thập phân kiểu Việt Nam (`8,5`),
 *      lỗi tràn số thực (`NaN` / `Infinity`), lỗi trùng mã sinh viên do khác chữ hoa/thường,
 *      và các chuỗi tiêm nhiễm độc hại (XSS / SQL Injection payloads).
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - normalizeAndValidateStudentId(String rawId): Cắt khoảng trắng, chuyển thành chữ IN HOA
 *      và kiểm tra biểu thức chính quy `^[A-Z0-9_-]{3,25}$`.
 *    - normalizeAndValidateFullName(String rawName): Kiểm tra họ tên phải chứa chữ cái tiếng Việt
 *      hợp lệ, chặn số và ký tự đặc biệt (`<>"';\|@#$%^&*`), tự động chuẩn hóa viết hoa chữ cái
 *      đầu mỗi từ (Title Case: `"  nguyễn   văn an "` -> `"Nguyễn Văn An"`).
 *    - parseAndValidateScore(String rawText, String fieldLabel): Tự động đổi dấu phẩy `,`
 *      thành dấu chấm `.` trước khi ép kiểu số thực và kiểm tra biên `[0.0, 10.0]`.
 *    - validateScoreValue(double score, String fieldLabel): Chặn `Double.isNaN()`, `Double.isInfinite()`
 *      và điểm nằm ngoài đoạn `[0.0, 10.0]`, sau đó làm tròn chuẩn 2 chữ số thập phân.
 *    - validateAndNormalizeStudentData(StudentData data): Hàm tổng hợp kiểm tra toàn diện một
 *      đối tượng `StudentData` trước khi truyền qua UDP hoặc ghi xuống CSDL.
 *
 * 3. ĐIỂM CẦN LƯU Ý KHI BẢO VỆ / VẤN ĐÁP:
 *    - Tại sao phải đặt `InputValidator` ở cả Client lẫn Server?
 *      + Ở Client: Phản hồi lỗi tức thời cho người dùng trên giao diện Swing mà không tốn băng thông mạng.
 *      + Ở Server: Chốt chặn bảo mật bắt buộc vì kẻ tấn công có thể tự viết script gửi thẳng gói UDP
 *        bỏ qua giao diện ClientGUI.
 * ============================================================================
 */
public class InputValidator {

    private static final Pattern STUDENT_ID_PATTERN = Pattern.compile("^[A-Z0-9_-]{3,25}$");
    private static final Pattern COURSE_CODE_PATTERN = Pattern.compile("^[A-Z0-9_-]{4,15}$");
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-zA-Z0-9_.-]{3,30}$");
    private static final Pattern HAS_LETTER_PATTERN = Pattern.compile(".*\\p{L}+.*");
    private static final Pattern INVALID_NAME_CHARS = Pattern.compile(".*[0-9<>\"';\\\\/|@#$%^&*=+~`]+.*");

    public static String normalizeAndValidateCourseCode(String rawCourse) throws IllegalArgumentException {
        if (rawCourse == null || rawCourse.trim().isEmpty()) {
            throw new IllegalArgumentException("Mã học phần không được để trống!");
        }
        String normalized = rawCourse.trim().toUpperCase();
        if (!COURSE_CODE_PATTERN.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Mã học phần '" + rawCourse + "' không hợp lệ (Chỉ chấp nhận chữ cái và số, dài 4-15 ký tự, VD: INT1339)!");
        }
        return normalized;
    }

    public static String validateAndNormalizeUsername(String rawUser) throws IllegalArgumentException {
        if (rawUser == null || rawUser.trim().isEmpty()) {
            throw new IllegalArgumentException("Tên đăng nhập không được để trống!");
        }
        String clean = rawUser.trim().toLowerCase();
        if (!USERNAME_PATTERN.matcher(clean).matches()) {
            throw new IllegalArgumentException("Tên đăng nhập '" + rawUser + "' không hợp lệ (Chỉ gồm chữ cái không dấu, chữ số, dấu '_', '.', '-', độ dài 3-30 ký tự)!");
        }
        return clean;
    }

    public static String validateAndSanitizeReasonOrNote(String rawText, String fieldLabel, int minLen, int maxLen) throws IllegalArgumentException {
        if (rawText == null || rawText.trim().isEmpty()) {
            throw new IllegalArgumentException(fieldLabel + " không được để trống!");
        }
        // Loại bỏ ký tự phân cách giao thức '|' để chống tấn công Protocol Delimiter Injection
        String sanitized = rawText.trim().replace('|', '/').replaceAll("\\s+", " ");
        if (sanitized.length() < minLen || sanitized.length() > maxLen) {
            throw new IllegalArgumentException(fieldLabel + " phải có độ dài từ " + minLen + " đến " + maxLen + " ký tự!");
        }
        return sanitized;
    }

    public static String normalizeAndValidateStudentId(String rawId) throws IllegalArgumentException {
        if (rawId == null || rawId.trim().isEmpty()) {
            throw new IllegalArgumentException("Mã sinh viên không được để trống!");
        }
        String normalized = rawId.trim().toUpperCase();
        if (!STUDENT_ID_PATTERN.matcher(normalized).matches()) {
            throw new IllegalArgumentException(
                    "Mã sinh viên '" + rawId + "' không hợp lệ! (Chỉ chấp nhận chữ cái, chữ số, dài 3-25 ký tự, VD: SV001 hoặc B21DCCN001)");
        }
        return normalized;
    }

    public static String normalizeAndValidateFullName(String rawName) throws IllegalArgumentException {
        if (rawName == null || rawName.trim().isEmpty()) {
            throw new IllegalArgumentException("Họ và tên sinh viên không được để trống!");
        }
        String normalized = rawName.trim().replaceAll("\\s+", " ");
        if (normalized.length() < 2 || normalized.length() > 100) {
            throw new IllegalArgumentException("Họ và tên sinh viên phải có độ dài từ 2 đến 100 ký tự!");
        }
        if (!HAS_LETTER_PATTERN.matcher(normalized).matches() || INVALID_NAME_CHARS.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Họ và tên sinh viên '" + rawName + "' không hợp lệ (Không được chứa chữ số hoặc ký tự đặc biệt)!");
        }
        return normalized;
    }

    public static double parseAndValidateScore(String rawScore, String fieldLabel) throws IllegalArgumentException {
        if (rawScore == null || rawScore.trim().isEmpty()) {
            throw new IllegalArgumentException(fieldLabel + " không được để trống!");
        }
        // Hỗ trợ bàn phím tiếng Việt gõ dấu phẩy thập phân (VD: "8,5" -> "8.5")
        String cleaned = rawScore.trim().replace(',', '.');
        double val;
        try {
            val = Double.parseDouble(cleaned);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(fieldLabel + " ('" + rawScore + "') phải là số thực hợp lệ (VD: 8.5 hoặc 8,5)!");
        }
        return validateScoreValue(val, fieldLabel);
    }

    public static double validateScoreValue(double val, String fieldLabel) throws IllegalArgumentException {
        if (Double.isNaN(val) || Double.isInfinite(val)) {
            throw new IllegalArgumentException(fieldLabel + " không hợp lệ (NaN/Infinite)!");
        }
        if (val < 0.0 || val > 10.0) {
            throw new IllegalArgumentException(fieldLabel + " (" + val + ") phải nằm trong khoảng từ 0.0 đến 10.0!");
        }
        return Math.round(val * 100.0) / 100.0;
    }

    public static StudentData validateAndNormalizeStudentData(StudentData data) throws IllegalArgumentException {
        if (data == null) {
            throw new IllegalArgumentException("Dữ liệu sinh viên rỗng!");
        }
        String cleanId = normalizeAndValidateStudentId(data.getStudentId());
        String cleanName = normalizeAndValidateFullName(data.getFullName());
        double cleanCC = validateScoreValue(data.getScoreMath(), "Điểm Chuyên cần (10%)");
        double cleanGK = validateScoreValue(data.getScoreLiterature(), "Điểm Giữa kỳ (20%)");
        double cleanCK = validateScoreValue(data.getScoreEnglish(), "Điểm Thi kết thúc (70%)");

        data.setStudentId(cleanId);
        data.setFullName(cleanName);
        data.setScoreMath(cleanCC);
        data.setScoreLiterature(cleanGK);
        data.setScoreEnglish(cleanCK);
        return data;
    }
}

