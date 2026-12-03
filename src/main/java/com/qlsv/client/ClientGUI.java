package com.qlsv.client;

import com.qlsv.AppLauncher;
import com.qlsv.client.ui.AuthDialog;
import com.qlsv.client.ui.ConnectServerPanel;
import com.qlsv.client.ui.DbConfigPanel;
import com.qlsv.client.ui.StudentPortalPanel;
import com.qlsv.client.ui.SystemAdminPanel;
import com.qlsv.client.ui.TeacherWorkspacePanel;
import com.qlsv.model.UserAccount;
import com.qlsv.ui.StepIndicatorBar;
import com.qlsv.ui.UiTheme;
import com.qlsv.ui.WrapLayout;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * ClientGUI 3 bước chuẩn Đề tài 12 (CardLayout):
 * - Bước 1: ConnectServerPanel (Nhập IP/Host + Port UDP).
 * - Bước 2: DbConfigPanel (Nhập cấu hình SQL).
 * - Bước 3: Workspace 3 Tab (Cổng Sinh Viên / Quản Lý Đào Tạo 3 môn T-V-A / Cài Đặt Hệ Thống).
 */
public class ClientGUI extends JFrame {

    public enum UserRole {
        STUDENT, TEACHER, ADMIN
    }

    public static final String CARD_CONNECT = "CARD_CONNECT";
    public static final String CARD_DB_CONFIG = "CARD_DB_CONFIG";
    public static final String CARD_WORKSPACE = "CARD_WORKSPACE";
    public static final Color PTIT_RED = UiTheme.PTIT_RED;

    private UDPClient client;
    private UserRole currentRole = UserRole.STUDENT;
    private UserAccount currentUserAccount;
    private int preferredWorkspaceTab = -1;

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cardContainer = new JPanel(cardLayout);

    private StepIndicatorBar stepIndicatorBar;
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
        UiTheme.setupLookAndFeel();
        setTitle("PTIT - HỆ THỐNG QUẢN LÝ SINH VIÊN RUDP (ĐỀ TÀI 12)");
        setSize(1240, 800);
        setMinimumSize(new Dimension(760, 520));
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLocationRelativeTo(null);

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

        JPanel northStack = new JPanel(new BorderLayout());
        northStack.add(createHeaderBar(), BorderLayout.NORTH);
        stepIndicatorBar = new StepIndicatorBar();
        northStack.add(stepIndicatorBar, BorderLayout.SOUTH);
        add(northStack, BorderLayout.NORTH);

        connectServerPanel = new ConnectServerPanel(this::onStep1Connected);
        dbConfigPanel = new DbConfigPanel(
                () -> client,
                () -> showStepCard(CARD_CONNECT),
                this::onStep2DbReady
        );

        studentPortalPanel = new StudentPortalPanel(() -> client, () -> this, this::openAuthAndRegistrationDialog);
        teacherWorkspacePanel = new TeacherWorkspacePanel(
                () -> client,
                () -> this,
                msg -> setPushBanner("● [KẾT QUẢ TỪ SERVER] " + msg, new Color(148, 226, 178)),
                () -> {
                    String sv = studentPortalPanel.getCurrentSearchStudentId();
                    if (!sv.isEmpty()) studentPortalPanel.loadStudentPortal(sv);
                },
                this::openAuthAndRegistrationDialog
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
        mainTabbedPane.setFont(UiTheme.FONT_BODY_BOLD);
        mainTabbedPane.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        mainTabbedPane.addTab("1. Cổng Thông Tin Sinh Viên", studentPortalPanel);
        mainTabbedPane.addTab("2. Quản Lý Đào Tạo (Toán - Văn - Anh)", teacherWorkspacePanel);
        mainTabbedPane.addTab("3. Cài Đặt & Quản Trị Hệ Thống", systemAdminPanel);

        cardContainer.add(connectServerPanel, CARD_CONNECT);
        cardContainer.add(dbConfigPanel, CARD_DB_CONFIG);
        cardContainer.add(mainTabbedPane, CARD_WORKSPACE);
        add(cardContainer, BorderLayout.CENTER);

        // Footer push ticker bar
        JPanel footerBar = new JPanel(new BorderLayout());
        footerBar.setBackground(UiTheme.BG_FOOTER_DARK);
        footerBar.setBorder(new EmptyBorder(6, 14, 6, 14));
        lblPushBanner = new JLabel("● Bước 1: Nhập Địa chỉ & Cổng UDP Server để kết nối.");
        lblPushBanner.setFont(UiTheme.FONT_SMALL);
        lblPushBanner.setForeground(new Color(255, 225, 145));
        footerBar.add(lblPushBanner, BorderLayout.CENTER);
        add(footerBar, BorderLayout.SOUTH);

        showStepCard(CARD_CONNECT);
    }

