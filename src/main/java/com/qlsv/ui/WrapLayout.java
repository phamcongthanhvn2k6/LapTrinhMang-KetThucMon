package com.qlsv.ui;

import javax.swing.*;
import java.awt.*;

/**
 * ============================================================================
 * FILE: WrapLayout.java
 * NGƯỜI PHỤ TRÁCH: Phạm Công Thành (MSSV: N24DTCN079) - Nhóm Trưởng (30%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Lớp Layout mở rộng từ FlowLayout giúp các thanh công cụ nhiều nút tự động xuống dòng
 *      gọn gàng khi cửa sổ bị thu hẹp (ví dụ khi dàn 3 cửa sổ Demo song song trên 1 màn hình).
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - preferredLayoutSize() / minimumLayoutSize() / layoutContainer(): Tính lại chiều cao
 *      thực tế theo bề rộng container để không bao giờ bị cắt mất nút thao tác.
 * ============================================================================
 */
public class WrapLayout extends FlowLayout {

    private int lastLayoutWidth = -1;

    public WrapLayout() {
        super();
    }

    public WrapLayout(int align) {
        super(align);
    }

    public WrapLayout(int align, int hgap, int vgap) {
        super(align, hgap, vgap);
    }

    @Override
    public void layoutContainer(Container target) {
        super.layoutContainer(target);
        int currentWidth = target.getSize().width;
        if (currentWidth > 0 && currentWidth != lastLayoutWidth) {
            lastLayoutWidth = currentWidth;
            SwingUtilities.invokeLater(() -> {
                Container p = target;
                for (int i = 0; i < 3 && p != null; i++) {
                    p.revalidate();
                    p = p.getParent();
                }
            });
        }
    }

    @Override
    public Dimension preferredLayoutSize(Container target) {
        return layoutSize(target, true);
    }

    @Override
    public Dimension minimumLayoutSize(Container target) {
        Dimension minimum = layoutSize(target, false);
        minimum.width -= (getHgap() + 1);
        return minimum;
    }

    private Dimension layoutSize(Container target, boolean preferred) {
        synchronized (target.getTreeLock()) {
            int targetWidth = target.getSize().width;
            Container container = target.getParent();
            int parentWidth = 0;
            while (container != null) {
                if (container.getSize().width > 0) {
                    parentWidth = container.getSize().width;
                    break;
                }
                container = container.getParent();
            }
            if (targetWidth == 0 || (parentWidth > 0 && parentWidth < targetWidth)) {
                targetWidth = parentWidth;
            }
            if (targetWidth == 0) {
                targetWidth = Integer.MAX_VALUE;
            }

            int hgap = getHgap();
            int vgap = getVgap();
            Insets insets = target.getInsets();
            int horizontalInsetsAndGap = insets.left + insets.right + (hgap * 2);
            int maxWidth = Math.max(120, targetWidth - horizontalInsetsAndGap);

            Dimension dim = new Dimension(0, 0);
            int rowWidth = 0;
            int rowHeight = 0;

            int nmembers = target.getComponentCount();
            for (int i = 0; i < nmembers; i++) {
                Component m = target.getComponent(i);
                if (m.isVisible()) {
                    Dimension d = preferred ? m.getPreferredSize() : m.getMinimumSize();
                    if (rowWidth + d.width > maxWidth && rowWidth > 0) {
                        addRow(dim, rowWidth, rowHeight);
                        rowWidth = 0;
                        rowHeight = 0;
                    }
                    if (rowWidth != 0) {
                        rowWidth += hgap;
                    }
                    rowWidth += d.width;
                    rowHeight = Math.max(rowHeight, d.height);
                }
            }
            addRow(dim, rowWidth, rowHeight);

            dim.width += horizontalInsetsAndGap;
            dim.height += insets.top + insets.bottom + vgap * 2;

            Container scrollPane = SwingUtilities.getAncestorOfClass(JScrollPane.class, target);
            if (scrollPane != null && target.isValid()) {
                dim.width -= (hgap + 1);
            }
            return dim;
        }
    }

    private void addRow(Dimension dim, int rowWidth, int rowHeight) {
        dim.width = Math.max(dim.width, rowWidth);
        if (dim.height > 0) {
            dim.height += getVgap();
        }
        dim.height += rowHeight;
    }
}
