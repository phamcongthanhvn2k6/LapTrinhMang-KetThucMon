# Hướng dẫn Chạy Hệ thống Quản lý Sinh viên UDP (Đề tài 12 + Mở rộng PTIT)

## 1. Yêu cầu môi trường
- **Java JDK 17+** (khuyến nghị JDK 17–21)
- **Windows:** Chạy trực tiếp bằng **`run.bat`** hoặc **Maven** (`pom.xml`), **Gradle** (`build.gradle`)
- **Docker Desktop** *(tùy chọn, nếu muốn chạy MySQL 8.0 thay cho H2 Embedded)*

---

## 2. Cấu hình Cơ sở dữ liệu (`db.properties`)
File `db.properties` cục bộ (nằm trong `.gitignore`, mẫu tham chiếu ở `db.properties.example`) dùng mặc định `db.active=h2` để chạy ngay không cần cài DB ngoài:

- **Chạy ngay không cần cài DB ngoài:** dùng `H2_EMBEDDED` ở Bước 2 Client (hoặc bấm **Nạp DB Nhanh** trên Server).
- **Dùng MySQL bằng Docker Compose:**
  ```powershell
  docker compose up -d
  ```
  *(MySQL chạy tại `localhost:3306`, DB `student_db`, User `root`, Pass `rootpassword`.)*
- **Dùng SQL Server / PostgreSQL / Supabase:** nhập trực tiếp Host, Port (`1433` / `5432` / `6543`), Database, Username, Password ngay tại **Bước 2 trên Client**.

---

## 3. Khởi chạy Ứng dụng

### Cách 1: Nhấn kép `run.bat` trên Windows *(Khuyên dùng)*
```powershell
.\run.bat
```
*(Tự giải phóng cổng UDP `9876` nếu bị treo, kiểm tra Fat JAR và bật **PTIT Demo Hub**.)*

### Cách 2: Khởi chạy bằng Maven (`pom.xml`)
```powershell
# Biên dịch & đóng gói Fat JAR chạy ngay (bỏ qua test)
mvn package -DskipTests

# Chạy Trung tâm Demo Hub (Server + GV + SV)
mvn exec:java "-Dexec.mainClass=com.qlsv.AppLauncher"

# Hoặc chạy bằng java trực tiếp từ Fat JAR đã build
java -cp "target\classes;target\LapTrinhMang-KetThucMon-1.0-SNAPSHOT-jar-with-dependencies.jar" com.qlsv.AppLauncher
```

### Cách 3: Khởi chạy bằng Gradle (`build.gradle`)
```powershell
# Mở Trung tâm Demo Hub (có chế độ Demo Song Song 3 Cửa Sổ: Server + GV + SV)
gradle runLauncher

# Hoặc mở riêng từng cửa sổ
gradle runServer
gradle runClient
```

---

## 4. Luồng Demo Chuẩn Mới (Đề tài 12 + UI/UX Redesign)

### Bước 0 — Khởi động Server (`ServerGUI`)
1. Khi bật `ServerGUI`, máy chủ tự mở cổng UDP `9876` nhưng **không tự kết nối CSDL ngầm**.
2. Tab 1 (`1. Mã Hóa CSDL (DES/AES)`) hiển thị trạng thái **LOCKED** cùng ô nhập khóa ngay giữa màn hình để Admin thao tác trực tiếp. *(Admin cũng có nút tùy chọn `Nạp DB Nhanh` trên Header nếu muốn nạp sẵn từ `db.properties`.)*

### Bước 1 — Kết nối UDP Server trên Client (`ConnectServerPanel`)
1. Trên **ClientGUI**, thanh Stepper trên cùng sáng **`● 1. Kết nối Server UDP`**.
2. Nhập **Địa chỉ / Hostname Server** (`127.0.0.1`) và **Cổng UDP Server** (`9876`) *(hoặc bấm chip `Điền nhanh 127.0.0.1:9876`)* -> bấm **`KẾT NỐI MÁY CHỦ (PING UDP)`**.
3. Nếu nhập sai cổng hoặc Server chưa bật, Client hiện cảnh báo ngay trong khung và **giữ nguyên Bước 1** để nhập lại. Thành công (`PONG`), Client tự động chuyển sang Bước 2.

