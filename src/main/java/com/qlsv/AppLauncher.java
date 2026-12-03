package com.qlsv;

import com.qlsv.client.ClientGUI;
import com.qlsv.database.DatabaseManager;
import com.qlsv.server.ServerGUI;
import com.qlsv.ui.UiTheme;
import com.qlsv.ui.WrapLayout;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Trung tâm Điều hành & Khởi chạy Hệ thống Phân tán PTIT (Demo Hub).
 */
public class AppLauncher {

    public static final Color PTIT_RED = UiTheme.PTIT_RED;
    public static final Color PTIT_DARK_RED = UiTheme.PTIT_DARK_RED;

    private static JFrame launcherFrame = null;
    private static ServerGUI serverInstance = null;
    private static ClientGUI teacherClientInstance = null;
    private static ClientGUI studentClientInstance = null;
    private static final List<ClientGUI> activeClients = new ArrayList<>();
    private static JLabel lblStatusInfo;

    public static void main(String[] args) {
        UiTheme.setupLookAndFeel();
        SwingUtilities.invokeLater(AppLauncher::showLauncher);
    }

    public static synchronized void showLauncher() {
        if (launcherFrame != null && launcherFrame.isDisplayable()) {
            launcherFrame.setState(Frame.NORMAL);
            launcherFrame.setVisible(true);
            launcherFrame.toFront();
            launcherFrame.requestFocus();
            updateStatusUI();
            return;
        }

        UiTheme.setupLookAndFeel();
        launcherFrame = new JFrame("PTIT — TRUNG TÂM ĐIỀU HÀNH HỆ THỐNG QLSV RUDP");
        launcherFrame.setSize(760, 560);
        launcherFrame.setMinimumSize(new Dimension(640, 480));
        launcherFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        launcherFrame.setLocationRelativeTo(null);

        JPanel mainPanel = new JPanel(new BorderLayout());
        mainPanel.setBackground(UiTheme.BG_CANVAS);

        // Header PTIT
        JPanel headerPanel = new JPanel(new BorderLayout(8, 4));
        headerPanel.setBackground(PTIT_RED);
        headerPanel.setBorder(new EmptyBorder(18, 24, 18, 24));

        JLabel lblTitle = new JLabel("HỌC VIỆN CÔNG NGHỆ BƯU CHÍNH VIỄN THÔNG");
        lblTitle.setFont(new Font("Segoe UI", Font.BOLD, 18));
        lblTitle.setForeground(Color.WHITE);

        JLabel lblSub = new JLabel("Hệ Thống Quản Lý Sinh Viên Phân Tán RUDP 2.0 & Mã Hóa DES/AES — Demo Hub");
        lblSub.setFont(UiTheme.FONT_SMALL);
        lblSub.setForeground(new Color(255, 228, 232));

        JPanel headerBox = new JPanel(new GridLayout(2, 1, 2, 4));
        headerBox.setOpaque(false);
        headerBox.add(lblTitle);
        headerBox.add(lblSub);
        headerPanel.add(headerBox, BorderLayout.CENTER);
        mainPanel.add(headerPanel, BorderLayout.NORTH);

        // Content Body
        JPanel content = new JPanel(new BorderLayout(14, 14));
        content.setOpaque(false);
        content.setBorder(new EmptyBorder(18, 22, 14, 22));

        // Hero card: Demo 3 cửa sổ song song
        JPanel heroCard = UiTheme.createCardPanel(16, 18);
        heroCard.setLayout(new BorderLayout(12, 8));

        JPanel heroText = new JPanel(new GridLayout(2, 1, 2, 4));
        heroText.setOpaque(false);
        JLabel lblHeroTitle = new JLabel("Chế Độ Trình Diễn Song Song (Server + Giảng Viên + Sinh Viên)");
        lblHeroTitle.setFont(UiTheme.FONT_SUBTITLE);
        lblHeroTitle.setForeground(UiTheme.TEXT_PRIMARY);
        JLabel lblHeroDesc = new JLabel("<html>Tự động mở và sắp xếp 3 cửa sổ (42% Server bên trái, 58% Client bên phải) theo luồng Đề tài 12.</html>");
        lblHeroDesc.setFont(UiTheme.FONT_SMALL);
        lblHeroDesc.setForeground(UiTheme.TEXT_MUTED);
        heroText.add(lblHeroTitle);
        heroText.add(lblHeroDesc);

        JButton btnParallel = UiTheme.primaryButton("Khởi Chạy Demo 3 Cửa Sổ");
        btnParallel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btnParallel.addActionListener(e -> launchDemoParallelLayout());
        heroCard.add(heroText, BorderLayout.CENTER);
        heroCard.add(btnParallel, BorderLayout.EAST);

        // 3 Cards phân hệ độc lập
        JPanel roleGrid = new JPanel(new GridLayout(1, 3, 12, 12));
        roleGrid.setOpaque(false);
        roleGrid.add(buildModuleCard(
                "Cổng Sinh Viên",
                "Bước 1 → Bước 2 → Tra cứu điểm Toán/Văn/Anh, CPA tín chỉ, Đăng ký học phần & Phúc khảo.",
                "Mở Cổng Sinh Viên",
                UiTheme.INFO,
                e -> launchStudentClient()
        ));
        roleGrid.add(buildModuleCard(
                "Phân Hệ Giảng Viên",
                "Quản lý hồ sơ sinh viên, nhập điểm 3 môn mã hóa DES, Import/Export Excel & Duyệt phúc khảo.",
                "Mở Phân Hệ GV",
                UiTheme.SUCCESS,
                e -> launchTeacherClient()
        ));
        roleGrid.add(buildModuleCard(
                "Trung Tâm Máy Chủ",
                "Khởi chạy cổng UDP, nhận cấu hình SQL từ Client, nhập khóa DES giải mã, IDS & Biểu đồ.",
                "Mở Máy Chủ RUDP",
                UiTheme.SLATE_BTN,
                e -> launchOrFocusServer()
        ));

        content.add(heroCard, BorderLayout.NORTH);
        content.add(roleGrid, BorderLayout.CENTER);

        // Utility Row
        JPanel utilRow = new JPanel(new WrapLayout(FlowLayout.CENTER, 10, 4));
        utilRow.setOpaque(false);
        JButton btnTile = UiTheme.outlineButton("Sắp Xếp Lại Cửa Sổ (Tile)");
        btnTile.addActionListener(e -> tileAllWindows());
        JButton btnCloseAll = UiTheme.outlineButton("Đóng Toàn Bộ Cửa Sổ Con");
        btnCloseAll.addActionListener(e -> closeAllDemoWindows());
        utilRow.add(btnTile);
        utilRow.add(btnCloseAll);
        content.add(utilRow, BorderLayout.SOUTH);

        mainPanel.add(content, BorderLayout.CENTER);

        // Status Footer
        JPanel footer = new JPanel(new BorderLayout());
        footer.setBackground(UiTheme.BG_FOOTER_DARK);
        footer.setBorder(new EmptyBorder(8, 16, 8, 16));
        lblStatusInfo = new JLabel("● Máy chủ: Port 9876  |  CSDL: Chờ kết nối từ Bước 2 Client (hoặc Nạp DB Nhanh trên Server)");
        lblStatusInfo.setFont(UiTheme.FONT_SMALL);
        lblStatusInfo.setForeground(new Color(148, 226, 178));
        footer.add(lblStatusInfo, BorderLayout.CENTER);
        mainPanel.add(footer, BorderLayout.SOUTH);

        launcherFrame.add(mainPanel);
        launcherFrame.setVisible(true);
    }

