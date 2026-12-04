package com.qlsv.client.ui;

import com.qlsv.model.StudentResult;
import com.qlsv.model.StudentTranscript;
import com.qlsv.ui.UiTheme;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;

/**
 * ============================================================================
 * FILE: GpaSimulatorDialog.java
 * NGƯỜI PHỤ TRÁCH: Nguyễn Duy Quang Nhật (MSSV: N24DTCN119) - Thành viên Nòng cốt (20%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Công cụ Giả lập Điểm Mục Tiêu ("What-If Simulator") gồm 2 Tab:
 *      (1) Giả lập ĐTB 3 môn Đề tài 12 (Toán, Văn, Anh),
 *      (2) Giả lập Học phần Tín chỉ (10% CC + 20% GK + 70% CK) và tính lộ trình nâng hạng CPA.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - create3SubjectSim(): Tính trực tiếp ĐTB 3 môn và điểm cần đạt để nâng hạng Học lực.
 *    - createCreditSim(): Tính điểm chữ/GPA 4 từng học phần theo trọng số tín chỉ thời gian thực.
 * ============================================================================
 */
public class GpaSimulatorDialog extends JDialog {

    public GpaSimulatorDialog(Frame owner, StudentResult result, StudentTranscript transcript) {
        super(owner, "CÔNG CỤ GIẢ LẬP ĐIỂM MỤC TIÊU (WHAT-IF SIMULATOR)", true);
        setSize(600, 450);
        setLocationRelativeTo(owner);
        initUI(result, transcript);
    }

    private void initUI(StudentResult result, StudentTranscript transcript) {
        ((JPanel) getContentPane()).setBackground(UiTheme.BG_CANVAS);
        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(UiTheme.FONT_SMALL_BOLD);
        tabs.addTab("1. Giả lập ĐTB (Toán - Văn - Anh)", create3SubjectSim(result));
        tabs.addTab("2. Giả lập Học phần Tín chỉ (10/20/70)", createCreditSim(transcript));
        add(tabs);
    }

