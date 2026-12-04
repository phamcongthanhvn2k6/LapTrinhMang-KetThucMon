package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.model.CourseGrade;
import com.qlsv.model.StudentTranscript;
import com.qlsv.ui.ModernTableHelper;
import com.qlsv.ui.UiTheme;
import com.qlsv.ui.WrapLayout;
import com.qlsv.util.ExcelExporter;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.File;
import java.util.Set;

/**
 * ============================================================================
 * FILE: TranscriptDialog.java
 * NGƯỜI PHỤ TRÁCH: Cao Thành Long (MSSV: N24DTCN050) - Thành viên (12%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Hộp thoại hiển thị Phiếu Báo Điểm Chi Tiết Tín Chỉ đa học phần (bảng BangDiem),
 *      tách bạch rõ ràng với bảng điểm 3 môn Toán-Văn-Anh ở bảng chính SinhVien.
 *    - Cho phép Giảng viên chấm/cập nhật điểm Quá trình (30%) & Thi (70%) từng môn học phần
 *      và hỗ trợ xuất Phiếu điểm cá nhân ra Excel .xlsx.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - loadTranscriptAsync(): Gửi GET_TRANSCRIPT qua RUDP tải danh sách môn và GPA hệ 4 tích lũy.
 *    - saveSelectedCourseGrade(): Gửi UPDATE_COURSE_GRADE cập nhật điểm riêng môn đang chọn.
 *    - renderTranscript(): Hiển thị bảng điểm cùng Điểm chữ (A+..F) và Thang 4.0.
 * ============================================================================
 */
public class TranscriptDialog extends JDialog {

    private final UDPClient client;
    private final String studentId;
    private final boolean canEdit;
    private final Runnable onUpdated;

    private StudentTranscript transcript;
    private JLabel lblHeaderInfo;
    private DefaultTableModel model;
    private JTable table;
    private final JTextField txtProcScore = new JTextField(6);
    private final JTextField txtExamScore = new JTextField(6);
    private final JLabel lblSelectedCourse = new JLabel("Chọn 1 học phần để sửa điểm...");

    public TranscriptDialog(Frame owner, UDPClient client, String studentId, boolean canEdit, Runnable onUpdated) {
        super(owner, "PHIẾU ĐIỂM HỌC TẬP TÍN CHỈ CHI TIẾT — " + studentId, true);
        this.client = client;
        this.studentId = studentId;
        this.canEdit = canEdit;
        this.onUpdated = onUpdated;
        setSize(900, 560);
        setLocationRelativeTo(owner);
        initUI();
        loadTranscript();
    }

