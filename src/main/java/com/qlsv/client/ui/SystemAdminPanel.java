package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.database.dao.AuditDAO;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;
import java.util.function.Supplier;

/**
 * Tab 3: Cài Đặt & Quản Trị Hệ Thống (Thông tin Server/DB hiện hành, chuyển bước cấu hình lại,
 * Khóa/Mở sổ điểm, Phát thông báo Push và Tra cứu Nhật ký Thanh tra Audit Trail).
 */
public class SystemAdminPanel extends JPanel {

    private static final Color PTIT_RED = new Color(200, 16, 46);

    private final Supplier<UDPClient> clientSupplier;
    private final Runnable onSwitchServerStep1;
    private final Runnable onSwitchDbStep2;

    private final JLabel lblCurrentEndpoint = new JLabel("Server: Chưa kết nối");
    private final JLabel lblCurrentDb = new JLabel("CSDL SQL: Chưa kết nối");
    private final JTextField txtBroadcast = new JTextField(28);
    private DefaultTableModel auditModel;

    public SystemAdminPanel(Supplier<UDPClient> clientSupplier,
                            Runnable onSwitchServerStep1,
                            Runnable onSwitchDbStep2) {
        this.clientSupplier = clientSupplier;
        this.onSwitchServerStep1 = onSwitchServerStep1;
        this.onSwitchDbStep2 = onSwitchDbStep2;
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(10, 10));
        setBackground(new Color(246, 248, 252));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JPanel topGrid = new JPanel(new GridLayout(1, 2, 10, 0));
        topGrid.setOpaque(false);

        JPanel connCard = new JPanel(new GridBagLayout());
        connCard.setBackground(Color.WHITE);
        connCard.setBorder(BorderFactory.createTitledBorder("1. Trạng Thái Kết Nối Mạng & CSDL (Đề tài 12)"));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 8, 6, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 2; gbc.weightx = 1.0;
        lblCurrentEndpoint.setFont(new Font("Segoe UI", Font.BOLD, 13));
        connCard.add(lblCurrentEndpoint, gbc);

        gbc.gridy = 1;
        lblCurrentDb.setFont(new Font("Segoe UI", Font.BOLD, 13));
        connCard.add(lblCurrentDb, gbc);

        gbc.gridy = 2; gbc.gridwidth = 1;
        JButton btnReStep1 = new JButton("Đổi Địa Chỉ / Cổng Server (Bước 1)");
        btnReStep1.addActionListener(e -> { if (onSwitchServerStep1 != null) onSwitchServerStep1.run(); });
        connCard.add(btnReStep1, gbc);

        gbc.gridx = 1;
        JButton btnReStep2 = new JButton("Đổi Cấu Hình SQL (Bước 2)");
        btnReStep2.addActionListener(e -> { if (onSwitchDbStep2 != null) onSwitchDbStep2.run(); });
        connCard.add(btnReStep2, gbc);

        JPanel adminCard = new JPanel(new GridBagLayout());
        adminCard.setBackground(Color.WHITE);
        adminCard.setBorder(BorderFactory.createTitledBorder("2. Quản Trị Đào Tạo & Thông Báo (Admin / Giảng viên)"));
        GridBagConstraints agbc = new GridBagConstraints();
        agbc.insets = new Insets(6, 8, 6, 8);
        agbc.fill = GridBagConstraints.HORIZONTAL;

        agbc.gridx = 0; agbc.gridy = 0;
        JButton btnLock = new JButton("Khóa Sổ Điểm");
        btnLock.setBackground(PTIT_RED);
        btnLock.setForeground(Color.WHITE);
        btnLock.setFocusPainted(false);
        btnLock.addActionListener(e -> toggleGradeLock(true));
        adminCard.add(btnLock, agbc);

        agbc.gridx = 1;
        JButton btnUnlock = new JButton("Mở Khóa Sổ Điểm");
        btnUnlock.setBackground(new Color(25, 135, 84));
        btnUnlock.setForeground(Color.WHITE);
        btnUnlock.setFocusPainted(false);
        btnUnlock.addActionListener(e -> toggleGradeLock(false));
        adminCard.add(btnUnlock, agbc);

        agbc.gridx = 0; agbc.gridy = 1; agbc.gridwidth = 2; agbc.weightx = 1.0;
        adminCard.add(txtBroadcast, agbc);

        agbc.gridy = 2; agbc.gridwidth = 1;
        JButton btnSendBroadcast = new JButton("Phát Thông Báo Server-Push");
        btnSendBroadcast.setBackground(new Color(13, 110, 253));
        btnSendBroadcast.setForeground(Color.WHITE);
        btnSendBroadcast.setFocusPainted(false);
        btnSendBroadcast.addActionListener(e -> sendBroadcast());
        adminCard.add(btnSendBroadcast, agbc);

