package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.model.CourseGrade;
import com.qlsv.model.StudentResult;
import com.qlsv.model.StudentTranscript;
import com.qlsv.model.UserAccount;
import com.qlsv.util.ExcelExporter;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.File;
import java.util.List;
import java.util.function.Supplier;

/**
 * Tab 1: Cổng Thông Tin Sinh Viên (Tra cứu kết quả ĐTB 3 môn + Bảng điểm Tín chỉ +
 * Đăng ký tín chỉ, Giả lập GPA, Tải đề cương RUDP phân mảnh, Gửi đơn phúc khảo).
 */
public class StudentPortalPanel extends JPanel {

    private static final Color PTIT_RED = new Color(200, 16, 46);

    private final Supplier<UDPClient> clientSupplier;
    private final Supplier<Frame> ownerSupplier;

    private final JTextField txtSearchMaSV = new JTextField("SV001", 12);
    private final JButton btnSearch = new JButton("TRA CỨU");
    private final JLabel lblKpiIdentity = createKpiLabel("Chưa tra cứu");
    private final JLabel lblKpiAvg3 = createKpiLabel("0.00");
    private final JLabel lblKpiCpa = createKpiLabel("0.00 / 4.0");
    private final JLabel lblKpiStatus = createKpiLabel("Chờ xác thực");

    private DefaultTableModel creditModel;
    private StudentResult currentResult;
    private StudentTranscript currentTranscript;

    public StudentPortalPanel(Supplier<UDPClient> clientSupplier, Supplier<Frame> ownerSupplier) {
        this.clientSupplier = clientSupplier;
        this.ownerSupplier = ownerSupplier;
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(10, 10));
        setBackground(new Color(246, 248, 252));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        // Top search + KPI strip
        JPanel topPanel = new JPanel(new BorderLayout(8, 8));
        topPanel.setOpaque(false);

        JPanel searchBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        searchBar.setBackground(Color.WHITE);
        searchBar.setBorder(BorderFactory.createLineBorder(new Color(225, 228, 235)));
        searchBar.add(new JLabel("Mã Sinh Viên:"));
        txtSearchMaSV.setFont(new Font("Segoe UI", Font.BOLD, 13));
        searchBar.add(txtSearchMaSV);
        btnSearch.setBackground(PTIT_RED);
        btnSearch.setForeground(Color.WHITE);
        btnSearch.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnSearch.setFocusPainted(false);
        btnSearch.addActionListener(e -> loadStudentPortal(txtSearchMaSV.getText().trim()));
        searchBar.add(btnSearch);

        JPanel kpiGrid = new JPanel(new GridLayout(1, 4, 10, 0));
        kpiGrid.setOpaque(false);
        kpiGrid.add(wrapKpi("SINH VIÊN (ĐỀ TÀI 12)", lblKpiIdentity, new Color(33, 37, 41)));
        kpiGrid.add(wrapKpi("ĐIỂM TB (TOÁN+VĂN+ANH)/3", lblKpiAvg3, PTIT_RED));
        kpiGrid.add(wrapKpi("CPA TÍN CHỈ (HỆ 4)", lblKpiCpa, new Color(13, 110, 253)));
        kpiGrid.add(wrapKpi("XẾP LOẠI / HỌC VỤ", lblKpiStatus, new Color(25, 135, 84)));

        topPanel.add(searchBar, BorderLayout.NORTH);
        topPanel.add(kpiGrid, BorderLayout.CENTER);
        add(topPanel, BorderLayout.NORTH);

        // Center credit table
        String[] cols = {"Mã HP", "Tên Học Phần", "TC", "Quá trình", "Thi CK", "Tổng kết", "Điểm chữ", "Hệ 4", "Trạng thái"};
        creditModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable tbl = new JTable(creditModel);
        tbl.setRowHeight(28);
        JScrollPane sp = new JScrollPane(tbl);
        sp.setBorder(BorderFactory.createTitledBorder("Bảng Điểm Tín Chỉ Chi Tiết (10% CC + 20% GK + 70% CK)"));
        add(sp, BorderLayout.CENTER);

