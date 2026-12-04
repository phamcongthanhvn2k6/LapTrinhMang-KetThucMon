package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.database.dao.AuditDAO;
import com.qlsv.ui.ModernTableHelper;
import com.qlsv.ui.UiTheme;
import com.qlsv.ui.WrapLayout;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * ============================================================================
 * FILE: SystemAdminPanel.java
 * NGƯỜI PHỤ TRÁCH: Hồ Quốc Khải (MSSV: N24DTCN042) - Thành viên (12%)
 *   + Đồng phối hợp Nguyễn Duy Quang Nhật (N24DTCN119 - 20%): Bảng Audit Log.
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Tab 3 trên ClientGUI: Trung tâm Cài Đặt & Quản Trị Hệ Thống dành cho Admin/Giảng viên.
 *    - Hiển thị thông số kết nối UDP Server & SQL DB hiện hành, cho phép quay lại Bước 1/Bước 2
 *      để chuyển đổi Server hoặc SQL Server nóng, phát thông báo toàn trường & xem Audit Log.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - updateConnectionSummary(): Cập nhật Endpoint RUDP và Chuỗi kết nối SQL hiện hành.
 *    - sendBroadcastAsync(): Gửi gói BROADCAST_ANNOUNCEMENT phát thông báo tới toàn bộ Client.
 *    - refreshAuditLogs(): Tải 50 bản ghi Nhật ký Thanh tra gần nhất từ Server.
 * ============================================================================
 */
public class SystemAdminPanel extends JPanel {

    private final Supplier<UDPClient> clientSupplier;
    private final Runnable onSwitchServerStep1;
    private final Runnable onSwitchDbStep2;

    private final JLabel lblCurrentEndpoint = new JLabel("Server: Chưa kết nối");
    private final JLabel lblCurrentDb = new JLabel("CSDL SQL: Chưa kết nối");
    private final JTextField txtBroadcast = new JTextField(24);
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
        setBackground(UiTheme.BG_CANVAS);
        setBorder(new EmptyBorder(12, 12, 12, 12));

        JPanel topGrid = new JPanel(new GridLayout(1, 2, 10, 10));
        topGrid.setOpaque(false);

        JPanel connCard = UiTheme.createCardPanel(10, 14);
        connCard.setLayout(new GridBagLayout());
        connCard.setBorder(UiTheme.createTitledCardBorder("1. Trạng Thái Kết Nối Mạng & CSDL (Đề tài 12)", UiTheme.PTIT_RED));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 6, 5, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 2; gbc.weightx = 1.0;
        lblCurrentEndpoint.setFont(UiTheme.FONT_BODY_BOLD);
        connCard.add(lblCurrentEndpoint, gbc);

        gbc.gridy = 1;
        lblCurrentDb.setFont(UiTheme.FONT_BODY_BOLD);
        connCard.add(lblCurrentDb, gbc);

        JPanel stepSwitchBtns = new JPanel(new WrapLayout(FlowLayout.LEFT, 8, 2));
        stepSwitchBtns.setOpaque(false);
        JButton btnReStep1 = UiTheme.outlineButton("Đổi Server UDP (Bước 1)");
        btnReStep1.addActionListener(e -> { if (onSwitchServerStep1 != null) onSwitchServerStep1.run(); });
        JButton btnReStep2 = UiTheme.outlineButton("Đổi Cấu Hình SQL (Bước 2)");
        btnReStep2.addActionListener(e -> { if (onSwitchDbStep2 != null) onSwitchDbStep2.run(); });
        stepSwitchBtns.add(btnReStep1);
        stepSwitchBtns.add(btnReStep2);
        gbc.gridy = 2;
        connCard.add(stepSwitchBtns, gbc);

        JPanel adminCard = UiTheme.createCardPanel(10, 14);
        adminCard.setLayout(new GridBagLayout());
        adminCard.setBorder(UiTheme.createTitledCardBorder("2. Quản Trị Đào Tạo & Thông Báo (Admin / Giảng viên)", UiTheme.SLATE_BTN));

        GridBagConstraints agbc = new GridBagConstraints();
        agbc.insets = new Insets(5, 6, 5, 6);
        agbc.fill = GridBagConstraints.HORIZONTAL;
        agbc.weightx = 1.0;

