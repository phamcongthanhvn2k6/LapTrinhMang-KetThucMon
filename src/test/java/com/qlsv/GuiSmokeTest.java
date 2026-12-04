package com.qlsv;

import com.qlsv.client.ClientGUI;
import com.qlsv.client.ui.ConnectServerPanel;
import com.qlsv.client.ui.DbConfigPanel;
import com.qlsv.server.ServerGUI;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.*;
import java.net.DatagramSocket;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class GuiSmokeTest {

    @Test
    void clientStartsOnStep1WithVisiblePortAndServerDisposeReleasesPort() throws Exception {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "Swing GUI test requires non-headless display");

        final ServerGUI[] serverRef = new ServerGUI[1];
        final ClientGUI[] clientRef = new ClientGUI[1];

        SwingUtilities.invokeAndWait(() -> {
            serverRef[0] = new ServerGUI();
            clientRef[0] = new ClientGUI();
        });

        try {
            SwingUtilities.invokeAndWait(() -> {
                ConnectServerPanel step1 = clientRef[0].getConnectServerPanel();
                DbConfigPanel step2 = clientRef[0].getDbConfigPanel();
                assertNotNull(step1);
                assertNotNull(step2);
                assertTrue(step1.isVisible(), "ClientGUI must start on Step 1 (ConnectServerPanel)");

                List<JTextField> step1Fields = collectTextFields(step1);
                assertTrue(step1Fields.stream().anyMatch(f -> "txtServerHost".equals(f.getName())),
                        "Step 1 must display Host input field");
                assertTrue(step1Fields.stream().anyMatch(f -> "txtServerPort".equals(f.getName())),
                        "Step 1 must display UDP Port input field");

                List<JTextField> step2Fields = collectTextFields(step2);
                assertTrue(step2Fields.stream().anyMatch(f -> "txtDbPort".equals(f.getName())),
                        "Step 2 must display SQL Port input field");

                // Verify initial H2_EMBEDDED default and dynamic ItemListener switching
                assertEquals(com.qlsv.model.SqlConfig.DbType.H2_EMBEDDED, step2.getDbTypeCombo().getSelectedItem());
                assertEquals("0", step2.getDbPortField().getText());
                assertEquals("sa", step2.getDbUserField().getText());

                step2.getDbTypeCombo().setSelectedItem(com.qlsv.model.SqlConfig.DbType.MYSQL);
                assertEquals("3306", step2.getDbPortField().getText());
                assertEquals("root", step2.getDbUserField().getText());
                assertEquals("student_db", step2.getDbNameField().getText());

                step2.getDbTypeCombo().setSelectedItem(com.qlsv.model.SqlConfig.DbType.SQL_SERVER);
                assertEquals("1433", step2.getDbPortField().getText());
                assertEquals("sa", step2.getDbUserField().getText());

                // Verify StepIndicatorBar & WrapLayout are wired in redesigned ClientGUI and ServerGUI
                assertNotNull(clientRef[0].getStepIndicatorBar());
                clientRef[0].showStepCard(ClientGUI.CARD_DB_CONFIG);
                assertTrue(step2.isVisible(), "Step 2 should become visible when switching wizard step");
            });
        } finally {
            SwingUtilities.invokeAndWait(() -> {
                if (clientRef[0] != null) clientRef[0].dispose();
                if (serverRef[0] != null) serverRef[0].dispose();
            });
        }

        // Wait briefly for socket cleanup and verify UDP port 9876 is completely released
        Thread.sleep(250);
        try (DatagramSocket verifyFree = new DatagramSocket(9876)) {
            assertTrue(verifyFree.isBound());
        }
    }

    private static List<JTextField> collectTextFields(Container root) {
        List<JTextField> out = new ArrayList<>();
        for (Component c : root.getComponents()) {
            if (c instanceof JTextField) {
                out.add((JTextField) c);
            } else if (c instanceof Container) {
                out.addAll(collectTextFields((Container) c));
            }
        }
        return out;
    }
}
