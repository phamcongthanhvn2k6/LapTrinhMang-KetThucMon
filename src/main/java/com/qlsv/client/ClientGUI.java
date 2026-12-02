package com.qlsv.client;

import com.formdev.flatlaf.FlatLightLaf;
import com.qlsv.AppLauncher;
import com.qlsv.client.ui.AuthDialog;
import com.qlsv.client.ui.ConnectServerPanel;
import com.qlsv.client.ui.DbConfigPanel;
import com.qlsv.client.ui.StudentPortalPanel;
import com.qlsv.client.ui.SystemAdminPanel;
import com.qlsv.client.ui.TeacherWorkspacePanel;
import com.qlsv.model.UserAccount;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * =================================================================================================
 * [NHÓM 2 - ĐỒ ÁN KẾT THÚC HỌC PHẦN LẬP TRÌNH MẠNG - PTIT]
 * ClientGUI 3 bước chuẩn Đề tài 12 (CardLayout):
 * - Bước 1: ConnectServerPanel (Nhập IP/Host + Port UDP, sai yêu cầu nhập lại).
 * - Bước 2: DbConfigPanel (Nhập SQL Type, Host, Port SQL, Database, Username, Password).
 * - Bước 3: Workspace 3 Tab (Cổng Sinh Viên / Quản Lý Đào Tạo 3 môn T-V-A / Cài Đặt Hệ Thống).
 * =================================================================================================
 */
public class ClientGUI extends JFrame {

    public enum UserRole {
        STUDENT, TEACHER, ADMIN
    }

    public static final String CARD_CONNECT = "CARD_CONNECT";
    public static final String CARD_DB_CONFIG = "CARD_DB_CONFIG";
    public static final String CARD_WORKSPACE = "CARD_WORKSPACE";
    public static final Color PTIT_RED = new Color(200, 16, 46);

    private UDPClient client;
    private UserRole currentRole = UserRole.STUDENT;
    private UserAccount currentUserAccount;

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cardContainer = new JPanel(cardLayout);

    private ConnectServerPanel connectServerPanel;
    private DbConfigPanel dbConfigPanel;
    private StudentPortalPanel studentPortalPanel;
    private TeacherWorkspacePanel teacherWorkspacePanel;
    private SystemAdminPanel systemAdminPanel;
    private JTabbedPane mainTabbedPane;

    private JLabel lblServerBadge;
    private JLabel lblDbBadge;
    private JLabel lblAuthBadge;
    private JLabel lblPushBanner;
    private JButton btnAuthAction;
    private JButton btnLogout;

