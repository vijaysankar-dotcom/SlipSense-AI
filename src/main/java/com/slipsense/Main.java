package com.slipsense;

import com.slipsense.ui.Dashboard;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Entry point for the SlipSense AI desktop application.
 */
public class Main {

    public static void main(String[] args) {
        try {
            // Use cross-platform Look & Feel so custom button and badge colors render consistently on Windows.
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {
            // Fall back to default Swing Look & Feel if unavailable.
        }

        SwingUtilities.invokeLater(() -> {
            Dashboard dashboard = new Dashboard();
            dashboard.setVisible(true);
        });
    }
}
