package com.qlsv.server.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.database.DatabaseManager;
import com.qlsv.database.dao.AuditDAO;
import com.qlsv.network.UDPPacket;
import com.qlsv.security.SecurityManager;
import com.qlsv.server.SessionManager;
import com.qlsv.server.UDPServer;

import javax.swing.*;
import javax.swing.border.TitledBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Tab 2 trên ServerGUI: Thanh tra Audit Trail, Network Chaos Simulator,
 * Khóa sổ điểm, 4 kịch bản kiểm thử IDS và Đo kiểm chịu tải RUDP.
 */
public class ChaosAndIdsPanel extends JPanel {

    private static final Color PTIT_RED = new Color(200, 16, 46);
    private static final Color PTIT_DARK_RED = new Color(140, 10, 30);

    private final Supplier<UDPServer> serverSupplier;
    private final Consumer<String> logger;
    private final Runnable onStateChanged;

    private final DefaultTableModel auditTableModel;
    private final JLabel lblChaosTelemetry;
    private final JButton btnLockGradebook;

    public ChaosAndIdsPanel(Supplier<UDPServer> serverSupplier, Consumer<String> logger, Runnable onStateChanged) {
        this.serverSupplier = serverSupplier;
        this.logger = logger;
        this.onStateChanged = onStateChanged;

        setLayout(new BorderLayout(10, 10));
        setBackground(Color.WHITE);
        setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

        JPanel topBox = new JPanel(new GridLayout(3, 1, 4, 4));
        topBox.setBackground(new Color(248, 249, 252));
        topBox.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(PTIT_RED, 1),
                " PHÒNG THÍ NGHIỆM MẠNG RUDP 2.0 (CHAOS SIMULATOR), KIỂM THỬ XÂM NHẬP (IDS) & QUẢN TRỊ HỌC VỤ ",
                TitledBorder.LEFT, TitledBorder.TOP,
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
            UDPServer s = serverSupplier.get();
            if (s != null) s.setSimulatedDropRatePercent(rate);
            DatabaseManager.getInstance().logAudit("admin", "CHAOS_DROP_CONFIG",
                    "Cấu hình giả lập tỷ lệ rớt gói mạng RUDP = " + rate + "%", "127.0.0.1");
            updateTelemetry();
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
            UDPServer s = serverSupplier.get();
            if (s != null) s.setSimulatedLatencyMs(lat);
            DatabaseManager.getInstance().logAudit("admin", "CHAOS_LATENCY_CONFIG",
                    "Cấu hình giả lập độ trễ mạng RUDP = " + lat + " ms", "127.0.0.1");
            updateTelemetry();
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
            logger.accept("[BẢO MẬT CSDL] Đã chuyển thuật toán mã hóa sang: " + selected.getDisplayName());
            onStateChanged.run();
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
        btnLockGradebook.addActionListener(e -> toggleGradebookLock());

        JButton btnBroadcast = new JButton("Phát Thông Báo Toàn Trường (UDP Push)");
        btnBroadcast.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnBroadcast.setBackground(new Color(0, 123, 255));
        btnBroadcast.setForeground(Color.WHITE);
        btnBroadcast.setFocusPainted(false);
        btnBroadcast.addActionListener(e -> handleBroadcast());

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

        JPanel row3 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        row3.setOpaque(false);

        JLabel lblIdsTitle = new JLabel("Kiểm thử IDS:");
        lblIdsTitle.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblIdsTitle.setForeground(PTIT_DARK_RED);

        JButton btnAttackMitm = makeIdsButton("1. Tấn Công MITM (HMAC Tamper)", new Color(220, 53, 69));
        btnAttackMitm.addActionListener(e -> simulateMitmTamperingAttack());

        JButton btnAttackReplay = makeIdsButton("2. Phát Lại Gói Cũ (Replay Attack)", new Color(230, 126, 34));
        btnAttackReplay.addActionListener(e -> simulateReplayAttack());

        JButton btnAttackBruteForce = makeIdsButton("3. Dò Mật Khẩu (Brute-Force 5 Lần)", new Color(108, 117, 125));
        btnAttackBruteForce.addActionListener(e -> simulateBruteForceAttack());

        JButton btnAttackSpamFlood = makeIdsButton("4. Tấn Công Spam / DoS Flood (20 Lệnh)", new Color(111, 66, 193));
        btnAttackSpamFlood.addActionListener(e -> simulateSpamFloodAttack());

        row3.add(lblIdsTitle);
        row3.add(btnAttackMitm);
        row3.add(btnAttackReplay);
        row3.add(btnAttackBruteForce);
        row3.add(btnAttackSpamFlood);

        topBox.add(row1);
        topBox.add(row2);
        topBox.add(row3);
        add(topBox, BorderLayout.NORTH);

        String[] auditCols = {"ID", "Tài Khoản", "Loại Thao Tác", "Chi Tiết Thanh Tra", "Địa Chỉ IP", "Thời Gian Ghi Nhận"};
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

        add(new JScrollPane(tblAudit), BorderLayout.CENTER);
    }

