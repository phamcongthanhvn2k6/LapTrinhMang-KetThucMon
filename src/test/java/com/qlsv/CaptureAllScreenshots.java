package com.qlsv;

import com.qlsv.client.ClientGUI;
import com.qlsv.client.ui.AppealsDialog;
import com.qlsv.client.ui.AuthDialog;
import com.qlsv.client.ui.CreditRegistrationDialog;
import com.qlsv.client.ui.GpaSimulatorDialog;
import com.qlsv.client.ui.TranscriptDialog;
import com.qlsv.database.DatabaseManager;
import com.qlsv.model.StudentData;
import com.qlsv.model.StudentResult;
import com.qlsv.model.StudentTranscript;
import com.qlsv.server.ServerGUI;
import com.qlsv.ui.UiTheme;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Chụp bộ 12 ảnh giao diện thực tế mới nhất (chạy qua đúng luồng Bước 1 -> Bước 2 -> Bước 3 Đề tài 12).
 */
public class CaptureAllScreenshots {

    public static void main(String[] args) {
        UiTheme.setupLookAndFeel();
        File screenshotDir = new File("screenshots");
        if (!screenshotDir.exists()) screenshotDir.mkdirs();

        File[] oldFiles = screenshotDir.listFiles((dir, name) -> name.toLowerCase().endsWith(".png"));
        if (oldFiles != null) {
            for (File f : oldFiles) f.delete();
        }

        final String tempDbName = "mem_capture_" + System.nanoTime();

        SwingUtilities.invokeLater(() -> {
            try {
                AppLauncher.showLauncher();
                JFrame launcherFrame = findFrameByTitlePart("TRUNG TÂM ĐIỀU HÀNH");

                ServerGUI serverGUI = new ServerGUI();
                serverGUI.setSize(1120, 740);
                serverGUI.setLocation(20, 20);
                serverGUI.setVisible(true);

                ClientGUI teacherClient = new ClientGUI();
                teacherClient.setSize(1160, 760);
                teacherClient.setLocation(80, 40);
                teacherClient.setVisible(true);

                ClientGUI studentClient = new ClientGUI();
                studentClient.setSize(1160, 760);
                studentClient.setLocation(120, 60);
                studentClient.setVisible(true);

                runAfter(600, () -> {
                    try {
                        if (launcherFrame != null) {
                            saveWindow(launcherFrame, new File(screenshotDir, "01_app_launcher_hub.png"));
                            launcherFrame.setVisible(false);
                        }
                        saveWindow(teacherClient, new File(screenshotDir, "02_client_step1_connect_udp.png"));

                        // Step 1 PING on both clients
                        clickButtonNamed(teacherClient, "btnStep1Connect");
                        clickButtonNamed(studentClient, "btnStep1Connect");

                        waitUntil(() -> teacherClient.getDbConfigPanel().isShowing() && studentClient.getDbConfigPanel().isShowing(),
                                8000, () -> {
                            try {
                                teacherClient.getDbConfigPanel().getDbNameField().setText(tempDbName);
                                saveWindow(teacherClient, new File(screenshotDir, "03_client_step2_sql_config.png"));

                                // Step 2 CONNECT_DB on Teacher
                                clickButtonNamed(teacherClient, "btnStep2ConnectDb");

                                waitUntil(() -> teacherClient.getUdpClient() != null
                                        && teacherClient.getUdpClient().isServerDbConnected()
                                        && findShowingDialog(AuthDialog.class) != null, 12000, () -> {
                                    try {
                                        AuthDialog authDlg = findShowingDialog(AuthDialog.class);
                                        if (authDlg != null) {
                                            saveWindow(authDlg, new File(screenshotDir, "04_auth_dialog.png"));
                                        }

                                        // Unlock Server DES key first & seed 8 students
                                        unlockServerWithSampleData(serverGUI, () -> {
                                            AuthDialog tAuth = findShowingDialog(AuthDialog.class);
                                            if (tAuth != null) {
                                                clickButtonText(tAuth, "Giảng viên");
                                                clickButtonText(tAuth, "ĐĂNG NHẬP HỆ THỐNG");
                                            }

                                            waitUntil(() -> teacherClient.getUdpClient().getCurrentUser() != null, 8000, () -> {
                                                // Student Step 2 uses existing DB on Server
                                                clickButtonText(studentClient.getDbConfigPanel(), "Kiểm tra DB sẵn có");
                                                waitUntil(() -> findVisibleButton(studentClient.getDbConfigPanel(), "TIẾP TỤC DÙNG DB") != null,
                                                        6000, () -> {
                                                    clickButtonText(studentClient.getDbConfigPanel(), "TIẾP TỤC DÙNG DB");
                                                    waitUntil(() -> findShowingDialog(AuthDialog.class) != null, 8000, () -> {
                                                        AuthDialog sAuth = findShowingDialog(AuthDialog.class);
                                                        if (sAuth != null) {
                                                            clickButtonText(sAuth, "Sinh viên (SV001)");
                                                            clickButtonText(sAuth, "ĐĂNG NHẬP HỆ THỐNG");
                                                        }

                                                        waitUntil(() -> studentClient.getUdpClient().getCurrentUser() != null, 8000, () -> {
                                                            try {
                                                                studentClient.getUdpClient().submitGradeAppeal(
                                                                        "SV001", "INT1339",
                                                                        "Em xin phúc khảo điểm thi môn Lập trình mạng.");
                                                            } catch (Exception ignored) {}
                                                            captureWorkspaceAndServer(
                                                                    screenshotDir, launcherFrame, serverGUI, teacherClient, studentClient, tempDbName);
                                                        });
                                                    });
                                                });
                                            });
                                        });
                                    } catch (Exception ex) {
                                        ex.printStackTrace();
                                        cleanupAndExit(launcherFrame, serverGUI, teacherClient, studentClient, tempDbName, 1);
                                    }
                                });
                            } catch (Exception ex) {
                                ex.printStackTrace();
                                cleanupAndExit(launcherFrame, serverGUI, teacherClient, studentClient, tempDbName, 1);
                            }
                        });
                    } catch (Exception ex) {
                        ex.printStackTrace();
                        cleanupAndExit(launcherFrame, serverGUI, teacherClient, studentClient, tempDbName, 1);
                    }
                });
            } catch (Exception ex) {
                ex.printStackTrace();
                System.exit(1);
            }
        });
    }

