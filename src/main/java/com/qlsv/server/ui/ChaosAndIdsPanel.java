package com.qlsv.server.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.database.DatabaseManager;
import com.qlsv.database.dao.AuditDAO;
import com.qlsv.network.UDPPacket;
import com.qlsv.security.SecurityManager;
import com.qlsv.server.SessionManager;
import com.qlsv.server.UDPServer;
import com.qlsv.ui.ModernTableHelper;
import com.qlsv.ui.UiTheme;
import com.qlsv.ui.WrapLayout;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * ============================================================================
 * FILE: ChaosAndIdsPanel.java
 * NGƯỜI PHỤ TRÁCH: Nguyễn Quang Hoàng (MSSV: N24DTCN032) - Thành viên Nòng cốt (19%)
 *   + Đồng phụ trách Bảng Nhật ký Thanh tra (Audit Table): Nguyễn Duy Quang Nhật (N24DTCN119 - 20%).
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Tab 2 trên ServerGUI: Phòng thí nghiệm Mạng RUDP 2.0 (Network Chaos Simulator),
 *      Bộ 4 kịch bản Kiểm thử Xâm nhập trực tiếp IDS, Quản trị Khóa sổ điểm / Broadcast toàn trường,
 *      Đo kiểm chịu tải Stress Benchmark 50 gói đa luồng và Bảng Nhật ký Thanh tra Audit Log.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - simulateMitmTamperingAttack(), simulateReplayAttack(), simulateBruteForceAttack(),
 *      simulateSpamFloodAttack(): Mở DatagramSocket độc lập bắn 4 kiểu tấn công mạng vào
 *      cổng Server để kiểm chứng khả năng phát hiện & chặn đứng của IDS Server.
 *    - runRudpStressBenchmark(): Chạy 5 luồng bắn 50 gói PING song song đo Throughput & RTT.
 *    - toggleGradebookLock() / handleBroadcast(): Khóa/Mở sổ điểm và phát thông báo UDP Push.
 *    - refreshAuditLogs() / updateTelemetry(): Cập nhật bảng thanh tra và chỉ số gói tin.
 * ============================================================================
 */
public class ChaosAndIdsPanel extends JPanel {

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

        setLayout(new BorderLayout(8, 8));
        setBackground(UiTheme.BG_CANVAS);
        setBorder(new EmptyBorder(10, 10, 10, 10));

        JPanel topBox = UiTheme.createCardPanel(8, 10);
        topBox.setLayout(new GridBagLayout());
        topBox.setBorder(UiTheme.createTitledCardBorder(
                "PHÒNG THÍ NGHIỆM MẠNG RUDP 2.0 (CHAOS), KIỂM THỬ XÂM NHẬP (IDS) & QUẢN TRỊ", UiTheme.PTIT_RED));

        JPanel row1 = new JPanel(new WrapLayout(FlowLayout.LEFT, 6, 3));
        row1.setOpaque(false);

        JComboBox<String> cbDropRate = new JComboBox<>(new String[]{
                "0% Rớt Gói (Lý Tưởng)", "20% Rớt Gói (ARQ)", "40% Rớt Gói (Nghẽn)", "60% Rớt Gói (Cực Hạn)"
        });
        cbDropRate.addActionListener(e -> {
            int idx = cbDropRate.getSelectedIndex();
            int rate = idx == 1 ? 20 : (idx == 2 ? 40 : (idx == 3 ? 60 : 0));
            UDPServer s = serverSupplier.get();
            if (s != null) s.setSimulatedDropRatePercent(rate);
            runAuditAndRefresh("CHAOS_DROP_CONFIG", "Cấu hình giả lập rớt gói RUDP = " + rate + "%");
        });

        JComboBox<String> cbLatency = new JComboBox<>(new String[]{"0 ms (LAN)", "120 ms (WAN/4G)", "300 ms (Nghẽn)"});
        cbLatency.addActionListener(e -> {
            int idx = cbLatency.getSelectedIndex();
            int lat = idx == 1 ? 120 : (idx == 2 ? 300 : 0);
            UDPServer s = serverSupplier.get();
            if (s != null) s.setSimulatedLatencyMs(lat);
            runAuditAndRefresh("CHAOS_LATENCY_CONFIG", "Cấu hình độ trễ mạng RUDP = " + lat + " ms");
        });

