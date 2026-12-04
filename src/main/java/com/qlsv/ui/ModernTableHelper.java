package com.qlsv.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import java.awt.*;
import java.util.Set;

/**
 * ============================================================================
 * FILE: ModernTableHelper.java
 * NGƯỜI PHỤ TRÁCH: Phạm Công Thành (MSSV: N24DTCN079) - Nhóm Trưởng (30%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Tiện ích chuẩn hóa hiển thị cho mọi bảng JTable trong cả ServerGUI và ClientGUI.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - styleTable(JTable): Áp dụng hàng xen kẽ Zebra, chiều cao 30px, header chuẩn PTIT.
 *    - applyStatusAndNumericRenderers(...): Căn phải cột số, tô badge màu xếp loại/trạng thái
 *      (Xuất sắc/Giỏi xanh, Yếu/Từ chối đỏ, Chờ duyệt vàng) và font monospace cho cột mã hóa.
 * ============================================================================
 */
public final class ModernTableHelper {

    private ModernTableHelper() {
    }

    public static void styleTable(JTable table) {
        table.setRowHeight(30);
        table.setFont(UiTheme.FONT_SMALL);
        table.setShowHorizontalLines(true);
        table.setShowVerticalLines(false);
        table.setGridColor(new Color(226, 232, 240));
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setSelectionBackground(new Color(254, 226, 226));
        table.setSelectionForeground(UiTheme.TEXT_PRIMARY);
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        JTableHeader header = table.getTableHeader();
        if (header != null) {
            header.setFont(UiTheme.FONT_SMALL_BOLD);
            header.setBackground(UiTheme.BG_HEADER_LIGHT);
            header.setForeground(UiTheme.TEXT_PRIMARY);
            header.setPreferredSize(new Dimension(header.getPreferredSize().width, 34));
            header.setReorderingAllowed(false);
        }
    }

    public static void applyColumnWidths(JTable table, int... widths) {
        for (int i = 0; i < widths.length && i < table.getColumnCount(); i++) {
            if (widths[i] > 0) {
                table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
            }
        }
    }

    public static void applySemanticRenderers(JTable table,
                                              Set<Integer> centeredCols,
                                              Set<Integer> boldCols,
                                              Set<Integer> monoCols,
                                              Set<Integer> badgeCols) {
        table.setDefaultRenderer(Object.class, new SemanticCellRenderer(centeredCols, boldCols, monoCols, badgeCols));
    }

    private static class SemanticCellRenderer extends DefaultTableCellRenderer {
        private final Set<Integer> centeredCols;
        private final Set<Integer> boldCols;
        private final Set<Integer> monoCols;
        private final Set<Integer> badgeCols;

        SemanticCellRenderer(Set<Integer> centeredCols, Set<Integer> boldCols,
                             Set<Integer> monoCols, Set<Integer> badgeCols) {
            this.centeredCols = centeredCols != null ? centeredCols : Set.of();
            this.boldCols = boldCols != null ? boldCols : Set.of();
            this.monoCols = monoCols != null ? monoCols : Set.of();
            this.badgeCols = badgeCols != null ? badgeCols : Set.of();
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            setBorder(new EmptyBorder(0, 8, 0, 8));

            Color defaultBg = (row % 2 == 0) ? Color.WHITE : UiTheme.BG_SUBTLE;
            setBackground(isSelected ? table.getSelectionBackground() : defaultBg);
            setForeground(UiTheme.TEXT_PRIMARY);

            if (monoCols.contains(column)) {
                setFont(UiTheme.FONT_MONO);
            } else if (boldCols.contains(column) || badgeCols.contains(column)) {
                setFont(UiTheme.FONT_SMALL_BOLD);
            } else {
                setFont(UiTheme.FONT_SMALL);
            }

            setHorizontalAlignment(centeredCols.contains(column) ? SwingConstants.CENTER : SwingConstants.LEFT);

            if (badgeCols.contains(column) && value != null) {
                applySemanticTextColors(String.valueOf(value), isSelected);
            }
            return this;
        }

        private void applySemanticTextColors(String raw, boolean isSelected) {
            String s = raw.trim().toLowerCase();
            if (s.contains("xuất sắc") || s.contains("approved") || s.equals("đạt")
                    || s.contains("học bổng") || s.equals("a+") || s.equals("a")) {
                setForeground(UiTheme.SUCCESS);
                if (!isSelected) setBackground(UiTheme.SUCCESS_BG);
            } else if (s.contains("giỏi") || s.contains("b+") || s.equals("b")) {
                setForeground(UiTheme.INFO);
                if (!isSelected) setBackground(UiTheme.INFO_BG);
            } else if (s.contains("khá") || s.contains("c+") || s.equals("c")) {
                setForeground(new Color(15, 118, 110));
            } else if (s.contains("trung bình") || s.contains("pending") || s.contains("chờ") || s.startsWith("d")) {
                setForeground(UiTheme.WARNING);
                if (!isSelected) setBackground(UiTheme.WARNING_BG);
            } else if (s.contains("yếu") || s.contains("học lại") || s.contains("cảnh báo")
                    || s.contains("rejected") || s.contains("từ chối") || s.contains("cấm") || s.equals("f")
                    || s.contains("lỗi") || s.contains("tamper") || s.contains("attack") || s.contains("block")) {
                setForeground(UiTheme.DANGER);
                if (!isSelected) setBackground(UiTheme.DANGER_BG);
            }
        }
    }
}