    private static void unlockServerWithSampleData(ServerGUI serverGUI, Runnable afterSeed) {
        JPasswordField keyField = findFirstComponent(serverGUI, JPasswordField.class);
        if (keyField != null) {
            keyField.setText("QLSV_KEY");
        }
        clickButtonText(serverGUI, "Áp Dụng Khóa & Giải Mã");
        waitUntil(() -> DatabaseManager.getInstance().isDesKeyUnlocked(), 6000, () -> {
            new SwingWorker<Void, Void>() {
                @Override protected Void doInBackground() throws Exception {
                    DatabaseManager.getInstance().saveStudentBatch(List.of(
                            new StudentData("SV001", "Nguyễn Văn An", 9.0, 8.5, 9.5),
                            new StudentData("SV002", "Lê Thị Bình", 7.5, 8.0, 8.5),
                            new StudentData("SV003", "Phạm Minh Cường", 9.5, 10.0, 9.0),
                            new StudentData("SV004", "Hoàng Anh Dũng", 6.0, 7.0, 6.5),
                            new StudentData("SV005", "Đỗ Thị Giang", 8.5, 9.0, 8.0),
                            new StudentData("SV006", "Vũ Quốc Hải", 9.0, 9.0, 9.5),
                            new StudentData("SV007", "Bùi Thanh Hương", 7.0, 7.5, 8.0),
                            new StudentData("SV008", "Đặng Văn Khánh", 8.0, 8.5, 8.5)
                    ));
                    return null;
                }
                @Override protected void done() {
                    serverGUI.onDataUpdated();
                    runAfter(600, afterSeed);
                }
            }.execute();
        });
    }

