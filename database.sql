-- ==============================================================================
-- SCHEMA CHUẨN HÓA POSTGRESQL CHO HỆ THỐNG QUẢN LÝ SINH VIÊN (ĐỀ TÀI 12 + PTIT)
-- Đồng bộ 100% với DatabaseManager.createTablesIfNotExists() và init.sql
-- ==============================================================================

CREATE TABLE IF NOT EXISTS SinhVien (
    MaSV VARCHAR(50) PRIMARY KEY,
    HoTenEncrypted VARCHAR(500) NOT NULL,
    DiemToanEncrypted VARCHAR(200) NOT NULL,
    DiemVanEncrypted VARCHAR(200) NOT NULL,
    DiemAnhEncrypted VARCHAR(200) NOT NULL,
    DiemTB DOUBLE PRECISION DEFAULT 0.0,
    CreatedAt TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS MonHoc (
    MaMon VARCHAR(20) PRIMARY KEY,
    TenMon VARCHAR(150) NOT NULL,
    SoTinChi INT DEFAULT 3
);

CREATE TABLE IF NOT EXISTS BangDiem (
    Id SERIAL PRIMARY KEY,
    MaSV VARCHAR(50) NOT NULL,
    MaMon VARCHAR(20) NOT NULL,
    HocKy VARCHAR(20) DEFAULT 'HK1 2024-2025',
    DiemQuaTrinhEncrypted VARCHAR(200) NOT NULL,
    DiemThiEncrypted VARCHAR(200) NOT NULL,
    DiemTongKet DOUBLE PRECISION,
    DiemChu VARCHAR(5),
    DiemHe4 DOUBLE PRECISION,
    UNIQUE (MaSV, MaMon, HocKy)
);

CREATE TABLE IF NOT EXISTS TaiKhoan (
    TenDangNhap VARCHAR(50) PRIMARY KEY,
    MatKhauHash VARCHAR(250) NOT NULL,
    Salt VARCHAR(100) NOT NULL,
    VaiTro VARCHAR(20) NOT NULL,
    MaSV VARCHAR(50),
    HoTen VARCHAR(100),
    Email VARCHAR(100)
);

CREATE TABLE IF NOT EXISTS LichSuAudit (
    Id SERIAL PRIMARY KEY,
    TenDangNhap VARCHAR(50),
    HanhDong VARCHAR(50) NOT NULL,
    ChiTiet VARCHAR(500),
    DiaChiIP VARCHAR(50),
    ThoiGian TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS PhucKhaoDiem (
    AppealId SERIAL PRIMARY KEY,
    MaSV VARCHAR(50) NOT NULL,
    MaMon VARCHAR(20) NOT NULL,
    LyDo VARCHAR(500) NOT NULL,
    TrangThai VARCHAR(50) NOT NULL,
    GhiChuGV VARCHAR(500),
    ThoiGian VARCHAR(50)
);

CREATE TABLE IF NOT EXISTS TaiLieuMonHoc (
    MaMon VARCHAR(20) PRIMARY KEY,
    NoiDung TEXT NOT NULL,
    UpdatedBy VARCHAR(50),
    UpdatedAt TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS CauHinhHeThong (
    ConfigKey VARCHAR(100) PRIMARY KEY,
    ConfigValue VARCHAR(500) NOT NULL
);

INSERT INTO MonHoc (MaMon, TenMon, SoTinChi) VALUES
('INT1339', 'Lập Trình Mạng', 3),
('INT1340', 'Mã Hóa & An Toàn Thông Tin', 3),
('INT1310', 'Cơ Sở Dữ Liệu SQL', 3),
('INT1306', 'Cấu Trúc Dữ Liệu & Giải Thuật', 3),
('INT1332', 'Kiến Trúc Máy Tính', 3)
ON CONFLICT (MaMon) DO NOTHING;
