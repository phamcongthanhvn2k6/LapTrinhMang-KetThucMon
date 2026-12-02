package com.qlsv.server;

import com.formdev.flatlaf.FlatLightLaf;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.qlsv.AppLauncher;
import com.qlsv.database.DatabaseConfigLoader;
import com.qlsv.database.DatabaseManager;
import com.qlsv.model.SqlConfig;
import com.qlsv.security.SecurityManager;
import com.qlsv.server.ui.ChaosAndIdsPanel;
import com.qlsv.server.ui.StatsChartPanel;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.File;
import java.io.PrintWriter;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/**
 * =================================================================================================
 * [NHÓM 2 - ĐỒ ÁN KẾT THÚC HỌC PHẦN LẬP TRÌNH MẠNG - PTIT]
 * - THÀNH VIÊN PHỤ TRÁCH: PHẠM CÔNG THÀNH (N24DTCN079) & ĐỒNG ĐỘI
 * - CÔNG DỤNG FILE: Trung tâm Quản trị Máy chủ RUDP & Kiểm chứng Mã hóa CSDL DES/AES-256-GCM.
 *   Khởi động cổng UDP chờ cấu hình SQL từ Client (hoặc nút Nạp DB Nhanh thủ công),
 *   yêu cầu nhập Khóa DES 8 bytes để giải mã, tính ĐTB và hiển thị dữ liệu.
 * =================================================================================================
 */
public class ServerGUI extends JFrame implements UDPServer.ServerLogListener {

    public static final Color PTIT_RED = new Color(200, 16, 46);
    public static final Color PTIT_DARK_RED = new Color(140, 10, 30);

    private UDPServer udpServer;
    private int serverPort = 9876;

    private JButton btnStartStop;
    private JButton btnSettings;
    private JLabel lblServerStatus;
    private JLabel lblDbStatus;
    private JTextArea txtLog;
    private JTable tblDataInspection;
    private DefaultTableModel tableModel;
    private JPasswordField txtInlineDesKey;
    private JLabel lblCryptoVerifyStatus;
    private CardLayout dataCardLayout;
    private JPanel dataCenterContainer;
    private JLabel lblLockedKeyDetail;

    private ChaosAndIdsPanel chaosAndIdsPanel;
    private StatsChartPanel statsChartPanel;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("HH:mm:ss");

    public ServerGUI() {
        setTitle("PTIT - TRUNG TÂM QUẢN TRỊ MÁY CHỦ RUDP (ĐỀ TÀI 12 + MỞ RỘNG)");
        setSize(1160, 720);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLocationRelativeTo(null);

        try {
            FlatLightLaf.setup();
        } catch (Exception ignored) {}

        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(10, 10));
        setJMenuBar(createServerDemoMenuBar());

