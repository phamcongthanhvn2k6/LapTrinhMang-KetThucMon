package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.model.GradeAppeal;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

/**
 * Hộp thoại xử lý Đơn Phúc Khảo 2 Chiều (Giảng viên / Admin duyệt hoặc từ chối; lưu SQL bền vững).
 */
public class AppealsDialog extends JDialog {

    private static final Color PTIT_RED = new Color(200, 16, 46);

    private final UDPClient client;
    private final Runnable onResolved;
    private DefaultTableModel model;
    private JTable table;
    private JTextField txtNewProc = new JTextField("8.0", 5);
    private JTextField txtNewExam = new JTextField("8.5", 5);
    private JTextField txtNote = new JTextField("Đã rà soát lại bài thi và cập nhật điểm.", 24);

    public AppealsDialog(Frame owner, UDPClient client, Runnable onResolved) {
        super(owner, "XỬ LÝ ĐƠN PHÚC KHẢO ĐIỂM HỌC PHẦN (LƯU BỀN VỮNG SQL)", true);
        this.client = client;
        this.onResolved = onResolved;
        setSize(880, 500);
        setLocationRelativeTo(owner);
        initUI();
        loadAppeals();
    }

    private void initUI() {
        setLayout(new BorderLayout(10, 10));
        String[] cols = {"ID", "Mã SV", "Mã HP", "Lý do phúc khảo", "Trạng thái", "Ghi chú GV", "Thời gian"};
        model = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(model);
        table.setRowHeight(28);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel actionPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        actionPanel.setBorder(BorderFactory.createTitledBorder("Phê duyệt đơn phúc khảo đang chọn"));
        actionPanel.add(new JLabel("QT mới:"));
        actionPanel.add(txtNewProc);
        actionPanel.add(new JLabel("Thi mới:"));
        actionPanel.add(txtNewExam);
        actionPanel.add(new JLabel("Ghi chú:"));
        actionPanel.add(txtNote);

        JButton btnApprove = new JButton("DUYỆT & NÂNG ĐIỂM");
        btnApprove.setBackground(new Color(25, 135, 84));
        btnApprove.setForeground(Color.WHITE);
        btnApprove.setFocusPainted(false);
        btnApprove.addActionListener(e -> resolve(true));

        JButton btnReject = new JButton("TỪ CHỐI ĐƠN");
        btnReject.setBackground(PTIT_RED);
        btnReject.setForeground(Color.WHITE);
        btnReject.setFocusPainted(false);
        btnReject.addActionListener(e -> resolve(false));

        actionPanel.add(btnApprove);
        actionPanel.add(btnReject);
        add(actionPanel, BorderLayout.SOUTH);
    }

    private void loadAppeals() {
        new SwingWorker<List<GradeAppeal>, Void>() {
            private Exception err;
            @Override protected List<GradeAppeal> doInBackground() {
                try { return client.getGradeAppeals(); }
                catch (Exception ex) { err = ex; return null; }
            }
            @Override protected void done() {
                if (err != null) {
                    JOptionPane.showMessageDialog(AppealsDialog.this, err.getMessage(), "Lỗi tải đơn phúc khảo", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                try { render(get()); } catch (Exception ignored) {}
            }
        }.execute();
    }

    private void resolve(boolean approved) {
        int r = table.getSelectedRow();
        if (r < 0) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn một đơn phúc khảo trong bảng!");
            return;
        }
        int appealId = Integer.parseInt(String.valueOf(model.getValueAt(r, 0)));
        double newProc = 0, newExam = 0;
        if (approved) {
            try {
                newProc = Double.parseDouble(txtNewProc.getText().trim().replace(',', '.'));
                newExam = Double.parseDouble(txtNewExam.getText().trim().replace(',', '.'));
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Điểm phúc khảo mới phải là số hợp lệ!", "Lỗi", JOptionPane.WARNING_MESSAGE);
                return;
            }
        }
        String note = txtNote.getText().trim();

        double finalProc = newProc;
        double finalExam = newExam;
        new SwingWorker<List<GradeAppeal>, Void>() {
            private Exception err;
            @Override protected List<GradeAppeal> doInBackground() {
                try { return client.resolveGradeAppeal(appealId, approved, finalProc, finalExam, note); }
                catch (Exception ex) { err = ex; return null; }
            }
            @Override protected void done() {
                if (err != null) {
                    JOptionPane.showMessageDialog(AppealsDialog.this, err.getMessage(), "Lỗi xử lý", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                try {
                    render(get());
                    if (onResolved != null) onResolved.run();
                    JOptionPane.showMessageDialog(AppealsDialog.this, approved ? "Đã duyệt và nâng điểm thành công!" : "Đã từ chối đơn phúc khảo.");
                } catch (Exception ignored) {}
            }
        }.execute();
    }

    private void render(List<GradeAppeal> list) {
        model.setRowCount(0);
        if (list == null) return;
        for (GradeAppeal a : list) {
            model.addRow(new Object[]{
                    a.getAppealId(), a.getStudentId(), a.getCourseCode(),
                    a.getReason(), a.getStatus(), a.getTeacherNote(), a.getTimestamp()
            });
        }
    }
}