        JComboBox<SecurityManager.EncryptionAlgo> cbCipher = new JComboBox<>(SecurityManager.EncryptionAlgo.values());
        cbCipher.setSelectedItem(SecurityManager.getCurrentAlgo());
        cbCipher.addActionListener(e -> {
            SecurityManager.EncryptionAlgo selected = (SecurityManager.EncryptionAlgo) cbCipher.getSelectedItem();
            if (selected == null || selected == SecurityManager.getCurrentAlgo()) return;
            if (DatabaseManager.getInstance().isConnected() && DatabaseManager.getInstance().isDesKeyUnlocked()) {
                JOptionPane.showMessageDialog(ChaosAndIdsPanel.this,
                        "CSDL đang mở khóa! Để chuyển đổi chuẩn mã hóa an toàn mà không làm lệch dữ liệu,\n"
                        + "vui lòng dùng nút [Xoay Khóa (DES <-> AES-256)] ở Tab 1.",
                        "Khuyến Nghị Xoay Khóa An Toàn", JOptionPane.INFORMATION_MESSAGE);
                cbCipher.setSelectedItem(SecurityManager.getCurrentAlgo());
                return;
            }
            SecurityManager.setCurrentAlgo(selected);
            DatabaseManager.getInstance().lockDesKey();
            logger.accept("[BẢO MẬT CSDL] Đã chuyển thuật toán mã hóa sang: " + selected.getDisplayName());
            onStateChanged.run();
            runAuditAndRefresh("SWITCH_CIPHER_ALGO", "Chuyển thuật toán mã hóa CSDL sang: " + selected.getDisplayName());
        });

        row1.add(new JLabel("Mất gói:"));
        row1.add(cbDropRate);
        row1.add(new JLabel("Độ trễ:"));
        row1.add(cbLatency);
        row1.add(new JLabel("Mã hóa:"));
        row1.add(cbCipher);

        JPanel row2 = new JPanel(new WrapLayout(FlowLayout.LEFT, 8, 4));
        row2.setOpaque(false);
        row2.setAlignmentX(Component.LEFT_ALIGNMENT);

        btnLockGradebook = UiTheme.successButton("Khóa Sổ Điểm (Đang Mở)");
        btnLockGradebook.addActionListener(e -> toggleGradebookLock());
        JButton btnBroadcast = UiTheme.infoButton("Phát Thông Báo Push");
        btnBroadcast.addActionListener(e -> handleBroadcast());
        JButton btnRefreshAudit = UiTheme.outlineButton("Tải Lại Audit Log");
        btnRefreshAudit.addActionListener(e -> refreshAuditLogs());
        JButton btnStress = UiTheme.secondaryButton("Đo Chịu Tải (50 Gói)");
        btnStress.addActionListener(e -> runRudpStressBenchmark());

        lblChaosTelemetry = UiTheme.createPillBadge("Gói: 0 | Rớt: 0 | IDS: 0 | Push: 0", UiTheme.INFO_BG, UiTheme.INFO);

        row2.add(btnLockGradebook);
        row2.add(btnBroadcast);
        row2.add(btnRefreshAudit);
        row2.add(btnStress);
        row2.add(lblChaosTelemetry);

        JPanel row3 = new JPanel(new WrapLayout(FlowLayout.LEFT, 6, 4));
        row3.setOpaque(false);
        row3.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel lblIdsTitle = new JLabel("Kiểm thử IDS:");
        lblIdsTitle.setFont(UiTheme.FONT_SMALL_BOLD);
        lblIdsTitle.setForeground(UiTheme.PTIT_RED);
        row3.add(lblIdsTitle);

        JButton btnMitm = UiTheme.dangerButton("1. MITM (HMAC Tamper)");
        btnMitm.addActionListener(e -> simulateMitmTamperingAttack());
        JButton btnReplay = UiTheme.outlineButton("2. Replay Attack");
        btnReplay.addActionListener(e -> simulateReplayAttack());
        JButton btnBrute = UiTheme.outlineButton("3. Brute-Force (5 Lần)");
        btnBrute.addActionListener(e -> simulateBruteForceAttack());
        JButton btnFlood = UiTheme.outlineButton("4. Spam / DoS Flood (20 Lệnh)");
        btnFlood.addActionListener(e -> simulateSpamFloodAttack());

        row3.add(btnMitm);
        row3.add(btnReplay);
        row3.add(btnBrute);
        row3.add(btnFlood);

        GridBagConstraints tgbc = new GridBagConstraints();
        tgbc.gridx = 0;
        tgbc.weightx = 1.0;
        tgbc.fill = GridBagConstraints.HORIZONTAL;
        tgbc.gridy = 0; topBox.add(row1, tgbc);
        tgbc.gridy = 1; topBox.add(row2, tgbc);
        tgbc.gridy = 2; topBox.add(row3, tgbc);
        add(topBox, BorderLayout.NORTH);

