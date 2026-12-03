package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.model.GradeAppeal;
import com.qlsv.ui.ModernTableHelper;
import com.qlsv.ui.UiTheme;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;
import java.util.Set;

/**
 * Các hộp thoại phụ của Cổng Sinh Viên (Xem danh sách phúc khảo & Tải đề cương RUDP phân mảnh).
 */
final class StudentPortalDialogs {

    private StudentPortalDialogs() {
    }

    static void showMyAppeals(Component parent, Frame owner, UDPClient client) {
        new SwingWorker<List<GradeAppeal>, Void>() {
            private Exception err;
            @Override protected List<GradeAppeal> doInBackground() {
                try { return client.getGradeAppeals(); }
                catch (Exception ex) { err = ex; return null; }
            }
            @Override protected void done() {
                if (err != null) {
                    JOptionPane.showMessageDialog(parent, err.getMessage(), "Lỗi tải đơn phúc khảo", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                try {
                    List<GradeAppeal> list = get();
                    DefaultTableModel m = new DefaultTableModel(
                            new String[]{"ID", "Mã SV", "Mã HP", "Lý do", "Trạng thái", "Phản hồi GV", "Thời gian"}, 0) {
                        @Override public boolean isCellEditable(int r, int c) { return false; }
                    };
                    if (list != null) {
                        for (GradeAppeal a : list) {
                            m.addRow(new Object[]{a.getAppealId(), a.getStudentId(), a.getCourseCode(),
                                    a.getReason(), a.getStatus(), a.getTeacherNote(), a.getTimestamp()});
                        }
                    }
                    JDialog dlg = new JDialog(owner, "THEO DÕI TRẠNG THÁI ĐƠN PHÚC KHẢO", true);
                    dlg.setSize(860, 420);
                    dlg.setLocationRelativeTo(parent);
                    JTable tbl = new JTable(m);
                    ModernTableHelper.styleTable(tbl);
                    ModernTableHelper.applyColumnWidths(tbl, 45, 75, 80, 220, 95, 200, 130);
                    ModernTableHelper.applySemanticRenderers(tbl, Set.of(0, 1, 2, 4), Set.of(), Set.of(0, 2, 6), Set.of(4));
                    dlg.add(new JScrollPane(tbl));
                    dlg.setVisible(true);
                } catch (Exception ignored) {}
            }
        }.execute();
    }

    static void downloadSyllabusChunked(Component parent, Frame owner, UDPClient client, String[] courseChoices) {
        JComboBox<String> cbCourse = new JComboBox<>(courseChoices);
        cbCourse.setEditable(true);
        JPanel prompt = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        prompt.add(new JLabel("Chọn hoặc nhập Mã Học Phần:"));
        prompt.add(cbCourse);
        if (JOptionPane.showConfirmDialog(parent, prompt, "Tải Đề Cương Học Phần (RUDP)", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return;
        }
        String course = String.valueOf(cbCourse.getSelectedItem()).trim().toUpperCase();
        if (course.isEmpty()) return;

        JDialog dlg = new JDialog(owner, "Đang tải đề cương phân mảnh RUDP...", false);
        JProgressBar bar = new JProgressBar(0, 100);
        bar.setStringPainted(true);
        dlg.setLayout(new BorderLayout(8, 8));
        ((JPanel) dlg.getContentPane()).setBorder(new EmptyBorder(12, 16, 12, 16));
        dlg.add(bar, BorderLayout.CENTER);
        dlg.setSize(380, 95);
        dlg.setLocationRelativeTo(parent);
        dlg.setVisible(true);

        new SwingWorker<String, Integer>() {
            private Exception err;
            @Override protected String doInBackground() {
                try {
                    return client.downloadCourseMaterialChunked(course, (idx, total, msg) -> {
                        int pct = total > 0 ? (int) ((idx * 100.0) / total) : 100;
                        publish(pct);
                    });
                } catch (Exception ex) {
                    err = ex;
                    return null;
                }
            }
            @Override protected void process(List<Integer> chunks) {
                if (!chunks.isEmpty()) bar.setValue(chunks.get(chunks.size() - 1));
            }
            @Override protected void done() {
                dlg.dispose();
                if (err != null) {
                    JOptionPane.showMessageDialog(parent, err.getMessage(), "Lỗi tải đề cương", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                try {
                    JTextArea area = new JTextArea(get(), 18, 60);
                    area.setEditable(false);
                    area.setFont(UiTheme.FONT_BODY);
                    area.setLineWrap(true);
                    area.setWrapStyleWord(true);
                    JOptionPane.showMessageDialog(parent, new JScrollPane(area),
                            "Đề cương học phần " + course, JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ignored) {}
            }
        }.execute();
    }
}
