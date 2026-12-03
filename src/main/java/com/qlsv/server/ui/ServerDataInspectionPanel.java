package com.qlsv.server.ui;

import com.qlsv.database.DatabaseManager;
import com.qlsv.model.StudentData;
import com.qlsv.security.SecurityManager;
import com.qlsv.server.UDPServer;
import com.qlsv.ui.ModernTableHelper;
import com.qlsv.ui.UiTheme;
import com.qlsv.ui.WrapLayout;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Tab 1 trên ServerGUI: Quản lý mở khóa DES/AES, kiểm tra bản mã SQL, xoay vòng khóa & Snapshot HMAC.
 */
public class ServerDataInspectionPanel extends JPanel {

    private final Supplier<Frame> ownerSupplier;
    private final Supplier<UDPServer> serverSupplier;
    private final Consumer<String> logger;
    private final Runnable onInspectionCompleted;
    private final Consumer<List<DatabaseManager.EncryptedRecord>> onChartsUpdate;

    private final DefaultTableModel tableModel;
    private final JTable tblDataInspection;
    private final JPasswordField txtInlineKey = new JPasswordField("", 16);
    private final JPasswordField txtCardKey = new JPasswordField("", 20);
    private final JLabel lblDbStatus = new JLabel("CSDL: Chưa kết nối (Chờ Client hoặc bấm Nạp DB Nhanh)");
    private final JLabel lblCryptoVerifyStatus = new JLabel("● CHƯA NHẬP KHÓA GIẢI MÃ: Dữ liệu đang được bảo vệ.");
    private final CardLayout dataCardLayout = new CardLayout();
    private final JPanel dataCenterContainer = new JPanel(dataCardLayout);
    private JLabel lblLockedKeyDetail;

