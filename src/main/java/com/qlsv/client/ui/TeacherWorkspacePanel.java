package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.model.PageResult;
import com.qlsv.model.StudentData;
import com.qlsv.model.StudentResult;
import com.qlsv.model.UserAccount;
import com.qlsv.util.ExcelExporter;
import com.qlsv.util.ExcelImporter;
import com.qlsv.util.InputValidator;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Tab 2: Quản Lý Đào Tạo & Nhập Điểm Sinh Viên (Chuẩn Đề tài 12: Mã SV, Họ tên, Toán, Văn, Tiếng Anh -> ĐTB = (T+V+A)/3).
 */
public class TeacherWorkspacePanel extends JPanel {

    private static final Color PTIT_RED = new Color(200, 16, 46);

    private final Supplier<UDPClient> clientSupplier;
    private final Supplier<Frame> ownerSupplier;
    private final Consumer<String> onResultHighlight;
    private final Runnable onDataMutated;

    private final JTextField txtMaSV = new JTextField(12);
    private final JTextField txtHoTen = new JTextField(18);
    private final JTextField txtClass = new JTextField("D21CQCN01-N", 12);
    private final JTextField txtMath = new JTextField(6);
    private final JTextField txtLit = new JTextField(6);
    private final JTextField txtEng = new JTextField(6);

    private final JTextField txtSearch = new JTextField(16);
    private final JComboBox<String> cbRankFilter = new JComboBox<>(
            new String[]{"Tất cả xếp loại", "Xuất sắc", "Giỏi", "Khá", "Trung bình", "Yếu"});
    private final JLabel lblPageInfo = new JLabel("Trang 1/1 (0 SV)");
    private final JLabel lblLatestServerResult = new JLabel("Chờ gửi dữ liệu sinh viên lên Server...");

    private DefaultTableModel tableModel;
    private JTable table;
    private int currentPage = 1;
    private int totalPages = 1;
    private static final int PAGE_SIZE = 20;
    private List<StudentResult> currentList = new ArrayList<>();

    public TeacherWorkspacePanel(Supplier<UDPClient> clientSupplier,
                                 Supplier<Frame> ownerSupplier,
                                 Consumer<String> onResultHighlight,
                                 Runnable onDataMutated) {
        this.clientSupplier = clientSupplier;
        this.ownerSupplier = ownerSupplier;
        this.onResultHighlight = onResultHighlight;
        this.onDataMutated = onDataMutated;
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(10, 10));
        setBackground(new Color(246, 248, 252));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // Top Input Form (Đề tài 12)
        JPanel formCard = new JPanel(new GridBagLayout());
        formCard.setBackground(Color.WHITE);
        formCard.setBorder(BorderFactory.createTitledBorder("Nhập Thông Tin & Điểm Sinh Viên (Toán, Văn, Tiếng Anh -> ĐTB = (T+V+A)/3)"));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 6, 5, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        txtMaSV.setName("txtMaSV");
        txtHoTen.setName("txtHoTen");
        txtClass.setName("txtClass");
        txtMath.setName("txtToan");
        txtLit.setName("txtVan");
        txtEng.setName("txtAnh");

        gbc.gridy = 0;
        gbc.gridx = 0; formCard.add(new JLabel("Mã SV (*):"), gbc);
        gbc.gridx = 1; gbc.weightx = 0.5; formCard.add(txtMaSV, gbc);
        gbc.gridx = 2; gbc.weightx = 0.0; formCard.add(new JLabel("Họ và Tên (*):"), gbc);
        gbc.gridx = 3; gbc.weightx = 1.0; formCard.add(txtHoTen, gbc);
        gbc.gridx = 4; gbc.weightx = 0.0; formCard.add(new JLabel("Lớp:"), gbc);
        gbc.gridx = 5; gbc.weightx = 0.5; formCard.add(txtClass, gbc);

        gbc.gridy = 1;
        gbc.gridx = 0; gbc.weightx = 0.0; formCard.add(new JLabel("Điểm Toán (*):"), gbc);
        gbc.gridx = 1; gbc.weightx = 0.5; formCard.add(txtMath, gbc);
        gbc.gridx = 2; gbc.weightx = 0.0; formCard.add(new JLabel("Điểm Văn (*):"), gbc);
        gbc.gridx = 3; gbc.weightx = 0.5; formCard.add(txtLit, gbc);
        gbc.gridx = 4; gbc.weightx = 0.0; formCard.add(new JLabel("Tiếng Anh (*):"), gbc);
        gbc.gridx = 5; gbc.weightx = 0.5; formCard.add(txtEng, gbc);

        JPanel formBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        formBtns.setOpaque(false);
        JButton btnSend = makeBtn("GỬI SERVER (MÃ HÓA DES & TÍNH ĐTB)", PTIT_RED);
        btnSend.setName("btnSendStudent");
        btnSend.addActionListener(e -> submitStudent());

