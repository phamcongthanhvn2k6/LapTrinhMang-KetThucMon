# CẨM NANG BẢO VỆ ĐỒ ÁN LẬP TRÌNH MẠNG — NHÓM 2 (PTIT)
**Đề tài:** Hệ Thống Quản Lý Đào Tạo Tín Chỉ & Sinh Viên Phân Tán Qua Giao Thức Mạng RUDP 2.0, Bảo Mật Đa Lớp (`DES 8-Byte` / `AES-256-GCM` / `HMAC-SHA256`) & Cơ Sở Dữ Liệu Đám Mây `Supabase PostgreSQL`

---

## 1. BẢNG THÔNG SỐ BÍ MẬT CẦN NHỚ KHI DEMO TRỰC TIẾP
*(Vì giao diện thực tế đã ẩn toàn bộ gợi ý mật khẩu và để trống ô khóa DES khi khởi chạy)*

| STT | Mục Đích Sử Dụng | Thông Số Nhập Chính Xác | Ghi Chú Khi Thao Tác Trước Giảng Viên |
| :-: | :--- | :--- | :--- |
| **1** | **Khóa Giải Mã CSDL DES trên Server (Tab 1)** | **`QLSV_KEY`** *(Đúng 8 bytes)* | • Lúc mới bật app: Dữ liệu bị phong tỏa màu đỏ.<br>• Thử nhập sai **`QLSV_KEi`** hoặc **`QLSV_KEX`** -> Bắt lỗi `BadPaddingException` & khóa kín.<br>• Nhập đúng **`QLSV_KEY`** -> Mở khóa toàn bộ Server & bắn `UDP Push` mở khóa Client. |
| **2** | **Tài Khoản Quản Trị Viên (Admin)** | User: **`admin`**<br>Pass: **`admin123`** | Toàn quyền cao nhất: Mở khóa sổ điểm học kỳ, Xoay khóa mật mã `DES <-> AES-256-GCM`. |
| **3** | **Tài Khoản Giảng Viên (Teacher)** | User: **`giangvien`**<br>Pass: **`ptit123`** | Chấm/sửa/xóa điểm, chấm từng môn trong Phiếu báo điểm, xét duyệt Phúc khảo 2 chiều, phát hành Đề cương, Nhập/Xuất Excel. |
| **4** | **Tài Khoản Sinh Viên (Student)** | User: **`SV001`** *(hoặc `SV002`..`SV250`)*<br>Pass: **`ptit123`** | Khi đăng nhập `SV001`, hệ thống kích hoạt **`Anti-IDOR`**: khóa ô tìm kiếm Mã SV, chỉ cho xem điểm và gửi phúc khảo/đăng ký tín chỉ của chính `SV001`. |
| **5** | **Mã Ủy Quyền Đăng Ký Giảng Viên Mới** | **`PTIT-GV-2025`** | Nhập ở ô *"Mã cấp quyền GV"* khi demo Tab 2 (`Đăng ký tài khoản mới`) với vai trò `GIANGVIEN`. |
| **6** | **Cổng Mạng RUDP & Cloud DB** | • RUDP Server Port: **`9876`**<br>• Supabase Pooler Port: **`6543`** | Tự động chuyển sang `H2 Embedded` (`Auto-Fallback`) nếu phòng thi mất kết nối Internet. |

---

## 2. KỊCH BẢN DEMO 12 PHÚT & CÂU HỎI VẤN ĐÁP THEO TỪNG THÀNH VIÊN

