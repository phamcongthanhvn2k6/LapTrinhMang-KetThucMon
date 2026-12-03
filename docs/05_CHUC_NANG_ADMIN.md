# PHÂN HỆ TRUNG TÂM MÁY CHỦ RUDP, MÃ HÓA & PHÒNG THÍ NGHIỆM MẠNG
## HỌC VIỆN CÔNG NGHỆ BƯU CHÍNH VIỄN THÔNG (PTIT)

---

## 1. TRUNG TÂM QUẢN TRỊ MÁY CHỦ (`ServerGUI`)

Khi khởi chạy, Server mở cổng UDP `9876` và **không tự kết nối DB ngầm** (chờ Client gửi `CONNECT_DB` ở Bước 2, hoặc Admin tùy chọn bấm nút **`Nạp DB Nhanh`**). Giao diện gồm 4 Tab chuyên sâu (dùng `WrapLayout` tự co giãn chống cắt nút ở tỷ lệ Demo 42% màn hình):

### 1.1. Tab 1 — Mã Hóa CSDL (`ServerDataInspectionPanel`)
![Trung Tâm Máy Chủ Tab 1](../screenshots/09_server_crypto_dashboard.png)

- **Màn hình Khóa Bảo Mật (`LOCKED`):** Khi chưa mở khóa, toàn bộ bảng bị khóa và hiển thị trực tiếp card nhập Khóa giải mã ở trung tâm (có nút hiện/ẩn mật khẩu). Nhập đúng khóa DES 8 bytes (VD: `QLSV_KEY`) để mở cổng `ensureDesKeyUnlocked()` và đọc giải mã từ SQL.
- **Hiển thị Dữ liệu Đã Giải Mã (mặc định) & Đối chiếu Bản mã SQL:** Sau khi mở khóa thành công, bảng mặc định hiển thị đầy đủ dữ liệu đã giải mã dễ đọc (**`STT`, `Mã SV`, `Họ và Tên`, `Điểm Toán`, `Điểm Văn`, `Điểm Tiếng Anh`, `Điểm TB`, `Xếp Loại`**). Khi cần chứng minh mã hóa DES/AES trong SQL, bật checkbox **`Đối chiếu bản mã SQL (Base64)`** để chuyển tức thì sang bảng các cột ciphertext `HoTen/Toan/Van/Anh (SQL Enc)`.
- **Tiện ích quản trị:** **Xoay Khóa Trực Tuyến (`DES <-> AES-256-GCM`)**, **Sao lưu / Khôi phục Snapshot JSON kèm chữ ký `HMAC-SHA256`**, **Giám sát bảng `TaiKhoan` (`PBKDF2WithHmacSHA256 + 16B Salt`)**, và nút **`Nạp 10 SV Mẫu`** (sau khi đã kết nối DB và mở khóa).

### 1.2. Tab 2 — Thanh Tra Audit & Phòng Thí Nghiệm Mạng (`ChaosAndIdsPanel`)
![Server Chaos & IDS Tab 2](../screenshots/10_server_chaos_audit_ids.png)

- **Network Chaos Simulator:** Giả lập mất gói `0% – 60%` và độ trễ `0ms – 300ms` để kiểm chứng cơ chế truyền lại `Stop-and-Wait ARQ` của RUDP.
- **Quản trị Đào tạo:** Nút **Khóa/Mở Khóa Sổ Điểm** (lưu bền vững vào `CauHinhHeThong`), **Phát Thông Báo Push** tới các Client đang mở, và **Đo Chịu Tải 50 Gói Đa Luồng**.
- **4 Nút Kiểm Thử Xâm Nhập IDS (bắn gói trực tiếp bằng `DatagramSocket`):**
  1. `MITM (HMAC Tamper)` — sửa payload làm sai chữ ký HMAC-SHA256.
  2. `Replay Attack` — gửi gói có timestamp cũ lệch > 5 phút.
  3. `Brute-Force (5 Lần)` — dò mật khẩu sai 5 lần kích hoạt khóa 60s.
  4. `Spam / DoS Flood (20 Lệnh)` — test tường lửa trượt chặn spam.
- **Bảng `LichSuAudit`:** Ghi nhận chi tiết từng thao tác sửa điểm: `Sửa điểm SV001 (...): ĐTB 8.00 -> 8.67 [Toán: 9.0->9.5, Văn: 8.0->8.5, Anh: 7.0->8.0]`, IP và thời gian.

### 1.3. Tab 3 & Tab 4 — Biểu Đồ Kép JFreeChart & Nhật Ký Hệ Thống
![Server JFreeChart Tab 3](../screenshots/11_server_jfreechart_stats.png)

- **Tab 3 (`StatsChartPanel`):** Hiển thị card Empty State rõ ràng khi DB chưa mở khóa; khi mở khóa hiển thị song song Biểu đồ Tròn tỷ lệ xếp loại và Biểu đồ Cột phổ điểm thang 10.
- **Tab 4 (Nhật ký hệ thống):** Console nền tối ghi nhận toàn bộ traffic RUDP thời gian thực và hỗ trợ xuất file `.log`.
