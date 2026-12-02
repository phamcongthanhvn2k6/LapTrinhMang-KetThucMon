package com.qlsv.client;

import com.formdev.flatlaf.FlatLightLaf;
import com.qlsv.AppLauncher;
import com.qlsv.model.CourseGrade;
import com.qlsv.model.GradeAppeal;
import com.qlsv.model.SqlConfig;
import com.qlsv.model.StudentData;
import com.qlsv.model.StudentResult;
import com.qlsv.model.StudentTranscript;
import com.qlsv.model.UserAccount;
import com.qlsv.network.UDPPacket;
import com.qlsv.util.ExcelExporter;
import com.qlsv.util.ExcelImporter;
import com.qlsv.util.InputValidator;

import javax.swing.*;
import javax.swing.border.TitledBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.ItemEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * ============================================================================
 * FILE: ClientGUI.java
 * NGƯỜI PHỤ TRÁCH (ĐỒNG PHỤ TRÁCH 3 PHÂN HỆ CLIENT):
 *   1. Nguyễn Duy Quang Nhật (MSSV: N24DTCN119 - 18%):
 *      - Phụ trách Tab 1: Cổng Sinh Viên Cá Nhân Hóa (Anti-IDOR Privacy Protection),
 *        Thuật toán Mô phỏng GPA Mục tiêu (Target GPA Simulator), Luồng Gửi Đơn Phúc Khảo
 *        Điểm Học Phần 2 Chiều (SUBMIT_APPEAL), và Đăng ký Tín chỉ Trực tuyến (REGISTER_COURSE).
 *   2. Cao Thành Long (MSSV: N24DTCN050 - 12%):
 *      - Phụ trách Tab 2: Phân hệ Quản lý Đào tạo của Giảng viên (CRUD Sinh viên, Chấm điểm
 *        đa môn học, Xuất Phiếu Báo Điểm HTML/In ấn, Hội đồng Xét Học bổng KKHT & Cảnh báo học vụ,
 *        Duyệt đơn phúc khảo & tự động nâng điểm RESOLVE_APPEAL).
 *   3. Dương Trung Dũng (MSSV: N24DTCN017 - 7%):
 *      - Phụ trách Hộp thoại Xác thực 3 Tab (Đăng Nhập / Đăng Ký / Quên Mật Khẩu) và
 *        cơ chế Phong tỏa Giao diện bắt buộc đăng nhập trước khi truy cập dữ liệu.
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Giao diện Máy trạm (Client Desktop UI) dành cho cả hai vai trò: Giảng viên (TEACHER/ADMIN)
 *      và Sinh viên (STUDENT) kết nối tới Máy chủ RUDP qua lớp UDPClient.
 *
 * 2. CHỨC NĂNG CỦA CÁC NHÓM HÀM CHÍNH:
 *    - loadDataFromServer() / performSearch(): Tải danh sách sinh viên từ Server qua RUDP.
 *      Nếu chưa đăng nhập (currentAccount == null), hệ thống lập tức xóa trắng bảng và khóa UI.
 *      Nếu là Sinh viên (STUDENT), hệ thống thực thi bộ lọc kép Anti-IDOR chỉ hiển thị duy nhất
 *      hồ sơ của chính sinh viên đó.
 *    - applyRolePermissions(): Phân quyền giao diện theo RBAC (Sinh viên chỉ xem & phúc khảo/đăng ký môn;
 *      Giảng viên được Thêm/Sửa/Xóa điểm, Import/Export Excel, Duyệt phúc khảo).
 *    - handleServerPushPacket(UDPPacket): Xử lý các gói tin UDP Push không đồng bộ từ Server
 *      (DATA_CHANGED_NOTIFY tự động làm mới bảng, SERVER_STOPPED đóng băng cửa sổ khi tắt Server,
 *      BROADCAST_NOTIFY hiển thị thông báo khẩn cấp toàn trường).
 *    - openCourseGradeManagerDialog(): Cửa sổ quản lý bảng điểm đa học phần, đăng ký tín chỉ,
 *      và mô phỏng GPA mục tiêu (Target GPA Simulator).
 *    - openAppealDialog(): Cửa sổ gửi đơn phúc khảo (dành cho Sinh viên) và chấm duyệt phúc khảo
 *      tự động nâng điểm (dành cho Giảng viên).
 *    - showAuthenticationDialog(int): Hộp thoại xác thực 3 Tab (Login / Register / Forgot Password).
 *
 * 3. ĐIỂM CẦN LƯU Ý KHI BẢO VỆ / VẤN ĐÁP:
 *    - Bắt buộc Đăng nhập (Zero-Trust UI Lock): Khi vừa mở hoặc vừa Đăng xuất, hoặc khi Máy chủ
 *      dừng dịch vụ (SERVER_STOPPED), toàn bộ bảng điểm bị ẩn và mọi nút chức năng bị vô hiệu hóa.
 *    - Bảo vệ Quyền riêng tư Sinh viên (Anti-IDOR): Kết hợp kiểm soát ở cả Server (UDPServer chỉ trả về
 *      1 bản ghi của session.getLinkedStudentId()) và Client để sinh viên tuyệt đối không xem được điểm người khác.
 * ============================================================================
 */
public class ClientGUI extends JFrame {

    public static final Color PTIT_RED = new Color(200, 16, 46);       // #C8102E
    public static final Color PTIT_DARK_RED = new Color(140, 10, 30);  // #8C0A1E
    public static final Color PTIT_LIGHT_BG = new Color(248, 249, 250);

    public enum UserRole {
        STUDENT("Quyền: Học sinh (Chỉ xem)"),
        TEACHER("Quyền: Giảng viên (Toàn quyền)"),
        ADMIN("Quyền: Quản trị viên (Admin)");

        private final String label;
        UserRole(String label) { this.label = label; }
        public String getLabel() { return label; }
    }

    private UserRole currentRole = UserRole.STUDENT; // Default to Student mode for security
    private UserAccount currentUserAccount = null;

    private UDPClient client;
    private List<StudentResult> currentStudentList = new ArrayList<>();

    private JTabbedPane mainTabbedPane;

    // Header Badges & Role Controls
    private JLabel lblServerBadge;
    private JLabel lblDbBadge;
    private JButton btnRoleAuth;

    // Workspace panels
    private JPanel formPanel;
    private JPanel settingsWorkspace;

    // Connection Controls (Settings Tab)
    private JTextField txtServerHost;
    private JTextField txtServerPort; // Internal default (hidden from UI)
    private JButton btnConnectServer;
    private JLabel lblConnStatus;

    private JComboBox<SqlConfig.DbType> cbDbType;
    private JTextField txtDbHost;
    private JTextField txtDbPort;     // Internal default (hidden from UI)
    private JTextField txtDbName;
    private JTextField txtDbUser;
    private JPasswordField txtDbPass;
    private JButton btnConnectDb;
    private JLabel lblDbStatusMsg;

    // CRUD Controls (Main Workspace Tab)
    private JTextField txtStudentName;
    private JTextField txtStudentId;
    private JTextField txtScoreMath;
    private JTextField txtScoreLit;
    private JTextField txtScoreEng;
    private JTextField txtSearchQuery;
    private JComboBox<String> cbFilterRank;

    private JButton btnSendStudent;
    private JButton btnClearForm;
    private JButton btnSearch;
    private JButton btnRefreshAll;
    private JButton btnDeleteSelected;
    private JButton btnImportExcel;
    private JButton btnDownloadTemplate;
    private JButton btnExportExcel;
    private JButton btnManageAppeals;
    private JButton btnUploadMaterial;
    private JButton btnScholarship;
    private JButton btnToggleForm;
    private JButton btnPortalSearch;

    private JTable tblResults;
    private DefaultTableModel tableModel;
    private JLabel lblTableSummary;

    // Pagination Controls
    private int currentPage = 1;
    private int pageSize = 20;
    private int totalPages = 1;
    private int totalStudents = 0;
    private JButton btnFirstPage;
    private JButton btnPrevPage;
    private JButton btnNextPage;
    private JButton btnLastPage;
    private JLabel lblPageInfo;
    private JComboBox<String> cbPageSize;

    // Student Portal Controls
    private JTextField txtPortalSearchMaSV;
    private JLabel lblPortalHoTen;
    private JLabel lblPortalMaSV;
    private JLabel lblPortalLop;
    private JLabel lblPortalKhoa;
    private JLabel lblPortalNienKhoa;
    private JLabel lblPortalStatus;
    private JLabel lblPortalCredits;
    private JLabel lblPortalGpa10;
    private JLabel lblPortalGpa4;
    private JLabel lblPortalRank;
    private DefaultTableModel portalTableModel;
    private JTable tblPortalGrades;
    private StudentTranscript currentPortalTranscript;
    private JLabel lblLivePushBanner;