### 👑 Thành viên 1 (Nhóm Trưởng - 30%): Phạm Công Thành (`N24DTCN079`)
* **File code sở hữu:** `UDPPacket.java`, `PacketType.java`, `UDPServer.java`, `UDPClient.java`, `SecurityManager.java`, `DESEncryption.java`, `AESEncryption.java`, `ServerGUI.java` (Tab 1, Stress Benchmark & Tab 4), `AppLauncher.java`.
* **Thao tác bấm Demo (2.5 phút):**
  1. Chạy `run.bat` -> Bấm nút **1 (`KHỞI CHẠY CHẾ ĐỘ DEMO BÁO CÁO - 3 Cửa Sổ`)**.
  2. Trên **Tab 1 Server**: Chỉ cho thầy thấy màn hình đang khóa đỏ (chưa nhập khóa DES). Gõ thử khóa sai `QLSV_KEi` -> Báo lỗi `BadPaddingException`. Gõ khóa đúng **`QLSV_KEY`** -> Bấm `Áp Dụng Khóa & Giải Mã` -> Hiển thị 251 bản ghi (4 cột bản mã Base64 + cột Họ tên giải mã).
  3. Bấm nút tím **`Xoay Khóa & Tái Mã Hóa CSDL (DES <-> AES-256)`** -> Bản mã chuyển sang `GCM:...` (AES-256-GCM). Bấm **`Sao Lưu Snapshot`** để xuất file JSON có chữ ký `HMAC-SHA256`.
  4. Chuyển sang **Tab 2 Server**: Bấm **`Đo Kiểm Chịu Tải RUDP (50 Gói)`** để chứng minh thông lượng đa luồng (`ThreadPoolExecutor 20 workers`) và thử nút **`Tạm Dừng Server`** -> chứng minh sự kiện `SERVER_STOPPED` đóng băng ngay lập tức các cửa sổ Client.
* **Câu hỏi vấn đáp trọng tâm:**
  - *Hỏi:* **Làm sao RUDP chống mất gói và chống ghi trùng CSDL khi rớt gói ACK?**
    - *Đáp:* Dùng `Stop-and-Wait ARQ` (`UDPClient.java` dòng 424): gán `sequenceNum`, đặt `setSoTimeout(2200)`, truyền lại tối đa 3 lần với `Exponential Backoff (150ms * attempt)`. Server có `responseCache` (`LinkedHashMap` LRU 500 `packetId` trong `UDPServer.java` dòng 72) nên nếu gói ghi truyền lại lần 2 do rớt ACK, Server trả ngay kết quả đã cache chứ không insert/update CSDL lần 2.
  - *Hỏi:* **Tại sao đổi 1 ký tự cuối từ `QLSV_KEY` sang `QLSV_KEX` trong DES thông thường vẫn giải mã được nhưng hệ thống của em lại chặn được?**
    - *Đáp:* Chuẩn DES 56-bit cổ điển bỏ qua bit thấp nhất (LSB) của mỗi byte làm bit chẵn lẻ (`'Y'=0x59` và `'X'=0x58` chỉ khác bit LSB). Em đã khắc phục trong hàm `deriveStrictEightByteKeyMaterial()` (`DESEncryption.java` dòng 23) để mọi sự thay đổi dù chỉ 1 bit đều làm thay đổi toàn bộ 8 byte khóa.

---

### 🎓 Thành viên 2 (Thành viên Nòng cốt - 20% | Điểm đóng góp 9.8/10): Nguyễn Duy Quang Nhật (`N24DTCN119`)
* **File code sở hữu:** `GradeAppeal.java`, `AuditDAO.java`, Cổng Thông tin Sinh viên (Tab 1 `ClientGUI.java`), Hộp thoại Phúc khảo 2 chiều, Đăng ký Tín chỉ, `GPA Simulator` & Bảng Nhật ký Thanh tra (`ServerGUI.java`).
* **Thao tác bấm Demo (2.5 phút):**
  1. Trên cửa sổ **Cổng Sinh Viên**, đăng nhập tài khoản `SV001 / ptit123` -> Chứng minh ô tra cứu Mã SV tự động khóa vào `SV001` (**Bảo vệ quyền riêng tư `Anti-IDOR`**).
  2. Bấm **`Giả Lập GPA Mục Tiêu`**, nhập 15 tín chỉ kỳ tới -> Bấm **`Tính Toán Lộ Trình`**.
  3. Bấm **`Gửi Đơn Phúc Khảo Điểm`** -> Qua cửa sổ Giảng viên bấm **`Xét Duyệt Phúc Khảo`** -> Bấm **`Phê Duyệt & Cập Nhật Điểm Mới`** -> Điểm bên Cổng Sinh Viên tự động nhảy tức thì qua kênh `UDP Server-Push`.
  4. Bấm **`Đăng Ký Tín Chỉ HK Tới`**: Thử chọn `< 10 TC` (bị chặn), sau đó chọn `16 TC` -> Đăng ký thành công kèm báo học phí.
  5. Mở **Tab 2 Server**, chỉ vào bảng **`Nhật Ký Thanh Tra`** (`AuditDAO.java`) ghi nhận tức thời 100% thao tác hệ thống theo cơ chế Lưu trữ Kép (`Dual-Persistence`).
