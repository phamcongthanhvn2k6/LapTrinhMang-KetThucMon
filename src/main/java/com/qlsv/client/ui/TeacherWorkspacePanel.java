package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.model.PageResult;
import com.qlsv.model.StudentData;
import com.qlsv.model.StudentResult;
import com.qlsv.model.UserAccount;
import com.qlsv.ui.ModernTableHelper;
import com.qlsv.ui.UiTheme;
import com.qlsv.ui.WrapLayout;
import com.qlsv.util.InputValidator;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * ============================================================================
 * FILE: TeacherWorkspacePanel.java
 * NGƯỜI PHỤ TRÁCH: Cao Thành Long (MSSV: N24DTCN050) - Thành viên (12%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Tab 2 trên ClientGUI: Phân hệ Quản Lý Đào Tạo & Nhập Điểm Sinh Viên cho Giảng viên / Admin.
 *    - Thực hiện trọn vẹn luồng Đề tài 12: Nhập Mã SV, Họ tên, Điểm Toán, Điểm Văn, Điểm Tiếng Anh
 *      gửi lên Server mã hóa DES, sau đó nhận lại kết quả ĐTB = (Toán+Văn+Anh)/3 và Xếp loại.
 *    - Hỗ trợ tìm kiếm, lọc xếp loại, phân trang SQL (10/20/50 SV/Trang), Xóa SV, Duyệt phúc khảo,
 *      Học bổng KKHT/Cảnh báo, Nhập/Xuất Excel và Thu gọn Form nhập liệu.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - submitSaveStudent(): Kiểm tra đầu vào qua InputValidator và gửi ADD_STUDENT lên Server.
 *    - deleteSelectedStudent(): Gửi DELETE_STUDENT xóa hồ sơ đang chọn trên JTable.
 *    - loadPagedData(): Gửi GET_STUDENTS_PAGE lấy dữ liệu phân trang/tìm kiếm/lọc theo hạng.
 *    - openSelectedTranscript(): Mở TranscriptDialog xem & chấm điểm chi tiết từng học phần tín chỉ.
 * ============================================================================
 */
public class TeacherWorkspacePanel extends JPanel {

    private static final Color PTIT_RED = UiTheme.PTIT_RED;

    private final Supplier<UDPClient> clientSupplier;
    private final Supplier<Frame> ownerSupplier;
    private final Consumer<String> onResultHighlight;
    private final Runnable onDataMutated;
    private final Consumer<Integer> onOpenAuth;

    private final JPanel authPromptBanner;
    private final JPanel formCard = UiTheme.createCardPanel(8, 12);
    private final JButton btnToggleForm = UiTheme.outlineButton("▲ Thu gọn Form Nhập");
    private final JLabel lblFormMode = UiTheme.createPillBadge("Nhập mới SV", UiTheme.INFO_BG, UiTheme.INFO);

    private final JTextField txtMaSV = new JTextField(12);
    private final JTextField txtHoTen = new JTextField(18);
    private final JTextField txtClass = new JTextField("D21CQCN01-N", 12);
    private final JTextField txtMath = new JTextField(6);
    private final JTextField txtLit = new JTextField(6);
    private final JTextField txtEng = new JTextField(6);

    private final JTextField txtSearch = new JTextField(16);
    private final JComboBox<String> cbRankFilter = new JComboBox<>(
            new String[]{"Tất cả xếp loại", "Xuất sắc", "Giỏi", "Khá", "Trung bình", "Yếu"});
    private final JComboBox<Integer> cbPageSize = new JComboBox<>(new Integer[]{10, 20, 50});
    private final JLabel lblPageInfo = new JLabel("Trang 1/1 (0 SV)");
    private final JLabel lblLatestServerResult = new JLabel("Chờ gửi dữ liệu sinh viên lên Server...");

    private DefaultTableModel tableModel;
    private JTable table;
    private int currentPage = 1;
    private int totalPages = 1;
    private int pageSize = 20;
    private List<StudentResult> currentList = new ArrayList<>();

    public TeacherWorkspacePanel(Supplier<UDPClient> clientSupplier,
                                 Supplier<Frame> ownerSupplier,
                                 Consumer<String> onResultHighlight,
                                 Runnable onDataMutated,
                                 Consumer<Integer> onOpenAuth) {
        this.clientSupplier = clientSupplier;
        this.ownerSupplier = ownerSupplier;
        this.onResultHighlight = onResultHighlight;
        this.onDataMutated = onDataMutated;
        this.onOpenAuth = onOpenAuth;
        this.authPromptBanner = UiTheme.createAuthPromptBanner(
                "Cần đăng nhập Giảng viên / Admin để nhập điểm & quản lý danh sách:", onOpenAuth);
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(8, 8));
        setBackground(UiTheme.BG_CANVAS);
        setBorder(new EmptyBorder(10, 10, 10, 10));

        initFormCard();

        JPanel topStack = new JPanel(new BorderLayout(4, 6));
        topStack.setOpaque(false);
        topStack.add(authPromptBanner, BorderLayout.NORTH);
        topStack.add(formCard, BorderLayout.CENTER);
        add(topStack, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(6, 6));
        center.setOpaque(false);

        JPanel toolbar = UiTheme.createCardPanel(6, 10);
        toolbar.setLayout(new WrapLayout(FlowLayout.LEFT, 6, 4));
        toolbar.add(new JLabel("Tìm kiếm:"));
        UiTheme.styleField(txtSearch, "Mã SV hoặc Họ tên...");
        txtSearch.addActionListener(e -> { currentPage = 1; loadStudentsPage(); });
        toolbar.add(txtSearch);

        cbRankFilter.setFont(UiTheme.FONT_SMALL);
        cbRankFilter.addActionListener(e -> renderTable());
        toolbar.add(cbRankFilter);

        JButton btnSearch = UiTheme.infoButton("Tìm / Tải lại");
        btnSearch.addActionListener(e -> { currentPage = 1; loadStudentsPage(); });
        toolbar.add(btnSearch);

        btnToggleForm.addActionListener(e -> {
            boolean show = !formCard.isVisible();
            formCard.setVisible(show);
            btnToggleForm.setText(show ? "▲ Thu gọn Form Nhập" : "▼ Mở Form Nhập");
            revalidate();
        });
        toolbar.add(btnToggleForm);

        JButton btnTemplate = UiTheme.outlineButton("Mẫu Excel");
        btnTemplate.addActionListener(e -> TeacherActionsHelper.downloadTemplate(this));
        JButton btnImport = UiTheme.outlineButton("Nhập Excel");
        btnImport.addActionListener(e -> TeacherActionsHelper.importExcel(this, clientSupplier.get(), this::loadStudentsPage));
        JButton btnExport = UiTheme.successButton("Xuất Excel");
        btnExport.addActionListener(e -> TeacherActionsHelper.exportExcel(this, clientSupplier.get()));
        toolbar.add(btnTemplate);
        toolbar.add(btnImport);
        toolbar.add(btnExport);
        center.add(toolbar, BorderLayout.NORTH);

        String[] cols = {"STT", "Mã SV", "Họ và Tên", "Lớp", "Toán", "Văn", "Tiếng Anh",
                "Điểm TB", "GPA 4", "Điểm Chữ", "Xếp Loại", "Trạng Thái"};
        tableModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(tableModel);
        ModernTableHelper.styleTable(table);
        ModernTableHelper.applyColumnWidths(table, 45, 80, 170, 95, 60, 60, 75, 70, 60, 70, 90, 145);
        ModernTableHelper.applySemanticRenderers(
                table,
                Set.of(0, 1, 4, 5, 6, 7, 8, 9),
                Set.of(7),
                Set.of(1),
                Set.of(9, 10, 11)
        );
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && table.getSelectedRow() >= 0) {
                populateFormFromRow(table.getSelectedRow());
            }
        });
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && table.getSelectedRow() >= 0) {
                    openTranscriptDialog();
                }
            }
        });

        JScrollPane tableScroll = new JScrollPane(table);
        tableScroll.getViewport().setBackground(Color.WHITE);
        tableScroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER_SUBTLE, 1, true));
        center.add(tableScroll, BorderLayout.CENTER);

        JPanel pagingBar = new JPanel(new BorderLayout(8, 4));
        pagingBar.setOpaque(false);

        JPanel leftOps = new JPanel(new WrapLayout(FlowLayout.LEFT, 6, 4));
        leftOps.setOpaque(false);
        JButton btnTranscript = UiTheme.secondaryButton("Bảng Điểm Tín Chỉ SV");
        btnTranscript.setToolTipText("Hoặc nhấn đúp vào dòng sinh viên trên bảng");
        btnTranscript.addActionListener(e -> openTranscriptDialog());
        JButton btnAppeals = UiTheme.outlineButton("Xử Lý Phúc Khảo");
        btnAppeals.addActionListener(e -> openAppealsDialog());
        JButton btnScholarship = UiTheme.outlineButton("Học Bổng & Cảnh Báo");
        btnScholarship.addActionListener(e -> TeacherActionsHelper.showScholarshipAndWarningReport(this, ownerSupplier.get(), clientSupplier.get()));
        JButton btnUploadMat = UiTheme.outlineButton("Đăng Đề Cương HP");
        btnUploadMat.addActionListener(e -> TeacherActionsHelper.uploadSyllabus(this, clientSupplier.get()));
        leftOps.add(btnTranscript);
        leftOps.add(btnAppeals);
        leftOps.add(btnScholarship);
        leftOps.add(btnUploadMat);

        JPanel rightPaging = new JPanel(new WrapLayout(FlowLayout.RIGHT, 6, 4));
        rightPaging.setOpaque(false);
        JButton btnFirst = UiTheme.outlineButton("« Đầu");
        btnFirst.addActionListener(e -> { if (currentPage > 1) { currentPage = 1; loadStudentsPage(); } });
        JButton btnPrev = UiTheme.outlineButton("‹ Trước");
        btnPrev.addActionListener(e -> { if (currentPage > 1) { currentPage--; loadStudentsPage(); } });
        lblPageInfo.setFont(UiTheme.FONT_SMALL_BOLD);
        JButton btnNext = UiTheme.outlineButton("Sau ›");
        btnNext.addActionListener(e -> { if (currentPage < totalPages) { currentPage++; loadStudentsPage(); } });
        JButton btnLast = UiTheme.outlineButton("Cuối »");
        btnLast.addActionListener(e -> { if (currentPage < totalPages) { currentPage = totalPages; loadStudentsPage(); } });
        cbPageSize.setSelectedItem(20);
        cbPageSize.addActionListener(e -> {
            pageSize = (Integer) cbPageSize.getSelectedItem();
            currentPage = 1;
            loadStudentsPage();
        });
        rightPaging.add(btnFirst);
        rightPaging.add(btnPrev);
        rightPaging.add(lblPageInfo);
        rightPaging.add(btnNext);
        rightPaging.add(btnLast);
        rightPaging.add(cbPageSize);

        pagingBar.add(leftOps, BorderLayout.WEST);
        pagingBar.add(rightPaging, BorderLayout.EAST);
        center.add(pagingBar, BorderLayout.SOUTH);

        add(center, BorderLayout.CENTER);
    }

    private void initFormCard() {
        formCard.setLayout(new GridBagLayout());
        formCard.setBorder(UiTheme.createTitledCardBorder("Nhập / Cập Nhật Điểm Sinh Viên (Toán, Văn, Tiếng Anh -> ĐTB = (T+V+A)/3)", PTIT_RED));

        UiTheme.styleField(txtMaSV, "VD: SV001");
        UiTheme.styleField(txtHoTen, "Họ và tên sinh viên");
        UiTheme.styleField(txtClass, "Lớp niên chế");
        UiTheme.styleField(txtMath, "0–10");
        UiTheme.styleField(txtLit, "0–10");
        UiTheme.styleField(txtEng, "0–10 (Enter để gửi)");

        txtMaSV.setName("txtMaSV");
        txtHoTen.setName("txtHoTen");
        txtClass.setName("txtClass");
        txtMath.setName("txtToan");
        txtLit.setName("txtVan");
        txtEng.setName("txtAnh");
        txtEng.addActionListener(e -> submitStudent());

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 5, 4, 5);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        gbc.gridy = 0;
        gbc.gridx = 0; gbc.weightx = 0.0; formCard.add(new JLabel("Mã SV (*):"), gbc);
        gbc.gridx = 1; gbc.weightx = 0.5; formCard.add(txtMaSV, gbc);
        gbc.gridx = 2; gbc.weightx = 0.0; formCard.add(new JLabel("Họ và Tên (*):"), gbc);
        gbc.gridx = 3; gbc.weightx = 1.0; formCard.add(txtHoTen, gbc);
        gbc.gridx = 4; gbc.weightx = 0.0; formCard.add(new JLabel("Lớp:"), gbc);
        gbc.gridx = 5; gbc.weightx = 0.4; formCard.add(txtClass, gbc);

        gbc.gridy = 1;
        gbc.gridx = 0; gbc.weightx = 0.0; formCard.add(new JLabel("Điểm Toán (*):"), gbc);
        gbc.gridx = 1; gbc.weightx = 0.5; formCard.add(txtMath, gbc);
        gbc.gridx = 2; gbc.weightx = 0.0; formCard.add(new JLabel("Điểm Văn (*):"), gbc);
        gbc.gridx = 3; gbc.weightx = 0.5; formCard.add(txtLit, gbc);
        gbc.gridx = 4; gbc.weightx = 0.0; formCard.add(new JLabel("Tiếng Anh (*):"), gbc);
        gbc.gridx = 5; gbc.weightx = 0.5; formCard.add(txtEng, gbc);

        JPanel formBtns = new JPanel(new WrapLayout(FlowLayout.LEFT, 8, 2));
        formBtns.setOpaque(false);
        JButton btnSend = UiTheme.primaryButton("GỬI SERVER (MÃ HÓA DES & TÍNH ĐTB)");
        btnSend.setName("btnSendStudent");
        btnSend.addActionListener(e -> submitStudent());
        JButton btnClear = UiTheme.outlineButton("Làm mới / Nhập SV mới");
        btnClear.addActionListener(e -> clearForm());
        JButton btnDelete = UiTheme.dangerButton("Xóa SV đã chọn");
        btnDelete.addActionListener(e -> deleteSelectedStudent());

        lblLatestServerResult.setFont(UiTheme.FONT_SMALL_BOLD);
        lblLatestServerResult.setForeground(UiTheme.SUCCESS);

        formBtns.add(lblFormMode);
        formBtns.add(btnSend);
        formBtns.add(btnClear);
        formBtns.add(btnDelete);
        formBtns.add(lblLatestServerResult);

        gbc.gridy = 2; gbc.gridx = 0; gbc.gridwidth = 6;
        formCard.add(formBtns, gbc);
    }

    private void clearForm() {
        if (table != null) table.clearSelection();
        txtMaSV.setText("");
        txtHoTen.setText("");
        txtMath.setText("");
        txtLit.setText("");
        txtEng.setText("");
        lblFormMode.setText("Nhập mới SV");
        lblFormMode.setBackground(UiTheme.INFO_BG);
        lblFormMode.setForeground(UiTheme.INFO);
    }

    private void populateFormFromRow(int row) {
        String id = String.valueOf(tableModel.getValueAt(row, 1));
        txtMaSV.setText(id);
        txtHoTen.setText(String.valueOf(tableModel.getValueAt(row, 2)));
        txtClass.setText(String.valueOf(tableModel.getValueAt(row, 3)));
        txtMath.setText(String.valueOf(tableModel.getValueAt(row, 4)));
        txtLit.setText(String.valueOf(tableModel.getValueAt(row, 5)));
        txtEng.setText(String.valueOf(tableModel.getValueAt(row, 6)));
        lblFormMode.setText("Đang chọn: " + id);
        lblFormMode.setBackground(UiTheme.WARNING_BG);
        lblFormMode.setForeground(UiTheme.WARNING);
    }

    public void setAuthenticatedUser(UserAccount user) {
        authPromptBanner.setVisible(user == null);
    }

    private void submitStudent() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) {
            int opt = JOptionPane.showConfirmDialog(this,
                    "Bạn chưa đăng nhập tài khoản Giảng viên/Admin!\nMở hộp thoại Đăng Nhập / Đăng Ký ngay bây giờ?",
                    "Yêu cầu đăng nhập", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (opt == JOptionPane.YES_OPTION && onOpenAuth != null) onOpenAuth.accept(0);
            return;
        }
        StudentData data;
        try {
            String ma = InputValidator.normalizeAndValidateStudentId(txtMaSV.getText());
            String ten = InputValidator.normalizeAndValidateFullName(txtHoTen.getText());
            double m = InputValidator.parseAndValidateScore(txtMath.getText(), "Điểm Toán");
            double l = InputValidator.parseAndValidateScore(txtLit.getText(), "Điểm Văn");
            double e = InputValidator.parseAndValidateScore(txtEng.getText(), "Điểm Tiếng Anh");
            data = new StudentData(ma, ten, m, l, e);
            if (!txtClass.getText().trim().isEmpty()) data.setClassName(txtClass.getText().trim());
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Dữ liệu không hợp lệ", JOptionPane.WARNING_MESSAGE);
            return;
        }

        new SwingWorker<StudentResult, Void>() {
            private Exception err;
            @Override protected StudentResult doInBackground() {
                try { return client.sendStudentData(data); }
                catch (Exception ex) { err = ex; return null; }
            }
            @Override protected void done() {
                if (err != null) {
                    JOptionPane.showMessageDialog(TeacherWorkspacePanel.this, err.getMessage(), "Lỗi Server", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                try {
                    StudentResult res = get();
                    if (res != null) {
                        String msg = String.format("Server: [%s] %s -> ĐTB = %.2f (%s)",
                                res.getStudentId(), res.getFullName(), res.getAverageScore(), res.getAcademicRank());
                        lblLatestServerResult.setForeground(UiTheme.SUCCESS);
                        lblLatestServerResult.setText(msg);
                        if (onResultHighlight != null) onResultHighlight.accept(msg);
                        loadStudentsPage();
                        if (onDataMutated != null) onDataMutated.run();
                    }
                } catch (Exception ignored) {}
            }
        }.execute();
    }

    private void deleteSelectedStudent() {
        int row = table.getSelectedRow();
        String id = row >= 0 ? String.valueOf(tableModel.getValueAt(row, 1)) : txtMaSV.getText().trim();
        TeacherActionsHelper.deleteStudent(this, clientSupplier.get(), id, () -> {
            clearForm();
            loadStudentsPage();
        });
    }

    public void loadStudentsPage() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) {
            tableModel.setRowCount(0);
            currentList.clear();
            lblPageInfo.setText("Chưa đăng nhập");
            return;
        }
        String q = txtSearch.getText().trim();
        new SwingWorker<PageResult<StudentResult>, Void>() {
            private Exception err;
            @Override protected PageResult<StudentResult> doInBackground() {
                try { return client.getStudentsPage(currentPage, pageSize, q); }
                catch (Exception ex) { err = ex; return null; }
            }
            @Override protected void done() {
                if (err != null) {
                    String m = err.getMessage() != null ? err.getMessage() : "Lỗi kết nối";
                    if (m.contains("CHƯA MỞ KHÓA") || m.contains("DES")) {
                        lblPageInfo.setText("Server chưa mở khóa DES");
                        lblLatestServerResult.setForeground(PTIT_RED);
                        lblLatestServerResult.setText("⚠ Server chưa nhập Khóa DES! Qua ServerGUI mở khóa để xem dữ liệu.");
                    } else {
                        lblPageInfo.setText("Lỗi tải trang");
                    }
                    return;
                }
                try {
                    PageResult<StudentResult> page = get();
                    if (page == null) return;
                    totalPages = Math.max(1, page.getTotalPages());
                    if (currentPage > totalPages) {
                        currentPage = totalPages;
                        loadStudentsPage();
                        return;
                    }
                    currentList = page.getItems() != null ? page.getItems() : new ArrayList<>();
                    renderTable();
                    lblPageInfo.setText(String.format("Trang %d/%d (%d SV)",
                            page.getCurrentPage(), totalPages, page.getTotalItems()));
                    if (lblLatestServerResult.getText().startsWith("⚠")) {
                        lblLatestServerResult.setForeground(UiTheme.SUCCESS);
                        lblLatestServerResult.setText("Server đã mở khóa giải mã thành công.");
                    }
                } catch (Exception ignored) {}
            }
        }.execute();
    }

    private void renderTable() {
        tableModel.setRowCount(0);
        String rankFilter = String.valueOf(cbRankFilter.getSelectedItem());
        int stt = ((currentPage - 1) * pageSize) + 1;
        for (StudentResult s : currentList) {
            if (!"Tất cả xếp loại".equals(rankFilter) && !rankFilter.equalsIgnoreCase(s.getAcademicRank())) {
                continue;
            }
            tableModel.addRow(new Object[]{
                    stt++, s.getStudentId(), s.getFullName(), s.getClassName(),
                    s.getScoreMath(), s.getScoreLiterature(), s.getScoreEnglish(),
                    String.format("%.2f", s.getAverageScore()), s.getGpa4(), s.getLetterGrade(),
                    s.getAcademicRank(), s.getAcademicStatus()
            });
        }
    }

    private void openTranscriptDialog() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) return;
        int row = table.getSelectedRow();
        String id = row >= 0 ? String.valueOf(tableModel.getValueAt(row, 1)) : txtMaSV.getText().trim();
        if (id.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn 1 sinh viên trong bảng hoặc nhập Mã SV!");
            return;
        }
        boolean canEdit = client.getCurrentUser().getRole() != UserAccount.Role.HOCSINH;
        new TranscriptDialog(ownerSupplier.get(), client, id.toUpperCase(), canEdit, this::loadStudentsPage).setVisible(true);
    }

    private void openAppealsDialog() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) return;
        new AppealsDialog(ownerSupplier.get(), client, this::loadStudentsPage).setVisible(true);
    }
}