        JButton btnClear = makeBtn("Làm mới ô nhập", new Color(108, 117, 125));
        btnClear.addActionListener(e -> clearForm());

        JButton btnDelete = makeBtn("Xóa SV đã chọn", new Color(180, 35, 45));
        btnDelete.addActionListener(e -> deleteSelectedStudent());

        formBtns.add(btnSend);
        formBtns.add(btnClear);
        formBtns.add(btnDelete);

        lblLatestServerResult.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblLatestServerResult.setForeground(new Color(0, 120, 70));
        formBtns.add(lblLatestServerResult);

        gbc.gridy = 2; gbc.gridx = 0; gbc.gridwidth = 6;
        formCard.add(formBtns, gbc);

        add(formCard, BorderLayout.NORTH);

        // Center Table & Toolbar
        JPanel center = new JPanel(new BorderLayout(6, 6));
        center.setOpaque(false);

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        toolbar.setBackground(Color.WHITE);
        toolbar.setBorder(BorderFactory.createLineBorder(new Color(225, 228, 235)));
        toolbar.add(new JLabel("Tìm kiếm:"));
        toolbar.add(txtSearch);
        toolbar.add(cbRankFilter);

        JButton btnSearch = makeBtn("Tìm / Tải lại", new Color(13, 110, 253));
        btnSearch.addActionListener(e -> { currentPage = 1; loadStudentsPage(); });
        toolbar.add(btnSearch);

        JButton btnTemplate = makeBtn("Tải Mẫu Excel", new Color(75, 85, 99));
        btnTemplate.addActionListener(e -> downloadTemplate());
        toolbar.add(btnTemplate);

        JButton btnImport = makeBtn("Nhập Excel", new Color(0, 123, 130));
        btnImport.addActionListener(e -> importExcel());
        toolbar.add(btnImport);

        JButton btnExport = makeBtn("Xuất Excel", new Color(25, 135, 84));
        btnExport.addActionListener(e -> exportExcel());
        toolbar.add(btnExport);

        center.add(toolbar, BorderLayout.NORTH);

