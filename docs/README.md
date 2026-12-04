# 📚 TÀI LIỆU DỰ ÁN QUẢN LÝ SINH VIÊN (UDP/RUDP & MÃ HÓA CSDL SQL)
## 🎓 HỌC VIỆN CÔNG NGHỆ BƯU CHÍNH VIỄN THÔNG (PTIT)
**Đề Tài 12 + Mở Rộng PTIT**: Hệ Thống Quản Lý Sinh Viên & Đào Tạo Tín Chỉ Qua Mạng RUDP 2.0, Mã Hóa DES/AES-256-GCM & Lưu Trữ SQL Đa Hệ Quản Trị

---

## 📌 MỤC LỤC TÀI LIỆU (`docs/`)

| Tệp tài liệu | Nội dung chính |
| :--- | :--- |
| 🏗️ [**01_CAU_TRUC_DU_AN.md**](./01_CAU_TRUC_DU_AN.md) | Kiến trúc phân tầng 4 lớp, gói `com.qlsv.ui` Design System, handler Server, DAO chuyên biệt & tập lệnh `PacketType`. |
| 🗄️ [**02_SO_DO_ERD.md**](./02_SO_DO_ERD.md) | Sơ đồ ERD 8 bảng SQL đồng nhất (`SinhVien`, `MonHoc`, `BangDiem`, `TaiKhoan`, `LichSuAudit`, `PhucKhaoDiem`, `TaiLieuMonHoc`, `CauHinhHeThong`). |
| 👨‍🎓 [**03_CHUC_NANG_HOC_SINH.md**](./03_CHUC_NANG_HOC_SINH.md) | Phân hệ Cổng Thông Tin Sinh Viên (`StudentPortalPanel`), bảo vệ Anti-IDOR, ĐTB 3 môn & Tín chỉ, Phúc khảo, Tải đề cương RUDP. |
| 👩‍🏫 [**04_CHUC_NANG_GIANG_VIEN_USER.md**](./04_CHUC_NANG_GIANG_VIEN_USER.md) | Phân hệ Giảng viên (`TeacherWorkspacePanel`), quy trình 3 bước Wizard, công thức Đề tài 12 vs Tín chỉ, Excel & Hội đồng Phúc khảo. |
| 🛡️ [**05_CHUC_NANG_ADMIN.md**](./05_CHUC_NANG_ADMIN.md) | Phân hệ Trung tâm Máy chủ (`ServerGUI`, `ServerDataInspectionPanel`, `ChaosAndIdsPanel`, `StatsChartPanel`), mở khóa DES/AES, IDS & Benchmark. |
| 📘 [**BAO_CAO_DO_AN_KET_THUC_MON.md**](./BAO_CAO_DO_AN_KET_THUC_MON.md) | Báo cáo đồ án 4 Chương (cập nhật theo luồng Đề tài 12 & bộ ảnh mới). |
| 🎯 [**CAM_NANG_BAO_VE_NHOM_2.md**](./CAM_NANG_BAO_VE_NHOM_2.md) | Kịch bản demo 3 cửa sổ & bộ câu hỏi vấn đáp nhóm 2. |

---

## 🔒 MA TRẬN PHÂN QUYỀN RBAC TRÊN SERVER & CLIENT

Mọi thao tác trên dữ liệu sau khi hoàn tất Bước 1 (`PING`) & Bước 2 (`CONNECT_DB`) đều yêu cầu đăng nhập phiên hợp lệ qua `AuthDialog` (`PBKDF2WithHmacSHA256 + 16-byte Salt`):

| Chức năng / Thao tác | `HOCSINH` (Sinh viên) | `GIANGVIEN` (Giảng viên) | `ADMIN` (Phòng Giáo Vụ) |
| :--- | :---: | :---: | :---: |
| **Bước 1 (`PING`) & Bước 2 (`CONNECT_DB`)** | ✅ Trước đăng nhập | ✅ Trước đăng nhập | ✅ Trước đăng nhập |
| **Tra cứu hồ sơ cá nhân & Tín chỉ** | ✅ Chỉ đúng `MaSV` mình (`Anti-IDOR`) | ✅ Toàn danh sách | ✅ Toàn danh sách |
| **Nhập/Sửa/Xóa điểm 3 môn Đề tài 12** | 🚫 Bị chặn trên Server | ✅ Khi sổ điểm chưa khóa | ✅ Toàn quyền |
| **Import/Export Excel & Chấm điểm Tín chỉ** | 🚫 Chỉ xuất phiếu cá nhân | ✅ Đầy đủ | ✅ Đầy đủ |
| **Gửi phúc khảo / Đăng ký tín chỉ / Tải đề cương** | ✅ Đúng `MaSV` mình | ✅ Duyệt phúc khảo & Đăng đề cương | ✅ Toàn quyền |
| **Khóa sổ điểm / Xoay khóa / Audit Log** | 🚫 Bị chặn | ⚠️ Xem Audit / Phát Push | ✅ Toàn quyền |
