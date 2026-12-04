package com.qlsv.server.ui;

import com.qlsv.database.DatabaseManager;
import com.qlsv.ui.UiTheme;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.plot.CategoryPlot;
import org.jfree.chart.plot.PiePlot;
import org.jfree.chart.plot.PlotOrientation;
import org.jfree.chart.renderer.category.BarRenderer;
import org.jfree.data.category.DefaultCategoryDataset;
import org.jfree.data.general.DefaultPieDataset;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.List;
import java.util.Map;

/**
 * ============================================================================
 * FILE: StatsChartPanel.java
 * NGƯỜI PHỤ TRÁCH: Nguyễn Quang Hoàng (MSSV: N24DTCN032) - Thành viên Nòng cốt (19%)
 * ============================================================================
 * 1. CÔNG DỤNG CỦA FILE:
 *    - Tab 3 trên ServerGUI: Trực quan hóa thống kê học lực toàn trường bằng Biểu đồ Kép JFreeChart
 *      (Biểu đồ Tròn tỷ lệ xếp loại học lực + Biểu đồ Cột phổ điểm thang 10).
 *
 * 2. CHỨC NĂNG CỦA TỪNG HÀM:
 *    - showEmptyState(): Hiển thị màn hình chờ an toàn khi DB chưa kết nối hoặc chưa mở khóa DES.
 *    - updateFromRecords(List<EncryptedRecord>): Tổng hợp phổ điểm từ dữ liệu đã giải mã và vẽ
 *      lại đồng thời cả 2 biểu đồ PieChart + BarChart.
 * ============================================================================
 */
public class StatsChartPanel extends JPanel {

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel chartsGrid = new JPanel(new GridLayout(1, 2, 12, 12));

    public StatsChartPanel() {
        setLayout(cardLayout);
        setBackground(UiTheme.BG_CANVAS);
        setBorder(new EmptyBorder(12, 12, 12, 12));

        chartsGrid.setOpaque(false);
        add(createEmptyStateCard(), "EMPTY");
        add(chartsGrid, "CHARTS");
        showEmptyState();
    }

    private JPanel createEmptyStateCard() {
        JPanel p = UiTheme.createCardPanel(32, 36);
        p.setLayout(new GridBagLayout());
        JPanel box = new JPanel(new GridLayout(2, 1, 6, 8));
        box.setOpaque(false);
        JLabel title = new JLabel("Chưa Có Dữ Liệu Thống Kê Học Lực", SwingConstants.CENTER);
        title.setFont(UiTheme.FONT_TITLE);
        title.setForeground(UiTheme.TEXT_PRIMARY);
        JLabel sub = new JLabel("<html><center>Hãy kết nối CSDL (Bước 2 / Nạp DB Nhanh) và Mở khóa DES/AES ở Tab 1 để xem biểu đồ phân bố.</center></html>", SwingConstants.CENTER);
        sub.setFont(UiTheme.FONT_BODY);
        sub.setForeground(UiTheme.TEXT_MUTED);
        box.add(title);
        box.add(sub);
        p.add(box);
        return p;
    }

    public void showEmptyState() {
        cardLayout.show(this, "EMPTY");
    }

    public void refreshFromDatabase() {
        if (!DatabaseManager.getInstance().isConnected() || !DatabaseManager.getInstance().isDesKeyUnlocked()) {
            showEmptyState();
            return;
        }
        new SwingWorker<Map<String, Integer>, Void>() {
            @Override protected Map<String, Integer> doInBackground() throws Exception {
                return DatabaseManager.getInstance().getRankStatistics();
            }
            @Override protected void done() {
                try {
                    Map<String, Integer> stats = get();
                    updateFromCounts(
                            stats.getOrDefault("Xuất sắc", 0),
                            stats.getOrDefault("Giỏi", 0),
                            stats.getOrDefault("Khá", 0),
                            stats.getOrDefault("Trung bình", 0),
                            stats.getOrDefault("Yếu", 0)
                    );
                } catch (Exception ignored) {
                    showEmptyState();
                }
            }
        }.execute();
    }

