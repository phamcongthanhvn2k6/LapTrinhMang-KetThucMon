package com.qlsv.server.ui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.qlsv.database.DatabaseManager;
import com.qlsv.security.SecurityManager;
import com.qlsv.server.UDPServer;
import com.qlsv.ui.ModernTableHelper;
import com.qlsv.ui.UiTheme;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * ============================================================================
 * FILE: ServerCryptoDialogs.java
 * NGƯỜI PHỤ TRÁCH: Phạm Công Thành (MSSV: N24DTCN079) - Nhóm Trưởng (30%)
 *   + Đồng phối hợp Dương Trung Dũng (N24DTCN017 - 7%): Hộp thoại giám sát bảng TaiKhoan.
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Đóng gói các hộp thoại tác vụ bảo mật chuyên sâu cho Tab 1 ServerGUI:
 *      Sao lưu Snapshot JSON ký HMAC-SHA256, Khôi phục Snapshot có kiểm chứng chữ ký
 *      (chặn file bị sửa lén) và Giám sát bảng TaiKhoan băm PBKDF2-HMAC-SHA256 + Salt.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - backupSnapshot(): Xuất toàn bộ bản ghi đã mã hóa trong CSDL ra file .json kèm chữ ký HMAC.
 *    - restoreSnapshot(): Đọc file .json, kiểm tra chữ ký HMAC-SHA256 khớp tuyệt đối mới nạp lại
 *      vào SQL và phát push CRYPTO_RESTORED cho các Client.
 *    - openAccountsInspectionDialog(): Mở bảng giám sát các tài khoản cùng cột Salt & Hash PBKDF2.
 * ============================================================================
 */
final class ServerCryptoDialogs {

    private ServerCryptoDialogs() {
    }

