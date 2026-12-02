package com.qlsv.server.ui;

import com.qlsv.database.DatabaseManager;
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
import java.awt.*;
import java.util.Map;

/**
 * Panel biểu đồ kép JFreeChart (Biểu đồ tròn xếp loại + Biểu đồ cột phổ điểm).
 */
public class StatsChartPanel extends JPanel {

    private static final Color PTIT_RED = new Color(200, 16, 46);

    public StatsChartPanel() {
        setLayout(new GridLayout(1, 2, 10, 0));
        setBackground(Color.WHITE);
        updateFromCounts(0, 0, 0, 0, 0);
    }

    public void refreshFromDatabase() {
        try {
            if (!DatabaseManager.getInstance().isConnected() || !DatabaseManager.getInstance().isDesKeyUnlocked()) {
                updateFromCounts(0, 0, 0, 0, 0);
                return;
            }
            Map<String, Integer> stats = DatabaseManager.getInstance().getRankStatistics();
            updateFromCounts(
                    stats.getOrDefault("Xuất sắc", 0),
                    stats.getOrDefault("Giỏi", 0),
                    stats.getOrDefault("Khá", 0),
                    stats.getOrDefault("Trung bình", 0),
                    stats.getOrDefault("Yếu", 0)
            );
        } catch (Exception ignored) {
            updateFromCounts(0, 0, 0, 0, 0);
        }
    }

    public void updateFromCounts(int xs, int gioi, int kha, int tb, int yeu) {
        removeAll();

        DefaultPieDataset<String> dataset = new DefaultPieDataset<>();
        dataset.setValue("Xuất sắc (" + xs + ")", xs);
        dataset.setValue("Giỏi (" + gioi + ")", gioi);
        dataset.setValue("Khá (" + kha + ")", kha);
        dataset.setValue("Trung bình (" + tb + ")", tb);
        dataset.setValue("Yếu (" + yeu + ")", yeu);

        JFreeChart pieChart = ChartFactory.createPieChart(
                "TỶ LỆ PHÂN BỔ XẾP LOẠI HỌC LỰC",
                dataset, true, true, false
        );
        pieChart.setBackgroundPaint(Color.WHITE);
        pieChart.getTitle().setPaint(PTIT_RED);
        pieChart.getTitle().setFont(new Font("Segoe UI", Font.BOLD, 14));
        PiePlot<?> plot = (PiePlot<?>) pieChart.getPlot();
        plot.setBackgroundPaint(new Color(250, 250, 252));

        DefaultCategoryDataset barDataset = new DefaultCategoryDataset();
        barDataset.addValue(yeu, "Số Sinh Viên", "< 5.0 (Yếu)");
        barDataset.addValue(tb, "Số Sinh Viên", "5.0 - 6.4 (TB)");
        barDataset.addValue(kha, "Số Sinh Viên", "6.5 - 7.9 (Khá)");
        barDataset.addValue(gioi, "Số Sinh Viên", "8.0 - 8.9 (Giỏi)");
        barDataset.addValue(xs, "Số Sinh Viên", "9.0 - 10 (XS)");

        JFreeChart barChart = ChartFactory.createBarChart(
                "PHỔ ĐIỂM TRUNG BÌNH (THANG 10)",
                "Khoảng Điểm & Xếp Loại",
                "Số Lượng Sinh Viên",
                barDataset,
                PlotOrientation.VERTICAL,
                false, true, false
        );
        barChart.setBackgroundPaint(Color.WHITE);
        barChart.getTitle().setPaint(PTIT_RED);
        barChart.getTitle().setFont(new Font("Segoe UI", Font.BOLD, 14));
        CategoryPlot catPlot = barChart.getCategoryPlot();
        catPlot.setBackgroundPaint(new Color(250, 250, 252));
        catPlot.setRangeGridlinePaint(new Color(200, 200, 200));
        BarRenderer renderer = (BarRenderer) catPlot.getRenderer();
        renderer.setSeriesPaint(0, PTIT_RED);

        add(new ChartPanel(pieChart));
        add(new ChartPanel(barChart));
        revalidate();
        repaint();
    }
}
