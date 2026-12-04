package com.qlsv.ui;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.border.TitledBorder;
import java.awt.*;

/**
 * ============================================================================
 * FILE: UiTheme.java
 * NGƯỜI PHỤ TRÁCH: Phạm Công Thành (MSSV: N24DTCN079) - Nhóm Trưởng (30%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Bộ Design System tập trung (FlatLaf 3.4.1 + Bảng màu thương hiệu PTIT) dùng chung
 *      cho cả ClientGUI, ServerGUI và AppLauncher nhằm thống nhất font, màu sắc và bo góc.
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - setupLookAndFeel(): Kích hoạt FlatLightLaf, cấu hình bo góc nút/input và khoảng cách UI.
 *    - primaryButton(), successButton(), secondaryButton(), outlineButton(), infoButton():
 *      Factory tạo nhanh các nút bấm đồng nhất phong cách chuẩn PTIT.
 *    - createCardPanel(), createPillBadge(), createAuthPromptBanner(): Tạo thẻ nội dung và badge.
 * ============================================================================
 */
public final class UiTheme {

    private static volatile boolean initialized = false;

    // Brand Colors
    public static final Color PTIT_RED = new Color(200, 16, 46);        // #C8102E
    public static final Color PTIT_DARK_RED = new Color(150, 10, 30);   // #960A1E
    public static final Color PTIT_SOFT_RED = new Color(253, 242, 244); // #FDF2F4

    // Neutral Surfaces & Text
    public static final Color BG_CANVAS = new Color(244, 246, 250);     // #F4F6FA
    public static final Color BG_CARD = Color.WHITE;
    public static final Color BG_SUBTLE = new Color(248, 250, 252);     // #F8FAFC
    public static final Color BG_HEADER_LIGHT = new Color(241, 245, 249);
    public static final Color BG_FOOTER_DARK = new Color(24, 33, 47);   // #18212F
    public static final Color BORDER_SUBTLE = new Color(220, 225, 235); // #DCE1EB
    public static final Color TEXT_PRIMARY = new Color(30, 41, 59);     // #1E293B
    public static final Color TEXT_MUTED = new Color(100, 116, 139);    // #64748B

    // Semantic Accents
    public static final Color SLATE_BTN = new Color(51, 65, 85);        // #334155
    public static final Color INFO = new Color(29, 78, 216);            // #1D4ED8
    public static final Color INFO_BG = new Color(239, 246, 255);
    public static final Color SUCCESS = new Color(21, 128, 61);         // #15803D
    public static final Color SUCCESS_BG = new Color(236, 253, 245);
    public static final Color WARNING = new Color(180, 83, 9);          // #B45309
    public static final Color WARNING_BG = new Color(255, 251, 235);
    public static final Color DANGER = new Color(185, 28, 28);          // #B91C1C
    public static final Color DANGER_BG = new Color(254, 242, 242);

    // Typography
    public static final Font FONT_TITLE = new Font("Segoe UI", Font.BOLD, 18);
    public static final Font FONT_SUBTITLE = new Font("Segoe UI", Font.BOLD, 14);
    public static final Font FONT_BODY = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font FONT_BODY_BOLD = new Font("Segoe UI", Font.BOLD, 13);
    public static final Font FONT_SMALL = new Font("Segoe UI", Font.PLAIN, 12);
    public static final Font FONT_SMALL_BOLD = new Font("Segoe UI", Font.BOLD, 12);
    public static final Font FONT_TINY_BOLD = new Font("Segoe UI", Font.BOLD, 11);
    public static final Font FONT_MONO = new Font("Consolas", Font.PLAIN, 12);
    public static final Font FONT_KPI_VALUE = new Font("Segoe UI", Font.BOLD, 15);

    private UiTheme() {
    }

    public static synchronized void setupLookAndFeel() {
        if (initialized) {
            return;
        }
        try {
            FlatLightLaf.setup();
            UIManager.put("defaultFont", FONT_BODY);
            UIManager.put("Button.arc", 8);
            UIManager.put("Component.arc", 8);
            UIManager.put("TextComponent.arc", 8);
            UIManager.put("Component.focusWidth", 1);
            UIManager.put("TextField.margin", new Insets(5, 8, 5, 8));
            UIManager.put("PasswordField.margin", new Insets(5, 8, 5, 8));
            UIManager.put("PasswordField.showRevealButton", true);
            UIManager.put("ScrollBar.width", 10);
            UIManager.put("ScrollBar.showButtons", false);
            UIManager.put("Table.showHorizontalLines", true);
            UIManager.put("Table.showVerticalLines", false);
            UIManager.put("Table.gridColor", new Color(226, 232, 240));
            UIManager.put("Table.selectionBackground", new Color(254, 226, 226));
            UIManager.put("Table.selectionForeground", TEXT_PRIMARY);
            UIManager.put("TableHeader.background", BG_HEADER_LIGHT);
            UIManager.put("TableHeader.foreground", TEXT_PRIMARY);
            UIManager.put("TabbedPane.showTabSeparators", true);
            initialized = true;
        } catch (Exception ignored) {
        }
    }

