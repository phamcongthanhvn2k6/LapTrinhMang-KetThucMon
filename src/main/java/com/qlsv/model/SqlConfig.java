package com.qlsv.model;

import java.io.Serializable;

/**
 * ============================================================================
 * FILE: SqlConfig.java
 * NGƯỜI PHỤ TRÁCH: Hồ Quốc Khải (MSSV: N24DTCN042) - Thành viên (13%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Lớp Model đóng gói toàn bộ thông số cấu hình kết nối JDBC (Loại CSDL, Host,
 *      Port, Tên Database, Username, Password) và có thể truyền qua mạng UDP (gói CONFIG_SQL).
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM / THUỘC TÍNH:
 *    - enum DbType: Liệt kê 5 hệ quản trị CSDL được hệ thống hỗ trợ (SQL_SERVER, MYSQL,
 *      POSTGRESQL, H2_EMBEDDED, SQLITE_EMBEDDED).
 *    - Các phương thức Getter/Setter cho host, port, databaseName, username, password.
 *
 * 3. ĐIỂM CẦN LƯU Ý KHI BẢO VỆ / VẤN ĐÁP:
 *    - Khi truyền gói tin `CONFIG_SQL` từ Client lên Server để đổi cấu hình DB từ xa,
 *      `UDPServer` bắt buộc kiểm tra phiên đăng nhập phải có quyền `ADMIN` hoặc `GIANGVIEN`.
 * ============================================================================
 */
public class SqlConfig implements Serializable {
    private static final long serialVersionUID = 1L;

    public enum DbType {
        SQL_SERVER,
        MYSQL,
        POSTGRESQL,
        H2_EMBEDDED,
        SQLITE_EMBEDDED
    }

    private DbType dbType = DbType.SQL_SERVER;
    private String host;
    private int port;
    private String databaseName;
    private String username;
    private String password;

    public SqlConfig() {
    }

    public SqlConfig(DbType dbType, String host, int port, String databaseName, String username, String password) {
        this.dbType = dbType;
        this.host = host;
        this.port = port;
        this.databaseName = databaseName;
        this.username = username;
        this.password = password;
    }

    public DbType getDbType() {
        return dbType;
    }

    public void setDbType(DbType dbType) {
        this.dbType = dbType;
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public String getDatabaseName() {
        return databaseName;
    }

    public void setDatabaseName(String databaseName) {
        this.databaseName = databaseName;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    @Override
    public String toString() {
        return "SqlConfig{" +
                "dbType=" + dbType +
                ", host='" + host + '\'' +
                ", port=" + port +
                ", databaseName='" + databaseName + '\'' +
                ", username='" + username + '\'' +
                '}';
    }
}