    private JPanel createHeaderBar() {
        JPanel header = new JPanel(new BorderLayout(12, 6));
        header.setBackground(PTIT_RED);
        header.setBorder(new EmptyBorder(10, 14, 10, 14));

        JPanel left = new JPanel(new GridLayout(2, 1, 0, 2));
        left.setOpaque(false);
        JLabel title = new JLabel("PTIT — QUẢN LÝ SINH VIÊN UDP/RUDP");
        title.setFont(new Font("Segoe UI", Font.BOLD, 16));
        title.setForeground(Color.WHITE);
        JLabel sub = new JLabel("Đề tài 12 (Toán · Văn · Anh / 3 + DES) & Học vụ PTIT");
        sub.setFont(UiTheme.FONT_SMALL);
        sub.setForeground(new Color(255, 226, 230));
        left.add(title);
        left.add(sub);

        JPanel right = new JPanel(new WrapLayout(FlowLayout.RIGHT, 6, 2));
        right.setOpaque(false);

        lblServerBadge = UiTheme.createPillBadge("Server: Chưa kết nối", new Color(90, 18, 30), Color.WHITE);
        lblDbBadge = UiTheme.createPillBadge("CSDL: Chưa kết nối", new Color(90, 18, 30), Color.WHITE);
        lblAuthBadge = UiTheme.createPillBadge("Chưa đăng nhập", new Color(90, 18, 30), Color.WHITE);

        btnAuthAction = UiTheme.filledButton("Đăng Nhập", Color.WHITE, PTIT_RED);
        btnAuthAction.addActionListener(e -> openAuthAndRegistrationDialog(0));

        btnLogout = UiTheme.outlineButton("Đăng Xuất");
        btnLogout.setVisible(false);
        btnLogout.addActionListener(e -> performLogout());

        right.add(lblServerBadge);
        right.add(lblDbBadge);
        right.add(lblAuthBadge);
        right.add(btnAuthAction);
        right.add(btnLogout);

        header.add(left, BorderLayout.WEST);
        header.add(right, BorderLayout.CENTER);
        return header;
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
        miS3.addActionListener(e -> {
            if (client == null) {
                JOptionPane.showMessageDialog(this, "Vui lòng hoàn tất Bước 1 (Kết nối Server) trước!");
                showStepCard(CARD_CONNECT);
                return;
            }
            if (!client.isServerDbConnected()) {
                JOptionPane.showMessageDialog(this, "Vui lòng hoàn tất Bước 2 (Kết nối CSDL SQL) trước!");
                dbConfigPanel.refreshServerDbHint();
                showStepCard(CARD_DB_CONFIG);
                return;
            }
            showStepCard(CARD_WORKSPACE);
        });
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
        lblServerBadge.setBackground(UiTheme.SUCCESS);

        if (client.isServerDbConnected()) {
            setDbBadgeText(client.getServerDbSummary(), UiTheme.SUCCESS);
        } else {
            setDbBadgeText("Chưa kết nối", UiTheme.WARNING);
        }

        setPushBanner("● Bước 2: Server đã sẵn sàng. Nhập thông số SQL để gửi lên Server kết nối CSDL.", Color.WHITE);
        dbConfigPanel.refreshServerDbHint();
        showStepCard(CARD_DB_CONFIG);
    }

