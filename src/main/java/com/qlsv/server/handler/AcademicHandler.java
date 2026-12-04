package com.qlsv.server.handler;

import com.google.gson.Gson;
import com.qlsv.database.DatabaseManager;
import com.qlsv.database.dao.AuditDAO;
import com.qlsv.model.GradeAppeal;
import com.qlsv.model.StudentResult;
import com.qlsv.model.StudentTranscript;
import com.qlsv.model.UserAccount;
import com.qlsv.network.PacketType;
import com.qlsv.network.UDPPacket;
import com.qlsv.security.SecurityManager;
import com.qlsv.server.SessionManager;
import com.qlsv.util.InputValidator;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * ============================================================================
 * FILE: AcademicHandler.java
 * NGƯỜI PHỤ TRÁCH:
 *   - Nguyễn Duy Quang Nhật (MSSV: N24DTCN119 - 20%): Luồng Phúc khảo 2 chiều (AppealDAO),
 *     Đăng ký tín chỉ học kỳ mới và Nhật ký Thanh tra (AuditDAO).
 *   - Cao Thành Long (MSSV: N24DTCN050 - 12%): Bảng điểm tín chỉ đa môn (TranscriptDAO),
 *     Khóa sổ điểm học kỳ & Đề cương học phần.
 *   - Phạm Công Thành (MSSV: N24DTCN079 - 30%): Xoay khóa mật mã trực tuyến & truyền đề cương phân mảnh.
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Handler phía Server xử lý các nghiệp vụ đào tạo & bảo mật mở rộng sau bước Đề tài 12.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - handleToggleGradeLock() / handleBroadcast(): Khóa/Mở khóa sổ điểm học kỳ (lưu bền vững SQL)
 *      và phát thông báo toàn trường qua UDP Server-Push.
 *    - handleGetAuditLogs(): Trả Nhật ký Thanh tra cho Giảng viên / Admin.
 *    - handleGetTranscript() / handleUpdateCourseGrade(): Xem & chấm điểm chi tiết đa học phần
 *      có bảo vệ Anti-IDOR.
 *    - handleSubmitAppeal() / handleGetAppeals() / handleResolveAppeal(): Luồng Phúc khảo 2 chiều.
 *    - handleRegisterCredits(): Kiểm tra quy chế 10–14/22 tín chỉ và tính học phí.
 *    - handleUploadCourseMaterial() / handleDownloadCourseMaterial(): Lưu SQL và cắt mảnh RUDP.
 *    - handleRotateCryptoKey(): Xoay khóa mật mã DES <-> AES-256-GCM.
 * ============================================================================
 */
public class AcademicHandler {

    private static final Gson gson = new Gson();

    private static String computeSha256Hex(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    public UDPPacket handleToggleGradeLock(UDPPacket packet, String clientIp, ServerContext ctx) {
        try {
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null || session.getRole() == UserAccount.Role.HOCSINH) {
                ctx.incrementSecurityThreatsBlocked();
                return UDPPacket.createError("BẢO VỆ PHÂN QUYỀN SERVER (ZERO-TRUST): Chỉ Quản trị viên / Phòng Giáo vụ đã xác thực mới có quyền Khóa hoặc Mở khóa sổ điểm!");
            }
            boolean targetLock = Boolean.parseBoolean(packet.getPayload());
            String operator = session.getUsername();
            SessionManager.getInstance().setGradebookLocked(targetLock, operator);
            DatabaseManager.getInstance().setPersistedGradebookLocked(targetLock);
            String statusMsg = targetLock
                    ? "ĐÃ KHÓA & CÔNG BỐ SỔ ĐIỂM HỌC KỲ (Chặn chỉnh sửa điểm)"
                    : "ĐÃ MỞ KHÓA SỔ ĐIỂM HỌC KỲ (Cho phép Giảng viên cập nhật điểm)";
            DatabaseManager.getInstance().logAudit(operator, targetLock ? "LOCK_GRADEBOOK" : "UNLOCK_GRADEBOOK", statusMsg, clientIp);
            ctx.log("[GIÁO VỤ - " + operator + "] " + statusMsg);
            ctx.broadcastPushEvent("GRADE_LOCK", statusMsg, String.valueOf(targetLock));
            return UDPPacket.createGradeLockStatus(targetLock, statusMsg);
        } catch (Exception ex) {
            return UDPPacket.createError("Lỗi đổi trạng thái khóa điểm: " + ex.getMessage());
        }
    }