* **Câu hỏi vấn đáp trọng tâm:**
  - *Hỏi:* **Làm sao hệ thống ngăn chặn sinh viên `SV001` dùng công cụ gửi gói UDP giả mạo để xem bảng điểm hoặc gửi đơn phúc khảo thay cho `SV002`, và Nhật ký Thanh tra lưu vết thế nào?**
    - *Đáp:* Trên `UDPServer.java` (tại các case `GET_TRANSCRIPT`, `SUBMIT_GRADE_APPEAL`, `REGISTER_CREDITS`, `GET_STUDENTS_PAGE`), Server đối chiếu trực tiếp `session.getStudentId()` của Token đăng nhập với `studentId` trong Payload; nếu không khớp sẽ chặn ngay và gọi `AuditDAO.logAudit()` ghi đồng thời vào cả bộ đệm RAM (`memoryAuditBuffer`) lẫn bảng SQL `LichSuAudit` trên Supabase.

---

### 🗄️ Thành viên 3 (12% | Điểm đóng góp 9.0/10): Hồ Quốc Khải (`N24DTCN042`)
* **File code sở hữu:** `DatabaseManager.java`, `ConnectionPool.java`, `DatabaseConfigLoader.java`, `SqlConfig.java`, `StudentDAO.java`, `SubjectDAO.java`, `docker-compose.yml`, `init.sql`.
* **Thao tác bấm Demo (2 phút):**
  1. Mở **Tab 3 Client (`Cài Đặt Hệ Thống`)**: Giới thiệu kết nối `HikariCP Connection Pool` (tối đa 15 kết nối song song) tới `Supabase Cloud PostgreSQL` trên AWS Singapore.
  2. Mở **Tab 2 Client (`Quản Lý Đào Tạo`)**: Bấm chuyển trang `Sau >`, `Cuối >>`, đổi kích thước trang `20 -> 50 SV/Trang` và gõ tìm kiếm `SV015` hoặc `Nguyễn`.
* **Câu hỏi vấn đáp trọng tâm:**
  - *Hỏi:* **Nếu đang chạy mà đứt mạng tới Supabase Cloud hoặc đang nhập 100 sinh viên mà dòng thứ 50 bị lỗi thì CSDL xử lý thế nào?**
    - *Đáp:* Khi mất mạng Cloud, hàm `DatabaseManager.connect()` (dòng 61) tự động bắt ngoại lệ và kích hoạt `Auto-Fallback` chuyển sang `H2 Embedded` nội bộ. Khi nhập hàng loạt hoặc xoay khóa, `StudentDAO.saveStudentBatch()` (dòng 123) dùng **1 Connection duy nhất** với `conn.setAutoCommit(false)`; nếu dòng thứ 50 lỗi sẽ gọi `conn.rollback()` hoàn tác toàn bộ, đảm bảo tính toàn vẹn ACID.

---