    static void backupSnapshot(Component parent, Consumer<String> logger) {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("Snapshot_CSDL_PTIT_Encrypted.json"));
        if (chooser.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) return;
        File sel = chooser.getSelectedFile();
        File target = sel.getAbsolutePath().endsWith(".json") ? sel : new File(sel.getAbsolutePath() + ".json");
        new SwingWorker<Integer, Void>() {
            @Override protected Integer doInBackground() throws Exception {
                List<DatabaseManager.EncryptedRecord> records = DatabaseManager.getInstance().getAllRecordsForInspection();
                String payloadJson = new GsonBuilder().setPrettyPrinting().create().toJson(records);
                String hmac = SecurityManager.computeHmacSha256(payloadJson);
                String fullSnapshot = "{\n  \"system\": \"PTIT-RUDP-2.0-Encrypted-Snapshot\",\n"
                        + "  \"encryptionAlgorithm\": \"" + SecurityManager.getCurrentAlgo().name() + "\",\n"
                        + "  \"totalRecords\": " + records.size() + ",\n"
                        + "  \"hmacSha256Signature\": \"" + hmac + "\",\n"
                        + "  \"records\": " + payloadJson + "\n}";
                try (PrintWriter pw = new PrintWriter(target, StandardCharsets.UTF_8)) { pw.write(fullSnapshot); }
                DatabaseManager.getInstance().logAudit("admin", "BACKUP_SNAPSHOT", "Sao lưu Snapshot " + records.size() + " bản ghi", "127.0.0.1");
                return records.size();
            }
            @Override protected void done() {
                try {
                    int n = get();
                    logger.accept("[BACKUP SNAPSHOT] Đã sao lưu tại: " + target.getAbsolutePath());
                    JOptionPane.showMessageDialog(parent, "Đã sao lưu " + n + " hồ sơ!", "Thành Công", JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ex) {
                    Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                    JOptionPane.showMessageDialog(parent, "Lỗi sao lưu: " + c.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    static void restoreSnapshot(Component parent, Supplier<UDPServer> serverSupplier, Runnable onRestored) {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("Snapshot_CSDL_PTIT_Encrypted.json"));
        if (chooser.showOpenDialog(parent) != JFileChooser.APPROVE_OPTION) return;
        File file = chooser.getSelectedFile();
        new SwingWorker<Integer, Void>() {
            @Override protected Integer doInBackground() throws Exception {
                String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
                JsonObject root = JsonParser.parseString(content).getAsJsonObject();
                String expectedHmac = root.has("hmacSha256Signature") ? root.get("hmacSha256Signature").getAsString() : "";
                JsonArray recordsArr = root.getAsJsonArray("records");
                String payloadJson = new GsonBuilder().setPrettyPrinting().create().toJson(recordsArr);
                if (!SecurityManager.verifyHmacSha256(payloadJson, expectedHmac)) {
                    DatabaseManager.getInstance().logAudit("admin", "RESTORE_REJECTED", "Sai HMAC: " + file.getName(), "127.0.0.1");
                    throw new SecurityException("Chữ ký HMAC-SHA256 không khớp! Từ chối khôi phục.");
                }
                List<DatabaseManager.EncryptedRecord> records = new Gson().fromJson(recordsArr,
                        new TypeToken<List<DatabaseManager.EncryptedRecord>>() {}.getType());
                int restored = DatabaseManager.getInstance().restoreEncryptedSnapshot(records);
                DatabaseManager.getInstance().logAudit("admin", "RESTORE_SNAPSHOT", "Khôi phục " + restored + " bản ghi", "127.0.0.1");
                return restored;
            }
            @Override protected void done() {
                try {
                    int restored = get();
                    UDPServer s = serverSupplier.get();
                    if (s != null) s.broadcastPushEvent("RESTORE_SNAPSHOT", "Đã khôi phục Snapshot", String.valueOf(restored));
                    if (onRestored != null) onRestored.run();
                    JOptionPane.showMessageDialog(parent, "Đã khôi phục thành công " + restored + " bản ghi!", "Thành Công", JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ex) {
                    Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                    JOptionPane.showMessageDialog(parent, c.getMessage(), "Lỗi khôi phục Snapshot", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    static void openAccountsInspectionDialog(Component parent, Frame owner) {
        JDialog dlg = new JDialog(owner, "GIÁM SÁT BẢNG TÀI KHOẢN (PBKDF2-HMAC-SHA256 + 16B SALT)", true);
        dlg.setSize(940, 480);
        dlg.setLocationRelativeTo(parent);
        dlg.setLayout(new BorderLayout(8, 8));

        JPanel head = new JPanel(new GridLayout(2, 1));
        head.setBackground(UiTheme.PTIT_RED);
        head.setBorder(new EmptyBorder(10, 16, 10, 16));
        JLabel lblT = new JLabel("BẢNG TÀI KHOẢN NGƯỜI DÙNG TRONG CSDL SQL (TAIKHOAN TABLE)");
        lblT.setFont(UiTheme.FONT_SUBTITLE);
        lblT.setForeground(Color.WHITE);
        JLabel lblS = new JLabel("Mật khẩu được băm PBKDF2WithHmacSHA256 (31,000 vòng) + 16-byte Salt ngẫu nhiên");
        lblS.setFont(UiTheme.FONT_SMALL);
        lblS.setForeground(new Color(255, 228, 232));
        head.add(lblT);
        head.add(lblS);
        dlg.add(head, BorderLayout.NORTH);

        String[] cols = {"Tên Đăng Nhập", "Vai Trò", "Mã SV", "Họ và Tên", "Email", "Salt (Base64)", "Bản Băm PBKDF2"};
        DefaultTableModel model = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable tbl = new JTable(model);
        ModernTableHelper.styleTable(tbl);
        ModernTableHelper.applySemanticRenderers(tbl, Set.of(1, 2), Set.of(0), Set.of(5, 6), Set.of(1));

        Runnable reload = () -> new SwingWorker<List<String[]>, Void>() {
            @Override protected List<String[]> doInBackground() { return DatabaseManager.getInstance().getAllAccountsForInspection(); }
            @Override protected void done() {
                try {
                    model.setRowCount(0);
                    for (String[] r : get()) model.addRow(r);
                } catch (Exception ignored) {}
            }
        }.execute();
        reload.run();
        dlg.add(new JScrollPane(tbl), BorderLayout.CENTER);

        JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        JButton btnReload = UiTheme.outlineButton("Làm Mới");
        btnReload.addActionListener(e -> reload.run());
        JButton btnClose = UiTheme.secondaryButton("Đóng");
        btnClose.addActionListener(e -> dlg.dispose());
        south.add(btnReload);
        south.add(btnClose);
        dlg.add(south, BorderLayout.SOUTH);
        dlg.setVisible(true);
    }
}
