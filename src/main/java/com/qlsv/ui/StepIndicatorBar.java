package com.qlsv.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

/**
 * ============================================================================
 * FILE: StepIndicatorBar.java
 * NGƯỜI PHỤ TRÁCH: Phạm Công Thành (MSSV: N24DTCN079) - Nhóm Trưởng (30%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Thanh chỉ báo tiến trình 3 bước (Stepper Bar) đặt dưới Header của ClientGUI:
 *      [1. Kết nối Server UDP] -> [2. Cấu hình CSDL SQL] -> [3. Quản lý & Tra cứu].
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - setCurrentStep(int step): Tô màu trạng thái (Đang làm / Hoàn thành / Chưa mở) cho 3 bước.
 * ============================================================================
 */
public class StepIndicatorBar extends JPanel {

    private final JLabel lblStep1 = new JLabel();
    private final JLabel lblStep2 = new JLabel();
    private final JLabel lblStep3 = new JLabel();

    public StepIndicatorBar() {
        setLayout(new WrapLayout(FlowLayout.LEFT, 8, 4));
        setBackground(Color.WHITE);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiTheme.BORDER_SUBTLE),
                new EmptyBorder(4, 10, 4, 10)
        ));

        add(lblStep1);
        add(makeArrow());
        add(lblStep2);
        add(makeArrow());
        add(lblStep3);
        setCurrentStep(1);
    }

    private JLabel makeArrow() {
        JLabel arrow = new JLabel("›");
        arrow.setFont(new Font("Segoe UI", Font.BOLD, 16));
        arrow.setForeground(UiTheme.TEXT_MUTED);
        return arrow;
    }

    public void setCurrentStep(int step) {
        styleStepLabel(lblStep1, 1, "1. Kết nối Server UDP", step);
        styleStepLabel(lblStep2, 2, "2. Cấu hình CSDL SQL", step);
        styleStepLabel(lblStep3, 3, "3. Quản lý & Tra cứu", step);
    }

    private void styleStepLabel(JLabel lbl, int idx, String title, int activeStep) {
        lbl.setOpaque(true);
        lbl.setFont(UiTheme.FONT_SMALL_BOLD);
        lbl.setBorder(new EmptyBorder(4, 10, 4, 10));
        if (idx < activeStep) {
            lbl.setText("● " + title + " (Xong)");
            lbl.setBackground(UiTheme.SUCCESS_BG);
            lbl.setForeground(UiTheme.SUCCESS);
        } else if (idx == activeStep) {
            lbl.setText("● " + title);
            lbl.setBackground(UiTheme.PTIT_SOFT_RED);
            lbl.setForeground(UiTheme.PTIT_RED);
        } else {
            lbl.setText("○ " + title);
            lbl.setBackground(UiTheme.BG_SUBTLE);
            lbl.setForeground(UiTheme.TEXT_MUTED);
        }
    }
}