    private static void captureWorkspaceAndServer(File screenshotDir, JFrame launcherFrame, ServerGUI serverGUI,
                                                  ClientGUI teacherClient, ClientGUI studentClient, String tempDbName) {
        clickButtonText(teacherClient, "Tìm / Tải lại");
        clickButtonText(studentClient, "Làm Mới");
        runAfter(1000, () -> {
            try {
                JTable teacherTbl = findFirstComponent((Container) teacherClient.getMainTabbedPane().getComponentAt(1), JTable.class);
                if (teacherTbl != null && teacherTbl.getRowCount() > 0) {
                    teacherTbl.setRowSelectionInterval(0, 0);
                }

                studentClient.getMainTabbedPane().setSelectedIndex(0);
                saveWindow(studentClient, new File(screenshotDir, "05_client_student_portal.png"));

                teacherClient.getMainTabbedPane().setSelectedIndex(1);
                saveWindow(teacherClient, new File(screenshotDir, "06_client_teacher_workspace.png"));

                JTabbedPane serverTabs = findFirstComponent(serverGUI, JTabbedPane.class);
                if (serverTabs != null) serverTabs.setSelectedIndex(0);
                saveWindow(serverGUI, new File(screenshotDir, "09_server_crypto_dashboard.png"));

                // Test WrapLayout responsiveness at 780px width on Tab 2 Chaos & IDS
                if (serverTabs != null) serverTabs.setSelectedIndex(1);
                Dimension origSize = serverGUI.getSize();
                serverGUI.setSize(780, 740);
                serverGUI.revalidate();
                runAfter(600, () -> {
                    try {
                        saveWindow(serverGUI, new File(screenshotDir, "10_server_chaos_audit_ids.png"));
                        serverGUI.setSize(origSize);
                        serverGUI.revalidate();

                        if (serverTabs != null) serverTabs.setSelectedIndex(2);
                        runAfter(500, () -> {
                            try {
                                saveWindow(serverGUI, new File(screenshotDir, "11_server_jfreechart_stats.png"));
                                if (serverTabs != null) serverTabs.setSelectedIndex(0);

                                runAfter(400, () -> {
                                    serverGUI.setSize(760, 820);
                                    teacherClient.setSize(960, 412);
                                    studentClient.setSize(960, 412);
                                    serverGUI.revalidate();
                                    teacherClient.revalidate();
                                    studentClient.revalidate();

                                    runAfter(600, () -> {
                                        try {
                                            saveCompositeOverview(serverGUI, teacherClient, studentClient,
                                                    new File(screenshotDir, "12_ptit_full_system_overview.png"));

                                            StudentResult sv1Res = studentClient.getUdpClient().searchStudents("SV001").get(0);
                                            StudentTranscript sv1Tr = studentClient.getUdpClient().getDetailedTranscript("SV001");

                                            TranscriptDialog trDlg = new TranscriptDialog(teacherClient, teacherClient.getUdpClient(), "SV001", true, null);
                                            trDlg.setModal(false);
                                            trDlg.setVisible(true);

                                            GpaSimulatorDialog gpaDlg = new GpaSimulatorDialog(studentClient, sv1Res, sv1Tr);
                                            gpaDlg.setModal(false);
                                            gpaDlg.setVisible(true);

                                            AppealsDialog appDlg = new AppealsDialog(teacherClient, teacherClient.getUdpClient(), null);
                                            appDlg.setModal(false);
                                            appDlg.setVisible(true);

                                            CreditRegistrationDialog regDlg = new CreditRegistrationDialog(studentClient, studentClient.getUdpClient(), "SV001", null);
                                            regDlg.setModal(false);
                                            regDlg.setVisible(true);

                                            runAfter(900, () -> {
                                                try {
                                                    saveSideBySide(trDlg, gpaDlg, new File(screenshotDir, "07_transcript_and_gpa_simulator.png"));
                                                    saveSideBySide(appDlg, regDlg, new File(screenshotDir, "08_appeals_and_credit_registration.png"));
                                                    trDlg.dispose();
                                                    gpaDlg.dispose();
                                                    appDlg.dispose();
                                                    regDlg.dispose();
                                                    System.out.println("ALL 12 REAL SCREENSHOTS CAPTURED SUCCESSFULLY.");
                                                    cleanupAndExit(launcherFrame, serverGUI, teacherClient, studentClient, tempDbName, 0);
                                                } catch (Exception ex) {
                                                    ex.printStackTrace();
                                                    cleanupAndExit(launcherFrame, serverGUI, teacherClient, studentClient, tempDbName, 1);
                                                }
                                            });
                                        } catch (Exception ex) {
                                            ex.printStackTrace();
                                            cleanupAndExit(launcherFrame, serverGUI, teacherClient, studentClient, tempDbName, 1);
                                        }
                                    });
                                });
                            } catch (Exception ex) {
                                ex.printStackTrace();
                                cleanupAndExit(launcherFrame, serverGUI, teacherClient, studentClient, tempDbName, 1);
                            }
                        });
                    } catch (Exception ex) {
                        ex.printStackTrace();
                        cleanupAndExit(launcherFrame, serverGUI, teacherClient, studentClient, tempDbName, 1);
                    }
                });
            } catch (Exception ex) {
                ex.printStackTrace();
                cleanupAndExit(launcherFrame, serverGUI, teacherClient, studentClient, tempDbName, 1);
            }
        });
    }