        String[] auditCols = {"ID", "Tài Khoản", "Loại Thao Tác", "Chi Tiết Thanh Tra", "Địa Chỉ IP", "Thời Gian Ghi Nhận"};
        auditTableModel = new DefaultTableModel(auditCols, 0) {
            @Override public boolean isCellEditable(int row, int col) { return false; }
        };
        JTable tblAudit = new JTable(auditTableModel);
        ModernTableHelper.styleTable(tblAudit);
        ModernTableHelper.applyColumnWidths(tblAudit, 50, 90, 145, 390, 100, 155);
        ModernTableHelper.applySemanticRenderers(tblAudit, Set.of(0, 4), Set.of(1), Set.of(0, 4, 5), Set.of(2));

        JScrollPane sp = new JScrollPane(tblAudit);
        sp.getViewport().setBackground(Color.WHITE);
        sp.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER_SUBTLE, 1, true));
        add(sp, BorderLayout.CENTER);
    }

    private void runAuditAndRefresh(String action, String details) {
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() {
                DatabaseManager.getInstance().logAudit("admin", action, details, "127.0.0.1");
                return null;
            }
            @Override protected void done() {
                updateTelemetry();
                refreshAuditLogs();
            }
        }.execute();
    }

    private void toggleGradebookLock() {
        boolean newLock = !SessionManager.getInstance().isGradebookLocked();
        btnLockGradebook.setEnabled(false);
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() {
                SessionManager.getInstance().setGradebookLocked(newLock, "Phòng Giáo Vụ PTIT");
                DatabaseManager.getInstance().setPersistedGradebookLocked(newLock);
                String msg = newLock ? "ĐÃ KHÓA SỔ ĐIỂM HỌC KỲ" : "ĐÃ MỞ KHÓA SỔ ĐIỂM HỌC KỲ";
                DatabaseManager.getInstance().logAudit("admin", newLock ? "LOCK_GRADEBOOK" : "UNLOCK_GRADEBOOK", msg, "127.0.0.1");
                UDPServer s = serverSupplier.get();
                if (s != null) s.broadcastPushEvent("GRADE_LOCK", msg, String.valueOf(newLock));
                return null;
            }
            @Override protected void done() {
                btnLockGradebook.setEnabled(true);
                btnLockGradebook.setText(newLock ? "Mở Khóa Sổ Điểm (Đang Khóa)" : "Khóa Sổ Điểm (Đang Mở)");
                btnLockGradebook.setBackground(newLock ? UiTheme.DANGER : UiTheme.SUCCESS);
                logger.accept("[GIÁO VỤ] " + (newLock ? "Đã khóa sổ điểm" : "Đã mở khóa sổ điểm"));
                refreshAuditLogs();
            }
        }.execute();
    }

    private void handleBroadcast() {
        String msg = JOptionPane.showInputDialog(this,
                "Nhập nội dung thông báo phát trực tiếp (UDP Server-Push) xuống mọi Cổng Sinh Viên:",
                "Phòng Đào Tạo PTIT: Đã công bố kết quả học tập mới!");
        if (msg == null || msg.trim().isEmpty()) return;
        final String clean = msg.trim();
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() {
                DatabaseManager.getInstance().logAudit("admin", "BROADCAST_PUSH", "Phát thông báo: " + clean, "127.0.0.1");
                UDPServer s = serverSupplier.get();
                if (s != null) s.broadcastPushEvent("ANNOUNCEMENT", "Phòng Đào Tạo PTIT: " + clean, clean);
                return null;
            }
            @Override protected void done() { refreshAuditLogs(); }
        }.execute();
    }

    public void updateTelemetry() {
        UDPServer s = serverSupplier.get();
        if (s != null) {
            lblChaosTelemetry.setText(String.format("Gói: %d | Rớt: %d | IDS: %d | Push: %d",
                    s.getTotalPacketsReceived(), s.getTotalPacketsDroppedByChaos(),
                    s.getTotalSecurityThreatsBlocked(), s.getActivePushSubscriberCount()));
        }
    }

    public void refreshAuditLogs() {
        new SwingWorker<List<AuditDAO.AuditEntry>, Void>() {
            @Override protected List<AuditDAO.AuditEntry> doInBackground() {
                return DatabaseManager.getInstance().getRecentAuditLogs(150);
            }
            @Override protected void done() {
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

    private void runIdsSimulationAsync(String dialogTitle, Callable<String> task) {
        new SwingWorker<String, Void>() {
            @Override protected String doInBackground() throws Exception { return task.call(); }
            @Override protected void done() {
                refreshAuditLogs();
                updateTelemetry();
                try {
                    JOptionPane.showMessageDialog(ChaosAndIdsPanel.this, get(), dialogTitle, JOptionPane.WARNING_MESSAGE);
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    JOptionPane.showMessageDialog(ChaosAndIdsPanel.this, "Lỗi giả lập IDS: " + cause.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void simulateMitmTamperingAttack() {
        UDPServer s = requireRunningServer();
        if (s == null) return;
        runIdsSimulationAsync("IDS Chặn Tấn Công MITM", () -> {
            try (DatagramSocket sock = new DatagramSocket()) {
                sock.setSoTimeout(3000);
                UDPPacket pkt = UDPPacket.createUpdateRequest(
                        "{\"studentId\":\"SV001\",\"fullName\":\"SV Demo\",\"scoreMath\":7.0,\"scoreLiterature\":7.0,\"scoreEnglish\":7.0}",
                        "attacker-token");
                pkt.setSequenceNum(9901);
                pkt.signPacket();
                String validHmac = pkt.getHmacSignature();
                pkt.setPayload("{\"studentId\":\"SV001\",\"fullName\":\"HACKED 10.0\",\"scoreMath\":10.0,\"scoreLiterature\":10.0,\"scoreEnglish\":10.0}");
                byte[] tampered = pkt.toBytesWithoutResigning();
                sock.send(new DatagramPacket(tampered, tampered.length, InetAddress.getByName("127.0.0.1"), s.getPort()));
                byte[] buf = new byte[8192];
                DatagramPacket rx = new DatagramPacket(buf, buf.length);
                sock.receive(rx);
                UDPPacket resp = UDPPacket.fromBytes(rx.getData(), rx.getLength());
                return "1. HMAC gốc: " + validHmac + "\n2. Phản ứng IDS Server: " + (resp != null ? resp.getMessage() : "Đã chặn");
            }
        });
    }

    private void simulateReplayAttack() {
        UDPServer s = requireRunningServer();
        if (s == null) return;
        runIdsSimulationAsync("IDS Chặn Replay Attack", () -> {
            try (DatagramSocket sock = new DatagramSocket()) {
                sock.setSoTimeout(3000);
                UDPPacket pkt = UDPPacket.createUpdateRequest(
                        "{\"studentId\":\"SV001\",\"fullName\":\"SV Demo\",\"scoreMath\":9.5,\"scoreLiterature\":9.5,\"scoreEnglish\":9.5}",
                        "captured-old-token");
                pkt.setSequenceNum(9902);
                pkt.setTimestamp(System.currentTimeMillis() - (15 * 60 * 1000L));
                pkt.signPacket();
                byte[] replayBytes = pkt.toBytesWithoutResigning();
                sock.send(new DatagramPacket(replayBytes, replayBytes.length, InetAddress.getByName("127.0.0.1"), s.getPort()));
                byte[] buf = new byte[8192];
                DatagramPacket rx = new DatagramPacket(buf, buf.length);
                sock.receive(rx);
                UDPPacket resp = UDPPacket.fromBytes(rx.getData(), rx.getLength());
                return "Độ lệch Timestamp = 900s (> 300s).\nPhản ứng IDS: " + (resp != null ? resp.getMessage() : "Đã hủy");
            }
        });
    }

    private void simulateBruteForceAttack() {
        UDPServer s = requireRunningServer();
        if (s == null) return;
        final String target = "hacker_demo";
        SessionManager.getInstance().clearLoginFailures(target);
        runIdsSimulationAsync("IDS Khóa Chống Brute-Force", () -> {
            StringBuilder sb = new StringBuilder("=== GIẢ LẬP BRUTE-FORCE ===\n\n");
            try (DatagramSocket sock = new DatagramSocket()) {
                sock.setSoTimeout(3000);
                InetAddress addr = InetAddress.getByName("127.0.0.1");
                for (int i = 1; i <= 6; i++) {
                    UDPPacket p = UDPPacket.createLogin(target, "wrong_" + i);
                    p.setSequenceNum(9910 + i);
                    byte[] bytes = p.toBytes();
                    sock.send(new DatagramPacket(bytes, bytes.length, addr, s.getPort()));
                    byte[] buf = new byte[8192];
                    DatagramPacket rx = new DatagramPacket(buf, buf.length);
                    sock.receive(rx);
                    UDPPacket resp = UDPPacket.fromBytes(rx.getData(), rx.getLength());
                    sb.append(String.format("• Lần #%d: %s\n", i, resp != null ? resp.getMessage() : "Timeout"));
                }
            }
            return sb.toString();
        });
    }

    private void simulateSpamFloodAttack() {
        UDPServer s = requireRunningServer();
        if (s == null) return;
        final String token = "spam-bot-session-999";
        SessionManager.getInstance().clearSpamState("127.0.0.1:" + token);
        runIdsSimulationAsync("IDS Chặn Spam Flood", () -> {
            StringBuilder sb = new StringBuilder("=== GIẢ LẬP SPAM / DoS FLOOD ===\n\n");
            int blockedAt = -1;
            try (DatagramSocket sock = new DatagramSocket()) {
                sock.setSoTimeout(3000);
                InetAddress addr = InetAddress.getByName("127.0.0.1");
                for (int i = 1; i <= 20; i++) {
                    UDPPacket p = UDPPacket.createSubmitGradeAppeal("SV001", "INT1339", "Spam #" + i, token);
                    p.setSequenceNum(9950 + i);
                    byte[] bytes = p.toBytes();
                    sock.send(new DatagramPacket(bytes, bytes.length, addr, s.getPort()));
                    byte[] buf = new byte[8192];
                    DatagramPacket rx = new DatagramPacket(buf, buf.length);
                    sock.receive(rx);
                    UDPPacket resp = UDPPacket.fromBytes(rx.getData(), rx.getLength());
                    String msg = resp != null ? resp.getMessage() : "";
                    if (i <= 2 || msg.contains("CHẶN SPAM")) sb.append(String.format("• Gói #%02d: %s\n", i, msg));
                    if (blockedAt < 0 && msg.contains("CHẶN SPAM")) blockedAt = i;
                }
            } finally {
                SessionManager.getInstance().clearSpamState("127.0.0.1:" + token);
            }
            return sb.append("\n-> Chặn bot spam từ gói #").append(blockedAt).toString();
        });
    }

    private void runRudpStressBenchmark() {
        UDPServer s = requireRunningServer();
        if (s == null) return;
        if (!DatabaseManager.getInstance().isConnected() || !DatabaseManager.getInstance().isDesKeyUnlocked()) {
            JOptionPane.showMessageDialog(this, "Cần kết nối CSDL và mở khóa DES trên Tab 1 trước khi chạy Benchmark!", "Thiếu điều kiện", JOptionPane.WARNING_MESSAGE);
            return;
        }
        final int totalPackets = 50, threadCount = 5, perThread = 10, targetPort = s.getPort();
        new SwingWorker<String, Void>() {
            @Override protected String doInBackground() throws Exception {
                long startNs = System.nanoTime();
                AtomicInteger ok = new AtomicInteger(0);
                AtomicLong sumRtt = new AtomicLong(0), maxRtt = new AtomicLong(0), retries = new AtomicLong(0);
                ExecutorService pool = Executors.newFixedThreadPool(threadCount);
                CountDownLatch latch = new CountDownLatch(threadCount);
                for (int t = 0; t < threadCount; t++) {
                    pool.submit(() -> {
                        try (UDPClient c = new UDPClient("127.0.0.1", targetPort)) {
                            c.login("giangvien", "ptit123");
                            for (int i = 0; i < perThread; i++) {
                                c.getStudentsPage(1, 10, "");
                                long rtt = c.getLastRttMs();
                                ok.incrementAndGet();
                                sumRtt.addAndGet(rtt);
                                maxRtt.updateAndGet(prev -> Math.max(prev, rtt));
                            }
                            retries.addAndGet(c.getTotalRetransmissions());
                        } catch (Exception ignored) {
                        } finally { latch.countDown(); }
                    });
                }
                latch.await(30, TimeUnit.SECONDS);
                pool.shutdownNow();
                long ms = Math.max(1, (System.nanoTime() - startNs) / 1_000_000);
                int doneCount = ok.get();
                return String.format("=== ĐO KIỂM CHỊU TẢI RUDP 2.0 ===\n• Thành công: %d/%d gói (%d luồng)\n• Thời gian: %d ms | %.1f gói/s\n• Avg RTT: %.2f ms | Max RTT: %d ms | Retries: %d",
                        doneCount, totalPackets, threadCount, ms, (doneCount * 1000.0) / ms,
                        doneCount > 0 ? sumRtt.get() * 1.0 / doneCount : 0.0, maxRtt.get(), retries.get());
            }
            @Override protected void done() {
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