    private JButton makeIdsButton(String text, Color bg) {
        JButton b = new JButton(text);
        b.setFont(new Font("Segoe UI", Font.BOLD, 11));
        b.setBackground(bg);
        b.setForeground(Color.WHITE);
        b.setFocusPainted(false);
        return b;
    }

    private void toggleGradebookLock() {
        boolean newLock = !SessionManager.getInstance().isGradebookLocked();
        SessionManager.getInstance().setGradebookLocked(newLock, "Phòng Giáo Vụ PTIT");
        DatabaseManager.getInstance().setPersistedGradebookLocked(newLock);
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
        logger.accept("[GIÁO VỤ] " + msg);
        UDPServer s = serverSupplier.get();
        if (s != null) s.broadcastPushEvent("GRADE_LOCK", msg, String.valueOf(newLock));
        refreshAuditLogs();
    }

    private void handleBroadcast() {
        String msg = JOptionPane.showInputDialog(this,
                "Nhập nội dung thông báo phát trực tiếp (UDP Server-Push) xuống mọi Cổng Sinh Viên:",
                "Phòng Đào Tạo PTIT: Đã công bố kết quả học tập mới!");
        if (msg != null && !msg.trim().isEmpty()) {
            DatabaseManager.getInstance().logAudit("admin", "BROADCAST_PUSH", "Phát thông báo: " + msg.trim(), "127.0.0.1");
            UDPServer s = serverSupplier.get();
            if (s != null) s.broadcastPushEvent("ANNOUNCEMENT", "Phòng Đào Tạo PTIT: " + msg.trim(), msg.trim());
            refreshAuditLogs();
        }
    }

    public void updateTelemetry() {
        UDPServer s = serverSupplier.get();
        if (s != null) {
            lblChaosTelemetry.setText(String.format("● Gói nhận: %d | Rớt (ARQ): %d | IDS chặn: %d | Push: %d",
                    s.getTotalPacketsReceived(),
                    s.getTotalPacketsDroppedByChaos(),
                    s.getTotalSecurityThreatsBlocked(),
                    s.getActivePushSubscriberCount()));
        }
    }

