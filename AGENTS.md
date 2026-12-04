# AGENTS.md - Quy tắc Kiến trúc & Phạm vi Thực thi (`LapTrinhMang-KetThucMon`)

## 1. Mục tiêu & Phạm vi (Hướng B — Mở rộng trên nền chuẩn Đề tài 12)
Dự án phải đáp ứng **100% yêu cầu Đề tài 12** đồng thời duy trì gọn gàng, nhất quán các phân hệ mở rộng PTIT:
1. **Luồng lõi Đề tài 12 (bắt buộc đúng tuần tự):**
   - **Client Bước 1:** Nhập Địa chỉ IP/Host và **Cổng UDP** của Server; gửi `PING` (timeout `2200–3000ms`). Thất bại phải báo lỗi rõ và giữ nguyên màn hình để nhập lại; thành công (`PONG`) mới qua Bước 2.
   - **Client Bước 2:** Nhập thông số SQL (**Loại DB, Host, Port SQL, Tên Database, Username, Password**) gửi lên Server qua `CONNECT_DB`. Thành công (`DB_STATUS`) mới vào Workspace Bước 3.
   - **Client Bước 3 & 4:** Nhập từng dòng dữ liệu gồm **Họ tên sinh viên, Mã sinh viên, Điểm Toán, Điểm Văn, Điểm Tiếng Anh**; hiển thị kết quả Server trả về gồm **Họ tên, Mã SV, Điểm trung bình** `(Toán + Văn + Anh) / 3.0`.
   - **Server:** Không tự động kết nối DB ngầm khi khởi chạy (chỉ có nút nạp nhanh cấu hình mẫu tùy chọn cho Admin); nhận cấu hình SQL từ Client để kết nối; mã hóa dữ liệu bằng **DES (`DES/ECB/PKCS5Padding` + Base64)** lưu vào SQL; yêu cầu Quản trị viên nhập **khóa DES (8 bytes UTF-8)** trên giao diện Server để đọc, giải mã dữ liệu, tính điểm trung bình rồi gửi về Client.
2. **Phân hệ mở rộng (tách biệt, không đè lên luồng lõi Đề tài 12):**
   - Giao thức RUDP 2.0 (`Seq/ACK`, ARQ, GZIP > 512B, Chunking cho payload lớn, Full-Duplex Server-Push, `HMAC-SHA256`, Anti-Replay).
   - Bảng điểm tín chỉ đa môn (`BangDiem` + `MonHoc`, công thức `10% CC + 20% GK + 70% CK`, GPA hệ 4, Cấm thi/Điểm liệt, Học bổng KKHT/Cảnh báo), Phúc khảo 2 chiều, Đăng ký tín chỉ, GPA Simulator, Excel Import/Export, JFreeChart, Network Chaos Simulator & IDS Demo, Audit Trail, Live Key Rotation (`DES` <-> `AES-256-GCM`).

## 2. Kiến trúc phân tầng & Quy tắc phụ thuộc
- `com.qlsv.model` & `com.qlsv.network` & `com.qlsv.util`: DTO, Packet framing, InputValidator, Excel helpers. Không phụ thuộc Swing/JDBC.
- `com.qlsv.security`: `DESEncryption`, `AESEncryption`, `SecurityManager`, `PasswordHasher`. Không hardcode key nghiệp vụ hay logic UI.
- `com.qlsv.database` & `com.qlsv.database.dao`: `ConnectionPool` (HikariCP), `DatabaseManager` facade, và các DAO chuyên biệt (`StudentDAO`, `TranscriptDAO`, `SubjectDAO`, `AccountDAO`, `AuditDAO`, `AppealDAO`, `MaterialDAO`, `ConfigDAO`).
- `com.qlsv.server` & `com.qlsv.server.ui`: `UDPServer`, `SessionManager`, các handler nghiệp vụ và giao diện `ServerGUI` chia nhỏ theo tab. **Cấm `server` phụ thuộc `client`** (ngoại trừ các lớp kiểm thử/benchmark hoặc dùng client API độc lập khi cần test).
- `com.qlsv.client` & `com.qlsv.client.ui`: `UDPClient`, `ClientGUI` (`CardLayout` 3 bước) và các panel/dialog tách rời (< 450 dòng/file).

## 3. Quy tắc Luồng Swing EDT (Event Dispatch Thread)
- Mọi cập nhật UI (`JFrame`, `JPanel`, `JTable`, `JLabel`, `JTextArea`) phải chạy trên EDT (`SwingUtilities.invokeLater`).
- Tuyệt đối không chạy UDP I/O hoặc JDBC đồng bộ trên EDT:
  - Client dùng `SwingWorker` cho `PING`, `CONNECT_DB`, CRUD, phân trang, tải đề cương, phúc khảo.
  - Server nhận gói UDP trên luồng lắng nghe + `ExecutorService`, đẩy cập nhật UI qua `SwingUtilities.invokeLater`.
- Khi đóng `ServerGUI` (kể cả qua `dispose()` từ `AppLauncher`), phải giải phóng `UDPServer.stop()` và đóng `ConnectionPool`.

## 4. Bất biến Bảo mật & Toàn vẹn Dữ liệu
- **DES chuẩn & Khóa runtime:** `DESEncryption` dùng `DES/ECB/PKCS5Padding` với đúng 8 bytes UTF-8 nhập từ UI Server. Cấm tự ý biến đổi khóa (không hash/XOR khóa tùy biến, không pad/cắt chuỗi âm thầm). Bắt rõ `BadPaddingException` / `IllegalBlockSizeException` và lỗi Base64.
- **Cổng khóa DES (`ensureDesKeyUnlocked()`):** Mọi thao tác đọc/ghi/tính toán trên bảng `SinhVien` (bao gồm `saveStudentEncryptedAndCalculateResult` và `saveStudentBatch`) đều bị chặn nếu Server chưa xác thực/mở khóa thành công.
- **Không lưu/dùng `DiemTB` plaintext để trả về:** Server phải đọc bản mã từ SQL, giải mã bằng khóa hiện tại rồi mới tính ĐTB trả về Client.
- **Không rò rỉ bí mật:**
  - `AccountDAO` phải xóa trắng `passwordHash` và `salt` trước khi trả `UserAccount` qua UDP.
  - Không commit mật khẩu DB thật vào Git (`db.properties` phải nằm trong `.gitignore`; chỉ commit `db.properties.example`).
  - Không để backdoor đăng nhập (`SV*`/`ptit123` hoặc mã mời `ptit123`).
- **Tài liệu khớp code:** Ghi đúng thuật toán băm mật khẩu là `PBKDF2-HMAC-SHA256 + 16-byte Salt`.

## 5. Quy tắc Kiểm thử & Build
- Kiểm thử tự động dùng **JUnit 5** và chỉ được chạy trên **H2 embedded/in-memory** hoặc **InMemory/Mock Repository**. Tuyệt đối không kết nối hoặc ghi dữ liệu vào Supabase/Cloud DB trong test tự động.
- Mọi thay đổi phải biên dịch sạch bằng JDK 17+ (`pom.xml` / `build.gradle`) và vượt qua toàn bộ bộ test trước khi hoàn thành.
