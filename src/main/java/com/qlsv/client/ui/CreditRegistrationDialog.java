package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Hộp thoại Đăng ký Tín chỉ Học kỳ (kiểm tra hạn mức 10–14/22 tín chỉ tại Server).
 */
public class CreditRegistrationDialog extends JDialog {

    private static final Color PTIT_RED = new Color(200, 16, 46);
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
    private JLabel lblSummary = new JLabel();

    public CreditRegistrationDialog(Frame owner, UDPClient client, String studentId, Runnable onRegistered) {
        super(owner, "ĐĂNG KÝ TÍN CHỈ HỌC KỲ - " + studentId, true);
        this.client = client;
        this.studentId = studentId;
        this.onRegistered = onRegistered;
        setSize(680, 420);
        setLocationRelativeTo(owner);
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(10, 10));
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
        table.setRowHeight(28);
        table.getColumnModel().getColumn(0).setMaxWidth(60);
        table.getColumnModel().getColumn(1).setMaxWidth(100);
        table.getColumnModel().getColumn(3).setMaxWidth(90);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(10, 8));
        bottom.setBorder(BorderFactory.createEmptyBorder(8, 12, 10, 12));
        lblSummary.setFont(new Font("Segoe UI", Font.BOLD, 13));
        bottom.add(lblSummary, BorderLayout.CENTER);

        JButton btnSubmit = new JButton("XÁC NHẬN ĐĂNG KÝ TÍN CHỈ");
        btnSubmit.setBackground(PTIT_RED);
        btnSubmit.setForeground(Color.WHITE);
        btnSubmit.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnSubmit.setFocusPainted(false);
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
        lblSummary.setText("Tổng tín chỉ đã chọn: " + sum + " TC (" + codes.size() + " học phần). "
                + "(Hạn mức tối đa: 22 TC; cảnh báo học vụ tối đa 14 TC)");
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
