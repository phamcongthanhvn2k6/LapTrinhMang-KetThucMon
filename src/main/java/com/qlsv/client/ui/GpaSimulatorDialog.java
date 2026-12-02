package com.qlsv.client.ui;

import com.qlsv.model.StudentResult;
import com.qlsv.model.StudentTranscript;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;

/**
 * Công cụ giả lập điểm mục tiêu "What-If" cho cả:
 * 1. Ba môn Đề tài 12 (Toán, Văn, Tiếng Anh -> Điểm TB = (T+V+A)/3).
 * 2. Điểm tổng kết học phần tín chỉ PTIT (10% CC + 20% GK + 70% CK) và CPA tích lũy.
 */
public class GpaSimulatorDialog extends JDialog {

    private static final Color PTIT_RED = new Color(200, 16, 46);

    public GpaSimulatorDialog(Frame owner, StudentResult result, StudentTranscript transcript) {
        super(owner, "CÔNG CỤ GIẢ LẬP ĐIỂM MỤC TIÊU (WHAT-IF SIMULATOR)", true);
        setSize(580, 440);
        setLocationRelativeTo(owner);
        initUI(result, transcript);
    }

    private void initUI(StudentResult result, StudentTranscript transcript) {
        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(new Font("Segoe UI", Font.BOLD, 12));
        tabs.addTab("1. Giả lập ĐTB (Toán - Văn - Anh)", create3SubjectSim(result));
        tabs.addTab("2. Giả lập Học phần Tín chỉ (10/20/70)", createCreditSim(transcript));
        add(tabs);
    }

    private JPanel create3SubjectSim(StudentResult r) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 8, 8, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JTextField txtMath = new JTextField(r != null ? String.valueOf(r.getScoreMath()) : "8.0", 10);
        JTextField txtLit = new JTextField(r != null ? String.valueOf(r.getScoreLiterature()) : "7.5", 10);
        JTextField txtEng = new JTextField(r != null ? String.valueOf(r.getScoreEnglish()) : "8.5", 10);
        JLabel lblResult = new JLabel("ĐTB = 8.00 | Xếp loại: Giỏi");
        lblResult.setFont(new Font("Segoe UI", Font.BOLD, 16));
        lblResult.setForeground(PTIT_RED);

        Runnable calc = () -> {
            try {
                double m = Double.parseDouble(txtMath.getText().trim().replace(',', '.'));
                double l = Double.parseDouble(txtLit.getText().trim().replace(',', '.'));
                double e = Double.parseDouble(txtEng.getText().trim().replace(',', '.'));
                double avg = StudentResult.calculateAverageScore(m, l, e);
                lblResult.setText(String.format("ĐTB (T+V+A)/3 = %.2f | Xếp loại: %s",
                        avg, StudentResult.calculateRank(avg)));
            } catch (Exception ex) {
                lblResult.setText("Vui lòng nhập số hợp lệ (0.0 – 10.0)");
            }
        };

        DocumentListener dl = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { calc.run(); }
            @Override public void removeUpdate(DocumentEvent e) { calc.run(); }
            @Override public void changedUpdate(DocumentEvent e) { calc.run(); }
        };
        txtMath.getDocument().addDocumentListener(dl);
        txtLit.getDocument().addDocumentListener(dl);
        txtEng.getDocument().addDocumentListener(dl);

        int row = 0;
        addRow(p, gbc, row++, "Điểm Toán:", txtMath);
        addRow(p, gbc, row++, "Điểm Văn:", txtLit);
        addRow(p, gbc, row++, "Điểm Tiếng Anh:", txtEng);

        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 2;
        p.add(lblResult, gbc);
        calc.run();
        return p;
    }

    private JPanel createCreditSim(StudentTranscript t) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(7, 8, 7, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        int curCredits = t != null ? t.getRegisteredCredits() : 0;
        double curGpa4 = t != null ? t.getCumulativeGpa4() : 0.0;

        JTextField txtCc = new JTextField("9.0", 8);
        JTextField txtGk = new JTextField("8.0", 8);
        JTextField txtCk = new JTextField("8.0", 8);
        JTextField txtTc = new JTextField("3", 8);

        JLabel lblSummary = new JLabel();
        lblSummary.setFont(new Font("Segoe UI", Font.BOLD, 14));
        lblSummary.setForeground(new Color(0, 110, 70));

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
                lblSummary.setText(String.format("<html>Điểm HP: <b>%.2f</b> (Hệ 4: <b>%.1f</b>)%s<br/>CPA dự kiến: <b>%.2f</b></html>",
                        score10, gpa4, blocked ? " <font color='red'>[Cấm thi / Điểm liệt -> F]</font>" : "", projectedCpa));
            } catch (Exception ex) {
                lblSummary.setText("Nhập đúng số điểm & tín chỉ hợp lệ.");
            }
        };

        DocumentListener dl = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { calc.run(); }
            @Override public void removeUpdate(DocumentEvent e) { calc.run(); }
            @Override public void changedUpdate(DocumentEvent e) { calc.run(); }
        };
        txtCc.getDocument().addDocumentListener(dl);
        txtGk.getDocument().addDocumentListener(dl);
        txtCk.getDocument().addDocumentListener(dl);
        txtTc.getDocument().addDocumentListener(dl);

        int row = 0;
        addRow(p, gbc, row++, "Chuyên cần (10%):", txtCc);
        addRow(p, gbc, row++, "Giữa kỳ (20%):", txtGk);
        addRow(p, gbc, row++, "Thi kết thúc (70%):", txtCk);
        addRow(p, gbc, row++, "Số tín chỉ môn này:", txtTc);

        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 2;
        p.add(lblSummary, gbc);
        calc.run();
        return p;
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
        p.add(new JLabel(label), gbc);
        gbc.gridx = 1; gbc.weightx = 1.0;
        p.add(field, gbc);
    }
}