    public ServerDataInspectionPanel(Supplier<Frame> ownerSupplier,
                                     Supplier<UDPServer> serverSupplier,
                                     Consumer<String> logger,
                                     Runnable onInspectionCompleted,
                                     Consumer<List<DatabaseManager.EncryptedRecord>> onChartsUpdate) {
        this.ownerSupplier = ownerSupplier;
        this.serverSupplier = serverSupplier;
        this.logger = logger;
        this.onInspectionCompleted = onInspectionCompleted;
        this.onChartsUpdate = onChartsUpdate;

        setLayout(new BorderLayout(8, 8));
        setBackground(UiTheme.BG_CANVAS);
        setBorder(new EmptyBorder(10, 10, 10, 10));

        JPanel topCard = UiTheme.createCardPanel(8, 10);
        topCard.setLayout(new BoxLayout(topCard, BoxLayout.Y_AXIS));

        JPanel actionRow = new JPanel(new WrapLayout(FlowLayout.LEFT, 6, 4));
        actionRow.setOpaque(false);
        JButton btnRefresh = UiTheme.primaryButton("Làm Mới Dữ Liệu");
        btnRefresh.addActionListener(e -> refreshDataInspection());
        JButton btnRotate = UiTheme.secondaryButton("Xoay Khóa (DES <-> AES-256)");
        btnRotate.addActionListener(e -> handleLiveKeyRotation());
        JButton btnBackup = UiTheme.successButton("Sao Lưu Snapshot");
        btnBackup.addActionListener(e -> ServerCryptoDialogs.backupSnapshot(this, logger));
        JButton btnRestore = UiTheme.outlineButton("Khôi Phục Snapshot (HMAC)");
        btnRestore.addActionListener(e -> ServerCryptoDialogs.restoreSnapshot(this, serverSupplier, this::refreshDataInspection));
        JButton btnAccounts = UiTheme.outlineButton("Bảng Tài Khoản (PBKDF2)");
        btnAccounts.addActionListener(e -> ServerCryptoDialogs.openAccountsInspectionDialog(this, ownerSupplier.get()));
        JButton btnSeed = UiTheme.outlineButton("Nạp 10 SV Mẫu");
        btnSeed.setToolTipText("Nạp nhanh 10 sinh viên mẫu (SV001–SV010) sau khi đã mở khóa DES/AES");
        btnSeed.addActionListener(e -> handleSeedSampleStudents());

        actionRow.add(btnRefresh);
        actionRow.add(btnRotate);
        actionRow.add(btnBackup);
        actionRow.add(btnRestore);
        actionRow.add(btnAccounts);
        actionRow.add(btnSeed);

        JPanel keyRow = new JPanel(new WrapLayout(FlowLayout.LEFT, 6, 4));
        keyRow.setOpaque(false);
        JLabel lblKeyPrompt = new JLabel("Khóa Giải Mã (DES 8 ký tự / AES >= 8):");
        lblKeyPrompt.setFont(UiTheme.FONT_SMALL_BOLD);
        UiTheme.stylePasswordField(txtInlineKey, "VD: QLSV_KEY");
        txtInlineKey.setFont(UiTheme.FONT_MONO);
        txtInlineKey.setPreferredSize(new Dimension(170, 30));
        txtInlineKey.addActionListener(e -> applyKey(new String(txtInlineKey.getPassword())));
        JButton btnApplyKey = UiTheme.infoButton("Áp Dụng Khóa & Giải Mã");
        btnApplyKey.addActionListener(e -> applyKey(new String(txtInlineKey.getPassword())));
        lblDbStatus.setFont(UiTheme.FONT_SMALL_BOLD);

        keyRow.add(lblKeyPrompt);
        keyRow.add(txtInlineKey);
        keyRow.add(btnApplyKey);
        keyRow.add(lblDbStatus);

        lblCryptoVerifyStatus.setFont(UiTheme.FONT_SMALL_BOLD);
        lblCryptoVerifyStatus.setForeground(UiTheme.DANGER);
        lblCryptoVerifyStatus.setBorder(new EmptyBorder(4, 6, 2, 6));
        lblCryptoVerifyStatus.setAlignmentX(Component.LEFT_ALIGNMENT);

        actionRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        keyRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        topCard.add(actionRow);
        topCard.add(keyRow);
        topCard.add(lblCryptoVerifyStatus);

        String[] cols = {"Mã SV", "Họ Tên (Mã Hóa)", "Toán (Enc)", "Văn (Enc)", "Anh (Enc)", "Họ Tên (Giải Mã)", "Điểm TB"};
        tableModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        tblDataInspection = new JTable(tableModel);
        ModernTableHelper.styleTable(tblDataInspection);
        ModernTableHelper.applyColumnWidths(tblDataInspection, 75, 165, 110, 110, 110, 165, 75);
        ModernTableHelper.applySemanticRenderers(tblDataInspection, Set.of(0, 6), Set.of(5, 6), Set.of(0, 1, 2, 3, 4), Set.of(6));

        JScrollPane tableScroll = new JScrollPane(tblDataInspection);
        tableScroll.getViewport().setBackground(Color.WHITE);
        tableScroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER_SUBTLE, 1, true));

        dataCenterContainer.setOpaque(false);
        dataCenterContainer.add(tableScroll, "TABLE");
        dataCenterContainer.add(createLockedVaultPanel(), "LOCKED");
        dataCardLayout.show(dataCenterContainer, "LOCKED");

        add(topCard, BorderLayout.NORTH);
        add(dataCenterContainer, BorderLayout.CENTER);
    }

    private JPanel createLockedVaultPanel() {
        JPanel outer = new JPanel(new GridBagLayout());
        outer.setBackground(UiTheme.PTIT_SOFT_RED);
        outer.setBorder(BorderFactory.createLineBorder(UiTheme.PTIT_RED, 1, true));

        JPanel box = UiTheme.createCardPanel(22, 28);
        box.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridwidth = 2;

        JLabel title = new JLabel("BẢO MẬT MÃ HÓA CSDL — DỮ LIỆU ĐANG KHÓA", SwingConstants.CENTER);
        title.setFont(UiTheme.FONT_TITLE);
        title.setForeground(UiTheme.PTIT_RED);
        gbc.gridx = 0; gbc.gridy = 0;
        box.add(title, gbc);

        lblLockedKeyDetail = new JLabel("<html><center>Hệ thống không lưu sẵn khóa DES/AES. Nhập khóa hợp lệ (DES đúng 8 bytes, VD: <b>QLSV_KEY</b>) để giải mã dữ liệu từ SQL.</center></html>", SwingConstants.CENTER);
        lblLockedKeyDetail.setFont(UiTheme.FONT_SMALL);
        lblLockedKeyDetail.setForeground(UiTheme.TEXT_MUTED);
        gbc.gridy = 1;
        box.add(lblLockedKeyDetail, gbc);

        UiTheme.stylePasswordField(txtCardKey, "Nhập khóa giải mã (VD: QLSV_KEY)");
        txtCardKey.setFont(UiTheme.FONT_MONO);
        txtCardKey.addActionListener(e -> {
            String k = new String(txtCardKey.getPassword());
            txtInlineKey.setText(k);
            applyKey(k);
        });
        JButton btnUnlockNow = UiTheme.primaryButton("Mở Khóa & Giải Mã Ngay");
        btnUnlockNow.addActionListener(e -> {
            String k = new String(txtCardKey.getPassword());
            txtInlineKey.setText(k);
            applyKey(k);
        });

        gbc.gridwidth = 1;
        gbc.gridy = 2; gbc.gridx = 0; gbc.weightx = 1.0;
        box.add(txtCardKey, gbc);
        gbc.gridx = 1; gbc.weightx = 0.0;
        box.add(btnUnlockNow, gbc);

        outer.add(box);
        return outer;
    }

    public void showLockedBanner(String detail) {
        tableModel.setRowCount(0);
        dataCardLayout.show(dataCenterContainer, "LOCKED");
        if (lblLockedKeyDetail != null && detail != null) {
            lblLockedKeyDetail.setText("<html><center>" + detail + "</center></html>");
        }
    }

    public void updateDbStatusLabel() {
        if (DatabaseManager.getInstance().isConnected()) {
            lblDbStatus.setText("CSDL: ĐÃ KẾT NỐI (" + DatabaseManager.getInstance().getConnectionSummary() + ") | "
                    + SecurityManager.getCurrentAlgo().name());
            lblDbStatus.setForeground(UiTheme.SUCCESS);
        } else {
            lblDbStatus.setText("CSDL: CHƯA KẾT NỐI (Chờ Client gửi CONNECT_DB hoặc bấm Nạp DB Nhanh)");
            lblDbStatus.setForeground(UiTheme.DANGER);
        }
    }

    public void refreshDataInspection() {
        updateDbStatusLabel();
        if (!DatabaseManager.getInstance().isConnected()) return;
        if (!DatabaseManager.getInstance().isDesKeyUnlocked()) {
            showLockedBanner("Chờ Quản trị viên nhập Khóa giải mã để đọc dữ liệu từ SQL.");
            if (onChartsUpdate != null) onChartsUpdate.accept(null);
            if (onInspectionCompleted != null) onInspectionCompleted.run();
            return;
        }
        new SwingWorker<List<DatabaseManager.EncryptedRecord>, Void>() {
            @Override protected List<DatabaseManager.EncryptedRecord> doInBackground() throws Exception {
                return DatabaseManager.getInstance().getAllRecordsForInspection();
            }
            @Override protected void done() {
                try {
                    List<DatabaseManager.EncryptedRecord> list = get();
                    tableModel.setRowCount(0);
                    int failCount = 0;
                    for (DatabaseManager.EncryptedRecord rec : list) {
                        if (rec.diemTB < 0) failCount++;
                        tableModel.addRow(new Object[]{
                                rec.diemTB < 0 ? "[ẨN]" : rec.maSV,
                                rec.hoTenEncrypted, rec.diemToanEncrypted, rec.diemVanEncrypted, rec.diemAnhEncrypted,
                                rec.hoTenDecrypted, rec.diemTB < 0 ? "[LỖI]" : String.format("%.2f", rec.diemTB)
                        });
                    }
                    if (failCount > 0) {
                        DatabaseManager.getInstance().lockDesKey();
                        showLockedBanner("Phát hiện bản ghi giải mã thất bại. Vui lòng nhập lại đúng khóa!");
                        if (onChartsUpdate != null) onChartsUpdate.accept(null);
                    } else {
                        dataCardLayout.show(dataCenterContainer, "TABLE");
                        if (onChartsUpdate != null) onChartsUpdate.accept(list);
                    }
                    if (onInspectionCompleted != null) onInspectionCompleted.run();
                } catch (Exception e) {
                    logger.accept("Lỗi tải bảng dữ liệu: " + e.getMessage());
                }
            }
        }.execute();
    }

    private void applyKey(String keyInput) {
        if (!DatabaseManager.getInstance().isConnected()) {
            JOptionPane.showMessageDialog(this,
                    "CSDL chưa được kết nối! Hãy gửi cấu hình SQL từ Client (Bước 2) hoặc bấm [Nạp DB Nhanh].",
                    "Chưa kết nối CSDL", JOptionPane.WARNING_MESSAGE);
            return;
        }
        txtInlineKey.setText(keyInput);
        txtCardKey.setText(keyInput);
        try {
            SecurityManager.validateKeyForCurrentAlgo(keyInput);
        } catch (IllegalArgumentException ex) {
            DatabaseManager.getInstance().lockDesKey();
            showLockedBanner(ex.getMessage());
            lblCryptoVerifyStatus.setForeground(UiTheme.DANGER);
            lblCryptoVerifyStatus.setText("● LỖI KHÓA: " + ex.getMessage());
            logger.accept("[LỖI KHÓA] " + ex.getMessage());
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Khóa Không Hợp Lệ", JOptionPane.ERROR_MESSAGE);
            return;
        }

        new SwingWorker<List<DatabaseManager.EncryptedRecord>, Void>() {
            @Override protected List<DatabaseManager.EncryptedRecord> doInBackground() throws Exception {
                List<DatabaseManager.EncryptedRecord> list = DatabaseManager.getInstance().verifyAndUnlockKey(keyInput);
                DatabaseManager.getInstance().logAudit("admin", "DES_KEY_APPLIED",
                        "Mở khóa (" + SecurityManager.getCurrentAlgo().name() + ") - " + list.size() + " bản ghi", "127.0.0.1");
                return list;
            }
            @Override protected void done() {
                try {
                    List<DatabaseManager.EncryptedRecord> list = get();
                    tableModel.setRowCount(0);
                    for (DatabaseManager.EncryptedRecord rec : list) {
                        tableModel.addRow(new Object[]{
                                rec.maSV, rec.hoTenEncrypted, rec.diemToanEncrypted, rec.diemVanEncrypted,
                                rec.diemAnhEncrypted, rec.hoTenDecrypted, String.format("%.2f", rec.diemTB)
                        });
                    }
                    dataCardLayout.show(dataCenterContainer, "TABLE");
                    if (onChartsUpdate != null) onChartsUpdate.accept(list);
                    String okMsg = list.isEmpty()
                            ? "Đã mở khóa (" + SecurityManager.getCurrentAlgo().name() + ") — CSDL hiện trống, sẵn sàng nhận dữ liệu."
                            : "Đã xác thực khóa & giải mã thành công " + list.size() + " sinh viên.";
                    lblCryptoVerifyStatus.setForeground(UiTheme.SUCCESS);
                    lblCryptoVerifyStatus.setText("● " + okMsg);
                    logger.accept("[MỞ KHÓA THÀNH CÔNG] " + okMsg);
                    UDPServer s = serverSupplier.get();
                    if (s != null) s.broadcastPushEvent("CRYPTO_RESTORED", "Đã xác thực khóa giải mã hợp lệ trên Server!", "UNLOCKED");
                    if (onInspectionCompleted != null) onInspectionCompleted.run();
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    showLockedBanner("Khóa không hợp lệ: " + cause.getMessage());
                    if (onChartsUpdate != null) onChartsUpdate.accept(null);
                    lblCryptoVerifyStatus.setForeground(UiTheme.DANGER);
                    lblCryptoVerifyStatus.setText("● SAI KHÓA GIẢI MÃ: " + cause.getMessage());
                    logger.accept("[LỖI GIẢI MÃ] " + cause.getMessage());
                    UDPServer s = serverSupplier.get();
                    if (s != null) s.broadcastPushEvent("CRYPTO_ERROR", "Khóa giải mã trên Server không hợp lệ!", "LOCKED");
                    if (onInspectionCompleted != null) onInspectionCompleted.run();
                    JOptionPane.showMessageDialog(ServerDataInspectionPanel.this, cause.getMessage(), "Sai Khóa Giải Mã", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void handleLiveKeyRotation() {
        if (!DatabaseManager.getInstance().isConnected() || !DatabaseManager.getInstance().isDesKeyUnlocked()) {
            JOptionPane.showMessageDialog(this, "Vui lòng kết nối CSDL và mở khóa trước khi xoay khóa!", "Cảnh báo", JOptionPane.WARNING_MESSAGE);
            return;
        }
        SecurityManager.EncryptionAlgo current = SecurityManager.getCurrentAlgo();
        SecurityManager.EncryptionAlgo targetAlgo = (current == SecurityManager.EncryptionAlgo.DES)
                ? SecurityManager.EncryptionAlgo.AES_256 : SecurityManager.EncryptionAlgo.DES;
        if (JOptionPane.showConfirmDialog(this,
                String.format("Xoay khóa & tái mã hóa toàn bộ CSDL từ [%s] sang [%s]?", current.getDisplayName(), targetAlgo.getDisplayName()),
                "Xoay Khóa Trực Tuyến", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;

        new SwingWorker<Integer, Void>() {
            @Override protected Integer doInBackground() throws Exception {
                int c = DatabaseManager.getInstance().rotateEncryptionForAllRecords(DatabaseManager.getInstance().getDesKey(), targetAlgo);
                DatabaseManager.getInstance().logAudit("admin", "KEY_ROTATION", "Xoay khóa " + c + " SV sang " + targetAlgo.getDisplayName(), "127.0.0.1");
                return c;
            }
            @Override protected void done() {
                try {
                    int count = get();
                    String msg = String.format("Đã xoay khóa & tái mã hóa %d sinh viên sang %s!", count, targetAlgo.getDisplayName());
                    logger.accept("[KEY ROTATION] " + msg);
                    UDPServer s = serverSupplier.get();
                    if (s != null) s.broadcastPushEvent("KEY_ROTATION", msg, targetAlgo.name());
                    refreshDataInspection();
                    JOptionPane.showMessageDialog(ServerDataInspectionPanel.this, msg, "Thành Công", JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    JOptionPane.showMessageDialog(ServerDataInspectionPanel.this, "Lỗi xoay khóa: " + cause.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void handleSeedSampleStudents() {
        if (!DatabaseManager.getInstance().isConnected() || !DatabaseManager.getInstance().isDesKeyUnlocked()) {
            JOptionPane.showMessageDialog(this, "Vui lòng kết nối CSDL và mở khóa Giải mã trước khi nạp 10 SV mẫu!", "Chưa mở khóa DB", JOptionPane.WARNING_MESSAGE);
            return;
        }
        List<StudentData> samples = List.of(
                new StudentData("SV001", "Nguyễn Văn An", 9.0, 8.5, 9.5),
                new StudentData("SV002", "Lê Thị Bình", 7.5, 8.0, 8.5),
                new StudentData("SV003", "Phạm Minh Cường", 9.5, 10.0, 9.0),
                new StudentData("SV004", "Hoàng Anh Dũng", 6.0, 7.0, 6.5),
                new StudentData("SV005", "Đỗ Thị Giang", 8.5, 9.0, 8.0),
                new StudentData("SV006", "Vũ Quốc Hải", 9.0, 9.0, 9.5),
                new StudentData("SV007", "Bùi Thanh Hương", 7.0, 7.5, 8.0),
                new StudentData("SV008", "Đặng Văn Khánh", 8.0, 8.5, 8.5),
                new StudentData("SV009", "Nghiêm Thu Linh", 9.5, 9.0, 10.0),
                new StudentData("SV010", "Trần Đức Nam", 6.5, 6.0, 7.0)
        );
        new SwingWorker<Integer, Void>() {
            private Exception err;
            @Override protected Integer doInBackground() {
                try { return DatabaseManager.getInstance().saveStudentBatch(samples); }
                catch (Exception ex) { err = ex; return 0; }
            }
            @Override protected void done() {
                if (err != null) JOptionPane.showMessageDialog(ServerDataInspectionPanel.this, "Lỗi nạp mẫu: " + err.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                else try {
                    int n = get();
                    logger.accept("[SEED MẪU] Đã mã hóa & lưu " + n + " sinh viên mẫu (SV001–SV010).");
                    UDPServer s = serverSupplier.get();
                    if (s != null) s.broadcastPushEvent("BATCH_IMPORT", "Server vừa nạp " + n + " sinh viên mẫu", String.valueOf(n));
                    refreshDataInspection();
                    JOptionPane.showMessageDialog(ServerDataInspectionPanel.this, "Đã nạp & mã hóa thành công " + n + " sinh viên mẫu!");
                } catch (Exception ignored) {}
            }
        }.execute();
    }
}
