package com.qlsv.server.handler;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.qlsv.database.DatabaseManager;
import com.qlsv.model.PageRequest;
import com.qlsv.model.PageResult;
import com.qlsv.model.StudentData;
import com.qlsv.model.StudentResult;
import com.qlsv.model.UserAccount;
import com.qlsv.network.PacketType;
import com.qlsv.network.UDPPacket;
import com.qlsv.security.SecurityManager;
import com.qlsv.server.SessionManager;
import com.qlsv.util.InputValidator;

import java.lang.reflect.Type;
import java.util.Collections;
import java.util.List;

/**
 * ============================================================================
 * FILE: StudentHandler.java
 * NGƯỜI PHỤ TRÁCH: Cao Thành Long (MSSV: N24DTCN050) - Thành viên (12%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Handler phía Server xử lý toàn bộ nghiệp vụ CRUD bảng SinhVien theo chuẩn Đề tài 12
 *      (Toán, Văn, Tiếng Anh -> ĐTB = (T+V+A)/3), tìm kiếm, phân trang và Import Excel hàng loạt.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - handleAddOrUpdate(): Kiểm tra Zero-Trust RBAC, kiểm tra Khóa sổ điểm, kiểm tra Cổng khóa
 *      DES (`ensureDesKeyUnlocked()`), lưu mã hóa xuống SQL, đọc giải mã tính ĐTB và đẩy Push.
 *    - handleDelete(): Xóa hồ sơ sinh viên (kèm bảng BangDiem liên quan) và ghi Audit Log.
 *    - handleSearch() / handleGetPage() / handleGetAll(): Tra cứu có bảo vệ quyền riêng tư
 *      Anti-IDOR (nếu là HOCSINH chỉ trả về duy nhất hồ sơ của chính mình).
 *    - handleImportExcel(): Nhập batch sinh viên trong 1 Transaction ACID và phát PUSH_EVENT.
 * ============================================================================
 */
public class StudentHandler {

    private static final Gson gson = new Gson();

