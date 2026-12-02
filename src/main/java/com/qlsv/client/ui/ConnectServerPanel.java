package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.function.Consumer;

/**
 * Bước 1 (Đề tài 12): Nhập Địa chỉ và Cổng UDP của Server, kiểm tra bằng gói PING/PONG.
 * Thất bại sẽ thông báo lỗi và giữ nguyên màn hình này để người dùng nhập lại.
 */
public class ConnectServerPanel extends JPanel {

    public static final Color PTIT_RED = new Color(200, 16, 46);
    public static final Color PTIT_DARK = new Color(33, 37, 41);

    private final JTextField txtServerHost = new JTextField("127.0.0.1", 20);
    private final JTextField txtServerPort = new JTextField("9876", 8);
    private final JButton btnConnect = new JButton("KẾT NỐI MÁY CHỦ (PING UDP)");
    private final JLabel lblStatus = new JLabel("Vui lòng nhập địa chỉ IP/Hostname và Cổng UDP của Server để bắt đầu.");

    private final Consumer<UDPClient> onConnected;

    public ConnectServerPanel(Consumer<UDPClient> onConnected) {
        this.onConnected = onConnected;
        initUI();
    }

    private void initUI() {
        setLayout(new GridBagLayout());
        setBackground(new Color(244, 246, 250));

        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(220, 224, 232), 1, true),
                new EmptyBorder(28, 34, 28, 34)
        ));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 8, 8, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridwidth = 2;

        JLabel lblStep = new JLabel("BƯỚC 1 / 3 — KẾT NỐI MÁY CHỦ UDP (ĐỀ TÀI 12)");
        lblStep.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblStep.setForeground(PTIT_RED);
        gbc.gridx = 0; gbc.gridy = 0;
        card.add(lblStep, gbc);

        JLabel lblTitle = new JLabel("Hệ Thống Quản Lý Sinh Viên PTIT (RUDP Client)");
        lblTitle.setFont(new Font("Segoe UI", Font.BOLD, 20));
        lblTitle.setForeground(PTIT_DARK);
        gbc.gridy = 1;
        card.add(lblTitle, gbc);

        JLabel lblSub = new JLabel("Nhập tên máy / địa chỉ IP và cổng UDP của Server. Hệ thống sẽ gửi gói PING xác thực.");
        lblSub.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        lblSub.setForeground(new Color(100, 108, 120));
        gbc.gridy = 2;
        card.add(lblSub, gbc);

        gbc.gridwidth = 1;
        gbc.gridy = 3; gbc.gridx = 0; gbc.weightx = 0.0;
        JLabel lblHost = new JLabel("Địa chỉ / Tên Server:");
        lblHost.setFont(new Font("Segoe UI", Font.BOLD, 13));
        card.add(lblHost, gbc);

        gbc.gridx = 1; gbc.weightx = 1.0;
        txtServerHost.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        txtServerHost.setName("txtServerHost");
        card.add(txtServerHost, gbc);

        gbc.gridy = 4; gbc.gridx = 0; gbc.weightx = 0.0;
        JLabel lblPort = new JLabel("Cổng UDP Server:");
        lblPort.setFont(new Font("Segoe UI", Font.BOLD, 13));
        card.add(lblPort, gbc);

        gbc.gridx = 1; gbc.weightx = 1.0;
        txtServerPort.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        txtServerPort.setName("txtServerPort");
        card.add(txtServerPort, gbc);

        gbc.gridy = 5; gbc.gridx = 0; gbc.gridwidth = 2;
        btnConnect.setFont(new Font("Segoe UI", Font.BOLD, 14));
        btnConnect.setBackground(PTIT_RED);
        btnConnect.setForeground(Color.WHITE);
        btnConnect.setFocusPainted(false);
        btnConnect.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btnConnect.setName("btnStep1Connect");
        btnConnect.addActionListener(e -> attemptPing());
        card.add(btnConnect, gbc);

        gbc.gridy = 6;
        lblStatus.setFont(new Font("Segoe UI", Font.ITALIC, 12));
        lblStatus.setForeground(new Color(95, 105, 118));
        lblStatus.setName("lblStep1Status");
        card.add(lblStatus, gbc);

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
            return;
        }

        btnConnect.setEnabled(false);
        lblStatus.setForeground(new Color(0, 102, 204));
        lblStatus.setText("Đang gửi gói PING tới " + host + ":" + port + " ...");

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
                try {
                    UDPClient connected = get();
                    if (connected != null) {
                        lblStatus.setForeground(new Color(0, 135, 65));
                        lblStatus.setText("Kết nối Server thành công! RTT = " + connected.getLastRttMs() + " ms.");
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
        lblStatus.setForeground(PTIT_RED);
        lblStatus.setText(msg);
        if (SwingUtilities.getWindowAncestor(this) != null && isShowing()) {
            JOptionPane.showMessageDialog(this,
                    msg + "\nVui lòng kiểm tra lại Địa chỉ & Cổng UDP của Server rồi thử lại.",
                    "Kết nối Server thất bại (Bước 1)",
                    JOptionPane.WARNING_MESSAGE);
        }
    }
}
