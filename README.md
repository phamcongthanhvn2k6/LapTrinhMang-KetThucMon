# 🎓 HỌC VIỆN CÔNG NGHỆ BƯU CHÍNH VIỄN THÔNG (PTIT)
## Đồ Án Kết Thúc Học Phần: Lập Trình Mạng — Hệ Thống Quản Lý Sinh Viên UDP/RUDP & Bảo Mật Mã Hóa CSDL SQL (Đề Tài 12 + Mở Rộng PTIT)

![PTIT System Overview](./screenshots/12_ptit_full_system_overview.png)

Hệ thống Client–Server Quản lý Sinh viên và Đào tạo Tín chỉ viết bằng **Java 17+ / Swing + FlatLaf 3.4.1**, truyền nhận qua giao thức **RUDP 2.0 (Reliable UDP trên `DatagramSocket`)**, mã hóa dữ liệu chuẩn **DES (`DES/ECB/PKCS5Padding` + Base64)** và hỗ trợ xoay vòng khóa **AES-256-GCM**, ký toàn vẹn gói tin **HMAC-SHA256**, lưu trữ đa hệ quản trị SQL qua **HikariCP JDBC** (`H2`, `MySQL`, `SQL Server`, `PostgreSQL`, `SQLite`), kiểm soát phân quyền **RBAC** (`PBKDF2WithHmacSHA256 + 16B Salt`) và báo cáo **Excel (`.xlsx` Apache POI)**.

---

## ✅ Tuân Thủ 100% Luồng Chuẩn Đề Tài 12 (Wizard 3 Bước)

1. **Bước 1 (`ConnectServerPanel` — `PING` / `PONG`):** Client khởi chạy luôn yêu cầu nhập **Địa chỉ / Hostname Server** và **Cổng UDP Server** (`9876`); gửi gói `PING` (timeout `2200ms`). Nếu sai IP/Port hoặc Server chưa chạy sẽ báo lỗi rõ và giữ nguyên màn hình Bước 1 để nhập lại; thành công (`PONG`) mới sang Bước 2.
2. **Bước 2 (`DbConfigPanel` — `CONNECT_DB` / `DB_STATUS`):** Server không tự kết nối CSDL ngầm khi bật app (chỉ có nút **`Nạp DB Nhanh`** tùy chọn cho Admin). Client nhập **Loại DB, Host, Port SQL, Tên Database, Username, Password** gửi lên Server thiết lập bể kết nối `HikariCP` và khởi tạo bảng; thành công mới mở Workspace Bước 3.
3. **Bước 3 & 4 (Mở khóa DES trên Server & Nhập/Tính ĐTB 3 Môn):**
   - Trên **ServerGUI**, Admin nhập trực tiếp **Khóa DES đúng 8 bytes UTF-8** (VD: `QLSV_KEY`) để mở khóa cổng bảo mật `ensureDesKeyUnlocked()`.
   - Trên **Client Workspace**, Giảng viên/Admin nhập **Mã SV, Họ tên, Điểm Toán, Điểm Văn, Điểm Tiếng Anh**. Server mã hóa DES lưu xuống SQL, **đọc lại bản mã từ SQL, giải mã bằng khóa DES trên Server, tính `Điểm TB = (Toán + Văn + Anh) / 3.0`** rồi gửi kết quả về Client.
4. **Phân hệ mở rộng PTIT (tách biệt với luồng lõi Đề tài 12):** Bảng điểm tín chỉ đa môn (`BangDiem` 10% CC + 20% GK + 70% CK, CPA hệ 4, Cấm thi/Điểm liệt, Học bổng KKHT/Cảnh báo), Phúc khảo 2 chiều lưu SQL, Đăng ký tín chỉ, Giả lập GPA, Tải đề cương RUDP phân mảnh (`CHUNK_FRAME` / `MATERIAL_CHUNK`), Network Chaos Simulator, 4 bài kiểm thử IDS, Live Key Rotation (`DES <-> AES-256-GCM`), Audit Trail và Biểu đồ kép `JFreeChart`.

---

## 👥 Bảng Phân Công Nhóm 2 (`D24TXCN01-N` / `D24TXCNPM01-N`)

