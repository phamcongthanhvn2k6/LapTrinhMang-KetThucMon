package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.ui.UiTheme;
import com.qlsv.ui.WrapLayout;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.function.Consumer;

/**
 * ============================================================================
 * FILE: ConnectServerPanel.java
 * NGƯỜI PHỤ TRÁCH: Phạm Công Thành (MSSV: N24DTCN079) - Nhóm Trưởng (30%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Màn hình Bước 1/3 trong luồng Wizard chuẩn Đề tài 12 trên ClientGUI.
 *    - Cho phép người dùng nhập Địa chỉ IP/Hostname và Cổng UDP của Server (mặc định 9876),
 *      kiểm tra kết nối bằng gói tin RUDP PING/PONG trước khi mở Bước 2 (Cấu hình SQL).
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - attemptConnect(): Khởi tạo UDPClient(host, port) chạy bất đồng bộ qua SwingWorker
 *      (không gây đơ EDT), gửi gói PING đo RTT và đăng ký kênh đẩy UDP Server-Push.
 *    - showFailure(): Hiển thị cảnh báo ngay trong khung và giữ nguyên Bước 1 nếu sai IP/Port
 *      hoặc Máy chủ chưa bật, cho phép nhập lại tức thời.
 *
 * 3. ĐIỂM CẦN LƯU Ý KHI BẢO VỆ / VẤN ĐÁP:
 *    - Tuân thủ nghiêm quy tắc Đề tài 12: chỉ khi Server phản hồi PONG hợp lệ mới chuyển
 *      CardLayout sang Bước 2 (DbConfigPanel).
 * ============================================================================
 */
public class ConnectServerPanel extends JPanel {

    public static final Color PTIT_RED = UiTheme.PTIT_RED;

    private final JTextField txtServerHost = new JTextField("127.0.0.1", 22);
    private final JTextField txtServerPort = new JTextField("9876", 8);
    private final JButton btnConnect = UiTheme.primaryButton("KẾT NỐI MÁY CHỦ (PING UDP)");
    private final JProgressBar progressBar = new JProgressBar();
    private final JPanel alertPanel = new JPanel(new BorderLayout(8, 4));
    private final JLabel lblStatus = new JLabel("Sẵn sàng gửi gói PING kiểm tra máy chủ UDP.");

    private final Consumer<UDPClient> onConnected;

    public ConnectServerPanel(Consumer<UDPClient> onConnected) {
        this.onConnected = onConnected;
        initUI();
    }

