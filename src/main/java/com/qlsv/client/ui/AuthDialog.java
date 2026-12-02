package com.qlsv.client.ui;

import com.qlsv.client.UDPClient;
import com.qlsv.model.UserAccount;

import javax.swing.*;
import java.awt.*;
import java.util.function.Consumer;

/**
 * Hộp thoại Xác thực & Quản lý Tài khoản 3 Tab (Đăng nhập / Đăng ký PBKDF2-HMAC-SHA256 / Đổi mật khẩu).
 */
public class AuthDialog extends JDialog {

    private static final Color PTIT_RED = new Color(200, 16, 46);

    private final UDPClient client;
    private final Consumer<UserAccount> onAuthenticated;

    public AuthDialog(Frame owner, UDPClient client, int initialTabIndex, Consumer<UserAccount> onAuthenticated) {
        super(owner, "XÁC THỰC TÀI KHOẢN PTIT (PBKDF2-HMAC-SHA256 + 16B SALT)", true);
        this.client = client;
        this.onAuthenticated = onAuthenticated;
        setSize(520, 460);
        setLocationRelativeTo(owner);
        initUI(initialTabIndex);
    }

    private void initUI(int initialTabIndex) {
        if (client == null) {
            JOptionPane.showMessageDialog(getOwner(), "Vui lòng kết nối Server (Bước 1) trước khi đăng nhập!",
                    "Chưa kết nối Server", JOptionPane.WARNING_MESSAGE);
            dispose();
            return;
        }

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(new Font("Segoe UI", Font.BOLD, 12));
        tabs.addTab("1. Đăng Nhập", createLoginTab());
        tabs.addTab("2. Đăng Ký Mới", createRegisterTab());
        tabs.addTab("3. Đổi Mật Khẩu", createChangePasswordTab());

        if (initialTabIndex >= 0 && initialTabIndex < tabs.getTabCount()) {
            tabs.setSelectedIndex(initialTabIndex);
        }
        add(tabs);
    }

    private JPanel createLoginTab() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 8, 8, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JTextField txtUser = new JTextField(20);
        JPasswordField txtPass = new JPasswordField(20);
        JLabel lblFeedback = new JLabel("Nhập tài khoản (VD tài khoản mẫu trên H2: admin, gv01, sv001).");
        lblFeedback.setFont(new Font("Segoe UI", Font.ITALIC, 11));
        lblFeedback.setForeground(new Color(90, 98, 110));