    private JPanel create3SubjectSim(StudentResult r) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Color.WHITE);
        p.setBorder(new EmptyBorder(20, 26, 20, 26));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 8, 8, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JTextField txtMath = new JTextField(r != null ? String.valueOf(r.getScoreMath()) : "8.0", 10);
        JTextField txtLit = new JTextField(r != null ? String.valueOf(r.getScoreLiterature()) : "7.5", 10);
        JTextField txtEng = new JTextField(r != null ? String.valueOf(r.getScoreEnglish()) : "8.5", 10);
        UiTheme.styleField(txtMath, "0–10");
        UiTheme.styleField(txtLit, "0–10");
        UiTheme.styleField(txtEng, "0–10");

        JPanel resultBox = UiTheme.createCardPanel(12, 16);
        resultBox.setBackground(UiTheme.PTIT_SOFT_RED);
        JLabel lblResult = new JLabel("ĐTB = 8.00 | Xếp loại: Giỏi");
        lblResult.setFont(new Font("Segoe UI", Font.BOLD, 16));
        lblResult.setForeground(UiTheme.PTIT_RED);
        resultBox.add(lblResult);

        Runnable calc = () -> {
            try {
                double m = Double.parseDouble(txtMath.getText().trim().replace(',', '.'));
                double l = Double.parseDouble(txtLit.getText().trim().replace(',', '.'));
                double e = Double.parseDouble(txtEng.getText().trim().replace(',', '.'));
                double avg = StudentResult.calculateAverageScore(m, l, e);
                lblResult.setForeground(UiTheme.PTIT_RED);
                lblResult.setText(String.format("ĐTB (T+V+A)/3 = %.2f  •  Xếp loại: %s",
                        avg, StudentResult.calculateRank(avg)));
            } catch (Exception ex) {
                lblResult.setForeground(UiTheme.DANGER);
                lblResult.setText("Vui lòng nhập số hợp lệ (0.0 – 10.0)");
            }
        };

        attachDocListener(calc, txtMath, txtLit, txtEng);

        int row = 0;
        addRow(p, gbc, row++, "Điểm Toán:", txtMath);
        addRow(p, gbc, row++, "Điểm Văn:", txtLit);
        addRow(p, gbc, row++, "Điểm Tiếng Anh:", txtEng);

        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 2;
        p.add(resultBox, gbc);
        calc.run();
        return p;
    }

    private JPanel createCreditSim(StudentTranscript t) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Color.WHITE);
        p.setBorder(new EmptyBorder(18, 24, 18, 24));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(7, 8, 7, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        int curCredits = t != null ? t.getRegisteredCredits() : 0;
        double curGpa4 = t != null ? t.getCumulativeGpa4() : 0.0;

        JTextField txtCc = new JTextField("9.0", 8);
        JTextField txtGk = new JTextField("8.0", 8);
        JTextField txtCk = new JTextField("8.0", 8);
        JTextField txtTc = new JTextField("3", 8);
        UiTheme.styleField(txtCc, "0–10");
        UiTheme.styleField(txtGk, "0–10");
        UiTheme.styleField(txtCk, "0–10");
        UiTheme.styleField(txtTc, "1–6");

        JPanel resultBox = UiTheme.createCardPanel(12, 16);
        resultBox.setBackground(UiTheme.SUCCESS_BG);
        JLabel lblSummary = new JLabel();
        lblSummary.setFont(UiTheme.FONT_BODY_BOLD);
        lblSummary.setForeground(UiTheme.SUCCESS);
        resultBox.add(lblSummary);

        Runnable calc = () -> {
            try {
                double cc = Double.parseDouble(txtCc.getText().trim().replace(',', '.'));
                double gk = Double.parseDouble(txtGk.getText().trim().replace(',', '.'));
                double ck = Double.parseDouble(txtCk.getText().trim().replace(',', '.'));
                int tc = Integer.parseInt(txtTc.getText().trim());

                double score10 = StudentResult.calculateWeightedScore(cc, gk, ck);
                boolean blocked = cc < 5.0 || ck < 4.0 || score10 < 4.0;
                double gpa4 = blocked ? 0.0 : toGpa4(score10);
                double projectedCpa = (curCredits + tc) > 0
                        ? Math.round(((curGpa4 * curCredits + gpa4 * tc) / (curCredits + tc)) * 100.0) / 100.0
                        : gpa4;
                lblSummary.setForeground(blocked ? UiTheme.DANGER : UiTheme.SUCCESS);
                lblSummary.setText(String.format("<html>Điểm HP: <b>%.2f</b> (Hệ 4: <b>%.1f</b>)%s<br/>CPA dự kiến: <b>%.2f</b></html>",
                        score10, gpa4, blocked ? " <font color='red'>[Cấm thi / Điểm liệt -> F]</font>" : "", projectedCpa));
            } catch (Exception ex) {
                lblSummary.setText("Nhập đúng số điểm & tín chỉ hợp lệ.");
            }
        };

        attachDocListener(calc, txtCc, txtGk, txtCk, txtTc);

        int row = 0;
        addRow(p, gbc, row++, "Chuyên cần (10%):", txtCc);
        addRow(p, gbc, row++, "Giữa kỳ (20%):", txtGk);
        addRow(p, gbc, row++, "Thi kết thúc (70%):", txtCk);
        addRow(p, gbc, row++, "Số tín chỉ môn này:", txtTc);

        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 2;
        p.add(resultBox, gbc);
        calc.run();
        return p;
    }

    private void attachDocListener(Runnable calc, JTextField... fields) {
        DocumentListener dl = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { calc.run(); }
            @Override public void removeUpdate(DocumentEvent e) { calc.run(); }
            @Override public void changedUpdate(DocumentEvent e) { calc.run(); }
        };
        for (JTextField f : fields) f.getDocument().addDocumentListener(dl);
    }

    private double toGpa4(double s) {
        if (s >= 9.0) return 4.0;
        if (s >= 8.5) return 3.7;
        if (s >= 8.0) return 3.5;
        if (s >= 7.0) return 3.0;
        if (s >= 6.5) return 2.5;
        if (s >= 5.5) return 2.0;
        if (s >= 5.0) return 1.5;
        if (s >= 4.0) return 1.0;
        return 0.0;
    }

    private void addRow(JPanel p, GridBagConstraints gbc, int row, String label, JTextField field) {
        gbc.gridwidth = 1;
        gbc.gridy = row; gbc.gridx = 0; gbc.weightx = 0.0;
        JLabel l = new JLabel(label);
        l.setFont(UiTheme.FONT_BODY_BOLD);
        l.setMinimumSize(l.getPreferredSize());
        p.add(l, gbc);
        gbc.gridx = 1; gbc.weightx = 1.0;
        p.add(field, gbc);
    }
}