        JPanel lockBtns = new JPanel(new WrapLayout(FlowLayout.LEFT, 8, 2));
        lockBtns.setOpaque(false);
        JButton btnLock = UiTheme.dangerButton("Khóa Sổ Điểm");
        btnLock.addActionListener(e -> toggleGradeLock(true));
        JButton btnUnlock = UiTheme.successButton("Mở Khóa Sổ Điểm");
        btnUnlock.addActionListener(e -> toggleGradeLock(false));
        lockBtns.add(btnLock);
        lockBtns.add(btnUnlock);

        agbc.gridx = 0; agbc.gridy = 0;
        adminCard.add(lockBtns, agbc);

        UiTheme.styleField(txtBroadcast, "Nhập nội dung thông báo phát tới các Client (Enter để gửi)...");
        txtBroadcast.addActionListener(e -> sendBroadcast());
        agbc.gridy = 1;
        adminCard.add(txtBroadcast, agbc);

        JPanel pushBtns = new JPanel(new WrapLayout(FlowLayout.LEFT, 8, 2));
        pushBtns.setOpaque(false);
        JButton btnSendBroadcast = UiTheme.infoButton("Phát Thông Báo Push");
        btnSendBroadcast.addActionListener(e -> sendBroadcast());
        JButton btnLoadAudit = UiTheme.outlineButton("Tải Nhật Ký Thanh Tra");
        btnLoadAudit.addActionListener(e -> loadAuditLogs());
        pushBtns.add(btnSendBroadcast);
        pushBtns.add(btnLoadAudit);

        agbc.gridy = 2;
        adminCard.add(pushBtns, agbc);

        topGrid.add(connCard);
        topGrid.add(adminCard);
        add(topGrid, BorderLayout.NORTH);

        auditModel = new DefaultTableModel(new String[]{"ID", "Tài khoản", "Hành động", "Chi tiết", "IP", "Thời gian"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable tblAudit = new JTable(auditModel);
        ModernTableHelper.styleTable(tblAudit);
        ModernTableHelper.applyColumnWidths(tblAudit, 50, 95, 140, 380, 100, 150);
        ModernTableHelper.applySemanticRenderers(tblAudit, Set.of(0, 4), Set.of(1), Set.of(0, 4, 5), Set.of(2));

        JScrollPane sp = new JScrollPane(tblAudit);
        sp.getViewport().setBackground(Color.WHITE);
        sp.setBorder(UiTheme.createTitledCardBorder("Nhật Ký Thanh Tra Hệ Thống (LichSuAudit)", UiTheme.SLATE_BTN));
        add(sp, BorderLayout.CENTER);
    }

    public void updateConnectionInfo() {
        UDPClient c = clientSupplier.get();
        if (c == null) {
            lblCurrentEndpoint.setText("Server UDP: Chưa kết nối");
            lblCurrentEndpoint.setForeground(UiTheme.DANGER);
            lblCurrentDb.setText("CSDL SQL: Chưa kết nối");
            lblCurrentDb.setForeground(UiTheme.DANGER);
            return;
        }
        lblCurrentEndpoint.setText(String.format("Server UDP: %s:%d (RTT: %d ms)",
                c.getServerHost(), c.getServerPort(), c.getLastRttMs()));
        lblCurrentEndpoint.setForeground(UiTheme.SUCCESS);
        lblCurrentDb.setText("CSDL SQL: " + (c.isServerDbConnected() ? c.getServerDbSummary() : "Chưa kết nối"));
        lblCurrentDb.setForeground(c.isServerDbConnected() ? UiTheme.SUCCESS : UiTheme.WARNING);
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
                if (err != null) JOptionPane.showMessageDialog(SystemAdminPanel.this, err.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                else JOptionPane.showMessageDialog(SystemAdminPanel.this,
                        lock ? "Đã KHÓA sổ điểm học kỳ." : "Đã MỞ KHÓA sổ điểm học kỳ.");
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
                if (err != null) JOptionPane.showMessageDialog(SystemAdminPanel.this, err.getMessage(), "Lỗi phát thông báo", JOptionPane.ERROR_MESSAGE);
                else {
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