        gbc.gridx = 0; gbc.gridy = 0; p.add(new JLabel("Tên đăng nhập:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1.0; p.add(txtUser, gbc);
        gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0.0; p.add(new JLabel("Mật khẩu:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1.0; p.add(txtPass, gbc);

        JButton btnLogin = new JButton("ĐĂNG NHẬP HỆ THỐNG");
        btnLogin.setBackground(PTIT_RED);
        btnLogin.setForeground(Color.WHITE);
        btnLogin.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btnLogin.setFocusPainted(false);

        Runnable doLogin = () -> {
            String u = txtUser.getText().trim();
            String pw = new String(txtPass.getPassword());
            if (u.isEmpty() || pw.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Vui lòng nhập đầy đủ Tên đăng nhập và Mật khẩu!",
                        "Thiếu thông tin", JOptionPane.WARNING_MESSAGE);
                return;
            }
            btnLogin.setEnabled(false);
            new SwingWorker<UserAccount, Void>() {
                private Exception err;
                @Override protected UserAccount doInBackground() {
                    try { return client.login(u, pw); }
                    catch (Exception ex) { err = ex; return null; }
                }
                @Override protected void done() {
                    btnLogin.setEnabled(true);
                    if (err != null) {
                        lblFeedback.setForeground(PTIT_RED);
                        lblFeedback.setText(err.getMessage());
                        JOptionPane.showMessageDialog(AuthDialog.this, err.getMessage(), "Đăng nhập thất bại", JOptionPane.ERROR_MESSAGE);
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
        txtPass.addActionListener(e -> doLogin.run());

        gbc.gridx = 0; gbc.gridy = 2; gbc.gridwidth = 2;
        p.add(btnLogin, gbc);
        gbc.gridy = 3;
        p.add(lblFeedback, gbc);
        return p;
    }

    private JPanel createRegisterTab() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createEmptyBorder(14, 22, 14, 22));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 6, 5, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JTextField txtUser = new JTextField(18);
        JPasswordField txtPass = new JPasswordField(18);
        JComboBox<String> cbRole = new JComboBox<>(new String[]{"HOCSINH", "GIANGVIEN"});
        JTextField txtSvId = new JTextField(18);
        JTextField txtFullName = new JTextField(18);
        JTextField txtEmail = new JTextField(18);
        JTextField txtInvite = new JTextField(18);

        int row = 0;
        addFormRow(p, gbc, row++, "Tên đăng nhập:", txtUser);
        addFormRow(p, gbc, row++, "Mật khẩu (>= 6 ký tự):", txtPass);
        addFormRow(p, gbc, row++, "Vai trò:", cbRole);
        addFormRow(p, gbc, row++, "Mã SV (bắt buộc nếu là SV):", txtSvId);
        addFormRow(p, gbc, row++, "Họ và tên:", txtFullName);
        addFormRow(p, gbc, row++, "Email:", txtEmail);
        addFormRow(p, gbc, row++, "Mã mời Giảng viên:", txtInvite);

        JButton btnReg = new JButton("ĐĂNG KÝ TÀI KHOẢN (PBKDF2-HMAC-SHA256)");
        btnReg.setBackground(new Color(0, 120, 70));
        btnReg.setForeground(Color.WHITE);
        btnReg.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnReg.setFocusPainted(false);
        btnReg.addActionListener(e -> {
            String u = txtUser.getText().trim();
            String pw = new String(txtPass.getPassword());
            String role = String.valueOf(cbRole.getSelectedItem());
            String svId = txtSvId.getText().trim().toUpperCase();
            String name = txtFullName.getText().trim();
            String email = txtEmail.getText().trim();
            String invite = txtInvite.getText().trim();

            btnReg.setEnabled(false);
            new SwingWorker<UserAccount, Void>() {
                private Exception err;
                @Override protected UserAccount doInBackground() {
                    try {
                        return client.registerAccount(u, pw, role, svId, name, email, invite);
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
        });

        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 2;
        p.add(btnReg, gbc);
        return p;
    }

    private JPanel createChangePasswordTab() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(7, 8, 7, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JTextField txtUser = new JTextField(client.getCurrentUser() != null ? client.getCurrentUser().getUsername() : "", 18);
        JPasswordField txtOld = new JPasswordField(18);
        JPasswordField txtNew = new JPasswordField(18);

        int row = 0;
        addFormRow(p, gbc, row++, "Tên đăng nhập:", txtUser);
        addFormRow(p, gbc, row++, "Mật khẩu hiện tại:", txtOld);
        addFormRow(p, gbc, row++, "Mật khẩu mới:", txtNew);

        JButton btnChange = new JButton("CẬP NHẬT MẬT KHẨU");
        btnChange.setBackground(new Color(13, 110, 253));
        btnChange.setForeground(Color.WHITE);
        btnChange.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnChange.setFocusPainted(false);
        btnChange.addActionListener(e -> {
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
        });

        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 2;
        p.add(btnChange, gbc);
        return p;
    }

    private void addFormRow(JPanel panel, GridBagConstraints gbc, int row, String label, JComponent field) {
        gbc.gridwidth = 1;
        gbc.gridy = row;
        gbc.gridx = 0;
        gbc.weightx = 0.0;
        panel.add(new JLabel(label), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        panel.add(field, gbc);
    }
}
