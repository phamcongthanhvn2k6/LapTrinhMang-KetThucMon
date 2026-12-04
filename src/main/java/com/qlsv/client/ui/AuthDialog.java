package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.model.UserAccount;
import com.qlsv.ui.UiTheme;
import com.qlsv.ui.WrapLayout;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.function.Consumer;

/**
 * ============================================================================
 * FILE: AuthDialog.java
 * NGƯỜI PHỤ TRÁCH: Dương Trung Dũng (MSSV: N24DTCN017) - Thành viên (7%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Hộp thoại Xác thực & Quản lý Tài khoản 3 Tab tách biệt khỏi ClientGUI:
 *      (1) Đăng nhập hệ thống (kèm chip điền nhanh Giảng viên / Sinh viên SV001 / Admin),
 *      (2) Đăng ký tài khoản mới (PBKDF2-HMAC-SHA256 + Salt 16B, kiểm tra Mã SV / Mã mời GV),
 *      (3) Đổi mật khẩu tài khoản hiện có.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - createLoginTab(), createRegisterTab(), createChangePasswordTab(): Dựng từng Tab nghiệp vụ
 *      và ẩn/hiện động ô nhập Mã SV hoặc Mã mời Giảng viên theo vai trò đã chọn.
 *    - performLoginAsync(), performRegisterAsync(), performChangePassAsync(): Gửi gói LOGIN,
 *      REGISTER_ACCOUNT, CHANGE_PASSWORD qua SwingWorker để không chặn giao diện.
 *
 * 3. ĐIỂM CẦN LƯU Ý KHI BẢO VỆ / VẤN ĐÁP:
 *    - Nếu Server chưa kết nối DB ở Bước 2, AuthDialog chủ động chặn mở và nhắc hoàn tất Bước 2.
 *    - Sinh viên tự đăng ký bắt buộc phải nhập đúng Mã SV đã tồn tại trong bảng SinhVien.
 * ============================================================================
 */
public class AuthDialog extends JDialog {

    private final UDPClient client;
    private final Consumer<UserAccount> onAuthenticated;

    public AuthDialog(Frame owner, UDPClient client, int initialTabIndex, Consumer<UserAccount> onAuthenticated) {
        super(owner, "XÁC THỰC TÀI KHOẢN PTIT (PBKDF2-HMAC-SHA256)", true);
        this.client = client;
        this.onAuthenticated = onAuthenticated;
        setSize(540, 490);
        setLocationRelativeTo(owner);
        initUI(initialTabIndex);
    }

    private void initUI(int initialTabIndex) {
        if (client == null || !client.isServerDbConnected()) {
            JOptionPane.showMessageDialog(getOwner(),
                    client == null
                            ? "Vui lòng hoàn tất Bước 1 (Kết nối Server) và Bước 2 (Kết nối SQL) trước khi Đăng nhập / Đăng ký!"
                            : "Server chưa kết nối CSDL SQL! Vui lòng hoàn tất Bước 2 trước khi Đăng nhập / Đăng ký.",
                    "Chưa sẵn sàng xác thực", JOptionPane.WARNING_MESSAGE);
            SwingUtilities.invokeLater(this::dispose);
            return;
        }

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(UiTheme.BG_CANVAS);

        JPanel banner = new JPanel(new GridLayout(2, 1, 2, 2));
        banner.setBackground(UiTheme.PTIT_RED);
        banner.setBorder(new EmptyBorder(12, 18, 12, 18));
        JLabel t = new JLabel("CỔNG XÁC THỰC ĐỊNH DANH PTIT");
        t.setFont(UiTheme.FONT_SUBTITLE);
        t.setForeground(Color.WHITE);
        JLabel s = new JLabel("Mật khẩu được bảo vệ bằng PBKDF2-HMAC-SHA256 + 16-byte Salt trên Server");
        s.setFont(UiTheme.FONT_SMALL);
        s.setForeground(new Color(255, 228, 232));
        banner.add(t);
        banner.add(s);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(UiTheme.FONT_SMALL_BOLD);
        tabs.addTab("1. Đăng Nhập", createLoginTab());
        tabs.addTab("2. Đăng Ký Mới", createRegisterTab());
        tabs.addTab("3. Đổi Mật Khẩu", createChangePasswordTab());

        if (initialTabIndex >= 0 && initialTabIndex < tabs.getTabCount()) {
            tabs.setSelectedIndex(initialTabIndex);
        }

        root.add(banner, BorderLayout.NORTH);
        root.add(tabs, BorderLayout.CENTER);
        add(root);
    }