    public static JButton primaryButton(String text) {
        return filledButton(text, PTIT_RED, Color.WHITE);
    }

    public static JButton secondaryButton(String text) {
        return filledButton(text, SLATE_BTN, Color.WHITE);
    }

    public static JButton infoButton(String text) {
        return filledButton(text, INFO, Color.WHITE);
    }

    public static JButton successButton(String text) {
        return filledButton(text, SUCCESS, Color.WHITE);
    }

    public static JButton dangerButton(String text) {
        return filledButton(text, DANGER, Color.WHITE);
    }

    public static JButton outlineButton(String text) {
        JButton b = new JButton(text);
        b.setFont(FONT_SMALL_BOLD);
        b.setBackground(Color.WHITE);
        b.setForeground(TEXT_PRIMARY);
        b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setMargin(new Insets(6, 12, 6, 12));
        b.putClientProperty(FlatClientProperties.STYLE, "borderColor: #CBD5E1; hoverBackground: #F1F5F9");
        return b;
    }

    public static JButton chipButton(String text) {
        JButton b = new JButton(text);
        b.setFont(FONT_TINY_BOLD);
        b.setBackground(BG_HEADER_LIGHT);
        b.setForeground(TEXT_PRIMARY);
        b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setMargin(new Insets(3, 8, 3, 8));
        b.putClientProperty(FlatClientProperties.STYLE, "arc: 999; borderColor: #CBD5E1");
        return b;
    }

    public static JButton filledButton(String text, Color bg, Color fg) {
        JButton b = new JButton(text);
        b.setFont(FONT_SMALL_BOLD);
        b.setBackground(bg);
        b.setForeground(fg);
        b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setMargin(new Insets(6, 12, 6, 12));
        return b;
    }

    public static void styleField(JTextField field, String placeholder) {
        field.setFont(FONT_BODY);
        if (placeholder != null && !placeholder.isEmpty()) {
            field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, placeholder);
        }
    }

    public static void stylePasswordField(JPasswordField field, String placeholder) {
        field.setFont(FONT_BODY);
        field.putClientProperty(FlatClientProperties.STYLE, "showRevealButton: true");
        if (placeholder != null && !placeholder.isEmpty()) {
            field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, placeholder);
        }
    }

    public static JPanel createCardPanel(int padV, int padH) {
        JPanel p = new JPanel();
        p.setBackground(BG_CARD);
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1, true),
                new EmptyBorder(padV, padH, padV, padH)
        ));
        return p;
    }

    public static Border createTitledCardBorder(String title, Color titleColor) {
        TitledBorder tb = BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1, true),
                " " + title + " ",
                TitledBorder.LEFT,
                TitledBorder.TOP,
                FONT_SMALL_BOLD,
                titleColor != null ? titleColor : TEXT_PRIMARY
        );
        return BorderFactory.createCompoundBorder(tb, new EmptyBorder(6, 10, 8, 10));
    }

    public static JLabel createPillBadge(String text, Color bg, Color fg) {
        JLabel l = new JLabel(text);
        l.setOpaque(true);
        l.setBackground(bg);
        l.setForeground(fg);
        l.setFont(FONT_TINY_BOLD);
        l.setBorder(new EmptyBorder(4, 10, 4, 10));
        return l;
    }

    public static JPanel createAuthPromptBanner(String promptText, java.util.function.Consumer<Integer> onOpenAuth) {
        JPanel banner = new JPanel(new WrapLayout(FlowLayout.LEFT, 10, 4));
        banner.setBackground(WARNING_BG);
        banner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(245, 194, 107), 1, true),
                new EmptyBorder(4, 10, 4, 10)
        ));
        JLabel lblAuthWarn = new JLabel(promptText);
        lblAuthWarn.setFont(FONT_SMALL_BOLD);
        lblAuthWarn.setForeground(WARNING);
        JButton btnQuickLogin = primaryButton("Đăng Nhập Ngay");
        btnQuickLogin.addActionListener(e -> { if (onOpenAuth != null) onOpenAuth.accept(0); });
        JButton btnQuickReg = outlineButton("Đăng Ký Tài Khoản");
        btnQuickReg.addActionListener(e -> { if (onOpenAuth != null) onOpenAuth.accept(1); });
        banner.add(lblAuthWarn);
        banner.add(btnQuickLogin);
        banner.add(btnQuickReg);
        return banner;
    }
}