    public void updateFromRecords(List<DatabaseManager.EncryptedRecord> records) {
        if (records == null || records.isEmpty()) {
            showEmptyState();
            return;
        }
        int xs = 0, g = 0, k = 0, tb = 0, y = 0;
        for (DatabaseManager.EncryptedRecord rec : records) {
            if (rec.diemTB < 0) continue;
            if (rec.diemTB >= 9.0) xs++;
            else if (rec.diemTB >= 8.0) g++;
            else if (rec.diemTB >= 6.5) k++;
            else if (rec.diemTB >= 5.0) tb++;
            else y++;
        }
        updateFromCounts(xs, g, k, tb, y);
    }

    public void updateFromCounts(int xs, int gioi, int kha, int tb, int yeu) {
        if (xs + gioi + kha + tb + yeu == 0) {
            showEmptyState();
            return;
        }
        chartsGrid.removeAll();

        DefaultPieDataset<String> dataset = new DefaultPieDataset<>();
        dataset.setValue("Xuất sắc (" + xs + ")", xs);
        dataset.setValue("Giỏi (" + gioi + ")", gioi);
        dataset.setValue("Khá (" + kha + ")", kha);
        dataset.setValue("Trung bình (" + tb + ")", tb);
        dataset.setValue("Yếu (" + yeu + ")", yeu);

        JFreeChart pieChart = ChartFactory.createPieChart("TỶ LỆ PHÂN BỔ XẾP LOẠI HỌC LỰC", dataset, true, true, false);
        pieChart.setBackgroundPaint(Color.WHITE);
        pieChart.getTitle().setPaint(UiTheme.PTIT_RED);
        pieChart.getTitle().setFont(UiTheme.FONT_SUBTITLE);
        PiePlot<?> plot = (PiePlot<?>) pieChart.getPlot();
        plot.setBackgroundPaint(UiTheme.BG_SUBTLE);
        plot.setOutlineVisible(false);

        DefaultCategoryDataset barDataset = new DefaultCategoryDataset();
        barDataset.addValue(yeu, "Số SV", "< 5.0");
        barDataset.addValue(tb, "Số SV", "5.0–6.4");
        barDataset.addValue(kha, "Số SV", "6.5–7.9");
        barDataset.addValue(gioi, "Số SV", "8.0–8.9");
        barDataset.addValue(xs, "Số SV", "9.0–10");

        JFreeChart barChart = ChartFactory.createBarChart(
                "PHỔ ĐIỂM TRUNG BÌNH (THANG 10)", "Khoảng Điểm", "Số Sinh Viên",
                barDataset, PlotOrientation.VERTICAL, false, true, false);
        barChart.setBackgroundPaint(Color.WHITE);
        barChart.getTitle().setPaint(UiTheme.PTIT_RED);
        barChart.getTitle().setFont(UiTheme.FONT_SUBTITLE);
        CategoryPlot catPlot = barChart.getCategoryPlot();
        catPlot.setBackgroundPaint(UiTheme.BG_SUBTLE);
        catPlot.setRangeGridlinePaint(UiTheme.BORDER_SUBTLE);
        catPlot.setOutlineVisible(false);
        BarRenderer renderer = (BarRenderer) catPlot.getRenderer();
        renderer.setSeriesPaint(0, UiTheme.PTIT_RED);

        JPanel pieCard = UiTheme.createCardPanel(8, 8);
        pieCard.setLayout(new BorderLayout());
        pieCard.add(new ChartPanel(pieChart), BorderLayout.CENTER);

        JPanel barCard = UiTheme.createCardPanel(8, 8);
        barCard.setLayout(new BorderLayout());
        barCard.add(new ChartPanel(barChart), BorderLayout.CENTER);

        chartsGrid.add(pieCard);
        chartsGrid.add(barCard);
        cardLayout.show(this, "CHARTS");
        chartsGrid.revalidate();
        chartsGrid.repaint();
    }
}
