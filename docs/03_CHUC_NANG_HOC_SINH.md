# PHÂN HỆ CỔNG THÔNG TIN SINH VIÊN (STUDENT PORTAL)
## HỌC VIỆN CÔNG NGHỆ BƯU CHÍNH VIỄN THÔNG (PTIT)

---

## 1. LUỒNG TRUY CẬP & BẢO VỆ ANTI-IDOR

1. Sinh viên khởi chạy `ClientGUI` từ **Bước 1 (`ConnectServerPanel`)** ➔ **Bước 2 (`DbConfigPanel`)** ➔ **Bước 3**.
2. Tại `AuthDialog`, sinh viên đăng nhập tài khoản (VD: `student / ptit123` cho `SV001`, có nút chip điền nhanh) hoặc tự đăng ký tài khoản mới ở Tab 2 (bắt buộc nhập `MaSV` đã tồn tại trên bảng `SinhVien`).
3. Khi đăng nhập vai trò `HOCSINH`, Server & Client kích hoạt **`Anti-IDOR`**: khóa ô `Mã Sinh Viên` vào đúng mã của sinh viên đang đăng nhập và vô hiệu hóa Tab 2 (`Quản Lý Đào Tạo`), chặn mọi gói tin sửa/xóa điểm ở tầng Server.

![Cổng Thông Tin Sinh Viên](../screenshots/05_client_student_portal.png)

---

## 2. TÍNH NĂNG TRÊN `StudentPortalPanel`

1. **4 Thẻ KPI tách bạch Đề tài 12 và Tín chỉ:**
   - **Hồ sơ Sinh viên:** Mã SV, Họ tên đã giải mã DES từ SQL, Lớp niên chế.
   - **Điểm TB (Toán + Văn + Anh) / 3:** Điểm trung bình Đề tài 12 kèm 3 điểm thành phần tách bạch.
   - **CPA Tín chỉ (Hệ 4):** GPA tích lũy hệ 4 & số tín chỉ đạt/đăng ký từ `BangDiem`.
   - **Xếp loại / Học vụ:** Học lực (`Xuất sắc`, `Giỏi`, `Khá`, `Trung bình`, `Yếu`) và trạng thái Học bổng / Cảnh báo.
2. **Bảng Điểm Tín Chỉ Chi Tiết (`BangDiem`):** Hiển thị từng học phần với màu trạng thái (`Đạt` / `Học lại`, điểm chữ `A+..F`).
3. **Thanh Công Cụ Đáp Ứng (`WrapLayout`) & Hộp Thoại Phụ:**
   - **Đăng ký tín chỉ (`CreditRegistrationDialog`):** Kiểm tra hạn mức `10–22 TC` (tối đa `14 TC` nếu thuộc diện cảnh báo).
   - **Gửi đơn phúc khảo & Xem đơn phúc khảo (`AppealDAO`):** Chọn học phần bằng `JComboBox` và theo dõi phản hồi GV lưu bền vững trong SQL.
   - **Giả lập điểm `What-If` (`GpaSimulatorDialog`):** Hỗ trợ cả chế độ giả lập ĐTB 3 môn Toán–Văn–Anh và giả lập học phần Tín chỉ (`10/20/70`).
   - **Tải đề cương RUDP phân mảnh (`MATERIAL_CHUNK`):** Chọn mã học phần, hiển thị thanh tiến trình nhận mảnh kèm kiểm tra SHA-256.
   - **Xuất Phiếu Điểm Excel (`.xlsx`):** Xuất qua `ExcelExporter`.
4. **Đồng bộ thời gian thực qua Footer `UDP Server-Push`:** Tự động tải lại điểm ngay khi Giảng viên cập nhật điểm hoặc duyệt đơn phúc khảo.

![Phiếu Điểm & Giả Lập GPA](../screenshots/07_transcript_and_gpa_simulator.png)
