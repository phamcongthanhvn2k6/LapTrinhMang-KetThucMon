# CẤU TRÚC DỰ ÁN & KIẾN TRÚC HỆ THỐNG PHÂN TÁN RUDP 2.0
## HỌC VIỆN CÔNG NGHỆ BƯU CHÍNH VIỄN THÔNG (PTIT)

---

## 1. CẤU TRÚC THƯ MỤC MÃ NGUỒN PHÂN TẦNG

```
LapTrinhMang-KetThucMon/
├── build.gradle & pom.xml                   # Cấu hình Gradle / Maven (JDK 17+, FlatLaf 3.4.1, JFreeChart, HikariCP, POI, H2/MySQL/MSSQL/Postgres/SQLite, JUnit 5)
├── db.properties.example                    # Mẫu cấu hình đa CSDL (file db.properties thật nằm trong .gitignore)
├── docker-compose.yml & init.sql            # Khởi tạo MySQL 8.0 đồng bộ schema
├── database.sql                             # Script SQL khởi tạo toàn bộ 8 bảng CSDL
├── start.md                                 # Hướng dẫn chạy nhanh & kịch bản demo chi tiết
├── AGENTS.md & CONTEXT.md                   # Đặc tả kiến trúc, luồng Đề tài 12 & bất biến bảo mật
├── screenshots/                             # Bộ 12 ảnh chụp giao diện thực tế (sinh bởi gradle captureScreenshots)
└── src/main/java/com/qlsv/
    ├── AppLauncher.java                     # Demo Hub & Tiling Layout (Server 42% trái, GV + SV 58% phải)
    ├── ui/                                  # Design System Swing dùng chung (UiTheme, WrapLayout, ModernTableHelper, StepIndicatorBar)
    ├── model/                               # Domain Models (StudentData, StudentResult, CourseGrade, StudentTranscript, GradeAppeal, SqlConfig, UserAccount, PageRequest, PageResult)
    ├── security/                            # SecurityManager, DESEncryption (DES/ECB/PKCS5Padding 8-byte), AESEncryption (AES-256-GCM), PasswordHasher (PBKDF2WithHmacSHA256 + 16B Salt)
    ├── database/                            # ConnectionPool (HikariCP), DatabaseConfigLoader, DatabaseManager + 8 DAO trong database/dao/ (Student, Transcript, Subject, Account, Audit, Appeal, Material, Config)
    ├── network/                             # UDPPacket (11-field HMAC-SHA256 + GZIP > 512B + Anti-Replay), PacketType
    ├── util/                                # InputValidator, ExcelExporter, ExcelImporter (không phụ thuộc Swing)
    ├── server/                              # UDPServer, SessionManager, ServerGUI (<450 dòng) + server/handler/ (Auth, Student, Academic) + server/ui/ (ServerDataInspectionPanel, ServerCryptoDialogs, ChaosAndIdsPanel, StatsChartPanel)
    └── client/                              # UDPClient (ARQ + CHUNK_FRAME + Server-Push), ClientGUI (CardLayout 3 bước) + client/ui/ (ConnectServerPanel, DbConfigPanel, AuthDialog, StudentPortalPanel, StudentPortalDialogs, TeacherWorkspacePanel, TeacherActionsHelper, SystemAdminPanel & các Dialog)
```

---

## 2. LUỒNG 3 BƯỚC ĐỀ TÀI 12 & TẬP LỆNH `PacketType`

| PacketType | Hướng truyền | Vai trò & Bảo mật |
| :--- | :--- | :--- |
| `PING` / `PONG` | Client ➔ Server | **Bước 1:** Kiểm tra kết nối UDP (timeout `2200ms`), trả kèm trạng thái DB hiện tại của Server. |
| `CONNECT_DB` / `DB_STATUS` | Client ➔ Server | **Bước 2:** Client gửi `SqlConfig` lên Server tạo `ConnectionPool` + `createTablesIfNotExists()`. |
| `LOGIN` / `REGISTER_ACCOUNT` / `CHANGE_PASSWORD` | Client ➔ Server | Xác thực `PBKDF2WithHmacSHA256 + 16B Salt`, chống Brute-Force (khóa 60s khi sai 5 lần), xóa trắng hash/salt trước khi trả về. |
| `ADD_STUDENT` / `UPDATE_STUDENT` / `GET_STUDENTS_PAGE` / `GET_ALL_STUDENTS` / `DELETE_STUDENT` | Client ➔ Server | **Bước 3 & 4:** Nhập 3 môn **Toán, Văn, Tiếng Anh**; Server kiểm tra `ensureDesKeyUnlocked()`, mã hóa DES lưu SQL rồi đọc ngược lại giải mã tính `(Toán + Văn + Anh)/3.0`. Hỗ trợ phân mảnh `CHUNK_FRAME` khi > 55KB. |
| `GET_TRANSCRIPT` / `UPDATE_COURSE_GRADE` / `REGISTER_CREDITS` | Client ➔ Server | Mở rộng PTIT: Phiếu điểm tín chỉ `BangDiem` (`10% CC + 20% GK + 70% CK`) và đăng ký tín chỉ (`10–14/22 TC`). |
| `SUBMIT_GRADE_APPEAL` / `GET_GRADE_APPEALS` / `RESOLVE_GRADE_APPEAL` | Hai chiều | Phúc khảo 2 chiều lưu bền vững SQL (`PhucKhaoDiem`). |
| `UPLOAD_COURSE_MATERIAL` / `DOWNLOAD_COURSE_MATERIAL` / `MATERIAL_CHUNK` | Hai chiều | Lưu & tải phân mảnh đề cương học phần (`TaiLieuMonHoc`) kèm SHA-256. |
| `TOGGLE_GRADE_LOCK` / `BROADCAST_ANNOUNCEMENT` / `GET_AUDIT_LOGS` | Client ➔ Server | Khóa/mở khóa sổ điểm (`CauHinhHeThong`), phát thông báo và xem `LichSuAudit`. |
| `PUSH_SUBSCRIBE` / `PUSH_EVENT` | Server ➔ Client | Full-Duplex Server-Push đồng bộ trạng thái (`GRADE_UPDATED`, `CRYPTO_RESTORED`, `KEY_ROTATION`, `GRADE_LOCK`, `SERVER_STOPPED`). |
