# CONTEXT.md - Đặc tả Kiến trúc Hệ thống (`LapTrinhMang-KetThucMon`)

## 1. Tổng quan bài toán (Đề tài 12 + Mở rộng PTIT)
Ứng dụng desktop Quản lý Sinh viên Client–Server bằng **Java 17+** qua **UDP (`DatagramSocket` / `DatagramPacket`)**, payload JSON (`Gson`), bảo mật **DES** (`DES/ECB/PKCS5Padding` + Base64) kết hợp **AES-256-GCM** (khi xoay khóa), ký toàn vẹn **HMAC-SHA256**, lưu trữ SQL qua **HikariCP JDBC** (`SQL Server`, `MySQL`, `PostgreSQL`, `H2`, `SQLite`) và giao diện **Java Swing + FlatLaf**.

## 2. Hai luồng nghiệp vụ tách bạch

### 2.1. Luồng Lõi Đề tài 12 (Chuẩn 3 bước)
1. **Bước 1 (`PING` / `PONG`):**
   - Client nhập **Host** + **Port UDP** trên `ConnectServerPanel`.
   - Gửi `PING` tới Server; `PONG` trả kèm trạng thái DB hiện tại trên Server (`dbConnected`, `dbSummary`).
   - Thất bại/timeout: thông báo rõ và giữ nguyên ở Bước 1 để nhập lại.
2. **Bước 2 (`CONNECT_DB` / `DB_STATUS`):**
   - Client nhập **Loại DB, Host, Port SQL, Database Name, Username, Password** trên `DbConfigPanel`.
   - Server nhận `SqlConfig`, khởi tạo `ConnectionPool`, chạy `createTablesIfNotExists()` và phản hồi `DB_STATUS`. Thành công mới mở Workspace Bước 3.
3. **Bước 3 (`ADD_STUDENT` / `UPDATE_STUDENT` / `GET_ALL_STUDENTS` / `GET_STUDENTS_PAGE`):**
   - Nhập từng sinh viên gồm: **Mã SV, Họ tên, Điểm Toán, Điểm Văn, Điểm Tiếng Anh** (`[0.0, 10.0]`).
   - Server kiểm tra `DatabaseManager.isDesKeyUnlocked()`, mã hóa DES (`HoTen`, `DiemToan`, `DiemVan`, `DiemAnh`), lưu xuống bảng `SinhVien`.
   - Server **đọc lại từ SQL, giải mã bằng khóa DES trên Server, tính `DiemTB = round((Toán + Văn + Anh) / 3.0, 2)`**, rồi trả `StudentResult` (HoTen, MaSV, 3 điểm thành phần, DiemTB) về Client.

### 2.2. Luồng Mở rộng PTIT (Giữ nguyên & Bền vững SQL)
- **Xác thực & RBAC (`AccountDAO`, `SessionManager`):** Đăng nhập / Đăng ký / Đổi mật khẩu với `PBKDF2WithHmacSHA256` + 16-byte Random Salt; `UserAccount` trả qua UDP luôn xóa sạch `passwordHash` và `salt`.
- **Bảng điểm tín chỉ đa môn (`BangDiem` + `MonHoc`, `TranscriptDAO`):** Áp dụng công thức `10% CC + 20% GK + 70% CK`, điểm chữ `A+..F`, GPA hệ 4, Cấm thi (`CC < 5.0`), Điểm liệt (`CK < 4.0`), Học bổng KKHT, Cảnh báo học vụ. Hoàn toàn độc lập với điểm Toán–Văn–Anh của `SinhVien`.
- **Lưu trữ bền vững các nghiệp vụ mở rộng:**
  - `PhucKhaoDiem` (`AppealDAO`): Lưu đơn phúc khảo 2 chiều xuống SQL.
  - `TaiLieuMonHoc` (`MaterialDAO`): Lưu nội dung đề cương học phần xuống SQL, truyền phân mảnh RUDP + SHA-256.
  - `CauHinhHeThong` (`ConfigDAO`): Lưu trạng thái khóa sổ điểm (`gradebook_locked`) và metadata xoay khóa.
- **Giám sát Server (`ServerGUI`):** Kiểm chứng cipher Base64, nhập khóa DES 8-byte để mở khóa & giải mã, Live Key Rotation (`DES` <-> `AES-256-GCM`), Backup/Restore Snapshot HMAC, Audit Trail (`LichSuAudit`), Network Chaos Simulator, 4 kịch bản IDS, Biểu đồ kép `JFreeChart`, và nút *"Nạp cấu hình DB nhanh"* (tùy chọn thủ công).

## 3. Lược đồ CSDL thống nhất
Đồng nhất giữa `DatabaseManager.createTablesIfNotExists()`, `init.sql`, `database.sql`, `docker-compose.yml`, `db.properties.example`:
- `SinhVien`: `MaSV (PK)`, `HoTenEncrypted`, `DiemToanEncrypted`, `DiemVanEncrypted`, `DiemAnhEncrypted`, `DiemTB` (chỉ cache tham khảo hoặc tính lại hoàn toàn sau giải mã), `CreatedAt`.
- `MonHoc`: `MaMon (PK)`, `TenMon`, `SoTinChi`.
- `BangDiem`: `Id (PK)`, `MaSV`, `MaMon`, `HocKy`, `DiemQuaTrinhEncrypted`, `DiemThiEncrypted`, `DiemTongKet`, `DiemChu`, `DiemHe4`.
- `TaiKhoan`: `TenDangNhap (PK)`, `MatKhauHash`, `Salt`, `VaiTro`, `MaSV`, `HoTen`, `Email`.
- `LichSuAudit`: `Id (PK)`, `TenDangNhap`, `HanhDong`, `ChiTiet`, `DiaChiIP`, `ThoiGian`.
- `PhucKhaoDiem`: `AppealId (PK)`, `MaSV`, `MaMon`, `LyDo`, `TrangThai`, `GhiChuGV`, `ThoiGian`.
- `TaiLieuMonHoc`: `MaMon (PK)`, `NoiDung`, `UpdatedBy`, `UpdatedAt`.
- `CauHinhHeThong`: `ConfigKey (PK)`, `ConfigValue`.

## 4. Giao thức mạng RUDP 2.0
- Khung `UDPPacket`: `packetId`, `sequenceNum`, `ackNum`, `type`, `success`, `message`, `token`, `payload`, `totalChunks`, `chunkIndex`, `timestamp`, `hmacSignature`.
- Bảo vệ toàn vẹn: `HMAC-SHA256` trên 11 trường chuẩn hóa + Anti-Replay ($\pm 5$ phút).
- Nén GZIP tự động khi raw JSON > `512 bytes`.
- Hỗ trợ chunking đa mảnh cho payload lớn (`DOWNLOAD_COURSE_MATERIAL`, danh sách lớn, batch Excel) để không vượt giới hạn UDP `65,507` bytes.