| STT | Mã SV | Họ và Tên | Vai trò & Phân hệ đảm nhận | Tỷ trọng |
| :-: | :---: | :--- | :--- | :-: |
| **1** | **N24DTCN079** | **Phạm Công Thành** | Nhóm trưởng — RUDP 2.0 (`UDPPacket`, `UDPServer`, `UDPClient`, `AppLauncher`), bảo mật `DES`/`AES-256-GCM`/`HMAC`, Key Rotation, Snapshot HMAC, Stress Benchmark | **30%** |
| **2** | **N24DTCN119** | **Nguyễn Duy Quang Nhật** | Cổng Sinh viên Anti-IDOR (`StudentPortalPanel`), Phúc khảo 2 chiều (`AppealDAO`), Đăng ký tín chỉ, `GpaSimulatorDialog`, Nhật ký thanh tra (`AuditDAO`) | **20%** |
| **3** | **N24DTCN032** | **Nguyễn Quang Hoàng** | `SessionManager` (RBAC, Anti-Brute-Force, Rate Limiter), Chaos Simulator & 4 test IDS (`ChaosAndIdsPanel`), Excel POI, `StatsChartPanel`, `InputValidator` & JUnit 5 | **19%** |
| **4** | **N24DTCN042** | **Hồ Quốc Khải** | Hạ tầng SQL đa dialect (`ConnectionPool`, `DatabaseManager`, `SqlConfig`, `docker-compose.yml`, `init.sql`) & `StudentDAO`, `SubjectDAO`, `ConfigDAO`, `MaterialDAO` | **12%** |
| **5** | **N24DTCN050** | **Cao Thành Long** | Nghiệp vụ Đề tài 12 (`StudentData`, `StudentResult`) & Tín chỉ (`CourseGrade`, `StudentTranscript`, `TranscriptDAO`), `TeacherWorkspacePanel`, Học bổng/Cảnh báo | **12%** |
| **6** | **N24DTCN017** | **Dương Trung Dũng** | Xác thực tài khoản `AuthDialog`, `AccountDAO`, `PasswordHasher` (`PBKDF2WithHmacSHA256 + 16B Salt`), kiểm soát đăng ký SV tồn tại trên SQL | **7%** |

- Tài liệu chuyên sâu trong [`docs/`](./docs/README.md) và hướng dẫn chạy nhanh tại [`start.md`](./start.md).

---

## 📸 Bộ 12 Ảnh Giao Diện Thực Tế Mới Nhất (`screenshots/`)

| 1. Trung Tâm Điều Hành (Demo Hub) | 2. Client Bước 1 — Kết Nối UDP (`PING`) |
| :---: | :---: |
| ![Demo Hub](./screenshots/01_app_launcher_hub.png) | ![Step 1](./screenshots/02_client_step1_connect_udp.png) |

| 3. Client Bước 2 — Cấu Hình SQL (`CONNECT_DB`) | 4. Hộp Thoại Đăng Nhập / Đăng Ký / Đổi MK |
| :---: | :---: |
| ![Step 2](./screenshots/03_client_step2_sql_config.png) | ![Auth Dialog](./screenshots/04_auth_dialog.png) |

| 5. Tab 1 — Cổng Sinh Viên (3 Môn Đề tài 12 + Tín chỉ) | 6. Tab 2 — Quản Lý Đào Tạo (Toán - Văn - Anh) |
| :---: | :---: |
| ![Student Portal](./screenshots/05_client_student_portal.png) | ![Teacher Workspace](./screenshots/06_client_teacher_workspace.png) |

| 7. Phiếu Điểm Tín Chỉ & Giả Lập Điểm | 8. Xử Lý Phúc Khảo & Đăng Ký Tín Chỉ |
| :---: | :---: |
| ![Transcript & Sim](./screenshots/07_transcript_and_gpa_simulator.png) | ![Appeals & Credits](./screenshots/08_appeals_and_credit_registration.png) |

| 9. Server Tab 1 — Kiểm Chứng Bản Mã DES & Giải Mã | 10. Server Tab 2 — Chaos Simulator, IDS & Audit |
| :---: | :---: |
| ![Server Crypto](./screenshots/09_server_crypto_dashboard.png) | ![Chaos & IDS](./screenshots/10_server_chaos_audit_ids.png) |

| 11. Server Tab 3 — Biểu Đồ Kép JFreeChart | 12. Toàn Cảnh Chế Độ Demo 3 Cửa Sổ Song Song |
| :---: | :---: |
| ![Charts](./screenshots/11_server_jfreechart_stats.png) | ![System Overview](./screenshots/12_ptit_full_system_overview.png) |

---

## 🚀 Hướng Dẫn Khởi Chạy & Kiểm Thử (`run.bat` / Maven / Gradle)

> Chi tiết từng bước xem thêm tại [`start.md`](./start.md).

```powershell
# 1. Khởi chạy nhanh trên Windows (Demo Hub — mở song song 3 cửa sổ Server + GV + SV)
.\run.bat

# 2. Đóng gói Fat JAR & chạy bộ kiểm thử tự động JUnit 5 bằng Maven
mvn package -DskipTests
mvn test

# 3. Hoặc khởi chạy / kiểm thử bằng Gradle
gradle runLauncher
gradle runServer
gradle runClient
gradle clean test --console=plain
gradle captureScreenshots --console=plain
```

### Tài khoản mẫu (tự khởi tạo khi kết nối DB trống lần đầu)
- **Admin:** `admin` / `admin123` (toàn quyền, Khóa/Mở sổ điểm, Xoay khóa)
- **Giảng viên:** `giangvien` / `ptit123` (nhập/sửa/xóa điểm, Excel, Duyệt phúc khảo)
- **Sinh viên:** `student` / `ptit123` (gắn mã `SV001`, Anti-IDOR chỉ xem đúng hồ sơ cá nhân)
- **Khóa DES mẫu để test trên Server:** `QLSV_KEY` (8 bytes UTF-8; Admin tự nhập khi mở khóa)
