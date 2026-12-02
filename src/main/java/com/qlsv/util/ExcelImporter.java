package com.qlsv.util;

import com.qlsv.model.StudentData;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * ============================================================================
 * FILE: ExcelImporter.java
 * NGƯỜI PHỤ TRÁCH: Nguyễn Quang Hoàng (MSSV: N24DTCN032) - Thành viên Nòng cốt
 * ============================================================================
 * Đọc danh sách sinh viên từ file Excel (.xlsx) theo tên tiêu đề cột linh hoạt:
 * Hỗ trợ cả biểu mẫu 6 cột lẫn tệp 12 cột do ExcelExporter xuất ra (Round-Trip).
 * ============================================================================
 */
public class ExcelImporter {

    public static List<StudentData> importStudentsFromExcel(File file) throws Exception {
        if (file == null || !file.exists()) {
            throw new Exception("Tệp Excel không tồn tại!");
        }
        Map<String, StudentData> deduplicatedMap = new LinkedHashMap<>();

        try (FileInputStream fis = new FileInputStream(file);
             Workbook workbook = new XSSFWorkbook(fis)) {

            if (workbook.getNumberOfSheets() == 0) {
                throw new Exception("File Excel không có Sheet nào!");
            }
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null || sheet.getLastRowNum() < 1) {
                throw new Exception("File Excel không có dữ liệu!");
            }

            Row headerRow = sheet.getRow(0);
            int idxMaSv = 1;
            int idxHoTen = 2;
            int idxMath = 3;
            int idxLit = 4;
            int idxEng = 5;

            if (headerRow != null) {
                for (int c = 0; c < headerRow.getLastCellNum(); c++) {
                    String h = getCellValueAsString(headerRow.getCell(c)).trim().toLowerCase(Locale.ROOT);
                    if (h.contains("mã sv") || h.contains("mã sinh viên") || h.equals("masv")) {
                        idxMaSv = c;
                    } else if (h.contains("họ và tên") || h.contains("họ tên") || h.equals("hoten")) {
                        idxHoTen = c;
                    } else if (h.contains("toán") || h.contains("chuyên cần")) {
                        idxMath = c;
                    } else if (h.contains("văn") || h.contains("giữa kỳ")) {
                        idxLit = c;
                    } else if (h.contains("tiếng anh") || h.contains("điểm anh") || h.equals("anh") || h.contains("cuối kỳ") || h.contains("thi kết thúc")) {
                        idxEng = c;
                    }
                }
            }

            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;

                String rawMaSV = getCellValueAsString(row.getCell(idxMaSv)).trim();
                String rawHoTen = getCellValueAsString(row.getCell(idxHoTen)).trim();

                if (rawMaSV.isEmpty() && rawHoTen.isEmpty()) continue;

                int displayRow = r + 1;
                try {
                    String maSV = InputValidator.normalizeAndValidateStudentId(rawMaSV);
                    String hoTen = InputValidator.normalizeAndValidateFullName(rawHoTen);
                    double diemToan = parseCellScoreStrict(row.getCell(idxMath), "Điểm Toán");
                    double diemVan = parseCellScoreStrict(row.getCell(idxLit), "Điểm Văn");
                    double diemAnh = parseCellScoreStrict(row.getCell(idxEng), "Điểm Tiếng Anh");

                    deduplicatedMap.put(maSV, new StudentData(maSV, hoTen, diemToan, diemVan, diemAnh));
                } catch (IllegalArgumentException ex) {
                    throw new Exception("Lỗi dữ liệu tại Dòng " + displayRow + ": " + ex.getMessage());
                }
            }
        }

        if (deduplicatedMap.isEmpty()) {
            throw new Exception("File Excel không chứa bản ghi sinh viên hợp lệ nào!");
        }

        return new ArrayList<>(deduplicatedMap.values());
    }

    public static void createSampleTemplate(File destination) throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("BangDiemSinhVien");

            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());

            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_RED.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);

            Row headerRow = sheet.createRow(0);
            String[] headers = {
                    "STT", "Mã Sinh Viên", "Họ và Tên Sinh Viên",
                    "Điểm Toán", "Điểm Văn", "Điểm Tiếng Anh"
            };
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            Object[][] samples = {
                    {1, "SV251", "Trần Minh Quân", 9.0, 8.5, 9.2},
                    {2, "SV252", "Lê Thu Hà", 9.5, 9.0, 8.8},
                    {3, "SV253", "Phạm Hoàng Nam", 8.0, 7.5, 7.8},
                    {4, "SV254", "Vũ Mai Phương", 6.5, 7.0, 7.5}
            };

            for (int r = 0; r < samples.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int c = 0; c < samples[r].length; c++) {
                    Cell cell = row.createCell(c);
                    Object val = samples[r][c];
                    if (val instanceof Integer) {
                        cell.setCellValue((Integer) val);
                    } else if (val instanceof Double) {
                        cell.setCellValue((Double) val);
                    } else {
                        cell.setCellValue(String.valueOf(val));
                    }
                }
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            try (FileOutputStream fos = new FileOutputStream(destination)) {
                workbook.write(fos);
            }
        }
    }

    private static String getCellValueAsString(Cell cell) {
        if (cell == null) return "";
        switch (cell.getCellType()) {
            case STRING:
                return cell.getStringCellValue();
            case NUMERIC:
                double d = cell.getNumericCellValue();
                if (d == Math.floor(d)) {
                    return String.valueOf((long) d);
                }
                return String.valueOf(d);
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            case FORMULA:
                try {
                    return cell.getStringCellValue();
                } catch (Exception e) {
                    return String.valueOf(cell.getNumericCellValue());
                }
            default:
                return "";
        }
    }

    private static double parseCellScoreStrict(Cell cell, String colLabel) throws IllegalArgumentException {
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            throw new IllegalArgumentException("Ô " + colLabel + " bị bỏ trống!");
        }
        switch (cell.getCellType()) {
            case NUMERIC:
            case FORMULA:
                return InputValidator.validateScoreValue(cell.getNumericCellValue(), colLabel);
            case STRING:
                return InputValidator.parseAndValidateScore(cell.getStringCellValue(), colLabel);
            default:
                throw new IllegalArgumentException("Ô " + colLabel + " có kiểu dữ liệu không hợp lệ!");
        }
    }
}
