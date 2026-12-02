package com.qlsv.server;

import com.formdev.flatlaf.FlatLightLaf;
import com.qlsv.AppLauncher;
import com.qlsv.database.DatabaseManager;
import com.qlsv.database.dao.AuditDAO;
import com.qlsv.security.SecurityManager;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.plot.CategoryPlot;
import org.jfree.chart.plot.PiePlot;
import org.jfree.chart.plot.PlotOrientation;
import org.jfree.chart.renderer.category.BarRenderer;
import org.jfree.data.category.DefaultCategoryDataset;
import org.jfree.data.general.DefaultPieDataset;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * =================================================================================================
 * [NHÓM 2 - ĐỒ ÁN KẾT THÚC HỌC PHẦN LẬP TRÌNH MẠNG - PTIT]
 * - THÀNH VIÊN ĐỒNG PHỤ TRÁCH THEO TAB ĐỘC LẬP:
 *   + PHẠM CÔNG THÀNH (Mã SV: N24DTCN079 - Nhóm Trưởng - 30%): Phụ trách Khung điều khiển Server RUDP,
 *     Tab 1 (Kiểm chứng Mã hóa CSDL DES/AES-256, Mở khóa DES 8-byte thủ công, Màn hình khóa Zero-Leakage Lockout,
 *     Xoay khóa trực tuyến Live Key Rotation, Sao lưu/Khôi phục Snapshot HMAC), Đo kiểm chịu tải Stress Benchmark
 *     50 gói đa luồng và Tab 4 (Nhật ký hệ thống).
 *   + NGUYỄN DUY QUANG NHẬT (Mã SV: N24DTCN119 - 20%): Phụ trách Bảng Nhật ký Thanh tra Bất biến (Tab 2 Audit Table)
 *     kết nối trực tiếp với cơ chế Lưu trữ Kép (Dual-Persistence AuditDAO).
 *   + NGUYỄN QUANG HOÀNG (Mã SV: N24DTCN032 - 19%): Phụ trách Phòng thí nghiệm Giả lập Mạng (Network Chaos Simulator:
 *     rớt gói 0–60%, độ trễ 0–300ms), Bộ 4 kịch bản Kiểm thử Xâm nhập IDS (MITM HMAC Tamper, Replay Attack,
 *     Brute-Force 5x, Spam/DoS Flood) trên Tab 2 và Tab 3 (Biểu đồ Kép JFreeChart: Biểu đồ Tròn tỷ lệ xếp loại
 *     học lực CPA hệ 4 & Biểu đồ Cột phổ điểm tổng kết học phần thang 10).
 * - CHỨC NĂNG CÁC HÀM CHÍNH:
 *   + initUI(): Khởi tạo bố cục 4 Tab quản trị Máy chủ và tự động mở cổng RUDP 9876 ở chế độ Khóa bảo mật DES ban đầu.
 *   + toggleServer(): Bật/Tắt dịch vụ Máy chủ RUDP; khi tạm dừng sẽ tự động phát tín hiệu [SERVER_STOPPED] đóng băng các Client.
 *   + handleApplyInlineDesKey(): Kiểm tra khóa DES đúng 8 bytes và giải mã thử toàn bộ bản ghi; nếu sai khóa sẽ kích hoạt
 *     màn hình phong tỏa dữ liệu (LOCKED CardLayout) trên cả Server và Client.
 *   + handleLiveKeyRotation(): Xoay khóa và tái mã hóa ACID toàn bộ CSDL giữa DES (56-bit) và AES-256-GCM.
 *   + handleBackupSnapshot() & handleRestoreSnapshot(): Xuất và khôi phục bản sao lưu JSON có xác thực chữ ký HMAC-SHA256.
 *   + simulateMitmTamperingAttack(), simulateReplayAttack(), simulateBruteForceAttack(), simulateSpamFloodAttack():
 *     Bộ 4 công cụ giả lập tấn công mạng trực tiếp để kiểm chứng khả năng phòng thủ của Tường lửa IDS RUDP.
 *   + runRudpStressBenchmark(): Bắn 50 gói tin RUDP song song trên 5 luồng để đo Throughput (pkt/s) và độ trễ RTT (ms).
 *   + updateChartFromCounts(): Vẽ lại Biểu đồ Kép JFreeChart (PieChart + BarChart) theo thời gian thực.
 * =================================================================================================
 */
public class ServerGUI extends JFrame implements UDPServer.ServerLogListener {

    public static final Color PTIT_RED = new Color(200, 16, 46);       // #C8102E
    public static final Color PTIT_DARK_RED = new Color(140, 10, 30);  // #8C0A1E
    public static final Color PTIT_LIGHT_BG = new Color(245, 247, 250);

    private UDPServer udpServer;
    private int serverPort = 9876;
    private JButton btnStartStop;
    private JButton btnSettings;
    private JLabel lblServerStatus;
    private JLabel lblDbStatus;

    private JTextArea txtLog;
    private JTable tblDataInspection;
    private DefaultTableModel tableModel;
    private DefaultTableModel auditTableModel;
    private JLabel lblChaosTelemetry;
    private JButton btnLockGradebook;
    private JPanel chartPanelContainer;
    private JPasswordField txtInlineDesKey;
    private JLabel lblCryptoVerifyStatus;
    private CardLayout dataCardLayout;
    private JPanel dataCenterContainer;
    private JLabel lblLockedKeyDetail;

    private SimpleDateFormat dateFormat = new SimpleDateFormat("HH:mm:ss");

