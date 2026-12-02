package com.qlsv.model;

import java.io.Serializable;

/**
 * ============================================================================
 * FILE: GradeAppeal.java
 * NGƯỜI PHỤ TRÁCH: Nguyễn Duy Quang Nhật (MSSV: N24DTCN119) - Thành viên Nòng cốt (20%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Lớp Model (Data Transfer Object) biểu diễn Đơn Phúc Khảo Điểm Học Phần 2 Chiều
 *      giữa Sinh viên (gửi đơn khiếu nại qua SUBMIT_APPEAL) và Giảng viên / Hội đồng
 *      chấm thi (xét duyệt hoặc từ chối qua RESOLVE_APPEAL).
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM / THUỘC TÍNH:
 *    - appealId: Mã tự tăng định danh đơn phúc khảo trong bảng PhucKhaoDiem.
 *    - studentId, courseCode: Mã sinh viên và Mã học phần cần chấm phúc khảo.
 *    - reason: Lý do sinh viên xin phúc khảo (VD: "Em làm đủ 4 câu tự luận xin chấm lại").
 *    - status: Trạng thái vòng đời của đơn ("CHỜ DUYỆT", "ĐÃ DUYỆT NÂNG ĐIỂM", "TỪ CHỐI").
 *    - teacherNote: Nhận xét / kết luận chính thức của Hội đồng chấm phúc khảo.
 *    - timestamp: Thời điểm sinh viên gửi đơn lên hệ thống.
 *
 * 3. ĐIỂM CẦN LƯU Ý KHI BẢO VỆ / VẤN ĐÁP:
 *    - Khi Giảng viên bấm "DUYỆT & TỰ ĐỘNG NÂNG ĐIỂM", hệ thống không chỉ đổi trạng thái
 *      của đối tượng GradeAppeal sang "ĐÃ DUYỆT NÂNG ĐIỂM" mà còn tự động cập nhật
 *      điểm trong bảng BangDiemChiTiet, tính lại GPA 10 / GPA 4 và phát sóng UDP Push
 *      tức thời về màn hình Sinh viên.
 * ============================================================================
 */
public class GradeAppeal implements Serializable {
    private static final long serialVersionUID = 1L;

    private int appealId;
    private String studentId;
    private String courseCode;
    private String reason;
    private String status;      // "CHỜ DUYỆT", "ĐÃ DUYỆT NÂNG ĐIỂM", "TỪ CHỐI"
    private String teacherNote; // Phản hồi của Giảng viên / Hội đồng chấm phúc khảo
    private String timestamp;

    public GradeAppeal() {
    }

    public GradeAppeal(int appealId, String studentId, String courseCode, String reason,
                       String status, String teacherNote, String timestamp) {
        this.appealId = appealId;
        this.studentId = studentId;
        this.courseCode = courseCode;
        this.reason = reason;
        this.status = status;
        this.teacherNote = teacherNote;
        this.timestamp = timestamp;
    }

    public int getAppealId() {
        return appealId;
    }

    public void setAppealId(int appealId) {
        this.appealId = appealId;
    }

    public String getStudentId() {
        return studentId;
    }

    public void setStudentId(String studentId) {
        this.studentId = studentId;
    }

    public String getCourseCode() {
        return courseCode;
    }

    public void setCourseCode(String courseCode) {
        this.courseCode = courseCode;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getTeacherNote() {
        return teacherNote;
    }

    public void setTeacherNote(String teacherNote) {
        this.teacherNote = teacherNote;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(String timestamp) {
        this.timestamp = timestamp;
    }
}