    private void initUI() {
        setLayout(new GridBagLayout());
        setBackground(UiTheme.BG_CANVAS);
        setBorder(new EmptyBorder(16, 16, 16, 16));

        JPanel card = UiTheme.createCardPanel(26, 32);
        card.setLayout(new GridBagLayout());
        card.setPreferredSize(new Dimension(560, 355));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridwidth = 2;

        JPanel topMeta = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        topMeta.setOpaque(false);
        topMeta.add(UiTheme.createPillBadge("BƯỚC 1 / 3  •  ĐỀ TÀI 12", UiTheme.PTIT_SOFT_RED, PTIT_RED));
        gbc.gridx = 0; gbc.gridy = 0;
        card.add(topMeta, gbc);

        JLabel lblTitle = new JLabel("Kết Nối Máy Chủ UDP (PING / PONG)");
        lblTitle.setFont(UiTheme.FONT_TITLE);
        lblTitle.setForeground(UiTheme.TEXT_PRIMARY);
        gbc.gridy = 1;
        card.add(lblTitle, gbc);

        JLabel lblSub = new JLabel("<html>Nhập địa chỉ IP/Hostname và Cổng UDP của Server. Nếu máy chủ chưa chạy hoặc sai cổng, hệ thống sẽ báo lỗi để bạn nhập lại.</html>");
        lblSub.setFont(UiTheme.FONT_SMALL);
        lblSub.setForeground(UiTheme.TEXT_MUTED);
        gbc.gridy = 2;
        card.add(lblSub, gbc);

        gbc.gridwidth = 1;
        gbc.gridy = 3; gbc.gridx = 0; gbc.weightx = 0.0;
        JLabel lblHost = new JLabel("Địa chỉ / Hostname Server:");
        lblHost.setFont(UiTheme.FONT_BODY_BOLD);
        card.add(lblHost, gbc);

        gbc.gridx = 1; gbc.weightx = 1.0;
        UiTheme.styleField(txtServerHost, "VD: 127.0.0.1 hoặc IP mạng LAN");
        txtServerHost.setName("txtServerHost");
        card.add(txtServerHost, gbc);

        gbc.gridy = 4; gbc.gridx = 0; gbc.weightx = 0.0;
        JLabel lblPort = new JLabel("Cổng UDP Server:");
        lblPort.setFont(UiTheme.FONT_BODY_BOLD);
        card.add(lblPort, gbc);

        gbc.gridx = 1; gbc.weightx = 1.0;
        UiTheme.styleField(txtServerPort, "1 – 65535 (Mặc định: 9876)");
        txtServerPort.setName("txtServerPort");
        card.add(txtServerPort, gbc);

        // Quick preset + primary CTA
        JPanel actionRow = new JPanel(new WrapLayout(FlowLayout.RIGHT, 8, 2));
        actionRow.setOpaque(false);
        JButton btnDefault = UiTheme.outlineButton("Điền nhanh 127.0.0.1:9876");
        btnDefault.addActionListener(e -> {
            setHostAndPort("127.0.0.1", 9876);
            txtServerHost.requestFocusInWindow();
        });
        btnConnect.setName("btnStep1Connect");
        btnConnect.setFont(UiTheme.FONT_BODY_BOLD);
        btnConnect.addActionListener(e -> attemptPing());
        actionRow.add(btnDefault);
        actionRow.add(btnConnect);

        gbc.gridy = 5; gbc.gridx = 0; gbc.gridwidth = 2;
        card.add(actionRow, gbc);

        progressBar.setIndeterminate(true);
        progressBar.setVisible(false);
        progressBar.setPreferredSize(new Dimension(200, 6));
        gbc.gridy = 6;
        card.add(progressBar, gbc);

        // Inline status/alert banner
        alertPanel.setBackground(UiTheme.BG_SUBTLE);
        alertPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER_SUBTLE, 1, true),
                new EmptyBorder(8, 12, 8, 12)
        ));
        lblStatus.setFont(UiTheme.FONT_SMALL);
        lblStatus.setForeground(UiTheme.TEXT_MUTED);
        lblStatus.setName("lblStep1Status");
        alertPanel.add(lblStatus, BorderLayout.CENTER);
        gbc.gridy = 7;
        card.add(alertPanel, gbc);

        txtServerHost.addActionListener(e -> attemptPing());
        txtServerPort.addActionListener(e -> attemptPing());

        add(card);
    }

    public void setHostAndPort(String host, int port) {
        if (host != null && !host.isBlank()) {
            txtServerHost.setText(host.trim());
        }
        if (port > 0) {
            txtServerPort.setText(String.valueOf(port));
        }
    }

    public void attemptPing() {
        String host = txtServerHost.getText().trim();
        String portRaw = txtServerPort.getText().trim();

        if (host.isEmpty()) {
            showFailure("Địa chỉ Server không được để trống! Vui lòng nhập lại.");
            txtServerHost.requestFocusInWindow();
            return;
        }
        int port;
        try {
            port = Integer.parseInt(portRaw);
            if (port < 1 || port > 65535) {
                throw new NumberFormatException("Port out of range");
            }
        } catch (NumberFormatException ex) {
            showFailure("Cổng UDP '" + portRaw + "' không hợp lệ (1–65535)! Vui lòng nhập lại.");
            txtServerPort.requestFocusInWindow();
            return;
        }

        btnConnect.setEnabled(false);
        progressBar.setVisible(true);
        setAlertState(UiTheme.INFO_BG, UiTheme.INFO, "Đang gửi gói PING tới " + host + ":" + port + " ...");

        new SwingWorker<UDPClient, Void>() {
            private String errorMsg;

            @Override
            protected UDPClient doInBackground() {
                UDPClient probe = null;
                try {
                    probe = new UDPClient(host, port);
                    if (probe.pingServer()) {
                        return probe;
                    }
                    errorMsg = "Server không phản hồi PONG hợp lệ tại " + host + ":" + port;
                } catch (Exception ex) {
                    errorMsg = "Không thể kết nối tới Server (" + host + ":" + port + "): " + ex.getMessage();
                }
                if (probe != null) {
                    probe.close();
                }
                return null;
            }

            @Override
            protected void done() {
                btnConnect.setEnabled(true);
                progressBar.setVisible(false);
                try {
                    UDPClient connected = get();
                    if (connected != null) {
                        setAlertState(UiTheme.SUCCESS_BG, UiTheme.SUCCESS,
                                "Kết nối Server thành công! RTT = " + connected.getLastRttMs() + " ms.");
                        if (onConnected != null) {
                            onConnected.accept(connected);
                        }
                    } else {
                        showFailure(errorMsg != null ? errorMsg : "Kết nối thất bại. Vui lòng kiểm tra lại IP/Port Server.");
                    }
                } catch (Exception ex) {
                    showFailure("Lỗi kết nối: " + ex.getMessage());
                }
            }
        }.execute();
    }

    private void showFailure(String msg) {
        setAlertState(UiTheme.DANGER_BG, UiTheme.DANGER, msg);
        if (SwingUtilities.getWindowAncestor(this) != null && isShowing()) {
            JOptionPane.showMessageDialog(this,
                    msg + "\nVui lòng kiểm tra lại Địa chỉ & Cổng UDP của Server rồi thử lại.",
                    "Kết nối Server thất bại (Bước 1)",
                    JOptionPane.WARNING_MESSAGE);
        }
    }

    private void setAlertState(Color bg, Color fg, String text) {
        alertPanel.setBackground(bg);
        alertPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(fg, 1, true),
                new EmptyBorder(8, 12, 8, 12)
        ));
        lblStatus.setForeground(fg);
        lblStatus.setText("<html>" + text + "</html>");
    }
}