    private static JPanel buildModuleCard(String title, String desc, String btnLabel, Color accent,
                                          java.awt.event.ActionListener action) {
        JPanel card = UiTheme.createCardPanel(14, 14);
        card.setLayout(new BorderLayout(8, 10));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(3, 1, 1, 1, accent),
                new EmptyBorder(12, 14, 14, 14)
        ));

        JLabel lblTitle = new JLabel(title);
        lblTitle.setFont(UiTheme.FONT_SUBTITLE);
        lblTitle.setForeground(UiTheme.TEXT_PRIMARY);

        JTextArea lblDesc = new JTextArea(desc);
        lblDesc.setFont(UiTheme.FONT_SMALL);
        lblDesc.setForeground(UiTheme.TEXT_MUTED);
        lblDesc.setLineWrap(true);
        lblDesc.setWrapStyleWord(true);
        lblDesc.setEditable(false);
        lblDesc.setOpaque(false);
        lblDesc.setFocusable(false);

        JButton btn = UiTheme.filledButton(btnLabel, accent, Color.WHITE);
        btn.addActionListener(action);

        card.add(lblTitle, BorderLayout.NORTH);
        card.add(lblDesc, BorderLayout.CENTER);
        card.add(btn, BorderLayout.SOUTH);
        return card;
    }

    public static void launchDemoParallelLayout() {
        SwingUtilities.invokeLater(() -> {
            launchOrFocusServer();

            Timer t1 = new Timer(300, evt -> {
                if (teacherClientInstance == null || !teacherClientInstance.isDisplayable()) {
                    teacherClientInstance = new ClientGUI();
                    activeClients.add(teacherClientInstance);
                }
                teacherClientInstance.switchDemoRole(ClientGUI.UserRole.TEACHER, null);
                teacherClientInstance.setVisible(true);

                Timer t2 = new Timer(200, evt2 -> {
                    if (studentClientInstance == null || !studentClientInstance.isDisplayable()) {
                        studentClientInstance = new ClientGUI();
                        activeClients.add(studentClientInstance);
                    }
                    studentClientInstance.switchDemoRole(ClientGUI.UserRole.STUDENT, "SV001");
                    studentClientInstance.setVisible(true);

                    tileAllWindows();
                    updateStatusUI();
                });
                t2.setRepeats(false);
                t2.start();
            });
            t1.setRepeats(false);
            t1.start();
        });
    }

    public static synchronized void launchOrFocusServer() {
        SwingUtilities.invokeLater(() -> {
            if (serverInstance != null && serverInstance.isDisplayable()) {
                serverInstance.setState(Frame.NORMAL);
                serverInstance.setVisible(true);
                serverInstance.toFront();
                serverInstance.requestFocus();
            } else {
                serverInstance = new ServerGUI();
                serverInstance.setLocation(50, 50);
                serverInstance.setVisible(true);
            }
            updateStatusUI();
        });
    }

    public static synchronized ClientGUI launchStudentClient() {
        if (studentClientInstance == null || !studentClientInstance.isDisplayable()) {
            studentClientInstance = new ClientGUI();
            activeClients.add(studentClientInstance);
        }
        studentClientInstance.switchDemoRole(ClientGUI.UserRole.STUDENT, "SV001");
        studentClientInstance.setState(Frame.NORMAL);
        studentClientInstance.setVisible(true);
        studentClientInstance.toFront();
        updateStatusUI();
        return studentClientInstance;
    }

    public static synchronized ClientGUI launchTeacherClient() {
        if (teacherClientInstance == null || !teacherClientInstance.isDisplayable()) {
            teacherClientInstance = new ClientGUI();
            activeClients.add(teacherClientInstance);
        }
        teacherClientInstance.switchDemoRole(ClientGUI.UserRole.TEACHER, null);
        teacherClientInstance.setState(Frame.NORMAL);
        teacherClientInstance.setVisible(true);
        teacherClientInstance.toFront();
        updateStatusUI();
        return teacherClientInstance;
    }

    public static synchronized ClientGUI launchNewClient(int tabIndex) {
        ClientGUI c = new ClientGUI();
        if (c.getMainTabbedPane() != null && tabIndex >= 0 && tabIndex < c.getMainTabbedPane().getTabCount()) {
            c.getMainTabbedPane().setSelectedIndex(tabIndex);
        }
        activeClients.add(c);
        c.setVisible(true);
        updateStatusUI();
        return c;
    }

    public static void tileAllWindows() {
        SwingUtilities.invokeLater(() -> {
            GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
            Rectangle bounds = ge.getMaximumWindowBounds();
            int sx = bounds.x;
            int sy = bounds.y;
            int sw = bounds.width;
            int sh = bounds.height;

            int leftW = Math.max(540, (int) (sw * 0.42));
            int rightW = Math.max(580, sw - leftW);
            if (leftW + rightW > sw) {
                leftW = (int) (sw * 0.44);
                rightW = sw - leftW;
            }
            int halfH = sh / 2;

            if (serverInstance != null && serverInstance.isDisplayable()) {
                serverInstance.setBounds(sx, sy, leftW, sh);
                serverInstance.toFront();
            }

            if (teacherClientInstance != null && teacherClientInstance.isDisplayable()) {
                teacherClientInstance.setBounds(sx + leftW, sy, rightW, halfH);
                teacherClientInstance.toFront();
            }

            if (studentClientInstance != null && studentClientInstance.isDisplayable()) {
                studentClientInstance.setBounds(sx + leftW, sy + halfH, rightW, sh - halfH);
                studentClientInstance.toFront();
            }
        });
    }

    public static synchronized void closeAllDemoWindows() {
        SwingUtilities.invokeLater(() -> {
            if (serverInstance != null && serverInstance.isDisplayable()) {
                serverInstance.dispose();
                serverInstance = null;
            }
            if (teacherClientInstance != null && teacherClientInstance.isDisplayable()) {
                teacherClientInstance.dispose();
                teacherClientInstance = null;
            }
            if (studentClientInstance != null && studentClientInstance.isDisplayable()) {
                studentClientInstance.dispose();
                studentClientInstance = null;
            }
            for (ClientGUI c : activeClients) {
                if (c != null && c.isDisplayable()) {
                    c.dispose();
                }
            }
            activeClients.clear();
            updateStatusUI();
            JOptionPane.showMessageDialog(launcherFrame,
                    "Đã đóng toàn bộ cửa sổ demo. Bạn có thể chọn mở lại bất cứ lúc nào!",
                    "Dọn Dẹp Cửa Sổ", JOptionPane.INFORMATION_MESSAGE);
        });
    }

    private static void updateStatusUI() {
        if (lblStatusInfo != null) {
            int openCount = (serverInstance != null && serverInstance.isDisplayable() ? 1 : 0)
                    + (teacherClientInstance != null && teacherClientInstance.isDisplayable() ? 1 : 0)
                    + (studentClientInstance != null && studentClientInstance.isDisplayable() ? 1 : 0);
            String dbSummary = DatabaseManager.getInstance().isConnected()
                    ? DatabaseManager.getInstance().getConnectionSummary()
                    : "Chưa kết nối (Bước 2)";
            lblStatusInfo.setText(String.format("● Máy chủ RUDP: Port 9876  |  CSDL: %s  |  Đang mở: %d cửa sổ", dbSummary, openCount));
        }
    }
}