### 📊 Thành viên 4 (12% | Điểm đóng góp 9.0/10): Cao Thành Long (`N24DTCN050`)
* **File code sở hữu:** `StudentResult.java`, `CourseGrade.java`, `StudentTranscript.java`, `TranscriptDAO.java`, Phân hệ Giảng viên (`TeacherWorkspacePanel.java`).
* **Thao tác bấm Demo (2 phút):**
  1. Đăng nhập tài khoản Giảng viên (`giangvien / ptit123`).
  2. Nhập `SV001`, Điểm **Toán = `9.0`, Văn = `8.0`, Tiếng Anh = `7.0`** -> Bấm **`GỬI SERVER (MÃ HÓA DES & TÍNH ĐTB)`** -> Server mã hóa DES, đọc lại từ SQL, giải mã và trả về `ĐTB = 8.00` (chuẩn Đề tài 12).
  3. Chọn `SV001` mở **`Bảng Điểm Tín Chỉ SV`** (`BangDiem` với công thức `10% CC + 20% GK + 70% CK`, xét Cấm thi `CC < 5.0` và Điểm liệt `Thi < 4.0`) -> Sửa điểm riêng môn `INT1310`.
  4. Bấm nút **`Học Bổng & Cảnh Báo`** để xem danh sách lọc tự động Học bổng KKHT (`100% - 120%`) và Cảnh báo học vụ.
* **Câu hỏi vấn đáp trọng tâm:**
  - *Hỏi:* **Sự khác nhau giữa Tín chỉ đăng ký và Tín chỉ tích lũy trong `StudentTranscript.java` là gì?**
    - *Đáp:* Trong `StudentTranscript.recalculateGpa()` (dòng 42), `registeredCredits` là tổng số tín chỉ tất cả các môn đã học (dùng làm mẫu số tính GPA học kỳ), còn `totalCredits` (tín chỉ tích lũy) chỉ cộng các môn có `g.isPassed() == true` (không bị điểm F do Cấm thi hay Điểm liệt cuối kỳ `< 4.0`).

---

### 📈 Thành viên 5 (Thành viên Nòng cốt - 19% | Điểm đóng góp 9.8/10): Nguyễn Quang Hoàng (`N24DTCN032`)
* **File code sở hữu:** `SessionManager.java` (Quản lý phiên Token RBAC & Tường lửa Anti-Spam / Brute-Force 4 tầng), **Network Chaos Simulator & 4 Bộ Kiểm thử Xâm nhập IDS** (`Tab 2 ServerGUI.java` + tham số giả lập nhiễu trên `UDPServer.java`), `InputValidator.java`, `ExcelExporter.java`, `ExcelImporter.java`, Biểu đồ Kép `Tab 3 ServerGUI.java`, `ValidationAndBusinessLogicTest.java`, `FullTeamDemoSimulationTest.java`.
* **Thao tác bấm Demo (2.5 phút):**
  1. Trên **Tab 2 Server (`2. Thanh Tra & Giả Lập Mạng`)**: Bật **Network Chaos Simulator** (`Giả lập mất gói UDP: 40% Rớt Gói`, `Độ trễ: 150ms`). Xuống cửa sổ **Cổng Sinh Viên**, bấm **`Tải Đề Cương Ôn Tập (RUDP Stream)`** -> Chỉ log Server báo rớt gói có kiểm soát và Client tự động `ARQ Retransmit` ghép đủ 6 mảnh, khớp mã băm `SHA-256`. (Sau đó trả lại `0% Rớt Gói`, `0ms`).
  2. Bấm lần lượt **4 nút Kiểm thử Xâm nhập IDS (Red-Team Suite)**: `1. MITM (HMAC Tamper)`, `2. Replay Attack`, `3. Brute-Force 5 Lần`, `4. Spam / DoS Flood` -> Mở popup kết quả và chỉ các dòng cảnh báo đỏ vừa ghi nhận vào Bảng Thanh tra.
  3. Trên Form nhập điểm Giảng viên: Thử nhập tên có số (`Nguyễn Văn A 12`) hoặc điểm `12.0` -> `InputValidator` chặn ngay. Nhập điểm dấu phẩy `8,75` -> Tự chuẩn hóa thành `8.75`. Bấm **`Tải File Mẫu`**, **`Nhập Excel`** và **`Xuất Báo Cáo`** (`.xlsx` Apache POI).
  4. Mở **Tab 3 Server (`3. Biểu Đồ Học Lực`)**: Trình bày **Biểu đồ Kép `JFreeChart`** (Biểu đồ Tròn tỷ lệ xếp loại CPA hệ 4 + Biểu đồ Cột phổ điểm thang 10).