        // Bottom actions
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        actions.setBackground(Color.WHITE);
        actions.setBorder(BorderFactory.createLineBorder(new Color(225, 228, 235)));

        JButton btnCreditReg = makeActionBtn("Đăng Ký Tín Chỉ", new Color(13, 110, 253));
        btnCreditReg.addActionListener(e -> openCreditRegistration());

        JButton btnAppeal = makeActionBtn("Gửi Đơn Phúc Khảo", new Color(220, 120, 0));
        btnAppeal.addActionListener(e -> submitAppeal());

        JButton btnSim = makeActionBtn("Giả Lập Điểm (What-If)", new Color(111, 66, 193));
        btnSim.addActionListener(e -> new GpaSimulatorDialog(ownerSupplier.get(), currentResult, currentTranscript).setVisible(true));

        JButton btnSyllabus = makeActionBtn("Tải Đề Cương RUDP", new Color(0, 123, 130));
        btnSyllabus.addActionListener(e -> downloadSyllabusChunked());

        JButton btnExport = makeActionBtn("Xuất Phiếu Điểm Excel", new Color(25, 135, 84));
        btnExport.addActionListener(e -> exportTranscript());

        actions.add(btnCreditReg);
        actions.add(btnAppeal);
        actions.add(btnSim);
        actions.add(btnSyllabus);
        actions.add(btnExport);
        add(actions, BorderLayout.SOUTH);
    }

    private JButton makeActionBtn(String text, Color bg) {
        JButton b = new JButton(text);
        b.setBackground(bg);
        b.setForeground(Color.WHITE);
        b.setFont(new Font("Segoe UI", Font.BOLD, 12));
        b.setFocusPainted(false);
        return b;
    }

    private static JLabel createKpiLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("Segoe UI", Font.BOLD, 14));
        return l;
    }

    private JPanel wrapKpi(String title, JLabel valueLabel, Color accent) {
        JPanel p = new JPanel(new BorderLayout(4, 4));
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(3, 1, 1, 1, accent),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)
        ));
        JLabel t = new JLabel(title);
        t.setFont(new Font("Segoe UI", Font.BOLD, 11));
        t.setForeground(new Color(100, 110, 122));
        valueLabel.setForeground(accent);
        p.add(t, BorderLayout.NORTH);
        p.add(valueLabel, BorderLayout.CENTER);
        return p;
    }

    public void applyRoleLock(UserAccount user) {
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
        currentResult = null;
        currentTranscript = null;
        creditModel.setRowCount(0);
        lblKpiIdentity.setText(message);
        lblKpiAvg3.setText("--");
        lblKpiCpa.setText("--");
        lblKpiStatus.setText("Vui lòng đăng nhập");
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
                    lblKpiIdentity.setText("Lỗi tra cứu: " + err.getMessage());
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
            lblKpiIdentity.setText(currentResult.getStudentId() + " - " + currentResult.getFullName());
            lblKpiAvg3.setText(String.format("%.2f (T:%.1f | V:%.1f | A:%.1f)",
                    currentResult.getAverageScore(),
                    currentResult.getScoreMath(),
                    currentResult.getScoreLiterature(),
                    currentResult.getScoreEnglish()));
            lblKpiStatus.setText(currentResult.getAcademicRank() + " | " + currentResult.getAcademicStatus());
        } else if (currentTranscript != null) {
            lblKpiIdentity.setText(currentTranscript.getStudentId() + " - " + currentTranscript.getFullName());
            lblKpiAvg3.setText("--");
        } else {
            lblKpiIdentity.setText("Không tìm thấy sinh viên.");
        }

        if (currentTranscript != null) {
            lblKpiCpa.setText(String.format("%.2f / 4.0 (%d/%d TC)",
                    currentTranscript.getCumulativeGpa4(),
                    currentTranscript.getTotalCredits(),
                    currentTranscript.getRegisteredCredits()));
            for (CourseGrade g : currentTranscript.getGrades()) {
                creditModel.addRow(new Object[]{
                        g.getCourseCode(), g.getCourseName(), g.getCredits(),
                        g.getScoreProcess(), g.getScoreExam(), g.getTotalScore(),
                        g.getLetterGrade(), g.getGpa4(), g.isPassed() ? "Đạt" : "Học lại"
                });
            }
        }
    }

    private void openCreditRegistration() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) {
            JOptionPane.showMessageDialog(this, "Vui lòng đăng nhập tài khoản trước!", "Chưa đăng nhập", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String svId = txtSearchMaSV.getText().trim().toUpperCase();
        new CreditRegistrationDialog(ownerSupplier.get(), client, svId, () -> loadStudentPortal(svId)).setVisible(true);
    }

    private void submitAppeal() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) {
            JOptionPane.showMessageDialog(this, "Vui lòng đăng nhập tài khoản trước!", "Chưa đăng nhập", JOptionPane.WARNING_MESSAGE);
            return;
        }
        JTextField txtCourse = new JTextField("INT1339");
        JTextArea txtReason = new JTextArea("Em đề nghị phúc khảo lại bài thi học phần.", 4, 24);
        JPanel form = new JPanel(new BorderLayout(6, 6));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Mã học phần:"));
        top.add(txtCourse);
        form.add(top, BorderLayout.NORTH);
        form.add(new JScrollPane(txtReason), BorderLayout.CENTER);

        if (JOptionPane.showConfirmDialog(this, form, "Gửi Đơn Phúc Khảo", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            String svId = txtSearchMaSV.getText().trim().toUpperCase();
            new SwingWorker<String, Void>() {
                private Exception err;
                @Override protected String doInBackground() {
                    try { return client.submitGradeAppeal(svId, txtCourse.getText().trim(), txtReason.getText().trim()); }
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

    private void downloadSyllabusChunked() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) {
            JOptionPane.showMessageDialog(this, "Vui lòng đăng nhập tài khoản trước!", "Chưa đăng nhập", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String course = JOptionPane.showInputDialog(this, "Nhập Mã Học Phần muốn tải đề cương (VD: INT1339):", "INT1339");
        if (course == null || course.isBlank()) return;

        JDialog dlg = new JDialog(ownerSupplier.get(), "Đang tải đề cương phân mảnh RUDP...", false);
        JProgressBar bar = new JProgressBar(0, 100);
        bar.setStringPainted(true);
        dlg.add(bar);
        dlg.setSize(360, 80);
        dlg.setLocationRelativeTo(this);
        dlg.setVisible(true);

        new SwingWorker<String, Integer>() {
            private Exception err;
            @Override protected String doInBackground() {
                try {
                    return client.downloadCourseMaterialChunked(course.trim(), (idx, total, msg) -> {
                        int pct = total > 0 ? (int) ((idx * 100.0) / total) : 100;
                        publish(pct);
                    });
                } catch (Exception ex) {
                    err = ex;
                    return null;
                }
            }
            @Override protected void process(List<Integer> chunks) {
                if (!chunks.isEmpty()) bar.setValue(chunks.get(chunks.size() - 1));
            }
            @Override protected void done() {
                dlg.dispose();
                if (err != null) {
                    JOptionPane.showMessageDialog(StudentPortalPanel.this, err.getMessage(), "Lỗi tải đề cương", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                try {
                    JTextArea area = new JTextArea(get(), 18, 60);
                    area.setEditable(false);
                    area.setLineWrap(true);
                    area.setWrapStyleWord(true);
                    JOptionPane.showMessageDialog(StudentPortalPanel.this, new JScrollPane(area),
                            "Đề cương học phần " + course.toUpperCase(), JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ignored) {}
            }
        }.execute();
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
