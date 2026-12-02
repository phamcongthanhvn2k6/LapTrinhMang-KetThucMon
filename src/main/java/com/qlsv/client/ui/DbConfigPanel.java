package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.model.SqlConfig;
import com.qlsv.network.UDPPacket;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.ItemEvent;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Bước 2 (Đề tài 12): Nhập Loại CSDL, Địa chỉ SQL, Cổng SQL (hiển thị rõ), Tên DB,
 * Username, Password để gửi lên Server qua gói CONNECT_DB.
 */
public class DbConfigPanel extends JPanel {

    public static final Color PTIT_RED = new Color(200, 16, 46);
    public static final Color PTIT_DARK = new Color(33, 37, 41);

    private final JComboBox<SqlConfig.DbType> cbDbType = new JComboBox<>(SqlConfig.DbType.values());
    private final JTextField txtDbHost = new JTextField("localhost", 18);
    private final JTextField txtDbPort = new JTextField("3306", 8);
    private final JTextField txtDbName = new JTextField("student_db", 18);
    private final JTextField txtDbUser = new JTextField("sa", 18);
    private final JPasswordField txtDbPass = new JPasswordField("", 18);

    private final JButton btnConnectDb = new JButton("GỬI CẤU HÌNH & KẾT NỐI SQL");
    private final JButton btnUseExistingDb = new JButton("TIẾP TỤC DÙNG DB SERVER ĐANG MỞ");
    private final JButton btnBackStep1 = new JButton("← Đổi Server UDP");
    private final JLabel lblStatus = new JLabel("Nhập thông số SQL Server / MySQL / PostgreSQL / H2 để Server kết nối.");

    private final Supplier<UDPClient> clientSupplier;
    private final Runnable onBackToStep1;
    private final Consumer<String> onDbReady;

    public DbConfigPanel(Supplier<UDPClient> clientSupplier, Runnable onBackToStep1, Consumer<String> onDbReady) {
        this.clientSupplier = clientSupplier;
        this.onBackToStep1 = onBackToStep1;
        this.onDbReady = onDbReady;
        initUI();
    }