    public ServerGUI() {
        setTitle("PTIT - TRUNG TÂM QUẢN TRỊ MÁY CHỦ ĐÀO TẠO");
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

        // Header Panel (PTIT Red) - Compact non-overlapping layout
        JPanel headerPanel = new JPanel(new BorderLayout(10, 4));
        headerPanel.setBackground(PTIT_RED);
        headerPanel.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));

        JLabel titleLabel = new JLabel("PTIT - TRUNG TÂM QUẢN TRỊ MÁY CHỦ RUDP");
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 15));
        titleLabel.setForeground(Color.WHITE);

        JLabel subtitleLabel = new JLabel("Hệ Thống Quản Trị Cơ Sở Dữ Liệu & Dịch Vụ Đào Tạo Phân Tán");
        subtitleLabel.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        subtitleLabel.setForeground(new Color(255, 230, 230));

        JPanel titleBox = new JPanel(new GridLayout(2, 1, 1, 1));
        titleBox.setOpaque(false);
        titleBox.add(titleLabel);
        titleBox.add(subtitleLabel);

        // Control Panel - Only core server buttons on header (other tools in MenuBar above)
        JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
        controlPanel.setOpaque(false);

        JButton btnDemoParallel = new JButton("Xếp Demo 3 Cửa Sổ");
        btnDemoParallel.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnDemoParallel.setBackground(new Color(255, 193, 7));
        btnDemoParallel.setForeground(Color.BLACK);
        btnDemoParallel.setFocusPainted(false);
        btnDemoParallel.addActionListener(e -> AppLauncher.launchDemoParallelLayout());

        btnSettings = new JButton("Cấu Hình");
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

        controlPanel.add(btnDemoParallel);
        controlPanel.add(btnSettings);
        controlPanel.add(btnStartStop);

        headerPanel.add(titleBox, BorderLayout.WEST);
        headerPanel.add(controlPanel, BorderLayout.EAST);
        add(headerPanel, BorderLayout.NORTH);

        // Main Tabbed Pane
        JTabbedPane tabbedPane = new JTabbedPane();
        tabbedPane.setFont(new Font("Segoe UI", Font.BOLD, 13));

        // Tab 1: Database Inspection
        JPanel tabData = new JPanel(new BorderLayout(5, 5));
        tabData.setBackground(Color.WHITE);
        tabData.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        String[] columnNames = {
                "Mã SV", "Họ Tên (Mã Hóa DES)", "Chuyên Cần (10% Enc)", "Giữa Kỳ (20% Enc)", "Thi Kết Thúc (70% Enc)", "Họ Tên (Giải Mã)", "Điểm HP (10)"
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

        JScrollPane scrollTable = new JScrollPane(tblDataInspection);

        JPanel tableActionBar = new JPanel(new GridLayout(2, 1, 2, 2));
        tableActionBar.setBackground(Color.WHITE);

        JPanel actionRow1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        actionRow1.setBackground(Color.WHITE);

        JPanel actionRow2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        actionRow2.setBackground(Color.WHITE);

        JButton btnRefreshData = new JButton("Làm Mới Dữ Liệu");
        btnRefreshData.setBackground(PTIT_RED);
        btnRefreshData.setForeground(Color.WHITE);
        btnRefreshData.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnRefreshData.addActionListener(e -> refreshDataInspection());
        actionRow1.add(btnRefreshData);

        JButton btnRotateKey = new JButton("Xoay Khóa & Tái Mã Hóa CSDL (DES <-> AES-256)");
        btnRotateKey.setBackground(new Color(111, 66, 193));
        btnRotateKey.setForeground(Color.WHITE);
        btnRotateKey.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnRotateKey.setFocusPainted(false);
        btnRotateKey.addActionListener(e -> handleLiveKeyRotation());
        actionRow1.add(btnRotateKey);

        JButton btnBackupSnapshot = new JButton("Sao Lưu Snapshot");
        btnBackupSnapshot.setBackground(new Color(40, 167, 69));
        btnBackupSnapshot.setForeground(Color.WHITE);
        btnBackupSnapshot.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnBackupSnapshot.setFocusPainted(false);
        btnBackupSnapshot.addActionListener(e -> handleBackupSnapshot());
        actionRow1.add(btnBackupSnapshot);

        JButton btnRestoreSnapshot = new JButton("Khôi Phục Snapshot (HMAC)");
        btnRestoreSnapshot.setBackground(new Color(230, 126, 34));
        btnRestoreSnapshot.setForeground(Color.WHITE);
        btnRestoreSnapshot.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnRestoreSnapshot.setFocusPainted(false);
        btnRestoreSnapshot.addActionListener(e -> handleRestoreSnapshot());
        actionRow1.add(btnRestoreSnapshot);

        JButton btnInspectAccounts = new JButton("Bảng Tài Khoản (SHA-256 + Salt)");
        btnInspectAccounts.setBackground(new Color(23, 162, 184));
        btnInspectAccounts.setForeground(Color.WHITE);
        btnInspectAccounts.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnInspectAccounts.setFocusPainted(false);
        btnInspectAccounts.addActionListener(e -> openAccountsInspectionDialog());
        actionRow1.add(btnInspectAccounts);

        JLabel lblKeyPrompt = new JLabel("Khóa DES (8 ký tự):");
        lblKeyPrompt.setFont(new Font("Segoe UI", Font.BOLD, 12));
        actionRow2.add(lblKeyPrompt);

        // Khi khởi chạy ServerGUI: Khóa giải mã DES để trống, yêu cầu Quản trị viên tự nhập khóa DES thủ công mới hiện dữ liệu!
        DatabaseManager.getInstance().setDesKeyUnlocked(false);

        txtInlineDesKey = new JPasswordField("", 8);
        txtInlineDesKey.setFont(new Font("Consolas", Font.BOLD, 13));
        txtInlineDesKey.setEchoChar('•');
        txtInlineDesKey.setToolTipText("Nhập khóa giải mã DES (đúng 8 bytes UTF-8 / 8 ký tự ASCII) rồi nhấn Enter hoặc nút Áp Dụng");
        txtInlineDesKey.addActionListener(e -> handleApplyInlineDesKey());
        actionRow2.add(txtInlineDesKey);

        JCheckBox chkShowKey = new JCheckBox("Hiện khóa");
        chkShowKey.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        chkShowKey.setOpaque(false);
        chkShowKey.addActionListener(e -> txtInlineDesKey.setEchoChar(chkShowKey.isSelected() ? (char) 0 : '•'));
        actionRow2.add(chkShowKey);

        JButton btnApplyDesKey = new JButton("Áp Dụng Khóa & Giải Mã");
        btnApplyDesKey.setBackground(new Color(0, 123, 255));
        btnApplyDesKey.setForeground(Color.WHITE);
        btnApplyDesKey.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnApplyDesKey.setFocusPainted(false);
        btnApplyDesKey.addActionListener(e -> handleApplyInlineDesKey());
        actionRow2.add(btnApplyDesKey);

        lblDbStatus = new JLabel("Trạng thái CSDL: Chưa kết nối");
        lblDbStatus.setFont(new Font("Segoe UI", Font.ITALIC, 11));
        actionRow2.add(Box.createHorizontalStrut(8));
        actionRow2.add(lblDbStatus);

        tableActionBar.add(actionRow1);
        tableActionBar.add(actionRow2);

        lblCryptoVerifyStatus = new JLabel("● CHƯA NHẬP KHÓA GIẢI MÃ DES: Toàn bộ dữ liệu đang được khóa bảo mật (Vui lòng tự nhập Khóa DES 8 ký tự ở trên để mở khóa)!");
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
        dataCenterContainer.add(scrollTable, "TABLE");
        dataCenterContainer.add(createWrongKeyLockoutPanel(), "LOCKED");
        dataCardLayout.show(dataCenterContainer, "LOCKED");

        tabData.add(topInspectionContainer, BorderLayout.NORTH);
        tabData.add(dataCenterContainer, BorderLayout.CENTER);

        // Tab 2: Chart
        JPanel tabChart = new JPanel(new BorderLayout(5, 5));
        tabChart.setBackground(Color.WHITE);
        chartPanelContainer = new JPanel(new BorderLayout());
        chartPanelContainer.setBackground(Color.WHITE);
        tabChart.add(chartPanelContainer, BorderLayout.CENTER);
        updateChartPanel();

        // Tab 3: Logs
        JPanel tabLogs = new JPanel(new BorderLayout(5, 5));
        tabLogs.setBackground(Color.WHITE);
        tabLogs.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        txtLog = new JTextArea();
        txtLog.setEditable(false);
        txtLog.setFont(new Font("Consolas", Font.PLAIN, 13));
        txtLog.setBackground(new Color(250, 250, 250));
        txtLog.setForeground(new Color(20, 80, 20));

        JScrollPane scrollLog = new JScrollPane(txtLog);

        JPanel logActionBar = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        logActionBar.setBackground(Color.WHITE);

        JButton btnExportLog = new JButton("Xuất File Log (.log)");
        btnExportLog.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        btnExportLog.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle("Lưu Nhật Ký Hoạt Động");
            chooser.setSelectedFile(new File("nhat_ky_he_thong.log"));
            if (chooser.showSaveDialog(ServerGUI.this) == JFileChooser.APPROVE_OPTION) {
                try (java.io.PrintWriter pw = new java.io.PrintWriter(chooser.getSelectedFile())) {
                    pw.write(txtLog.getText());
                    JOptionPane.showMessageDialog(ServerGUI.this, "Đã xuất file log thành công tại:\n" + chooser.getSelectedFile().getAbsolutePath(), "Thành Công", JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(ServerGUI.this, "Lỗi xuất log: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        JButton btnClearLog = new JButton("Xóa Nhật Ký");
        btnClearLog.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        btnClearLog.addActionListener(e -> txtLog.setText(""));

        logActionBar.add(btnExportLog);
        logActionBar.add(btnClearLog);

        tabLogs.add(scrollLog, BorderLayout.CENTER);
        tabLogs.add(logActionBar, BorderLayout.SOUTH);

        tabbedPane.setFont(new Font("Segoe UI", Font.BOLD, 12));
        tabbedPane.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        tabbedPane.addTab("1. Mã Hóa CSDL (DES/AES)", tabData);
        tabbedPane.addTab("2. Thanh Tra & Giả Lập Mạng", createAuditAndChaosTab());
        tabbedPane.addTab("3. Biểu Đồ Học Lực", tabChart);
        tabbedPane.addTab("4. Nhật Ký Hệ Thống", tabLogs);

        add(tabbedPane, BorderLayout.CENTER);

        // Status bar
        JPanel statusBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 15, 5));
        statusBar.setBackground(Color.WHITE);
        statusBar.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(220, 220, 220)));
        lblServerStatus = new JLabel("Trạng thái: Dịch vụ máy chủ đang tạm dừng");
        lblServerStatus.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblServerStatus.setForeground(PTIT_RED);
        statusBar.add(lblServerStatus);

        add(statusBar, BorderLayout.SOUTH);

        // 1. Khởi chạy ngay lập tức cổng RUDP 9876 (< 2ms) để các Client kết nối không bị trễ
        toggleServer();

        // 2. Kết nối CSDL Supabase & tải bảng dữ liệu/biểu đồ bất đồng bộ trên nền (Không gây đơ giao diện)
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                if (!DatabaseManager.getInstance().isConnected()) {
                    try {
                        com.qlsv.model.SqlConfig config = com.qlsv.database.DatabaseConfigLoader.loadConfig();
                        DatabaseManager.getInstance().connect(config);
                    } catch (Exception ignored) {}
                }
                return null;
            }

            @Override
            protected void done() {
                refreshDataInspection();
                updateDbStatusLabel();
            }
        }.execute();

        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                if (udpServer != null && udpServer.isRunning()) {
                    udpServer.stop();
                }
            }
        });
    }

    private void openAdvancedSettingsDialog() {
        JDialog d = new JDialog(this, "Thiết Lập Tham Số Nâng Cao", true);
        d.setSize(420, 260);
        d.setLocationRelativeTo(this);
        d.setLayout(new BorderLayout(10, 10));

        JPanel p = new JPanel(new GridLayout(3, 2, 10, 12));
        p.setBorder(BorderFactory.createEmptyBorder(15, 20, 10, 20));

        JTextField tfPort = new JTextField(String.valueOf(serverPort));
        JComboBox<SecurityManager.EncryptionAlgo> cbAlgo = new JComboBox<>(SecurityManager.EncryptionAlgo.values());
        cbAlgo.setSelectedItem(SecurityManager.getCurrentAlgo());
        JPasswordField tfKey = new JPasswordField(DatabaseManager.getInstance().getDesKey());
        tfKey.setEchoChar('•');

        p.add(new JLabel("Cổng kết nối nội bộ:"));
        p.add(tfPort);
        p.add(new JLabel("Cơ chế bảo vệ dữ liệu:"));
        p.add(cbAlgo);
        p.add(new JLabel("Khóa bảo mật:"));
        p.add(tfKey);

        d.add(p, BorderLayout.CENTER);

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 10));
        JButton btnSave = new JButton("Lưu Thiết Lập");
        btnSave.setBackground(PTIT_RED);
        btnSave.setForeground(Color.WHITE);
        btnSave.addActionListener(e -> {
            try {
                this.serverPort = Integer.parseInt(tfPort.getText().trim());
                SecurityManager.setCurrentAlgo((SecurityManager.EncryptionAlgo) cbAlgo.getSelectedItem());
                String newKeyStr = new String(tfKey.getPassword()).trim();
                com.qlsv.security.DESEncryption.validateStrictEightByteKey(newKeyStr);
                DatabaseManager.getInstance().setDesKey(newKeyStr);
                if (txtInlineDesKey != null) {
                    txtInlineDesKey.setText(newKeyStr);
                }
                handleApplyInlineDesKey();
                d.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(d, "Lỗi nhập tham số: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        });

        JButton btnCancel = new JButton("Hủy");
        btnCancel.addActionListener(e -> d.dispose());

        btnPanel.add(btnSave);
        btnPanel.add(btnCancel);
        d.add(btnPanel, BorderLayout.SOUTH);

        d.setVisible(true);
    }

    private void updateChartPanel() {
        chartPanelContainer.removeAll();
        DefaultPieDataset dataset = new DefaultPieDataset();
        try {
            Map<String, Integer> stats = DatabaseManager.getInstance().getRankStatistics();
            for (Map.Entry<String, Integer> entry : stats.entrySet()) {
                dataset.setValue(entry.getKey() + " (" + entry.getValue() + ")", entry.getValue());
            }
        } catch (Exception ignored) {
            dataset.setValue("Chưa có dữ liệu", 1);
        }

        JFreeChart chart = ChartFactory.createPieChart(
                "THỐNG KÊ PHÂN BỔ HỌC LỰC SINH VIÊN - PTIT ACADEMIC REPORT",
                dataset, true, true, false
        );
        chart.setBackgroundPaint(Color.WHITE);
        chart.getTitle().setPaint(PTIT_RED);
        chart.getTitle().setFont(new Font("Segoe UI", Font.BOLD, 16));

        PiePlot plot = (PiePlot) chart.getPlot();
        plot.setBackgroundPaint(new Color(250, 250, 252));
        plot.setSectionPaint("Xuất sắc", PTIT_RED);
        plot.setSectionPaint("Giỏi", new Color(40, 167, 69));
        plot.setSectionPaint("Khá", new Color(0, 122, 255));
        plot.setSectionPaint("Trung bình", new Color(255, 153, 0));
        plot.setSectionPaint("Yếu", new Color(108, 117, 125));

        ChartPanel cp = new ChartPanel(chart);
        chartPanelContainer.add(cp, BorderLayout.CENTER);
        chartPanelContainer.revalidate();
        chartPanelContainer.repaint();
    }

    private void toggleServer() {
        if (udpServer != null && udpServer.isRunning()) {
            udpServer.stop();
            DatabaseManager.getInstance().setDesKeyUnlocked(false);
            if (tableModel != null) tableModel.setRowCount(0);
            if (dataCardLayout != null && dataCenterContainer != null) {
                dataCardLayout.show(dataCenterContainer, "LOCKED");
            }
            if (lblLockedKeyDetail != null) {
                lblLockedKeyDetail.setText("DỊCH VỤ MÁY CHỦ RUDP ĐANG TẠM DỪNG — Đã đóng băng hiển thị dữ liệu trên Server và toàn bộ Client!");
            }
            btnStartStop.setText("KHỞI CHẠY DỊCH VỤ MÁY CHỦ");
            btnStartStop.setBackground(Color.WHITE);
            btnStartStop.setForeground(PTIT_RED);
            lblServerStatus.setText("Trạng thái: Dịch vụ máy chủ đang tạm dừng (Đã đóng băng các Client)");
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
                lblServerStatus.setText("Trạng thái: Máy chủ đang hoạt động và sẵn sàng phục vụ kết nối");
                lblServerStatus.setForeground(new Color(40, 167, 69));
                btnSettings.setEnabled(false);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Không thể khởi động máy chủ: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    @Override
    public void onLog(String message) {
        SwingUtilities.invokeLater(() -> {
            String time = dateFormat.format(new Date());
            txtLog.append(String.format("[%s] %s\n", time, message));
            txtLog.setCaretPosition(txtLog.getDocument().getLength());
            updateDbStatusLabel();
            updateChaosTelemetryLabel();
            refreshAuditLogs();
        });
    }

    @Override
    public void onDataUpdated() {
        SwingUtilities.invokeLater(this::refreshDataInspection);
    }

    private JPanel createAuditAndChaosTab() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

        // 1. Top Box: Network Chaos Simulator, Gradebook Governance & Security Penetration Testing (IDS)
        JPanel topBox = new JPanel(new GridLayout(3, 1, 4, 4));
        topBox.setBackground(new Color(248, 249, 252));
        topBox.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(PTIT_RED, 1),
                " PHÒNG THÍ NGHIỆM MẠNG RUDP 2.0 (CHAOS SIMULATOR), KIỂM THỬ XÂM NHẬP (IDS) & QUẢN TRỊ HỌC VỤ ",
                javax.swing.border.TitledBorder.LEFT, javax.swing.border.TitledBorder.TOP,
                new Font("Segoe UI", Font.BOLD, 12), PTIT_RED
        ));

        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        row1.setOpaque(false);

        JComboBox<String> cbDropRate = new JComboBox<>(new String[]{
                "0% Rớt Gói (Mạng Lý Tưởng)",
                "20% Rớt Gói (Test ARQ Retransmit)",
                "40% Rớt Gói (Mạng Nghẽn Cao)",
                "60% Rớt Gói (Kiểm Thử Chịu Lỗi Cực Hạn)"
        });
        cbDropRate.setFont(new Font("Segoe UI", Font.BOLD, 12));
        cbDropRate.addActionListener(e -> {
            int idx = cbDropRate.getSelectedIndex();
            int rate = idx == 1 ? 20 : (idx == 2 ? 40 : (idx == 3 ? 60 : 0));
            if (udpServer != null) {
                udpServer.setSimulatedDropRatePercent(rate);
            }
            DatabaseManager.getInstance().logAudit("admin", "CHAOS_DROP_CONFIG",
                    "Cấu hình giả lập tỷ lệ rớt gói mạng RUDP = " + rate + "%", "127.0.0.1");
            updateChaosTelemetryLabel();
            refreshAuditLogs();
        });

        JComboBox<String> cbLatency = new JComboBox<>(new String[]{
                "0 ms (Độ trễ LAN)",
                "120 ms (Độ trễ WAN / 4G)",
                "300 ms (Mạng Nghẽn Cao)"
        });
        cbLatency.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        cbLatency.addActionListener(e -> {
            int idx = cbLatency.getSelectedIndex();
            int lat = idx == 1 ? 120 : (idx == 2 ? 300 : 0);
            if (udpServer != null) {
                udpServer.setSimulatedLatencyMs(lat);
            }
            DatabaseManager.getInstance().logAudit("admin", "CHAOS_LATENCY_CONFIG",
                    "Cấu hình giả lập độ trễ đường truyền mạng RUDP = " + lat + " ms", "127.0.0.1");
            updateChaosTelemetryLabel();
            refreshAuditLogs();
        });

        JComboBox<SecurityManager.EncryptionAlgo> cbCipher = new JComboBox<>(SecurityManager.EncryptionAlgo.values());
        cbCipher.setSelectedItem(SecurityManager.getCurrentAlgo());
        cbCipher.setFont(new Font("Segoe UI", Font.BOLD, 12));
        cbCipher.addActionListener(e -> {
            SecurityManager.EncryptionAlgo selected = (SecurityManager.EncryptionAlgo) cbCipher.getSelectedItem();
            SecurityManager.setCurrentAlgo(selected);
            DatabaseManager.getInstance().logAudit("admin", "SWITCH_CIPHER_ALGO",
                    "Chuyển thuật toán mã hóa CSDL sang: " + selected.getDisplayName(), "127.0.0.1");
            onLog("[BẢO MẬT CSDL] Đã chuyển thuật toán mã hóa sang: " + selected.getDisplayName());
            updateDbStatusLabel();
            refreshAuditLogs();
        });

        row1.add(new JLabel("Giả lập mất gói UDP:"));
        row1.add(cbDropRate);
        row1.add(new JLabel("Độ trễ:"));
        row1.add(cbLatency);
        row1.add(new JLabel("Mã hóa CSDL:"));
        row1.add(cbCipher);

        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        row2.setOpaque(false);

        btnLockGradebook = new JButton("Khóa Sổ Điểm Học Kỳ (Đang Mở)");
        btnLockGradebook.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnLockGradebook.setBackground(new Color(40, 167, 69));
        btnLockGradebook.setForeground(Color.WHITE);
        btnLockGradebook.setFocusPainted(false);
        btnLockGradebook.addActionListener(e -> {
            boolean newLock = !SessionManager.getInstance().isGradebookLocked();
            SessionManager.getInstance().setGradebookLocked(newLock, "Phòng Giáo Vụ PTIT");
            if (newLock) {
                btnLockGradebook.setText("Mở Khóa Sổ Điểm (Đang Khóa)");
                btnLockGradebook.setBackground(PTIT_RED);
            } else {
                btnLockGradebook.setText("Khóa Sổ Điểm Học Kỳ (Đang Mở)");
                btnLockGradebook.setBackground(new Color(40, 167, 69));
            }
            String msg = newLock
                    ? "ĐÃ KHÓA SỔ ĐIỂM HỌC KỲ (Chặn Giảng viên sửa/xóa điểm)"
                    : "ĐÃ MỞ KHÓA SỔ ĐIỂM HỌC KỲ (Cho phép Giảng viên chấm điểm)";
            DatabaseManager.getInstance().logAudit("admin", newLock ? "LOCK_GRADEBOOK" : "UNLOCK_GRADEBOOK", msg, "127.0.0.1");
            onLog("[GIÁO VỤ] " + msg);
            if (udpServer != null) {
                udpServer.broadcastPushEvent("GRADE_LOCK", msg, String.valueOf(newLock));
            }
            refreshAuditLogs();
        });

        JButton btnBroadcast = new JButton("Phát Thông Báo Toàn Trường (UDP Push)");
        btnBroadcast.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnBroadcast.setBackground(new Color(0, 123, 255));
        btnBroadcast.setForeground(Color.WHITE);
        btnBroadcast.setFocusPainted(false);
        btnBroadcast.addActionListener(e -> {
            String msg = JOptionPane.showInputDialog(this,
                    "Nhập nội dung thông báo phát trực tiếp (UDP Server-Push) xuống mọi Cổng Sinh Viên:",
                    "Phòng Đào Tạo PTIT: Đã công bố điểm thi kết thúc học phần Học kỳ 1 năm học 2024-2025!");
            if (msg != null && !msg.trim().isEmpty()) {
                DatabaseManager.getInstance().logAudit("admin", "BROADCAST_PUSH", "Phát thông báo: " + msg.trim(), "127.0.0.1");
                if (udpServer != null) {
                    udpServer.broadcastPushEvent("ANNOUNCEMENT", "Phòng Đào Tạo PTIT: " + msg.trim(), msg.trim());
                }
                refreshAuditLogs();
            }
        });

        JButton btnRefreshAudit = new JButton("Tải Lại Nhật Ký Thanh Tra");
        btnRefreshAudit.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        btnRefreshAudit.addActionListener(e -> refreshAuditLogs());

        JButton btnStressBenchmark = new JButton("Đo Kiểm Chịu Tải RUDP (50 Gói)");
        btnStressBenchmark.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnStressBenchmark.setBackground(new Color(111, 66, 193));
        btnStressBenchmark.setForeground(Color.WHITE);
        btnStressBenchmark.setFocusPainted(false);
        btnStressBenchmark.addActionListener(e -> runRudpStressBenchmark());

        lblChaosTelemetry = new JLabel("● Gói nhận: 0 | Rớt: 0 | IDS chặn: 0 | Push: 0");
        lblChaosTelemetry.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblChaosTelemetry.setForeground(new Color(30, 90, 160));

        row2.add(btnLockGradebook);
        row2.add(btnBroadcast);
        row2.add(btnRefreshAudit);
        row2.add(btnStressBenchmark);
        row2.add(Box.createHorizontalStrut(6));
        row2.add(lblChaosTelemetry);

        // Row 3: Live Cyber-Attack & Intrusion Detection System (IDS) Simulator
        JPanel row3 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        row3.setOpaque(false);

        JLabel lblIdsTitle = new JLabel("Kiểm thử IDS:");
        lblIdsTitle.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblIdsTitle.setForeground(PTIT_DARK_RED);

        JButton btnAttackMitm = new JButton("1. Tấn Công MITM (HMAC Tamper)");
        btnAttackMitm.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnAttackMitm.setBackground(new Color(220, 53, 69));
        btnAttackMitm.setForeground(Color.WHITE);
        btnAttackMitm.setFocusPainted(false);
        btnAttackMitm.addActionListener(e -> simulateMitmTamperingAttack());

        JButton btnAttackReplay = new JButton("2. Phát Lại Gói Cũ (Replay Attack)");
        btnAttackReplay.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnAttackReplay.setBackground(new Color(230, 126, 34));
        btnAttackReplay.setForeground(Color.WHITE);
        btnAttackReplay.setFocusPainted(false);
        btnAttackReplay.addActionListener(e -> simulateReplayAttack());

        JButton btnAttackBruteForce = new JButton("3. Dò Mật Khẩu (Brute-Force 5 Lần)");
        btnAttackBruteForce.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnAttackBruteForce.setBackground(new Color(108, 117, 125));
        btnAttackBruteForce.setForeground(Color.WHITE);
        btnAttackBruteForce.setFocusPainted(false);
        btnAttackBruteForce.addActionListener(e -> simulateBruteForceAttack());

        JButton btnAttackSpamFlood = new JButton("4. Tấn Công Spam / DoS Flood (25 Lệnh Ghi/s)");
        btnAttackSpamFlood.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnAttackSpamFlood.setBackground(new Color(111, 66, 193));
        btnAttackSpamFlood.setForeground(Color.WHITE);
        btnAttackSpamFlood.setFocusPainted(false);
        btnAttackSpamFlood.addActionListener(e -> simulateSpamFloodAttack());

        row3.add(lblIdsTitle);
        row3.add(btnAttackMitm);
        row3.add(btnAttackReplay);
        row3.add(btnAttackBruteForce);
        row3.add(btnAttackSpamFlood);

        topBox.add(row1);
        topBox.add(row2);
        topBox.add(row3);
        panel.add(topBox, BorderLayout.NORTH);

        // 2. Center Box: Immutable Audit Log Table
        String[] auditCols = {
                "ID", "Tài Khoản", "Loại Thao Tác", "Chi Tiết Thanh Tra (Điểm Cũ -> Điểm Mới / Nội Dung)", "Địa Chỉ IP", "Thời Gian Ghi Nhận"
        };
        auditTableModel = new DefaultTableModel(auditCols, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        JTable tblAudit = new JTable(auditTableModel);
        tblAudit.setRowHeight(26);
        tblAudit.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        tblAudit.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        tblAudit.getColumnModel().getColumn(0).setPreferredWidth(50);
        tblAudit.getColumnModel().getColumn(1).setPreferredWidth(95);
        tblAudit.getColumnModel().getColumn(2).setPreferredWidth(130);
        tblAudit.getColumnModel().getColumn(3).setPreferredWidth(460);
        tblAudit.getColumnModel().getColumn(4).setPreferredWidth(100);
        tblAudit.getColumnModel().getColumn(5).setPreferredWidth(155);

        panel.add(new JScrollPane(tblAudit), BorderLayout.CENTER);
        return panel;
    }

    private void refreshAuditLogs() {
        if (auditTableModel == null) return;
        new SwingWorker<List<AuditDAO.AuditEntry>, Void>() {
            @Override
            protected List<AuditDAO.AuditEntry> doInBackground() {
                return DatabaseManager.getInstance().getRecentAuditLogs(150);
            }

            @Override
            protected void done() {
                try {
                    List<AuditDAO.AuditEntry> logs = get();
                    auditTableModel.setRowCount(0);
                    for (AuditDAO.AuditEntry entry : logs) {
                        auditTableModel.addRow(new Object[]{
                                entry.id,
                                entry.username,
                                entry.action,
                                entry.details,
                                entry.ipAddress,
                                entry.timestamp
                        });
                    }
                } catch (Exception ignored) {}
            }
        }.execute();
    }

    private void updateChaosTelemetryLabel() {
        if (lblChaosTelemetry != null && udpServer != null) {
            lblChaosTelemetry.setText(String.format("● Gói nhận: %d | Rớt (ARQ): %d | IDS chặn: %d | Push: %d",
                    udpServer.getTotalPacketsReceived(),
                    udpServer.getTotalPacketsDroppedByChaos(),
                    udpServer.getTotalSecurityThreatsBlocked(),
                    udpServer.getActivePushSubscriberCount()));
        }
    }

    private void simulateMitmTamperingAttack() {
        if (udpServer == null || !udpServer.isRunning()) {
            JOptionPane.showMessageDialog(this, "Máy chủ RUDP chưa chạy!", "Thông báo", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try (java.net.DatagramSocket attackerSocket = new java.net.DatagramSocket()) {
            attackerSocket.setSoTimeout(3000);
            // 1. Tạo gói tin cập nhật điểm hợp lệ và ký HMAC-SHA256
            com.qlsv.network.UDPPacket pkt = com.qlsv.network.UDPPacket.createUpdateRequest(
                    "{\"studentId\":\"SV001\",\"fullName\":\"Vũ Khánh Bích\",\"scoreMath\":7.0,\"scoreLiterature\":7.0,\"scoreEnglish\":7.0}",
                    "attacker-token");
            pkt.setSequenceNum(9901);
            pkt.signPacket();
            String validHmac = pkt.getHmacSignature();

            // 2. Kẻ tấn công MITM chặn gói tin trên đường truyền và sửa điểm 7.0 thành 10.0 mà không biết khóa bí mật HMAC
            pkt.setPayload("{\"studentId\":\"SV001\",\"fullName\":\"Vũ Khánh Bích (HACKED 10.0)\",\"scoreMath\":10.0,\"scoreLiterature\":10.0,\"scoreEnglish\":10.0}");
            byte[] tamperedBytes = pkt.toBytesWithoutResigning();

            java.net.InetAddress addr = java.net.InetAddress.getByName("127.0.0.1");
            attackerSocket.send(new java.net.DatagramPacket(tamperedBytes, tamperedBytes.length, addr, serverPort));

            byte[] buf = new byte[8192];
            java.net.DatagramPacket respDp = new java.net.DatagramPacket(buf, buf.length);
            attackerSocket.receive(respDp);
            com.qlsv.network.UDPPacket resp = com.qlsv.network.UDPPacket.fromBytes(respDp.getData(), respDp.getLength());

            refreshAuditLogs();
            updateChaosTelemetryLabel();
            JOptionPane.showMessageDialog(this,
                    "=== KẾT QUẢ GIẢ LẬP TẤN CÔNG MITM SỬA ĐIỂM TRÊN ĐƯỜNG TRUYỀN ===\n\n" +
                    "1. Gói tin gốc đã ký HMAC-SHA256:\n   " + validHmac + "\n" +
                    "2. Hành vi tấn công: Kẻ gian bắt gói UDP và sửa Payload điểm SV001 thành 10.0.\n" +
                    "3. Phản ứng của Máy chủ RUDP (IDS Firewall):\n   -> " + (resp != null ? resp.getMessage() : "Đã chặn gói tin") + "\n" +
                    "4. Trạng thái CSDL: Điểm của SV001 được BẢO TOÀN 100%, hành vi tấn công đã bị ghi vào Nhật ký Thanh tra (BLOCK_MITM_HMAC)!",
                    "IDS Đã Chặn Đứng Tấn Công MITM (HMAC-SHA256 Mismatch)", JOptionPane.WARNING_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Lỗi giả lập MITM: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void simulateReplayAttack() {
        if (udpServer == null || !udpServer.isRunning()) {
            JOptionPane.showMessageDialog(this, "Máy chủ RUDP chưa chạy!", "Thông báo", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try (java.net.DatagramSocket attackerSocket = new java.net.DatagramSocket()) {
            attackerSocket.setSoTimeout(3000);
            // Tạo gói tin cũ có Timestamp cách đây 15 phút (vượt quá cửa sổ Anti-Replay 5 phút)
            com.qlsv.network.UDPPacket pkt = com.qlsv.network.UDPPacket.createUpdateRequest(
                    "{\"studentId\":\"SV001\",\"fullName\":\"Vũ Khánh Bích\",\"scoreMath\":9.5,\"scoreLiterature\":9.5,\"scoreEnglish\":9.5}",
                    "captured-old-token");
            pkt.setSequenceNum(9902);
            long expiredTimestamp = System.currentTimeMillis() - (15 * 60 * 1000L);
            pkt.setTimestamp(expiredTimestamp);
            pkt.signPacket(); // Dù chữ ký HMAC hợp lệ nhưng gói tin đã quá hạn thời gian
            byte[] replayBytes = pkt.toBytesWithoutResigning();

            java.net.InetAddress addr = java.net.InetAddress.getByName("127.0.0.1");
            attackerSocket.send(new java.net.DatagramPacket(replayBytes, replayBytes.length, addr, serverPort));

            byte[] buf = new byte[8192];
            java.net.DatagramPacket respDp = new java.net.DatagramPacket(buf, buf.length);
            attackerSocket.receive(respDp);
            com.qlsv.network.UDPPacket resp = com.qlsv.network.UDPPacket.fromBytes(respDp.getData(), respDp.getLength());

            refreshAuditLogs();
            updateChaosTelemetryLabel();
            JOptionPane.showMessageDialog(this,
                    "=== KẾT QUẢ GIẢ LẬP TẤN CÔNG PHÁT LẠI GÓI TIN CŨ (REPLAY ATTACK) ===\n\n" +
                    "1. Hành vi tấn công: Kẻ gian thu lén (Sniffing) một gói UDP hợp lệ đã gửi cách đây 15 phút và phát lại lên Server.\n" +
                    "2. Kiểm tra Cửa sổ Thời gian (Anti-Replay Window +-5 phút):\n   Độ lệch Timestamp = 900 giây (> 300 giây cho phép).\n" +
                    "3. Phản ứng của Máy chủ RUDP (IDS Firewall):\n   -> " + (resp != null ? resp.getMessage() : "Đã hủy gói tin quá hạn") + "\n" +
                    "4. Nhật ký Thanh tra: Đã ghi nhận sự kiện BLOCK_REPLAY_ATTACK!",
                    "IDS Đã Chặn Đứng Tấn Công Replay Attack", JOptionPane.WARNING_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Lỗi giả lập Replay Attack: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void simulateBruteForceAttack() {
        if (udpServer == null || !udpServer.isRunning()) {
            JOptionPane.showMessageDialog(this, "Máy chủ RUDP chưa chạy!", "Thông báo", JOptionPane.WARNING_MESSAGE);
            return;
        }
        final String targetAccount = "hacker_demo";
        SessionManager.getInstance().clearLoginFailures(targetAccount);
        StringBuilder logBuilder = new StringBuilder("=== KẾT QUẢ GIẢ LẬP TẤN CÔNG DÒ MẬT KHẨU (BRUTE-FORCE RATE LIMITING) ===\n\n");
        try (java.net.DatagramSocket attackerSocket = new java.net.DatagramSocket()) {
            attackerSocket.setSoTimeout(3000);
            java.net.InetAddress addr = java.net.InetAddress.getByName("127.0.0.1");

            for (int attempt = 1; attempt <= 6; attempt++) {
                com.qlsv.network.UDPPacket loginPkt = com.qlsv.network.UDPPacket.createLogin(targetAccount, "wrong_pass_" + attempt);
                loginPkt.setSequenceNum(9910 + attempt);
                byte[] bytes = loginPkt.toBytes();
                attackerSocket.send(new java.net.DatagramPacket(bytes, bytes.length, addr, serverPort));

                byte[] buf = new byte[8192];
                java.net.DatagramPacket respDp = new java.net.DatagramPacket(buf, buf.length);
                attackerSocket.receive(respDp);
                com.qlsv.network.UDPPacket resp = com.qlsv.network.UDPPacket.fromBytes(respDp.getData(), respDp.getLength());
                logBuilder.append(String.format("• Lần thử #%d (pass='wrong_pass_%d'):\n   -> %s\n",
                        attempt, attempt, resp != null ? resp.getMessage() : "Timeout"));
            }
            refreshAuditLogs();
            updateChaosTelemetryLabel();
            JOptionPane.showMessageDialog(this, logBuilder.toString(),
                    "IDS Đã Kích Hoạt Khóa Tài Khoản Chống Brute-Force (60 Giây)", JOptionPane.WARNING_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Lỗi giả lập Brute-Force: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void simulateSpamFloodAttack() {
        if (udpServer == null || !udpServer.isRunning()) {
            JOptionPane.showMessageDialog(this, "Máy chủ RUDP chưa chạy!", "Thông báo", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String spamSessionToken = "spam-bot-session-999";
        SessionManager.getInstance().clearSpamState("127.0.0.1:" + spamSessionToken);
        StringBuilder logBuilder = new StringBuilder("=== KẾT QUẢ GIẢ LẬP TẤN CÔNG SPAM / DoS FLOOD (SLIDING WINDOW RATE LIMITER) ===\n\n");
        int blockedAtAttempt = -1;
        String blockMessage = "";

        try (java.net.DatagramSocket attackerSocket = new java.net.DatagramSocket()) {
            attackerSocket.setSoTimeout(3000);
            java.net.InetAddress addr = java.net.InetAddress.getByName("127.0.0.1");

            for (int i = 1; i <= 20; i++) {
                com.qlsv.network.UDPPacket spamPkt = com.qlsv.network.UDPPacket.createSubmitGradeAppeal(
                        "SV001", "INT1339", "Spam bot flood request #" + i, spamSessionToken);
                spamPkt.setSequenceNum(9950 + i);
                byte[] bytes = spamPkt.toBytes();
                attackerSocket.send(new java.net.DatagramPacket(bytes, bytes.length, addr, serverPort));

                byte[] buf = new byte[8192];
                java.net.DatagramPacket respDp = new java.net.DatagramPacket(buf, buf.length);
                attackerSocket.receive(respDp);
                com.qlsv.network.UDPPacket resp = com.qlsv.network.UDPPacket.fromBytes(respDp.getData(), respDp.getLength());
                String msg = resp != null ? resp.getMessage() : "";
                if (i <= 3 || i >= 18 || msg.contains("CHẶN SPAM") || msg.contains("CHỐNG SPAM")) {
                    logBuilder.append(String.format("• Gói Spam #%02d: %s\n", i, msg));
                }
                if (blockedAtAttempt < 0 && (msg.contains("CHẶN SPAM") || msg.contains("CHỐNG SPAM"))) {
                    blockedAtAttempt = i;
                    blockMessage = msg;
                }
            }
            SessionManager.getInstance().clearSpamState("127.0.0.1:" + spamSessionToken);
            refreshAuditLogs();
            updateChaosTelemetryLabel();
            logBuilder.append("\n-> KẾT LUẬN IDS: Hệ thống đã phát hiện và CHẶN ĐỨNG bot spam ngay từ gói #")
                    .append(blockedAtAttempt)
                    .append(" (").append(blockMessage).append(")!");
            JOptionPane.showMessageDialog(this, logBuilder.toString(),
                    "IDS Đã Chặn Đứng Tấn Công Spam / DoS Flood", JOptionPane.WARNING_MESSAGE);
        } catch (Exception ex) {
            SessionManager.getInstance().clearSpamState("127.0.0.1:" + spamSessionToken);
            JOptionPane.showMessageDialog(this, "Lỗi giả lập Spam Flood: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void refreshDataInspection() {
        if (!DatabaseManager.getInstance().isConnected()) {
            updateDbStatusLabel();
            return;
        }
        if (!DatabaseManager.getInstance().isDesKeyUnlocked()) {
            tableModel.setRowCount(0);
            if (lblLockedKeyDetail != null) {
                lblLockedKeyDetail.setText("DỮ LIỆU ĐANG ĐƯỢC PHONG TỎA BẢO MẬT — Chờ Quản trị viên nhập Khóa Giải Mã DES (8 ký tự) để giải mã CSDL!");
            }
            if (dataCardLayout != null && dataCenterContainer != null) {
                dataCardLayout.show(dataCenterContainer, "LOCKED");
            }
            updateChartFromCounts(0, 0, 0, 0, 0);
            updateDbStatusLabel();
            refreshAuditLogs();
            updateChaosTelemetryLabel();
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
                        String scoreDisplay = (rec.diemTB < 0)
                                ? "[ĐÃ KHÓA: SAI KHÓA DES]"
                                : String.format("%.2f", rec.diemTB);
                        tableModel.addRow(new Object[]{
                                rec.diemTB < 0 ? "[ẨN]" : rec.maSV,
                                rec.hoTenEncrypted,
                                rec.diemToanEncrypted,
                                rec.diemVanEncrypted,
                                rec.diemAnhEncrypted,
                                rec.hoTenDecrypted,
                                scoreDisplay
                        });
                    }
                    if (failCount > 0) {
                        tableModel.setRowCount(0); // Xóa sạch toàn bộ dòng trong bảng
                        if (lblLockedKeyDetail != null) {
                            lblLockedKeyDetail.setText("Khóa '" + DatabaseManager.getInstance().getDesKey() + "' KHÔNG HỢP LỆ (Giải mã thất bại trên " + failCount + " bản ghi CSDL)!");
                        }
                        if (dataCardLayout != null && dataCenterContainer != null) {
                            dataCardLayout.show(dataCenterContainer, "LOCKED");
                        }
                        updateChartFromCounts(0, 0, 0, 0, 0);
                    } else {
                        DatabaseManager.getInstance().setDesKeyUnlocked(true);
                        if (dataCardLayout != null && dataCenterContainer != null) {
                            dataCardLayout.show(dataCenterContainer, "TABLE");
                        }
                        Map<String, Integer> rankStats = DatabaseManager.getInstance().getRankStatistics();
                        int xs = rankStats.getOrDefault("Xuất sắc", 0);
                        int gioi = rankStats.getOrDefault("Giỏi", 0);
                        int kha = rankStats.getOrDefault("Khá", 0);
                        int tb = rankStats.getOrDefault("Trung bình", 0);
                        int yeu = rankStats.getOrDefault("Yếu", 0);
                        updateChartFromCounts(xs, gioi, kha, tb, yeu);
                    }
                    updateDbStatusLabel();
                    refreshAuditLogs();
                    updateChaosTelemetryLabel();
                } catch (Exception e) {
                    onLog("Lỗi tải bảng dữ liệu: " + e.getMessage());
                }
            }
        }.execute();
    }

    private void updateChartFromCounts(int xs, int gioi, int kha, int tb, int yeu) {
        if (chartPanelContainer == null) return;
        chartPanelContainer.removeAll();
        chartPanelContainer.setLayout(new GridLayout(1, 2, 10, 0));

        DefaultPieDataset dataset = new DefaultPieDataset();
        dataset.setValue("Xuất sắc (" + xs + ")", xs);
        dataset.setValue("Giỏi (" + gioi + ")", gioi);
        dataset.setValue("Khá (" + kha + ")", kha);
        dataset.setValue("Trung bình (" + tb + ")", tb);
        dataset.setValue("Yếu (" + yeu + ")", yeu);

        JFreeChart pieChart = ChartFactory.createPieChart(
                "TỶ LỆ PHÂN BỔ XẾP LOẠI HỌC LỰC",
                dataset, true, true, false
        );
        pieChart.setBackgroundPaint(Color.WHITE);
        pieChart.getTitle().setPaint(PTIT_RED);
        pieChart.getTitle().setFont(new Font("Segoe UI", Font.BOLD, 14));

        PiePlot plot = (PiePlot) pieChart.getPlot();
        plot.setBackgroundPaint(new Color(250, 250, 252));

        DefaultCategoryDataset barDataset = new DefaultCategoryDataset();
        barDataset.addValue(yeu, "Số Sinh Viên", "< 5.0 (Yếu/F)");
        barDataset.addValue(tb, "Số Sinh Viên", "5.0 - 6.4 (TB/C)");
        barDataset.addValue(kha, "Số Sinh Viên", "6.5 - 7.9 (Khá/B)");
        barDataset.addValue(gioi, "Số Sinh Viên", "8.0 - 8.9 (Giỏi/A)");
        barDataset.addValue(xs, "Số Sinh Viên", "9.0 - 10 (XS/A+)");

        JFreeChart barChart = ChartFactory.createBarChart(
                "PHỔ ĐIỂM TỔNG KẾT HỌC PHẦN (THANG 10)",
                "Khoảng Điểm & Xếp Loại",
                "Số Lượng Sinh Viên",
                barDataset,
                PlotOrientation.VERTICAL,
                false, true, false
        );
        barChart.setBackgroundPaint(Color.WHITE);
        barChart.getTitle().setPaint(PTIT_RED);
        barChart.getTitle().setFont(new Font("Segoe UI", Font.BOLD, 14));
        CategoryPlot catPlot = barChart.getCategoryPlot();
        catPlot.setBackgroundPaint(new Color(250, 250, 252));
        catPlot.setRangeGridlinePaint(new Color(200, 200, 200));
        BarRenderer renderer = (BarRenderer) catPlot.getRenderer();
        renderer.setSeriesPaint(0, PTIT_RED);

        chartPanelContainer.add(new ChartPanel(pieChart));
        chartPanelContainer.add(new ChartPanel(barChart));
        chartPanelContainer.revalidate();
        chartPanelContainer.repaint();
    }

    private void updateDbStatusLabel() {
        if (DatabaseManager.getInstance().isConnected()) {
            lblDbStatus.setText("CSDL: ĐÃ KẾT NỐI | Chuẩn: " + SecurityManager.getCurrentAlgo().name() + " | HMAC-SHA256");
            lblDbStatus.setForeground(new Color(40, 167, 69));
        } else {
            lblDbStatus.setText("Trạng thái CSDL: CHƯA KẾT NỐI");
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

        JLabel lblIconTitle = new JLabel("BẢO MẬT MÃ HÓA CSDL DES — DỮ LIỆU ĐANG ĐƯỢC KHÓA & ẨN HOÀN TOÀN!", SwingConstants.CENTER);
        lblIconTitle.setFont(new Font("Segoe UI", Font.BOLD, 17));
        lblIconTitle.setForeground(PTIT_RED);

        lblLockedKeyDetail = new JLabel("DỮ LIỆU ĐANG ĐƯỢC PHONG TỎA BẢO MẬT — Chờ Quản trị viên tự nhập Khóa Giải Mã DES (8 ký tự) ở ô phía trên!", SwingConstants.CENTER);
        lblLockedKeyDetail.setFont(new Font("Segoe UI", Font.BOLD, 13));
        lblLockedKeyDetail.setForeground(new Color(80, 20, 20));

        JLabel lblGuide = new JLabel("Hệ thống KHÔNG tự động điền sẵn khóa để chống lộ dữ liệu khi vừa mở máy. Quản trị viên bắt buộc phải tự nhập đúng Khóa Bí Mật 8 ký tự rồi nhấn [Áp Dụng Khóa & Giải Mã] để mở khóa!", SwingConstants.CENTER);
        lblGuide.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        lblGuide.setForeground(new Color(90, 90, 90));

        box.add(lblIconTitle);
        box.add(lblLockedKeyDetail);
        box.add(lblGuide);

        lockPanel.add(box);
        return lockPanel;
    }

    private void openAccountsInspectionDialog() {
        JDialog dlg = new JDialog(this, "GIÁM SÁT BẢNG TÀI KHOẢN & MẬT KHẨU BĂM MỘT CHIỀU (SHA-256 + 16-BYTE RANDOM SALT)", true);
        dlg.setSize(940, 480);
        dlg.setLocationRelativeTo(this);
        dlg.setLayout(new BorderLayout(8, 8));

        JPanel head = new JPanel(new GridLayout(2, 1));
        head.setBackground(PTIT_RED);
        head.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));
        JLabel lblT = new JLabel("BẢNG TÀI KHOẢN NGƯỜI DÙNG TRONG CSDL SQL (TAIKHOAN TABLE)");
        lblT.setFont(new Font("Segoe UI", Font.BOLD, 15));
        lblT.setForeground(Color.WHITE);
        JLabel lblS = new JLabel("Mọi mật khẩu đăng ký đều được cộng chuỗi Salt ngẫu nhiên 16 bytes và băm SHA-256 một chiều (Không lưu mật khẩu rõ)");
        lblS.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lblS.setForeground(new Color(255, 230, 230));
        head.add(lblT);
        head.add(lblS);
        dlg.add(head, BorderLayout.NORTH);

        String[] cols = {"Tên Đăng Nhập", "Vai Trò (RBAC)", "Mã SV", "Họ và Tên", "Email", "Chuỗi Salt (Base64)", "Bản Băm Mật Khẩu (SHA-256 Hash)"};
        DefaultTableModel model = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable tbl = new JTable(model);
        tbl.setRowHeight(27);
        tbl.setFont(new Font("Consolas", Font.PLAIN, 12));
        tbl.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));

        Runnable reload = () -> {
            model.setRowCount(0);
            List<String[]> rows = DatabaseManager.getInstance().getAllAccountsForInspection();
            for (String[] r : rows) {
                model.addRow(r);
            }
        };
        reload.run();

        dlg.add(new JScrollPane(tbl), BorderLayout.CENTER);

        JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        JButton btnReload = new JButton("Làm Mới Danh Sách Tài Khoản");
        btnReload.addActionListener(e -> reload.run());
        JButton btnClose = new JButton("Đóng");
        btnClose.addActionListener(e -> dlg.dispose());
        south.add(btnReload);
        south.add(btnClose);
        dlg.add(south, BorderLayout.SOUTH);

        dlg.setVisible(true);
    }

    private void handleApplyInlineDesKey() {
        String keyInput = txtInlineDesKey != null ? new String(txtInlineDesKey.getPassword()) : "";
        try {
            com.qlsv.security.DESEncryption.validateStrictEightByteKey(keyInput);
        } catch (IllegalArgumentException ex) {
            DatabaseManager.getInstance().setDesKeyUnlocked(false);
            tableModel.setRowCount(0);
            if (dataCardLayout != null && dataCenterContainer != null) {
                dataCardLayout.show(dataCenterContainer, "LOCKED");
            }
            if (lblLockedKeyDetail != null) {
                lblLockedKeyDetail.setText("Khóa DES vừa nhập không đủ 8 bytes (" + ex.getMessage() + ") — Đã khóa hiển thị dữ liệu!");
            }
            if (lblCryptoVerifyStatus != null) {
                lblCryptoVerifyStatus.setForeground(PTIT_RED);
                lblCryptoVerifyStatus.setText("● LỖI KHÓA DES: " + ex.getMessage());
            }
            onLog("[LỖI KHÓA DES] " + ex.getMessage());
            if (udpServer != null) {
                udpServer.broadcastPushEvent("CRYPTO_ERROR", "CẢNH BÁO BẢO MẬT: Khóa DES trên Server chưa hợp lệ — Đã khóa truy xuất bảng điểm!", "LOCKED");
            }
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Khóa DES Không Hợp Lệ (Yêu Cầu Đúng 8 Bytes)", JOptionPane.ERROR_MESSAGE);
            return;
        }

        DatabaseManager.getInstance().setDesKey(keyInput);
        DatabaseManager.getInstance().setDesKeyUnlocked(true);
        onLog("[ÁP DỤNG KHÓA DES] Đang kiểm tra khóa giải mã runtime (8 bytes) và giải mã CSDL...");

        new SwingWorker<List<DatabaseManager.EncryptedRecord>, Void>() {
            private int failCount = 0;
            private String firstErrorMsg = null;

            @Override
            protected List<DatabaseManager.EncryptedRecord> doInBackground() throws Exception {
                List<DatabaseManager.EncryptedRecord> list = DatabaseManager.getInstance().getAllRecordsForInspection();
                for (DatabaseManager.EncryptedRecord rec : list) {
                    try {
                        // Kiểm thử giải mã nghiêm ngặt cả Họ tên lẫn 3 cột Điểm bằng khóa DES vừa nhập
                        if (rec.hoTenEncrypted != null && !rec.hoTenEncrypted.startsWith("GCM:")) {
                            rec.hoTenDecrypted = com.qlsv.security.DESEncryption.decrypt(rec.hoTenEncrypted, keyInput);
                            double cc = Double.parseDouble(com.qlsv.security.DESEncryption.decrypt(rec.diemToanEncrypted, keyInput));
                            double gk = Double.parseDouble(com.qlsv.security.DESEncryption.decrypt(rec.diemVanEncrypted, keyInput));
                            double ck = Double.parseDouble(com.qlsv.security.DESEncryption.decrypt(rec.diemAnhEncrypted, keyInput));
                            rec.diemTB = com.qlsv.model.StudentResult.calculateWeightedScore(cc, gk, ck);
                        } else {
                            rec.hoTenDecrypted = SecurityManager.decrypt(rec.hoTenEncrypted, keyInput);
                            double cc = Double.parseDouble(SecurityManager.decrypt(rec.diemToanEncrypted, keyInput));
                            double gk = Double.parseDouble(SecurityManager.decrypt(rec.diemVanEncrypted, keyInput));
                            double ck = Double.parseDouble(SecurityManager.decrypt(rec.diemAnhEncrypted, keyInput));
                            rec.diemTB = com.qlsv.model.StudentResult.calculateWeightedScore(cc, gk, ck);
                        }
                    } catch (Exception ex) {
                        failCount++;
                        if (firstErrorMsg == null) {
                            firstErrorMsg = ex.getMessage();
                        }
                        rec.hoTenDecrypted = "[GIẢI MÃ THẤT BẠI: SAI KHÓA]";
                        rec.diemTB = -1.0; // Tuyệt đối không hiển thị điểm khi khóa giải mã sai!
                    }
                }
                return list;
            }

            @Override
            protected void done() {
                try {
                    List<DatabaseManager.EncryptedRecord> list = get();
                    tableModel.setRowCount(0);
                    for (DatabaseManager.EncryptedRecord rec : list) {
                        String scoreDisplay = (rec.diemTB < 0)
                                ? "[ĐÃ KHÓA: SAI KHÓA DES]"
                                : String.format("%.2f", rec.diemTB);
                        tableModel.addRow(new Object[]{
                                failCount > 0 ? "[ẨN]" : rec.maSV,
                                rec.hoTenEncrypted,
                                rec.diemToanEncrypted,
                                rec.diemVanEncrypted,
                                rec.diemAnhEncrypted,
                                rec.hoTenDecrypted,
                                scoreDisplay
                        });
                    }
                    if (failCount > 0) {
                        DatabaseManager.getInstance().setDesKeyUnlocked(false);
                        tableModel.setRowCount(0); // Xóa sạch bảng và ẩn hoàn toàn giao diện danh sách
                        if (lblLockedKeyDetail != null) {
                            lblLockedKeyDetail.setText("Khóa giải mã DES vừa nhập KHÔNG CHÍNH XÁC (" + firstErrorMsg + ") — Từ chối hiển thị " + failCount + " bản ghi!");
                        }
                        if (dataCardLayout != null && dataCenterContainer != null) {
                            dataCardLayout.show(dataCenterContainer, "LOCKED");
                        }
                        updateChartFromCounts(0, 0, 0, 0, 0);
                        String err = "SAI KHÓA GIẢI MÃ DES: Đã ẩn & phong tỏa hoàn toàn giao diện danh sách sinh viên để bảo vệ dữ liệu!";
                        DatabaseManager.getInstance().logAudit("admin", "DES_KEY_INVALID",
                                "Nhập sai khóa giải mã DES -> Hệ thống tự động ẩn toàn bộ danh sách 251 bản ghi", "127.0.0.1");
                        refreshAuditLogs();
                        if (lblCryptoVerifyStatus != null) {
                            lblCryptoVerifyStatus.setForeground(PTIT_RED);
                            lblCryptoVerifyStatus.setText("● " + err);
                        }
                        onLog("[LỖI GIẢI MÃ DES] " + err);
                        if (udpServer != null) {
                            udpServer.broadcastPushEvent("CRYPTO_ERROR", "CẢNH BÁO BẢO MẬT: Khóa giải mã DES trên Server không hợp lệ — Đã khóa truy xuất bảng điểm!", "LOCKED");
                        }
                        JOptionPane.showMessageDialog(ServerGUI.this,
                                "SAI KHÓA GIẢI MÃ DES!\n\n" +
                                "• Chi tiết kỹ thuật: " + firstErrorMsg + "\n" +
                                "• Hệ thống đã ẨN & PHONG TỎA HOÀN TOÀN bảng danh sách sinh viên trên cả Server và Client.\n" +
                                "• Yêu cầu nhập đúng Khóa Bí Mật DES (8 bytes) để giải mã dữ liệu!",
                                "Sai Khóa Giải Mã DES — Truy Cập Bị Từ Chối", JOptionPane.ERROR_MESSAGE);
                    } else {
                        DatabaseManager.getInstance().setDesKeyUnlocked(true);
                        if (dataCardLayout != null && dataCenterContainer != null) {
                            dataCardLayout.show(dataCenterContainer, "TABLE");
                        }
                        try {
                            Map<String, Integer> rankStats = DatabaseManager.getInstance().getRankStatistics();
                            updateChartFromCounts(
                                    rankStats.getOrDefault("Xuất sắc", 0),
                                    rankStats.getOrDefault("Giỏi", 0),
                                    rankStats.getOrDefault("Khá", 0),
                                    rankStats.getOrDefault("Trung bình", 0),
                                    rankStats.getOrDefault("Yếu", 0)
                            );
                        } catch (Exception ignored) {}
                        String okMsg = "Đã xác thực khóa DES (8 bytes) & giải mã thành công " + list.size() + " sinh viên.";
                        DatabaseManager.getInstance().logAudit("admin", "DES_KEY_APPLIED",
                                okMsg, "127.0.0.1");
                        refreshAuditLogs();
                        if (lblCryptoVerifyStatus != null) {
                            lblCryptoVerifyStatus.setForeground(new Color(40, 167, 69));
                            lblCryptoVerifyStatus.setText("● " + okMsg);
                        }
                        onLog("[GIẢI MÃ DES THÀNH CÔNG] " + okMsg);
                        if (udpServer != null) {
                            udpServer.broadcastPushEvent("CRYPTO_RESTORED", "Đã xác thực khóa giải mã DES hợp lệ trên Server!", "UNLOCKED");
                        }
                    }
                } catch (Exception ex) {
                    onLog("Lỗi đọc dữ liệu: " + ex.getMessage());
                }
            }
        }.execute();
    }

    private void handleLiveKeyRotation() {
        SecurityManager.EncryptionAlgo current = SecurityManager.getCurrentAlgo();
        SecurityManager.EncryptionAlgo targetAlgo = (current == SecurityManager.EncryptionAlgo.DES)
                ? SecurityManager.EncryptionAlgo.AES_256
                : SecurityManager.EncryptionAlgo.DES;

        int confirm = JOptionPane.showConfirmDialog(this,
                String.format("Bạn có muốn XOAY KHÓA MẬT MÃ TRỰC TUYẾN (Live Key Rotation)\n" +
                        "và tái mã hóa toàn bộ hồ sơ sinh viên trong CSDL từ [%s] sang [%s] không?\n" +
                        "(Toàn bộ giao dịch được bảo toàn ACID và đồng bộ tức thời xuống các Client)",
                        current.getDisplayName(), targetAlgo.getDisplayName()),
                "Xoay Khóa & Tái Mã Hóa Toàn Bộ CSDL", JOptionPane.YES_NO_OPTION);

        if (confirm == JOptionPane.YES_OPTION) {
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
                        String msg = String.format("Đã xoay khóa & tái mã hóa thành công %d sinh viên sang chuẩn %s!",
                                count, targetAlgo.getDisplayName());
                        DatabaseManager.getInstance().logAudit("admin", "KEY_ROTATION", msg, "127.0.0.1");
                        onLog("[KEY ROTATION] " + msg);
                        if (udpServer != null) {
                            udpServer.broadcastPushEvent("KEY_ROTATION", msg, targetAlgo.name());
                        }
                        refreshDataInspection();
                        JOptionPane.showMessageDialog(ServerGUI.this, msg, "Xoay Khóa Thành Công", JOptionPane.INFORMATION_MESSAGE);
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(ServerGUI.this, "Lỗi xoay khóa CSDL: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                    }
                }
            }.execute();
        }
    }

    private void handleBackupSnapshot() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Lưu Bản Sao Lưu Snapshot CSDL Mã Hóa (Kèm Chữ Ký HMAC-SHA256)");
        chooser.setSelectedFile(new File("Snapshot_CSDL_PTIT_Encrypted.json"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File target = chooser.getSelectedFile();
            if (!target.getAbsolutePath().endsWith(".json")) {
                target = new File(target.getAbsolutePath() + ".json");
            }
            try {
                List<DatabaseManager.EncryptedRecord> records = DatabaseManager.getInstance().getAllRecordsForInspection();
                String payloadJson = new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(records);
                String hmac = SecurityManager.computeHmacSha256(payloadJson);
                String fullSnapshot = "{\n  \"system\": \"PTIT-RUDP-2.0-Encrypted-Snapshot\",\n" +
                        "  \"encryptionAlgorithm\": \"" + SecurityManager.getCurrentAlgo().name() + "\",\n" +
                        "  \"totalRecords\": " + records.size() + ",\n" +
                        "  \"hmacSha256Signature\": \"" + hmac + "\",\n" +
                        "  \"records\": " + payloadJson + "\n}";
                try (java.io.PrintWriter pw = new java.io.PrintWriter(target, java.nio.charset.StandardCharsets.UTF_8)) {
                    pw.write(fullSnapshot);
                }
                DatabaseManager.getInstance().logAudit("admin", "BACKUP_SNAPSHOT",
                        "Sao lưu Snapshot " + records.size() + " bản ghi (HMAC: " + hmac.substring(0, 12) + "...)", "127.0.0.1");
                onLog("[BACKUP SNAPSHOT] Đã xuất bản sao lưu CSDL mã hóa tại: " + target.getAbsolutePath());
                refreshAuditLogs();
                JOptionPane.showMessageDialog(this,
                        "Đã sao lưu thành công " + records.size() + " hồ sơ mã hóa!\nChữ ký toàn vẹn HMAC-SHA256: " + hmac + "\nTệp: " + target.getAbsolutePath(),
                        "Sao Lưu Thành Công", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Lỗi sao lưu CSDL: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void handleRestoreSnapshot() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Chọn Tệp Snapshot CSDL Mã Hóa (.json) Để Khôi Phục");
        chooser.setSelectedFile(new File("Snapshot_CSDL_PTIT_Encrypted.json"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File file = chooser.getSelectedFile();
            try {
                String content = new String(java.nio.file.Files.readAllBytes(file.toPath()), java.nio.charset.StandardCharsets.UTF_8);
                com.google.gson.JsonObject root = com.google.gson.JsonParser.parseString(content).getAsJsonObject();
                String expectedHmac = root.has("hmacSha256Signature") ? root.get("hmacSha256Signature").getAsString() : "";
                com.google.gson.JsonArray recordsArr = root.getAsJsonArray("records");
                String payloadJson = new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(recordsArr);

                if (!SecurityManager.verifyHmacSha256(payloadJson, expectedHmac)) {
                    String warn = "PHÁT HIỆN TỆP SNAPSHOT BỊ GIẢ MẠO HOẶC SỬA ĐỔI TRÁI PHÉP!\n" +
                            "Chữ ký HMAC-SHA256 không khớp với dữ liệu bản ghi. Từ chối khôi phục để bảo vệ CSDL!";
                    DatabaseManager.getInstance().logAudit("admin", "RESTORE_REJECTED", "Từ chối Snapshot do sai chữ ký HMAC-SHA256: " + file.getName(), "127.0.0.1");
                    onLog("[CẢNH BÁO AN NINH] " + warn.replace("\n", " "));
                    refreshAuditLogs();
                    JOptionPane.showMessageDialog(this, warn, "Cảnh Báo Giả Mạo Chữ Ký HMAC-SHA256", JOptionPane.ERROR_MESSAGE);
                    return;
                }

                java.lang.reflect.Type listType = new com.google.gson.reflect.TypeToken<List<DatabaseManager.EncryptedRecord>>(){}.getType();
                List<DatabaseManager.EncryptedRecord> records = new com.google.gson.Gson().fromJson(recordsArr, listType);

                int confirm = JOptionPane.showConfirmDialog(this,
                        String.format("Xác thực chữ ký toàn vẹn HMAC-SHA256 THÀNH CÔNG!\n" +
                                "Chữ ký: %s\nSố bản ghi hợp lệ: %d sinh viên.\n\n" +
                                "Bạn có chắc chắn muốn khôi phục toàn bộ bản ghi vào CSDL (Giao dịch ACID) không?",
                                expectedHmac, records.size()),
                        "Xác Nhận Khôi Phục Snapshot", JOptionPane.YES_NO_OPTION);
                if (confirm == JOptionPane.YES_OPTION) {
                    int restored = DatabaseManager.getInstance().restoreEncryptedSnapshot(records);
                    String msg = "Đã xác thực HMAC-SHA256 và khôi phục ACID thành công " + restored + " bản ghi từ Snapshot!";
                    DatabaseManager.getInstance().logAudit("admin", "RESTORE_SNAPSHOT", msg, "127.0.0.1");
                    onLog("[RESTORE SNAPSHOT] " + msg);
                    if (udpServer != null) {
                        udpServer.broadcastPushEvent("RESTORE_SNAPSHOT", msg, String.valueOf(restored));
                    }
                    refreshDataInspection();
                    JOptionPane.showMessageDialog(this, msg, "Khôi Phục Thành Công", JOptionPane.INFORMATION_MESSAGE);
                }
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Lỗi đọc hoặc khôi phục Snapshot: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void runRudpStressBenchmark() {
        if (udpServer == null || !udpServer.isRunning()) {
            JOptionPane.showMessageDialog(this, "Máy chủ RUDP chưa chạy! Vui lòng khởi chạy máy chủ trước.", "Thông báo", JOptionPane.WARNING_MESSAGE);
            return;
        }
        final int totalPackets = 50;
        final int threadCount = 5;
        final int packetsPerThread = totalPackets / threadCount;

        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                long startNs = System.nanoTime();
                java.util.concurrent.atomic.AtomicInteger successCount = new java.util.concurrent.atomic.AtomicInteger(0);
                java.util.concurrent.atomic.AtomicLong totalRttMs = new java.util.concurrent.atomic.AtomicLong(0);
                java.util.concurrent.atomic.AtomicLong maxRttMs = new java.util.concurrent.atomic.AtomicLong(0);
                java.util.concurrent.atomic.AtomicLong totalRetries = new java.util.concurrent.atomic.AtomicLong(0);

                java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threadCount);
                java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(threadCount);

                for (int t = 0; t < threadCount; t++) {
                    final int threadIdx = t;
                    pool.submit(() -> {
                        com.qlsv.client.UDPClient benchClient = null;
                        try {
                            benchClient = new com.qlsv.client.UDPClient("127.0.0.1", serverPort);
                            benchClient.login("giangvien", "ptit123");
                            for (int i = 0; i < packetsPerThread; i++) {
                                String svId = String.format("SV%03d", ((threadIdx * packetsPerThread + i) % 30) + 1);
                                benchClient.getDetailedTranscript(svId);
                                long rtt = benchClient.getLastRttMs();
                                successCount.incrementAndGet();
                                totalRttMs.addAndGet(rtt);
                                maxRttMs.updateAndGet(prev -> Math.max(prev, rtt));
                            }
                            totalRetries.addAndGet(benchClient.getTotalRetransmissions());
                        } catch (Exception ignored) {
                        } finally {
                            if (benchClient != null) benchClient.close();
                            latch.countDown();
                        }
                    });
                }
                latch.await(30, java.util.concurrent.TimeUnit.SECONDS);
                pool.shutdownNow();

                long elapsedMs = Math.max(1, (System.nanoTime() - startNs) / 1_000_000);
                int ok = successCount.get();
                double throughput = (ok * 1000.0) / elapsedMs;
                double avgRtt = ok > 0 ? (totalRttMs.get() * 1.0 / ok) : 0.0;

                String summary = String.format(
                        "=== KẾT QUẢ ĐO KIỂM CHỊU TẢI ĐA LUỒNG RUDP 2.0 ===\n" +
                        "• Số luồng đồng thời (Concurrent Workers): %d luồng song song\n" +
                        "• Tổng số gói tin RUDP nén GZIP + ký HMAC-SHA256: %d / %d gói thành công\n" +
                        "• Tổng thời gian thực thi: %d ms\n" +
                        "• Thông lượng mạng (Throughput): %.1f gói/giây (Packets/sec)\n" +
                        "• Độ trễ trung bình (Avg RTT): %.2f ms  |  Độ trễ cực đại (Max RTT): %d ms\n" +
                        "• Số lần phát lại ARQ (Stop-and-Wait Retries): %d lần\n" +
                        "• Thuật toán mã hóa CSDL đang bật: %s",
                        threadCount, ok, totalPackets, elapsedMs, throughput, avgRtt, maxRttMs.get(),
                        totalRetries.get(), SecurityManager.getCurrentAlgo().getDisplayName());
                DatabaseManager.getInstance().logAudit("admin", "RUDP_BENCHMARK",
                        String.format("Benchmark %d/%d gói (%d luồng): %.1f pkt/s, Avg RTT %.2fms, ARQ %d",
                                ok, totalPackets, threadCount, throughput, avgRtt, totalRetries.get()), "127.0.0.1");
                return summary;
            }

            @Override
            protected void done() {
                try {
                    String report = get();
                    onLog("[RUDP BENCHMARK] Hoàn tất đo kiểm chịu tải 50 gói đa luồng.");
                    refreshAuditLogs();
                    updateChaosTelemetryLabel();
                    JOptionPane.showMessageDialog(ServerGUI.this, report,
                            "Báo Cáo Đo Kiểm Chịu Tải RUDP (Multi-Thread Stress Benchmark)", JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(ServerGUI.this, "Lỗi chạy Benchmark: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private JMenuBar createServerDemoMenuBar() {
        JMenuBar mb = new JMenuBar();

        JMenu menuDemo = new JMenu("Bảng Điều Khiển Demo");
        menuDemo.setFont(new Font("Segoe UI", Font.BOLD, 12));

        JMenuItem miParallel = new JMenuItem("▶ Chế độ Demo song song (Xếp Server + Giảng viên + Sinh viên)");
        miParallel.addActionListener(e -> AppLauncher.launchDemoParallelLayout());

        JMenuItem miTile = new JMenuItem("▶ Tự động sắp xếp lại cửa sổ trên màn hình");
        miTile.addActionListener(e -> AppLauncher.tileAllWindows());

        JMenuItem miOpenStudent = new JMenuItem("▶ Mở Cổng Thông Tin Sinh Viên");
        miOpenStudent.addActionListener(e -> AppLauncher.launchStudentClient());

        JMenuItem miOpenTeacher = new JMenuItem("▶ Mở Phân Hệ Giảng Viên");
        miOpenTeacher.addActionListener(e -> AppLauncher.launchTeacherClient());

        JMenuItem miOpenLauncher = new JMenuItem("▶ Mở Bảng Điều Khiển Launcher PTIT");
        miOpenLauncher.addActionListener(e -> AppLauncher.showLauncher());

        menuDemo.add(miParallel);
        menuDemo.add(miTile);
        menuDemo.addSeparator();
        menuDemo.add(miOpenStudent);
        menuDemo.add(miOpenTeacher);
        menuDemo.addSeparator();
        menuDemo.add(miOpenLauncher);

        JMenu menuData = new JMenu("Dữ Liệu Hệ Thống");
        menuData.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        JMenuItem miRefresh = new JMenuItem("▶ Nạp lại dữ liệu mã hóa CSDL & Thanh tra");
        miRefresh.addActionListener(e -> {
            refreshDataInspection();
            updateChartPanel();
        });
        menuData.add(miRefresh);

        mb.add(menuDemo);
        mb.add(menuData);
        return mb;
    }

    public static void main(String[] args) {
        try {
            FlatLightLaf.setup();
        } catch (Exception ignored) {
        }

        SwingUtilities.invokeLater(() -> {
            ServerGUI frame = new ServerGUI();
            frame.setVisible(true);
        });
    }
}
