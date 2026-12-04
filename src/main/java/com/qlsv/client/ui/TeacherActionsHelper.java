package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.model.StudentData;
import com.qlsv.model.StudentResult;
import com.qlsv.util.ExcelExporter;
import com.qlsv.util.ExcelImporter;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.util.List;

/**
 * ============================================================================
 * FILE: TeacherActionsHelper.java
 * NGƯỜI PHỤ TRÁCH: Cao Thành Long (MSSV: N24DTCN050) - Thành viên (12%)
 *   + Đồng phối hợp Nguyễn Quang Hoàng (N24DTCN032 - 19%): Kết nối ExcelImporter / ExcelExporter.
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Đóng gói các tác vụ tiện ích cho Phân hệ Giảng viên để giữ TeacherWorkspacePanel gọn gàng:
 *      Tạo file Excel mẫu, Nhập danh sách điểm hàng loạt từ Excel (.xlsx), Xuất báo cáo Excel
 *      và Đăng tải Đề cương học phần lên Server qua RUDP.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - downloadTemplate(): Gọi ExcelImporter.createSampleTemplate() tạo file .xlsx mẫu.
 *    - importExcelAsync(): Đọc file Excel và gửi gói IMPORT_EXCEL qua RUDP Chunking.
 *    - exportExcelAsync(): Lấy toàn bộ danh sách sinh viên và xuất báo cáo .xlsx via ExcelExporter.
 *    - uploadCourseMaterial(): Mở hộp thoại nhập nội dung và gửi UPLOAD_COURSE_MATERIAL lên Server.
 * ============================================================================
 */
final class TeacherActionsHelper {

    private TeacherActionsHelper() {
    }

    static void downloadTemplate(Component parent) {
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File("Mau_Nhap_Diem_SV_PTIT.xlsx"));
        if (fc.showSaveDialog(parent) == JFileChooser.APPROVE_OPTION) {
            try {
                File f = fc.getSelectedFile();
                if (!f.getName().toLowerCase().endsWith(".xlsx")) f = new File(f.getAbsolutePath() + ".xlsx");
                ExcelImporter.createSampleTemplate(f);
                JOptionPane.showMessageDialog(parent, "Đã tạo file mẫu: " + f.getAbsolutePath());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(parent, "Lỗi tạo file mẫu: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    static void importExcel(Component parent, UDPClient client, Runnable onReload) {
        if (client == null || client.getCurrentUser() == null) return;
        JFileChooser fc = new JFileChooser();
        if (fc.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION) {
            File file = fc.getSelectedFile();
            new SwingWorker<Integer, Void>() {
                private Exception err;
                @Override protected Integer doInBackground() {
                    try {
                        List<StudentData> list = ExcelImporter.importStudentsFromExcel(file);
                        return client.importStudentsFromExcel(list);
                    } catch (Exception ex) { err = ex; return 0; }
                }
                @Override protected void done() {
                    if (err != null) {
                        JOptionPane.showMessageDialog(parent, err.getMessage(), "Lỗi Import Excel", JOptionPane.ERROR_MESSAGE);
                    } else {
                        try {
                            JOptionPane.showMessageDialog(parent, "Đã import thành công " + get() + " sinh viên!");
                            if (onReload != null) onReload.run();
                        } catch (Exception ignored) {}
                    }
                }
            }.execute();
        }
    }

    static void exportExcel(Component parent, UDPClient client) {
        if (client == null || client.getCurrentUser() == null) return;
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File("DanhSachSinhVien_PTIT.xlsx"));
        if (fc.showSaveDialog(parent) == JFileChooser.APPROVE_OPTION) {
            File sel = fc.getSelectedFile();
            File dest = sel.getName().toLowerCase().endsWith(".xlsx") ? sel : new File(sel.getAbsolutePath() + ".xlsx");
            new SwingWorker<File, Void>() {
                private Exception err;
                @Override protected File doInBackground() {
                    try { return ExcelExporter.exportStudentsToExcel(client.getAllStudents(), dest); }
                    catch (Exception ex) { err = ex; return null; }
                }
                @Override protected void done() {
                    if (err != null) {
                        JOptionPane.showMessageDialog(parent, err.getMessage(), "Lỗi xuất Excel", JOptionPane.ERROR_MESSAGE);
                    } else {
                        try {
                            JOptionPane.showMessageDialog(parent, "Đã xuất Excel ra: " + get().getAbsolutePath());
                        } catch (Exception ignored) {}
                    }
                }
            }.execute();
        }
    }

    static void uploadSyllabus(Component parent, UDPClient client) {
        if (client == null || client.getCurrentUser() == null) return;
        JComboBox<String> cbCourse = new JComboBox<>(new String[]{"INT1339", "INT1434", "INT1319", "INT1358", "INT1408", "BAS1224", "SKD1102"});
        cbCourse.setEditable(true);
        JTextArea txtContent = new JTextArea(8, 36);
        txtContent.setLineWrap(true);
        txtContent.setWrapStyleWord(true);
        JPanel p = new JPanel(new BorderLayout(8, 8));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        top.add(new JLabel("Mã học phần:"));
        top.add(cbCourse);
        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(txtContent), BorderLayout.CENTER);
        if (JOptionPane.showConfirmDialog(parent, p, "Đăng Đề Cương Học Phần (Lưu SQL)", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            String course = String.valueOf(cbCourse.getSelectedItem()).trim().toUpperCase();
            new SwingWorker<String, Void>() {
                private Exception err;
                @Override protected String doInBackground() {
                    try { return client.uploadCourseMaterial(course, txtContent.getText()); }
                    catch (Exception ex) { err = ex; return null; }
                }
                @Override protected void done() {
                    if (err != null) {
                        JOptionPane.showMessageDialog(parent, err.getMessage(), "Lỗi đăng đề cương", JOptionPane.ERROR_MESSAGE);
                    } else {
                        try { JOptionPane.showMessageDialog(parent, get()); } catch (Exception ignored) {}
                    }
                }
            }.execute();
        }
    }

    static void showScholarshipAndWarningReport(Component parent, Frame owner, UDPClient client) {
        if (client == null || client.getCurrentUser() == null) return;
        new SwingWorker<List<StudentResult>, Void>() {
            private Exception err;
            @Override protected List<StudentResult> doInBackground() {
                try { return client.getAllStudents(); }
                catch (Exception ex) { err = ex; return null; }
            }
            @Override protected void done() {
                if (err != null) {
                    JOptionPane.showMessageDialog(parent, err.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                try { new ScholarshipWarningDialog(owner, get()).setVisible(true); }
                catch (Exception ignored) {}
            }
        }.execute();
    }

    static void deleteStudent(Component parent, UDPClient client, String id, Runnable onDeleted) {
        if (client == null || client.getCurrentUser() == null) return;
        if (id == null || id.isEmpty()) {
            JOptionPane.showMessageDialog(parent, "Vui lòng chọn sinh viên cần xóa!");
            return;
        }
        if (JOptionPane.showConfirmDialog(parent, "Xác nhận xóa hồ sơ sinh viên " + id + "?",
                "Xác nhận xóa", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        new SwingWorker<Boolean, Void>() {
            private Exception err;
            @Override protected Boolean doInBackground() {
                try { return client.deleteStudent(id); }
                catch (Exception ex) { err = ex; return false; }
            }
            @Override protected void done() {
                if (err != null) {
                    JOptionPane.showMessageDialog(parent, err.getMessage(), "Lỗi xóa", JOptionPane.ERROR_MESSAGE);
                } else if (onDeleted != null) {
                    onDeleted.run();
                }
            }
        }.execute();
    }
}
