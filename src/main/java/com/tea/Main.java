package com.tea;

import com.tea.ui.MainFrame;
import java.awt.GraphicsEnvironment;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

public class Main {
    public static void main(String[] args) {
        if (GraphicsEnvironment.isHeadless()) {
            System.err.println("Cannot start Tea Collection Management System: no graphical display is available (headless environment).");
            return;
        }
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            throwable.printStackTrace();
            String msg = throwable.getMessage();
            if (msg == null || msg.trim().isEmpty()) msg = throwable.getClass().getSimpleName();
            String finalMsg = "An unexpected error occurred: " + msg;
            SwingUtilities.invokeLater(() ->
                JOptionPane.showMessageDialog(null, finalMsg, "Unexpected Error", JOptionPane.ERROR_MESSAGE));
        });
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }
        SwingUtilities.invokeLater(() -> new MainFrame().setVisible(true));
    }
}