    private void onStep2DbReady(String dbSummary) {
        setDbBadgeText(dbSummary != null ? dbSummary : "Đã kết nối", UiTheme.SUCCESS);
        systemAdminPanel.updateConnectionInfo();
        showStepCard(CARD_WORKSPACE);
        if (preferredWorkspaceTab >= 0 && preferredWorkspaceTab < mainTabbedPane.getTabCount()) {
            mainTabbedPane.setSelectedIndex(preferredWorkspaceTab);
        }
        setPushBanner("● Bước 3: CSDL đã kết nối! Hãy Đăng nhập hoặc Đăng ký tài khoản để tra cứu / nhập điểm.",
                new Color(148, 226, 178));
        updateRoleUI();
        if (currentUserAccount == null && isShowing()) {
            SwingUtilities.invokeLater(() -> openAuthAndRegistrationDialog(0));
        }
    }

    private void setDbBadgeText(String summary, Color bg) {
        String full = summary != null ? summary : "Chưa kết nối";
        String shortText = full.length() > 24 ? full.substring(0, 21) + "..." : full;
        lblDbBadge.setText("CSDL: " + shortText);
        lblDbBadge.setToolTipText(full);
        lblDbBadge.setBackground(bg);
    }

    private void handlePushEvent(String message) {
        setPushBanner("● [UDP PUSH] " + message, new Color(255, 225, 130));
        if (message != null && message.contains("[SERVER_STOPPED]")) {
            lblServerBadge.setText("Server: Mất kết nối");
            lblServerBadge.setBackground(UiTheme.DANGER);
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
        if (stepIndicatorBar != null) {
            if (CARD_CONNECT.equals(cardName)) stepIndicatorBar.setCurrentStep(1);
            else if (CARD_DB_CONFIG.equals(cardName)) stepIndicatorBar.setCurrentStep(2);
            else stepIndicatorBar.setCurrentStep(3);
        }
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
        studentPortalPanel.clearToUnauthenticatedState("Chưa đăng nhập");
        teacherWorkspacePanel.loadStudentsPage();
    }

    private void updateRoleUI() {
        teacherWorkspacePanel.setAuthenticatedUser(currentUserAccount);
        if (currentUserAccount == null) {
            lblAuthBadge.setText("Chưa đăng nhập");
            lblAuthBadge.setBackground(new Color(90, 18, 30));
            btnAuthAction.setVisible(true);
            btnLogout.setVisible(false);
            studentPortalPanel.clearToUnauthenticatedState("Chưa đăng nhập");
        } else {
            lblAuthBadge.setText(currentUserAccount.getUsername() + " (" + currentUserAccount.getRole() + ")");
            lblAuthBadge.setBackground(UiTheme.SUCCESS);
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
        this.preferredWorkspaceTab = (role == UserRole.STUDENT) ? 0 : 1;
        setTitle(role == UserRole.STUDENT
                ? "PTIT - QUẢN LÝ SINH VIÊN RUDP [CỔNG SINH VIÊN]"
                : "PTIT - QUẢN LÝ SINH VIÊN RUDP [PHÂN HỆ GIẢNG VIÊN]");
        connectServerPanel.setHostAndPort("127.0.0.1", 9876);
        if (client != null) {
            client.logout();
        }
        this.currentUserAccount = null;
        updateRoleUI();
        if (mainTabbedPane != null) {
            mainTabbedPane.setSelectedIndex(preferredWorkspaceTab);
        }
    }

    public JTabbedPane getMainTabbedPane() { return mainTabbedPane; }
    public ConnectServerPanel getConnectServerPanel() { return connectServerPanel; }
    public DbConfigPanel getDbConfigPanel() { return dbConfigPanel; }
    public UDPClient getUdpClient() { return client; }
    public StepIndicatorBar getStepIndicatorBar() { return stepIndicatorBar; }

    private void closeClientCleanly() {
        if (client != null) {
            client.close();
            client = null;
        }
    }

    public static void main(String[] args) {
        UiTheme.setupLookAndFeel();
        SwingUtilities.invokeLater(() -> new ClientGUI().setVisible(true));
    }
}
