# PHÂN HỆ GIẢNG VIÊN & QUẢN LÝ ĐÀO TẠO (TEACHER WORKSPACE)
## HỌC VIỆN CÔNG NGHỆ BƯU CHÍNH VIỄN THÔNG (PTIT)

---

## 1. XÁC THỰC & PHÂN QUYỀN (`AuthDialog` + `SessionManager`)

- Sau khi hoàn tất Bước 1 (`PING`) & Bước 2 (`CONNECT_DB`), Giảng viên/Admin đăng nhập qua `AuthDialog` (tài khoản mẫu `giangvien / ptit123` hoặc `admin / admin123`; hỗ trợ chip điền nhanh và nút hiện mật khẩu).
- Sai mật khẩu 5 lần liên tiếp sẽ kích hoạt khóa tạm thời 60 giây (Anti-Brute-Force) và ghi log vào `LichSuAudit`.

![Xác Thực Tài Khoản PTIT](../screenshots/04_auth_dialog.png)

---

## 2. QUY TRÌNH NHẬP ĐIỂM ĐỀ TÀI 12 & QUẢN LÝ ĐÀO TẠO (`TeacherWorkspacePanel`)

![Phân Hệ Giảng Viên](../screenshots/06_client_teacher_workspace.png)

1. **Form Nhập Điểm Chuẩn Đề tài 12 (Có nút Thu gọn / Mở rộng):**
   - Nhập **Mã SV, Họ tên, Lớp, Điểm Toán, Điểm Văn, Điểm Tiếng Anh** (`0.0 – 10.0`, chuẩn hóa dấu phẩy `,` thành `.`).
   - Nhấn `Enter` ở ô Tiếng Anh hoặc bấm **`GỬI SERVER (MÃ HÓA DES & TÍNH ĐTB)`**: Server yêu cầu khóa DES đã được mở trên `ServerGUI`, mã hóa lưu xuống `SinhVien`, **đọc lại từ SQL, giải mã và tính `ĐTB = (Toán + Văn + Anh)/3.0`** rồi gửi kết quả về Client.
2. **Bảng Danh Sách 12 Cột & Phân Trang RUDP:**
   - Gồm `STT`, `Mã SV`, `Họ tên`, `Lớp`, `Toán`, `Văn`, `Tiếng Anh`, `Điểm TB`, `GPA 4`, `Điểm Chữ`, `Xếp Loại`, `Trạng Thái` với màu badge ngữ nghĩa.
   - Hỗ trợ tìm kiếm theo từ khóa, lọc theo xếp loại, phân trang `10 / 20 / 50 dòng/trang`, nút `Đầu / Trước / Sau / Cuối`, và **Double-Click vào dòng SV** để mở ngay `TranscriptDialog` chấm điểm tín chỉ (`BangDiem` `10% CC + 20% GK + 70% CK`).
3. **Import / Export Excel Round-Trip (`.xlsx`):**
   - Tải mẫu Excel (`Mau_Nhap_Diem_SV_PTIT.xlsx`), Nhập Excel hàng loạt và Xuất Excel toàn danh sách (khớp đồng bộ cấu trúc cột Toán–Văn–Anh giữa `ExcelExporter` & `ExcelImporter`).
4. **Phúc khảo 2 Chiều, Học Bổng KKHT & Đăng Đề Cương:**
   - **Xử lý Phúc khảo (`AppealsDialog`):** Xem danh sách đơn từ `PhucKhaoDiem`, duyệt nâng điểm hoặc từ chối (tự cập nhật SQL và đẩy `Server-Push`).
   - **Học bổng & Cảnh báo (`ScholarshipWarningDialog`):** Tách 2 tab Học bổng KKHT (`Xuất sắc` / `Giỏi`) và Cảnh báo học vụ (`ĐTB < 5.0`).
   - **Đăng đề cương (`MaterialDAO`):** Lưu nội dung đề cương học phần xuống SQL (`TaiLieuMonHoc`).

![Phúc Khảo & Đăng Ký Tín Chỉ](../screenshots/08_appeals_and_credit_registration.png)