        JPanel headerPanel = new JPanel(new BorderLayout(10, 4));
        headerPanel.setBackground(PTIT_RED);
        headerPanel.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));

        JLabel titleLabel = new JLabel("PTIT - TRUNG TÂM QUẢN TRỊ MÁY CHỦ RUDP");
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 15));
        titleLabel.setForeground(Color.WHITE);

        JLabel subtitleLabel = new JLabel("Quản Trị Kết Nối SQL Động, Mã Hóa DES/AES-256-GCM & Giám Sát Gói Tin UDP");
        subtitleLabel.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        subtitleLabel.setForeground(new Color(255, 230, 230));

        JPanel titleBox = new JPanel(new GridLayout(2, 1, 1, 1));
        titleBox.setOpaque(false);
        titleBox.add(titleLabel);
        titleBox.add(subtitleLabel);

        JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
        controlPanel.setOpaque(false);

        JButton btnQuickLoadDb = new JButton("Nạp DB Nhanh");
        btnQuickLoadDb.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnQuickLoadDb.setBackground(new Color(23, 162, 184));
        btnQuickLoadDb.setForeground(Color.WHITE);
        btnQuickLoadDb.setFocusPainted(false);
        btnQuickLoadDb.setToolTipText("Tùy chọn: Nạp nhanh cấu hình DB từ db.properties (hoặc H2 dự phòng)");
        btnQuickLoadDb.addActionListener(e -> handleQuickConnectDb());

        JButton btnDemoParallel = new JButton("Xếp Demo 3 Cửa Sổ");
        btnDemoParallel.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnDemoParallel.setBackground(new Color(255, 193, 7));
        btnDemoParallel.setForeground(Color.BLACK);
        btnDemoParallel.setFocusPainted(false);
        btnDemoParallel.addActionListener(e -> AppLauncher.launchDemoParallelLayout());

        btnSettings = new JButton("Cấu Hình Port");
        btnSettings.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        btnSettings.setBackground(new Color(240, 240, 240));
        btnSettings.setForeground(Color.DARK_GRAY);
        btnSettings.setFocusPainted(false);
        btnSettings.addActionListener(e -> openAdvancedSettingsDialog());

        btnStartStop = new JButton("KHỞI CHẠY MÁY CHỦ");
        btnStartStop.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnStartStop.setBackground(Color.WHITE);
        btnStartStop.setForeground(PTIT_RED);
        btnStartStop.setFocusPainted(false);
        btnStartStop.addActionListener(e -> toggleServer());

        controlPanel.add(btnQuickLoadDb);
        controlPanel.add(btnDemoParallel);
        controlPanel.add(btnSettings);
        controlPanel.add(btnStartStop);

        headerPanel.add(titleBox, BorderLayout.WEST);
        headerPanel.add(controlPanel, BorderLayout.EAST);
        add(headerPanel, BorderLayout.NORTH);

        JTabbedPane tabbedPane = new JTabbedPane();
        tabbedPane.setFont(new Font("Segoe UI", Font.BOLD, 12));
        tabbedPane.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);

        JPanel tabData = createDataInspectionTab();
        chaosAndIdsPanel = new ChaosAndIdsPanel(() -> udpServer, this::onLog, this::updateDbStatusLabel);
        statsChartPanel = new StatsChartPanel();
        JPanel tabLogs = createLogsTab();

        tabbedPane.addTab("1. Mã Hóa CSDL (DES/AES)", tabData);
        tabbedPane.addTab("2. Thanh Tra & Giả Lập Mạng", chaosAndIdsPanel);
        tabbedPane.addTab("3. Biểu Đồ Học Lực", statsChartPanel);
        tabbedPane.addTab("4. Nhật Ký Hệ Thống", tabLogs);
        add(tabbedPane, BorderLayout.CENTER);

        JPanel statusBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 15, 5));
        statusBar.setBackground(Color.WHITE);
        statusBar.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(220, 220, 220)));
        lblServerStatus = new JLabel("Trạng thái: Dịch vụ máy chủ đang tạm dừng");
        lblServerStatus.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblServerStatus.setForeground(PTIT_RED);
        statusBar.add(lblServerStatus);
        add(statusBar, BorderLayout.SOUTH);

        DatabaseManager.getInstance().lockDesKey();
        toggleServer();
        updateDbStatusLabel();

        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                shutdownResources();
            }

            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                shutdownResources();
            }
        });
    }

    private JPanel createDataInspectionTab() {
        JPanel tabData = new JPanel(new BorderLayout(5, 5));
        tabData.setBackground(Color.WHITE);
        tabData.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        String[] columnNames = {
                "Mã SV", "Họ Tên (Mã Hóa)", "Điểm Toán (Enc)", "Điểm Văn (Enc)", "Điểm Anh (Enc)", "Họ Tên (Giải Mã)", "Điểm TB"
        };
        tableModel = new DefaultTableModel(columnNames, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tblDataInspection = new JTable(tableModel);
        tblDataInspection.setRowHeight(26);
        tblDataInspection.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        tblDataInspection.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        tblDataInspection.getTableHeader().setBackground(new Color(240, 242, 245));

        JPanel tableActionBar = new JPanel(new GridLayout(2, 1, 2, 2));
        tableActionBar.setBackground(Color.WHITE);

        JPanel actionRow1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        actionRow1.setBackground(Color.WHITE);

        JButton btnRefreshData = new JButton("Làm Mới Dữ Liệu");
        btnRefreshData.setBackground(PTIT_RED);
        btnRefreshData.setForeground(Color.WHITE);
        btnRefreshData.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnRefreshData.addActionListener(e -> refreshDataInspection());

        JButton btnRotateKey = new JButton("Xoay Khóa & Tái Mã Hóa CSDL (DES <-> AES-256)");
        btnRotateKey.setBackground(new Color(111, 66, 193));
        btnRotateKey.setForeground(Color.WHITE);
        btnRotateKey.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnRotateKey.addActionListener(e -> handleLiveKeyRotation());

        JButton btnBackupSnapshot = new JButton("Sao Lưu Snapshot");
        btnBackupSnapshot.setBackground(new Color(40, 167, 69));
        btnBackupSnapshot.setForeground(Color.WHITE);
        btnBackupSnapshot.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnBackupSnapshot.addActionListener(e -> handleBackupSnapshot());

        JButton btnRestoreSnapshot = new JButton("Khôi Phục Snapshot (HMAC)");
        btnRestoreSnapshot.setBackground(new Color(230, 126, 34));
        btnRestoreSnapshot.setForeground(Color.WHITE);
        btnRestoreSnapshot.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnRestoreSnapshot.addActionListener(e -> handleRestoreSnapshot());

        JButton btnInspectAccounts = new JButton("Bảng Tài Khoản (PBKDF2 + Salt)");
        btnInspectAccounts.setBackground(new Color(23, 162, 184));
        btnInspectAccounts.setForeground(Color.WHITE);
        btnInspectAccounts.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnInspectAccounts.addActionListener(e -> openAccountsInspectionDialog());

        actionRow1.add(btnRefreshData);
        actionRow1.add(btnRotateKey);
        actionRow1.add(btnBackupSnapshot);
        actionRow1.add(btnRestoreSnapshot);
        actionRow1.add(btnInspectAccounts);

        JPanel actionRow2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        actionRow2.setBackground(Color.WHITE);

        JLabel lblKeyPrompt = new JLabel("Khóa Giải Mã (DES 8 ký tự / AES >= 8):");
        lblKeyPrompt.setFont(new Font("Segoe UI", Font.BOLD, 12));
        actionRow2.add(lblKeyPrompt);

        txtInlineDesKey = new JPasswordField("", 12);
        txtInlineDesKey.setFont(new Font("Consolas", Font.BOLD, 13));
        txtInlineDesKey.setEchoChar('•');
        txtInlineDesKey.addActionListener(e -> handleApplyInlineDesKey());
        actionRow2.add(txtInlineDesKey);

        JCheckBox chkShowKey = new JCheckBox("Hiện khóa");
        chkShowKey.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        chkShowKey.setOpaque(false);
        chkShowKey.addActionListener(e -> txtInlineDesKey.setEchoChar(chkShowKey.isSelected() ? (char) 0 : '•'));
        actionRow2.add(chkShowKey);

        JButton btnApplyDesKey = new JButton("Áp Dụng Khóa & Đọc Giải Mã");
        btnApplyDesKey.setBackground(new Color(0, 123, 255));
        btnApplyDesKey.setForeground(Color.WHITE);
        btnApplyDesKey.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnApplyDesKey.addActionListener(e -> handleApplyInlineDesKey());
        actionRow2.add(btnApplyDesKey);

        lblDbStatus = new JLabel("CSDL: Chưa kết nối (Chờ Client hoặc bấm Nạp DB Nhanh)");
        lblDbStatus.setFont(new Font("Segoe UI", Font.ITALIC, 11));
        actionRow2.add(Box.createHorizontalStrut(8));
        actionRow2.add(lblDbStatus);

        tableActionBar.add(actionRow1);
        tableActionBar.add(actionRow2);

        lblCryptoVerifyStatus = new JLabel("● CHƯA NHẬP KHÓA GIẢI MÃ: Dữ liệu đang khóa bảo mật. Nhập khóa và nhấn [Áp Dụng Khóa & Đọc Giải Mã]!");
        lblCryptoVerifyStatus.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblCryptoVerifyStatus.setForeground(PTIT_RED);
        lblCryptoVerifyStatus.setBorder(BorderFactory.createEmptyBorder(2, 6, 4, 6));

        JPanel topInspectionContainer = new JPanel(new BorderLayout(2, 2));
        topInspectionContainer.setBackground(Color.WHITE);
        topInspectionContainer.add(tableActionBar, BorderLayout.NORTH);
        topInspectionContainer.add(lblCryptoVerifyStatus, BorderLayout.SOUTH);

        dataCardLayout = new CardLayout();
        dataCenterContainer = new JPanel(dataCardLayout);
        dataCenterContainer.setBackground(Color.WHITE);
        dataCenterContainer.add(new JScrollPane(tblDataInspection), "TABLE");
        dataCenterContainer.add(createWrongKeyLockoutPanel(), "LOCKED");
        dataCardLayout.show(dataCenterContainer, "LOCKED");

        tabData.add(topInspectionContainer, BorderLayout.NORTH);
        tabData.add(dataCenterContainer, BorderLayout.CENTER);
        return tabData;
    }

    private JPanel createLogsTab() {
        JPanel tabLogs = new JPanel(new BorderLayout(5, 5));
        tabLogs.setBackground(Color.WHITE);
        tabLogs.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        txtLog = new JTextArea();
        txtLog.setEditable(false);
        txtLog.setFont(new Font("Consolas", Font.PLAIN, 13));
        txtLog.setBackground(new Color(250, 250, 250));
        txtLog.setForeground(new Color(20, 80, 20));

        JPanel logActionBar = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        logActionBar.setBackground(Color.WHITE);

        JButton btnExportLog = new JButton("Xuất File Log (.log)");
        btnExportLog.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setSelectedFile(new File("nhat_ky_he_thong.log"));
            if (chooser.showSaveDialog(ServerGUI.this) == JFileChooser.APPROVE_OPTION) {
                try (PrintWriter pw = new PrintWriter(chooser.getSelectedFile(), StandardCharsets.UTF_8)) {
                    pw.write(txtLog.getText());
                    JOptionPane.showMessageDialog(ServerGUI.this, "Đã xuất log thành công!");
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(ServerGUI.this, "Lỗi xuất log: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        JButton btnClearLog = new JButton("Xóa Nhật Ký");
        btnClearLog.addActionListener(e -> txtLog.setText(""));
        logActionBar.add(btnExportLog);
        logActionBar.add(btnClearLog);

        tabLogs.add(new JScrollPane(txtLog), BorderLayout.CENTER);
        tabLogs.add(logActionBar, BorderLayout.SOUTH);
        return tabLogs;
    }

    private void handleQuickConnectDb() {
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                SqlConfig config = DatabaseConfigLoader.loadConfig();
                DatabaseManager.getInstance().connect(config, true);
                return DatabaseManager.getInstance().getConnectionSummary();
            }

            @Override
            protected void done() {
                try {
                    String summary = get();
                    onLog("[NẠP DB NHANH] Kết nối thành công: " + summary);
                    updateDbStatusLabel();
                    refreshDataInspection();
                } catch (Exception ex) {
                    Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                    JOptionPane.showMessageDialog(ServerGUI.this, "Lỗi nạp DB: " + c.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void openAdvancedSettingsDialog() {
        JDialog d = new JDialog(this, "Thiết Lập Tham Số Máy Chủ", true);
        d.setSize(420, 220);
        d.setLocationRelativeTo(this);
        d.setLayout(new BorderLayout(10, 10));

        JPanel p = new JPanel(new GridLayout(2, 2, 10, 12));
        p.setBorder(BorderFactory.createEmptyBorder(15, 20, 10, 20));
        JTextField tfPort = new JTextField(String.valueOf(serverPort));
        JComboBox<SecurityManager.EncryptionAlgo> cbAlgo = new JComboBox<>(SecurityManager.EncryptionAlgo.values());
        cbAlgo.setSelectedItem(SecurityManager.getCurrentAlgo());

        p.add(new JLabel("Cổng UDP Server:"));
        p.add(tfPort);
        p.add(new JLabel("Thuật toán mã hóa:"));
        p.add(cbAlgo);
        d.add(p, BorderLayout.CENTER);

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 10));
        JButton btnSave = new JButton("Lưu Thiết Lập");
        btnSave.setBackground(PTIT_RED);
        btnSave.setForeground(Color.WHITE);
        btnSave.addActionListener(e -> {
            try {
                int pNum = Integer.parseInt(tfPort.getText().trim());
                if (pNum < 1 || pNum > 65535) throw new IllegalArgumentException("Port phải từ 1 - 65535");
                this.serverPort = pNum;
                SecurityManager.setCurrentAlgo((SecurityManager.EncryptionAlgo) cbAlgo.getSelectedItem());
                updateDbStatusLabel();
                d.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(d, "Lỗi tham số: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        });
        JButton btnCancel = new JButton("Hủy");
        btnCancel.addActionListener(e -> d.dispose());
        btnPanel.add(btnSave);
        btnPanel.add(btnCancel);
        d.add(btnPanel, BorderLayout.SOUTH);
        d.setVisible(true);
    }

    private void toggleServer() {
        if (udpServer != null && udpServer.isRunning()) {
            udpServer.stop();
            DatabaseManager.getInstance().lockDesKey();
            if (tableModel != null) tableModel.setRowCount(0);
            if (dataCardLayout != null && dataCenterContainer != null) {
                dataCardLayout.show(dataCenterContainer, "LOCKED");
            }
            if (lblLockedKeyDetail != null) {
                lblLockedKeyDetail.setText("DỊCH VỤ MÁY CHỦ RUDP ĐANG TẠM DỪNG — Đã khóa hiển thị dữ liệu!");
            }
            btnStartStop.setText("KHỞI CHẠY DỊCH VỤ MÁY CHỦ");
            btnStartStop.setBackground(Color.WHITE);
            btnStartStop.setForeground(PTIT_RED);
            lblServerStatus.setText("Trạng thái: Dịch vụ máy chủ đang tạm dừng");
            lblServerStatus.setForeground(PTIT_RED);
            btnSettings.setEnabled(true);
        } else {
            try {
                udpServer = new UDPServer(serverPort);
                udpServer.setLogListener(this);
                udpServer.start();

                btnStartStop.setText("TẠM DỪNG DỊCH VỤ MÁY CHỦ");
                btnStartStop.setBackground(PTIT_DARK_RED);
                btnStartStop.setForeground(Color.WHITE);
                lblServerStatus.setText("Trạng thái: Máy chủ đang chạy trên cổng UDP " + udpServer.getPort());
                lblServerStatus.setForeground(new Color(40, 167, 69));
                btnSettings.setEnabled(false);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Không thể khởi động máy chủ: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void shutdownResources() {
        if (udpServer != null && udpServer.isRunning()) {
            udpServer.stop();
        }
        DatabaseManager.getInstance().closeConnection();
    }

    @Override
    public void dispose() {
        shutdownResources();
        super.dispose();
    }

    @Override
    public void onLog(String message) {
        SwingUtilities.invokeLater(() -> {
            String time = dateFormat.format(new Date());
            txtLog.append(String.format("[%s] %s\n", time, message));
            txtLog.setCaretPosition(txtLog.getDocument().getLength());
            updateDbStatusLabel();
            if (chaosAndIdsPanel != null) {
                chaosAndIdsPanel.updateTelemetry();
                chaosAndIdsPanel.refreshAuditLogs();
            }
        });
    }

    @Override
    public void onDataUpdated() {
        SwingUtilities.invokeLater(this::refreshDataInspection);
    }

    private void refreshDataInspection() {
        updateDbStatusLabel();
        if (!DatabaseManager.getInstance().isConnected()) {
            return;
        }
        if (!DatabaseManager.getInstance().isDesKeyUnlocked()) {
            tableModel.setRowCount(0);
            if (dataCardLayout != null && dataCenterContainer != null) {
                dataCardLayout.show(dataCenterContainer, "LOCKED");
            }
            if (statsChartPanel != null) statsChartPanel.updateFromCounts(0, 0, 0, 0, 0);
            if (chaosAndIdsPanel != null) {
                chaosAndIdsPanel.refreshAuditLogs();
                chaosAndIdsPanel.updateTelemetry();
            }
            return;
        }
        new SwingWorker<List<DatabaseManager.EncryptedRecord>, Void>() {
            @Override
            protected List<DatabaseManager.EncryptedRecord> doInBackground() throws Exception {
                return DatabaseManager.getInstance().getAllRecordsForInspection();
            }

            @Override
            protected void done() {
                try {
                    List<DatabaseManager.EncryptedRecord> list = get();
                    tableModel.setRowCount(0);
                    int failCount = 0;
                    for (DatabaseManager.EncryptedRecord rec : list) {
                        if (rec.diemTB < 0) failCount++;
                        tableModel.addRow(new Object[]{
                                rec.diemTB < 0 ? "[ẨN]" : rec.maSV,
                                rec.hoTenEncrypted,
                                rec.diemToanEncrypted,
                                rec.diemVanEncrypted,
                                rec.diemAnhEncrypted,
                                rec.hoTenDecrypted,
                                rec.diemTB < 0 ? "[LỖI GIẢI MÃ]" : String.format("%.2f", rec.diemTB)
                        });
                    }
                    if (failCount > 0) {
                        DatabaseManager.getInstance().lockDesKey();
                        tableModel.setRowCount(0);
                        dataCardLayout.show(dataCenterContainer, "LOCKED");
                        if (statsChartPanel != null) statsChartPanel.updateFromCounts(0, 0, 0, 0, 0);
                    } else {
                        dataCardLayout.show(dataCenterContainer, "TABLE");
                        if (statsChartPanel != null) statsChartPanel.refreshFromDatabase();
                    }
                    if (chaosAndIdsPanel != null) {
                        chaosAndIdsPanel.refreshAuditLogs();
                        chaosAndIdsPanel.updateTelemetry();
                    }
                } catch (Exception e) {
                    onLog("Lỗi tải bảng dữ liệu: " + e.getMessage());
                }
            }
        }.execute();
    }

    private void updateDbStatusLabel() {
        if (lblDbStatus == null) return;
        if (DatabaseManager.getInstance().isConnected()) {
            lblDbStatus.setText("CSDL: ĐÃ KẾT NỐI (" + DatabaseManager.getInstance().getConnectionSummary() + ") | " + SecurityManager.getCurrentAlgo().name());
            lblDbStatus.setForeground(new Color(40, 167, 69));
        } else {
            lblDbStatus.setText("CSDL: CHƯA KẾT NỐI (Chờ Client gửi CONNECT_DB hoặc bấm Nạp DB Nhanh)");
            lblDbStatus.setForeground(PTIT_RED);
        }
    }

    private JPanel createWrongKeyLockoutPanel() {
        JPanel lockPanel = new JPanel(new GridBagLayout());
        lockPanel.setBackground(new Color(255, 245, 245));
        lockPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(PTIT_RED, 2),
                BorderFactory.createEmptyBorder(30, 40, 30, 40)
        ));

        JPanel box = new JPanel(new GridLayout(3, 1, 12, 12));
        box.setOpaque(false);

        JLabel lblIconTitle = new JLabel("BẢO MẬT MÃ HÓA CSDL — DỮ LIỆU ĐANG KHÓA!", SwingConstants.CENTER);
        lblIconTitle.setFont(new Font("Segoe UI", Font.BOLD, 17));
        lblIconTitle.setForeground(PTIT_RED);

        lblLockedKeyDetail = new JLabel("Chờ Quản trị viên nhập Khóa giải mã ở ô phía trên rồi bấm [Áp Dụng Khóa & Đọc Giải Mã]!", SwingConstants.CENTER);
        lblLockedKeyDetail.setFont(new Font("Segoe UI", Font.BOLD, 13));
        lblLockedKeyDetail.setForeground(new Color(80, 20, 20));

        JLabel lblGuide = new JLabel("Hệ thống không hardcode sẵn khóa. Khi đúng khóa, toàn bộ bản ghi từ SQL sẽ được giải mã và hiển thị.", SwingConstants.CENTER);
        lblGuide.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        lblGuide.setForeground(new Color(90, 90, 90));

        box.add(lblIconTitle);
        box.add(lblLockedKeyDetail);
        box.add(lblGuide);
        lockPanel.add(box);
        return lockPanel;
    }

    private void openAccountsInspectionDialog() {
        JDialog dlg = new JDialog(this, "GIÁM SÁT BẢNG TÀI KHOẢN (PBKDF2-HMAC-SHA256 + 16-BYTE SALT)", true);
        dlg.setSize(940, 480);
        dlg.setLocationRelativeTo(this);
        dlg.setLayout(new BorderLayout(8, 8));

        JPanel head = new JPanel(new GridLayout(2, 1));
        head.setBackground(PTIT_RED);
        head.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));
        JLabel lblT = new JLabel("BẢNG TÀI KHOẢN NGƯỜI DÙNG TRONG CSDL SQL (TAIKHOAN TABLE)");
        lblT.setFont(new Font("Segoe UI", Font.BOLD, 15));
        lblT.setForeground(Color.WHITE);
        JLabel lblS = new JLabel("Mọi mật khẩu được băm một chiều PBKDF2WithHmacSHA256 (31,000 vòng) + 16-byte Salt ngẫu nhiên");
        lblS.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lblS.setForeground(new Color(255, 230, 230));
        head.add(lblT);
        head.add(lblS);
        dlg.add(head, BorderLayout.NORTH);

        String[] cols = {"Tên Đăng Nhập", "Vai Trò (RBAC)", "Mã SV", "Họ và Tên", "Email", "Chuỗi Salt (Base64)", "Bản Băm PBKDF2"};
        DefaultTableModel model = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable tbl = new JTable(model);
        tbl.setRowHeight(27);
        tbl.setFont(new Font("Consolas", Font.PLAIN, 12));

        Runnable reload = () -> {
            model.setRowCount(0);
            for (String[] r : DatabaseManager.getInstance().getAllAccountsForInspection()) {
                model.addRow(r);
            }
        };
        reload.run();
        dlg.add(new JScrollPane(tbl), BorderLayout.CENTER);

        JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        JButton btnReload = new JButton("Làm Mới");
        btnReload.addActionListener(e -> reload.run());
        JButton btnClose = new JButton("Đóng");
        btnClose.addActionListener(e -> dlg.dispose());
        south.add(btnReload);
        south.add(btnClose);
        dlg.add(south, BorderLayout.SOUTH);
        dlg.setVisible(true);
    }

    private void handleApplyInlineDesKey() {
        if (!DatabaseManager.getInstance().isConnected()) {
            JOptionPane.showMessageDialog(this,
                    "CSDL chưa được kết nối! Hãy gửi cấu hình SQL từ Client (Bước 2) hoặc bấm [Nạp DB Nhanh].",
                    "Chưa kết nối CSDL", JOptionPane.WARNING_MESSAGE);
            return;
        }
        final String keyInput = txtInlineDesKey != null ? new String(txtInlineDesKey.getPassword()) : "";
        try {
            SecurityManager.validateKeyForCurrentAlgo(keyInput);
        } catch (IllegalArgumentException ex) {
            DatabaseManager.getInstance().lockDesKey();
            tableModel.setRowCount(0);
            dataCardLayout.show(dataCenterContainer, "LOCKED");
            lblLockedKeyDetail.setText(ex.getMessage());
            lblCryptoVerifyStatus.setForeground(PTIT_RED);
            lblCryptoVerifyStatus.setText("● LỖI KHÓA: " + ex.getMessage());
            onLog("[LỖI KHÓA] " + ex.getMessage());
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Khóa Không Hợp Lệ", JOptionPane.ERROR_MESSAGE);
            return;
        }

        new SwingWorker<List<DatabaseManager.EncryptedRecord>, Void>() {
            @Override
            protected List<DatabaseManager.EncryptedRecord> doInBackground() throws Exception {
                return DatabaseManager.getInstance().verifyAndUnlockKey(keyInput);
            }

            @Override
            protected void done() {
                try {
                    List<DatabaseManager.EncryptedRecord> list = get();
                    tableModel.setRowCount(0);
                    for (DatabaseManager.EncryptedRecord rec : list) {
                        tableModel.addRow(new Object[]{
                                rec.maSV,
                                rec.hoTenEncrypted,
                                rec.diemToanEncrypted,
                                rec.diemVanEncrypted,
                                rec.diemAnhEncrypted,
                                rec.hoTenDecrypted,
                                String.format("%.2f", rec.diemTB)
                        });
                    }
                    dataCardLayout.show(dataCenterContainer, "TABLE");
                    if (statsChartPanel != null) statsChartPanel.refreshFromDatabase();

                    String okMsg = list.isEmpty()
                            ? "Đã mở khóa phiên (" + SecurityManager.getCurrentAlgo().name() + ") — CSDL hiện trống, sẵn sàng nhận dữ liệu từ Client."
                            : "Đã xác thực khóa & giải mã thành công " + list.size() + " sinh viên.";
                    DatabaseManager.getInstance().logAudit("admin", "DES_KEY_APPLIED", okMsg, "127.0.0.1");
                    lblCryptoVerifyStatus.setForeground(new Color(40, 167, 69));
                    lblCryptoVerifyStatus.setText("● " + okMsg);
                    onLog("[MỞ KHÓA THÀNH CÔNG] " + okMsg);
                    if (udpServer != null) {
                        udpServer.broadcastPushEvent("CRYPTO_RESTORED", "Đã xác thực khóa giải mã hợp lệ trên Server!", "UNLOCKED");
                    }
                    if (chaosAndIdsPanel != null) chaosAndIdsPanel.refreshAuditLogs();
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    tableModel.setRowCount(0);
                    dataCardLayout.show(dataCenterContainer, "LOCKED");
                    if (statsChartPanel != null) statsChartPanel.updateFromCounts(0, 0, 0, 0, 0);
                    lblLockedKeyDetail.setText("Khóa không hợp lệ: " + cause.getMessage());
                    lblCryptoVerifyStatus.setForeground(PTIT_RED);
                    lblCryptoVerifyStatus.setText("● SAI KHÓA GIẢI MÃ: " + cause.getMessage());
                    DatabaseManager.getInstance().logAudit("admin", "DES_KEY_INVALID", "Sai khóa giải mã -> phong tỏa dữ liệu", "127.0.0.1");
                    onLog("[LỖI GIẢI MÃ] " + cause.getMessage());
                    if (udpServer != null) {
                        udpServer.broadcastPushEvent("CRYPTO_ERROR", "Khóa giải mã trên Server không hợp lệ!", "LOCKED");
                    }
                    if (chaosAndIdsPanel != null) chaosAndIdsPanel.refreshAuditLogs();
                    JOptionPane.showMessageDialog(ServerGUI.this, cause.getMessage(), "Sai Khóa Giải Mã", JOptionPane.ERROR_MESSAGE);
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
                ? SecurityManager.EncryptionAlgo.AES_256
                : SecurityManager.EncryptionAlgo.DES;

        int confirm = JOptionPane.showConfirmDialog(this,
                String.format("Xoay khóa & tái mã hóa toàn bộ CSDL từ [%s] sang [%s]?",
                        current.getDisplayName(), targetAlgo.getDisplayName()),
                "Xoay Khóa Trực Tuyến", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) return;

        new SwingWorker<Integer, Void>() {
            @Override
            protected Integer doInBackground() throws Exception {
                return DatabaseManager.getInstance().rotateEncryptionForAllRecords(
                        DatabaseManager.getInstance().getDesKey(), targetAlgo);
            }

            @Override
            protected void done() {
                try {
                    int count = get();
                    String msg = String.format("Đã xoay khóa & tái mã hóa %d sinh viên sang %s!", count, targetAlgo.getDisplayName());
                    DatabaseManager.getInstance().logAudit("admin", "KEY_ROTATION", msg, "127.0.0.1");
                    onLog("[KEY ROTATION] " + msg);
                    if (udpServer != null) udpServer.broadcastPushEvent("KEY_ROTATION", msg, targetAlgo.name());
                    refreshDataInspection();
                    JOptionPane.showMessageDialog(ServerGUI.this, msg, "Thành Công", JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    JOptionPane.showMessageDialog(ServerGUI.this, "Lỗi xoay khóa: " + cause.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void handleBackupSnapshot() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("Snapshot_CSDL_PTIT_Encrypted.json"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File target = chooser.getSelectedFile();
        if (!target.getAbsolutePath().endsWith(".json")) {
            target = new File(target.getAbsolutePath() + ".json");
        }
        try {
            List<DatabaseManager.EncryptedRecord> records = DatabaseManager.getInstance().getAllRecordsForInspection();
            String payloadJson = new GsonBuilder().setPrettyPrinting().create().toJson(records);
            String hmac = SecurityManager.computeHmacSha256(payloadJson);
            String fullSnapshot = "{\n  \"system\": \"PTIT-RUDP-2.0-Encrypted-Snapshot\",\n" +
                    "  \"encryptionAlgorithm\": \"" + SecurityManager.getCurrentAlgo().name() + "\",\n" +
                    "  \"totalRecords\": " + records.size() + ",\n" +
                    "  \"hmacSha256Signature\": \"" + hmac + "\",\n" +
                    "  \"records\": " + payloadJson + "\n}";
            try (PrintWriter pw = new PrintWriter(target, StandardCharsets.UTF_8)) {
                pw.write(fullSnapshot);
            }
            DatabaseManager.getInstance().logAudit("admin", "BACKUP_SNAPSHOT",
                    "Sao lưu Snapshot " + records.size() + " bản ghi", "127.0.0.1");
            onLog("[BACKUP SNAPSHOT] Đã sao lưu tại: " + target.getAbsolutePath());
            JOptionPane.showMessageDialog(this, "Đã sao lưu " + records.size() + " hồ sơ!", "Thành Công", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Lỗi sao lưu: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void handleRestoreSnapshot() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("Snapshot_CSDL_PTIT_Encrypted.json"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File file = chooser.getSelectedFile();
        try {
            String content = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(content).getAsJsonObject();
            String expectedHmac = root.has("hmacSha256Signature") ? root.get("hmacSha256Signature").getAsString() : "";
            JsonArray recordsArr = root.getAsJsonArray("records");
            String payloadJson = new GsonBuilder().setPrettyPrinting().create().toJson(recordsArr);

            if (!SecurityManager.verifyHmacSha256(payloadJson, expectedHmac)) {
                DatabaseManager.getInstance().logAudit("admin", "RESTORE_REJECTED", "Từ chối Snapshot do sai HMAC: " + file.getName(), "127.0.0.1");
                JOptionPane.showMessageDialog(this, "Chữ ký HMAC-SHA256 không khớp! Từ chối khôi phục.", "Cảnh Báo Giả Mạo", JOptionPane.ERROR_MESSAGE);
                return;
            }
            java.lang.reflect.Type listType = new TypeToken<List<DatabaseManager.EncryptedRecord>>() {}.getType();
            List<DatabaseManager.EncryptedRecord> records = new Gson().fromJson(recordsArr, listType);
            int restored = DatabaseManager.getInstance().restoreEncryptedSnapshot(records);
            DatabaseManager.getInstance().logAudit("admin", "RESTORE_SNAPSHOT", "Khôi phục " + restored + " bản ghi", "127.0.0.1");
            if (udpServer != null) udpServer.broadcastPushEvent("RESTORE_SNAPSHOT", "Đã khôi phục Snapshot", String.valueOf(restored));
            refreshDataInspection();
            JOptionPane.showMessageDialog(this, "Đã khôi phục thành công " + restored + " bản ghi!", "Thành Công", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Lỗi khôi phục Snapshot: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private JMenuBar createServerDemoMenuBar() {
        JMenuBar mb = new JMenuBar();
        JMenu menuDemo = new JMenu("Bảng Điều Khiển Demo");
        JMenuItem miParallel = new JMenuItem("▶ Chế độ Demo song song (3 cửa sổ)");
        miParallel.addActionListener(e -> AppLauncher.launchDemoParallelLayout());
        JMenuItem miTile = new JMenuItem("▶ Sắp xếp lại cửa sổ");
        miTile.addActionListener(e -> AppLauncher.tileAllWindows());
        JMenuItem miOpenStudent = new JMenuItem("▶ Mở Cổng Sinh Viên");
        miOpenStudent.addActionListener(e -> AppLauncher.launchStudentClient());
        JMenuItem miOpenTeacher = new JMenuItem("▶ Mở Phân Hệ Giảng Viên");
        miOpenTeacher.addActionListener(e -> AppLauncher.launchTeacherClient());
        JMenuItem miOpenLauncher = new JMenuItem("▶ Mở Launcher PTIT");
        miOpenLauncher.addActionListener(e -> AppLauncher.showLauncher());

        menuDemo.add(miParallel);
        menuDemo.add(miTile);
        menuDemo.addSeparator();
        menuDemo.add(miOpenStudent);
        menuDemo.add(miOpenTeacher);
        menuDemo.addSeparator();
        menuDemo.add(miOpenLauncher);
        mb.add(menuDemo);
        return mb;
    }

    public static void main(String[] args) {
        try {
            FlatLightLaf.setup();
        } catch (Exception ignored) {}
        SwingUtilities.invokeLater(() -> {
            ServerGUI frame = new ServerGUI();
            frame.setVisible(true);
        });
    }
}
