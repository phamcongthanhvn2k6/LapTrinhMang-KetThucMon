package com.qlsv.server;

import com.qlsv.AppLauncher;
import com.qlsv.database.DatabaseConfigLoader;
import com.qlsv.database.DatabaseManager;
import com.qlsv.model.SqlConfig;
import com.qlsv.security.SecurityManager;
import com.qlsv.server.ui.ChaosAndIdsPanel;
import com.qlsv.server.ui.ServerDataInspectionPanel;
import com.qlsv.server.ui.StatsChartPanel;
import com.qlsv.ui.UiTheme;
import com.qlsv.ui.WrapLayout;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Trung tâm Quản trị Máy chủ RUDP & Kiểm chứng Mã hóa CSDL DES/AES-256-GCM.
 */
public class ServerGUI extends JFrame implements UDPServer.ServerLogListener {

    public static final Color PTIT_RED = UiTheme.PTIT_RED;
    public static final Color PTIT_DARK_RED = UiTheme.PTIT_DARK_RED;

    private UDPServer udpServer;
    private int serverPort = 9876;

    private JButton btnStartStop;
    private JButton btnSettings;
    private JLabel lblServerStatus;
    private JTextArea txtLog;

    private ServerDataInspectionPanel dataInspectionPanel;
    private ChaosAndIdsPanel chaosAndIdsPanel;
    private StatsChartPanel statsChartPanel;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("HH:mm:ss");

    public ServerGUI() {
        UiTheme.setupLookAndFeel();
        setTitle("PTIT - TRUNG TÂM QUẢN TRỊ MÁY CHỦ RUDP (ĐỀ TÀI 12 + MỞ RỘNG)");
        setSize(1160, 740);
        setMinimumSize(new Dimension(600, 500));
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLocationRelativeTo(null);
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout());
        setJMenuBar(createServerDemoMenuBar());

        JPanel headerPanel = new JPanel(new BorderLayout(10, 4));
        headerPanel.setBackground(PTIT_RED);
        headerPanel.setBorder(new EmptyBorder(10, 14, 10, 14));