    public ClientGUI() {
        setTitle("PTIT - CỔNG THÔNG TIN QUẢN LÝ ĐÀO TẠO & SINH VIÊN");
        setSize(1220, 780);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLocationRelativeTo(null);

        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                if (client != null) {
                    client.close();
                }
            }
        });

        try {
            FlatLightLaf.setup();
        } catch (Exception ignored) {}

        initUI();
        autoConnectDefault();
    }

    private void initUI() {
        setLayout(new BorderLayout(0, 0));

        // Top Header Banner (PTIT Red) - Compact non-overlapping layout
        JPanel headerPanel = new JPanel(new BorderLayout(10, 0));
        headerPanel.setBackground(PTIT_RED);
        headerPanel.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));

        JLabel titleLabel = new JLabel("PTIT - CỔNG ĐÀO TẠO & SINH VIÊN");
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 16));
        titleLabel.setForeground(Color.WHITE);

        JLabel subtitleLabel = new JLabel("Hệ Thống Quản Lý Đào Tạo Tín Chỉ & Tra Cứu Học Tập");
        subtitleLabel.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        subtitleLabel.setForeground(new Color(255, 230, 230));

        JPanel titleBox = new JPanel(new GridLayout(2, 1, 1, 1));
        titleBox.setOpaque(false);
        titleBox.add(titleLabel);
        titleBox.add(subtitleLabel);

        // Menubar Trình Diễn Demo
        setJMenuBar(createDemoMenuBar());

        // Status Badges & Role Switcher Panel (Compact so it never overlaps title)
        JPanel statusBox = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
        statusBox.setOpaque(false);

        JButton btnQuickSwitch = new JButton("Tài Khoản & Vai Trò ▼");
        btnQuickSwitch.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnQuickSwitch.setBackground(Color.WHITE);
        btnQuickSwitch.setForeground(PTIT_RED);
        btnQuickSwitch.setFocusPainted(false);
        btnQuickSwitch.addActionListener(e -> {
            JPopupMenu pop = new JPopupMenu();
            JMenuItem mLogin = new JMenuItem("▶ Đăng Nhập Tài Khoản (Giảng viên / Sinh viên / Admin)...");
            mLogin.addActionListener(evt -> openAuthAndRegistrationDialog(0));
            JMenuItem mReg = new JMenuItem("▶ Đăng Ký Tài Khoản Mới (SHA-256 + 16B Salt)...");
            mReg.addActionListener(evt -> openAuthAndRegistrationDialog(1));
            JMenuItem mPass = new JMenuItem("▶ Đổi Mật Khẩu Tài Khoản...");
            mPass.addActionListener(evt -> openAuthAndRegistrationDialog(2));
            JMenuItem mLogout = new JMenuItem("▶ Đăng Xuất (Về Chế độ Khách / Sinh viên)");
            mLogout.addActionListener(evt -> switchDemoRole(UserRole.STUDENT, "SV001"));
            pop.add(mLogin);
            pop.add(mReg);
            pop.add(mPass);
            pop.addSeparator();
            pop.add(mLogout);
            pop.show(btnQuickSwitch, 0, btnQuickSwitch.getHeight());
        });

        lblServerBadge = new JLabel("● Máy Chủ: Chưa kết nối");
        lblServerBadge.setFont(new Font("Segoe UI", Font.BOLD, 11));
        lblServerBadge.setForeground(Color.WHITE);
        lblServerBadge.setOpaque(true);
        lblServerBadge.setBackground(PTIT_DARK_RED);
        lblServerBadge.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));

        lblDbBadge = new JLabel("● CSDL: Đã kết nối");
        lblDbBadge.setFont(new Font("Segoe UI", Font.BOLD, 11));
        lblDbBadge.setForeground(Color.WHITE);
        lblDbBadge.setOpaque(true);
        lblDbBadge.setBackground(PTIT_DARK_RED);
        lblDbBadge.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));

        btnRoleAuth = new JButton("[Quyền: Học Sinh - Đăng nhập]");
        btnRoleAuth.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnRoleAuth.setBackground(new Color(220, 53, 69));
        btnRoleAuth.setForeground(Color.WHITE);
        btnRoleAuth.setFocusPainted(false);
        btnRoleAuth.addActionListener(e -> toggleRoleAuth());

        statusBox.add(btnQuickSwitch);
        statusBox.add(lblServerBadge);
        statusBox.add(btnRoleAuth);

        headerPanel.add(titleBox, BorderLayout.WEST);
        headerPanel.add(statusBox, BorderLayout.EAST);
        add(headerPanel, BorderLayout.NORTH);

        // Main Tabbed Workspace
        mainTabbedPane = new JTabbedPane();
        mainTabbedPane.setFont(new Font("Segoe UI", Font.BOLD, 13));

        JPanel studentPortalTab = createStudentPortalTab();
        JPanel managementWorkspace = createStudentWorkspaceTab();
        settingsWorkspace = createSettingsTab();

        mainTabbedPane.addTab("1. Cổng Thông Tin Sinh Viên", studentPortalTab);
        mainTabbedPane.addTab("2. Quản Lý Đào Tạo & Lớp Học Phần", managementWorkspace);
        mainTabbedPane.addTab("3. Cài Đặt Hệ Thống", settingsWorkspace);

        add(mainTabbedPane, BorderLayout.CENTER);

        // Live UDP Server-Push & Network Telemetry Footer Bar
        JPanel pushFooter = new JPanel(new BorderLayout(10, 0));
        pushFooter.setBackground(new Color(25, 35, 50));
        pushFooter.setBorder(BorderFactory.createEmptyBorder(4, 14, 4, 14));

        lblLivePushBanner = new JLabel("● [KÊNH UDP SERVER-PUSH TRỰC TUYẾN] Đang lắng nghe thông báo điểm số & học vụ thời gian thực (HMAC-SHA256 Verified)...");
        lblLivePushBanner.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblLivePushBanner.setForeground(new Color(140, 230, 170));
        pushFooter.add(lblLivePushBanner, BorderLayout.CENTER);

        add(pushFooter, BorderLayout.SOUTH);
        updateRoleUI();
    }

    private JPanel createStudentWorkspaceTab() {
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.setBackground(PTIT_LIGHT_BG);
        panel.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));

        // Input Form Card (North) - Compact 2-Row Grid so table below gets plenty of vertical space
        formPanel = new JPanel(new GridBagLayout());
        formPanel.setBackground(Color.WHITE);
        formPanel.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createEtchedBorder(),
                " Form Nhập / Cập Nhật Điểm Sinh Viên (Quyền Giảng Viên) ",
                TitledBorder.LEFT, TitledBorder.TOP,
                new Font("Segoe UI", Font.BOLD, 12), PTIT_RED
        ));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(3, 6, 3, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // Row 0: Họ tên, Mã SV, Chuyên cần (10%)
        gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0.0;
        formPanel.add(new JLabel("Họ tên SV:"), gbc);
        gbc.gridx = 1; gbc.gridy = 0; gbc.weightx = 1.2;
        txtStudentName = new JTextField(14);
        txtStudentName.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        formPanel.add(txtStudentName, gbc);

        gbc.gridx = 2; gbc.gridy = 0; gbc.weightx = 0.0;
        formPanel.add(new JLabel("Mã SV:"), gbc);
        gbc.gridx = 3; gbc.gridy = 0; gbc.weightx = 0.8;
        txtStudentId = new JTextField(9);
        txtStudentId.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        formPanel.add(txtStudentId, gbc);

        gbc.gridx = 4; gbc.gridy = 0; gbc.weightx = 0.0;
        formPanel.add(new JLabel("Chuyên cần (10%):"), gbc);
        gbc.gridx = 5; gbc.gridy = 0; gbc.weightx = 0.6;
        txtScoreMath = new JTextField(6);
        txtScoreMath.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        formPanel.add(txtScoreMath, gbc);

        // Row 1: Giữa kỳ (20%), Thi kết thúc (70%), Buttons
        gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0.0;
        formPanel.add(new JLabel("Giữa kỳ (20%):"), gbc);
        gbc.gridx = 1; gbc.gridy = 1; gbc.weightx = 0.8;
        txtScoreLit = new JTextField(8);
        txtScoreLit.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        formPanel.add(txtScoreLit, gbc);

        gbc.gridx = 2; gbc.gridy = 1; gbc.weightx = 0.0;
        formPanel.add(new JLabel("Thi kết thúc (70%):"), gbc);
        gbc.gridx = 3; gbc.gridy = 1; gbc.weightx = 0.8;
        txtScoreEng = new JTextField(8);
        txtScoreEng.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        formPanel.add(txtScoreEng, gbc);

        JPanel btnFormBox = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        btnFormBox.setOpaque(false);

        btnClearForm = new JButton("Xóa Form");
        btnClearForm.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        btnClearForm.addActionListener(e -> clearForm());

        btnSendStudent = new JButton("LƯU ĐIỂM SINH VIÊN");
        btnSendStudent.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnSendStudent.setBackground(PTIT_RED);
        btnSendStudent.setForeground(Color.WHITE);
        btnSendStudent.setFocusPainted(false);
        btnSendStudent.addActionListener(e -> handleSendStudent());

        btnFormBox.add(btnClearForm);
        btnFormBox.add(btnSendStudent);

        gbc.gridx = 4; gbc.gridy = 1; gbc.gridwidth = 2; gbc.weightx = 1.0;
        formPanel.add(btnFormBox, gbc);

        panel.add(formPanel, BorderLayout.NORTH);

        // Center Table Card
        JPanel centerPanel = new JPanel(new BorderLayout(4, 4));
        centerPanel.setBackground(Color.WHITE);
        centerPanel.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createEtchedBorder(),
                " Danh Sách Sinh Viên Quản Lý ",
                TitledBorder.LEFT, TitledBorder.TOP,
                new Font("Segoe UI", Font.BOLD, 12), PTIT_RED
        ));

        // 2-Row Toolbar so buttons never get clipped on narrow split-screen windows
        JPanel toolBarContainer = new JPanel(new GridLayout(2, 1, 2, 2));
        toolBarContainer.setBackground(Color.WHITE);

        JPanel toolRow1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        toolRow1.setBackground(Color.WHITE);

        JPanel toolRow2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        toolRow2.setBackground(Color.WHITE);

        txtSearchQuery = new JTextField(12);
        txtSearchQuery.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        txtSearchQuery.setToolTipText("Nhập Mã SV hoặc Tên rồi nhấn Enter để tìm kiếm");
        txtSearchQuery.addActionListener(e -> handleSearch());
        btnSearch = new JButton("Tìm Kiếm");
        btnSearch.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        btnSearch.addActionListener(e -> handleSearch());

        cbFilterRank = new JComboBox<>(new String[]{
                "Tất cả xếp loại",
                "Đạt Học Bổng KKHT (GPA >= 3.2)",
                "Xuất sắc (A/A+)",
                "Giỏi (B+)",
                "Khá (B)",
                "Trung bình (C/D)",
                "Cảnh báo học vụ / Cấm thi"
        });
        cbFilterRank.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        cbFilterRank.addActionListener(e -> applyFilters());

        btnRefreshAll = new JButton("Tải Lại");
        btnRefreshAll.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        btnRefreshAll.addActionListener(e -> loadAllStudents());

        btnToggleForm = new JButton("Ẩn/Hiện Form Nhập");
        btnToggleForm.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        btnToggleForm.addActionListener(e -> {
            if (currentRole == UserRole.STUDENT) {
                JOptionPane.showMessageDialog(this, "Form nhập điểm chỉ dành cho Giảng viên hoặc Quản trị viên!", "Phân Quyền RBAC", JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (formPanel != null) {
                formPanel.setVisible(!formPanel.isVisible());
                revalidate();
                repaint();
            }
        });

        JButton btnViewTranscript = new JButton("Bảng Điểm Môn Học");
        btnViewTranscript.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnViewTranscript.setBackground(new Color(0, 123, 255));
        btnViewTranscript.setForeground(Color.WHITE);
        btnViewTranscript.addActionListener(e -> openTranscriptDialog());

        btnScholarship = new JButton("Học Bổng & Cảnh Báo");
        btnScholarship.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnScholarship.setBackground(new Color(230, 126, 34));
        btnScholarship.setForeground(Color.WHITE);
        btnScholarship.setToolTipText("Xét danh sách Học bổng KKHT và Sinh viên thuộc diện Cảnh báo học vụ / Cấm thi");
        btnScholarship.addActionListener(e -> openScholarshipAndWarningDialog());

        JButton btnGpaSimulator = new JButton("Giả Lập GPA");
        btnGpaSimulator.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnGpaSimulator.setBackground(new Color(111, 66, 193));
        btnGpaSimulator.setForeground(Color.WHITE);
        btnGpaSimulator.addActionListener(e -> openGpaSimulatorDialog());

        btnDeleteSelected = new JButton("Xóa SV");
        btnDeleteSelected.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnDeleteSelected.setBackground(PTIT_DARK_RED);
        btnDeleteSelected.setForeground(Color.WHITE);
        btnDeleteSelected.addActionListener(e -> handleDeleteSelected());

        btnImportExcel = new JButton("Nhập Excel");
        btnImportExcel.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnImportExcel.setBackground(new Color(23, 162, 184));
        btnImportExcel.setForeground(Color.WHITE);
        btnImportExcel.addActionListener(e -> handleImportExcel());

        btnDownloadTemplate = new JButton("Tải File Mẫu");
        btnDownloadTemplate.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        btnDownloadTemplate.addActionListener(e -> handleDownloadTemplate());

        btnExportExcel = new JButton("Xuất Báo Cáo");
        btnExportExcel.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnExportExcel.setBackground(new Color(40, 167, 69));
        btnExportExcel.setForeground(Color.WHITE);
        btnExportExcel.addActionListener(e -> handleExportExcel());

        btnManageAppeals = new JButton("Xét Duyệt Phúc Khảo");
        btnManageAppeals.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnManageAppeals.setBackground(new Color(214, 51, 132));
        btnManageAppeals.setForeground(Color.WHITE);
        btnManageAppeals.setToolTipText("Hội đồng Giảng viên xem xét & phê duyệt đơn phúc khảo điểm 2 chiều");
        btnManageAppeals.addActionListener(e -> openTeacherAppealsDialog());

        btnUploadMaterial = new JButton("Cập Nhật Đề Cương");
        btnUploadMaterial.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnUploadMaterial.setBackground(new Color(32, 201, 151));
        btnUploadMaterial.setForeground(Color.WHITE);
        btnUploadMaterial.setToolTipText("Giảng viên soạn thảo & phát hành đề cương ôn tập học phần lên Server RUDP");
        btnUploadMaterial.addActionListener(e -> openUploadCourseMaterialDialog());

        toolRow1.add(new JLabel("Từ khóa:"));
        toolRow1.add(txtSearchQuery);
        toolRow1.add(btnSearch);
        toolRow1.add(Box.createHorizontalStrut(4));
        toolRow1.add(new JLabel("Lọc:"));
        toolRow1.add(cbFilterRank);
        toolRow1.add(btnRefreshAll);
        toolRow1.add(btnToggleForm);

        toolRow2.add(btnViewTranscript);
        toolRow2.add(btnManageAppeals);
        toolRow2.add(btnUploadMaterial);
        toolRow2.add(btnScholarship);
        toolRow2.add(btnGpaSimulator);
        toolRow2.add(btnDeleteSelected);
        toolRow2.add(btnImportExcel);
        toolRow2.add(btnDownloadTemplate);
        toolRow2.add(btnExportExcel);

        toolBarContainer.add(toolRow1);
        toolBarContainer.add(toolRow2);

        centerPanel.add(toolBarContainer, BorderLayout.NORTH);

        // Table
        String[] columnNames = {
                "STT", "Mã SV", "Họ và Tên", "Lớp Học Phần",
                "Chuyên Cần (10%)", "Giữa Kỳ (20%)", "Thi Kết Thúc (70%)",
                "Điểm HP (10)", "GPA Hệ 4", "Điểm Chữ", "Xếp Loại", "Trạng Thái"
        };
        tableModel = new DefaultTableModel(columnNames, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tblResults = new JTable(tableModel);
        tblResults.setRowHeight(28);
        tblResults.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        tblResults.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        tblResults.getTableHeader().setBackground(new Color(240, 242, 245));
        tblResults.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        // Alignment & Widths
        DefaultTableCellRenderer centerRenderer = new DefaultTableCellRenderer();
        centerRenderer.setHorizontalAlignment(JLabel.CENTER);
        for (int col = 0; col < columnNames.length; col++) {
            if (col != 2) {
                tblResults.getColumnModel().getColumn(col).setCellRenderer(centerRenderer);
            }
        }

        // Custom Highlight Renderer for Trạng Thái (Col 11) and Xếp Loại (Col 10)
        tblResults.getColumnModel().getColumn(10).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
                Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                setHorizontalAlignment(JLabel.CENTER);
                String val = value != null ? value.toString() : "";
                if (!isSelected) {
                    if (val.contains("Xuất sắc") || val.contains("Giỏi")) {
                        setForeground(new Color(0, 130, 50));
                        setFont(getFont().deriveFont(Font.BOLD));
                    } else if (val.contains("Yếu") || val.contains("Kém")) {
                        setForeground(new Color(200, 16, 46));
                        setFont(getFont().deriveFont(Font.BOLD));
                    } else {
                        setForeground(Color.BLACK);
                    }
                }
                return c;
            }
        });

        tblResults.getColumnModel().getColumn(11).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
                Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                setHorizontalAlignment(JLabel.CENTER);
                String val = value != null ? value.toString() : "";
                if (!isSelected) {
                    if (val.contains("Cảnh báo") || val.contains("Cấm thi") || val.contains("Học lại")) {
                        setForeground(new Color(200, 16, 46));
                        setFont(getFont().deriveFont(Font.BOLD));
                    } else if (val.contains("Học Bổng")) {
                        setForeground(new Color(111, 66, 193));
                        setFont(getFont().deriveFont(Font.BOLD));
                    } else {
                        setForeground(new Color(0, 120, 40));
                    }
                }
                return c;
            }
        });

        tblResults.getColumnModel().getColumn(0).setPreferredWidth(45);
        tblResults.getColumnModel().getColumn(1).setPreferredWidth(90);
        tblResults.getColumnModel().getColumn(2).setPreferredWidth(170);
        tblResults.getColumnModel().getColumn(3).setPreferredWidth(110);
        tblResults.getColumnModel().getColumn(4).setPreferredWidth(110);
        tblResults.getColumnModel().getColumn(5).setPreferredWidth(100);
        tblResults.getColumnModel().getColumn(6).setPreferredWidth(110);
        tblResults.getColumnModel().getColumn(7).setPreferredWidth(90);
        tblResults.getColumnModel().getColumn(8).setPreferredWidth(75);
        tblResults.getColumnModel().getColumn(9).setPreferredWidth(75);
        tblResults.getColumnModel().getColumn(10).setPreferredWidth(100);
        tblResults.getColumnModel().getColumn(11).setPreferredWidth(125);

        // Click row: In Teacher Mode -> Auto-fill form. Double-click -> Open detailed transcript dialog
        tblResults.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                int row = tblResults.getSelectedRow();
                if (row >= 0) {
                    if (currentRole == UserRole.TEACHER || currentRole == UserRole.ADMIN) {
                        txtStudentId.setText(String.valueOf(tableModel.getValueAt(row, 1)));
                        txtStudentName.setText(String.valueOf(tableModel.getValueAt(row, 2)));
                        txtScoreMath.setText(String.valueOf(tableModel.getValueAt(row, 4)));
                        txtScoreLit.setText(String.valueOf(tableModel.getValueAt(row, 5)));
                        txtScoreEng.setText(String.valueOf(tableModel.getValueAt(row, 6)));
                    }
                    if (e.getClickCount() == 2) {
                        openTranscriptDialog();
                    }
                }
            }
        });

        JScrollPane scrollPane = new JScrollPane(tblResults);
        centerPanel.add(scrollPane, BorderLayout.CENTER);

        // Pagination & Footer Bar
        JPanel bottomBar = new JPanel(new BorderLayout(10, 0));
        bottomBar.setBackground(Color.WHITE);
        bottomBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(225, 225, 225)),
                BorderFactory.createEmptyBorder(6, 12, 6, 12)
        ));

        JPanel paginationPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        paginationPanel.setOpaque(false);

        btnFirstPage = new JButton("<< Đầu");
        btnFirstPage.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        btnFirstPage.addActionListener(e -> {
            if (currentPage > 1) {
                currentPage = 1;
                loadAllStudents();
            }
        });

        btnPrevPage = new JButton("< Trước");
        btnPrevPage.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        btnPrevPage.addActionListener(e -> {
            if (currentPage > 1) {
                currentPage--;
                loadAllStudents();
            }
        });

        lblPageInfo = new JLabel("Trang 1 / 1");
        lblPageInfo.setFont(new Font("Segoe UI", Font.BOLD, 12));

        btnNextPage = new JButton("Sau >");
        btnNextPage.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        btnNextPage.addActionListener(e -> {
            if (currentPage < totalPages) {
                currentPage++;
                loadAllStudents();
            }
        });

        btnLastPage = new JButton("Cuối >>");
        btnLastPage.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        btnLastPage.addActionListener(e -> {
            if (currentPage < totalPages) {
                currentPage = totalPages;
                loadAllStudents();
            }
        });

        cbPageSize = new JComboBox<>(new String[]{"20 SV / Trang", "50 SV / Trang", "100 SV / Trang"});
        cbPageSize.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        cbPageSize.addActionListener(e -> {
            int idx = cbPageSize.getSelectedIndex();
            if (idx == 1) pageSize = 50;
            else if (idx == 2) pageSize = 100;
            else pageSize = 20;
            currentPage = 1;
            loadAllStudents();
        });

        paginationPanel.add(btnFirstPage);
        paginationPanel.add(btnPrevPage);
        paginationPanel.add(Box.createHorizontalStrut(5));
        paginationPanel.add(lblPageInfo);
        paginationPanel.add(Box.createHorizontalStrut(5));
        paginationPanel.add(btnNextPage);
        paginationPanel.add(btnLastPage);
        paginationPanel.add(Box.createHorizontalStrut(15));
        paginationPanel.add(new JLabel("Hiển thị:"));
        paginationPanel.add(cbPageSize);

        lblTableSummary = new JLabel("Tổng số: 0 sinh viên", SwingConstants.RIGHT);
        lblTableSummary.setFont(new Font("Segoe UI", Font.BOLD, 12));

        bottomBar.add(paginationPanel, BorderLayout.WEST);
        bottomBar.add(lblTableSummary, BorderLayout.EAST);
        centerPanel.add(bottomBar, BorderLayout.SOUTH);

        panel.add(centerPanel, BorderLayout.CENTER);

        return panel;
    }

    private JPanel createSettingsTab() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(PTIT_LIGHT_BG);
        panel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        GridBagConstraints outerGbc = new GridBagConstraints();
        outerGbc.insets = new Insets(10, 10, 10, 10);
        outerGbc.fill = GridBagConstraints.BOTH;
        outerGbc.weightx = 1.0; outerGbc.weighty = 0.5;

        // Hidden internal port fields
        txtServerPort = new JTextField("9876");
        txtDbPort = new JTextField("0");

        // Box 1: Server Config
        JPanel serverBox = new JPanel(new GridBagLayout());
        serverBox.setBackground(Color.WHITE);
        serverBox.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createEtchedBorder(),
                " 1. Kết Nối Đến Máy Chủ Trung Tâm ",
                TitledBorder.LEFT, TitledBorder.TOP,
                new Font("Segoe UI", Font.BOLD, 14), PTIT_RED
        ));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(10, 12, 10, 12);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        gbc.gridx = 0; gbc.gridy = 0;
        serverBox.add(new JLabel("Địa chỉ Máy Chủ:"), gbc);
        gbc.gridx = 1; gbc.gridy = 0; gbc.weightx = 1.0;
        txtServerHost = new JTextField("127.0.0.1", 20);
        txtServerHost.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        serverBox.add(txtServerHost, gbc);

        btnConnectServer = new JButton("KẾT NỐI MÁY CHỦ");
        btnConnectServer.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnConnectServer.setBackground(PTIT_RED);
        btnConnectServer.setForeground(Color.WHITE);
        btnConnectServer.setFocusPainted(false);
        btnConnectServer.addActionListener(e -> handleConnectServer());

        gbc.gridx = 2; gbc.gridy = 0; gbc.weightx = 0.0;
        serverBox.add(btnConnectServer, gbc);

        lblConnStatus = new JLabel("Trạng thái: Chưa kiểm tra kết nối máy chủ.");
        lblConnStatus.setFont(new Font("Segoe UI", Font.ITALIC, 12));
        lblConnStatus.setForeground(Color.GRAY);

        gbc.gridx = 0; gbc.gridy = 1; gbc.gridwidth = 3;
        serverBox.add(lblConnStatus, gbc);

        outerGbc.gridx = 0; outerGbc.gridy = 0;
        panel.add(serverBox, outerGbc);

        // Box 2: Database Config
        JPanel dbBox = new JPanel(new GridBagLayout());
        dbBox.setBackground(Color.WHITE);
        dbBox.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createEtchedBorder(),
                " 2. Cấu Hình Kho Dữ Liệu ",
                TitledBorder.LEFT, TitledBorder.TOP,
                new Font("Segoe UI", Font.BOLD, 14), PTIT_RED
        ));

        gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 12, 8, 12);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        gbc.gridx = 0; gbc.gridy = 0;
        dbBox.add(new JLabel("Loại Cơ Sở Dữ Liệu:"), gbc);
        gbc.gridx = 1; gbc.gridy = 0; gbc.weightx = 1.0;
        cbDbType = new JComboBox<>(SqlConfig.DbType.values());
        cbDbType.setSelectedItem(SqlConfig.DbType.H2_EMBEDDED);
        cbDbType.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        cbDbType.addItemListener(e -> {
            if (e.getStateChange() == ItemEvent.SELECTED) {
                SqlConfig.DbType type = (SqlConfig.DbType) cbDbType.getSelectedItem();
                if (type == SqlConfig.DbType.SQL_SERVER) {
                    txtDbPort.setText("1433"); txtDbUser.setText("sa"); txtDbName.setText("QLSV_DB");
                } else if (type == SqlConfig.DbType.MYSQL) {
                    txtDbPort.setText("3306"); txtDbUser.setText("root"); txtDbName.setText("QLSV_DB");
                } else if (type == SqlConfig.DbType.POSTGRESQL) {
                    txtDbPort.setText("5432"); txtDbUser.setText("postgres"); txtDbName.setText("postgres");
                } else {
                    txtDbPort.setText("0"); txtDbUser.setText("sa"); txtDbName.setText("qlsv_db");
                }
            }
        });
        dbBox.add(cbDbType, gbc);

        gbc.gridx = 2; gbc.gridy = 0; gbc.weightx = 0.0;
        dbBox.add(new JLabel("Địa chỉ Kho Dữ Liệu:"), gbc);
        gbc.gridx = 3; gbc.gridy = 0; gbc.weightx = 1.0;
        txtDbHost = new JTextField("localhost", 15);
        txtDbHost.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        dbBox.add(txtDbHost, gbc);

        gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0.0;
        dbBox.add(new JLabel("Tên Cơ Sở Dữ Liệu:"), gbc);
        gbc.gridx = 1; gbc.gridy = 1; gbc.weightx = 1.0;
        txtDbName = new JTextField("qlsv_db", 15);
        txtDbName.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        dbBox.add(txtDbName, gbc);

        gbc.gridx = 2; gbc.gridy = 1; gbc.weightx = 0.0;
        dbBox.add(new JLabel("Tài khoản:"), gbc);
        gbc.gridx = 3; gbc.gridy = 1; gbc.weightx = 1.0;
        txtDbUser = new JTextField("sa", 15);
        txtDbUser.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        dbBox.add(txtDbUser, gbc);

        gbc.gridx = 0; gbc.gridy = 2; gbc.weightx = 0.0;
        dbBox.add(new JLabel("Mật khẩu:"), gbc);
        gbc.gridx = 1; gbc.gridy = 2; gbc.weightx = 1.0;
        txtDbPass = new JPasswordField("", 15);
        txtDbPass.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        dbBox.add(txtDbPass, gbc);

        btnConnectDb = new JButton("KẾT NỐI KHO DỮ LIỆU");
        btnConnectDb.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnConnectDb.setBackground(PTIT_RED);
        btnConnectDb.setForeground(Color.WHITE);
        btnConnectDb.setFocusPainted(false);
        btnConnectDb.addActionListener(e -> handleConnectDb());

        gbc.gridx = 2; gbc.gridy = 2; gbc.gridwidth = 2;
        dbBox.add(btnConnectDb, gbc);

        lblDbStatusMsg = new JLabel("Trạng thái: Chưa khởi tạo.");
        lblDbStatusMsg.setFont(new Font("Segoe UI", Font.ITALIC, 12));
        lblDbStatusMsg.setForeground(Color.GRAY);

        gbc.gridx = 0; gbc.gridy = 3; gbc.gridwidth = 4;
        dbBox.add(lblDbStatusMsg, gbc);

        outerGbc.gridx = 0; outerGbc.gridy = 1;
        panel.add(dbBox, outerGbc);

        return panel;
    }

    private void autoConnectDefault() {
        SwingUtilities.invokeLater(() -> {
            try {
                handleConnectServer();
            } catch (Exception ignored) {}
        });
    }

    private void handleConnectServer() {
        String host = txtServerHost.getText().trim();
        int port = 9876;
        try {
            port = Integer.parseInt(txtServerPort.getText().trim());
        } catch (Exception ignored) {}

        if (host.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Vui lòng nhập địa chỉ máy chủ!", "Cảnh báo", JOptionPane.WARNING_MESSAGE);
            return;
        }

        try {
            if (client != null) {
                client.close();
            }
            client = new UDPClient(host, port);
            client.setPushNotificationListener((message, payload) -> SwingUtilities.invokeLater(() -> {
                if (lblLivePushBanner != null) {
                    lblLivePushBanner.setText("● [UDP SERVER-PUSH REAL-TIME] " + message);
                    lblLivePushBanner.setForeground(new Color(255, 215, 0));
                }
                if (message != null && message.contains("[SERVER_STOPPED]")) {
                    handleServerStoppedFreeze();
                    return;
                }
                loadAllStudents();
                if (txtPortalSearchMaSV != null && !txtPortalSearchMaSV.getText().trim().isEmpty()) {
                    loadStudentPortal(txtPortalSearchMaSV.getText().trim());
                }
                if (message != null && message.contains("[ANNOUNCEMENT]")) {
                    JOptionPane.showMessageDialog(ClientGUI.this,
                            message.replace("[ANNOUNCEMENT] ", ""),
                            "Thông Báo Đào Tạo Trực Tuyến (UDP Push)",
                            JOptionPane.INFORMATION_MESSAGE);
                }
            }));

            final String targetHost = host;
            new SwingWorker<Boolean, Void>() {
                @Override
                protected Boolean doInBackground() throws Exception {
                    return client.pingServer();
                }

                @Override
                protected void done() {
                    try {
                        boolean connected = get();
                        if (connected) {
                            lblConnStatus.setText("ĐÃ KẾT NỐI ĐẾN MÁY CHỦ TRUNG TÂM (" + targetHost + ")");
                            lblConnStatus.setForeground(new Color(40, 167, 69));

                            lblServerBadge.setText(String.format("● Máy Chủ: Sẵn sàng (RTT: %dms | HMAC)", client.getLastRttMs()));
                            lblServerBadge.setBackground(new Color(40, 167, 69));

                            lblDbBadge.setText("● Cơ Sở Dữ Liệu: Đã kết nối");
                            lblDbBadge.setBackground(new Color(40, 167, 69));

                            loadAllStudents();
                            loadStudentPortal("SV001");
                        } else {
                            lblConnStatus.setText("Máy chủ không phản hồi!");
                            lblConnStatus.setForeground(PTIT_RED);
                            lblServerBadge.setText("● Máy Chủ: Chưa kết nối");
                            lblServerBadge.setBackground(PTIT_DARK_RED);
                        }
                    } catch (Exception ex) {
                        lblConnStatus.setText("Kết nối máy chủ thất bại: " + ex.getMessage());
                        lblConnStatus.setForeground(PTIT_RED);
                        lblServerBadge.setText("● Máy Chủ: Chưa kết nối");
                        lblServerBadge.setBackground(PTIT_DARK_RED);
                    }
                }
            }.execute();
        } catch (Exception ex) {
            lblConnStatus.setText("Kết nối máy chủ thất bại: " + ex.getMessage());
            lblConnStatus.setForeground(PTIT_RED);

            lblServerBadge.setText("● Máy Chủ: Chưa kết nối");
            lblServerBadge.setBackground(PTIT_DARK_RED);
        }
    }

    private void handleServerStoppedFreeze() {
        currentStudentList = new ArrayList<>();
        if (tableModel != null) tableModel.setRowCount(0);
        currentPortalTranscript = null;
        if (portalTableModel != null) portalTableModel.setRowCount(0);
        if (lblPortalHoTen != null) lblPortalHoTen.setText("[MÁY CHỦ ĐANG TẠM DỪNG DỊCH VỤ]");
        if (lblPortalMaSV != null) lblPortalMaSV.setText("---");
        if (lblPortalLop != null) lblPortalLop.setText("---");
        if (lblPortalKhoa != null) lblPortalKhoa.setText("---");
        if (lblPortalCredits != null) lblPortalCredits.setText("---");
        if (lblPortalGpa10 != null) lblPortalGpa10.setText("---");
        if (lblPortalGpa4 != null) lblPortalGpa4.setText("---");
        if (lblPortalRank != null) lblPortalRank.setText("[MẤT KẾT NỐI]");
        if (lblServerBadge != null) {
            lblServerBadge.setText("● Máy Chủ: ĐANG TẠM DỪNG");
            lblServerBadge.setBackground(PTIT_DARK_RED);
        }
        if (lblConnStatus != null) {
            lblConnStatus.setText("DỊCH VỤ MÁY CHỦ RUDP ĐÃ TẠM DỪNG! Đã ngắt hiển thị dữ liệu trên Client.");
            lblConnStatus.setForeground(PTIT_RED);
        }
        if (lblTableSummary != null) {
            lblTableSummary.setText("● DỊCH VỤ MÁY CHỦ ĐÃ TẠM DỪNG — Đã ẩn toàn bộ danh sách sinh viên!");
            lblTableSummary.setForeground(PTIT_RED);
        }
    }

    private void clearPortalToUnauthenticatedState(String statusNotice) {
        currentPortalTranscript = null;
        if (portalTableModel != null) portalTableModel.setRowCount(0);
        if (lblPortalHoTen != null) lblPortalHoTen.setText(statusNotice);
        if (lblPortalMaSV != null) lblPortalMaSV.setText("---");
        if (lblPortalLop != null) lblPortalLop.setText("---");
        if (lblPortalKhoa != null) lblPortalKhoa.setText("---");
        if (lblPortalCredits != null) lblPortalCredits.setText("---");
        if (lblPortalGpa10 != null) lblPortalGpa10.setText("---");
        if (lblPortalGpa4 != null) lblPortalGpa4.setText("---");
        if (lblPortalRank != null) lblPortalRank.setText("[CHƯA ĐĂNG NHẬP]");
    }

    private void handleConnectDb() {
        if (client == null) {
            lblDbStatusMsg.setText("Chưa kết nối máy chủ trung tâm!");
            lblDbStatusMsg.setForeground(PTIT_RED);
            return;
        }

        try {
            SqlConfig.DbType dbType = (SqlConfig.DbType) cbDbType.getSelectedItem();
            String host = txtDbHost.getText().trim();
            int port = 0;
            try {
                port = Integer.parseInt(txtDbPort.getText().trim());
            } catch (Exception ignored) {}

            String dbName = txtDbName.getText().trim();
            String user = txtDbUser.getText().trim();
            String pass = new String(txtDbPass.getPassword());

            SqlConfig config = new SqlConfig(dbType, host, port, dbName, user, pass);
            UDPPacket response = client.connectDatabase(config);

            if (response != null && response.isSuccess()) {
                lblDbStatusMsg.setText("ĐÃ KẾT NỐI KHO DỮ LIỆU THÀNH CÔNG");
                lblDbStatusMsg.setForeground(new Color(40, 167, 69));

                lblDbBadge.setText("● Cơ Sở Dữ Liệu: Đã kết nối");
                lblDbBadge.setBackground(new Color(40, 167, 69));

                loadAllStudents();
            } else {
                String errMsg = (response != null) ? response.getMessage() : "Không nhận được phản hồi";
                lblDbStatusMsg.setText("Lỗi kết nối dữ liệu: " + errMsg);
                lblDbStatusMsg.setForeground(PTIT_RED);

                lblDbBadge.setText("● Cơ Sở Dữ Liệu: Lỗi kết nối");
                lblDbBadge.setBackground(PTIT_DARK_RED);
            }
        } catch (Exception ex) {
            lblDbStatusMsg.setText("Lỗi cấu hình dữ liệu: " + ex.getMessage());
            lblDbStatusMsg.setForeground(PTIT_RED);
        }
    }

    private void toggleRoleAuth() {
        if (currentRole == UserRole.STUDENT && currentUserAccount == null) {
            openAuthAndRegistrationDialog(0);
        } else {
            Object[] options = {"Đăng Xuất Về Chế Độ Học Sinh", "Mở Cửa Sổ Đăng Ký / Đổi Mật Khẩu", "Hủy"};
            int choice = JOptionPane.showOptionDialog(this,
                    "Tài khoản hiện tại: " + (currentUserAccount != null ? currentUserAccount.getUsername() + " (" + currentUserAccount.getFullName() + ")" : currentRole.name()) +
                    "\nBạn muốn Đăng xuất hay Mở hộp thoại Đăng ký / Đổi mật khẩu?",
                    "Quản Lý Tài Khoản & Phân Quyền",
                    JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
            if (choice == 0) {
                if (client != null) {
                    client.logout();
                }
                currentRole = UserRole.STUDENT;
                currentUserAccount = null;
                updateRoleUI();
                loadAllStudents();
                clearPortalToUnauthenticatedState("[CHƯA ĐĂNG NHẬP — VUI LÒNG ĐĂNG NHẬP]");
                JOptionPane.showMessageDialog(this,
                        "Đã đăng xuất. Toàn bộ dữ liệu đã được ẩn để bảo mật — Vui lòng đăng nhập lại khi cần tra cứu.",
                        "Thông Báo Đăng Xuất", JOptionPane.INFORMATION_MESSAGE);
            } else if (choice == 1) {
                openAuthAndRegistrationDialog(2);
            }
        }
    }

    private void applyAuthenticatedUser(UserAccount acc, JDialog parentDialog, String titleMsg) {
        this.currentUserAccount = acc;
        if (acc.getRole() == UserAccount.Role.ADMIN) {
            currentRole = UserRole.ADMIN;
        } else if (acc.getRole() == UserAccount.Role.GIANGVIEN) {
            currentRole = UserRole.TEACHER;
        } else {
            currentRole = UserRole.STUDENT;
        }
        updateRoleUI();
        loadAllStudents();
        if (currentRole == UserRole.TEACHER || currentRole == UserRole.ADMIN) {
            mainTabbedPane.setSelectedIndex(1);
        } else {
            mainTabbedPane.setSelectedIndex(0);
            if (acc.getStudentId() != null && !acc.getStudentId().isEmpty()) {
                loadStudentPortal(acc.getStudentId());
            }
        }
        if (parentDialog != null) {
            parentDialog.dispose();
        }
        JOptionPane.showMessageDialog(this,
                String.format("%s\n• Tài khoản: %s (%s)\n• Vai trò phân quyền: %s\n• Bảo mật mật khẩu: SHA-256 + 16-Byte Random Salt",
                        titleMsg, acc.getUsername(), acc.getFullName(), acc.getRole().getDisplayName()),
                "Xác Thực Thành Công", JOptionPane.INFORMATION_MESSAGE);
    }

    public void openAuthAndRegistrationDialog(int initialTabIndex) {
        if (client == null) {
            JOptionPane.showMessageDialog(this, "Chưa kết nối máy chủ RUDP!", "Lỗi", JOptionPane.ERROR_MESSAGE);
            return;
        }

        JDialog dlg = new JDialog(this, "TRUNG TÂM ĐĂNG NHẬP, ĐĂNG KÝ TÀI KHOẢN & ĐỔI MẬT KHẨU (SHA-256 + SALT)", true);
        dlg.setSize(620, 460);
        dlg.setLocationRelativeTo(this);
        dlg.setLayout(new BorderLayout(8, 8));

        JPanel head = new JPanel(new GridLayout(2, 1));
        head.setBackground(PTIT_RED);
        head.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));
        JLabel lblT = new JLabel("HỆ THỐNG XÁC THỰC & QUẢN LÝ ĐỊNH DANH TÀI KHOẢN PTIT");
        lblT.setFont(new Font("Segoe UI", Font.BOLD, 15));
        lblT.setForeground(Color.WHITE);
        JLabel lblS = new JLabel("Mật khẩu băm một chiều SHA-256 + Salt | Chống dò mật khẩu Brute-Force 5 lần | Ký gói HMAC-SHA256");
        lblS.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        lblS.setForeground(new Color(255, 230, 230));
        head.add(lblT);
        head.add(lblS);
        dlg.add(head, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(new Font("Segoe UI", Font.BOLD, 12));

        // ================= TAB 1: ĐĂNG NHẬP =================
        JPanel tabLogin = new JPanel(new BorderLayout(10, 10));
        tabLogin.setBorder(BorderFactory.createEmptyBorder(16, 24, 12, 24));
        JPanel loginForm = new JPanel(new GridLayout(3, 2, 10, 14));
        JTextField tfLoginUser = new JTextField("");
        tfLoginUser.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        JPasswordField pfLoginPass = new JPasswordField("");
        pfLoginPass.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        loginForm.add(new JLabel("Tên đăng nhập / Mã SV:"));
        loginForm.add(tfLoginUser);
        loginForm.add(new JLabel("Mật khẩu:"));
        loginForm.add(pfLoginPass);
        loginForm.add(new JLabel("Cơ chế bảo vệ:"));
        loginForm.add(new JLabel("<html><i>Xác thực SHA-256 + 16B Salt | Khóa 60s nếu sai 5 lần</i></html>"));
        tabLogin.add(loginForm, BorderLayout.CENTER);

        JPanel loginBtnBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 6));
        JButton btnDoLogin = new JButton("Đăng Nhập Hệ Thống");
        btnDoLogin.setBackground(PTIT_RED);
        btnDoLogin.setForeground(Color.WHITE);
        btnDoLogin.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnDoLogin.addActionListener(e -> {
            String u = tfLoginUser.getText().trim();
            String p = new String(pfLoginPass.getPassword()).trim();
            if (u.isEmpty() || p.isEmpty()) {
                JOptionPane.showMessageDialog(dlg, "Vui lòng nhập Tên đăng nhập và Mật khẩu!", "Cảnh báo", JOptionPane.WARNING_MESSAGE);
                return;
            }
            try {
                UserAccount acc = client.login(u, p);
                applyAuthenticatedUser(acc, dlg, "Đăng nhập hệ thống thành công!");
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, "Đăng nhập thất bại:\n" + ex.getMessage(), "Từ Chối Truy Cập", JOptionPane.ERROR_MESSAGE);
            }
        });
        JButton btnSwitchToReg = new JButton("Chưa có tài khoản? Đăng Ký Ngay");
        btnSwitchToReg.addActionListener(e -> tabs.setSelectedIndex(1));
        loginBtnBar.add(btnSwitchToReg);
        loginBtnBar.add(btnDoLogin);
        tabLogin.add(loginBtnBar, BorderLayout.SOUTH);

        // ================= TAB 2: ĐĂNG KÝ TÀI KHOẢN MỚI =================
        JPanel tabRegister = new JPanel(new BorderLayout(8, 8));
        tabRegister.setBorder(BorderFactory.createEmptyBorder(10, 20, 8, 20));
        JPanel regForm = new JPanel(new GridLayout(7, 2, 10, 8));
        JTextField tfRegUser = new JTextField("");
        JPasswordField pfRegPass = new JPasswordField("");
        JPasswordField pfRegConfirm = new JPasswordField("");
        JComboBox<String> cbRegRole = new JComboBox<>(new String[]{
                "HOCSINH - Sinh viên (Tra cứu bảng điểm, Phúc khảo, ĐK Tín chỉ)",
                "GIANGVIEN - Giảng viên (Yêu cầu mã cấp quyền Bộ môn)"
        });
        JTextField tfRegSvId = new JTextField("");
        JTextField tfRegFullName = new JTextField("");
        JPasswordField pfRegInvite = new JPasswordField("");
        pfRegInvite.setEchoChar('•');
        pfRegInvite.setEnabled(false);
        pfRegInvite.setToolTipText("Nhập Mã xác thực do Bộ môn / Phòng Đào tạo cấp để đăng ký quyền Giảng viên");
        cbRegRole.addActionListener(e -> {
            boolean isGv = cbRegRole.getSelectedIndex() == 1;
            pfRegInvite.setEnabled(isGv);
            tfRegSvId.setEnabled(!isGv);
            if (isGv) {
                tfRegSvId.setText("");
            }
        });

        regForm.add(new JLabel("Tên đăng nhập mới (>= 3 ký tự):"));
        regForm.add(tfRegUser);
        regForm.add(new JLabel("Mật khẩu (>= 6 ký tự):"));
        regForm.add(pfRegPass);
        regForm.add(new JLabel("Nhập lại mật khẩu:"));
        regForm.add(pfRegConfirm);
        regForm.add(new JLabel("Vai trò đăng ký:"));
        regForm.add(cbRegRole);
        regForm.add(new JLabel("Mã Sinh Viên liên kết (VD: SV001):"));
        regForm.add(tfRegSvId);
        regForm.add(new JLabel("Họ và Tên hiển thị:"));
        regForm.add(tfRegFullName);
        regForm.add(new JLabel("Mã cấp quyền GV (nếu chọn GV):"));
        regForm.add(pfRegInvite);
        tabRegister.add(regForm, BorderLayout.CENTER);

        JPanel regBtnBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 6));
        JButton btnDoRegister = new JButton("Đăng Ký & Tự Động Đăng Nhập (SHA-256 + Salt)");
        btnDoRegister.setBackground(new Color(40, 167, 69));
        btnDoRegister.setForeground(Color.WHITE);
        btnDoRegister.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnDoRegister.addActionListener(e -> {
            String u = tfRegUser.getText().trim();
            String p1 = new String(pfRegPass.getPassword()).trim();
            String p2 = new String(pfRegConfirm.getPassword()).trim();
            if (!p1.equals(p2)) {
                JOptionPane.showMessageDialog(dlg, "Mật khẩu xác nhận không khớp!", "Lỗi", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String roleCode = cbRegRole.getSelectedIndex() == 1 ? "GIANGVIEN" : "HOCSINH";
            String svId = tfRegSvId.getText().trim().toUpperCase();
            String fName = tfRegFullName.getText().trim();
            String email = u.toLowerCase() + "@student.ptithcm.edu.vn";
            String invite = new String(pfRegInvite.getPassword()).trim();
            try {
                UserAccount newAcc = client.registerAccount(u, p1, roleCode, svId, fName, email, invite);
                applyAuthenticatedUser(newAcc, dlg, "Đăng ký tài khoản mới & lưu CSDL thành công!");
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, "Không thể đăng ký tài khoản:\n" + ex.getMessage(), "Lỗi Đăng Ký", JOptionPane.ERROR_MESSAGE);
            }
        });
        regBtnBar.add(btnDoRegister);
        tabRegister.add(regBtnBar, BorderLayout.SOUTH);

        // ================= TAB 3: ĐỔI MẬT KHẨU =================
        JPanel tabChangePass = new JPanel(new BorderLayout(10, 10));
        tabChangePass.setBorder(BorderFactory.createEmptyBorder(16, 24, 12, 24));
        JPanel cpForm = new JPanel(new GridLayout(4, 2, 10, 12));
        String curUser = currentUserAccount != null ? currentUserAccount.getUsername() : "";
        JTextField tfCpUser = new JTextField(curUser);
        JPasswordField pfCpOld = new JPasswordField("");
        JPasswordField pfCpNew = new JPasswordField("");
        JPasswordField pfCpConfirm = new JPasswordField("");
        cpForm.add(new JLabel("Tên đăng nhập cần đổi MK:"));
        cpForm.add(tfCpUser);
        cpForm.add(new JLabel("Mật khẩu hiện tại:"));
        cpForm.add(pfCpOld);
        cpForm.add(new JLabel("Mật khẩu mới (>= 6 ký tự):"));
        cpForm.add(pfCpNew);
        cpForm.add(new JLabel("Xác nhận mật khẩu mới:"));
        cpForm.add(pfCpConfirm);
        tabChangePass.add(cpForm, BorderLayout.CENTER);

        JPanel cpBtnBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 6));
        JButton btnDoChangePass = new JButton("Cập Nhật Mật Khẩu Mới (Tái Băm SHA-256 + Salt)");
        btnDoChangePass.setBackground(new Color(0, 123, 255));
        btnDoChangePass.setForeground(Color.WHITE);
        btnDoChangePass.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnDoChangePass.addActionListener(e -> {
            String u = tfCpUser.getText().trim();
            String oldP = new String(pfCpOld.getPassword()).trim();
            String newP = new String(pfCpNew.getPassword()).trim();
            String cfmP = new String(pfCpConfirm.getPassword()).trim();
            if (!newP.equals(cfmP)) {
                JOptionPane.showMessageDialog(dlg, "Mật khẩu mới và xác nhận không khớp!", "Cảnh báo", JOptionPane.WARNING_MESSAGE);
                return;
            }
            try {
                String msg = client.changePassword(u, oldP, newP);
                JOptionPane.showMessageDialog(dlg, msg, "Đổi Mật Khẩu Thành Công", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, "Lỗi đổi mật khẩu:\n" + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        });
        cpBtnBar.add(btnDoChangePass);
        tabChangePass.add(cpBtnBar, BorderLayout.SOUTH);

        tabs.addTab("1. Đăng Nhập (Login)", tabLogin);
        tabs.addTab("2. Đăng Ký Tài Khoản Mới (Register)", tabRegister);
        tabs.addTab("3. Đổi Mật Khẩu (Change Password)", tabChangePass);
        if (initialTabIndex >= 0 && initialTabIndex < tabs.getTabCount()) {
            tabs.setSelectedIndex(initialTabIndex);
        }

        dlg.add(tabs, BorderLayout.CENTER);
        dlg.setVisible(true);
    }

    public void switchDemoRole(UserRole role, String defaultId) {
        if (client != null) {
            client.logout();
        }
        this.currentRole = UserRole.STUDENT;
        this.currentUserAccount = null;
        updateRoleUI();
        if (mainTabbedPane != null) {
            mainTabbedPane.setSelectedIndex(role == UserRole.STUDENT ? 0 : 1);
        }
        loadAllStudents();
        clearPortalToUnauthenticatedState("[CHƯA ĐĂNG NHẬP — VUI LÒNG ĐĂNG NHẬP]");
    }

    private JMenuBar createDemoMenuBar() {
        JMenuBar mb = new JMenuBar();

        // 1. Menu Tài Khoản & Phân Quyền
        JMenu menuRole = new JMenu("Tài Khoản & Phân Quyền");
        menuRole.setFont(new Font("Segoe UI", Font.BOLD, 12));

        JMenuItem miAuthLogin = new JMenuItem("▶ Đăng Nhập Hệ Thống (Giảng viên / Sinh viên / Admin)...");
        miAuthLogin.addActionListener(e -> openAuthAndRegistrationDialog(0));

        JMenuItem miAuthReg = new JMenuItem("▶ Đăng Ký Tài Khoản Mới (SHA-256 + Salt)...");
        miAuthReg.addActionListener(e -> openAuthAndRegistrationDialog(1));

        JMenuItem miAuthChangePass = new JMenuItem("▶ Đổi Mật Khẩu Tài Khoản...");
        miAuthChangePass.addActionListener(e -> openAuthAndRegistrationDialog(2));

        JMenuItem miLogoutStudent = new JMenuItem("▶ Đăng Xuất (Về Cổng Sinh Viên)");
        miLogoutStudent.addActionListener(e -> switchDemoRole(UserRole.STUDENT, "SV001"));

        menuRole.add(miAuthLogin);
        menuRole.add(miAuthReg);
        menuRole.add(miAuthChangePass);
        menuRole.addSeparator();
        menuRole.add(miLogoutStudent);

        // 2. Menu Điều Khiển Demo
        JMenu menuDemo = new JMenu("Bảng Điều Khiển Demo");
        menuDemo.setFont(new Font("Segoe UI", Font.BOLD, 12));

        JMenuItem miParallel = new JMenuItem("▶ Chế độ Demo song song (Xếp Server + Giảng viên + Sinh viên)");
        miParallel.addActionListener(e -> AppLauncher.launchDemoParallelLayout());

        JMenuItem miTile = new JMenuItem("▶ Tự động sắp xếp lại cửa sổ trên màn hình");
        miTile.addActionListener(e -> AppLauncher.tileAllWindows());

        JMenuItem miOpenServer = new JMenuItem("▶ Hiện / Mở Trung Tâm Máy Chủ Server");
        miOpenServer.addActionListener(e -> AppLauncher.launchOrFocusServer());

        JMenuItem miNewStudent = new JMenuItem("[+] Mở thêm 1 Cửa Sổ Cổng Sinh Viên");
        miNewStudent.addActionListener(e -> AppLauncher.launchStudentClient());

        JMenuItem miNewTeacher = new JMenuItem("[+] Mở thêm 1 Cửa Sổ Giảng Viên");
        miNewTeacher.addActionListener(e -> AppLauncher.launchTeacherClient());

        JMenuItem miOpenLauncher = new JMenuItem("▶ Mở Bảng Điều Khiển Launcher PTIT");
        miOpenLauncher.addActionListener(e -> AppLauncher.showLauncher());

        menuDemo.add(miParallel);
        menuDemo.add(miTile);
        menuDemo.addSeparator();
        menuDemo.add(miOpenServer);
        menuDemo.add(miNewStudent);
        menuDemo.add(miNewTeacher);
        menuDemo.addSeparator();
        menuDemo.add(miOpenLauncher);

        // 3. Menu Dữ liệu & Làm mới
        JMenu menuData = new JMenu("Dữ Liệu Hệ Thống");
        menuData.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        JMenuItem miRefresh = new JMenuItem("▶ Tải lại dữ liệu từ Server RUDP");
        miRefresh.addActionListener(e -> {
            loadAllStudents();
            if (txtPortalSearchMaSV != null && !txtPortalSearchMaSV.getText().trim().isEmpty()) {
                loadStudentPortal(txtPortalSearchMaSV.getText().trim());
            }
        });
        menuData.add(miRefresh);

        mb.add(menuRole);
        mb.add(menuDemo);
        mb.add(menuData);
        return mb;
    }

    private void updateRoleUI() {
        boolean isTeacher = (currentRole == UserRole.TEACHER || currentRole == UserRole.ADMIN);

        if (btnRoleAuth != null) {
            if (currentUserAccount == null) {
                btnRoleAuth.setText("[Chưa đăng nhập — Nhấn để Đăng nhập]");
                btnRoleAuth.setBackground(new Color(220, 53, 69));
            } else if (currentRole == UserRole.ADMIN) {
                btnRoleAuth.setText("[Admin: " + currentUserAccount.getFullName() + "]");
                btnRoleAuth.setBackground(new Color(111, 66, 193)); // Purple for Admin
            } else if (currentRole == UserRole.TEACHER) {
                btnRoleAuth.setText("[Giảng viên: " + currentUserAccount.getFullName() + "]");
                btnRoleAuth.setBackground(new Color(40, 167, 69)); // Green for Teacher
            } else {
                String svTag = (currentUserAccount.getStudentId() != null && !currentUserAccount.getStudentId().isEmpty())
                        ? currentUserAccount.getStudentId() + " - " + currentUserAccount.getFullName()
                        : currentUserAccount.getFullName();
                btnRoleAuth.setText("[Sinh viên: " + svTag + "]");
                btnRoleAuth.setBackground(new Color(0, 123, 255)); // Blue for Authenticated Student
            }
        }

        if (formPanel != null) {
            formPanel.setVisible(isTeacher); // Hide/Show student data entry form
        }

        if (btnDeleteSelected != null) {
            btnDeleteSelected.setEnabled(isTeacher);
            btnDeleteSelected.setToolTipText(isTeacher ? "Xóa sinh viên" : "Tính năng yêu cầu Quyền Giảng viên");
        }

        if (btnImportExcel != null) {
            btnImportExcel.setEnabled(isTeacher);
            btnImportExcel.setToolTipText(isTeacher ? "Nhập danh sách từ Excel" : "Tính năng yêu cầu Quyền Giảng viên");
        }
        if (btnManageAppeals != null) {
            btnManageAppeals.setEnabled(isTeacher);
            btnManageAppeals.setToolTipText(isTeacher ? "Hội đồng xét duyệt đơn phúc khảo" : "Tính năng yêu cầu Quyền Giảng viên");
        }
        if (btnUploadMaterial != null) {
            btnUploadMaterial.setEnabled(isTeacher);
            btnUploadMaterial.setToolTipText(isTeacher ? "Phát hành đề cương học phần" : "Tính năng yêu cầu Quyền Giảng viên");
        }
        if (btnScholarship != null) {
            btnScholarship.setEnabled(isTeacher);
            btnScholarship.setToolTipText(isTeacher ? "Hội đồng xét Học bổng KKHT & Cảnh báo học vụ toàn trường" : "Tính năng Hội đồng yêu cầu Quyền Giảng viên");
        }
        if (btnToggleForm != null) {
            btnToggleForm.setEnabled(isTeacher);
        }
        if (btnConnectDb != null) {
            btnConnectDb.setEnabled(isTeacher);
        }
        // Bảo vệ quyền riêng tư Sinh viên thực tế: Nếu đăng nhập tài khoản HOCSINH có gắn Mã SV, khóa ô tìm kiếm chỉ xem được hồ sơ chính mình
        boolean lockedToOwnStudentId = (!isTeacher && currentUserAccount != null
                && currentUserAccount.getStudentId() != null && !currentUserAccount.getStudentId().isEmpty());
        if (txtPortalSearchMaSV != null) {
            txtPortalSearchMaSV.setEditable(!lockedToOwnStudentId);
            if (lockedToOwnStudentId) {
                txtPortalSearchMaSV.setText(currentUserAccount.getStudentId());
                txtPortalSearchMaSV.setToolTipText("Tài khoản Sinh viên chỉ được phép tra cứu bảng điểm cá nhân (" + currentUserAccount.getStudentId() + ")");
            } else {
                txtPortalSearchMaSV.setToolTipText("Nhập Mã SV cần tra cứu");
            }
        }
        if (btnPortalSearch != null) {
            btnPortalSearch.setEnabled(!lockedToOwnStudentId);
        }

        revalidate();
        repaint();
    }

    private void handleSendStudent() {
        if (currentRole == UserRole.STUDENT) {
            JOptionPane.showMessageDialog(this,
                    "Tính năng THÊM / SỬA SINH VIÊN bị khóa đối với Học sinh!\nVui lòng đăng nhập Quyền Giảng viên.",
                    "Bảo Mật Truy Cập", JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (client == null) {
            JOptionPane.showMessageDialog(this, "Chưa kết nối máy chủ! Vui lòng kiểm tra lại cài đặt hệ thống.", "Lỗi", JOptionPane.ERROR_MESSAGE);
            return;
        }

        String name = txtStudentName.getText().trim();
        String id = txtStudentId.getText().trim();
        String mathStr = txtScoreMath.getText().trim();
        String litStr = txtScoreLit.getText().trim();
        String engStr = txtScoreEng.getText().trim();

        if (name.isEmpty() || id.isEmpty() || mathStr.isEmpty() || litStr.isEmpty() || engStr.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Vui lòng nhập đầy đủ thông tin!", "Cảnh báo", JOptionPane.WARNING_MESSAGE);
            return;
        }

        try {
            String cleanId = InputValidator.normalizeAndValidateStudentId(id);
            String cleanName = InputValidator.normalizeAndValidateFullName(name);
            double math = InputValidator.parseAndValidateScore(mathStr, "Điểm Chuyên cần (10%)");
            double lit = InputValidator.parseAndValidateScore(litStr, "Điểm Giữa kỳ (20%)");
            double eng = InputValidator.parseAndValidateScore(engStr, "Điểm Thi kết thúc (70%)");

            StudentData student = new StudentData(cleanId, cleanName, math, lit, eng);
            StudentResult result = client.sendStudentData(student);

            JOptionPane.showMessageDialog(this,
                    String.format("Lưu thông tin Sinh viên thành công!\nHọ tên: %s (%s)\nĐiểm HP (10): %.2f | GPA (4): %.2f (%s)\nTrạng thái học vụ: %s",
                            result.getFullName(), result.getStudentId(),
                            result.getAverageScore(), result.getGpa4(), result.getLetterGrade(),
                            result.getAcademicStatus()),
                    "Thông Báo Thành Công", JOptionPane.INFORMATION_MESSAGE);

            clearForm();
            loadAllStudents();
            if (txtPortalSearchMaSV != null && cleanId.equalsIgnoreCase(txtPortalSearchMaSV.getText().trim())) {
                loadStudentPortal(cleanId);
            }

        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Lỗi Kiểm Tra Dữ Liệu (Validation)", JOptionPane.WARNING_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Lỗi gửi dữ liệu đến máy chủ: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void handleSearch() {
        currentPage = 1;
        loadAllStudents();
    }

    private void handleDeleteSelected() {
        if (currentRole == UserRole.STUDENT) {
            JOptionPane.showMessageDialog(this,
                    "Tính năng XÓA SINH VIÊN bị khóa đối với Học sinh!\nVui lòng đăng nhập Quyền Giảng viên.",
                    "Bảo Mật Truy Cập", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int row = tblResults.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn 1 sinh viên trong bảng để xóa!", "Cảnh báo", JOptionPane.WARNING_MESSAGE);
            return;
        }

        String studentId = (String) tableModel.getValueAt(row, 1);
        String name = (String) tableModel.getValueAt(row, 2);

        int confirm = JOptionPane.showConfirmDialog(this,
                "Bạn có chắc chắn muốn xóa sinh viên " + name + " (" + studentId + ") không?",
                "Xác Nhận Xóa Sinh Viên", JOptionPane.YES_NO_OPTION);

        if (confirm == JOptionPane.YES_OPTION) {
            try {
                boolean deleted = client.deleteStudent(studentId);
                if (deleted) {
                    JOptionPane.showMessageDialog(this, "Đã xóa sinh viên " + studentId + " thành công!", "Thông báo", JOptionPane.INFORMATION_MESSAGE);
                    loadAllStudents();
                } else {
                    JOptionPane.showMessageDialog(this, "Xóa thất bại!", "Lỗi", JOptionPane.ERROR_MESSAGE);
                }
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Lỗi xóa dữ liệu: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void handleImportExcel() {
        if (client == null) {
            JOptionPane.showMessageDialog(this, "Chưa kết nối máy chủ!", "Lỗi", JOptionPane.ERROR_MESSAGE);
            return;
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Chọn Tệp Excel Danh Sách Sinh Viên (.xlsx)");
        chooser.setFileFilter(new FileNameExtensionFilter("Excel Workbook (*.xlsx)", "xlsx"));

        int result = chooser.showOpenDialog(this);
        if (result == JFileChooser.APPROVE_OPTION) {
            File file = chooser.getSelectedFile();
            try {
                List<StudentData> list = ExcelImporter.importStudentsFromExcel(file);

                int confirm = JOptionPane.showConfirmDialog(this,
                        String.format("Đã đọc thành công %d sinh viên từ file:\n%s\nBạn có muốn gửi lên hệ thống để lưu trữ không?",
                                list.size(), file.getName()),
                        "Xác Nhận Nhập Excel", JOptionPane.YES_NO_OPTION);

                if (confirm == JOptionPane.YES_OPTION) {
                    new SwingWorker<Integer, Void>() {
                        @Override
                        protected Integer doInBackground() throws Exception {
                            return client.importStudentsFromExcel(list);
                        }
                        @Override
                        protected void done() {
                            try {
                                int savedCount = get();
                                JOptionPane.showMessageDialog(ClientGUI.this,
                                        "Đã lưu thành công " + savedCount + " sinh viên vào cơ sở dữ liệu!",
                                        "Thành Công", JOptionPane.INFORMATION_MESSAGE);
                                loadAllStudents();
                            } catch (Exception ex) {
                                JOptionPane.showMessageDialog(ClientGUI.this,
                                        "Lỗi nhập dữ liệu: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                            }
                        }
                    }.execute();
                }
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Lỗi đọc file Excel: " + ex.getMessage(), "Lỗi Excel", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void handleDownloadTemplate() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Lưu Tệp Mẫu Excel Danh Sách Sinh Viên");
        chooser.setSelectedFile(new File("Mau_DanhSach_SinhVien_PTIT.xlsx"));

        int res = chooser.showSaveDialog(this);
        if (res == JFileChooser.APPROVE_OPTION) {
            File target = chooser.getSelectedFile();
            if (!target.getAbsolutePath().endsWith(".xlsx")) {
                target = new File(target.getAbsolutePath() + ".xlsx");
            }
            try {
                ExcelImporter.createSampleTemplate(target);
                JOptionPane.showMessageDialog(this, "Đã lưu tệp mẫu tại:\n" + target.getAbsolutePath(), "Thành Công", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception e) {
                JOptionPane.showMessageDialog(this, "Lỗi tạo file mẫu: " + e.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void loadAllStudents() {
        if (client == null) return;
        if (currentUserAccount == null || client.getSessionToken() == null) {
            currentStudentList = new ArrayList<>();
            if (tableModel != null) tableModel.setRowCount(0);
            if (lblTableSummary != null) {
                lblTableSummary.setText("● CHƯA ĐĂNG NHẬP: Vui lòng nhấn [Tài Khoản & Vai Trò ▼] ở góc phải trên để Đăng nhập xem dữ liệu!");
                lblTableSummary.setForeground(PTIT_RED);
            }
            return;
        }
        String query = txtSearchQuery != null ? txtSearchQuery.getText().trim() : "";
        new SwingWorker<com.qlsv.model.PageResult<StudentResult>, Void>() {
            @Override
            protected com.qlsv.model.PageResult<StudentResult> doInBackground() throws Exception {
                return client.getStudentsPage(currentPage, pageSize, query);
            }
            @Override
            protected void done() {
                try {
                    com.qlsv.model.PageResult<StudentResult> res = get();
                    currentPage = res.getCurrentPage();
                    totalPages = res.getTotalPages();
                    totalStudents = res.getTotalItems();
                    currentStudentList = res.getItems();
                    updatePaginationUI();
                    applyFilters();
                } catch (Exception ex) {
                    currentStudentList = new ArrayList<>();
                    tableModel.setRowCount(0);
                    String errMsg = ex.getMessage() != null ? ex.getMessage() : "";
                    if (errMsg.contains("Hết thời gian chờ") || errMsg.contains("Timeout")) {
                        handleServerStoppedFreeze();
                        return;
                    }
                    if (lblTableSummary != null) {
                        if (errMsg.contains("CHƯA MỞ KHÓA BẢO MẬT DES")) {
                            lblTableSummary.setText("● CHỜ MỞ KHÓA DES TRÊN SERVER: Quản trị viên cần nhập Khóa DES (8 ký tự) trên Máy chủ để giải mã danh sách!");
                            lblTableSummary.setForeground(new Color(210, 110, 0));
                        } else if (errMsg.contains("YÊU CẦU ĐĂNG NHẬP")) {
                            lblTableSummary.setText("● " + errMsg);
                            lblTableSummary.setForeground(PTIT_RED);
                        } else if (errMsg.contains("Sai khóa") || errMsg.contains("BadPaddingException")) {
                            lblTableSummary.setText("● LỖI GIẢI MÃ CSDL: Sai khóa DES trên Server — Đã khóa hiển thị thông tin!");
                            lblTableSummary.setForeground(PTIT_RED);
                        } else {
                            lblTableSummary.setText("● Trạng thái: " + errMsg);
                            lblTableSummary.setForeground(PTIT_RED);
                        }
                    }
                }
            }
        }.execute();
    }

    private void updatePaginationUI() {
        if (lblPageInfo != null) {
            lblPageInfo.setText(String.format("Trang %d / %d", currentPage, totalPages));
        }
        if (btnFirstPage != null) btnFirstPage.setEnabled(currentPage > 1);
        if (btnPrevPage != null) btnPrevPage.setEnabled(currentPage > 1);
        if (btnNextPage != null) btnNextPage.setEnabled(currentPage < totalPages);
        if (btnLastPage != null) btnLastPage.setEnabled(currentPage < totalPages);
        if (lblTableSummary != null) {
            lblTableSummary.setText(String.format("Tổng: %d SV (Trang %d/%d)", totalStudents, currentPage, totalPages));
            lblTableSummary.setForeground(new Color(40, 45, 55));
        }
    }

    private void applyFilters() {
        String filterRank = (String) cbFilterRank.getSelectedItem();
        List<StudentResult> filtered = currentStudentList;

        if (filterRank != null && !filterRank.equalsIgnoreCase("Tất cả xếp loại")) {
            try {
                if (client != null) {
                    String q = txtSearchQuery != null ? txtSearchQuery.getText().trim() : "";
                    filtered = q.isEmpty() ? client.getAllStudents() : client.searchStudents(q);
                }
            } catch (Exception ignored) {}
            if (filtered != null) {
                filtered = filtered.stream()
                        .filter(s -> {
                            if (filterRank.contains("Học Bổng")) return s.isScholarshipEligible();
                            if (filterRank.contains("Xuất sắc")) return s.getAcademicRankCredit().equals("Xuất sắc");
                            if (filterRank.contains("Giỏi")) return s.getAcademicRankCredit().equals("Giỏi");
                            if (filterRank.contains("Khá")) return s.getAcademicRankCredit().equals("Khá");
                            if (filterRank.contains("Trung bình")) return s.getAcademicRankCredit().equals("Trung bình");
                            if (filterRank.contains("Cảnh báo")) return s.getAcademicStatus().contains("Cảnh báo")
                                    || s.isExamBanned() || s.isFinalExamFailed()
                                    || s.getAcademicRankCredit().equals("Yếu") || s.getAcademicRankCredit().equals("Kém");
                            return true;
                        })
                        .collect(Collectors.toList());
            }
        }

        tableModel.setRowCount(0);
        int stt = (currentPage - 1) * pageSize + 1;
        if (filtered != null) {
            for (StudentResult s : filtered) {
                tableModel.addRow(new Object[]{
                        stt++,
                        s.getStudentId(),
                        s.getFullName(),
                        s.getClassName() != null && !s.getClassName().isEmpty() ? s.getClassName() : "D21CQCN01-N",
                        String.format("%.2f", s.getScoreCC()),
                        String.format("%.2f", s.getScoreGK()),
                        String.format("%.2f", s.getScoreCK()),
                        String.format("%.2f", s.getAverageScore()),
                        String.format("%.2f", s.getGpa4()),
                        s.getLetterGrade(),
                        s.getAcademicRankCredit(),
                        s.getAcademicStatus()
                });
            }
        }
        long rtt = client != null ? client.getLastRttMs() : 0;
        long retrans = client != null ? client.getTotalRetransmissions() : 0;
        if (lblServerBadge != null && client != null) {
            lblServerBadge.setText(String.format("● Máy Chủ: Sẵn sàng (RTT: %dms | ARQ: %d)", rtt, retrans));
        }
        if (filtered != null && !filtered.isEmpty()) {
            double maxGpa = 0.0, minGpa = 10.0, sumGpa = 0.0;
            for (StudentResult s : filtered) {
                double avg = s.getAverageScore();
                if (avg > maxGpa) maxGpa = avg;
                if (avg < minGpa) minGpa = avg;
                sumGpa += avg;
            }
            double classAvg = sumGpa / filtered.size();
            lblTableSummary.setText(String.format("Tổng: %d SV  |  ĐTB: %.2f  |  RTT: %dms (ARQ: %d)",
                    totalStudents, classAvg, rtt, retrans));
        } else {
            lblTableSummary.setText(String.format("Tổng: %d SV (Không có dữ liệu khớp)", totalStudents));
        }
    }

    private void openScholarshipAndWarningDialog() {
        if (client == null) {
            JOptionPane.showMessageDialog(this, "Chưa kết nối máy chủ!", "Lỗi", JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (currentRole == UserRole.STUDENT || currentUserAccount == null) {
            JOptionPane.showMessageDialog(this, "Chức năng Hội Đồng Xét Học Bổng KKHT & Cảnh Báo Học Vụ toàn trường chỉ dành cho Giảng viên hoặc Quản trị viên!",
                    "Phân Quyền RBAC", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            List<StudentResult> all = client.getAllStudents();
            List<StudentResult> scholarships = all.stream()
                    .filter(StudentResult::isScholarshipEligible)
                    .sorted((a, b) -> Double.compare(b.getAverageScore(), a.getAverageScore()))
                    .collect(Collectors.toList());

            List<StudentResult> warnings = all.stream()
                    .filter(s -> s.isExamBanned() || s.isFinalExamFailed() || s.getGpa4() < 2.0)
                    .sorted((a, b) -> Double.compare(a.getAverageScore(), b.getAverageScore()))
                    .collect(Collectors.toList());

            JDialog dlg = new JDialog(this, "HỘI ĐỒNG XÉT HỌC BỔNG KKHT & XỬ LÝ HỌC VỤ (CHUẨN ĐẠI HỌC PTIT)", true);
            dlg.setSize(940, 600);
            dlg.setLocationRelativeTo(this);
            dlg.setLayout(new BorderLayout(10, 10));

            JTabbedPane tabs = new JTabbedPane();
            tabs.setFont(new Font("Segoe UI", Font.BOLD, 13));

            // Tab 1: Học bổng KKHT
            String[] colsHB = {"Hạng", "Mã SV", "Họ và Tên", "Lớp", "Chuyên Cần", "Giữa Kỳ", "Cuối Kỳ", "ĐTB (10)", "GPA (4)", "Mức Học Bổng Đề Nghị"};
            DefaultTableModel modelHB = new DefaultTableModel(colsHB, 0) {
                @Override
                public boolean isCellEditable(int r, int c) { return false; }
            };
            int rank = 1;
            for (StudentResult s : scholarships) {
                modelHB.addRow(new Object[]{
                        rank++, s.getStudentId(), s.getFullName(), s.getClassName(),
                        String.format("%.2f", s.getScoreCC()), String.format("%.2f", s.getScoreGK()), String.format("%.2f", s.getScoreCK()),
                        String.format("%.2f", s.getAverageScore()), String.format("%.2f", s.getGpa4()), s.getScholarshipTier()
                });
            }
            JTable tblHB = new JTable(modelHB);
            tblHB.setRowHeight(26);
            JPanel pHB = new JPanel(new BorderLayout(8, 8));
            pHB.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
            JLabel lblSumHB = new JLabel(String.format("● Tổng số sinh viên đủ điều kiện cấp Học bổng KKHT (GPA >= 3.2, CC >= 8.0, Không điểm dưới C): %d / %d SV",
                    scholarships.size(), all.size()));
            lblSumHB.setFont(new Font("Segoe UI", Font.BOLD, 13));
            lblSumHB.setForeground(new Color(0, 130, 50));
            JButton btnExpHB = new JButton("Xuất Danh Sách Học Bổng (.xlsx)");
            btnExpHB.setBackground(new Color(40, 167, 69));
            btnExpHB.setForeground(Color.WHITE);
            btnExpHB.setFont(new Font("Segoe UI", Font.BOLD, 12));
            btnExpHB.addActionListener(e -> {
                JFileChooser fc = new JFileChooser();
                fc.setSelectedFile(new File("DanhSach_HocBong_KKHT_PTIT.xlsx"));
                if (fc.showSaveDialog(dlg) == JFileChooser.APPROVE_OPTION) {
                    try {
                        File f = fc.getSelectedFile();
                        if (!f.getAbsolutePath().endsWith(".xlsx")) f = new File(f.getAbsolutePath() + ".xlsx");
                        ExcelExporter.exportStudentsToExcel(scholarships, f);
                        JOptionPane.showMessageDialog(dlg, "Đã xuất danh sách Học bổng KKHT tại:\n" + f.getAbsolutePath());
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(dlg, "Lỗi xuất file: " + ex.getMessage());
                    }
                }
            });
            JPanel topHB = new JPanel(new BorderLayout());
            topHB.add(lblSumHB, BorderLayout.WEST);
            topHB.add(btnExpHB, BorderLayout.EAST);
            pHB.add(topHB, BorderLayout.NORTH);
            pHB.add(new JScrollPane(tblHB), BorderLayout.CENTER);

            // Tab 2: Cảnh báo học vụ & Cấm thi
            String[] colsCB = {"STT", "Mã SV", "Họ và Tên", "Lớp", "Chuyên Cần", "Giữa Kỳ", "Cuối Kỳ", "ĐTB (10)", "GPA (4)", "Hình Thức Xử Lý Học Vụ"};
            DefaultTableModel modelCB = new DefaultTableModel(colsCB, 0) {
                @Override
                public boolean isCellEditable(int r, int c) { return false; }
            };
            int sttCB = 1;
            for (StudentResult s : warnings) {
                modelCB.addRow(new Object[]{
                        sttCB++, s.getStudentId(), s.getFullName(), s.getClassName(),
                        String.format("%.2f", s.getScoreCC()), String.format("%.2f", s.getScoreGK()), String.format("%.2f", s.getScoreCK()),
                        String.format("%.2f", s.getAverageScore()), String.format("%.2f", s.getGpa4()), s.getAcademicStatus()
                });
            }
            JTable tblCB = new JTable(modelCB);
            tblCB.setRowHeight(26);
            JPanel pCB = new JPanel(new BorderLayout(8, 8));
            pCB.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
            JLabel lblSumCB = new JLabel(String.format("● Tổng số sinh viên thuộc diện Cấm thi (CC < 5.0), Điểm liệt (Thi < 4.0) hoặc Cảnh báo học vụ (GPA < 2.0): %d / %d SV",
                    warnings.size(), all.size()));
            lblSumCB.setFont(new Font("Segoe UI", Font.BOLD, 13));
            lblSumCB.setForeground(PTIT_RED);
            JButton btnExpCB = new JButton("Xuất Danh Sách Cảnh Báo Học Vụ (.xlsx)");
            btnExpCB.setBackground(PTIT_RED);
            btnExpCB.setForeground(Color.WHITE);
            btnExpCB.setFont(new Font("Segoe UI", Font.BOLD, 12));
            btnExpCB.addActionListener(e -> {
                JFileChooser fc = new JFileChooser();
                fc.setSelectedFile(new File("DanhSach_CanhBaoHocVu_PTIT.xlsx"));
                if (fc.showSaveDialog(dlg) == JFileChooser.APPROVE_OPTION) {
                    try {
                        File f = fc.getSelectedFile();
                        if (!f.getAbsolutePath().endsWith(".xlsx")) f = new File(f.getAbsolutePath() + ".xlsx");
                        ExcelExporter.exportStudentsToExcel(warnings, f);
                        JOptionPane.showMessageDialog(dlg, "Đã xuất danh sách Cảnh báo học vụ tại:\n" + f.getAbsolutePath());
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(dlg, "Lỗi xuất file: " + ex.getMessage());
                    }
                }
            });
            JPanel topCB = new JPanel(new BorderLayout());
            topCB.add(lblSumCB, BorderLayout.WEST);
            topCB.add(btnExpCB, BorderLayout.EAST);
            pCB.add(topCB, BorderLayout.NORTH);
            pCB.add(new JScrollPane(tblCB), BorderLayout.CENTER);

            tabs.addTab("1. Danh Sách Đề Nghị Học Bổng KKHT (" + scholarships.size() + " SV)", pHB);
            tabs.addTab("2. Danh Sách Cảnh Báo Học Vụ & Cấm Thi (" + warnings.size() + " SV)", pCB);

            dlg.add(tabs, BorderLayout.CENTER);
            dlg.setVisible(true);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Lỗi phân tích dữ liệu học vụ: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void handleExportExcel() {
        if (client == null) {
            JOptionPane.showMessageDialog(this, "Chưa kết nối máy chủ!", "Lỗi", JOptionPane.ERROR_MESSAGE);
            return;
        }

        try {
            if (currentStudentList.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Danh sách rỗng, không thể xuất!", "Cảnh báo", JOptionPane.WARNING_MESSAGE);
                return;
            }

            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle("Lưu Báo Cáo Danh Sách Sinh Viên (Toàn Bộ Hệ Thống)");
            chooser.setFileFilter(new FileNameExtensionFilter("Excel Workbook (*.xlsx)", "xlsx"));
            chooser.setSelectedFile(new File("BaoCao_DanhSach_SinhVien_PTIT.xlsx"));

            int userSelection = chooser.showSaveDialog(this);
            if (userSelection == JFileChooser.APPROVE_OPTION) {
                File fileToSave = chooser.getSelectedFile();
                if (!fileToSave.getAbsolutePath().endsWith(".xlsx")) {
                    fileToSave = new File(fileToSave.getAbsolutePath() + ".xlsx");
                }

                List<StudentResult> exportList = currentStudentList;
                try {
                    String q = txtSearchQuery != null ? txtSearchQuery.getText().trim() : "";
                    exportList = q.isEmpty() ? client.getAllStudents() : client.searchStudents(q);
                } catch (Exception ignored) {}

                ExcelExporter.exportStudentsToExcel(exportList, fileToSave);
                JOptionPane.showMessageDialog(this,
                        "Xuất Báo Cáo THÀNH CÔNG (" + exportList.size() + " sinh viên)!\nĐã lưu tại: " + fileToSave.getAbsolutePath(),
                        "Thông Báo", JOptionPane.INFORMATION_MESSAGE);
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Lỗi xuất báo cáo: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void clearForm() {
        txtStudentName.setText("");
        txtStudentId.setText("");
        txtScoreMath.setText("");
        txtScoreLit.setText("");
        txtScoreEng.setText("");
        txtStudentName.requestFocus();
    }

    private void openTranscriptDialog() {
        int row = tblResults.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn 1 sinh viên trong bảng để xem phiếu điểm chi tiết!", "Thông Báo", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        String maSv = (String) tableModel.getValueAt(row, 1);
        String hoTen = (String) tableModel.getValueAt(row, 2);

        if (client == null) {
            JOptionPane.showMessageDialog(this, "Chưa kết nối máy chủ!", "Lỗi", JOptionPane.ERROR_MESSAGE);
            return;
        }

        try {
            StudentTranscript transcript = client.getDetailedTranscript(maSv);

            JDialog dialog = new JDialog(this, "PHIẾU BÁO ĐIỂM CHI TIẾT TÍN CHỈ - " + transcript.getFullName() + " (" + transcript.getStudentId() + ")", true);
            dialog.setSize(820, 560);
            dialog.setLocationRelativeTo(this);
            dialog.setLayout(new BorderLayout(10, 10));

            // Header Dialog
            JPanel headPanel = new JPanel(new GridLayout(2, 1, 2, 2));
            headPanel.setBackground(PTIT_RED);
            headPanel.setBorder(BorderFactory.createEmptyBorder(10, 15, 10, 15));

            JLabel title = new JLabel("HỌC VIỆN CÔNG NGHỆ BƯU CHÍNH VIỄN THÔNG (PTIT)");
            title.setFont(new Font("Segoe UI", Font.BOLD, 15));
            title.setForeground(Color.WHITE);

            JLabel subtitle = new JLabel("PHIẾU BÁO KẾT QUẢ HỌC TẬP & ĐIỂM TÍN CHỈ THEO QUY CHẾ ĐÀO TẠO");
            subtitle.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            subtitle.setForeground(new Color(255, 230, 230));
            headPanel.add(title);
            headPanel.add(subtitle);
            dialog.add(headPanel, BorderLayout.NORTH);

            // Body Info & Table
            JPanel bodyPanel = new JPanel(new BorderLayout(8, 8));
            bodyPanel.setBorder(BorderFactory.createEmptyBorder(10, 15, 10, 15));

            JPanel infoCard = new JPanel(new GridLayout(2, 4, 10, 5));
            infoCard.setBorder(BorderFactory.createTitledBorder("Thông Tin Sinh Viên & Tích Lũy"));
            infoCard.add(new JLabel("Mã SV: " + transcript.getStudentId()));
            infoCard.add(new JLabel("Họ và Tên: " + transcript.getFullName()));
            infoCard.add(new JLabel("Lớp: " + transcript.getClassName()));
            infoCard.add(new JLabel("Khoa: " + transcript.getFaculty()));
            infoCard.add(new JLabel("Tổng tín chỉ: " + transcript.getTotalCredits() + " TC"));
            infoCard.add(new JLabel("ĐTB Hệ 10: " + String.format("%.2f", transcript.getCumulativeGpa10())));
            infoCard.add(new JLabel("GPA Hệ 4: " + String.format("%.2f", transcript.getCumulativeGpa4())));
            infoCard.add(new JLabel("Xếp loại: " + transcript.getAcademicRank()));
            bodyPanel.add(infoCard, BorderLayout.NORTH);

            String[] subCols = {"STT", "Mã Môn", "Tên Môn Học", "Số TC", "Đ.Quá Trình (30%)", "Đ.Thi (70%)", "Đ.Tổng Kết", "Điểm Chữ", "Hệ 4"};
            DefaultTableModel subModel = new DefaultTableModel(subCols, 0);

            int stt = 1;
            for (CourseGrade g : transcript.getGrades()) {
                subModel.addRow(new Object[]{
                        stt++,
                        g.getCourseCode(),
                        g.getCourseName(),
                        g.getCredits(),
                        String.format("%.1f", g.getMidtermScore()),
                        String.format("%.1f", g.getFinalScore()),
                        String.format("%.2f", g.getTotalScore()),
                        g.getLetterGrade(),
                        String.format("%.1f", g.getGpa4())
                });
            }

            JTable subTable = new JTable(subModel);
            subTable.setRowHeight(26);
            subTable.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            subTable.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
            bodyPanel.add(new JScrollPane(subTable), BorderLayout.CENTER);

            dialog.add(bodyPanel, BorderLayout.CENTER);

            // Buttons
            JPanel btnBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));

            if (currentRole == UserRole.TEACHER || currentRole == UserRole.ADMIN) {
                JButton btnEditCourse = new JButton("Chấm / Sửa Điểm Môn Đang Chọn");
                btnEditCourse.setBackground(PTIT_RED);
                btnEditCourse.setForeground(Color.WHITE);
                btnEditCourse.setFont(new Font("Segoe UI", Font.BOLD, 12));
                btnEditCourse.addActionListener(e -> {
                    int sRow = subTable.getSelectedRow();
                    if (sRow < 0) {
                        sRow = 0; // Mặc định chọn môn đầu tiên nếu chưa click
                    }
                    String cCode = String.valueOf(subModel.getValueAt(sRow, 1));
                    String cName = String.valueOf(subModel.getValueAt(sRow, 2));
                    String curProc = String.valueOf(subModel.getValueAt(sRow, 4));
                    String curExam = String.valueOf(subModel.getValueAt(sRow, 5));

                    JPanel editPanel = new JPanel(new GridLayout(3, 2, 8, 8));
                    editPanel.add(new JLabel("Học phần:"));
                    editPanel.add(new JLabel(cCode + " - " + cName));
                    JTextField tfProc = new JTextField(curProc);
                    JTextField tfExam = new JTextField(curExam);
                    editPanel.add(new JLabel("Điểm Quá trình (30%):"));
                    editPanel.add(tfProc);
                    editPanel.add(new JLabel("Điểm Thi kết thúc (70%):"));
                    editPanel.add(tfExam);

                    if (JOptionPane.showConfirmDialog(dialog, editPanel,
                            "Chấm Điểm Học Phần Tín Chỉ - " + maSv, JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                        try {
                            double pScore = InputValidator.parseAndValidateScore(tfProc.getText(), "Điểm Quá trình");
                            double eScore = InputValidator.parseAndValidateScore(tfExam.getText(), "Điểm Thi kết thúc");
                            StudentTranscript updated = client.updateCourseGrade(maSv, cCode, pScore, eScore);
                            JOptionPane.showMessageDialog(dialog,
                                    String.format("Đã cập nhật điểm môn %s cho %s!\nGPA Hệ 4 tích lũy mới: %.2f (%s)",
                                            cCode, updated.getFullName(), updated.getCumulativeGpa4(), updated.getAcademicRank()),
                                    "Thành Công", JOptionPane.INFORMATION_MESSAGE);
                            dialog.dispose();
                            loadAllStudents();
                            loadStudentPortal(maSv);
                        } catch (Exception ex) {
                            JOptionPane.showMessageDialog(dialog, "Lỗi cập nhật điểm môn: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                        }
                    }
                });
                btnBar.add(btnEditCourse);
            }

            JButton btnPrint = new JButton("Xuất Phiếu Báo Điểm (.xlsx)");
            btnPrint.setBackground(new Color(40, 167, 69));
            btnPrint.setForeground(Color.WHITE);
            btnPrint.setFont(new Font("Segoe UI", Font.BOLD, 12));
            btnPrint.addActionListener(e -> {
                JFileChooser chooser = new JFileChooser();
                chooser.setDialogTitle("Lưu Phiếu Báo Điểm Tín Chỉ (.xlsx)");
                chooser.setSelectedFile(new File("PhieuDiem_" + transcript.getStudentId() + "_PTIT.xlsx"));
                if (chooser.showSaveDialog(dialog) == JFileChooser.APPROVE_OPTION) {
                    try {
                        File file = chooser.getSelectedFile();
                        if (!file.getAbsolutePath().endsWith(".xlsx")) {
                            file = new File(file.getAbsolutePath() + ".xlsx");
                        }
                        ExcelExporter.exportTranscriptToExcel(transcript, file);
                        JOptionPane.showMessageDialog(dialog,
                                "Đã xuất phiếu báo điểm tín chỉ của " + hoTen + " (" + maSv + ") tại:\n" + file.getAbsolutePath(),
                                "Xuất Báo Cáo Thành Công", JOptionPane.INFORMATION_MESSAGE);
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(dialog, "Lỗi xuất phiếu điểm: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                    }
                }
            });

            JButton btnClose = new JButton("Đóng");
            btnClose.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            btnClose.addActionListener(e -> dialog.dispose());

            btnBar.add(btnPrint);
            btnBar.add(btnClose);
            dialog.add(btnBar, BorderLayout.SOUTH);

            dialog.setVisible(true);

        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Không thể tải phiếu điểm: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openGpaSimulatorDialog() {
        int row = tblResults.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn 1 sinh viên trong bảng để chạy Bộ Giả Lập GPA!", "Thông Báo", JOptionPane.WARNING_MESSAGE);
            return;
        }

        String name = (String) tableModel.getValueAt(row, 2);
        String maSv = (String) tableModel.getValueAt(row, 1);
        double currentGpa = 7.5;
        try {
            currentGpa = Double.parseDouble(String.valueOf(tableModel.getValueAt(row, 7)));
        } catch (Exception ignored) {}

        final double baseGpa = currentGpa;

        JDialog simDialog = new JDialog(this, "BỘ GIẢ LẬP ĐIỂM GPA SIMULATOR - PTIT", true);
        simDialog.setSize(640, 430);
        simDialog.setLocationRelativeTo(this);
        simDialog.setLayout(new BorderLayout(10, 10));

        JPanel head = new JPanel(new GridLayout(2, 1));
        head.setBackground(PTIT_RED);
        head.setBorder(BorderFactory.createEmptyBorder(10, 15, 10, 15));
        JLabel lblT = new JLabel("BỘ GIẢ LẬP ĐIỂM GPA & DỰ ĐOÁN HỌC LỰC MỤC TIÊU");
        lblT.setFont(new Font("Segoe UI", Font.BOLD, 15));
        lblT.setForeground(Color.WHITE);
        JLabel lblSub = new JLabel("Tính toán số điểm cần đạt để nâng hạng học lực (Xuất sắc, Giỏi, Khá)");
        lblSub.setForeground(new Color(255, 230, 230));
        head.add(lblT);
        head.add(lblSub);
        simDialog.add(head, BorderLayout.NORTH);

        JPanel body = new JPanel(new GridBagLayout());
        body.setBorder(BorderFactory.createEmptyBorder(15, 20, 15, 20));
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(8, 10, 8, 10);
        g.fill = GridBagConstraints.HORIZONTAL;

        g.gridx = 0; g.gridy = 0;
        body.add(new JLabel("Sinh viên:"), g);
        g.gridx = 1; g.gridy = 0;
        JLabel lblStudent = new JLabel(name + " (" + maSv + ") - ĐTB Hiện tại: " + String.format("%.2f", baseGpa));
        lblStudent.setFont(new Font("Segoe UI", Font.BOLD, 13));
        body.add(lblStudent, g);

        g.gridx = 0; g.gridy = 1;
        body.add(new JLabel("Mục tiêu xếp loại:"), g);
        g.gridx = 1; g.gridy = 1;
        JComboBox<String> cbTarget = new JComboBox<>(new String[]{"Xuất sắc (>= 9.0)", "Giỏi (>= 8.0)", "Khá (>= 6.5)"});
        body.add(cbTarget, g);

        g.gridx = 0; g.gridy = 2;
        body.add(new JLabel("Số tín chỉ kỳ tới:"), g);
        g.gridx = 1; g.gridy = 2;
        JTextField txtCredits = new JTextField("15", 10);
        body.add(txtCredits, g);

        JTextArea txtAdvice = new JTextArea(4, 30);
        txtAdvice.setEditable(false);
        txtAdvice.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        txtAdvice.setBackground(new Color(245, 248, 255));
        txtAdvice.setBorder(BorderFactory.createTitledBorder("Kết Quả Dự Đoán Lộ Trình Học Tập"));
        txtAdvice.setText("Nhấn nút 'Tính Toán Lộ Trình' bên dưới để nhận kết quả phân tích.");

        g.gridx = 0; g.gridy = 3; g.gridwidth = 2;
        body.add(txtAdvice, g);

        simDialog.add(body, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        JButton btnCalc = new JButton("Tính Toán Lộ Trình");
        btnCalc.setBackground(PTIT_RED);
        btnCalc.setForeground(Color.WHITE);
        btnCalc.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnCalc.addActionListener(e -> {
            String target = (String) cbTarget.getSelectedItem();
            double targetScore = target.contains("9.0") ? 9.0 : (target.contains("8.0") ? 8.0 : 6.5);
            int nextCredits = 15;
            try {
                nextCredits = Math.max(1, Integer.parseInt(txtCredits.getText().trim()));
            } catch (Exception ignored) {}
            int currentCredits = 15;
            if (baseGpa >= targetScore) {
                txtAdvice.setText("Chúc mừng! Điểm hiện tại (" + String.format("%.2f", baseGpa) + ") đã đạt xếp loại mục tiêu.\nHãy duy trì phong độ tối thiểu " + String.format("%.2f", targetScore) + " điểm ở " + nextCredits + " tín chỉ học kỳ tiếp theo!");
            } else {
                // Công thức toán học tín chỉ: (baseGpa * currentCredits + needed * nextCredits) / (currentCredits + nextCredits) = targetScore
                double needed = (targetScore * (currentCredits + nextCredits) - (baseGpa * currentCredits)) / nextCredits;
                if (needed > 10.0) {
                    double maxAchievable = (baseGpa * currentCredits + 10.0 * nextCredits) / (currentCredits + nextCredits);
                    txtAdvice.setText(String.format("Mục tiêu %s chưa thể đạt ngay trong 1 học kỳ với %d tín chỉ (Yêu cầu %.2f > 10.0).\n• Nếu đạt tuyệt đối 10.0 ở %d TC kỳ tới, ĐTB tích lũy tối đa sẽ đạt: %.2f.\n• Lời khuyên: Đăng ký thêm tín chỉ học cải thiện hoặc chia lộ trình nâng điểm trong 2 học kỳ!",
                            target, nextCredits, needed, nextCredits, maxAchievable));
                } else {
                    txtAdvice.setText(String.format("Để nâng hạng học lực lên %s với %d tín chỉ kỳ tới:\n• Bạn cần đạt điểm trung bình học kỳ tới tối thiểu: %.2f / 10.0.\n• Lời khuyên: Tập trung cao vào các môn chuyên ngành 3-4 tín chỉ!",
                            target, nextCredits, needed));
                }
            }
        });

        JButton btnClose = new JButton("Đóng");
        btnClose.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        btnClose.addActionListener(e -> simDialog.dispose());

        bottom.add(btnCalc);
        bottom.add(btnClose);
        simDialog.add(bottom, BorderLayout.SOUTH);

        simDialog.setVisible(true);
    }

    private JPanel createStudentPortalTab() {
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.setBackground(PTIT_LIGHT_BG);
        panel.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));

        // 1. Top Card: Quick Search & Profile Box & 4 KPI Cards (Compact for split-screen)
        JPanel northPanel = new JPanel(new BorderLayout(4, 4));
        northPanel.setOpaque(false);

        // Search Bar for Student
        JPanel searchBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        searchBar.setBackground(Color.WHITE);
        searchBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(225, 225, 225)),
                BorderFactory.createEmptyBorder(2, 8, 2, 8)
        ));

        searchBar.add(new JLabel("Mã Sinh Viên cần tra cứu:"));
        txtPortalSearchMaSV = new JTextField("SV001", 9);
        txtPortalSearchMaSV.setFont(new Font("Segoe UI", Font.BOLD, 12));
        txtPortalSearchMaSV.addActionListener(e -> loadStudentPortal(txtPortalSearchMaSV.getText().trim()));
        searchBar.add(txtPortalSearchMaSV);

        btnPortalSearch = new JButton("Xem Hồ Sơ");
        btnPortalSearch.setFont(new Font("Segoe UI", Font.BOLD, 11));
        btnPortalSearch.setBackground(PTIT_RED);
        btnPortalSearch.setForeground(Color.WHITE);
        btnPortalSearch.addActionListener(e -> loadStudentPortal(txtPortalSearchMaSV.getText().trim()));
        searchBar.add(btnPortalSearch);

        JButton btnReloadPortal = new JButton("Làm Mới");
        btnReloadPortal.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        btnReloadPortal.addActionListener(e -> loadStudentPortal(txtPortalSearchMaSV.getText().trim()));
        searchBar.add(btnReloadPortal);

        northPanel.add(searchBar, BorderLayout.NORTH);

        // Profile & KPI Container (Split in 2 sides: Left Info, Right KPI Cards)
        JPanel profileContainer = new JPanel(new GridLayout(1, 2, 8, 0));
        profileContainer.setOpaque(false);

        // Left Card: Student Info Card (Compact 2x4 Grid)
        JPanel infoCard = new JPanel(new GridLayout(2, 4, 6, 4));
        infoCard.setBackground(Color.WHITE);
        infoCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(220, 224, 230)),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)
        ));

        lblPortalHoTen = new JLabel("[CHƯA ĐĂNG NHẬP — VUI LÒNG ĐĂNG NHẬP]");
        lblPortalHoTen.setFont(new Font("Segoe UI", Font.BOLD, 13));
        lblPortalHoTen.setForeground(PTIT_RED);

        lblPortalMaSV = new JLabel("---");
        lblPortalMaSV.setFont(new Font("Segoe UI", Font.BOLD, 12));

        lblPortalLop = new JLabel("---");
        lblPortalLop.setFont(new Font("Segoe UI", Font.PLAIN, 12));

        lblPortalKhoa = new JLabel("---");
        lblPortalKhoa.setFont(new Font("Segoe UI", Font.PLAIN, 12));

        infoCard.add(new JLabel("Họ và Tên:"));
        infoCard.add(lblPortalHoTen);
        infoCard.add(new JLabel("Mã SV:"));
        infoCard.add(lblPortalMaSV);
        infoCard.add(new JLabel("Lớp Niên Chế:"));
        infoCard.add(lblPortalLop);
        infoCard.add(new JLabel("Khoa:"));
        infoCard.add(lblPortalKhoa);

        // Right Card: 4 KPI Cards (Single horizontal 1x4 row so it takes half the vertical height!)
        JPanel kpiContainer = new JPanel(new GridLayout(1, 4, 6, 0));
        kpiContainer.setOpaque(false);

        lblPortalCredits = new JLabel("---", SwingConstants.CENTER);
        lblPortalGpa10 = new JLabel("---", SwingConstants.CENTER);
        lblPortalGpa4 = new JLabel("---", SwingConstants.CENTER);
        lblPortalRank = new JLabel("[CHƯA ĐĂNG NHẬP]", SwingConstants.CENTER);

        kpiContainer.add(createKpiCard("TÍN CHỈ", lblPortalCredits, new Color(0, 123, 255)));
        kpiContainer.add(createKpiCard("ĐTB HỆ 10", lblPortalGpa10, new Color(111, 66, 193)));
        kpiContainer.add(createKpiCard("GPA HỆ 4", lblPortalGpa4, new Color(40, 167, 69)));
        kpiContainer.add(createKpiCard("XẾP LOẠI", lblPortalRank, PTIT_RED));

        profileContainer.add(infoCard);
        profileContainer.add(kpiContainer);
        northPanel.add(profileContainer, BorderLayout.CENTER);

        panel.add(northPanel, BorderLayout.NORTH);

        // 2. Center: Grade Table
        String[] portalCols = {
                "STT", "Mã Học Phần", "Tên Học Phần", "Số TC",
                "Chuyên Cần (10%)", "Giữa Kỳ (20%)", "Thi Kết Thúc (70%)",
                "Điểm HP (10)", "GPA Hệ 4", "Điểm Chữ", "Kết Quả"
        };
        portalTableModel = new DefaultTableModel(portalCols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        tblPortalGrades = new JTable(portalTableModel);
        tblPortalGrades.setRowHeight(30);
        tblPortalGrades.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        tblPortalGrades.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        tblPortalGrades.getTableHeader().setBackground(new Color(240, 242, 245));

        DefaultTableCellRenderer centerR = new DefaultTableCellRenderer();
        centerR.setHorizontalAlignment(JLabel.CENTER);
        for (int c = 0; c < portalCols.length; c++) {
            if (c != 2) {
                tblPortalGrades.getColumnModel().getColumn(c).setCellRenderer(centerR);
            }
        }

        // Color renderer for Kết Quả (Col 10)
        tblPortalGrades.getColumnModel().getColumn(10).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int col) {
                Component comp = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, col);
                setHorizontalAlignment(JLabel.CENTER);
                String val = value != null ? value.toString() : "";
                if (!isSelected) {
                    if (val.equalsIgnoreCase("ĐẠT")) {
                        setForeground(new Color(40, 167, 69));
                        setFont(getFont().deriveFont(Font.BOLD));
                    } else {
                        setForeground(new Color(220, 53, 69));
                        setFont(getFont().deriveFont(Font.BOLD));
                    }
                }
                return comp;
            }
        });

        tblPortalGrades.getColumnModel().getColumn(0).setPreferredWidth(45);
        tblPortalGrades.getColumnModel().getColumn(1).setPreferredWidth(100);
        tblPortalGrades.getColumnModel().getColumn(2).setPreferredWidth(250);
        tblPortalGrades.getColumnModel().getColumn(3).setPreferredWidth(65);
        tblPortalGrades.getColumnModel().getColumn(4).setPreferredWidth(110);
        tblPortalGrades.getColumnModel().getColumn(5).setPreferredWidth(110);
        tblPortalGrades.getColumnModel().getColumn(6).setPreferredWidth(115);
        tblPortalGrades.getColumnModel().getColumn(7).setPreferredWidth(95);
        tblPortalGrades.getColumnModel().getColumn(8).setPreferredWidth(80);
        tblPortalGrades.getColumnModel().getColumn(9).setPreferredWidth(75);
        tblPortalGrades.getColumnModel().getColumn(10).setPreferredWidth(90);

        JScrollPane scroll = new JScrollPane(tblPortalGrades);
        scroll.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createEtchedBorder(),
                " Bảng Điểm Kết Quả Học Tập Tín Chỉ Sinh Viên ",
                TitledBorder.LEFT, TitledBorder.TOP,
                new Font("Segoe UI", Font.BOLD, 13), PTIT_RED
        ));
        panel.add(scroll, BorderLayout.CENTER);

        // 3. South Action Bar
        JPanel southBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        southBar.setBackground(Color.WHITE);
        southBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(225, 225, 225)),
                BorderFactory.createEmptyBorder(4, 10, 4, 10)
        ));

        JButton btnPortalRegisterCredits = new JButton("Đăng Ký Tín Chỉ HK Tới");
        btnPortalRegisterCredits.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnPortalRegisterCredits.setBackground(PTIT_RED);
        btnPortalRegisterCredits.setForeground(Color.WHITE);
        btnPortalRegisterCredits.addActionListener(e -> openCreditRegistrationDialog());

        JButton btnPortalMaterial = new JButton("Tải Đề Cương Ôn Tập (RUDP Stream)");
        btnPortalMaterial.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnPortalMaterial.setBackground(new Color(0, 123, 255));
        btnPortalMaterial.setForeground(Color.WHITE);
        btnPortalMaterial.addActionListener(e -> openChunkedMaterialDownloadDialog());

        JButton btnPortalAppeal = new JButton("Gửi Đơn Phúc Khảo Điểm");
        btnPortalAppeal.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnPortalAppeal.setBackground(new Color(230, 126, 34));
        btnPortalAppeal.setForeground(Color.WHITE);
        btnPortalAppeal.addActionListener(e -> openGradeAppealDialog());

        JButton btnPortalGpaSim = new JButton("Giả Lập GPA Mục Tiêu");
        btnPortalGpaSim.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnPortalGpaSim.setBackground(new Color(111, 66, 193));
        btnPortalGpaSim.setForeground(Color.WHITE);
        btnPortalGpaSim.addActionListener(e -> {
            if (currentPortalTranscript != null) {
                openGpaSimulatorForTranscript(currentPortalTranscript);
            }
        });

        JButton btnPortalExport = new JButton("Xuất Phiếu Báo Điểm (Excel)");
        btnPortalExport.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnPortalExport.setBackground(new Color(40, 167, 69));
        btnPortalExport.setForeground(Color.WHITE);
        btnPortalExport.addActionListener(e -> exportPortalTranscript());

        southBar.add(btnPortalRegisterCredits);
        southBar.add(btnPortalMaterial);
        southBar.add(btnPortalAppeal);
        southBar.add(btnPortalGpaSim);
        southBar.add(btnPortalExport);
        panel.add(southBar, BorderLayout.SOUTH);

        return panel;
    }

    private void openTeacherAppealsDialog() {
        if (client == null) {
            JOptionPane.showMessageDialog(this, "Chưa kết nối máy chủ!", "Lỗi", JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (currentRole == UserRole.STUDENT) {
            JOptionPane.showMessageDialog(this, "Chức năng Hội Đồng Xét Duyệt Phúc Khảo chỉ dành cho Giảng viên hoặc Quản trị viên!", "Từ Chối Truy Cập", JOptionPane.WARNING_MESSAGE);
            return;
        }

        JDialog dlg = new JDialog(this, "HỘI ĐỒNG XÉT DUYỆT ĐƠN PHÚC KHẢO ĐIỂM HỌC PHẦN (2 CHIỀU RUDP)", true);
        dlg.setSize(920, 520);
        dlg.setLocationRelativeTo(this);
        dlg.setLayout(new BorderLayout(10, 10));

        JPanel head = new JPanel(new GridLayout(2, 1));
        head.setBackground(PTIT_RED);
        head.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));
        JLabel lblT = new JLabel("HỘI ĐỒNG XÉT DUYỆT ĐƠN PHÚC KHẢO ĐIỂM TÍN CHỈ - PTIT");
        lblT.setFont(new Font("Segoe UI", Font.BOLD, 15));
        lblT.setForeground(Color.WHITE);
        JLabel lblS = new JLabel("Phê duyệt nâng điểm hoặc giữ nguyên điểm — Tự động đồng bộ CSDL & phát UDP Server-Push xuống Cổng Sinh Viên");
        lblS.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lblS.setForeground(new Color(255, 230, 230));
        head.add(lblT);
        head.add(lblS);
        dlg.add(head, BorderLayout.NORTH);

        String[] cols = {"Mã Đơn", "Mã SV", "Mã Môn", "Lý Do Sinh Viên Gửi", "Trạng Thái", "Phản Hồi Hội Đồng Giảng Viên", "Thời Gian"};
        DefaultTableModel model = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable table = new JTable(model);
        table.setRowHeight(28);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));

        Runnable reloadAppeals = () -> {
            try {
                List<GradeAppeal> appeals = client.getGradeAppeals();
                model.setRowCount(0);
                for (GradeAppeal a : appeals) {
                    model.addRow(new Object[]{
                            a.getAppealId(),
                            a.getStudentId(),
                            a.getCourseCode(),
                            a.getReason(),
                            a.getStatus(),
                            a.getTeacherNote() != null ? a.getTeacherNote() : "",
                            a.getTimestamp()
                    });
                }
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, "Lỗi tải danh sách phúc khảo: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        };
        reloadAppeals.run();

        dlg.add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));

        JButton btnApprove = new JButton("Phê Duyệt & Cập Nhật Điểm Mới");
        btnApprove.setBackground(new Color(40, 167, 69));
        btnApprove.setForeground(Color.WHITE);
        btnApprove.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnApprove.addActionListener(e -> {
            int r = table.getSelectedRow();
            if (r < 0) r = 0;
            if (model.getRowCount() == 0) return;
            int id = (int) model.getValueAt(r, 0);
            String sv = String.valueOf(model.getValueAt(r, 1));
            String mh = String.valueOf(model.getValueAt(r, 2));

            JPanel p = new JPanel(new GridLayout(4, 2, 8, 8));
            p.add(new JLabel("Đơn phúc khảo:"));
            p.add(new JLabel("#" + id + " - SV: " + sv + " (Môn " + mh + ")"));
            JTextField tfProc = new JTextField("8.5");
            JTextField tfExam = new JTextField("8.5");
            JTextField tfNote = new JTextField("Hội đồng chấm phúc khảo thống nhất điều chỉnh điểm bài thi.");
            p.add(new JLabel("Điểm Quá trình mới (30%):"));
            p.add(tfProc);
            p.add(new JLabel("Điểm Thi kết thúc mới (70%):"));
            p.add(tfExam);
            p.add(new JLabel("Kết luận của Hội đồng:"));
            p.add(tfNote);

            if (JOptionPane.showConfirmDialog(dlg, p, "Phê Duyệt Phúc Khảo & Cập Nhật Điểm", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                try {
                    double pScore = InputValidator.parseAndValidateScore(tfProc.getText(), "Điểm Quá trình mới");
                    double eScore = InputValidator.parseAndValidateScore(tfExam.getText(), "Điểm Thi mới");
                    client.resolveGradeAppeal(id, true, pScore, eScore, tfNote.getText().trim());
                    JOptionPane.showMessageDialog(dlg, "Đã phê duyệt đơn phúc khảo #" + id + " và cập nhật điểm mới cho " + sv + "!", "Đã Phê Duyệt Phúc Khảo", JOptionPane.INFORMATION_MESSAGE);
                    reloadAppeals.run();
                    loadAllStudents();
                    loadStudentPortal(sv);
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(dlg, "Lỗi duyệt đơn: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        JButton btnReject = new JButton("Từ Chối (Giữ Nguyên Điểm)");
        btnReject.setBackground(PTIT_RED);
        btnReject.setForeground(Color.WHITE);
        btnReject.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnReject.addActionListener(e -> {
            int r = table.getSelectedRow();
            if (r < 0) r = 0;
            if (model.getRowCount() == 0) return;
            int id = (int) model.getValueAt(r, 0);
            String sv = String.valueOf(model.getValueAt(r, 1));
            String note = JOptionPane.showInputDialog(dlg, "Nhập kết luận từ chối phúc khảo (Giữ nguyên điểm cũ):",
                    "Hội đồng đã chấm lại bài thi, kết quả tổng điểm không thay đổi so với điểm đã công bố.");
            if (note != null && !note.trim().isEmpty()) {
                try {
                    client.resolveGradeAppeal(id, false, 0, 0, note.trim());
                    JOptionPane.showMessageDialog(dlg, "Đã từ chối đơn phúc khảo #" + id + " (Giữ nguyên điểm đã công bố)!", "Đã Từ Chối Phúc Khảo", JOptionPane.INFORMATION_MESSAGE);
                    reloadAppeals.run();
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(dlg, "Lỗi từ chối đơn: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        JButton btnReload = new JButton("Làm Mới Danh Sách");
        btnReload.addActionListener(e -> reloadAppeals.run());

        JButton btnClose = new JButton("Đóng");
        btnClose.addActionListener(e -> dlg.dispose());

        south.add(btnApprove);
        south.add(btnReject);
        south.add(btnReload);
        south.add(btnClose);
        dlg.add(south, BorderLayout.SOUTH);

        dlg.setVisible(true);
    }

    private void openCreditRegistrationDialog() {
        if (client == null) {
            JOptionPane.showMessageDialog(this, "Chưa kết nối máy chủ!", "Lỗi", JOptionPane.ERROR_MESSAGE);
            return;
        }
        String maSv = (txtPortalSearchMaSV != null && !txtPortalSearchMaSV.getText().trim().isEmpty())
                ? txtPortalSearchMaSV.getText().trim().toUpperCase() : "SV001";
        StudentTranscript t = currentPortalTranscript;
        double gpa4 = (t != null) ? t.getCumulativeGpa4() : 3.2;
        boolean isWarning = gpa4 < 2.0;
        int maxCredits = isWarning ? 14 : 22;

        JDialog dlg = new JDialog(this, "CỔNG ĐĂNG KÝ TÍN CHỈ HỌC KỲ MỚI - SINH VIÊN " + maSv, true);
        dlg.setSize(780, 520);
        dlg.setLocationRelativeTo(this);
        dlg.setLayout(new BorderLayout(10, 10));

        JPanel head = new JPanel(new GridLayout(2, 1));
        head.setBackground(PTIT_RED);
        head.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));
        JLabel lblT = new JLabel("ĐĂNG KÝ HỌC PHẦN TÍN CHỈ HỌC KỲ TIẾP THEO (KIỂM RÀNG BUỘC QUY CHẾ)");
        lblT.setFont(new Font("Segoe UI", Font.BOLD, 15));
        lblT.setForeground(Color.WHITE);
        String standingText = isWarning
                ? String.format("Diện Cảnh Báo Học Vụ (CPA %.2f < 2.00) -> Giới hạn tối đa: 14 Tín Chỉ / Học kỳ", gpa4)
                : String.format("Học Lực Bình Thường (CPA %.2f >= 2.00) -> Giới hạn tối đa: 22 Tín Chỉ / Học kỳ", gpa4);
        JLabel lblS = new JLabel("Sinh viên: " + maSv + " | " + standingText);
        lblS.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblS.setForeground(new Color(255, 235, 180));
        head.add(lblT);
        head.add(lblS);
        dlg.add(head, BorderLayout.NORTH);

        String[][] catalog = {
                {"INT1401", "Hệ Phân Tán & Điện Toán Đám Mây", "3", "Học phần bắt buộc kỳ tới"},
                {"INT1402", "An Toàn Mạng Nâng Cao & Mật Mã Học", "3", "Học phần bắt buộc kỳ tới"},
                {"INT1403", "Trí Tuệ Nhân Tạo & Học Sâu (Deep Learning)", "4", "Học phần chuyên ngành"},
                {"INT1404", "Phát Triển Ứng Dụng Web & Microservices", "3", "Học phần chuyên ngành"},
                {"INT1405", "Kiểm Thử & Đảm Bảo Chất Lượng Phần Mềm", "3", "Học phần tự chọn"},
                {"INT1406", "Thực Tập Chuyên Sâu Doanh Nghiệp", "4", "Học phần đồ án / thực tập"},
                {"INT1407", "Quản Trị Dự Án Công Nghệ Thông Tin", "3", "Học phần tự chọn"}
        };

        String[] cols = {"Chọn Đăng Ký", "Mã Học Phần", "Tên Học Phần", "Số Tín Chỉ", "Phân Loại / Gợi Ý Học Vụ"};
        DefaultTableModel model = new DefaultTableModel(cols, 0) {
            @Override
            public Class<?> getColumnClass(int columnIndex) {
                return columnIndex == 0 ? Boolean.class : String.class;
            }

            @Override
            public boolean isCellEditable(int row, int column) {
                return column == 0;
            }
        };

        if (t != null && t.getGrades() != null) {
            for (CourseGrade g : t.getGrades()) {
                if (!g.isPassed()) {
                    model.addRow(new Object[]{true, g.getCourseCode(), g.getCourseName() + " (Học lại)", String.valueOf(g.getCredits()), "BẮT BUỘC HỌC LẠI (Điểm F)"});
                } else if ("D".equalsIgnoreCase(g.getLetterGrade()) || "D+".equalsIgnoreCase(g.getLetterGrade())) {
                    model.addRow(new Object[]{false, g.getCourseCode(), g.getCourseName() + " (Học cải thiện)", String.valueOf(g.getCredits()), "GỢI Ý HỌC CẢI THIỆN GPA (Điểm D/D+)"});
                }
            }
        }

        for (int i = 0; i < catalog.length; i++) {
            boolean defaultChecked = (i < 3);
            model.addRow(new Object[]{defaultChecked, catalog[i][0], catalog[i][1], catalog[i][2], catalog[i][3]});
        }

        JTable table = new JTable(model);
        table.setRowHeight(28);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));

        JLabel lblSummary = new JLabel();
        lblSummary.setFont(new Font("Segoe UI", Font.BOLD, 13));
        lblSummary.setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 14));

        Runnable updateSummary = () -> {
            int totalTc = 0;
            int count = 0;
            for (int r = 0; r < model.getRowCount(); r++) {
                Boolean checked = (Boolean) model.getValueAt(r, 0);
                if (Boolean.TRUE.equals(checked)) {
                    totalTc += Integer.parseInt(String.valueOf(model.getValueAt(r, 3)));
                    count++;
                }
            }
            long tuition = totalTc * 650_000L;
            lblSummary.setText(String.format("● Đã chọn: %d môn  |  Tổng số tín chỉ: %d / %d TC tối đa  |  Học phí dự kiến: %,d VNĐ",
                    count, totalTc, maxCredits, tuition));
            if (totalTc > maxCredits) {
                lblSummary.setForeground(PTIT_RED);
            } else {
                lblSummary.setForeground(new Color(0, 120, 50));
            }
        };
        updateSummary.run();
        model.addTableModelListener(e -> updateSummary.run());

        JPanel center = new JPanel(new BorderLayout(6, 6));
        center.setBorder(BorderFactory.createEmptyBorder(8, 12, 4, 12));
        center.add(new JScrollPane(table), BorderLayout.CENTER);
        center.add(lblSummary, BorderLayout.SOUTH);
        dlg.add(center, BorderLayout.CENTER);

        JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        JButton btnSubmit = new JButton("Xác Nhận Đăng Ký Tín Chỉ (RUDP)");
        btnSubmit.setBackground(PTIT_RED);
        btnSubmit.setForeground(Color.WHITE);
        btnSubmit.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnSubmit.addActionListener(e -> {
            int totalTc = 0;
            List<String> selected = new ArrayList<>();
            for (int r = 0; r < model.getRowCount(); r++) {
                if (Boolean.TRUE.equals(model.getValueAt(r, 0))) {
                    int tc = Integer.parseInt(String.valueOf(model.getValueAt(r, 3)));
                    totalTc += tc;
                    selected.add(model.getValueAt(r, 1) + " (" + tc + " TC)");
                }
            }
            try {
                String resp = client.registerSemesterCredits(maSv, totalTc, String.join(", ", selected));
                JOptionPane.showMessageDialog(dlg, resp, "Đăng Ký Tín Chỉ Thành Công", JOptionPane.INFORMATION_MESSAGE);
                dlg.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, "Từ chối đăng ký tín chỉ:\n" + ex.getMessage(), "Vi Phạm Quy Chế Tín Chỉ", JOptionPane.ERROR_MESSAGE);
            }
        });

        JButton btnClose = new JButton("Đóng");
        btnClose.addActionListener(e -> dlg.dispose());
        south.add(btnSubmit);
        south.add(btnClose);
        dlg.add(south, BorderLayout.SOUTH);

        dlg.setVisible(true);
    }

    private void openUploadCourseMaterialDialog() {
        if (client == null) {
            JOptionPane.showMessageDialog(this, "Chưa kết nối máy chủ!", "Lỗi", JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (currentRole == UserRole.STUDENT) {
            JOptionPane.showMessageDialog(this, "Chỉ Giảng viên hoặc Quản trị viên mới có quyền cập nhật Đề cương học phần!", "Từ Chối Truy Cập", JOptionPane.WARNING_MESSAGE);
            return;
        }

        JDialog dlg = new JDialog(this, "CẬP NHẬT & PHÁT HÀNH ĐỀ CƯƠNG ÔN TẬP HỌC PHẦN QUA RUDP", true);
        dlg.setSize(720, 500);
        dlg.setLocationRelativeTo(this);
        dlg.setLayout(new BorderLayout(10, 10));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        top.setBackground(Color.WHITE);
        top.add(new JLabel("Chọn Học Phần Cập Nhật Đề Cương:"));
        JComboBox<String> cbCourse = new JComboBox<>(new String[]{
                "INT1339 - Lập Trình Mạng",
                "INT1340 - Mã Hóa & An Toàn Thông Tin",
                "INT1310 - Cơ Sở Dữ Liệu SQL",
                "INT1306 - Cấu Trúc Dữ Liệu & Giải Thuật",
                "INT1332 - Kiến Trúc Máy Tính"
        });
        cbCourse.setFont(new Font("Segoe UI", Font.BOLD, 12));
        top.add(cbCourse);

        JTextArea txtEditor = new JTextArea();
        txtEditor.setFont(new Font("Consolas", Font.PLAIN, 13));
        txtEditor.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

        Runnable loadCurrentSyllabus = () -> {
            String item = (String) cbCourse.getSelectedItem();
            String code = item != null ? item.split(" - ")[0].trim() : "INT1339";
            try {
                txtEditor.setText(client.downloadCourseMaterialChunked(code, null));
                txtEditor.setCaretPosition(0);
            } catch (Exception ex) {
                txtEditor.setText("Đề cương học phần " + code + ":\n- Nội dung ôn tập trọng tâm...");
            }
        };
        loadCurrentSyllabus.run();
        cbCourse.addActionListener(e -> loadCurrentSyllabus.run());

        dlg.add(top, BorderLayout.NORTH);
        dlg.add(new JScrollPane(txtEditor), BorderLayout.CENTER);

        JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        JButton btnPublish = new JButton("Phát Hành Đề Cương Lên Server (Ký SHA-256 & UDP Push)");
        btnPublish.setBackground(PTIT_RED);
        btnPublish.setForeground(Color.WHITE);
        btnPublish.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnPublish.addActionListener(e -> {
            String item = (String) cbCourse.getSelectedItem();
            String code = item != null ? item.split(" - ")[0].trim() : "INT1339";
            String content = txtEditor.getText().trim();
            if (content.isEmpty()) {
                JOptionPane.showMessageDialog(dlg, "Nội dung đề cương không được để trống!", "Cảnh báo", JOptionPane.WARNING_MESSAGE);
                return;
            }
            try {
                String msg = client.uploadCourseMaterial(code, content);
                JOptionPane.showMessageDialog(dlg, msg + "\nSinh viên có thể tải ngay đề cương mới qua luồng RUDP Chunked Stream!",
                        "Phát Hành Đề Cương Thành Công", JOptionPane.INFORMATION_MESSAGE);
                dlg.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, "Lỗi cập nhật đề cương: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        });
        JButton btnClose = new JButton("Đóng");
        btnClose.addActionListener(e -> dlg.dispose());
        south.add(btnPublish);
        south.add(btnClose);
        dlg.add(south, BorderLayout.SOUTH);

        dlg.setVisible(true);
    }

    private void openGradeAppealDialog() {
        if (client == null) {
            JOptionPane.showMessageDialog(this, "Chưa kết nối máy chủ!", "Lỗi", JOptionPane.ERROR_MESSAGE);
            return;
        }
        String maSv = (txtPortalSearchMaSV != null && !txtPortalSearchMaSV.getText().trim().isEmpty())
                ? txtPortalSearchMaSV.getText().trim().toUpperCase() : "SV001";

        JPanel p = new JPanel(new GridLayout(3, 2, 8, 8));
        JComboBox<String> cbCourse = new JComboBox<>(new String[]{
                "INT1339 - Lập Trình Mạng",
                "INT1340 - Mã Hóa & An Toàn Thông Tin",
                "INT1310 - Cơ Sở Dữ Liệu SQL",
                "INT1306 - Cấu Trúc Dữ Liệu & Giải Thuật",
                "INT1332 - Kiến Trúc Máy Tính"
        });
        int selectedRow = tblPortalGrades != null ? tblPortalGrades.getSelectedRow() : -1;
        if (selectedRow >= 0 && selectedRow < cbCourse.getItemCount()) {
            cbCourse.setSelectedIndex(selectedRow);
        }
        JTextField tfReason = new JTextField("Em xin phúc khảo lại bài thi kết thúc học phần môn học này.");

        p.add(new JLabel("Mã Sinh Viên:"));
        p.add(new JLabel(maSv + " (" + (lblPortalHoTen != null ? lblPortalHoTen.getText() : "") + ")"));
        p.add(new JLabel("Chọn Học Phần Phúc Khảo:"));
        p.add(cbCourse);
        p.add(new JLabel("Lý Do Phúc Khảo:"));
        p.add(tfReason);

        if (JOptionPane.showConfirmDialog(this, p, "GỬI ĐƠN PHÚC KHẢO ĐIỂM HỌC PHẦN (RUDP REAL-TIME)",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            String item = (String) cbCourse.getSelectedItem();
            String courseCode = item != null ? item.split(" - ")[0].trim() : "INT1339";
            String reason = tfReason.getText().trim();
            if (reason.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Vui lòng nhập lý do phúc khảo!", "Cảnh báo", JOptionPane.WARNING_MESSAGE);
                return;
            }
            try {
                String respMsg = client.submitGradeAppeal(maSv, courseCode, reason);
                JOptionPane.showMessageDialog(this, respMsg, "Đã Gửi Đơn Phúc Khảo", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Lỗi gửi đơn phúc khảo: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void openChunkedMaterialDownloadDialog() {
        if (client == null) {
            JOptionPane.showMessageDialog(this, "Chưa kết nối máy chủ!", "Lỗi", JOptionPane.ERROR_MESSAGE);
            return;
        }
        String courseCode = "INT1339";
        int selectedRow = tblPortalGrades != null ? tblPortalGrades.getSelectedRow() : -1;
        if (selectedRow >= 0 && portalTableModel != null) {
            courseCode = String.valueOf(portalTableModel.getValueAt(selectedRow, 1));
        }

        JDialog dlg = new JDialog(this, "TRUYỀN TỆP ĐỀ CƯƠNG HỌC PHẦN PHÂN MẢNH QUA RUDP - MÔN " + courseCode, true);
        dlg.setSize(740, 520);
        dlg.setLocationRelativeTo(this);
        dlg.setLayout(new BorderLayout(10, 10));

        JPanel top = new JPanel(new BorderLayout(8, 6));
        top.setBorder(BorderFactory.createEmptyBorder(10, 14, 6, 14));
        JLabel lblInfo = new JLabel("Đang tải các mảnh gói tin RUDP (Chunk Streaming) & Kiểm tra mã băm SHA-256...");
        lblInfo.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblInfo.setForeground(PTIT_RED);

        JProgressBar progressBar = new JProgressBar(0, 100);
        progressBar.setStringPainted(true);
        progressBar.setFont(new Font("Segoe UI", Font.BOLD, 12));

        top.add(lblInfo, BorderLayout.NORTH);
        top.add(progressBar, BorderLayout.SOUTH);
        dlg.add(top, BorderLayout.NORTH);

        JTextArea txtContent = new JTextArea();
        txtContent.setEditable(false);
        txtContent.setFont(new Font("Consolas", Font.PLAIN, 13));
        txtContent.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        dlg.add(new JScrollPane(txtContent), BorderLayout.CENTER);

        JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        JButton btnSaveFile = new JButton("Lưu Tệp Đề Cương (.txt)");
        btnSaveFile.setBackground(new Color(40, 167, 69));
        btnSaveFile.setForeground(Color.WHITE);
        btnSaveFile.setFont(new Font("Segoe UI", Font.BOLD, 12));
        final String targetCourse = courseCode;
        btnSaveFile.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setSelectedFile(new File("DeCuong_" + targetCourse + "_PTIT.txt"));
            if (fc.showSaveDialog(dlg) == JFileChooser.APPROVE_OPTION) {
                try (java.io.PrintWriter pw = new java.io.PrintWriter(fc.getSelectedFile(), java.nio.charset.StandardCharsets.UTF_8)) {
                    pw.write(txtContent.getText());
                    JOptionPane.showMessageDialog(dlg, "Đã lưu đề cương học phần tại:\n" + fc.getSelectedFile().getAbsolutePath());
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(dlg, "Lỗi lưu tệp: " + ex.getMessage());
                }
            }
        });
        JButton btnClose = new JButton("Đóng");
        btnClose.addActionListener(e -> dlg.dispose());
        south.add(btnSaveFile);
        south.add(btnClose);
        dlg.add(south, BorderLayout.SOUTH);

        new SwingWorker<String, int[]>() {
            private String verifiedSha256 = "";

            @Override
            protected String doInBackground() throws Exception {
                return client.downloadCourseMaterialChunked(targetCourse, (chunkIdx, totalChunks, sha256) -> {
                    verifiedSha256 = sha256;
                    publish(new int[]{chunkIdx, totalChunks});
                });
            }

            @Override
            protected void process(List<int[]> chunks) {
                int[] last = chunks.get(chunks.size() - 1);
                int pct = (int) Math.round((last[0] * 100.0) / Math.max(1, last[1]));
                progressBar.setValue(pct);
                progressBar.setString(String.format("Đã nhận mảnh RUDP %d / %d (%d%%)", last[0], last[1], pct));
            }

            @Override
            protected void done() {
                try {
                    String content = get();
                    progressBar.setValue(100);
                    progressBar.setString("100% - Đã ghép đủ mảnh RUDP & Xác thực SHA-256 Checksum THÀNH CÔNG!");
                    lblInfo.setText("● Toàn vẹn tệp SHA-256: " + verifiedSha256);
                    lblInfo.setForeground(new Color(40, 167, 69));
                    txtContent.setText(content);
                    txtContent.setCaretPosition(0);
                } catch (Exception ex) {
                    lblInfo.setText("Lỗi truyền tệp RUDP: " + ex.getMessage());
                    txtContent.setText("Không thể tải đề cương: " + ex.getMessage());
                }
            }
        }.execute();

        dlg.setVisible(true);
    }

    private JPanel createKpiCard(String title, JLabel valueLabel, Color accentColor) {
        JPanel card = new JPanel(new BorderLayout(2, 2));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(3, 0, 0, 0, accentColor),
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(new Color(228, 230, 235)),
                        BorderFactory.createEmptyBorder(4, 6, 4, 6)
                )
        ));

        JLabel lblTitle = new JLabel(title, SwingConstants.CENTER);
        lblTitle.setFont(new Font("Segoe UI", Font.BOLD, 10));
        lblTitle.setForeground(new Color(110, 115, 125));

        valueLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        valueLabel.setForeground(accentColor);

        card.add(lblTitle, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    public void loadStudentPortal(String maSv) {
        if (client == null || maSv == null || maSv.trim().isEmpty()) return;
        if (currentUserAccount == null || client.getSessionToken() == null) {
            clearPortalToUnauthenticatedState("[CHƯA ĐĂNG NHẬP — VUI LÒNG ĐĂNG NHẬP]");
            return;
        }
        final String targetMaSv = maSv.trim().toUpperCase();
        new SwingWorker<StudentTranscript, Void>() {
            @Override
            protected StudentTranscript doInBackground() throws Exception {
                return client.getDetailedTranscript(targetMaSv);
            }
            @Override
            protected void done() {
                try {
                    StudentTranscript t = get();
                    currentPortalTranscript = t;
                    updateStudentPortalUI(t);
                } catch (Exception ex) {
                    currentPortalTranscript = null;
                    if (portalTableModel != null) portalTableModel.setRowCount(0);
                    String errMsg = ex.getMessage() != null ? ex.getMessage() : "";
                    if (errMsg.contains("Hết thời gian chờ") || errMsg.contains("Timeout")) {
                        handleServerStoppedFreeze();
                        return;
                    }
                    if (errMsg.contains("Không tìm thấy sinh viên")) {
                        if (lblPortalHoTen != null) lblPortalHoTen.setText("[KHÔNG TÌM THẤY MÃ SV: " + targetMaSv + "]");
                        if (lblPortalRank != null) lblPortalRank.setText("Không tồn tại");
                    } else if (errMsg.contains("YÊU CẦU ĐĂNG NHẬP")) {
                        clearPortalToUnauthenticatedState("[CHƯA ĐĂNG NHẬP — VUI LÒNG ĐĂNG NHẬP]");
                        return;
                    } else if (errMsg.contains("QUYỀN RIÊNG TƯ")) {
                        if (lblPortalHoTen != null) lblPortalHoTen.setText("[TỪ CHỐI: CHỈ XEM HỒ SƠ CÁ NHÂN]");
                        if (lblPortalRank != null) lblPortalRank.setText("Đã chặn IDOR");
                        JOptionPane.showMessageDialog(ClientGUI.this, errMsg, "Bảo Vệ Quyền Riêng Tư Sinh Viên", JOptionPane.WARNING_MESSAGE);
                    } else if (errMsg.contains("CHƯA MỞ KHÓA BẢO MẬT DES")) {
                        if (lblPortalHoTen != null) lblPortalHoTen.setText("[CHỜ MỞ KHÓA DES TRÊN SERVER]");
                        if (lblPortalRank != null) lblPortalRank.setText("[ĐANG KHÓA DES]");
                    } else {
                        if (lblPortalHoTen != null) lblPortalHoTen.setText("[ĐÃ KHÓA: SAI KHÓA GIẢI MÃ]");
                        if (lblPortalRank != null) lblPortalRank.setText("[SAI KHÓA DES]");
                    }
                    if (lblPortalCredits != null) lblPortalCredits.setText("---");
                    if (lblPortalGpa10 != null) lblPortalGpa10.setText("---");
                    if (lblPortalGpa4 != null) lblPortalGpa4.setText("---");
                }
            }
        }.execute();
    }

    private void updateStudentPortalUI(StudentTranscript t) {
        if (t == null) return;
        if (lblPortalHoTen != null) lblPortalHoTen.setText(t.getFullName());
        if (lblPortalMaSV != null) lblPortalMaSV.setText(t.getStudentId());
        if (lblPortalLop != null) lblPortalLop.setText(t.getClassName() != null ? t.getClassName() : "D21CQCN01-N");
        if (lblPortalKhoa != null) lblPortalKhoa.setText(t.getFaculty() != null ? t.getFaculty() : "Công nghệ Thông tin 1");
        if (lblPortalCredits != null) lblPortalCredits.setText(t.getTotalCredits() + " / 132 TC");
        if (lblPortalGpa10 != null) lblPortalGpa10.setText(String.format("%.2f / 10.0", t.getCumulativeGpa10()));
        if (lblPortalGpa4 != null) lblPortalGpa4.setText(String.format("%.2f / 4.00", t.getCumulativeGpa4()));
        if (lblPortalRank != null) lblPortalRank.setText(t.getAcademicRank() != null ? t.getAcademicRank() : "Khá");
        if (txtPortalSearchMaSV != null && !txtPortalSearchMaSV.getText().equalsIgnoreCase(t.getStudentId())) {
            txtPortalSearchMaSV.setText(t.getStudentId());
        }

        if (portalTableModel != null) {
            portalTableModel.setRowCount(0);
            int stt = 1;
            for (CourseGrade g : t.getGrades()) {
                portalTableModel.addRow(new Object[]{
                        stt++,
                        g.getCourseCode(),
                        g.getCourseName(),
                        g.getCredits(),
                        String.format("%.2f", g.getAttendanceScore()),
                        String.format("%.2f", g.getMidtermScore()),
                        String.format("%.2f", g.getFinalScore()),
                        String.format("%.2f", g.getTotalScore()),
                        String.format("%.2f", g.getGpa4()),
                        g.getLetterGrade(),
                        g.isPassed() ? "ĐẠT" : "HỌC LẠI"
                });
            }
        }
    }

    private void exportPortalTranscript() {
        if (currentPortalTranscript == null) {
            JOptionPane.showMessageDialog(this, "Chưa có dữ liệu bảng điểm để xuất!", "Thông Báo", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle("Lưu Phiếu Báo Điểm Cá Nhân");
            chooser.setSelectedFile(new File("PhieuDiem_" + currentPortalTranscript.getStudentId() + ".xlsx"));
            if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                File file = chooser.getSelectedFile();
                if (!file.getAbsolutePath().endsWith(".xlsx")) {
                    file = new File(file.getAbsolutePath() + ".xlsx");
                }
                ExcelExporter.exportTranscriptToExcel(currentPortalTranscript, file);
                JOptionPane.showMessageDialog(this, "Đã xuất phiếu điểm thành công:\n" + file.getAbsolutePath(), "Thành Công", JOptionPane.INFORMATION_MESSAGE);
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Lỗi xuất phiếu điểm: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openGpaSimulatorForTranscript(StudentTranscript t) {
        if (t == null) return;
        JDialog simDialog = new JDialog(this, "BỘ GIẢ LẬP ĐIỂM GPA SIMULATOR - " + t.getFullName(), true);
        simDialog.setSize(640, 430);
        simDialog.setLocationRelativeTo(this);
        simDialog.setLayout(new BorderLayout(10, 10));

        JPanel head = new JPanel(new GridLayout(2, 1));
        head.setBackground(PTIT_RED);
        head.setBorder(BorderFactory.createEmptyBorder(10, 15, 10, 15));
        JLabel lblT = new JLabel("BỘ GIẢ LẬP ĐIỂM GPA & DỰ ĐOÁN HỌC LỰC MỤC TIÊU");
        lblT.setFont(new Font("Segoe UI", Font.BOLD, 15));
        lblT.setForeground(Color.WHITE);
        JLabel lblSub = new JLabel("Sinh viên: " + t.getFullName() + " (" + t.getStudentId() + ") | CPA Hệ 4: " + String.format("%.2f", t.getCumulativeGpa4()));
        lblSub.setForeground(new Color(255, 230, 230));
        head.add(lblT);
        head.add(lblSub);
        simDialog.add(head, BorderLayout.NORTH);

        JPanel body = new JPanel(new GridBagLayout());
        body.setBorder(BorderFactory.createEmptyBorder(15, 20, 15, 20));
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(8, 10, 8, 10);
        g.fill = GridBagConstraints.HORIZONTAL;

        g.gridx = 0; g.gridy = 0;
        body.add(new JLabel("Mục tiêu xếp loại:"), g);
        g.gridx = 1; g.gridy = 0;
        JComboBox<String> cbTarget = new JComboBox<>(new String[]{"Xuất sắc (CPA >= 3.6)", "Giỏi (CPA >= 3.2)", "Khá (CPA >= 2.5)"});
        body.add(cbTarget, g);

        g.gridx = 0; g.gridy = 1;
        body.add(new JLabel("Số tín chỉ kỳ tới:"), g);
        g.gridx = 1; g.gridy = 1;
        JTextField txtCredits = new JTextField("15", 10);
        body.add(txtCredits, g);

        JTextArea txtAdvice = new JTextArea(4, 30);
        txtAdvice.setEditable(false);
        txtAdvice.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        txtAdvice.setBackground(new Color(245, 248, 255));
        txtAdvice.setBorder(BorderFactory.createTitledBorder("Kết Quả Dự Đoán Lộ Trình"));
        txtAdvice.setText("Nhấn nút 'Tính Toán Lộ Trình' bên dưới để nhận kết quả phân tích.");

        g.gridx = 0; g.gridy = 2; g.gridwidth = 2;
        body.add(txtAdvice, g);
        simDialog.add(body, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        JButton btnCalc = new JButton("Tính Toán Lộ Trình");
        btnCalc.setBackground(PTIT_RED);
        btnCalc.setForeground(Color.WHITE);
        btnCalc.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnCalc.addActionListener(e -> {
            String target = (String) cbTarget.getSelectedItem();
            double targetScore = target.contains("3.6") ? 3.6 : (target.contains("3.2") ? 3.2 : 2.5);
            double baseGpa = t.getCumulativeGpa4();
            int curCredits = Math.max(3, t.getRegisteredCredits());
            int nextCredits = 15;
            try {
                nextCredits = Math.max(1, Integer.parseInt(txtCredits.getText().trim()));
            } catch (Exception ignored) {}
            if (baseGpa >= targetScore) {
                txtAdvice.setText("Chúc mừng! CPA hiện tại (" + String.format("%.2f", baseGpa) + ") đã đạt mức mục tiêu (" + target + ").\nHãy duy trì phong độ tối thiểu " + String.format("%.2f", targetScore) + " ở " + nextCredits + " tín chỉ tiếp theo!");
            } else {
                // Công thức CPA tích lũy chuẩn: (baseGpa * curCredits + needed * nextCredits) / (curCredits + nextCredits) = targetScore
                double needed = (targetScore * (curCredits + nextCredits) - (baseGpa * curCredits)) / nextCredits;
                if (needed > 4.0) {
                    double maxAchievable = (baseGpa * curCredits + 4.0 * nextCredits) / (curCredits + nextCredits);
                    txtAdvice.setText(String.format("Mục tiêu %s chưa thể đạt ngay trong 1 học kỳ với %d tín chỉ (Cần GPA %.2f > 4.00).\n• Nếu đạt tối đa 4.00 (A+) cho cả %d TC kỳ tới, CPA sẽ nâng từ %.2f lên %.2f.\n• Lời khuyên: Đăng ký học cải thiện các môn điểm D/C hoặc lộ trình 2 học kỳ!",
                            target, nextCredits, needed, nextCredits, baseGpa, maxAchievable));
                } else {
                    txtAdvice.setText(String.format("Để nâng CPA tích lũy từ %.2f (%d TC) lên %s với %d tín chỉ kỳ tới:\n• Bạn cần đạt GPA học kỳ tới tối thiểu: %.2f / 4.00.\n• Lời khuyên: Cố gắng đạt điểm A/B+ ở các môn 3 và 4 tín chỉ!",
                            baseGpa, curCredits, target, nextCredits, needed));
                }
            }
        });

        JButton btnClose = new JButton("Đóng");
        btnClose.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        btnClose.addActionListener(e -> simDialog.dispose());

        bottom.add(btnCalc);
        bottom.add(btnClose);
        simDialog.add(bottom, BorderLayout.SOUTH);

        simDialog.setVisible(true);
    }

    public JTabbedPane getMainTabbedPane() {
        return mainTabbedPane;
    }

    public static void main(String[] args) {
        try {
            FlatLightLaf.setup();
        } catch (Exception ignored) {}

        SwingUtilities.invokeLater(() -> {
            ClientGUI frame = new ClientGUI();
            frame.setVisible(true);
        });
    }
}