    private JPanel createLoginTab() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Color.WHITE);
        p.setBorder(new EmptyBorder(18, 24, 18, 24));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JTextField txtUser = new JTextField(20);
        JPasswordField txtPass = new JPasswordField(20);
        UiTheme.styleField(txtUser, "Nhập tên đăng nhập (VD: giangvien, student, admin)");
        UiTheme.stylePasswordField(txtPass, "Nhập mật khẩu tài khoản");

        JLabel lblFeedback = new JLabel("<html><i>Mẹo: Bấm nút điền nhanh bên dưới để thử nghiệm nhanh các vai trò mẫu.</i></html>");
        lblFeedback.setFont(UiTheme.FONT_SMALL);
        lblFeedback.setForeground(UiTheme.TEXT_MUTED);

        addFormRow(p, gbc, 0, "Tên đăng nhập:", txtUser);
        addFormRow(p, gbc, 1, "Mật khẩu:", txtPass);

        // Quick-fill demo chips (no security bypass — fills fields & lets server verify)
        JPanel quickRow = new JPanel(new WrapLayout(FlowLayout.LEFT, 6, 2));
        quickRow.setOpaque(false);
        JLabel lblQuick = new JLabel("Điền mẫu:");
        lblQuick.setFont(UiTheme.FONT_TINY_BOLD);
        lblQuick.setForeground(UiTheme.TEXT_MUTED);
        quickRow.add(lblQuick);
        quickRow.add(makeQuickFillChip("Giảng viên", "giangvien", "ptit123", txtUser, txtPass));
        quickRow.add(makeQuickFillChip("Sinh viên (SV001)", "student", "ptit123", txtUser, txtPass));
        quickRow.add(makeQuickFillChip("Admin", "admin", "admin123", txtUser, txtPass));

        gbc.gridx = 0; gbc.gridy = 2; gbc.gridwidth = 2;
        p.add(quickRow, gbc);

        JButton btnLogin = UiTheme.primaryButton("ĐĂNG NHẬP HỆ THỐNG");
        btnLogin.setFont(UiTheme.FONT_BODY_BOLD);

        Runnable doLogin = () -> {
            String u = txtUser.getText().trim();
            String pw = new String(txtPass.getPassword());
            if (u.isEmpty() || pw.isEmpty()) {
                lblFeedback.setForeground(UiTheme.DANGER);
                lblFeedback.setText("Vui lòng nhập đầy đủ Tên đăng nhập và Mật khẩu!");
                return;
            }
            btnLogin.setEnabled(false);
            lblFeedback.setForeground(UiTheme.INFO);
            lblFeedback.setText("Đang xác thực trên máy chủ RUDP...");
            new SwingWorker<UserAccount, Void>() {
                private Exception err;
                @Override protected UserAccount doInBackground() {
                    try { return client.login(u, pw); }
                    catch (Exception ex) { err = ex; return null; }
                }
                @Override protected void done() {
                    btnLogin.setEnabled(true);
                    if (err != null) {
                        lblFeedback.setForeground(UiTheme.DANGER);
                        lblFeedback.setText("<html>" + err.getMessage() + "</html>");
                        return;
                    }
                    try {
                        UserAccount acc = get();
                        if (acc != null) {
                            if (onAuthenticated != null) onAuthenticated.accept(acc);
                            dispose();
                        }
                    } catch (Exception ignored) {}
                }
            }.execute();
        };

        btnLogin.addActionListener(e -> doLogin.run());
        txtUser.addActionListener(e -> txtPass.requestFocusInWindow());
        txtPass.addActionListener(e -> doLogin.run());

        gbc.gridy = 3;
        p.add(btnLogin, gbc);
        gbc.gridy = 4;
        p.add(lblFeedback, gbc);
        return p;
    }

    private JButton makeQuickFillChip(String label, String user, String pass, JTextField uField, JPasswordField pField) {
        JButton chip = UiTheme.chipButton(label);
        chip.setToolTipText("Điền mẫu " + user + " (vẫn qua xác thực Server)");
        chip.addActionListener(e -> {
            uField.setText(user);
            pField.setText(pass);
        });
        return chip;
    }

    private JPanel createRegisterTab() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Color.WHITE);
        p.setBorder(new EmptyBorder(14, 22, 14, 22));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 6, 5, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JTextField txtUser = new JTextField(18);
        JPasswordField txtPass = new JPasswordField(18);
        JComboBox<String> cbRole = new JComboBox<>(new String[]{"HOCSINH", "GIANGVIEN"});
        JLabel lblSvId = new JLabel("Mã Sinh Viên:");
        lblSvId.setFont(UiTheme.FONT_BODY_BOLD);
        JTextField txtSvId = new JTextField(18);
        JTextField txtFullName = new JTextField(18);
        JTextField txtEmail = new JTextField(18);
        JLabel lblInvite = new JLabel("Mã mời Giảng viên:");
        lblInvite.setFont(UiTheme.FONT_BODY_BOLD);
        JTextField txtInvite = new JTextField(18);

        UiTheme.styleField(txtUser, "Tên tài khoản mới (viết liền)");
        UiTheme.stylePasswordField(txtPass, "Tối thiểu 6 ký tự");
        UiTheme.styleField(txtSvId, "VD: SV001 (phải tồn tại trong bảng SinhVien)");
        UiTheme.styleField(txtFullName, "Họ và tên đầy đủ");
        UiTheme.styleField(txtEmail, "VD: ten@ptit.edu.vn");
        UiTheme.styleField(txtInvite, "Nhập mã mời do Bộ môn cấp");

        Runnable syncRoleFields = () -> {
            boolean isTeacher = "GIANGVIEN".equals(cbRole.getSelectedItem());
            lblSvId.setVisible(!isTeacher);
            txtSvId.setVisible(!isTeacher);
            lblInvite.setVisible(isTeacher);
            txtInvite.setVisible(isTeacher);
            if (isTeacher) txtSvId.setText("");
            else txtInvite.setText("");
            p.revalidate();
            p.repaint();
        };
        cbRole.addActionListener(e -> syncRoleFields.run());

        int row = 0;
        addFormRow(p, gbc, row++, "Tên đăng nhập:", txtUser);
        addFormRow(p, gbc, row++, "Mật khẩu:", txtPass);
        addFormRow(p, gbc, row++, "Vai trò:", cbRole);
        addFormRowLabel(p, gbc, row++, lblSvId, txtSvId);
        addFormRow(p, gbc, row++, "Họ và tên:", txtFullName);
        addFormRow(p, gbc, row++, "Email:", txtEmail);
        addFormRowLabel(p, gbc, row++, lblInvite, txtInvite);
        syncRoleFields.run();

        JLabel lblRegTip = new JLabel("<html><i>Lưu ý: Sinh viên cần Mã SV đã có trên hồ sơ (có thể bấm 'Nạp 10 SV Mẫu' trên Server trước).</i></html>");
        lblRegTip.setFont(UiTheme.FONT_SMALL);
        lblRegTip.setForeground(UiTheme.TEXT_MUTED);
        gbc.gridx = 0; gbc.gridy = row++; gbc.gridwidth = 2;
        p.add(lblRegTip, gbc);

        JButton btnReg = UiTheme.successButton("ĐĂNG KÝ TÀI KHOẢN");
        btnReg.setFont(UiTheme.FONT_BODY_BOLD);
        Runnable doReg = () -> {
            btnReg.setEnabled(false);
            new SwingWorker<UserAccount, Void>() {
                private Exception err;
                @Override protected UserAccount doInBackground() {
                    try {
                        return client.registerAccount(
                                txtUser.getText().trim(),
                                new String(txtPass.getPassword()),
                                String.valueOf(cbRole.getSelectedItem()),
                                txtSvId.getText().trim().toUpperCase(),
                                txtFullName.getText().trim(),
                                txtEmail.getText().trim(),
                                txtInvite.getText().trim()
                        );
                    } catch (Exception ex) {
                        err = ex;
                        return null;
                    }
                }
                @Override protected void done() {
                    btnReg.setEnabled(true);
                    if (err != null) {
                        JOptionPane.showMessageDialog(AuthDialog.this, err.getMessage(), "Đăng ký thất bại", JOptionPane.ERROR_MESSAGE);
                        return;
                    }
                    try {
                        UserAccount acc = get();
                        if (acc != null) {
                            JOptionPane.showMessageDialog(AuthDialog.this,
                                    "Đăng ký & tự động đăng nhập thành công tài khoản '" + acc.getUsername() + "'!",
                                    "Thành công", JOptionPane.INFORMATION_MESSAGE);
                            if (onAuthenticated != null) onAuthenticated.accept(acc);
                            dispose();
                        }
                    } catch (Exception ignored) {}
                }
            }.execute();
        };
        btnReg.addActionListener(e -> doReg.run());
        txtInvite.addActionListener(e -> doReg.run());

        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 2;
        p.add(btnReg, gbc);
        return p;
    }

    private JPanel createChangePasswordTab() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Color.WHITE);
        p.setBorder(new EmptyBorder(20, 24, 20, 24));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(7, 8, 7, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JTextField txtUser = new JTextField(client.getCurrentUser() != null ? client.getCurrentUser().getUsername() : "", 18);
        JPasswordField txtOld = new JPasswordField(18);
        JPasswordField txtNew = new JPasswordField(18);
        UiTheme.styleField(txtUser, "Tên đăng nhập");
        UiTheme.stylePasswordField(txtOld, "Mật khẩu hiện tại");
        UiTheme.stylePasswordField(txtNew, "Mật khẩu mới (>= 6 ký tự)");

        int row = 0;
        addFormRow(p, gbc, row++, "Tên đăng nhập:", txtUser);
        addFormRow(p, gbc, row++, "Mật khẩu hiện tại:", txtOld);
        addFormRow(p, gbc, row++, "Mật khẩu mới:", txtNew);

        JButton btnChange = UiTheme.infoButton("CẬP NHẬT MẬT KHẨU");
        btnChange.setFont(UiTheme.FONT_BODY_BOLD);
        Runnable doChange = () -> {
            btnChange.setEnabled(false);
            new SwingWorker<String, Void>() {
                private Exception err;
                @Override protected String doInBackground() {
                    try {
                        return client.changePassword(
                                txtUser.getText().trim(),
                                new String(txtOld.getPassword()),
                                new String(txtNew.getPassword()));
                    } catch (Exception ex) {
                        err = ex;
                        return null;
                    }
                }
                @Override protected void done() {
                    btnChange.setEnabled(true);
                    if (err != null) {
                        JOptionPane.showMessageDialog(AuthDialog.this, err.getMessage(), "Lỗi đổi mật khẩu", JOptionPane.ERROR_MESSAGE);
                    } else {
                        try {
                            JOptionPane.showMessageDialog(AuthDialog.this, get(), "Thành công", JOptionPane.INFORMATION_MESSAGE);
                            dispose();
                        } catch (Exception ignored) {}
                    }
                }
            }.execute();
        };
        btnChange.addActionListener(e -> doChange.run());
        txtNew.addActionListener(e -> doChange.run());

        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 2;
        p.add(btnChange, gbc);
        return p;
    }

    private void addFormRow(JPanel panel, GridBagConstraints gbc, int row, String label, JComponent field) {
        JLabel lbl = new JLabel(label);
        lbl.setFont(UiTheme.FONT_BODY_BOLD);
        addFormRowLabel(panel, gbc, row, lbl, field);
    }

    private void addFormRowLabel(JPanel panel, GridBagConstraints gbc, int row, JLabel lbl, JComponent field) {
        gbc.gridwidth = 1;
        gbc.gridy = row;
        gbc.gridx = 0;
        gbc.weightx = 0.0;
        panel.add(lbl, gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        panel.add(field, gbc);
    }
}
