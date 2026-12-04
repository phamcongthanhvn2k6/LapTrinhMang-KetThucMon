package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.ui.ModernTableHelper;
import com.qlsv.ui.UiTheme;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * ============================================================================
 * FILE: CreditRegistrationDialog.java
 * NGƯỜI PHỤ TRÁCH: Nguyễn Duy Quang Nhật (MSSV: N24DTCN119) - Thành viên Nòng cốt (20%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Hộp thoại Đăng ký Tín chỉ Học kỳ Mới cho phép Sinh viên chọn môn học và
 *      kiểm tra hạn mức tín chỉ theo quy chế học vụ trên Server.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - updateSummary(): Cộng dồn tổng số tín chỉ đã chọn và tạm tính học phí dự kiến.
 *    - submitRegistration(): Gửi REGISTER_CREDITS lên Server để kiểm tra ràng buộc tối thiểu 10 TC,
 *      trần 14 TC nếu CPA < 2.0 (cảnh báo học vụ) hoặc trần 22 TC bình thường.
 * ============================================================================
 */
public class CreditRegistrationDialog extends JDialog {

    private static final Object[][] COURSES = {
            {Boolean.TRUE, "INT1339", "Lập trình mạng (Network Programming)", 3},
            {Boolean.TRUE, "INT1434", "An toàn bảo mật hệ thống thông tin", 3},
            {Boolean.TRUE, "INT1319", "Hệ điều hành (Operating Systems)", 3},
            {Boolean.TRUE, "INT1358", "Cơ sở dữ liệu phân tán", 3},
            {Boolean.FALSE, "INT1408", "Trí tuệ nhân tạo ứng dụng", 3},
            {Boolean.FALSE, "BAS1224", "Tiếng Anh chuyên ngành CNTT", 2},
            {Boolean.FALSE, "SKD1102", "Kỹ năng làm việc nhóm & Thuyết trình", 2}
    };

    private final UDPClient client;
    private final String studentId;
    private final Runnable onRegistered;
    private DefaultTableModel model;
    private final JLabel lblSummary = new JLabel();

    public CreditRegistrationDialog(Frame owner, UDPClient client, String studentId, Runnable onRegistered) {
        super(owner, "ĐĂNG KÝ TÍN CHỈ HỌC KỲ — " + studentId, true);
        this.client = client;
        this.studentId = studentId;
        this.onRegistered = onRegistered;
        setSize(720, 460);
        setLocationRelativeTo(owner);
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(10, 10));
        ((JPanel) getContentPane()).setBackground(UiTheme.BG_CANVAS);
        ((JPanel) getContentPane()).setBorder(new EmptyBorder(10, 10, 10, 10));

        JPanel head = UiTheme.createCardPanel(10, 14);
        head.setLayout(new GridLayout(2, 1, 2, 2));
        JLabel t = new JLabel("CHỌN HỌC PHẦN ĐĂNG KÝ HỌC KỲ MỚI (" + studentId + ")");
        t.setFont(UiTheme.FONT_SUBTITLE);
        t.setForeground(UiTheme.PTIT_RED);
        JLabel s = new JLabel("Quy chế tín chỉ: Tối thiểu 10 TC, tối đa 22 TC (sinh viên đang cảnh báo học vụ tối đa 14 TC).");
        s.setFont(UiTheme.FONT_SMALL);
        s.setForeground(UiTheme.TEXT_MUTED);
        head.add(t);
        head.add(s);
        add(head, BorderLayout.NORTH);

        String[] cols = {"Chọn", "Mã HP", "Tên Học Phần", "Số Tín Chỉ"};
        model = new DefaultTableModel(cols, 0) {
            @Override public Class<?> getColumnClass(int col) {
                return col == 0 ? Boolean.class : (col == 3 ? Integer.class : String.class);
            }
            @Override public boolean isCellEditable(int row, int col) {
                return col == 0;
            }
        };
        for (Object[] row : COURSES) {
            model.addRow(row.clone());
        }
        model.addTableModelListener(e -> updateTotalLabel());

        JTable table = new JTable(model);
        ModernTableHelper.styleTable(table);
        ModernTableHelper.applySemanticRenderers(table, Set.of(1, 3), Set.of(3), Set.of(1), Set.of());
        table.getColumnModel().getColumn(0).setMaxWidth(65);
        table.getColumnModel().getColumn(1).setMaxWidth(100);
        table.getColumnModel().getColumn(3).setMaxWidth(95);

        JScrollPane sp = new JScrollPane(table);
        sp.getViewport().setBackground(Color.WHITE);
        sp.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER_SUBTLE, 1, true));
        add(sp, BorderLayout.CENTER);

        JPanel bottom = UiTheme.createCardPanel(10, 14);
        bottom.setLayout(new BorderLayout(10, 8));
        lblSummary.setFont(UiTheme.FONT_BODY_BOLD);
        bottom.add(lblSummary, BorderLayout.CENTER);

        JButton btnSubmit = UiTheme.primaryButton("XÁC NHẬN ĐĂNG KÝ TÍN CHỈ");
        btnSubmit.addActionListener(e -> submit());
        bottom.add(btnSubmit, BorderLayout.EAST);

        add(bottom, BorderLayout.SOUTH);
        updateTotalLabel();
    }

    private int calculateCredits(List<String> selectedCodes) {
        int sum = 0;
        for (int i = 0; i < model.getRowCount(); i++) {
            if (Boolean.TRUE.equals(model.getValueAt(i, 0))) {
                selectedCodes.add(String.valueOf(model.getValueAt(i, 1)));
                sum += (Integer) model.getValueAt(i, 3);
            }
        }
        return sum;
    }

    private void updateTotalLabel() {
        List<String> codes = new ArrayList<>();
        int sum = calculateCredits(codes);
        lblSummary.setText("Tổng tín chỉ đã chọn: " + sum + " TC (" + codes.size() + " học phần)");
        if (sum < 10 || sum > 22) {
            lblSummary.setForeground(UiTheme.DANGER);
        } else if (sum > 14) {
            lblSummary.setForeground(UiTheme.WARNING);
        } else {
            lblSummary.setForeground(UiTheme.SUCCESS);
        }
    }

    private void submit() {
        List<String> codes = new ArrayList<>();
        int totalCredits = calculateCredits(codes);
        String csv = String.join(",", codes);

        new SwingWorker<String, Void>() {
            private Exception err;
            @Override protected String doInBackground() {
                try { return client.registerSemesterCredits(studentId, totalCredits, csv); }
                catch (Exception ex) { err = ex; return null; }
            }
            @Override protected void done() {
                if (err != null) {
                    JOptionPane.showMessageDialog(CreditRegistrationDialog.this, err.getMessage(),
                            "Đăng ký tín chỉ bị từ chối", JOptionPane.WARNING_MESSAGE);
                    return;
                }
                try {
                    JOptionPane.showMessageDialog(CreditRegistrationDialog.this, get(), "Thành công", JOptionPane.INFORMATION_MESSAGE);
                    if (onRegistered != null) onRegistered.run();
                    dispose();
                } catch (Exception ignored) {}
            }
        }.execute();
    }
}
