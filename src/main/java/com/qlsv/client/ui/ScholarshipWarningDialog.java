package com.qlsv.client.ui;

import com.qlsv.model.StudentResult;
import com.qlsv.ui.ModernTableHelper;
import com.qlsv.ui.UiTheme;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;
import java.util.Set;

/**
 * ============================================================================
 * FILE: ScholarshipWarningDialog.java
 * NGƯỜI PHỤ TRÁCH: Cao Thành Long (MSSV: N24DTCN050) - Thành viên (12%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Hộp thoại Hội Đồng Xét Học Bổng Khuyến Khích Học Tập (KKHT) & Cảnh Báo Học Vụ 2 Tab.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - ScholarshipWarningDialog(): Tự động phân loại toàn bộ sinh viên thành 2 bảng:
 *      Tab 1 (Đủ điều kiện Học bổng Xuất sắc >= 9.0 / Giỏi >= 8.0),
 *      Tab 2 (Danh sách Cảnh báo học vụ / Yếu / Học lại < 5.0).
 * ============================================================================
 */
public class ScholarshipWarningDialog extends JDialog {

    public ScholarshipWarningDialog(Frame owner, List<StudentResult> allStudents) {
        super(owner, "BÁO CÁO HỌC BỔNG KKHT & CẢNH BÁO HỌC VỤ", true);
        setSize(760, 440);
        setLocationRelativeTo(owner);

        DefaultTableModel mHb = new DefaultTableModel(new String[]{"STT", "Mã SV", "Họ Tên", "ĐTB", "Hạng Học Bổng"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        DefaultTableModel mCb = new DefaultTableModel(new String[]{"STT", "Mã SV", "Họ Tên", "ĐTB", "Trạng Thái Học Vụ"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };

        int sttHb = 1;
        int sttCb = 1;
        if (allStudents != null) {
            for (StudentResult s : allStudents) {
                if (s.isScholarshipEligible()) {
                    mHb.addRow(new Object[]{sttHb++, s.getStudentId(), s.getFullName(),
                            String.format("%.2f", s.getAverageScore()), s.getScholarshipTier()});
                }
                if (s.getAverageScore() < 5.0) {
                    mCb.addRow(new Object[]{sttCb++, s.getStudentId(), s.getFullName(),
                            String.format("%.2f", s.getAverageScore()), s.getAcademicStatus()});
                }
            }
        }

        JTable tblHb = new JTable(mHb);
        ModernTableHelper.styleTable(tblHb);
        ModernTableHelper.applyColumnWidths(tblHb, 45, 85, 220, 75, 240);
        ModernTableHelper.applySemanticRenderers(tblHb, Set.of(0, 1, 3), Set.of(3), Set.of(1), Set.of(4));

        JTable tblCb = new JTable(mCb);
        ModernTableHelper.styleTable(tblCb);
        ModernTableHelper.applyColumnWidths(tblCb, 45, 85, 220, 75, 240);
        ModernTableHelper.applySemanticRenderers(tblCb, Set.of(0, 1, 3), Set.of(3), Set.of(1), Set.of(4));

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(UiTheme.FONT_SMALL_BOLD);
        tabs.addTab("Học bổng KKHT (" + mHb.getRowCount() + ")", new JScrollPane(tblHb));
        tabs.addTab("Cảnh báo Học vụ (" + mCb.getRowCount() + ")", new JScrollPane(tblCb));

        ((JPanel) getContentPane()).setBorder(new EmptyBorder(8, 8, 8, 8));
        add(tabs, BorderLayout.CENTER);
    }
}