    private static void waitUntil(BooleanSupplier condition, int timeoutMs, Runnable onReady) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        Timer poll = new Timer(120, null);
        poll.addActionListener(e -> {
            if (condition.getAsBoolean() || System.currentTimeMillis() >= deadline) {
                poll.stop();
                onReady.run();
            }
        });
        poll.start();
    }

    private static void saveCompositeOverview(ServerGUI serverGUI, ClientGUI teacherClient, ClientGUI studentClient, File dest) throws Exception {
        serverGUI.setSize(760, 820);
        teacherClient.setSize(960, 412);
        studentClient.setSize(960, 412);
        serverGUI.validate();
        teacherClient.validate();
        studentClient.validate();
        // Let WrapLayout re-layout settle cleanly via small sync paint
        Thread.sleep(150);

        BufferedImage img = new BufferedImage(1748, 860, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(UiTheme.BG_CANVAS);
        g.fillRect(0, 0, img.getWidth(), img.getHeight());

        paintAt(serverGUI, g, 12, 12);
        paintAt(teacherClient, g, 780, 12);
        paintAt(studentClient, g, 780, 436);
        g.dispose();
        ImageIO.write(img, "png", dest);
    }

    private static void saveSideBySide(Window left, Window right, File dest) throws Exception {
        int gap = 16;
        int w = left.getWidth() + right.getWidth() + gap * 3;
        int h = Math.max(left.getHeight(), right.getHeight()) + gap * 2;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(UiTheme.BG_CANVAS);
        g.fillRect(0, 0, w, h);
        paintAt(left, g, gap, gap);
        paintAt(right, g, gap * 2 + left.getWidth(), gap);
        g.dispose();
        ImageIO.write(img, "png", dest);
    }

    private static void paintAt(Window w, Graphics2D g, int x, int y) {
        Graphics2D sub = (Graphics2D) g.create(x, y, w.getWidth(), w.getHeight());
        sub.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        sub.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        w.paint(sub);
        sub.dispose();
    }

    private static void saveWindow(Window w, File dest) throws Exception {
        BufferedImage img = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        w.paint(g);
        g.dispose();
        ImageIO.write(img, "png", dest);
    }

    private static void cleanupAndExit(JFrame launcher, ServerGUI server, ClientGUI teacher, ClientGUI student,
                                       String tempDbName, int code) {
        try {
            if (launcher != null) launcher.dispose();
            if (teacher != null) teacher.dispose();
            if (student != null) student.dispose();
            if (server != null) server.dispose();
            new File(tempDbName + ".mv.db").delete();
            new File(tempDbName + ".trace.db").delete();
        } catch (Exception ignored) {}
        System.exit(code);
    }

    private static void runAfter(int ms, Runnable action) {
        Timer t = new Timer(ms, e -> action.run());
        t.setRepeats(false);
        t.start();
    }

    private static void clickButtonNamed(Container root, String name) {
        for (JButton b : collectComponents(root, JButton.class)) {
            if (name.equals(b.getName())) { b.doClick(); return; }
        }
    }

    private static void clickButtonText(Container root, String textPart) {
        JButton b = findVisibleButton(root, textPart);
        if (b != null) b.doClick();
    }

    private static JButton findVisibleButton(Container root, String textPart) {
        for (JButton b : collectComponents(root, JButton.class)) {
            if (b.getText() != null && b.getText().contains(textPart) && b.isVisible() && b.isEnabled()) return b;
        }
        return null;
    }

    private static <T extends Component> T findFirstComponent(Container root, Class<T> type) {
        List<T> list = collectComponents(root, type);
        return list.isEmpty() ? null : list.get(0);
    }

    private static <T extends Component> List<T> collectComponents(Container root, Class<T> type) {
        List<T> out = new ArrayList<>();
        if (root == null) return out;
        for (Component c : root.getComponents()) {
            if (type.isInstance(c)) out.add(type.cast(c));
            if (c instanceof Container) out.addAll(collectComponents((Container) c, type));
        }
        return out;
    }

    private static JFrame findFrameByTitlePart(String part) {
        for (Frame f : Frame.getFrames()) {
            if (f instanceof JFrame && f.isShowing() && f.getTitle().contains(part)) return (JFrame) f;
        }
        return null;
    }

    private static <T extends Dialog> T findShowingDialog(Class<T> type) {
        for (Window w : Window.getWindows()) {
            if (type.isInstance(w) && w.isShowing()) return type.cast(w);
        }
        return null;
    }
}