### Bước 2 — Gửi Cấu Hình SQL Lên Server (`DbConfigPanel`)
1. Stepper chuyển sang **`● 2. Cấu hình CSDL SQL`**.
2. Chọn hệ quản trị CSDL (`H2_EMBEDDED`, `MYSQL`, `SQL_SERVER`, `POSTGRESQL`, `SQLITE`) — các ô Host, Port SQL mặc định tự cập nhật theo loại DB; nhập Password (có nút xem mật khẩu) rồi bấm **`GỬI CẤU HÌNH & KẾT NỐI SQL`**.
   - Nếu Client thứ 2 kết nối cùng Server đã có sẵn DB, bấm **`Kiểm tra DB sẵn có`** -> **`TIẾP TỤC DÙNG DB SERVER ĐANG MỞ`**.
3. Thành công (`DB_STATUS`), Client chuyển sang Bước 3 (`● 3. Quản lý & Tra cứu`).

### Bước 3 — Mở Khóa DES Trên Server & Xác Thực Người Dùng
1. **Trên Server (`ServerGUI` Tab 1):** Nhập khóa DES đúng 8 bytes UTF-8 (ví dụ: `QLSV_KEY`) ngay tại màn hình khóa trung tâm (hoặc thanh khóa phía trên) -> bấm **`Mở Khóa & Giải Mã Ngay`**.
   - Nếu DB vừa tạo còn trống, có thể bấm **`Nạp 10 SV Mẫu`** trên thanh công cụ để tạo nhanh `SV001`–`SV010` mã hóa DES.
   - Server phát push `CRYPTO_RESTORED` để các Client đang mở tự tải lại dữ liệu.
2. **Trên Client (`AuthDialog`):**
   - Bấm chip điền mẫu (**`Giảng viên`**, **`Sinh viên (SV001)`**, hoặc **`Admin`**) hoặc tự nhập tài khoản -> bấm **`ĐĂNG NHẬP HỆ THỐNG`** (vẫn đi qua xác thực `PBKDF2WithHmacSHA256 + 16B Salt` trên Server).
   - Có thể chuyển sang Tab **`2. Đăng Ký Mới`** (tự động ẩn/hiện đúng ô `Mã SV` hoặc `Mã mời GV` theo vai trò) hoặc Tab **`3. Đổi Mật Khẩu`**.

### Bước 4 — Nhập/Tính Điểm 3 Môn Đề tài 12 & Các Tính Năng Mở Rộng
- **Tab 2 Client (`Quản Lý Đào Tạo`):** Nhập **Mã SV, Họ tên, Điểm Toán, Điểm Văn, Điểm Tiếng Anh** (nhấn `Enter` ở ô Tiếng Anh hoặc bấm nút **`GỬI SERVER (MÃ HÓA DES & TÍNH ĐTB)`**). Server mã hóa DES lưu SQL -> đọc lại bản mã từ SQL -> giải mã tính **`ĐTB = (Toán + Văn + Anh) / 3.0`** -> trả kết quả hiển thị ngay ở Client và bảng đối chiếu Base64 ở Server. Có nút **`▲ Thu gọn Form Nhập`** cho màn hình thấp và nhấn đúp vào dòng SV để mở nhanh Bảng điểm Tín chỉ.
- **Tab 1 Client (`Cổng Thông Tin Sinh Viên`):** Tách rõ 4 KPI (Hồ sơ, ĐTB 3 môn Toán/Văn/Anh, CPA Hệ 4, Xếp loại), hỗ trợ chọn học phần bằng `JComboBox` khi Gửi đơn phúc khảo / Tải đề cương RUDP phân mảnh, Xem trạng thái đơn phúc khảo, Giả lập điểm `What-If` và Xuất Excel `.xlsx`.
- **Tab 2 & Tab 3 Server:** Phòng thí nghiệm `Network Chaos Simulator` + 4 nút kiểm thử `IDS` + `Audit Log` (dùng `WrapLayout` không bị cắt nút khi thu hẹp cửa sổ), `Live Key Rotation` (`DES <-> AES-256-GCM`), Backup/Restore Snapshot HMAC và Biểu đồ kép `JFreeChart`.

---

## 5. Kiểm thử & Cập nhật Ảnh Giao Diện
```powershell
# Chạy toàn bộ bộ test tự động JUnit 5 trên H2 cô lập (Maven hoặc Gradle)
mvn test
# hoặc: gradle clean test --console=plain

# Chụp lại 12 ảnh giao diện thực tế vào thư mục screenshots/
mvn exec:java "-Dexec.mainClass=com.qlsv.CaptureAllScreenshots" "-Dexec.classpathScope=test"
# hoặc: gradle captureScreenshots --console=plain
```
