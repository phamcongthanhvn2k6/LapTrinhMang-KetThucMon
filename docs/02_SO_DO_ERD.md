# 🗄️ SƠ ĐỒ ERD & MÔ HÌNH CƠ SỞ DỮ LIỆU SQL (8 BẢNG ĐỒNG NHẤT)
## 🎓 HỌC VIỆN CÔNG NGHỆ BƯU CHÍNH VIỄN THÔNG (PTIT)

---

## 1. 📊 SƠ ĐỒ THỰC THỂ MỐI QUAN HỆ ERD

Cấu trúc CSDL được tạo đồng nhất trên cả `DatabaseManager.createTablesIfNotExists()` (hỗ trợ `H2`, `MySQL`, `SQL Server`, `PostgreSQL`, `SQLite`) và `database.sql` / `init.sql`:

```mermaid
erDiagram
    SINHVIEN ||--o{ BANGDIEM : "có"
    MONHOC ||--o{ BANGDIEM : "gồm"
    SINHVIEN ||--o{ PHUCKHAODIEM : "gửi"
    MONHOC ||--o{ PHUCKHAODIEM : "thuộc"
    MONHOC ||--o| TAILIEUMONHOC : "đính kèm"
    TAIKHOAN ||--o| SINHVIEN : "xác thực"
    TAIKHOAN ||--o{ LICHSUAUDIT : "thực hiện"

    SINHVIEN {
        VARCHAR_50 MaSV PK
        VARCHAR_500 HoTenEncrypted "DES hoặc AES-256-GCM Base64"
        VARCHAR_200 DiemToanEncrypted "DES hoặc AES-256-GCM Base64"
        VARCHAR_200 DiemVanEncrypted "DES hoặc AES-256-GCM Base64"
        VARCHAR_200 DiemAnhEncrypted "DES hoặc AES-256-GCM Base64"
        DOUBLE DiemTB "Cache tham chiếu; Server luôn giải mã tính lại"
        TIMESTAMP CreatedAt
    }

    MONHOC {
        VARCHAR_20 MaMon PK
        VARCHAR_150 TenMon
        INT SoTinChi
    }

    BANGDIEM {
        INT Id PK
        VARCHAR_50 MaSV FK
        VARCHAR_20 MaMon FK
        VARCHAR_30 HocKy
        VARCHAR_200 DiemQuaTrinhEncrypted
        VARCHAR_200 DiemThiEncrypted
        DOUBLE DiemTongKet
        VARCHAR_5 DiemChu
        DOUBLE DiemHe4
    }

    TAIKHOAN {
        VARCHAR_50 TenDangNhap PK
        VARCHAR_250 MatKhauHash "PBKDF2WithHmacSHA256 (31,000 vòng)"
        VARCHAR_100 Salt "16-byte Random Salt Base64"
        VARCHAR_20 VaiTro "ADMIN | GIANGVIEN | HOCSINH"
        VARCHAR_50 MaSV FK
        VARCHAR_150 HoTen
        VARCHAR_120 Email
    }

    LICHSUAUDIT {
        INT Id PK
        VARCHAR_50 TenDangNhap
        VARCHAR_50 HanhDong
        VARCHAR_500 ChiTiet
        VARCHAR_50 DiaChiIP
        TIMESTAMP ThoiGian
    }

    PHUCKHAODIEM {
        INT AppealId PK
        VARCHAR_50 MaSV FK
        VARCHAR_20 MaMon FK
        VARCHAR_500 LyDo
        VARCHAR_30 TrangThai "PENDING | APPROVED | REJECTED"
        VARCHAR_500 GhiChuGV
        VARCHAR_40 ThoiGian
    }

    TAILIEUMONHOC {
        VARCHAR_20 MaMon PK
        TEXT NoiDung
        VARCHAR_50 UpdatedBy
        TIMESTAMP UpdatedAt
    }

    CAUHINHHETHONG {
        VARCHAR_50 ConfigKey PK "gradebook_locked, ..."
        VARCHAR_500 ConfigValue
    }
```

---

## 2. 🛡️ QUY TRÌNH MÃ HÓA & BẢO MẬT DỮ LIỆU

1. **Chuẩn Đề tài 12 (`DESEncryption`):** Sử dụng chuẩn JCE `DES/ECB/PKCS5Padding` + Base64 với khóa đúng 8 bytes UTF-8 do Admin nhập tại giao diện Server (`QLSV_KEY` khi test mẫu; không hardcode). Khi đọc/ghi `SinhVien`, Server luôn mã hóa lưu SQL -> đọc lại bản mã từ SQL -> giải mã bằng khóa runtime -> tính `DiemTB = (Toán + Văn + Anh) / 3.0`.
2. **Xoay vòng khóa (`AESEncryption`):** Khi Admin chọn xoay khóa trực tuyến sang `AES-256-GCM`, toàn bộ bản mã trong `SinhVien` và `BangDiem` được tái mã hóa trong 1 transaction ACID bằng `AES/GCM/NoPadding` (12-byte IV, 128-bit Auth Tag).
3. **Băm mật khẩu (`PasswordHasher`):** Toàn bộ mật khẩu trong `TaiKhoan` sử dụng `PBKDF2WithHmacSHA256` (`31,000` vòng) + `16-byte Random Salt` riêng cho từng tài khoản; `AccountDAO` luôn xóa trắng `passwordHash` và `salt` trước khi trả `UserAccount` qua UDP.