    public UDPPacket handleAddOrUpdate(UDPPacket packet, String clientIp, ServerContext ctx) {
        try {
            if (!DatabaseManager.getInstance().isConnected()) {
                return UDPPacket.createError("Server chưa được kết nối CSDL!");
            }
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null || session.getRole() == UserAccount.Role.HOCSINH) {
                ctx.incrementSecurityThreatsBlocked();
                DatabaseManager.getInstance().logAudit(session != null ? session.getUsername() : "anonymous", "RBAC_VIOLATION_GRADE",
                        "Chặn gói tin thêm/sửa sinh viên trái phép (Thiếu Token hoặc quyền Học sinh)", clientIp);
                return UDPPacket.createError("BẢO VỆ PHÂN QUYỀN SERVER (ZERO-TRUST): Yêu cầu đăng nhập phiên Giảng viên/Admin hợp lệ để thêm hoặc cập nhật sinh viên!");
            }
            if (SessionManager.getInstance().isGradebookLocked() && session.getRole() != UserAccount.Role.ADMIN) {
                return UDPPacket.createError("[KHÓA SỔ ĐIỂM] Sổ điểm học kỳ đã khóa bởi Phòng Giáo Vụ! Giảng viên không thể sửa điểm khi sổ đã khóa.");
            }

            DatabaseManager.getInstance().ensureDesKeyUnlocked();

            StudentData student = gson.fromJson(packet.getPayload(), StudentData.class);
            InputValidator.validateAndNormalizeStudentData(student);
            String operator = session.getUsername();

            StudentResult oldRecord = null;
            try {
                oldRecord = DatabaseManager.getInstance().getStudentDecrypted(student.getStudentId());
            } catch (Exception ignored) {}

            // Lưu mã hóa vào SQL, sau đó đọc lại từ SQL, giải mã bằng khóa DES và tính ĐTB trả về Client
            StudentResult result = DatabaseManager.getInstance().saveStudentEncryptedAndCalculateResult(student);

            try {
                String k = DatabaseManager.getInstance().getDesKey();
                String encName = SecurityManager.encrypt(result.getFullName(), k);
                String encMath = SecurityManager.encrypt(String.valueOf(result.getScoreMath()), k);
                String encLit = SecurityManager.encrypt(String.valueOf(result.getScoreLiterature()), k);
                String encEng = SecurityManager.encrypt(String.valueOf(result.getScoreEnglish()), k);
                ctx.log(String.format("[CIPHERTEXT BASE64 LƯU DB] ma_sv=%s | ho_ten=%s | toan=%s | van=%s | anh=%s",
                        result.getStudentId(), encName, encMath, encLit, encEng));
            } catch (Exception ignored) {}

            String auditDetail;
            if (oldRecord != null) {
                auditDetail = String.format("Sửa điểm %s (%s): ĐTB %.2f -> %.2f [Toán: %.1f->%.1f, Văn: %.1f->%.1f, Anh: %.1f->%.1f]",
                        result.getStudentId(), result.getFullName(),
                        oldRecord.getAverageScore(), result.getAverageScore(),
                        oldRecord.getScoreMath(), result.getScoreMath(),
                        oldRecord.getScoreLiterature(), result.getScoreLiterature(),
                        oldRecord.getScoreEnglish(), result.getScoreEnglish());
            } else {
                auditDetail = String.format("Thêm mới %s (%s): ĐTB %.2f [Toán: %.1f, Văn: %.1f, Anh: %.1f]",
                        result.getStudentId(), result.getFullName(),
                        result.getAverageScore(),
                        result.getScoreMath(), result.getScoreLiterature(), result.getScoreEnglish());
            }

            DatabaseManager.getInstance().logAudit(operator, oldRecord != null ? "UPDATE_GRADE" : "INSERT_GRADE", auditDetail, clientIp);
            ctx.log(String.format("[%s] %s", operator, auditDetail));

            ctx.broadcastPushEvent("GRADE_UPDATED",
                    String.format("Điểm của %s (%s) vừa được cập nhật: ĐTB %.2f (%s)",
                            result.getFullName(), result.getStudentId(),
                            result.getAverageScore(), result.getAcademicRank()),
                    gson.toJson(result));
            ctx.notifyDataUpdated();
            return UDPPacket.createStudentResult(true, "Xử lý thành công", gson.toJson(result));
        } catch (Exception ex) {
            ctx.log("Lỗi xử lý sinh viên: " + ex.getMessage());
            return UDPPacket.createError("Lỗi Server: " + ex.getMessage());
        }
    }

    public UDPPacket handleDelete(UDPPacket packet, String clientIp, ServerContext ctx) {
        try {
            if (!DatabaseManager.getInstance().isConnected()) {
                return UDPPacket.createError("Server chưa được kết nối CSDL!");
            }
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null || session.getRole() == UserAccount.Role.HOCSINH) {
                ctx.incrementSecurityThreatsBlocked();
                DatabaseManager.getInstance().logAudit(session != null ? session.getUsername() : "anonymous", "RBAC_VIOLATION_DELETE",
                        "Chặn gói tin xóa sinh viên trái phép", clientIp);
                return UDPPacket.createError("BẢO VỆ PHÂN QUYỀN SERVER (ZERO-TRUST): Yêu cầu đăng nhập phiên Giảng viên/Admin hợp lệ để xóa dữ liệu sinh viên!");
            }
            if (SessionManager.getInstance().isGradebookLocked() && session.getRole() != UserAccount.Role.ADMIN) {
                return UDPPacket.createError("[KHÓA SỔ ĐIỂM] Sổ điểm học kỳ đã khóa! Không thể xóa hồ sơ sinh viên.");
            }
            String studentId = InputValidator.normalizeAndValidateStudentId(packet.getPayload());
            boolean deleted = DatabaseManager.getInstance().deleteStudent(studentId);
            if (deleted) {
                DatabaseManager.getInstance().logAudit(session.getUsername(), "DELETE_STUDENT", "Xóa hồ sơ sinh viên " + studentId, clientIp);
                ctx.log("Đã xóa sinh viên có mã: " + studentId);
                ctx.broadcastPushEvent("STUDENT_DELETED", "Đã xóa hồ sơ sinh viên " + studentId, studentId);
                ctx.notifyDataUpdated();
                return new UDPPacket(PacketType.DELETE_STUDENT, true, "Đã xóa sinh viên " + studentId, studentId);
            }
            return UDPPacket.createError("Không tìm thấy sinh viên có mã: " + studentId);
        } catch (Exception ex) {
            ctx.log("Lỗi xóa sinh viên: " + ex.getMessage());
            return UDPPacket.createError("Lỗi xóa: " + ex.getMessage());
        }
    }

    public UDPPacket handleSearch(UDPPacket packet, String clientIp) {
        try {
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null) {
                return UDPPacket.createError("YÊU CẦU ĐĂNG NHẬP: Vui lòng đăng nhập tài khoản để tra cứu dữ liệu!");
            }
            if (session.getRole() == UserAccount.Role.HOCSINH
                    && session.getStudentId() != null && !session.getStudentId().isEmpty()) {
                StudentResult selfRecord = DatabaseManager.getInstance().getStudentDecrypted(session.getStudentId());
                return UDPPacket.createStudentsListResponse(true, "Tra cứu hồ sơ cá nhân thành công",
                        gson.toJson(Collections.singletonList(selfRecord)));
            }
            String query = packet.getPayload();
            List<StudentResult> list = DatabaseManager.getInstance().searchStudents(query);
            if (query != null && !query.trim().isEmpty()) {
                DatabaseManager.getInstance().logAudit(session.getUsername(), "SEARCH_STUDENTS",
                        "Tra cứu danh sách sinh viên với từ khóa: '" + query.trim() + "' (Kết quả: " + list.size() + " SV)", clientIp);
            }
            return UDPPacket.createStudentsListResponse(true, "Tìm kiếm thành công", gson.toJson(list));
        } catch (Exception ex) {
            return UDPPacket.createError("Lỗi tìm kiếm: " + ex.getMessage());
        }
    }

    public UDPPacket handleGetPage(UDPPacket packet, String clientIp) {
        try {
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null) {
                return UDPPacket.createError("YÊU CẦU ĐĂNG NHẬP: Vui lòng đăng nhập tài khoản để xem danh sách!");
            }
            if (session.getRole() == UserAccount.Role.HOCSINH
                    && session.getStudentId() != null && !session.getStudentId().isEmpty()) {
                StudentResult selfRecord = DatabaseManager.getInstance().getStudentDecrypted(session.getStudentId());
                PageResult<StudentResult> selfPage = new PageResult<>(
                        Collections.singletonList(selfRecord), 1, 20, 1);
                return UDPPacket.createPageResult(true, "Chế độ quyền riêng tư Sinh viên (Chỉ hiển thị hồ sơ cá nhân)",
                        gson.toJson(selfPage));
            }
            PageRequest pageReq = gson.fromJson(packet.getPayload(), PageRequest.class);
            if (pageReq == null) {
                pageReq = new PageRequest(1, 20);
            }
            PageResult<StudentResult> pageResult;
            if (pageReq.getQuery() != null && !pageReq.getQuery().trim().isEmpty()) {
                pageResult = DatabaseManager.getInstance().searchStudentsPaged(pageReq.getQuery(), pageReq.getPage(), pageReq.getPageSize());
                DatabaseManager.getInstance().logAudit(session.getUsername(), "SEARCH_STUDENTS",
                        "Tìm kiếm phân trang từ khóa: '" + pageReq.getQuery().trim() + "' (Trang " + pageReq.getPage() + ")", clientIp);
            } else {
                pageResult = DatabaseManager.getInstance().getStudentsPaged(pageReq.getPage(), pageReq.getPageSize());
            }
            return UDPPacket.createPageResult(true, "Tải phân trang thành công", gson.toJson(pageResult));
        } catch (Exception ex) {
            return UDPPacket.createError("Lỗi phân trang: " + ex.getMessage());
        }
    }

    public UDPPacket handleGetAll(UDPPacket packet) {
        try {
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null) {
                return UDPPacket.createError("YÊU CẦU ĐĂNG NHẬP: Vui lòng đăng nhập tài khoản để truy xuất danh sách sinh viên!");
            }
            if (session.getRole() == UserAccount.Role.HOCSINH
                    && session.getStudentId() != null && !session.getStudentId().isEmpty()) {
                StudentResult selfRecord = DatabaseManager.getInstance().getStudentDecrypted(session.getStudentId());
                return UDPPacket.createStudentsListResponse(true, "Chế độ quyền riêng tư Sinh viên",
                        gson.toJson(Collections.singletonList(selfRecord)));
            }
            List<StudentResult> list = DatabaseManager.getInstance().getAllStudentsDecrypted();
            return UDPPacket.createStudentsListResponse(true, "Tải danh sách thành công", gson.toJson(list));
        } catch (Exception ex) {
            return UDPPacket.createError("Lỗi lấy danh sách: " + ex.getMessage());
        }
    }

    public UDPPacket handleImportExcel(UDPPacket packet, String clientIp, ServerContext ctx) {
        try {
            SessionManager.UserSession session = SessionManager.getInstance().getSession(packet.getToken());
            if (session == null || session.getRole() == UserAccount.Role.HOCSINH) {
                ctx.incrementSecurityThreatsBlocked();
                DatabaseManager.getInstance().logAudit(session != null ? session.getUsername() : "anonymous", "RBAC_VIOLATION_IMPORT",
                        "Chặn import bảng điểm Excel trái phép", clientIp);
                return UDPPacket.createError("BẢO VỆ PHÂN QUYỀN SERVER (ZERO-TRUST): Yêu cầu đăng nhập phiên Giảng viên/Admin hợp lệ để nhập dữ liệu Excel!");
            }
            if (SessionManager.getInstance().isGradebookLocked() && session.getRole() != UserAccount.Role.ADMIN) {
                return UDPPacket.createError("[KHÓA SỔ ĐIỂM] Sổ điểm học kỳ đã khóa! Không thể import bảng điểm mới.");
            }
            Type listType = new TypeToken<List<StudentData>>() {}.getType();
            List<StudentData> list = gson.fromJson(packet.getPayload(), listType);
            int count = DatabaseManager.getInstance().saveStudentBatch(list);

            String operator = session.getUsername();
            DatabaseManager.getInstance().logAudit(operator, "IMPORT_EXCEL", "Nhập hàng loạt " + count + " sinh viên từ Excel", clientIp);
            ctx.log(String.format("[%s] Đã nhập thành công %d sinh viên từ file Excel vào CSDL SQL!", operator, count));
            ctx.broadcastPushEvent("BATCH_IMPORT", "Giảng viên vừa cập nhật bảng điểm hàng loạt (" + count + " sinh viên)!", String.valueOf(count));
            ctx.notifyDataUpdated();
            return UDPPacket.createImportResult(true, "Nhập thành công", count);
        } catch (Exception ex) {
            ctx.log("Lỗi nhập dữ liệu Excel: " + ex.getMessage());
            return UDPPacket.createError("Lỗi nhập Excel: " + ex.getMessage());
        }
    }
}
