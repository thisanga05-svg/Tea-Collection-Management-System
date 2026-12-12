package com.tea.ui;

import com.tea.dao.CollectorDAO;
import com.tea.dao.TeaBatchDAO;
import com.tea.model.Collector;
import com.tea.model.TeaBatch;
import com.tea.util.Validator;
import javax.swing.*;
import java.sql.Date;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

public class BatchPanel extends BasePanel {
    private final TeaBatchDAO dao = new TeaBatchDAO();
    private final JTextField txtDate = new JTextField(LocalDate.now().toString());
    private final JTextField txtGrade = new JTextField();
    private final JComboBox<Collector> cmbCollector = new JComboBox<>();

    public BatchPanel(String role, int userId) {
        super(role, userId, new String[]{"Batch ID", "Date", "Total Weight (kg)", "Quality Grade", "Collector ID", "Factory Batch"});

        formPanel.add(new JLabel("Date (YYYY-MM-DD):"));
        formPanel.add(txtDate);
        formPanel.add(new JLabel("Quality Grade:"));
        formPanel.add(txtGrade);
        formPanel.add(new JLabel("Collector:"));
        formPanel.add(cmbCollector);

        JButton btnAdd = new JButton("Add Batch");
        JButton btnGrade = new JButton("Update Grade of Selected");
        JButton btnDelete = new JButton("Delete Selected");
        JButton btnClear = new JButton("Clear");

        // selecting a row puts its grade in the box, ready for "Update Grade"
        table.getSelectionModel().addListSelectionListener(ev -> {
            int viewRow = table.getSelectedRow();
            if (ev.getValueIsAdjusting() || viewRow < 0) return;
            int row = table.convertRowIndexToModel(viewRow);
            if (row >= 0 && row < tableModel.getRowCount()) {
                Object grade = tableModel.getValueAt(row, 3);
                txtGrade.setText(grade == null ? "" : grade.toString());
            }
        });

        btnAdd.addActionListener(e -> {
            String gradeErr = Validator.text(txtGrade.getText(), "Quality grade", Validator.GRADE_MAX);
            if (gradeErr != null) { showError(gradeErr); return; }
            Collector c = (Collector) cmbCollector.getSelectedItem();
            if (c == null) { showError("Please select a collector (add a collector first if none exist)."); return; }
            Date d;
            try {
                d = Date.valueOf(LocalDate.parse(txtDate.getText().trim()));
            } catch (DateTimeParseException ex) {
                showError("Date must be a valid date in YYYY-MM-DD format."); return;
            }
            // weight starts at 0 and is calculated from the collection records
            if (dao.add(new TeaBatch(0, d, 0, txtGrade.getText().trim(), c.getId()))) {
                txtGrade.setText("");
                refreshData();
            } else {
                showError(dao.getLastError());
                refreshData();
            }
        });

        btnGrade.addActionListener(e -> {
            int id = selectedId();
            if (id < 0) return;
            String gradeErr = Validator.text(txtGrade.getText(), "Quality grade", Validator.GRADE_MAX);
            if (gradeErr != null) { showError(gradeErr); return; }
            if (dao.updateGrade(id, txtGrade.getText().trim())) refreshData(); else showError(dao.getLastError());
        });

        btnDelete.addActionListener(e -> {
            int id = selectedId();
            if (id < 0) return;
            if (!confirm("Delete tea batch B" + String.format("%03d", id) + "?")) return;
            if (dao.delete(id)) { txtGrade.setText(""); refreshData(); } else showError(dao.getLastError());
        });

        btnClear.addActionListener(e -> {
            txtDate.setText(LocalDate.now().toString());
            txtGrade.setText("");
            table.clearSelection();
        });

        buttonPanel.add(btnAdd);
        buttonPanel.add(btnGrade);
        buttonPanel.add(btnDelete);
        buttonPanel.add(btnClear);

        applyPermissions("Admin".equalsIgnoreCase(role));
        refreshData();
    }

    @Override
    public void refreshData() {
        Collector sel = (Collector) cmbCollector.getSelectedItem();
        cmbCollector.removeAllItems();
        java.util.List<Collector> cols = new CollectorDAO().getAll();
        if (cols.isEmpty() && checkDbDown()) return;
        for (Collector c : cols) cmbCollector.addItem(c);
        cmbCollector.setSelectedIndex(-1);
        if (sel != null)
            for (int i = 0; i < cmbCollector.getItemCount(); i++)
                if (cmbCollector.getItemAt(i).getId() == sel.getId()) {
                    cmbCollector.setSelectedIndex(i);
                    break;
                }

        tableModel.setRowCount(0);
        // a collector only sees their own batches
        int scope = "Collector".equalsIgnoreCase(currentRole) ? currentUserId : 0;
        java.util.List<TeaBatch> batches = dao.getByDate(null, scope);
        if (batches.isEmpty() && checkDbDown()) return;
        for (TeaBatch b : batches) {
            tableModel.addRow(new Object[]{
                b.getBatchId(), b.getBatchDate(), String.format("%.2f", b.getTotalWeight()), b.getQualityGrade(),
                b.getCollectorId(), b.getFactoryBatchId() > 0 ? String.format("F%03d", b.getFactoryBatchId()) : "-"
            });
        }
    }
}