    public UDPPacket handleBroadcast(UDPPacket packet, String clientIp, ServerContext ctx) {
        try {
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null || session.getRole() == UserAccount.Role.HOCSINH) {
                ctx.incrementSecurityThreatsBlocked();
                return UDPPacket.createError("BẢO VỆ PHÂN QUYỀN SERVER (ZERO-TRUST): Yêu cầu đăng nhập quyền Giảng viên/Admin để phát thông báo đào tạo!");
            }
            String operator = session.getFullName();
            String text = InputValidator.validateAndSanitizeReasonOrNote(packet.getPayload(), "Nội dung thông báo", 3, 400);
            DatabaseManager.getInstance().logAudit(session.getUsername(), "BROADCAST", "Phát thông báo: " + text, clientIp);
            ctx.broadcastPushEvent("ANNOUNCEMENT", "Thông báo từ " + operator + ": " + text, text);
            return new UDPPacket(PacketType.BROADCAST_ANNOUNCEMENT, true, "Đã phát thông báo tới toàn bộ sinh viên trực tuyến!", text);
        } catch (Exception ex) {
            return UDPPacket.createError("Lỗi phát thông báo: " + ex.getMessage());
        }
    }

    public UDPPacket handleGetAuditLogs(UDPPacket packet, ServerContext ctx) {
        try {
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null || session.getRole() == UserAccount.Role.HOCSINH) {
                ctx.incrementSecurityThreatsBlocked();
                return UDPPacket.createError("BẢO VỆ PHÂN QUYỀN SERVER (ZERO-TRUST): Chỉ Giảng viên hoặc Quản trị viên mới có quyền truy xuất Nhật ký Thanh tra!");
            }
            int limit = 50;
            try {
                if (packet.getPayload() != null) limit = Integer.parseInt(packet.getPayload().trim());
            } catch (Exception ignored) {}
            List<AuditDAO.AuditEntry> logs = DatabaseManager.getInstance().getRecentAuditLogs(limit);
            return UDPPacket.createAuditLogsResult(gson.toJson(logs));
        } catch (Exception ex) {
            return UDPPacket.createError("Lỗi tải nhật ký thanh tra: " + ex.getMessage());
        }
    }

    public UDPPacket handleGetTranscript(UDPPacket packet, String clientIp, ServerContext ctx) {
        try {
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null) {
                return UDPPacket.createError("YÊU CẦU ĐĂNG NHẬP: Vui lòng đăng nhập tài khoản để xem bảng điểm học phần!");
            }
            String studentId = InputValidator.normalizeAndValidateStudentId(packet.getPayload());
            if (session.getRole() == UserAccount.Role.HOCSINH
                    && session.getStudentId() != null && !session.getStudentId().isEmpty()
                    && !session.getStudentId().equalsIgnoreCase(studentId)) {
                ctx.incrementSecurityThreatsBlocked();
                DatabaseManager.getInstance().logAudit(session.getUsername(), "IDOR_TRANSCRIPT_BLOCKED",
                        "Chặn SV " + session.getStudentId() + " xem trái phép bảng điểm của SV khác (" + studentId + ")", clientIp);
                return UDPPacket.createError("BẢO MẬT QUYỀN RIÊNG TƯ SINH VIÊN: Tài khoản của bạn gắn với Mã SV " + session.getStudentId() + ", không được phép xem bảng điểm của sinh viên khác (" + studentId + ")!");
            }
            StudentTranscript transcript = DatabaseManager.getInstance().getDetailedTranscript(studentId);
            DatabaseManager.getInstance().logAudit(session.getUsername(),
                    "VIEW_TRANSCRIPT",
                    String.format("Tra cứu bảng điểm học phần của %s (%s) - CPA: %.2f (%s)",
                            transcript.getFullName(), transcript.getStudentId(),
                            transcript.getCumulativeGpa4(), transcript.getAcademicRank()),
                    clientIp);
            return UDPPacket.createTranscriptResult(true, "Lấy bảng điểm thành công", gson.toJson(transcript));
        } catch (Exception ex) {
            return UDPPacket.createError("Lỗi tải bảng điểm: " + ex.getMessage());
        }
    }

    public UDPPacket handleUpdateCourseGrade(UDPPacket packet, String clientIp, ServerContext ctx) {
        try {
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null || session.getRole() == UserAccount.Role.HOCSINH) {
                ctx.incrementSecurityThreatsBlocked();
                DatabaseManager.getInstance().logAudit(session != null ? session.getUsername() : "anonymous", "RBAC_VIOLATION_COURSE_GRADE",
                        "Chặn chấm điểm học phần trái phép", clientIp);
                return UDPPacket.createError("BẢO VỆ PHÂN QUYỀN SERVER (ZERO-TRUST): Yêu cầu đăng nhập phiên Giảng viên/Admin hợp lệ để chấm điểm học phần!");
            }
            if (SessionManager.getInstance().isGradebookLocked() && session.getRole() != UserAccount.Role.ADMIN) {
                return UDPPacket.createError("[KHÓA SỔ ĐIỂM] Sổ điểm học kỳ đang khóa! Không thể sửa điểm học phần.");
            }
            String[] parts = packet.getPayload().split("\\|");
            String stId = InputValidator.normalizeAndValidateStudentId(parts[0]);
            String cCode = InputValidator.normalizeAndValidateCourseCode(parts[1]);
            double procScore = InputValidator.validateScoreValue(Double.parseDouble(parts[2]), "Điểm Quá trình");
            double exScore = InputValidator.validateScoreValue(Double.parseDouble(parts[3]), "Điểm Thi kết thúc");

            StudentTranscript updatedT = DatabaseManager.getInstance().updateCourseGrade(stId, cCode, procScore, exScore);
            String operator = session.getUsername();
            String detail = String.format("Chấm điểm môn %s của %s: Quá trình=%.2f, Thi=%.2f -> GPA Tích lũy mới=%.2f (%s)",
                    cCode, stId, procScore, exScore, updatedT.getCumulativeGpa4(), updatedT.getAcademicRank());
            DatabaseManager.getInstance().logAudit(operator, "UPDATE_COURSE_GRADE", detail, clientIp);
            ctx.log("[" + operator + "] " + detail);
            ctx.broadcastPushEvent("COURSE_GRADE_UPDATED", detail, stId);
            ctx.notifyDataUpdated();
            return UDPPacket.createTranscriptResult(true, "Đã cập nhật điểm môn " + cCode, gson.toJson(updatedT));
        } catch (Exception ex) {
            return UDPPacket.createError("Lỗi cập nhật điểm môn học: " + ex.getMessage());
        }
    }

    public UDPPacket handleSubmitAppeal(UDPPacket packet, String clientIp, ServerContext ctx) {
        try {
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null) {
                return UDPPacket.createError("YÊU CẦU ĐĂNG NHẬP: Vui lòng đăng nhập tài khoản để gửi đơn phúc khảo!");
            }
            String[] parts = packet.getPayload().split("\\|", 3);
            String stId = InputValidator.normalizeAndValidateStudentId(parts[0]);
            String cCode = InputValidator.normalizeAndValidateCourseCode(parts.length > 1 ? parts[1] : "INT1339");
            String reason = InputValidator.validateAndSanitizeReasonOrNote(
                    parts.length > 2 ? parts[2] : "Xin phúc khảo điểm bài thi cuối kỳ",
                    "Lý do phúc khảo", 5, 300);

            if (session.getRole() == UserAccount.Role.HOCSINH
                    && session.getStudentId() != null && !session.getStudentId().isEmpty()
                    && !session.getStudentId().equalsIgnoreCase(stId)) {
                ctx.incrementSecurityThreatsBlocked();
                DatabaseManager.getInstance().logAudit(session.getUsername(), "IDOR_APPEAL_BLOCKED",
                        "Chặn SV " + session.getStudentId() + " gửi đơn phúc khảo mạo danh Mã SV " + stId, clientIp);
                return UDPPacket.createError("BẢO MẬT ĐỊNH DANH (ANTI-IDOR): Tài khoản của bạn liên kết với Mã SV " + session.getStudentId() + ", không được phép gửi đơn phúc khảo mạo danh Mã SV " + stId + "!");
            }
            DatabaseManager.getInstance().getStudentDecrypted(stId);

            String appealCooldown = SessionManager.getInstance().checkActionCooldown(stId, "GỬI ĐƠN PHÚC KHẢO", 5000L);
            if (appealCooldown != null) {
                ctx.incrementSecurityThreatsBlocked();
                DatabaseManager.getInstance().logAudit(stId, "SPAM_APPEAL_BLOCKED", appealCooldown, clientIp);
                return UDPPacket.createError(appealCooldown);
            }

            GradeAppeal appeal = DatabaseManager.getInstance().createGradeAppeal(stId, cCode, reason);
            String appealMsg = String.format("Đơn phúc khảo #%d từ SV %s (Môn %s): \"%s\"", appeal.getAppealId(), stId, cCode, reason);
            DatabaseManager.getInstance().logAudit(session.getUsername(), "GRADE_APPEAL", appealMsg, clientIp);
            ctx.log("[PHÚC KHẢO ĐIỂM] " + appealMsg);
            ctx.broadcastPushEvent("GRADE_APPEAL", appealMsg, stId + "|" + cCode);
            ctx.notifyDataUpdated();
            return new UDPPacket(PacketType.SUBMIT_GRADE_APPEAL, true,
                    "Đã gửi đơn phúc khảo #" + appeal.getAppealId() + " (Môn " + cCode + ") tới Hội đồng & Giảng viên bộ môn!", appealMsg);
        } catch (Exception ex) {
            return UDPPacket.createError("Lỗi gửi đơn phúc khảo: " + ex.getMessage());
        }
    }

    public UDPPacket handleGetAppeals(UDPPacket packet) {
        SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
        if (session == null) {
            return UDPPacket.createError("YÊU CẦU ĐĂNG NHẬP: Vui lòng đăng nhập để xem danh sách đơn phúc khảo!");
        }
        if (session.getRole() == UserAccount.Role.HOCSINH
                && session.getStudentId() != null && !session.getStudentId().isEmpty()) {
            List<GradeAppeal> ownAppeals = DatabaseManager.getInstance().getGradeAppealsByStudent(session.getStudentId());
            return UDPPacket.createGradeAppealsResult(gson.toJson(ownAppeals));
        }
        return UDPPacket.createGradeAppealsResult(gson.toJson(DatabaseManager.getInstance().getAllGradeAppeals()));
    }

    public UDPPacket handleResolveAppeal(UDPPacket packet, String clientIp, ServerContext ctx) {
        try {
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null || session.getRole() == UserAccount.Role.HOCSINH) {
                ctx.incrementSecurityThreatsBlocked();
                DatabaseManager.getInstance().logAudit(session != null ? session.getUsername() : "anonymous", "RBAC_VIOLATION_APPEAL",
                        "Chặn xét duyệt phúc khảo trái phép", clientIp);
                return UDPPacket.createError("BẢO VỆ PHÂN QUYỀN SERVER (ZERO-TRUST): Yêu cầu đăng nhập phiên Giảng viên/Admin hợp lệ để xét duyệt đơn phúc khảo!");
            }
            if (SessionManager.getInstance().isGradebookLocked() && session.getRole() != UserAccount.Role.ADMIN) {
                return UDPPacket.createError("[KHÓA SỔ ĐIỂM] Sổ điểm học kỳ đã khóa bởi Phòng Giáo Vụ!");
            }
            String[] parts = packet.getPayload().split("\\|", 5);
            int apId = Integer.parseInt(parts[0].trim());
            boolean approved = Boolean.parseBoolean(parts[1].trim());
            double newProc = Double.parseDouble(parts[2].trim());
            double newExam = Double.parseDouble(parts[3].trim());
            String rawNote = parts.length > 4 ? parts[4].trim() : "";
            String note = rawNote.isEmpty() ? "" : InputValidator.validateAndSanitizeReasonOrNote(rawNote, "Kết luận phúc khảo", 3, 300);

            String operator = session.getUsername();
            if (approved) {
                InputValidator.validateScoreValue(newProc, "Điểm Quá trình mới");
                InputValidator.validateScoreValue(newExam, "Điểm Thi mới");
                // Đọc đơn trước để lấy studentId & courseCode
                GradeAppeal target = DatabaseManager.getInstance().getAllGradeAppeals().stream()
                        .filter(a -> a.getAppealId() == apId).findFirst().orElse(null);
                if (target == null) {
                    return UDPPacket.createError("Không tìm thấy đơn phúc khảo #" + apId);
                }
                if (!"CHỜ DUYỆT".equalsIgnoreCase(target.getStatus())) {
                    return UDPPacket.createError("Đơn phúc khảo #" + apId + " đã được xử lý trước đó!");
                }
                StudentTranscript updatedT = DatabaseManager.getInstance().updateCourseGrade(
                        target.getStudentId(), target.getCourseCode(), newProc, newExam);
                String fullNote = String.format("Đạt QT=%.2f, Thi=%.2f (GPA mới: %.2f) - %s",
                        newProc, newExam, updatedT.getCumulativeGpa4(), note);
                DatabaseManager.getInstance().resolveGradeAppeal(apId, true, newProc, newExam, fullNote);
                String msg = String.format("Đơn phúc khảo #%d (%s - Môn %s) ĐÃ ĐƯỢC DUYỆT: Điểm QT=%.2f, Thi=%.2f!",
                        apId, target.getStudentId(), target.getCourseCode(), newProc, newExam);
                DatabaseManager.getInstance().logAudit(operator, "APPROVE_APPEAL", msg, clientIp);
                ctx.log("[DUYỆT PHÚC KHẢO] " + msg);
                ctx.broadcastPushEvent("APPEAL_RESOLVED", msg, target.getStudentId());
            } else {
                String finalNote = note.isEmpty() ? "Đã chấm thẩm định lại, giữ nguyên điểm gốc" : note;
                GradeAppeal resolved = DatabaseManager.getInstance().resolveGradeAppeal(apId, false, 0, 0, finalNote);
                String msg = String.format("Đơn phúc khảo #%d (%s - Môn %s) TỪ CHỐI: %s",
                        apId, resolved.getStudentId(), resolved.getCourseCode(), finalNote);
                DatabaseManager.getInstance().logAudit(operator, "REJECT_APPEAL", msg, clientIp);
                ctx.log("[TỪ CHỐI PHÚC KHẢO] " + msg);
                ctx.broadcastPushEvent("APPEAL_REJECTED", msg, resolved.getStudentId());
            }
            ctx.notifyDataUpdated();
            return UDPPacket.createGradeAppealsResult(gson.toJson(DatabaseManager.getInstance().getAllGradeAppeals()));
        } catch (Exception ex) {
            return UDPPacket.createError("Lỗi xét duyệt phúc khảo: " + ex.getMessage());
        }
    }

    public UDPPacket handleRegisterCredits(UDPPacket packet, String clientIp, ServerContext ctx) {
        try {
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null) {
                return UDPPacket.createError("YÊU CẦU ĐĂNG NHẬP: Vui lòng đăng nhập tài khoản để đăng ký tín chỉ học kỳ mới!");
            }
            String[] parts = packet.getPayload().split("\\|", 3);
            String stId = InputValidator.normalizeAndValidateStudentId(parts[0]);
            int reqCredits = Integer.parseInt(parts[1].trim());
            String coursesCsv = parts.length > 2 ? parts[2].trim() : "";

            if (session.getRole() == UserAccount.Role.HOCSINH
                    && session.getStudentId() != null && !session.getStudentId().isEmpty()
                    && !session.getStudentId().equalsIgnoreCase(stId)) {
                ctx.incrementSecurityThreatsBlocked();
                DatabaseManager.getInstance().logAudit(session.getUsername(), "IDOR_CREDITS_BLOCKED",
                        "Chặn SV " + session.getStudentId() + " đăng ký tín chỉ mạo danh Mã SV " + stId, clientIp);
                return UDPPacket.createError("BẢO MẬT ĐỊNH DANH (ANTI-IDOR): Tài khoản của bạn liên kết với Mã SV " + session.getStudentId() + ", không được phép đăng ký tín chỉ thay cho Mã SV " + stId + "!");
            }

            StudentResult student = DatabaseManager.getInstance().getStudentDecrypted(stId);
            StudentTranscript transcript = DatabaseManager.getInstance().getDetailedTranscript(stId);
            double cumulativeGpa4 = transcript.getCumulativeGpa4();
            boolean isWarning = cumulativeGpa4 < 2.0 || student.getGpa4() < 2.0;
            int maxCredits = isWarning ? 14 : 22;

            if (reqCredits < 10) {
                return UDPPacket.createError(
                        "QUY CHẾ ĐÀO TẠO TÍN CHỈ: Số tín chỉ đăng ký tối thiểu trong 1 học kỳ chính là 10 tín chỉ (Bạn đang chọn " + reqCredits + " TC).");
            }
            if (reqCredits > maxCredits) {
                String err = String.format(
                        "QUY CHẾ ĐÀO TẠO TÍN CHỈ: Sinh viên %s (%s) hiện có CPA Tích lũy = %.2f (%s), định mức tối đa là %d tín chỉ/học kỳ (Bạn đang chọn %d TC).",
                        student.getFullName(), stId, cumulativeGpa4, student.getAcademicStatus(), maxCredits, reqCredits);
                return UDPPacket.createError(err);
            }

            String creditCooldown = SessionManager.getInstance().checkActionCooldown(stId, "ĐĂNG KÝ TÍN CHỈ", 4000L);
            if (creditCooldown != null) {
                ctx.incrementSecurityThreatsBlocked();
                DatabaseManager.getInstance().logAudit(stId, "SPAM_CREDITS_BLOCKED", creditCooldown, clientIp);
                return UDPPacket.createError(creditCooldown);
            }
            long tuitionVnd = reqCredits * 650_000L;
            String msg = String.format("Đăng ký học phần HK2 thành công cho %s (%s): %d/%d TC [%s] - Học phí dự kiến: %,d VNĐ",
                    student.getFullName(), stId, reqCredits, maxCredits, coursesCsv, tuitionVnd);
            DatabaseManager.getInstance().logAudit(session.getUsername(), "REGISTER_CREDITS", msg, clientIp);
            ctx.log("[ĐĂNG KÝ TÍN CHỈ] " + msg);
            ctx.broadcastPushEvent("CREDIT_REGISTERED", msg, stId);
            ctx.notifyDataUpdated();
            return new UDPPacket(PacketType.REGISTER_CREDITS, true, msg, String.valueOf(reqCredits));
        } catch (Exception ex) {
            return UDPPacket.createError("Lỗi đăng ký tín chỉ: " + ex.getMessage());
        }
    }

    public UDPPacket handleRotateKey(UDPPacket packet, String clientIp, ServerContext ctx) {
        try {
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null || session.getRole() != UserAccount.Role.ADMIN) {
                ctx.incrementSecurityThreatsBlocked();
                DatabaseManager.getInstance().logAudit(session != null ? session.getUsername() : "anonymous", "RBAC_VIOLATION_KEY",
                        "Chặn xoay khóa mật mã CSDL trái phép (Yêu cầu quyền ADMIN)", clientIp);
                return UDPPacket.createError("BẢO VỆ PHÂN QUYỀN SERVER (ZERO-TRUST): Chỉ Quản trị viên (ADMIN) đã xác thực mới có quyền Xoay khóa & Tái mã hóa CSDL!");
            }
            String[] parts = packet.getPayload().split("\\|", 2);
            SecurityManager.EncryptionAlgo newAlgo = SecurityManager.EncryptionAlgo.valueOf(parts[0].trim());
            String newKey = parts.length > 1 ? parts[1].trim() : DatabaseManager.getInstance().getDesKey();

            int count = DatabaseManager.getInstance().rotateEncryptionForAllRecords(newKey, newAlgo);
            String msg = String.format("Đã xoay khóa & tái mã hóa thành công %d hồ sơ sinh viên sang chuẩn %s!",
                    count, newAlgo.getDisplayName());
            DatabaseManager.getInstance().logAudit(session.getUsername(), "KEY_ROTATION", msg, clientIp);
            ctx.log("[XOAY KHÓA MẬT MÃ CSDL] " + msg);
            ctx.notifyDataUpdated();
            ctx.broadcastPushEvent("KEY_ROTATION", msg, newAlgo.name());
            return new UDPPacket(PacketType.ROTATE_CRYPTO_KEY, true, msg, String.valueOf(count));
        } catch (Exception ex) {
            return UDPPacket.createError("Lỗi xoay khóa mã hóa CSDL: " + ex.getMessage());
        }
    }

    public UDPPacket handleDownloadMaterial(UDPPacket packet, String clientIp, ServerContext ctx) {
        try {
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null) {
                return UDPPacket.createError("YÊU CẦU ĐĂNG NHẬP: Vui lòng đăng nhập tài khoản để tải đề cương học phần!");
            }
            String[] parts = packet.getPayload().split("\\|");
            String cCode = parts[0].trim().toUpperCase();
            int reqChunk = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 0;

            String fullMaterial = DatabaseManager.getInstance().getCourseMaterial(cCode);
            if (fullMaterial == null || fullMaterial.isEmpty()) {
                return UDPPacket.createError("Không tìm thấy đề cương học phần " + cCode);
            }
            String sha256 = computeSha256Hex(fullMaterial);

            int chunkSize = 240;
            int totalChunks = Math.max(1, (int) Math.ceil((double) fullMaterial.length() / chunkSize));
            if (reqChunk < 0) reqChunk = 0;
            if (reqChunk >= totalChunks) reqChunk = totalChunks - 1;

            int startIdx = reqChunk * chunkSize;
            int endIdx = Math.min(fullMaterial.length(), startIdx + chunkSize);
            String slice = fullMaterial.substring(startIdx, endIdx);

            ctx.log(String.format("[RUDP FILE STREAM] Truyền mảnh %d/%d đề cương %s (%d bytes | SHA-256: %s...)",
                    reqChunk + 1, totalChunks, cCode, slice.length(), sha256.substring(0, 12)));
            if (reqChunk == totalChunks - 1) {
                DatabaseManager.getInstance().logAudit(session.getUsername(), "DOWNLOAD_SYLLABUS",
                        String.format("Tải hoàn tất đề cương học phần %s (%d mảnh RUDP | SHA-256: %s...)",
                                cCode, totalChunks, sha256.substring(0, 12)), clientIp);
            }
            return UDPPacket.createCourseMaterialChunk(cCode, reqChunk, totalChunks, sha256, slice);
        } catch (Exception ex) {
            return UDPPacket.createError("Lỗi tải tài liệu học phần: " + ex.getMessage());
        }
    }

    public UDPPacket handleUploadMaterial(UDPPacket packet, String clientIp, ServerContext ctx) {
        try {
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null || session.getRole() == UserAccount.Role.HOCSINH) {
                ctx.incrementSecurityThreatsBlocked();
                DatabaseManager.getInstance().logAudit(session != null ? session.getUsername() : "anonymous", "RBAC_VIOLATION_UPLOAD",
                        "Chặn phát hành đề cương học phần trái phép", clientIp);
                return UDPPacket.createError("BẢO VỆ PHÂN QUYỀN SERVER (ZERO-TRUST): Yêu cầu đăng nhập phiên Giảng viên/Admin hợp lệ để phát hành đề cương học phần!");
            }
            String[] parts = packet.getPayload().split("\\|", 2);
            String cCode = InputValidator.normalizeAndValidateCourseCode(parts[0]);
            String content = parts.length > 1 ? parts[1].trim() : "";
            if (content.length() < 10) {
                throw new IllegalArgumentException("Nội dung đề cương học phần phải có tối thiểu 10 ký tự!");
            }
            DatabaseManager.getInstance().saveCourseMaterial(cCode, content, session.getUsername());
            String sha256 = computeSha256Hex(content);
            String msg = String.format("Giảng viên %s vừa cập nhật Đề cương học phần %s (SHA-256: %s...)",
                    session.getUsername(), cCode, sha256.substring(0, 12));
            DatabaseManager.getInstance().logAudit(session.getUsername(), "UPLOAD_MATERIAL", msg, clientIp);
            ctx.log("[CẬP NHẬT ĐỀ CƯƠNG] " + msg);
            ctx.broadcastPushEvent("MATERIAL_UPDATED", msg, cCode);
            return new UDPPacket(PacketType.UPLOAD_COURSE_MATERIAL, true, msg, sha256);
        } catch (Exception ex) {
            return UDPPacket.createError("Lỗi tải lên đề cương: " + ex.getMessage());
        }
    }
}