    private void initUI() {
        setLayout(new GridBagLayout());
        setBackground(new Color(244, 246, 250));

        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(220, 224, 232), 1, true),
                new EmptyBorder(24, 32, 24, 32)
        ));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 8, 6, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridwidth = 2;

        JLabel lblStep = new JLabel("BƯỚC 2 / 3 — CẤU HÌNH CƠ SỞ DỮ LIỆU SQL (ĐỀ TÀI 12)");
        lblStep.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblStep.setForeground(PTIT_RED);
        gbc.gridx = 0; gbc.gridy = 0;
        card.add(lblStep, gbc);

        JLabel lblTitle = new JLabel("Gửi Thông Tin Kết Nối CSDL Lên Server");
        lblTitle.setFont(new Font("Segoe UI", Font.BOLD, 19));
        lblTitle.setForeground(PTIT_DARK);
        gbc.gridy = 1;
        card.add(lblTitle, gbc);

        gbc.gridwidth = 1;
        cbDbType.setSelectedItem(SqlConfig.DbType.MYSQL);
        cbDbType.setName("cbDbType");
        txtDbHost.setName("txtDbHost");
        txtDbPort.setName("txtDbPort");
        txtDbName.setName("txtDbName");
        txtDbUser.setName("txtDbUser");
        txtDbPass.setName("txtDbPass");

        cbDbType.addItemListener(e -> {
            if (e.getStateChange() == ItemEvent.SELECTED) {
                applyDefaultPortAndUser((SqlConfig.DbType) cbDbType.getSelectedItem());
            }
        });

        addRow(card, gbc, 2, "Hệ quản trị CSDL:", cbDbType);
        addRow(card, gbc, 3, "Host / IP SQL Server:", txtDbHost);
        addRow(card, gbc, 4, "Cổng (Port) SQL:", txtDbPort);
        addRow(card, gbc, 5, "Tên Database:", txtDbName);
        addRow(card, gbc, 6, "Username SQL:", txtDbUser);
        addRow(card, gbc, 7, "Password SQL:", txtDbPass);

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        btnPanel.setOpaque(false);

        btnBackStep1.setFocusPainted(false);
        btnBackStep1.addActionListener(e -> {
            if (onBackToStep1 != null) onBackToStep1.run();
        });

        btnUseExistingDb.setBackground(new Color(0, 123, 85));
        btnUseExistingDb.setForeground(Color.WHITE);
        btnUseExistingDb.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnUseExistingDb.setFocusPainted(false);
        btnUseExistingDb.setVisible(false);
        btnUseExistingDb.addActionListener(e -> {
            UDPClient c = clientSupplier.get();
            if (c != null && c.isServerDbConnected() && onDbReady != null) {
                onDbReady.accept(c.getServerDbSummary());
            }
        });

        btnConnectDb.setBackground(PTIT_RED);
        btnConnectDb.setForeground(Color.WHITE);
        btnConnectDb.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btnConnectDb.setFocusPainted(false);
        btnConnectDb.setName("btnStep2ConnectDb");
        btnConnectDb.addActionListener(e -> attemptConnectDb());

        btnPanel.add(btnBackStep1);
        btnPanel.add(btnUseExistingDb);
        btnPanel.add(btnConnectDb);

        gbc.gridx = 0; gbc.gridy = 8; gbc.gridwidth = 2;
        card.add(btnPanel, gbc);

        gbc.gridy = 9;
        lblStatus.setFont(new Font("Segoe UI", Font.ITALIC, 12));
        lblStatus.setForeground(new Color(95, 105, 118));
        lblStatus.setName("lblStep2Status");
        card.add(lblStatus, gbc);

        add(card);
    }

    private void addRow(JPanel card, GridBagConstraints gbc, int row, String label, JComponent field) {
        gbc.gridy = row;
        gbc.gridx = 0;
        gbc.weightx = 0.0;
        JLabel lbl = new JLabel(label);
        lbl.setFont(new Font("Segoe UI", Font.BOLD, 13));
        card.add(lbl, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        field.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        card.add(field, gbc);
    }

    public void applyDefaultPortAndUser(SqlConfig.DbType type) {
        if (type == SqlConfig.DbType.SQL_SERVER) {
            txtDbPort.setText("1433");
            txtDbUser.setText("sa");
            txtDbName.setText("student_db");
        } else if (type == SqlConfig.DbType.MYSQL) {
            txtDbPort.setText("3306");
            txtDbUser.setText("root");
            txtDbName.setText("student_db");
        } else if (type == SqlConfig.DbType.POSTGRESQL) {
            txtDbPort.setText("5432");
            txtDbUser.setText("postgres");
            txtDbName.setText("postgres");
        } else {
            txtDbPort.setText("0");
            txtDbUser.setText("sa");
            txtDbName.setText("qlsv_db");
        }
    }

    public void refreshServerDbHint() {
        UDPClient c = clientSupplier.get();
        if (c != null && c.isServerDbConnected()) {
            btnUseExistingDb.setVisible(true);
            lblStatus.setForeground(new Color(0, 123, 85));
            lblStatus.setText("Server đang mở sẵn DB: " + c.getServerDbSummary()
                    + ". Bạn có thể kết nối DB mới hoặc tiếp tục dùng DB hiện có.");
        } else {
            btnUseExistingDb.setVisible(false);
            lblStatus.setForeground(new Color(95, 105, 118));
            lblStatus.setText("Server chưa mở kết nối CSDL. Vui lòng nhập thông số SQL để gửi lên Server.");
        }
    }

    public SqlConfig buildConfig() throws IllegalArgumentException {
        SqlConfig.DbType type = (SqlConfig.DbType) cbDbType.getSelectedItem();
        String host = txtDbHost.getText().trim();
        String dbName = txtDbName.getText().trim();
        String user = txtDbUser.getText().trim();
        String pass = new String(txtDbPass.getPassword());

        int port;
        try {
            port = Integer.parseInt(txtDbPort.getText().trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Cổng SQL phải là số nguyên (VD: 1433, 3306, 5432, hoặc 0 với H2/SQLite)!");
        }
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("Cổng SQL phải trong khoảng 0–65535!");
        }
        if (dbName.isEmpty()) {
            throw new IllegalArgumentException("Tên Database không được để trống!");
        }
        return new SqlConfig(type, host, port, dbName, user, pass);
    }

    public void attemptConnectDb() {
        UDPClient client = clientSupplier.get();
        if (client == null) {
            showFailure("Chưa có kết nối UDP tới Server!");
            return;
        }
        SqlConfig config;
        try {
            config = buildConfig();
        } catch (IllegalArgumentException ex) {
            showFailure(ex.getMessage());
            return;
        }

        btnConnectDb.setEnabled(false);
        lblStatus.setForeground(new Color(0, 102, 204));
        lblStatus.setText("Đang gửi cấu hình SQL (" + config.getDbType() + ") lên Server...");

        new SwingWorker<UDPPacket, Void>() {
            private String errorMsg;

            @Override
            protected UDPPacket doInBackground() {
                try {
                    return client.connectDatabase(config);
                } catch (Exception ex) {
                    errorMsg = ex.getMessage();
                    return null;
                }
            }

            @Override
            protected void done() {
                btnConnectDb.setEnabled(true);
                try {
                    UDPPacket resp = get();
                    if (resp != null && resp.isSuccess()) {
                        lblStatus.setForeground(new Color(0, 135, 65));
                        lblStatus.setText(resp.getMessage());
                        if (onDbReady != null) {
                            onDbReady.accept(client.getServerDbSummary());
                        }
                    } else {
                        String msg = resp != null ? resp.getMessage() : errorMsg;
                        showFailure(msg != null ? msg : "Kết nối CSDL SQL thất bại!");
                    }
                } catch (Exception ex) {
                    showFailure("Lỗi gửi cấu hình SQL: " + ex.getMessage());
                }
            }
        }.execute();
    }

    private void showFailure(String msg) {
        lblStatus.setForeground(PTIT_RED);
        lblStatus.setText(msg);
        if (SwingUtilities.getWindowAncestor(this) != null && isShowing()) {
            JOptionPane.showMessageDialog(this, msg, "Lỗi kết nối CSDL (Bước 2)", JOptionPane.ERROR_MESSAGE);
        }
    }
}
