package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.model.SqlConfig;
import com.qlsv.network.UDPPacket;
import com.qlsv.ui.UiTheme;
import com.qlsv.ui.WrapLayout;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.ItemEvent;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * ============================================================================
 * FILE: DbConfigPanel.java
 * NGƯỜI PHỤ TRÁCH: Hồ Quốc Khải (MSSV: N24DTCN042) - Thành viên (12%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Màn hình Bước 2/3 trong luồng Wizard Đề tài 12 trên ClientGUI.
 *    - Cho phép người dùng chọn hệ quản trị CSDL (H2_EMBEDDED, MYSQL, SQL_SERVER, POSTGRESQL,
 *      SQLITE_EMBEDDED) và nhập Host, Port SQL, Tên Database, Username, Password để gửi lên
 *      Server qua gói tin CONNECT_DB.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - applyDefaultPortAndUser(DbType): Tự động điền Port/User mặc định tương ứng từng loại DB
 *      (1433 SQL Server, 3306 MySQL, 5432 PostgreSQL/6543 Supabase, 0 H2/SQLite).
 *    - attemptConnectDb(): Gửi CONNECT_DB qua SwingWorker; nếu sai cấu hình sẽ báo lỗi rõ ràng
 *      ngay tại Bước 2 (không tự ý fallback âm thầm sang H2 giả kết nối thành công).
 *    - verifyAndUseExistingDb(): Cho phép Client thứ 2 tái sử dụng DB mà Server đã kết nối sẵn.
 * ============================================================================
 */
public class DbConfigPanel extends JPanel {

    public static final Color PTIT_RED = UiTheme.PTIT_RED;

    private final JComboBox<SqlConfig.DbType> cbDbType = new JComboBox<>(SqlConfig.DbType.values());
    private final JTextField txtDbHost = new JTextField("localhost", 18);
    private final JTextField txtDbPort = new JTextField("0", 8);
    private final JTextField txtDbName = new JTextField("qlsv_h2", 18);
    private final JTextField txtDbUser = new JTextField("sa", 18);
    private final JPasswordField txtDbPass = new JPasswordField("", 18);
    private final JLabel lblModeNote = new JLabel();

    private final JButton btnConnectDb = UiTheme.primaryButton("GỬI CẤU HÌNH & KẾT NỐI SQL");
    private final JButton btnUseExistingDb = UiTheme.successButton("TIẾP TỤC DÙNG DB SERVER ĐANG MỞ");
    private final JButton btnBackStep1 = UiTheme.outlineButton("← Đổi Server UDP");
    private final JProgressBar progressBar = new JProgressBar();
    private final JPanel alertPanel = new JPanel(new BorderLayout());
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
        setBackground(UiTheme.BG_CANVAS);
        setBorder(new EmptyBorder(14, 14, 14, 14));

        JPanel card = UiTheme.createCardPanel(18, 26);
        card.setLayout(new GridBagLayout());
        card.setPreferredSize(new Dimension(680, 445));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 6, 5, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridwidth = 2;

        JPanel metaRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        metaRow.setOpaque(false);
        metaRow.add(UiTheme.createPillBadge("BƯỚC 2 / 3  •  CẤU HÌNH CSDL SQL", UiTheme.PTIT_SOFT_RED, PTIT_RED));
        gbc.gridx = 0; gbc.gridy = 0;
        card.add(metaRow, gbc);

        JLabel lblTitle = new JLabel("Gửi Thông Số Kết Nối CSDL Lên Server");
        lblTitle.setFont(UiTheme.FONT_TITLE);
        lblTitle.setForeground(UiTheme.TEXT_PRIMARY);
        gbc.gridy = 1;
        card.add(lblTitle, gbc);

        gbc.gridwidth = 1;
        cbDbType.setName("cbDbType");
        txtDbHost.setName("txtDbHost");
        txtDbPort.setName("txtDbPort");
        txtDbName.setName("txtDbName");
        txtDbUser.setName("txtDbUser");
        txtDbPass.setName("txtDbPass");

        UiTheme.styleField(txtDbHost, "VD: localhost hoặc host SQL Server");
        UiTheme.styleField(txtDbPort, "VD: 1433, 3306, 5432, hoặc 0 (H2/SQLite)");
        UiTheme.styleField(txtDbName, "Tên Database (VD: qlsv_h2, student_db)");
        UiTheme.styleField(txtDbUser, "Tên đăng nhập SQL");
        UiTheme.stylePasswordField(txtDbPass, "Mật khẩu SQL (để trống nếu H2/SQLite)");

        cbDbType.setFont(UiTheme.FONT_BODY);
        cbDbType.addItemListener(e -> {
            if (e.getStateChange() == ItemEvent.SELECTED) {
                applyDefaultPortAndUser((SqlConfig.DbType) cbDbType.getSelectedItem());
            }
        });
        cbDbType.setSelectedItem(SqlConfig.DbType.H2_EMBEDDED);
        applyDefaultPortAndUser(SqlConfig.DbType.H2_EMBEDDED);

        addRow(card, gbc, 2, "Hệ quản trị CSDL:", cbDbType);

        gbc.gridx = 1; gbc.gridy = 3; gbc.weightx = 1.0;
        lblModeNote.setFont(UiTheme.FONT_SMALL);
        lblModeNote.setForeground(UiTheme.INFO);
        card.add(lblModeNote, gbc);

        addRow(card, gbc, 4, "Host / IP SQL Server:", txtDbHost);
        addRow(card, gbc, 5, "Cổng (Port) SQL:", txtDbPort);
        addRow(card, gbc, 6, "Tên Database:", txtDbName);
        addRow(card, gbc, 7, "Username SQL:", txtDbUser);
        addRow(card, gbc, 8, "Password SQL:", txtDbPass);

        JPanel btnPanel = new JPanel(new WrapLayout(FlowLayout.RIGHT, 8, 4));
        btnPanel.setOpaque(false);

        btnBackStep1.addActionListener(e -> {
            if (onBackToStep1 != null) onBackToStep1.run();
        });
        JButton btnRefreshServerDb = UiTheme.outlineButton("Kiểm tra DB sẵn có");
        btnRefreshServerDb.addActionListener(e -> probeServerDbAsync());
        btnUseExistingDb.setVisible(false);
        btnUseExistingDb.addActionListener(e -> verifyAndUseExistingDb());

        btnConnectDb.setName("btnStep2ConnectDb");
        btnConnectDb.addActionListener(e -> attemptConnectDb());

        btnPanel.add(btnBackStep1);
        btnPanel.add(btnRefreshServerDb);
        btnPanel.add(btnUseExistingDb);
        btnPanel.add(btnConnectDb);

        gbc.gridx = 0; gbc.gridy = 9; gbc.gridwidth = 2;
        card.add(btnPanel, gbc);

        progressBar.setIndeterminate(true);
        progressBar.setVisible(false);
        progressBar.setPreferredSize(new Dimension(200, 6));
        gbc.gridy = 10;
        card.add(progressBar, gbc);

        alertPanel.setBackground(UiTheme.BG_SUBTLE);
        alertPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER_SUBTLE, 1, true),
                new EmptyBorder(8, 12, 8, 12)
        ));
        lblStatus.setFont(UiTheme.FONT_SMALL);
        lblStatus.setForeground(UiTheme.TEXT_MUTED);
        lblStatus.setName("lblStep2Status");
        alertPanel.add(lblStatus, BorderLayout.CENTER);

        gbc.gridy = 11;
        card.add(alertPanel, gbc);

        txtDbPass.addActionListener(e -> attemptConnectDb());
        add(card);
    }

    private void addRow(JPanel card, GridBagConstraints gbc, int row, String label, JComponent field) {
        gbc.gridwidth = 1;
        gbc.gridy = row;
        gbc.gridx = 0;
        gbc.weightx = 0.0;
        JLabel lbl = new JLabel(label);
        lbl.setFont(UiTheme.FONT_BODY_BOLD);
        lbl.setForeground(UiTheme.TEXT_PRIMARY);
        lbl.setMinimumSize(lbl.getPreferredSize());
        card.add(lbl, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        card.add(field, gbc);
    }

    public void applyDefaultPortAndUser(SqlConfig.DbType type) {
        if (type == SqlConfig.DbType.SQL_SERVER) {
            txtDbHost.setText("localhost");
            txtDbPort.setText("1433");
            txtDbUser.setText("sa");
            txtDbName.setText("student_db");
            lblModeNote.setText("Mặc định SQL Server TCP Port 1433 (tự động thêm encrypt=true;trustServerCertificate=true).");
        } else if (type == SqlConfig.DbType.MYSQL) {
            txtDbHost.setText("localhost");
            txtDbPort.setText("3306");
            txtDbUser.setText("root");
            txtDbName.setText("student_db");
            lblModeNote.setText("Mặc định MySQL 8.x Port 3306 (Docker Compose mẫu: root / rootpassword).");
        } else if (type == SqlConfig.DbType.POSTGRESQL) {
            txtDbHost.setText("localhost");
            txtDbPort.setText("5432");
            txtDbUser.setText("postgres");
            txtDbName.setText("postgres");
            lblModeNote.setText("PostgreSQL Port 5432 hoặc Supabase Session/Transaction Pooler Port 6543.");
        } else if (type == SqlConfig.DbType.H2_EMBEDDED) {
            txtDbHost.setText("localhost");
            txtDbPort.setText("0");
            txtDbUser.setText("sa");
            txtDbName.setText("qlsv_h2");
            lblModeNote.setText("Chế độ H2 nhúng cục bộ trên Server (Port = 0, mật khẩu có thể để trống).");
        } else {
            txtDbHost.setText("localhost");
            txtDbPort.setText("0");
            txtDbUser.setText("sa");
            txtDbName.setText("qlsv_db");
            lblModeNote.setText("Chế độ SQLite file cục bộ trên Server (Port = 0).");
        }
    }

    public JComboBox<SqlConfig.DbType> getDbTypeCombo() { return cbDbType; }
    public JTextField getDbPortField() { return txtDbPort; }
    public JTextField getDbUserField() { return txtDbUser; }
    public JTextField getDbNameField() { return txtDbName; }

    public void refreshServerDbHint() {
        UDPClient c = clientSupplier.get();
        if (c != null && c.isServerDbConnected()) {
            btnUseExistingDb.setVisible(true);
            setAlertState(UiTheme.SUCCESS_BG, UiTheme.SUCCESS,
                    "Server đang mở sẵn DB: " + c.getServerDbSummary()
                    + ". Bạn có thể kết nối DB mới hoặc nhấn [Tiếp tục dùng DB Server đang mở].");
        } else {
            btnUseExistingDb.setVisible(false);
            setAlertState(UiTheme.BG_SUBTLE, UiTheme.TEXT_MUTED,
                    "Server chưa mở kết nối CSDL. Hãy chọn loại DB & nhập thông số SQL để gửi lên Server.");
        }
    }

    private void probeServerDbAsync() {
        UDPClient c = clientSupplier.get();
        if (c == null) return;
        progressBar.setVisible(true);
        new SwingWorker<Boolean, Void>() {
            @Override protected Boolean doInBackground() {
                try { return c.pingServer() && c.isServerDbConnected(); }
                catch (Exception ex) { return false; }
            }
            @Override protected void done() {
                progressBar.setVisible(false);
                refreshServerDbHint();
            }
        }.execute();
    }

    private void verifyAndUseExistingDb() {
        UDPClient c = clientSupplier.get();
        if (c == null) return;
        btnUseExistingDb.setEnabled(false);
        progressBar.setVisible(true);
        new SwingWorker<Boolean, Void>() {
            @Override protected Boolean doInBackground() {
                try { return c.pingServer() && c.isServerDbConnected(); }
                catch (Exception ex) { return false; }
            }
            @Override protected void done() {
                btnUseExistingDb.setEnabled(true);
                progressBar.setVisible(false);
                refreshServerDbHint();
                try {
                    if (Boolean.TRUE.equals(get()) && onDbReady != null) {
                        onDbReady.accept(c.getServerDbSummary());
                    } else {
                        showFailure("DB trên Server đã bị đóng. Vui lòng cấu hình SQL lại ở Bước 2.");
                    }
                } catch (Exception ignored) {}
            }
        }.execute();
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
        progressBar.setVisible(true);
        setAlertState(UiTheme.INFO_BG, UiTheme.INFO,
                "Đang gửi cấu hình SQL (" + config.getDbType() + ") lên Server và kiểm tra kết nối...");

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
                progressBar.setVisible(false);
                try {
                    UDPPacket resp = get();
                    if (resp != null && resp.isSuccess()) {
                        setAlertState(UiTheme.SUCCESS_BG, UiTheme.SUCCESS, resp.getMessage());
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
        setAlertState(UiTheme.DANGER_BG, UiTheme.DANGER, msg);
        if (SwingUtilities.getWindowAncestor(this) != null && isShowing()) {
            JOptionPane.showMessageDialog(this, msg, "Lỗi kết nối CSDL (Bước 2)", JOptionPane.ERROR_MESSAGE);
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