        JLabel titleLabel = new JLabel("PTIT — TRUNG TÂM QUẢN TRỊ MÁY CHỦ RUDP");
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 16));
        titleLabel.setForeground(Color.WHITE);

        JLabel subtitleLabel = new JLabel("Kết nối SQL động từ Client · Mã hóa DES/AES-256-GCM · Giám sát & IDS");
        subtitleLabel.setFont(UiTheme.FONT_SMALL);
        subtitleLabel.setForeground(new Color(255, 228, 232));

        JPanel titleBox = new JPanel(new GridLayout(2, 1, 1, 2));
        titleBox.setOpaque(false);
        titleBox.add(titleLabel);
        titleBox.add(subtitleLabel);

        JPanel controlPanel = new JPanel(new WrapLayout(FlowLayout.RIGHT, 6, 2));
        controlPanel.setOpaque(false);

        JButton btnQuickLoadDb = UiTheme.filledButton("Nạp DB Nhanh", new Color(15, 118, 110), Color.WHITE);
        btnQuickLoadDb.setToolTipText("Tùy chọn: Nạp nhanh cấu hình DB từ db.properties (hoặc H2 dự phòng)");
        btnQuickLoadDb.addActionListener(e -> handleQuickConnectDb());

        JButton btnDemoParallel = UiTheme.filledButton("Demo 3 Cửa Sổ", new Color(245, 158, 11), Color.BLACK);
        btnDemoParallel.addActionListener(e -> AppLauncher.launchDemoParallelLayout());

        btnSettings = UiTheme.outlineButton("Port UDP");
        btnSettings.addActionListener(e -> openAdvancedSettingsDialog());

        btnStartStop = UiTheme.filledButton("KHỞI CHẠY SERVER", Color.WHITE, PTIT_RED);
        btnStartStop.addActionListener(e -> toggleServer());

        controlPanel.add(btnQuickLoadDb);
        controlPanel.add(btnDemoParallel);
        controlPanel.add(btnSettings);
        controlPanel.add(btnStartStop);

        headerPanel.add(titleBox, BorderLayout.WEST);
        headerPanel.add(controlPanel, BorderLayout.CENTER);
        add(headerPanel, BorderLayout.NORTH);

        statsChartPanel = new StatsChartPanel();
        chaosAndIdsPanel = new ChaosAndIdsPanel(
                () -> udpServer,
                this::onLog,
                () -> { if (dataInspectionPanel != null) dataInspectionPanel.updateDbStatusLabel(); }
        );
        dataInspectionPanel = new ServerDataInspectionPanel(
                () -> this,
                () -> udpServer,
                this::onLog,
                () -> {
                    chaosAndIdsPanel.refreshAuditLogs();
                    chaosAndIdsPanel.updateTelemetry();
                },
                records -> {
                    if (records == null) statsChartPanel.showEmptyState();
                    else statsChartPanel.updateFromRecords(records);
                }
        );

        JTabbedPane tabbedPane = new JTabbedPane();
        tabbedPane.setFont(UiTheme.FONT_BODY_BOLD);
        tabbedPane.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        tabbedPane.addTab("1. Mã Hóa CSDL (DES/AES)", dataInspectionPanel);
        tabbedPane.addTab("2. Thanh Tra & Giả Lập Mạng", chaosAndIdsPanel);
        tabbedPane.addTab("3. Biểu Đồ Học Lực", statsChartPanel);
        tabbedPane.addTab("4. Nhật Ký Hệ Thống", createLogsTab());
        add(tabbedPane, BorderLayout.CENTER);

        JPanel statusBar = new JPanel(new BorderLayout());
        statusBar.setBackground(UiTheme.BG_FOOTER_DARK);
        statusBar.setBorder(new EmptyBorder(6, 14, 6, 14));
        lblServerStatus = new JLabel("● Trạng thái: Dịch vụ máy chủ đang tạm dừng");
        lblServerStatus.setFont(UiTheme.FONT_SMALL_BOLD);
        lblServerStatus.setForeground(new Color(255, 180, 180));
        statusBar.add(lblServerStatus, BorderLayout.CENTER);
        add(statusBar, BorderLayout.SOUTH);

        DatabaseManager.getInstance().lockDesKey();
        toggleServer();
        dataInspectionPanel.updateDbStatusLabel();

        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent e) { shutdownResources(); }
            @Override public void windowClosed(java.awt.event.WindowEvent e) { shutdownResources(); }
        });
    }

    private JPanel createLogsTab() {
        JPanel tabLogs = new JPanel(new BorderLayout(8, 8));
        tabLogs.setBackground(UiTheme.BG_CANVAS);
        tabLogs.setBorder(new EmptyBorder(10, 10, 10, 10));

        txtLog = new JTextArea();
        txtLog.setEditable(false);
        txtLog.setFont(UiTheme.FONT_MONO);
        txtLog.setBackground(new Color(15, 23, 42));
        txtLog.setForeground(new Color(134, 239, 172));
        txtLog.setBorder(new EmptyBorder(8, 10, 8, 10));

        JPanel logActionBar = new JPanel(new WrapLayout(FlowLayout.RIGHT, 8, 2));
        logActionBar.setOpaque(false);
        JButton btnExportLog = UiTheme.outlineButton("Xuất File Log (.log)");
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
        JButton btnClearLog = UiTheme.outlineButton("Xóa Nhật Ký");
        btnClearLog.addActionListener(e -> txtLog.setText(""));
        logActionBar.add(btnExportLog);
        logActionBar.add(btnClearLog);

        tabLogs.add(new JScrollPane(txtLog), BorderLayout.CENTER);
        tabLogs.add(logActionBar, BorderLayout.SOUTH);
        return tabLogs;
    }

    private void handleQuickConnectDb() {
        new SwingWorker<String, Void>() {
            @Override protected String doInBackground() throws Exception {
                SqlConfig config = DatabaseConfigLoader.loadConfig();
                DatabaseManager.getInstance().connect(config, true);
                return DatabaseManager.getInstance().getConnectionSummary();
            }
            @Override protected void done() {
                try {
                    String summary = get();
                    onLog("[NẠP DB NHANH] Kết nối thành công: " + summary);
                    dataInspectionPanel.refreshDataInspection();
                } catch (Exception ex) {
                    Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                    JOptionPane.showMessageDialog(ServerGUI.this, "Lỗi nạp DB: " + c.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void openAdvancedSettingsDialog() {
        JDialog d = new JDialog(this, "Thiết Lập Tham Số Máy Chủ", true);
        d.setSize(440, 230);
        d.setLocationRelativeTo(this);
        d.setLayout(new BorderLayout(10, 10));

        JPanel p = new JPanel(new GridLayout(2, 2, 10, 12));
        p.setBorder(new EmptyBorder(16, 20, 10, 20));
        JTextField tfPort = new JTextField(String.valueOf(serverPort));
        JComboBox<SecurityManager.EncryptionAlgo> cbAlgo = new JComboBox<>(SecurityManager.EncryptionAlgo.values());
        cbAlgo.setSelectedItem(SecurityManager.getCurrentAlgo());

        p.add(new JLabel("Cổng UDP Server:"));
        p.add(tfPort);
        p.add(new JLabel("Thuật toán mã hóa:"));
        p.add(cbAlgo);
        d.add(p, BorderLayout.CENTER);

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 10));
        JButton btnSave = UiTheme.primaryButton("Lưu Thiết Lập");
        btnSave.addActionListener(e -> {
            try {
                int pNum = Integer.parseInt(tfPort.getText().trim());
                if (pNum < 1 || pNum > 65535) throw new IllegalArgumentException("Port phải từ 1 - 65535");
                this.serverPort = pNum;
                SecurityManager.EncryptionAlgo chosen = (SecurityManager.EncryptionAlgo) cbAlgo.getSelectedItem();
                if (chosen != null && chosen != SecurityManager.getCurrentAlgo()) {
                    SecurityManager.setCurrentAlgo(chosen);
                    DatabaseManager.getInstance().lockDesKey();
                }
                dataInspectionPanel.refreshDataInspection();
                d.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(d, "Lỗi tham số: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        });
        JButton btnCancel = UiTheme.outlineButton("Hủy");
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
            dataInspectionPanel.showLockedBanner("DỊCH VỤ MÁY CHỦ RUDP ĐANG TẠM DỪNG — Đã khóa hiển thị dữ liệu!");
            btnStartStop.setText("KHỞI CHẠY SERVER");
            btnStartStop.setBackground(Color.WHITE);
            btnStartStop.setForeground(PTIT_RED);
            lblServerStatus.setText("● Trạng thái: Dịch vụ máy chủ đang tạm dừng");
            lblServerStatus.setForeground(new Color(255, 180, 180));
            btnSettings.setEnabled(true);
        } else {
            try {
                udpServer = new UDPServer(serverPort);
                udpServer.setLogListener(this);
                udpServer.start();

                btnStartStop.setText("TẠM DỪNG SERVER");
                btnStartStop.setBackground(PTIT_DARK_RED);
                btnStartStop.setForeground(Color.WHITE);
                lblServerStatus.setText("● Trạng thái: Máy chủ RUDP đang chạy trên cổng UDP " + udpServer.getPort());
                lblServerStatus.setForeground(new Color(148, 226, 178));
                btnSettings.setEnabled(false);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Không thể khởi động máy chủ: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void shutdownResources() {
        if (udpServer != null && udpServer.isRunning()) udpServer.stop();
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
            if (dataInspectionPanel != null) dataInspectionPanel.updateDbStatusLabel();
            if (chaosAndIdsPanel != null) chaosAndIdsPanel.updateTelemetry();
        });
    }

    @Override
    public void onDataUpdated() {
        SwingUtilities.invokeLater(() -> {
            if (dataInspectionPanel != null) dataInspectionPanel.refreshDataInspection();
        });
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
        UiTheme.setupLookAndFeel();
        SwingUtilities.invokeLater(() -> new ServerGUI().setVisible(true));
    }
}
