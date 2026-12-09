package com.tea.ui;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;

public abstract class BasePanel extends JPanel implements Refreshable {
    protected String currentRole;
    protected int currentUserId;
    protected JTable table;
    protected DefaultTableModel tableModel;
    protected JPanel formPanel;
    protected JPanel buttonPanel;

    public BasePanel(String role, int userId, String[] columns) {
        this.currentRole = role;
        this.currentUserId = userId;
        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        tableModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        table = new JTable(tableModel);
        add(new JScrollPane(table), BorderLayout.CENTER);

        formPanel = new JPanel(new GridLayout(0, 2, 8, 8));
        buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));

        JPanel southContainer = new JPanel(new BorderLayout());
        southContainer.add(formPanel, BorderLayout.CENTER);
        southContainer.add(buttonPanel, BorderLayout.SOUTH);
        add(southContainer, BorderLayout.SOUTH);
    }

    protected void applyPermissions(boolean canEdit) {
        formPanel.setVisible(canEdit);
        buttonPanel.setVisible(canEdit);
    }

    protected void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Could not save", JOptionPane.ERROR_MESSAGE);
    }

    protected boolean confirm(String message) {
        return JOptionPane.showConfirmDialog(this, message, "Please confirm",
            JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    /** Selected row's first column (the id), or -1 after telling the user to select a row. */
    protected int selectedId() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a row in the table first.");
            return -1;
        }
        int row = table.convertRowIndexToModel(viewRow);
        if (row < 0 || row >= tableModel.getRowCount()) {
            showError("The selected row is no longer available.");
            return -1;
        }
        Object val = tableModel.getValueAt(row, 0);
        if (val instanceof Number) return ((Number) val).intValue();
        showError("Could not read the selected record ID.");
        return -1;
    }

    private static boolean showingDbError = false;
    private static long lastDbErrorShownMs = 0L;

    protected void showDbError() {
        JOptionPane.showMessageDialog(this,
            "Cannot reach the database: " + com.tea.db.DBConnection.lastError,
            "Database Error", JOptionPane.ERROR_MESSAGE);
    }

    /** Shows the DB error once if the last query failed due to connectivity, returning true when DB is down. */
    protected boolean checkDbDown() {
        if (!com.tea.db.DBConnection.hasError()) return false;
        long now = System.currentTimeMillis();
        if (!showingDbError && (now - lastDbErrorShownMs > 1000L)) {
            showingDbError = true;
            try {
                lastDbErrorShownMs = now;
                showDbError();
            } finally {
                showingDbError = false;
            }
        }
        return true;
    }
}