    private void initUI() {
        setLayout(new BorderLayout(10, 10));
        ((JPanel) getContentPane()).setBackground(UiTheme.BG_CANVAS);
        ((JPanel) getContentPane()).setBorder(new EmptyBorder(10, 10, 10, 10));

        JPanel top = UiTheme.createCardPanel(10, 14);
        top.setLayout(new BorderLayout(10, 4));
        lblHeaderInfo = new JLabel("Đang tải bảng điểm của " + studentId + "...");
        lblHeaderInfo.setFont(UiTheme.FONT_SUBTITLE);
        lblHeaderInfo.setForeground(UiTheme.PTIT_RED);
        top.add(lblHeaderInfo, BorderLayout.CENTER);

        JButton btnExport = UiTheme.successButton("Xuất Phiếu Điểm Excel");
        btnExport.addActionListener(e -> exportExcel());
        top.add(btnExport, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);

        String[] cols = {"Mã HP", "Tên Học Phần", "TC", "Quá trình", "Thi CK", "Tổng kết", "Điểm chữ", "Hệ 4", "Kết quả"};
        model = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(model);
        ModernTableHelper.styleTable(table);
        ModernTableHelper.applyColumnWidths(table, 85, 250, 45, 80, 75, 80, 80, 65, 95);
        ModernTableHelper.applySemanticRenderers(table, Set.of(0, 2, 3, 4, 5, 6, 7, 8), Set.of(5), Set.of(0), Set.of(6, 8));
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && table.getSelectedRow() >= 0) {
                int r = table.getSelectedRow();
                lblSelectedCourse.setText(model.getValueAt(r, 0) + " — " + model.getValueAt(r, 1));
                txtProcScore.setText(String.valueOf(model.getValueAt(r, 3)));
                txtExamScore.setText(String.valueOf(model.getValueAt(r, 4)));
            }
        });

        JScrollPane sp = new JScrollPane(table);
        sp.getViewport().setBackground(Color.WHITE);
        sp.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER_SUBTLE, 1, true));
        add(sp, BorderLayout.CENTER);

        if (canEdit) {
            JPanel editBar = UiTheme.createCardPanel(8, 12);
            editBar.setLayout(new WrapLayout(FlowLayout.LEFT, 8, 4));
            editBar.setBorder(UiTheme.createTitledCardBorder("Cập nhật điểm học phần tín chỉ (Giảng viên / Admin)", UiTheme.SLATE_BTN));

            lblSelectedCourse.setFont(UiTheme.FONT_SMALL_BOLD);
            lblSelectedCourse.setForeground(UiTheme.INFO);
            UiTheme.styleField(txtProcScore, "0–10");
            UiTheme.styleField(txtExamScore, "0–10");
            txtExamScore.addActionListener(e -> saveCourseGrade());

            editBar.add(lblSelectedCourse);
            editBar.add(new JLabel("Quá trình:"));
            editBar.add(txtProcScore);
            editBar.add(new JLabel("Thi CK:"));
            editBar.add(txtExamScore);

            JButton btnSave = UiTheme.primaryButton("LƯU ĐIỂM HỌC PHẦN");
            btnSave.addActionListener(e -> saveCourseGrade());
            editBar.add(btnSave);
            add(editBar, BorderLayout.SOUTH);
        }
    }

    private void loadTranscript() {
        new SwingWorker<StudentTranscript, Void>() {
            private Exception err;
            @Override protected StudentTranscript doInBackground() {
                try { return client.getDetailedTranscript(studentId); }
                catch (Exception ex) { err = ex; return null; }
            }
            @Override protected void done() {
                if (err != null) {
                    lblHeaderInfo.setText("Lỗi tải bảng điểm: " + err.getMessage());
                    return;
                }
                try { renderTranscript(get()); } catch (Exception ignored) {}
            }
        }.execute();
    }

    private void renderTranscript(StudentTranscript t) {
        this.transcript = t;
        model.setRowCount(0);
        if (t == null) {
            lblHeaderInfo.setText("Không có dữ liệu bảng điểm.");
            return;
        }
        lblHeaderInfo.setText(String.format("%s (%s)  •  CPA Hệ 10: %.2f  •  CPA Hệ 4: %.2f  •  Tín chỉ đạt: %d/%d  •  %s",
                t.getFullName(), t.getStudentId(), t.getCumulativeGpa10(), t.getCumulativeGpa4(),
                t.getTotalCredits(), t.getRegisteredCredits(), t.getAcademicRank()));
        for (CourseGrade g : t.getGrades()) {
            model.addRow(new Object[]{
                    g.getCourseCode(),
                    g.getCourseName(),
                    g.getCredits(),
                    g.getScoreProcess(),
                    g.getScoreExam(),
                    g.getTotalScore(),
                    g.getLetterGrade(),
                    g.getGpa4(),
                    g.isPassed() ? "Đạt" : "Học lại"
            });
        }
    }

    private void saveCourseGrade() {
        int r = table.getSelectedRow();
        if (r < 0) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn 1 học phần trong bảng!", "Chưa chọn môn", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String courseCode = String.valueOf(model.getValueAt(r, 0));
        double proc, exam;
        try {
            proc = Double.parseDouble(txtProcScore.getText().trim().replace(',', '.'));
            exam = Double.parseDouble(txtExamScore.getText().trim().replace(',', '.'));
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Điểm quá trình và Điểm thi phải là số hợp lệ (0–10)!", "Lỗi nhập liệu", JOptionPane.WARNING_MESSAGE);
            return;
        }

        new SwingWorker<StudentTranscript, Void>() {
            private Exception err;
            @Override protected StudentTranscript doInBackground() {
                try { return client.updateCourseGrade(studentId, courseCode, proc, exam); }
                catch (Exception ex) { err = ex; return null; }
            }
            @Override protected void done() {
                if (err != null) {
                    JOptionPane.showMessageDialog(TranscriptDialog.this, err.getMessage(), "Lỗi cập nhật điểm", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                try {
                    renderTranscript(get());
                    if (onUpdated != null) onUpdated.run();
                    JOptionPane.showMessageDialog(TranscriptDialog.this, "Đã lưu điểm học phần " + courseCode + " thành công!");
                } catch (Exception ignored) {}
            }
        }.execute();
    }

    private void exportExcel() {
        if (transcript == null) return;
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File("PhieuDiem_" + studentId + ".xlsx"));
        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                File saved = ExcelExporter.exportTranscriptToExcel(transcript, fc.getSelectedFile());
                JOptionPane.showMessageDialog(this, "Đã xuất phiếu điểm ra: " + saved.getAbsolutePath());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Lỗi xuất Excel: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        }
    }
}