        agbc.gridx = 1;
        JButton btnLoadAudit = new JButton("Tải Nhật Ký Thanh Tra (SQL)");
        btnLoadAudit.addActionListener(e -> loadAuditLogs());
        adminCard.add(btnLoadAudit, agbc);

        topGrid.add(connCard);
        topGrid.add(adminCard);
        add(topGrid, BorderLayout.NORTH);

        auditModel = new DefaultTableModel(new String[]{"ID", "Tài khoản", "Hành động", "Chi tiết", "IP", "Thời gian"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable tblAudit = new JTable(auditModel);
        tblAudit.setRowHeight(24);
        JScrollPane sp = new JScrollPane(tblAudit);
        sp.setBorder(BorderFactory.createTitledBorder("Nhật Ký Thanh Tra Hệ Thống (LichSuAudit)"));
        add(sp, BorderLayout.CENTER);
    }

    public void updateConnectionInfo() {
        UDPClient c = clientSupplier.get();
        if (c == null) {
            lblCurrentEndpoint.setText("Server UDP: Chưa kết nối");
            lblCurrentDb.setText("CSDL SQL: Chưa kết nối");
            return;
        }
        lblCurrentEndpoint.setText(String.format("Server UDP: %s:%d (RTT: %d ms)",
                c.getServerHost(), c.getServerPort(), c.getLastRttMs()));
        lblCurrentDb.setText("CSDL SQL: " + (c.isServerDbConnected() ? c.getServerDbSummary() : "Chưa kết nối"));
    }

    private void toggleGradeLock(boolean lock) {
        UDPClient c = clientSupplier.get();
        if (c == null || c.getCurrentUser() == null) {
            JOptionPane.showMessageDialog(this, "Vui lòng đăng nhập quyền Giảng viên/Admin trước!");
            return;
        }
        new SwingWorker<Boolean, Void>() {
            private Exception err;
            @Override protected Boolean doInBackground() {
                try { return c.toggleGradeLock(lock); }
                catch (Exception ex) { err = ex; return null; }
            }
            @Override protected void done() {
                if (err != null) {
                    JOptionPane.showMessageDialog(SystemAdminPanel.this, err.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                } else {
                    JOptionPane.showMessageDialog(SystemAdminPanel.this,
                            lock ? "Đã KHÓA sổ điểm học kỳ." : "Đã MỞ KHÓA sổ điểm học kỳ.");
                }
            }
        }.execute();
    }

    private void sendBroadcast() {
        UDPClient c = clientSupplier.get();
        if (c == null || c.getCurrentUser() == null) return;
        String text = txtBroadcast.getText().trim();
        if (text.isEmpty()) return;
        new SwingWorker<Void, Void>() {
            private Exception err;
            @Override protected Void doInBackground() {
                try { c.broadcastAnnouncement(text); }
                catch (Exception ex) { err = ex; }
                return null;
            }
            @Override protected void done() {
                if (err != null) {
                    JOptionPane.showMessageDialog(SystemAdminPanel.this, err.getMessage(), "Lỗi phát thông báo", JOptionPane.ERROR_MESSAGE);
                } else {
                    txtBroadcast.setText("");
                    JOptionPane.showMessageDialog(SystemAdminPanel.this, "Đã phát thông báo tới toàn bộ Client trực tuyến!");
                }
            }
        }.execute();
    }

    private void loadAuditLogs() {
        UDPClient c = clientSupplier.get();
        if (c == null || c.getCurrentUser() == null) {
            JOptionPane.showMessageDialog(this, "Vui lòng đăng nhập quyền Giảng viên/Admin để xem Nhật ký Thanh tra!");
            return;
        }
        new SwingWorker<List<AuditDAO.AuditEntry>, Void>() {
            private Exception err;
            @Override protected List<AuditDAO.AuditEntry> doInBackground() {
                try { return c.getAuditLogs(50); }
                catch (Exception ex) { err = ex; return null; }
            }
            @Override protected void done() {
                if (err != null) {
                    JOptionPane.showMessageDialog(SystemAdminPanel.this, err.getMessage(), "Lỗi tải Audit", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                try {
                    auditModel.setRowCount(0);
                    List<AuditDAO.AuditEntry> entries = get();
                    if (entries != null) {
                        for (AuditDAO.AuditEntry a : entries) {
                            auditModel.addRow(new Object[]{a.id, a.username, a.action, a.details, a.ipAddress, a.timestamp});
                        }
                    }
                } catch (Exception ignored) {}
            }
        }.execute();
    }
}