* **Câu hỏi vấn đáp trọng tâm:**
  - *Hỏi:* **Network Chaos Simulator và 4 bộ test xâm nhập của em kiểm thử những lớp bảo vệ mạng nào của Server?**
    - *Đáp:* `Network Chaos Simulator` bơm tỷ lệ rớt gói (0–60%) và độ trễ (`Thread.sleep`) ngay trước khi xử lý gói trên `UDPServer` để kiểm chứng cơ chế `Stop-and-Wait ARQ Retransmission`. Còn 4 bộ test xâm nhập dùng `DatagramSocket` độc lập bắn trực tiếp gói độc hại vào cổng `9876`: (1) sửa Payload sau khi ký để test `HMAC-SHA256`, (2) đặt Timestamp lùi 15 phút để test cửa sổ `Anti-Replay ±5 phút`, (3) gửi 6 lần sai mật khẩu để test khóa tài khoản `Brute-Force 60s`, và (4) bắn dồn 20 gói `SUBMIT_GRADE_APPEAL` liên tiếp để test `Sliding Window Anti-Spam Rate Limiter`.
  - *Hỏi:* **Nếu người dùng nhập ký tự `|` vào ô Lý do phúc khảo thì giao thức RUDP có bị lỗi tách chuỗi `split("\\|")` không?**
    - *Đáp:* Không, vì hàm `InputValidator.validateAndSanitizeReasonOrNote()` (dòng 42) đã lọc và thay thế toàn bộ ký tự phân cách giao thức `|` thành `/` trước khi đóng gói và xử lý trên Server, chống hoàn toàn lỗi `Protocol Pipe-Delimiter Injection`.

---

### 🔐 Thành viên 6 (7% | Điểm đóng góp 8.0/10): Dương Trung Dũng (`N24DTCN017`)
* **File code sở hữu:** `AccountDAO.java`, `PasswordHasher.java`, `UserAccount.java`, `AuthDialog.java`.
* **Thao tác bấm Demo (1.5 phút):**
  1. Trên Client, bấm nút **`Đăng Nhập / Đăng Ký`** -> Chọn Tab **`2. Đăng Ký Mới`**.
  2. Chọn vai trò `GIANGVIEN`, thử nhập sai mã cấp quyền -> Bị chặn. Chọn lại `HOCSINH` (nhập đúng `MaSV` tồn tại trong `SinhVien`) hoặc nhập đúng mã `PTIT-GV-2025`, đăng ký tài khoản mới.
  3. Qua **Tab 1 Server**, bấm nút xanh ngọc **`Bảng Tài Khoản (PBKDF2 + Salt)`** -> Chỉ rõ cột `Salt (Base64)` và `Bản Băm PBKDF2-HMAC-SHA256`.
* **Câu hỏi vấn đáp trọng tâm:**
  - *Hỏi:* **Tại sao phải dùng thêm Salt 16 bytes khi băm mật khẩu PBKDF2WithHmacSHA256?**
    - *Đáp:* Trong `PasswordHasher.java`, mỗi tài khoản khi tạo hoặc đổi mật khẩu đều sinh `16 bytes SecureRandom Salt` riêng biệt kết hợp `PBKDF2WithHmacSHA256` (31.000 vòng) để dù 2 người đặt cùng mật khẩu thì chuỗi Hash trong CSDL vẫn khác nhau hoàn toàn, chống tấn công từ điển, Rainbow Table và Brute-Force.