    public void refreshAuditLogs() {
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
                                entry.id, entry.username, entry.action, entry.details, entry.ipAddress, entry.timestamp
                        });
                    }
                } catch (Exception ignored) {}
            }
        }.execute();
    }

    private UDPServer requireRunningServer() {
        UDPServer s = serverSupplier.get();
        if (s == null || !s.isRunning()) {
            JOptionPane.showMessageDialog(this, "Máy chủ RUDP chưa chạy!", "Thông báo", JOptionPane.WARNING_MESSAGE);
            return null;
        }
        return s;
    }

    private void simulateMitmTamperingAttack() {
        UDPServer s = requireRunningServer();
        if (s == null) return;
        try (DatagramSocket attackerSocket = new DatagramSocket()) {
            attackerSocket.setSoTimeout(3000);
            UDPPacket pkt = UDPPacket.createUpdateRequest(
                    "{\"studentId\":\"SV001\",\"fullName\":\"SV Demo\",\"scoreMath\":7.0,\"scoreLiterature\":7.0,\"scoreEnglish\":7.0}",
                    "attacker-token");
            pkt.setSequenceNum(9901);
            pkt.signPacket();
            String validHmac = pkt.getHmacSignature();

            pkt.setPayload("{\"studentId\":\"SV001\",\"fullName\":\"HACKED 10.0\",\"scoreMath\":10.0,\"scoreLiterature\":10.0,\"scoreEnglish\":10.0}");
            byte[] tamperedBytes = pkt.toBytesWithoutResigning();

            InetAddress addr = InetAddress.getByName("127.0.0.1");
            attackerSocket.send(new DatagramPacket(tamperedBytes, tamperedBytes.length, addr, s.getPort()));

            byte[] buf = new byte[8192];
            DatagramPacket respDp = new DatagramPacket(buf, buf.length);
            attackerSocket.receive(respDp);
            UDPPacket resp = UDPPacket.fromBytes(respDp.getData(), respDp.getLength());

            refreshAuditLogs();
            updateTelemetry();
            JOptionPane.showMessageDialog(this,
                    "1. HMAC gốc: " + validHmac + "\n2. Phản ứng IDS Server: " + (resp != null ? resp.getMessage() : "Đã chặn"),
                    "IDS Chặn Tấn Công MITM", JOptionPane.WARNING_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Lỗi giả lập MITM: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void simulateReplayAttack() {
        UDPServer s = requireRunningServer();
        if (s == null) return;
        try (DatagramSocket attackerSocket = new DatagramSocket()) {
            attackerSocket.setSoTimeout(3000);
            UDPPacket pkt = UDPPacket.createUpdateRequest(
                    "{\"studentId\":\"SV001\",\"fullName\":\"SV Demo\",\"scoreMath\":9.5,\"scoreLiterature\":9.5,\"scoreEnglish\":9.5}",
                    "captured-old-token");
            pkt.setSequenceNum(9902);
            pkt.setTimestamp(System.currentTimeMillis() - (15 * 60 * 1000L));
            pkt.signPacket();
            byte[] replayBytes = pkt.toBytesWithoutResigning();

            InetAddress addr = InetAddress.getByName("127.0.0.1");
            attackerSocket.send(new DatagramPacket(replayBytes, replayBytes.length, addr, s.getPort()));

            byte[] buf = new byte[8192];
            DatagramPacket respDp = new DatagramPacket(buf, buf.length);
            attackerSocket.receive(respDp);
            UDPPacket resp = UDPPacket.fromBytes(respDp.getData(), respDp.getLength());

            refreshAuditLogs();
            updateTelemetry();
            JOptionPane.showMessageDialog(this,
                    "Độ lệch Timestamp = 900s (> 300s).\nPhản ứng IDS: " + (resp != null ? resp.getMessage() : "Đã hủy"),
                    "IDS Chặn Replay Attack", JOptionPane.WARNING_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Lỗi giả lập Replay: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void simulateBruteForceAttack() {
        UDPServer s = requireRunningServer();
        if (s == null) return;
        final String targetAccount = "hacker_demo";
        SessionManager.getInstance().clearLoginFailures(targetAccount);
        StringBuilder logBuilder = new StringBuilder("=== GIẢ LẬP BRUTE-FORCE ===\n\n");
        try (DatagramSocket attackerSocket = new DatagramSocket()) {
            attackerSocket.setSoTimeout(3000);
            InetAddress addr = InetAddress.getByName("127.0.0.1");
            for (int attempt = 1; attempt <= 6; attempt++) {
                UDPPacket loginPkt = UDPPacket.createLogin(targetAccount, "wrong_pass_" + attempt);
                loginPkt.setSequenceNum(9910 + attempt);
                byte[] bytes = loginPkt.toBytes();
                attackerSocket.send(new DatagramPacket(bytes, bytes.length, addr, s.getPort()));

                byte[] buf = new byte[8192];
                DatagramPacket respDp = new DatagramPacket(buf, buf.length);
                attackerSocket.receive(respDp);
                UDPPacket resp = UDPPacket.fromBytes(respDp.getData(), respDp.getLength());
                logBuilder.append(String.format("• Lần #%d: %s\n", attempt, resp != null ? resp.getMessage() : "Timeout"));
            }
            refreshAuditLogs();
            updateTelemetry();
            JOptionPane.showMessageDialog(this, logBuilder.toString(),
                    "IDS Khóa Chống Brute-Force", JOptionPane.WARNING_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Lỗi giả lập Brute-Force: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void simulateSpamFloodAttack() {
        UDPServer s = requireRunningServer();
        if (s == null) return;
        String spamSessionToken = "spam-bot-session-999";
        SessionManager.getInstance().clearSpamState("127.0.0.1:" + spamSessionToken);
        StringBuilder logBuilder = new StringBuilder("=== GIẢ LẬP SPAM / DoS FLOOD ===\n\n");
        int blockedAt = -1;
        try (DatagramSocket attackerSocket = new DatagramSocket()) {
            attackerSocket.setSoTimeout(3000);
            InetAddress addr = InetAddress.getByName("127.0.0.1");
            for (int i = 1; i <= 20; i++) {
                UDPPacket spamPkt = UDPPacket.createSubmitGradeAppeal("SV001", "INT1339", "Spam #" + i, spamSessionToken);
                spamPkt.setSequenceNum(9950 + i);
                byte[] bytes = spamPkt.toBytes();
                attackerSocket.send(new DatagramPacket(bytes, bytes.length, addr, s.getPort()));

                byte[] buf = new byte[8192];
                DatagramPacket respDp = new DatagramPacket(buf, buf.length);
                attackerSocket.receive(respDp);
                UDPPacket resp = UDPPacket.fromBytes(respDp.getData(), respDp.getLength());
                String msg = resp != null ? resp.getMessage() : "";
                if (i <= 2 || msg.contains("CHẶN SPAM")) {
                    logBuilder.append(String.format("• Gói #%02d: %s\n", i, msg));
                }
                if (blockedAt < 0 && msg.contains("CHẶN SPAM")) {
                    blockedAt = i;
                }
            }
            SessionManager.getInstance().clearSpamState("127.0.0.1:" + spamSessionToken);
            refreshAuditLogs();
            updateTelemetry();
            logBuilder.append("\n-> Chặn bot spam từ gói #").append(blockedAt);
            JOptionPane.showMessageDialog(this, logBuilder.toString(),
                    "IDS Chặn Spam Flood", JOptionPane.WARNING_MESSAGE);
        } catch (Exception ex) {
            SessionManager.getInstance().clearSpamState("127.0.0.1:" + spamSessionToken);
            JOptionPane.showMessageDialog(this, "Lỗi giả lập Spam Flood: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void runRudpStressBenchmark() {
        UDPServer s = requireRunningServer();
        if (s == null) return;
        if (!DatabaseManager.getInstance().isConnected() || !DatabaseManager.getInstance().isDesKeyUnlocked()) {
            JOptionPane.showMessageDialog(this,
                    "Cần kết nối CSDL và mở khóa DES trên Tab 1 trước khi chạy Benchmark!",
                    "Thiếu điều kiện", JOptionPane.WARNING_MESSAGE);
            return;
        }
        final int totalPackets = 50;
        final int threadCount = 5;
        final int packetsPerThread = totalPackets / threadCount;
        final int targetPort = s.getPort();

        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                long startNs = System.nanoTime();
                AtomicInteger successCount = new AtomicInteger(0);
                AtomicLong totalRttMs = new AtomicLong(0);
                AtomicLong maxRttMs = new AtomicLong(0);
                AtomicLong totalRetries = new AtomicLong(0);

                ExecutorService pool = Executors.newFixedThreadPool(threadCount);
                CountDownLatch latch = new CountDownLatch(threadCount);
                for (int t = 0; t < threadCount; t++) {
                    pool.submit(() -> {
                        try (UDPClient benchClient = new UDPClient("127.0.0.1", targetPort)) {
                            benchClient.login("giangvien", "ptit123");
                            for (int i = 0; i < packetsPerThread; i++) {
                                benchClient.getStudentsPage(1, 10, "");
                                long rtt = benchClient.getLastRttMs();
                                successCount.incrementAndGet();
                                totalRttMs.addAndGet(rtt);
                                maxRttMs.updateAndGet(prev -> Math.max(prev, rtt));
                            }
                            totalRetries.addAndGet(benchClient.getTotalRetransmissions());
                        } catch (Exception ignored) {
                        } finally {
                            latch.countDown();
                        }
                    });
                }
                latch.await(30, TimeUnit.SECONDS);
                pool.shutdownNow();

                long elapsedMs = Math.max(1, (System.nanoTime() - startNs) / 1_000_000);
                int ok = successCount.get();
                double throughput = (ok * 1000.0) / elapsedMs;
                double avgRtt = ok > 0 ? (totalRttMs.get() * 1.0 / ok) : 0.0;
                return String.format(
                        "=== ĐO KIỂM CHỊU TẢI ĐA LUỒNG RUDP 2.0 ===\n" +
                        "• Thành công: %d / %d gói (%d luồng)\n" +
                        "• Thời gian: %d ms | Thông lượng: %.1f gói/s\n" +
                        "• Avg RTT: %.2f ms | Max RTT: %d ms | ARQ Retries: %d",
                        ok, totalPackets, threadCount, elapsedMs, throughput, avgRtt, maxRttMs.get(), totalRetries.get());
            }

            @Override
            protected void done() {
                try {
                    String report = get();
                    logger.accept("[RUDP BENCHMARK] Hoàn tất đo kiểm 50 gói đa luồng.");
                    refreshAuditLogs();
                    updateTelemetry();
                    JOptionPane.showMessageDialog(ChaosAndIdsPanel.this, report, "Kết quả Benchmark", JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(ChaosAndIdsPanel.this, "Lỗi Benchmark: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }
}
