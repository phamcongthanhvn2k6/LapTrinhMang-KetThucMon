package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.model.CourseGrade;
import com.qlsv.model.StudentResult;
import com.qlsv.model.StudentTranscript;
import com.qlsv.model.UserAccount;
import com.qlsv.ui.ModernTableHelper;
import com.qlsv.ui.UiTheme;
import com.qlsv.ui.WrapLayout;
import com.qlsv.util.ExcelExporter;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.File;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * ============================================================================
 * FILE: StudentPortalPanel.java
 * NGƯỜI PHỤ TRÁCH: Nguyễn Duy Quang Nhật (MSSV: N24DTCN119) - Thành viên Nòng cốt (20%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Tab 1 trên ClientGUI: Cổng Thông Tin Sinh Viên Cá Nhân Hóa.
 *    - Hiển thị đồng thời Kết quả 3 môn Đề tài 12 (Toán, Văn, Anh, ĐTB) và
 *      Bảng điểm Tín chỉ đa môn học (4 thẻ KPI + 5 học phần tín chỉ), tích hợp
 *      cơ chế Anti-IDOR khóa cứng quyền tra cứu theo đúng tài khoản Sinh viên đang đăng nhập.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - updateAuthState(UserAccount): Thực thi Anti-IDOR UI (khóa ô tìm Mã SV nếu là HOCSINH),
 *      bắt buộc đăng nhập mới cho phép xem bảng điểm.
 *    - loadStudentPortal(String): Gửi gói SEARCH_STUDENTS + GET_TRANSCRIPT bằng SwingWorker.
 *    - submitAppeal(), openCreditRegistration(), openGpaSimulator(), downloadMaterialChunked(),
 *      exportTranscript(): Các thao tác phúc khảo, đăng ký tín chỉ, giả lập What-If và tải đề cương.
 *
 * 3. ĐIỂM CẦN LƯU Ý KHI BẢO VỆ / VẤN ĐÁP:
 *    - Kể cả khi người dùng cố tình sửa giao diện hoặc gửi gói UDP trực tiếp với Mã SV khác,
 *      Server vẫn đối chiếu session.getStudentId() để chặn tấn công IDOR.
 * ============================================================================
 */
public class StudentPortalPanel extends JPanel {

    private static final Color PTIT_RED = UiTheme.PTIT_RED;

    private final Supplier<UDPClient> clientSupplier;
    private final Supplier<Frame> ownerSupplier;

    private final JPanel authPromptBanner;
    private final JTextField txtSearchMaSV = new JTextField("SV001", 12);
    private final JButton btnSearch = UiTheme.primaryButton("TRA CỨU");
    private final JLabel lblKpiIdentity = createKpiValueLabel("Chưa tra cứu");
    private final JLabel lblKpiIdentitySub = createKpiSubLabel("Lớp: --");
    private final JLabel lblKpiAvg3 = createKpiValueLabel("--");
    private final JLabel lblKpiAvg3Sub = createKpiSubLabel("Toán: --  |  Văn: --  |  Anh: --");
    private final JLabel lblKpiCpa = createKpiValueLabel("--");
    private final JLabel lblKpiCpaSub = createKpiSubLabel("Tín chỉ đạt: 0 / 0 TC");
    private final JLabel lblKpiStatus = createKpiValueLabel("Chờ xác thực");
    private final JLabel lblKpiStatusSub = createKpiSubLabel("Cổng Sinh viên RUDP");

    private DefaultTableModel creditModel;
    private JTable creditTable;
    private StudentResult currentResult;
    private StudentTranscript currentTranscript;

    public StudentPortalPanel(Supplier<UDPClient> clientSupplier, Supplier<Frame> ownerSupplier,
                              Consumer<Integer> onOpenAuth) {
        this.clientSupplier = clientSupplier;
        this.ownerSupplier = ownerSupplier;
        this.authPromptBanner = UiTheme.createAuthPromptBanner(
                "Bạn chưa đăng nhập! Vui lòng đăng nhập hoặc đăng ký tài khoản để tra cứu điểm:", onOpenAuth);
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.BG_CANVAS);
        setBorder(new EmptyBorder(12, 12, 12, 12));

        JPanel topPanel = new JPanel(new BorderLayout(8, 8));
        topPanel.setOpaque(false);

        JPanel searchBar = UiTheme.createCardPanel(6, 12);
        searchBar.setLayout(new WrapLayout(FlowLayout.LEFT, 8, 4));
        JLabel lblMaSv = new JLabel("Mã Sinh Viên:");
        lblMaSv.setFont(UiTheme.FONT_BODY_BOLD);
        searchBar.add(lblMaSv);

        UiTheme.styleField(txtSearchMaSV, "VD: SV001");
        txtSearchMaSV.setFont(UiTheme.FONT_BODY_BOLD);
        txtSearchMaSV.addActionListener(e -> loadStudentPortal(txtSearchMaSV.getText().trim()));
        searchBar.add(txtSearchMaSV);

        btnSearch.addActionListener(e -> loadStudentPortal(txtSearchMaSV.getText().trim()));
        searchBar.add(btnSearch);

        JButton btnClear = UiTheme.outlineButton("Làm Mới");
        btnClear.addActionListener(e -> loadStudentPortal(txtSearchMaSV.getText().trim()));
        searchBar.add(btnClear);

        JPanel kpiGrid = new JPanel(new GridLayout(1, 4, 10, 0));
        kpiGrid.setOpaque(false);
        kpiGrid.add(wrapKpi("HỒ SƠ SINH VIÊN", lblKpiIdentity, lblKpiIdentitySub, UiTheme.SLATE_BTN));
        kpiGrid.add(wrapKpi("ĐIỂM TB (TOÁN+VĂN+ANH)/3", lblKpiAvg3, lblKpiAvg3Sub, PTIT_RED));
        kpiGrid.add(wrapKpi("CPA TÍN CHỈ (HỆ 4)", lblKpiCpa, lblKpiCpaSub, UiTheme.INFO));
        kpiGrid.add(wrapKpi("XẾP LOẠI / HỌC VỤ", lblKpiStatus, lblKpiStatusSub, UiTheme.SUCCESS));

        JPanel headerStack = new JPanel(new BorderLayout(4, 8));
        headerStack.setOpaque(false);
        headerStack.add(authPromptBanner, BorderLayout.NORTH);
        headerStack.add(searchBar, BorderLayout.CENTER);

        topPanel.add(headerStack, BorderLayout.NORTH);
        topPanel.add(kpiGrid, BorderLayout.CENTER);
        add(topPanel, BorderLayout.NORTH);

        String[] cols = {"Mã HP", "Tên Học Phần", "TC", "Quá trình", "Thi CK", "Tổng kết", "Điểm chữ", "Hệ 4", "Trạng thái"};
        creditModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        creditTable = new JTable(creditModel);
        ModernTableHelper.styleTable(creditTable);
        ModernTableHelper.applyColumnWidths(creditTable, 85, 250, 50, 85, 80, 85, 80, 65, 95);
        ModernTableHelper.applySemanticRenderers(
                creditTable,
                Set.of(0, 2, 3, 4, 5, 6, 7, 8),
                Set.of(5),
                Set.of(0),
                Set.of(6, 8)
        );

        JScrollPane sp = new JScrollPane(creditTable);
        sp.setBorder(UiTheme.createTitledCardBorder("Bảng Điểm Tín Chỉ Chi Tiết (10% CC + 20% GK + 70% CK)", PTIT_RED));
        sp.getViewport().setBackground(Color.WHITE);
        add(sp, BorderLayout.CENTER);

        JPanel actions = UiTheme.createCardPanel(6, 10);
        actions.setLayout(new WrapLayout(FlowLayout.LEFT, 8, 4));

        JButton btnCreditReg = UiTheme.primaryButton("Đăng Ký Tín Chỉ");
        btnCreditReg.addActionListener(e -> openCreditRegistration());

        JButton btnAppeal = UiTheme.secondaryButton("Gửi Đơn Phúc Khảo");
        btnAppeal.addActionListener(e -> submitAppeal());

        JButton btnViewAppeals = UiTheme.outlineButton("Xem Đơn Phúc Khảo");
        btnViewAppeals.addActionListener(e -> viewMyAppeals());

        JButton btnSim = UiTheme.outlineButton("Giả Lập Điểm (What-If)");
        btnSim.addActionListener(e -> new GpaSimulatorDialog(ownerSupplier.get(), currentResult, currentTranscript).setVisible(true));

        JButton btnSyllabus = UiTheme.outlineButton("Tải Đề Cương RUDP");
        btnSyllabus.addActionListener(e -> downloadSyllabusChunked());

        JButton btnExport = UiTheme.successButton("Xuất Phiếu Điểm Excel");
        btnExport.addActionListener(e -> exportTranscript());

        actions.add(btnCreditReg);
        actions.add(btnAppeal);
        actions.add(btnViewAppeals);
        actions.add(btnSim);
        actions.add(btnSyllabus);
        actions.add(btnExport);
        add(actions, BorderLayout.SOUTH);
    }

    private static JLabel createKpiValueLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(UiTheme.FONT_KPI_VALUE);
        return l;
    }

    private static JLabel createKpiSubLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(UiTheme.FONT_SMALL);
        l.setForeground(UiTheme.TEXT_MUTED);
        return l;
    }

    private JPanel wrapKpi(String title, JLabel valueLabel, JLabel subLabel, Color accent) {
        JPanel p = new JPanel(new BorderLayout(4, 3));
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(3, 1, 1, 1, accent),
                new EmptyBorder(8, 12, 8, 12)
        ));
        JLabel t = new JLabel(title);
        t.setFont(UiTheme.FONT_TINY_BOLD);
        t.setForeground(UiTheme.TEXT_MUTED);
        valueLabel.setForeground(accent);
        p.add(t, BorderLayout.NORTH);
        p.add(valueLabel, BorderLayout.CENTER);
        p.add(subLabel, BorderLayout.SOUTH);
        return p;
    }

    public void applyRoleLock(UserAccount user) {
        authPromptBanner.setVisible(user == null);
        if (user != null && user.getRole() == UserAccount.Role.HOCSINH
                && user.getStudentId() != null && !user.getStudentId().isEmpty()) {
            txtSearchMaSV.setText(user.getStudentId());
            txtSearchMaSV.setEditable(false);
            loadStudentPortal(user.getStudentId());
        } else {
            txtSearchMaSV.setEditable(true);
        }
    }

    public void clearToUnauthenticatedState(String message) {
        authPromptBanner.setVisible(true);
        currentResult = null;
        currentTranscript = null;
        creditModel.setRowCount(0);
        lblKpiIdentity.setText(message);
        lblKpiIdentitySub.setText("Lớp: --");
        lblKpiAvg3.setText("--");
        lblKpiAvg3Sub.setText("Toán: --  |  Văn: --  |  Anh: --");
        lblKpiCpa.setText("--");
        lblKpiCpaSub.setText("Tín chỉ đạt: 0 / 0 TC");
        lblKpiStatus.setText("Vui lòng đăng nhập");
        lblKpiStatusSub.setText("Cổng Sinh viên RUDP");
    }

    public String getCurrentSearchStudentId() {
        return txtSearchMaSV.getText().trim();
    }

    public void loadStudentPortal(String studentId) {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null || studentId == null || studentId.isBlank()) {
            return;
        }
        new SwingWorker<Object[], Void>() {
            private Exception err;
            @Override protected Object[] doInBackground() {
                try {
                    List<StudentResult> found = client.searchStudents(studentId);
                    StudentResult sr = (found != null && !found.isEmpty()) ? found.get(0) : null;
                    StudentTranscript tr = client.getDetailedTranscript(studentId);
                    return new Object[]{sr, tr};
                } catch (Exception ex) {
                    err = ex;
                    return null;
                }
            }
            @Override protected void done() {
                if (err != null) {
                    lblKpiIdentity.setText("Lỗi tra cứu");
                    lblKpiIdentitySub.setText(err.getMessage());
                    return;
                }
                try {
                    Object[] data = get();
                    if (data == null) return;
                    currentResult = (StudentResult) data[0];
                    currentTranscript = (StudentTranscript) data[1];
                    renderData();
                } catch (Exception ignored) {}
            }
        }.execute();
    }

    private void renderData() {
        creditModel.setRowCount(0);
        if (currentResult != null) {
            lblKpiIdentity.setText(currentResult.getStudentId() + " — " + currentResult.getFullName());
            lblKpiIdentitySub.setText("Lớp: " + (currentResult.getClassName() != null ? currentResult.getClassName() : "D21CQCN01-N"));
            lblKpiAvg3.setText(String.format("%.2f / 10.0", currentResult.getAverageScore()));
            lblKpiAvg3Sub.setText(String.format("Toán: %.1f  |  Văn: %.1f  |  Anh: %.1f",
                    currentResult.getScoreMath(), currentResult.getScoreLiterature(), currentResult.getScoreEnglish()));
            lblKpiStatus.setText(currentResult.getAcademicRank());
            lblKpiStatusSub.setText(currentResult.getAcademicStatus());
        } else if (currentTranscript != null) {
            lblKpiIdentity.setText(currentTranscript.getStudentId() + " — " + currentTranscript.getFullName());
            lblKpiIdentitySub.setText("Lớp: " + currentTranscript.getClassName());
            lblKpiAvg3.setText("--");
            lblKpiAvg3Sub.setText("Toán: --  |  Văn: --  |  Anh: --");
        } else {
            lblKpiIdentity.setText("Không tìm thấy sinh viên");
            lblKpiIdentitySub.setText("Kiểm tra lại Mã SV");
        }

        if (currentTranscript != null) {
            lblKpiCpa.setText(String.format("%.2f / 4.0", currentTranscript.getCumulativeGpa4()));
            lblKpiCpaSub.setText(String.format("Tín chỉ đạt: %d / %d TC (Hệ 10: %.2f)",
                    currentTranscript.getTotalCredits(), currentTranscript.getRegisteredCredits(),
                    currentTranscript.getCumulativeGpa10()));
            for (CourseGrade g : currentTranscript.getGrades()) {
                creditModel.addRow(new Object[]{
                        g.getCourseCode(), g.getCourseName(), g.getCredits(),
                        g.getScoreProcess(), g.getScoreExam(), g.getTotalScore(),
                        g.getLetterGrade(), g.getGpa4(), g.isPassed() ? "Đạt" : "Học lại"
                });
            }
        }
    }

    private String[] buildSelectableCourseCodes() {
        Set<String> codes = new LinkedHashSet<>();
        int row = creditTable != null ? creditTable.getSelectedRow() : -1;
        if (row >= 0) {
            codes.add(String.valueOf(creditModel.getValueAt(row, 0)));
        }
        if (currentTranscript != null && currentTranscript.getGrades() != null) {
            for (CourseGrade g : currentTranscript.getGrades()) {
                codes.add(g.getCourseCode());
            }
        }
        codes.addAll(List.of("INT1339", "INT1434", "INT1319", "INT1358", "INT1408", "BAS1224", "SKD1102"));
        return codes.toArray(new String[0]);
    }

    private void openCreditRegistration() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) {
            JOptionPane.showMessageDialog(this, "Vui lòng đăng nhập tài khoản trước!", "Chưa đăng nhập", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String svId = txtSearchMaSV.getText().trim().toUpperCase();
        if (svId.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Vui lòng nhập Mã Sinh Viên trước khi đăng ký tín chỉ!");
            return;
        }
        new CreditRegistrationDialog(ownerSupplier.get(), client, svId, () -> loadStudentPortal(svId)).setVisible(true);
    }

    private void submitAppeal() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) {
            JOptionPane.showMessageDialog(this, "Vui lòng đăng nhập tài khoản trước!", "Chưa đăng nhập", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String svId = txtSearchMaSV.getText().trim().toUpperCase();
        if (svId.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Vui lòng nhập Mã Sinh Viên trước khi gửi đơn phúc khảo!");
            return;
        }
        JComboBox<String> cbCourse = new JComboBox<>(buildSelectableCourseCodes());
        cbCourse.setEditable(true);
        JTextArea txtReason = new JTextArea("Em đề nghị phúc khảo lại bài thi học phần.", 4, 28);
        txtReason.setLineWrap(true);
        txtReason.setWrapStyleWord(true);
        JPanel form = new JPanel(new BorderLayout(8, 8));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        top.add(new JLabel("Mã học phần:"));
        top.add(cbCourse);
        form.add(top, BorderLayout.NORTH);
        form.add(new JScrollPane(txtReason), BorderLayout.CENTER);

        if (JOptionPane.showConfirmDialog(this, form, "Gửi Đơn Phúc Khảo (" + svId + ")", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            String chosenCourse = String.valueOf(cbCourse.getSelectedItem()).trim().toUpperCase();
            new SwingWorker<String, Void>() {
                private Exception err;
                @Override protected String doInBackground() {
                    try { return client.submitGradeAppeal(svId, chosenCourse, txtReason.getText().trim()); }
                    catch (Exception ex) { err = ex; return null; }
                }
                @Override protected void done() {
                    if (err != null) {
                        JOptionPane.showMessageDialog(StudentPortalPanel.this, err.getMessage(), "Lỗi gửi đơn", JOptionPane.ERROR_MESSAGE);
                    } else {
                        try { JOptionPane.showMessageDialog(StudentPortalPanel.this, get()); } catch (Exception ignored) {}
                    }
                }
            }.execute();
        }
    }

    private void viewMyAppeals() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) {
            JOptionPane.showMessageDialog(this, "Vui lòng đăng nhập tài khoản trước!", "Chưa đăng nhập", JOptionPane.WARNING_MESSAGE);
            return;
        }
        StudentPortalDialogs.showMyAppeals(this, ownerSupplier.get(), client);
    }

    private void downloadSyllabusChunked() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) {
            JOptionPane.showMessageDialog(this, "Vui lòng đăng nhập tài khoản trước!", "Chưa đăng nhập", JOptionPane.WARNING_MESSAGE);
            return;
        }
        StudentPortalDialogs.downloadSyllabusChunked(this, ownerSupplier.get(), client, buildSelectableCourseCodes());
    }

    private void exportTranscript() {
        if (currentTranscript == null) {
            JOptionPane.showMessageDialog(this, "Chưa có dữ liệu bảng điểm để xuất!");
            return;
        }
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File("PhieuDiem_" + currentTranscript.getStudentId() + ".xlsx"));
        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                File out = ExcelExporter.exportTranscriptToExcel(currentTranscript, fc.getSelectedFile());
                JOptionPane.showMessageDialog(this, "Đã xuất phiếu điểm ra: " + out.getAbsolutePath());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Lỗi xuất Excel: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        }
    }
}
