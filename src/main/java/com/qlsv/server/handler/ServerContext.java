package com.qlsv.server.handler;

/**
 * ============================================================================
 * FILE: ServerContext.java
 * NGƯỜI PHỤ TRÁCH: Phạm Công Thành (MSSV: N24DTCN079) - Nhóm Trưởng (30%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Interface cầu nối (Decoupling Interface) giúp các lớp Handler nghiệp vụ
 *      (AuthHandler, StudentHandler, AcademicHandler) gọi lại các dịch vụ lõi của
 *      UDPServer mà không phụ thuộc trực tiếp vào DatagramSocket.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - log(String): Ghi nhật ký lên màn hình Console của ServerGUI.
 *    - broadcastPushEvent(type, msg, json): Phát thông báo thời gian thực qua kênh UDP Push.
 *    - notifyDataUpdated(): Báo cho ServerGUI cập nhật lại bảng dữ liệu, biểu đồ và Audit Log.
 *    - incrementSecurityThreatsBlocked(): Tăng bộ đếm cảnh báo an ninh IDS trên Telemetry.
 * ============================================================================
 */
public interface ServerContext {
    void log(String message);
    void broadcastPushEvent(String eventType, String message, String jsonPayload);
    void notifyDataUpdated();
    void incrementSecurityThreatsBlocked();
}