        String[] cols = {"Mã SV", "Họ và Tên", "Lớp", "Toán", "Văn", "Tiếng Anh", "Điểm TB", "GPA 4", "Điểm Chữ", "Xếp Loại", "Trạng Thái"};
        tableModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(tableModel);
        table.setRowHeight(26);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && table.getSelectedRow() >= 0) {
                populateFormFromRow(table.getSelectedRow());
            }
        });
        center.add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel pagingBar = new JPanel(new BorderLayout(8, 4));
        pagingBar.setOpaque(false);

        JPanel leftOps = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        leftOps.setOpaque(false);
        JButton btnTranscript = makeBtn("Bảng Điểm Tín Chỉ SV", new Color(111, 66, 193));
        btnTranscript.addActionListener(e -> openTranscriptDialog());
        JButton btnAppeals = makeBtn("Xử Lý Phúc Khảo", new Color(220, 120, 0));
        btnAppeals.addActionListener(e -> openAppealsDialog());
        JButton btnScholarship = makeBtn("Học Bổng & Cảnh Báo", new Color(13, 110, 253));
        btnScholarship.addActionListener(e -> showScholarshipAndWarningReport());
        JButton btnUploadMat = makeBtn("Đăng Đề Cương HP", new Color(0, 123, 130));
        btnUploadMat.addActionListener(e -> uploadSyllabus());
        leftOps.add(btnTranscript);
        leftOps.add(btnAppeals);
        leftOps.add(btnScholarship);
        leftOps.add(btnUploadMat);

        JPanel rightPaging = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        rightPaging.setOpaque(false);
        JButton btnPrev = new JButton("« Trước");
        btnPrev.addActionListener(e -> { if (currentPage > 1) { currentPage--; loadStudentsPage(); } });
        JButton btnNext = new JButton("Sau »");
        btnNext.addActionListener(e -> { if (currentPage < totalPages) { currentPage++; loadStudentsPage(); } });
        rightPaging.add(btnPrev);
        rightPaging.add(lblPageInfo);
        rightPaging.add(btnNext);

        pagingBar.add(leftOps, BorderLayout.WEST);
        pagingBar.add(rightPaging, BorderLayout.EAST);
        center.add(pagingBar, BorderLayout.SOUTH);

        add(center, BorderLayout.CENTER);
    }

    private JButton makeBtn(String text, Color bg) {
        JButton b = new JButton(text);
        b.setBackground(bg);
        b.setForeground(Color.WHITE);
        b.setFont(new Font("Segoe UI", Font.BOLD, 12));
        b.setFocusPainted(false);
        return b;
    }

    private void clearForm() {
        txtMaSV.setText("");
        txtHoTen.setText("");
        txtMath.setText("");
        txtLit.setText("");
        txtEng.setText("");
    }

    private void populateFormFromRow(int row) {
        txtMaSV.setText(String.valueOf(tableModel.getValueAt(row, 0)));
        txtHoTen.setText(String.valueOf(tableModel.getValueAt(row, 1)));
        txtClass.setText(String.valueOf(tableModel.getValueAt(row, 2)));
        txtMath.setText(String.valueOf(tableModel.getValueAt(row, 3)));
        txtLit.setText(String.valueOf(tableModel.getValueAt(row, 4)));
        txtEng.setText(String.valueOf(tableModel.getValueAt(row, 5)));
    }

    private void submitStudent() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) {
            JOptionPane.showMessageDialog(this, "Vui lòng đăng nhập tài khoản Giảng viên/Admin trước khi gửi dữ liệu!",
                    "Yêu cầu đăng nhập", JOptionPane.WARNING_MESSAGE);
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
            if (!txtClass.getText().trim().isEmpty()) {
                data.setClassName(txtClass.getText().trim());
            }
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
                        String msg = String.format("Kết quả Server trả về: [%s] %s | ĐTB = %.2f (%s)",
                                res.getStudentId(), res.getFullName(), res.getAverageScore(), res.getAcademicRank());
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
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) return;
        int row = table.getSelectedRow();
        String id = row >= 0 ? String.valueOf(tableModel.getValueAt(row, 0)) : txtMaSV.getText().trim();
        if (id.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn sinh viên cần xóa!");
            return;
        }
        if (JOptionPane.showConfirmDialog(this, "Xác nhận xóa hồ sơ sinh viên " + id + "?",
                "Xác nhận xóa", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        new SwingWorker<Boolean, Void>() {
            private Exception err;
            @Override protected Boolean doInBackground() {
                try { return client.deleteStudent(id); }
                catch (Exception ex) { err = ex; return false; }
            }
            @Override protected void done() {
                if (err != null) {
                    JOptionPane.showMessageDialog(TeacherWorkspacePanel.this, err.getMessage(), "Lỗi xóa", JOptionPane.ERROR_MESSAGE);
                } else {
                    loadStudentsPage();
                }
            }
        }.execute();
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
                try { return client.getStudentsPage(currentPage, PAGE_SIZE, q); }
                catch (Exception ex) { err = ex; return null; }
            }
            @Override protected void done() {
                if (err != null) {
                    lblPageInfo.setText("Lỗi tải trang: " + err.getMessage());
                    return;
                }
                try {
                    PageResult<StudentResult> page = get();
                    if (page == null) return;
                    totalPages = Math.max(1, page.getTotalPages());
                    currentList = page.getItems() != null ? page.getItems() : new ArrayList<>();
                    renderTable();
                    lblPageInfo.setText(String.format("Trang %d/%d (Tổng %d SV)",
                            page.getCurrentPage(), totalPages, page.getTotalItems()));
                } catch (Exception ignored) {}
            }
        }.execute();
    }

    private void renderTable() {
        tableModel.setRowCount(0);
        String rankFilter = String.valueOf(cbRankFilter.getSelectedItem());
        for (StudentResult s : currentList) {
            if (!"Tất cả xếp loại".equals(rankFilter) && !rankFilter.equalsIgnoreCase(s.getAcademicRank())) {
                continue;
            }
            tableModel.addRow(new Object[]{
                    s.getStudentId(), s.getFullName(), s.getClassName(),
                    s.getScoreMath(), s.getScoreLiterature(), s.getScoreEnglish(),
                    s.getAverageScore(), s.getGpa4(), s.getLetterGrade(),
                    s.getAcademicRank(), s.getAcademicStatus()
            });
        }
    }

    private void downloadTemplate() {
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File("Mau_Nhap_Diem_SV_PTIT.xlsx"));
        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                ExcelImporter.createSampleTemplate(fc.getSelectedFile());
                JOptionPane.showMessageDialog(this, "Đã tạo file mẫu thành công: " + fc.getSelectedFile().getAbsolutePath());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Lỗi tạo file mẫu: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void importExcel() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) return;
        JFileChooser fc = new JFileChooser();
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File file = fc.getSelectedFile();
            new SwingWorker<Integer, Void>() {
                private Exception err;
                @Override protected Integer doInBackground() {
                    try {
                        List<StudentData> list = ExcelImporter.importStudentsFromExcel(file);
                        return client.importStudentsFromExcel(list);
                    } catch (Exception ex) {
                        err = ex;
                        return 0;
                    }
                }
                @Override protected void done() {
                    if (err != null) {
                        JOptionPane.showMessageDialog(TeacherWorkspacePanel.this, err.getMessage(), "Lỗi Import Excel", JOptionPane.ERROR_MESSAGE);
                    } else {
                        try {
                            JOptionPane.showMessageDialog(TeacherWorkspacePanel.this, "Đã import thành công " + get() + " sinh viên!");
                            loadStudentsPage();
                        } catch (Exception ignored) {}
                    }
                }
            }.execute();
        }
    }

    private void exportExcel() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) return;
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File("DanhSachSinhVien_PTIT.xlsx"));
        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File dest = fc.getSelectedFile();
            new SwingWorker<File, Void>() {
                private Exception err;
                @Override protected File doInBackground() {
                    try {
                        List<StudentResult> all = client.getAllStudents();
                        return ExcelExporter.exportStudentsToExcel(all, dest);
                    } catch (Exception ex) {
                        err = ex;
                        return null;
                    }
                }
                @Override protected void done() {
                    if (err != null) {
                        JOptionPane.showMessageDialog(TeacherWorkspacePanel.this, err.getMessage(), "Lỗi xuất Excel", JOptionPane.ERROR_MESSAGE);
                    } else {
                        try {
                            JOptionPane.showMessageDialog(TeacherWorkspacePanel.this, "Đã xuất Excel ra: " + get().getAbsolutePath());
                        } catch (Exception ignored) {}
                    }
                }
            }.execute();
        }
    }

    private void openTranscriptDialog() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) return;
        int row = table.getSelectedRow();
        String id = row >= 0 ? String.valueOf(tableModel.getValueAt(row, 0)) : txtMaSV.getText().trim();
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

    private void showScholarshipAndWarningReport() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) return;
        new SwingWorker<List<StudentResult>, Void>() {
            private Exception err;
            @Override protected List<StudentResult> doInBackground() {
                try { return client.getAllStudents(); }
                catch (Exception ex) { err = ex; return null; }
            }
            @Override protected void done() {
                if (err != null) {
                    JOptionPane.showMessageDialog(TeacherWorkspacePanel.this, err.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                try {
                    List<StudentResult> all = get();
                    DefaultTableModel mHb = new DefaultTableModel(new String[]{"Mã SV", "Họ Tên", "ĐTB", "Hạng Học Bổng"}, 0);
                    DefaultTableModel mCb = new DefaultTableModel(new String[]{"Mã SV", "Họ Tên", "ĐTB", "Trạng Thái"}, 0);
                    for (StudentResult s : all) {
                        if (s.isScholarshipEligible()) {
                            mHb.addRow(new Object[]{s.getStudentId(), s.getFullName(), s.getAverageScore(), s.getScholarshipTier()});
                        }
                        if (s.getAverageScore() < 5.0) {
                            mCb.addRow(new Object[]{s.getStudentId(), s.getFullName(), s.getAverageScore(), s.getAcademicStatus()});
                        }
                    }
                    JTabbedPane tabs = new JTabbedPane();
                    tabs.addTab("Học bổng KKHT (" + mHb.getRowCount() + ")", new JScrollPane(new JTable(mHb)));
                    tabs.addTab("Cảnh báo Học vụ (" + mCb.getRowCount() + ")", new JScrollPane(new JTable(mCb)));
                    JDialog dlg = new JDialog(ownerSupplier.get(), "Báo cáo Học bổng & Cảnh báo Học vụ", true);
                    dlg.setSize(720, 420);
                    dlg.setLocationRelativeTo(TeacherWorkspacePanel.this);
                    dlg.add(tabs);
                    dlg.setVisible(true);
                } catch (Exception ignored) {}
            }
        }.execute();
    }

    private void uploadSyllabus() {
        UDPClient client = clientSupplier.get();
        if (client == null || client.getCurrentUser() == null) return;
        JTextField txtCourse = new JTextField("INT1339");
        JTextArea txtContent = new JTextArea(8, 36);
        JPanel p = new JPanel(new BorderLayout(6, 6));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Mã học phần:"));
        top.add(txtCourse);
        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(txtContent), BorderLayout.CENTER);
        if (JOptionPane.showConfirmDialog(this, p, "Đăng Đề Cương Học Phần (Lưu SQL)", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            new SwingWorker<String, Void>() {
                private Exception err;
                @Override protected String doInBackground() {
                    try { return client.uploadCourseMaterial(txtCourse.getText().trim(), txtContent.getText()); }
                    catch (Exception ex) { err = ex; return null; }
                }
                @Override protected void done() {
                    if (err != null) {
                        JOptionPane.showMessageDialog(TeacherWorkspacePanel.this, err.getMessage(), "Lỗi đăng đề cương", JOptionPane.ERROR_MESSAGE);
                    } else {
                        try { JOptionPane.showMessageDialog(TeacherWorkspacePanel.this, get()); } catch (Exception ignored) {}
                    }
                }
            }.execute();
        }
    }
}
