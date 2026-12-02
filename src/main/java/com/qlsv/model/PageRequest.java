package com.qlsv.model;

import java.io.Serializable;

/**
 * ============================================================================
 * FILE: PageRequest.java
 * NGƯỜI PHỤ TRÁCH: Hồ Quốc Khải (MSSV: N24DTCN042) - Thành viên (12%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Lớp Model đóng gói yêu cầu Truy vấn Phân trang (Pagination Request) gửi từ
 *      Client lên Server qua gói tin `GET_STUDENTS_PAGE`.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM / THUỘC TÍNH:
 *    - page: Số thứ tự trang cần lấy (bắt đầu từ 1).
 *    - pageSize: Số lượng bản ghi tối đa trên 1 trang (mặc định 20 sinh viên/trang).
 *    - query: Từ khóa lọc/tìm kiếm kết hợp phân trang.
 *
 * 3. ĐIỂM CẦN LƯU Ý KHI BẢO VỆ / VẤN ĐÁP:
 *    - Phân trang giúp giảm kích thước gói tin UDP khi danh sách sinh viên lên tới hàng nghìn
 *      hồ sơ, kết hợp cùng cơ chế cắt mảnh RUDP Chunking đảm bảo không bao giờ vượt ngưỡng MTU.
 * ============================================================================
 */
public class PageRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    private int page = 1;
    private int pageSize = 20;
    private String query = "";

    public PageRequest() {}

    public PageRequest(int page, int pageSize) {
        this.page = page > 0 ? page : 1;
        this.pageSize = pageSize > 0 ? pageSize : 20;
    }

    public PageRequest(int page, int pageSize, String query) {
        this.page = page > 0 ? page : 1;
        this.pageSize = pageSize > 0 ? pageSize : 20;
        this.query = query != null ? query.trim() : "";
    }

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }

    public int getPageSize() {
        return pageSize;
    }

    public void setPageSize(int pageSize) {
        this.pageSize = pageSize;
    }

    public String getQuery() {
        return query;
    }

    public void setQuery(String query) {
        this.query = query;
    }
}