    public ClientGUI() {
        setTitle("PTIT - HỆ THỐNG QUẢN LÝ SINH VIÊN RUDP (ĐỀ TÀI 12)");
        setSize(1220, 780);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLocationRelativeTo(null);

        try {
            FlatLightLaf.setup();
        } catch (Exception ignored) {}

        initUI();

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                closeClientCleanly();
            }
        });
    }

    private void initUI() {
        setLayout(new BorderLayout());
        setJMenuBar(createMenuBar());
        add(createHeaderBar(), BorderLayout.NORTH);

        connectServerPanel = new ConnectServerPanel(this::onStep1Connected);
        dbConfigPanel = new DbConfigPanel(
                () -> client,
                () -> showStepCard(CARD_CONNECT),
                this::onStep2DbReady
        );

        studentPortalPanel = new StudentPortalPanel(() -> client, () -> this);
        teacherWorkspacePanel = new TeacherWorkspacePanel(
                () -> client,
                () -> this,
                msg -> setPushBanner("[KẾT QUẢ TỪ SERVER] " + msg, new Color(180, 255, 200)),
                () -> {
                    String sv = studentPortalPanel.getCurrentSearchStudentId();
                    if (!sv.isEmpty()) studentPortalPanel.loadStudentPortal(sv);
                }
        );
        systemAdminPanel = new SystemAdminPanel(
                () -> client,
                () -> showStepCard(CARD_CONNECT),
                () -> {
                    dbConfigPanel.refreshServerDbHint();
                    showStepCard(CARD_DB_CONFIG);
                }
        );

        mainTabbedPane = new JTabbedPane();
        mainTabbedPane.setFont(new Font("Segoe UI", Font.BOLD, 13));
        mainTabbedPane.addTab("1. Cổng Thông Tin Sinh Viên", studentPortalPanel);
        mainTabbedPane.addTab("2. Quản Lý Đào Tạo (Toán - Văn - Anh)", teacherWorkspacePanel);
        mainTabbedPane.addTab("3. Cài Đặt & Quản Trị Hệ Thống", systemAdminPanel);

        cardContainer.add(connectServerPanel, CARD_CONNECT);
        cardContainer.add(dbConfigPanel, CARD_DB_CONFIG);
        cardContainer.add(mainTabbedPane, CARD_WORKSPACE);
        add(cardContainer, BorderLayout.CENTER);

        showStepCard(CARD_CONNECT);
    }

    private JPanel createHeaderBar() {
        JPanel header = new JPanel(new BorderLayout(10, 4));
        header.setBackground(PTIT_RED);
        header.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));

        JPanel left = new JPanel(new BorderLayout());
        left.setOpaque(false);
        JLabel title = new JLabel("PTIT - QUẢN LÝ SINH VIÊN UDP/RUDP & MÃ HÓA DES");
        title.setFont(new Font("Segoe UI", Font.BOLD, 16));
        title.setForeground(Color.WHITE);
        lblPushBanner = new JLabel("● Bước 1: Nhập Địa chỉ & Cổng UDP Server để kết nối.");
        lblPushBanner.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lblPushBanner.setForeground(new Color(255, 235, 180));
        left.add(title, BorderLayout.NORTH);
        left.add(lblPushBanner, BorderLayout.SOUTH);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        right.setOpaque(false);

        lblServerBadge = makeBadge("Server: Chưa kết nối", new Color(80, 20, 30));
        lblDbBadge = makeBadge("CSDL: Chưa kết nối", new Color(80, 20, 30));
        lblAuthBadge = makeBadge("Chưa đăng nhập", new Color(80, 20, 30));

        btnAuthAction = new JButton("Đăng Nhập / Đăng Ký");
        btnAuthAction.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnAuthAction.setBackground(Color.WHITE);
        btnAuthAction.setForeground(PTIT_RED);
        btnAuthAction.setFocusPainted(false);
        btnAuthAction.addActionListener(e -> openAuthAndRegistrationDialog(0));

        btnLogout = new JButton("Đăng Xuất");
        btnLogout.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnLogout.setVisible(false);
        btnLogout.setFocusPainted(false);
        btnLogout.addActionListener(e -> performLogout());

        right.add(lblServerBadge);
        right.add(lblDbBadge);
        right.add(lblAuthBadge);
        right.add(btnAuthAction);
        right.add(btnLogout);

        header.add(left, BorderLayout.CENTER);
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JLabel makeBadge(String text, Color bg) {
        JLabel l = new JLabel(" " + text + " ");
        l.setOpaque(true);
        l.setBackground(bg);
        l.setForeground(Color.WHITE);
        l.setFont(new Font("Segoe UI", Font.BOLD, 11));
        l.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        return l;
    }

    private JMenuBar createMenuBar() {
        JMenuBar mb = new JMenuBar();

        JMenu mStep = new JMenu("Luồng Kết Nối (Đề tài 12)");
        JMenuItem miS1 = new JMenuItem("Bước 1: Kết nối Máy chủ UDP");
        miS1.addActionListener(e -> showStepCard(CARD_CONNECT));
        JMenuItem miS2 = new JMenuItem("Bước 2: Cấu hình Kết nối CSDL SQL");
        miS2.addActionListener(e -> {
            if (client == null) {
                JOptionPane.showMessageDialog(this, "Vui lòng hoàn tất Bước 1 (Kết nối Server) trước!");
                showStepCard(CARD_CONNECT);
                return;
            }
            dbConfigPanel.refreshServerDbHint();
            showStepCard(CARD_DB_CONFIG);
        });
        JMenuItem miS3 = new JMenuItem("Bước 3: Màn hình Làm việc Chính");
        miS3.addActionListener(e -> showStepCard(CARD_WORKSPACE));
        mStep.add(miS1);
        mStep.add(miS2);
        mStep.add(miS3);

        JMenu mAuth = new JMenu("Tài Khoản & Phân Quyền");
        JMenuItem miLogin = new JMenuItem("Đăng nhập...");
        miLogin.addActionListener(e -> openAuthAndRegistrationDialog(0));
        JMenuItem miReg = new JMenuItem("Đăng ký tài khoản (PBKDF2-HMAC-SHA256)...");
        miReg.addActionListener(e -> openAuthAndRegistrationDialog(1));
        JMenuItem miPass = new JMenuItem("Đổi mật khẩu...");
        miPass.addActionListener(e -> openAuthAndRegistrationDialog(2));
        JMenuItem miLogout = new JMenuItem("Đăng xuất");
        miLogout.addActionListener(e -> performLogout());
        mAuth.add(miLogin);
        mAuth.add(miReg);
        mAuth.add(miPass);
        mAuth.addSeparator();
        mAuth.add(miLogout);

        JMenu mDemo = new JMenu("Bảng Điều Khiển Demo");
        JMenuItem miOpenServer = new JMenuItem("Hiện Trung tâm Máy chủ Server");
        miOpenServer.addActionListener(e -> AppLauncher.launchOrFocusServer());
        JMenuItem miParallel = new JMenuItem("Demo Song Song (Server + GV + SV)");
        miParallel.addActionListener(e -> AppLauncher.launchDemoParallelLayout());
        mDemo.add(miOpenServer);
        mDemo.add(miParallel);

        mb.add(mStep);
        mb.add(mAuth);
        mb.add(mDemo);
        return mb;
    }

    private void onStep1Connected(UDPClient newClient) {
        closeClientCleanly();
        this.client = newClient;
        this.client.setPushNotificationListener((message, payload) -> SwingUtilities.invokeLater(() -> handlePushEvent(message)));

        lblServerBadge.setText(String.format("Server: %s:%d (%dms)",
                client.getServerHost(), client.getServerPort(), client.getLastRttMs()));
        lblServerBadge.setBackground(new Color(20, 125, 70));

        if (client.isServerDbConnected()) {
            lblDbBadge.setText("CSDL: " + client.getServerDbSummary());
            lblDbBadge.setBackground(new Color(20, 125, 70));
        } else {
            lblDbBadge.setText("CSDL: Chưa kết nối");
            lblDbBadge.setBackground(new Color(180, 110, 0));
        }

        setPushBanner("● Bước 2: Server đã sẵn sàng. Nhập thông số SQL để gửi lên Server kết nối CSDL.", Color.WHITE);
        dbConfigPanel.refreshServerDbHint();
        showStepCard(CARD_DB_CONFIG);
    }

    private void onStep2DbReady(String dbSummary) {
        lblDbBadge.setText("CSDL: " + (dbSummary != null ? dbSummary : "Đã kết nối"));
        lblDbBadge.setBackground(new Color(20, 125, 70));
        systemAdminPanel.updateConnectionInfo();
        showStepCard(CARD_WORKSPACE);
        setPushBanner("● Bước 3: CSDL đã kết nối thành công! Đăng nhập (Admin/GV/SV) để thao tác.", Color.WHITE);
        updateRoleUI();
    }

    private void handlePushEvent(String message) {
        setPushBanner("● [UDP PUSH] " + message, new Color(255, 225, 130));
        if (message != null && message.contains("[SERVER_STOPPED]")) {
            lblServerBadge.setText("Server: Mất kết nối");
            lblServerBadge.setBackground(new Color(140, 20, 30));
            return;
        }
        teacherWorkspacePanel.loadStudentsPage();
        String sv = studentPortalPanel.getCurrentSearchStudentId();
        if (!sv.isEmpty()) {
            studentPortalPanel.loadStudentPortal(sv);
        }
        if (message != null && message.contains("[ANNOUNCEMENT]") && isShowing()) {
            JOptionPane.showMessageDialog(this, message, "Thông báo từ Phòng Đào tạo", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    private void setPushBanner(String text, Color color) {
        if (lblPushBanner != null) {
            lblPushBanner.setText(text);
            lblPushBanner.setForeground(color);
        }
    }

    public void showStepCard(String cardName) {
        cardLayout.show(cardContainer, cardName);
        if (CARD_WORKSPACE.equals(cardName)) {
            systemAdminPanel.updateConnectionInfo();
        }
    }

    public void openAuthAndRegistrationDialog(int initialTabIndex) {
        new AuthDialog(this, client, initialTabIndex, acc -> {
            this.currentUserAccount = acc;
            if (acc.getRole() == UserAccount.Role.ADMIN) {
                this.currentRole = UserRole.ADMIN;
            } else if (acc.getRole() == UserAccount.Role.GIANGVIEN) {
                this.currentRole = UserRole.TEACHER;
            } else {
                this.currentRole = UserRole.STUDENT;
            }
            updateRoleUI();
            if (currentRole == UserRole.STUDENT) {
                mainTabbedPane.setSelectedIndex(0);
            } else {
                mainTabbedPane.setSelectedIndex(1);
                teacherWorkspacePanel.loadStudentsPage();
            }
        }).setVisible(true);
    }

    public void performLogout() {
        if (client != null) {
            client.logout();
        }
        this.currentUserAccount = null;
        this.currentRole = UserRole.STUDENT;
        updateRoleUI();
        studentPortalPanel.clearToUnauthenticatedState("[CHƯA ĐĂNG NHẬP]");
        teacherWorkspacePanel.loadStudentsPage();
    }

    private void updateRoleUI() {
        if (currentUserAccount == null) {
            lblAuthBadge.setText("Chưa đăng nhập");
            lblAuthBadge.setBackground(new Color(80, 20, 30));
            btnAuthAction.setVisible(true);
            btnLogout.setVisible(false);
            studentPortalPanel.clearToUnauthenticatedState("[VUI LÒNG ĐĂNG NHẬP ĐỂ TRA CỨU]");
        } else {
            lblAuthBadge.setText(currentUserAccount.getUsername() + " (" + currentUserAccount.getRole() + ")");
            lblAuthBadge.setBackground(new Color(20, 125, 70));
            btnAuthAction.setVisible(false);
            btnLogout.setVisible(true);
            studentPortalPanel.applyRoleLock(currentUserAccount);
        }
        if (mainTabbedPane != null) {
            boolean allowTeacherTab = (currentUserAccount == null || currentUserAccount.getRole() != UserAccount.Role.HOCSINH);
            mainTabbedPane.setEnabledAt(1, allowTeacherTab);
        }
    }

    public void switchDemoRole(UserRole role, String defaultId) {
        this.currentRole = role;
        if (client != null) {
            client.logout();
        }
        this.currentUserAccount = null;
        updateRoleUI();
        if (mainTabbedPane != null) {
            mainTabbedPane.setSelectedIndex(role == UserRole.STUDENT ? 0 : 1);
        }
    }

    public JTabbedPane getMainTabbedPane() {
        return mainTabbedPane;
    }

    public ConnectServerPanel getConnectServerPanel() {
        return connectServerPanel;
    }

    public DbConfigPanel getDbConfigPanel() {
        return dbConfigPanel;
    }

    public UDPClient getUdpClient() {
        return client;
    }

    private void closeClientCleanly() {
        if (client != null) {
            client.close();
            client = null;
        }
    }

    public static void main(String[] args) {
        try {
            FlatLightLaf.setup();
        } catch (Exception ignored) {}
        SwingUtilities.invokeLater(() -> new ClientGUI().setVisible(true));
    }
}
