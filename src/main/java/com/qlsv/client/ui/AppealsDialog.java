package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.model.GradeAppeal;
import com.qlsv.ui.ModernTableHelper;
import com.qlsv.ui.UiTheme;
import com.qlsv.ui.WrapLayout;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;
import java.util.Set;

/**
 * ============================================================================
 * FILE: AppealsDialog.java
 * NGƯỜI PHỤ TRÁCH: Nguyễn Duy Quang Nhật (MSSV: N24DTCN119) - Thành viên Nòng cốt (20%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Hộp thoại Xét Duyệt Đơn Phúc Khảo Điểm Học Phần 2 Chiều dành cho Giảng viên / Admin.
 *    - Lấy danh sách đơn từ bảng SQL PhucKhaoDiem, cho phép Phê duyệt & Tự động cập nhật điểm
 *      mới hoặc Từ chối kèm ghi chú phản hồi; đồng bộ tức thời qua UDP Server-Push.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - loadAppeals(): Gửi GET_GRADE_APPEALS lấy toàn bộ đơn phúc khảo trên Server.
 *    - resolveSelected(boolean approved): Gửi RESOLVE_GRADE_APPEAL kèm điểm Quá trình / Thi mới
 *      và nhận xét của Giảng viên xuống Server.
 * ============================================================================
 */
public class AppealsDialog extends JDialog {

    private final UDPClient client;
    private final Runnable onResolved;
    private DefaultTableModel model;
    private JTable table;
    private final JTextField txtNewProc = new JTextField("8.0", 5);
    private final JTextField txtNewExam = new JTextField("8.5", 5);
    private final JTextField txtNote = new JTextField("Đã rà soát lại bài thi và cập nhật điểm.", 24);
    private final JLabel lblSelectedInfo = new JLabel("Chọn 1 đơn phúc khảo trong bảng để xử lý...");

    public AppealsDialog(Frame owner, UDPClient client, Runnable onResolved) {
        super(owner, "XỬ LÝ ĐƠN PHÚC KHẢO ĐIỂM HỌC PHẦN (SQL)", true);
        this.client = client;
        this.onResolved = onResolved;
        setSize(920, 520);
        setLocationRelativeTo(owner);
        initUI();
        loadAppeals();
    }

    private void initUI() {
        setLayout(new BorderLayout(10, 10));
        ((JPanel) getContentPane()).setBackground(UiTheme.BG_CANVAS);
        ((JPanel) getContentPane()).setBorder(new EmptyBorder(10, 10, 10, 10));

        String[] cols = {"ID", "Mã SV", "Mã HP", "Lý do phúc khảo", "Trạng thái", "Ghi chú GV", "Thời gian"};
        model = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(model);
        ModernTableHelper.styleTable(table);
        ModernTableHelper.applyColumnWidths(table, 45, 75, 80, 230, 95, 220, 130);
        ModernTableHelper.applySemanticRenderers(table, Set.of(0, 1, 2, 4), Set.of(), Set.of(0, 2, 6), Set.of(4));
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && table.getSelectedRow() >= 0) {
                int r = table.getSelectedRow();
                lblSelectedInfo.setText(String.format("Đơn #%s — SV %s (%s) [%s]",
                        model.getValueAt(r, 0), model.getValueAt(r, 1), model.getValueAt(r, 2), model.getValueAt(r, 4)));
            }
        });

        JScrollPane sp = new JScrollPane(table);
        sp.getViewport().setBackground(Color.WHITE);
        sp.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER_SUBTLE, 1, true));
        add(sp, BorderLayout.CENTER);

        JPanel actionCard = UiTheme.createCardPanel(8, 12);
        actionCard.setLayout(new BorderLayout(6, 6));
        actionCard.setBorder(UiTheme.createTitledCardBorder("Phê duyệt đơn phúc khảo đang chọn", UiTheme.PTIT_RED));

        lblSelectedInfo.setFont(UiTheme.FONT_SMALL_BOLD);
        lblSelectedInfo.setForeground(UiTheme.INFO);
        actionCard.add(lblSelectedInfo, BorderLayout.NORTH);

        JPanel actionPanel = new JPanel(new WrapLayout(FlowLayout.LEFT, 8, 4));
        actionPanel.setOpaque(false);
        UiTheme.styleField(txtNewProc, "0–10");
        UiTheme.styleField(txtNewExam, "0–10");
        UiTheme.styleField(txtNote, "Ghi chú phản hồi cho sinh viên");

        actionPanel.add(new JLabel("QT mới:"));
        actionPanel.add(txtNewProc);
        actionPanel.add(new JLabel("Thi mới:"));
        actionPanel.add(txtNewExam);
        actionPanel.add(new JLabel("Ghi chú:"));
        actionPanel.add(txtNote);

        JButton btnApprove = UiTheme.successButton("DUYỆT & NÂNG ĐIỂM");
        btnApprove.addActionListener(e -> resolve(true));
        JButton btnReject = UiTheme.dangerButton("TỪ CHỐI ĐƠN");
        btnReject.addActionListener(e -> resolve(false));
        actionPanel.add(btnApprove);
        actionPanel.add(btnReject);

        actionCard.add(actionPanel, BorderLayout.CENTER);
        add(actionCard, BorderLayout.SOUTH);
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
