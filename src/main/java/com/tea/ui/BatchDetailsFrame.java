package com.tea.ui;

import com.tea.dao.CollectorDAO;
import com.tea.dao.FactoryBatchDAO;
import com.tea.dao.TeaBatchDAO;
import com.tea.model.Collector;
import com.tea.model.FactoryBatch;
import com.tea.model.TeaBatch;
import com.tea.util.Codes;
import com.tea.util.TeaCalc;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.sql.Date;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class BatchDetailsFrame extends FormFrame {
    private static final double MAX_CAPACITY = 100000.0;

    private final TeaBatchDAO teaDao = new TeaBatchDAO();
    private final FactoryBatchDAO factoryDao = new FactoryBatchDAO();
    private final JTextField txtDate = new JTextField();
    private final JTextField txtGrade = new JTextField();
    private final JTextField txtFactory = new JTextField();
    private final JTextField txtCapacity = new JTextField(String.valueOf(FactoryBatch.DEFAULT_CAPACITY));
    private final JTextField txtFactoryId = new JTextField();
    private final JComboBox<Collector> cmbCollector = new JComboBox<>();
    private final DefaultListModel<TeaBatch> teaListModel = new DefaultListModel<>();
    private final JList<TeaBatch> lstTeaBatches = new JList<>(teaListModel);
    private final JLabel lblFillStatus = new JLabel("Selected: 0.00 kg");

    /** A collector only sees their own tea batches (and the factory batches made from them); 0 = no restriction. */
    private final int scopeCollectorId;
    private final String roleName;

    public BatchDetailsFrame(String role, int userId) {
        super("Batch Details", 780, "Admin".equalsIgnoreCase(role) ? 840 : 560);
        boolean admin = "Admin".equalsIgnoreCase(role);
        roleName = role;
        scopeCollectorId = "Collector".equalsIgnoreCase(role) ? userId : 0;

        addRow("Date (yyyy-MM-dd)", txtDate);
        if (admin) {   // only admin can add/edit/delete batches
            addRow("Quality grade (tea batch)", txtGrade);
            addRow("Collector (tea batch)", cmbCollector);
            addRow("Factory name (factory batch)", txtFactory);
            addRow("Capacity (kg) (factory batch)", txtCapacity);
            lstTeaBatches.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
            lstTeaBatches.setVisibleRowCount(5);
            JScrollPane teaScroll = new JScrollPane(lstTeaBatches);
            teaScroll.setPreferredSize(new Dimension(320, 96));
            addRow("Tea batches (Ctrl+click multiple)", teaScroll);
            addRow("Selected weight vs capacity", lblFillStatus);
            addRow("Factory batch ID (edit/delete, e.g. F001)", txtFactoryId);
            loadChoices();

            lstTeaBatches.addListSelectionListener(e -> {
                if (!e.getValueIsAdjusting()) updateFillStatus();
            });
            txtCapacity.getDocument().addDocumentListener(new DocumentListener() {
                public void insertUpdate(DocumentEvent e) { updateFillStatus(); }
                public void removeUpdate(DocumentEvent e) { updateFillStatus(); }
                public void changedUpdate(DocumentEvent e) { updateFillStatus(); }
            });
        }

        JButton btnTea = new JButton("Tea Batches");
        JButton btnFactory = new JButton("Factory Batches");
        JButton btnClose = new JButton("Close");
        buttons.add(btnTea);
        buttons.add(btnFactory);
        if (admin) {
            JButton btnAddTea = new JButton("Add Tea Batch");
            JButton btnAddFactory = new JButton("Add Factory Batch");
            JButton btnUpdFactory = new JButton("Update Factory Batch");
            JButton btnDelFactory = new JButton("Delete Factory Batch");
            buttons.add(btnAddTea);
            buttons.add(btnAddFactory);
            buttons.add(btnUpdFactory);
            buttons.add(btnDelFactory);
            btnAddTea.addActionListener(e -> addTea());
            btnAddFactory.addActionListener(e -> saveFactory(true));
            btnUpdFactory.addActionListener(e -> saveFactory(false));
            btnDelFactory.addActionListener(e -> deleteFactory());
            txtFactoryId.addActionListener(e -> loadFactory());   // Enter loads it into the form
        }
        buttons.add(btnClose);

        btnTea.addActionListener(e -> showTea());
        btnFactory.addActionListener(e -> showFactory());
        btnClose.addActionListener(e -> dispose());
        txtDate.addActionListener(e -> showTea());
    }

    /** Re-reads the collector / tea batch lists when the window is brought to the front. */
    @Override
    protected void onActivated() {
        if ("Admin".equalsIgnoreCase(roleName)) loadChoices();
    }

    private void loadChoices() {
        Collector selC = (Collector) cmbCollector.getSelectedItem();
        cmbCollector.removeAllItems();
        for (Collector c : new CollectorDAO().getAll()) cmbCollector.addItem(c);
        cmbCollector.setSelectedIndex(-1);
        if (selC != null)
            for (int i = 0; i < cmbCollector.getItemCount(); i++)
                if (cmbCollector.getItemAt(i).getId() == selC.getId()) {
                    cmbCollector.setSelectedIndex(i);
                    break;
                }
        reloadTeaBatches();
    }

    private void updateFillStatus() {
        double sum = 0.0;
        List<TeaBatch> sel = lstTeaBatches.getSelectedValuesList();
        for (TeaBatch b : sel) sum += b.getTotalWeight();
        sum = TeaCalc.round2(sum);
        try {
            double cap = number(txtCapacity.getText(), "Capacity");
            if (cap <= 0) throw new IllegalArgumentException();
            double pct = sum * 100.0 / cap;
            String note = sum > cap + 0.0001 ? "OVER CAPACITY"
                        : sum < cap * FactoryBatch.MIN_FILL_RATIO ? "Below 80% target"
                        : "Within target";
            lblFillStatus.setText(String.format("%d batch(es): %.2f / %.2f kg (%.1f%% - %s)",
                sel.size(), sum, cap, pct, note));
        } catch (IllegalArgumentException ex) {
            lblFillStatus.setText(String.format("%d batch(es): %.2f kg", sel.size(), sum));
        }
    }

    /** Empty date box = all dates. */
    private Date readDate() {
        if (txtDate.getText().trim().isEmpty()) return null;
        return date(txtDate.getText(), "Date");
    }

    private void showTea() {
        try {
            Date d = readDate();
            List<TeaBatch> list = teaDao.getByDate(d, scopeCollectorId);
            if (list.isEmpty() && dbDown()) return;
            StringBuilder sb = new StringBuilder("Tea batches " + (d == null ? "(all dates)" : "on " + d) + "\n\n");
            sb.append(String.format("%-8s %-11s %12s %-8s %-9s %-8s%n", "Batch", "Date", "Weight (kg)", "Grade", "Collector", "Factory"));
            for (TeaBatch b : list) {
                sb.append(String.format("%-8s %-11s %12s %-8s %-9s %-8s%n", "B" + String.format("%03d", b.getBatchId()),
                    b.getBatchDate(), fmt(b.getTotalWeight()), b.getQualityGrade(),
                    b.getCollectorId() > 0 ? Codes.collector(b.getCollectorId()) : "-",
                    b.getFactoryBatchId() > 0 ? "F" + String.format("%03d", b.getFactoryBatchId()) : "-"));
            }
            if (list.isEmpty()) sb.append("(no tea batches found)\n");
            say(sb.toString());
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        }
    }

    private void showFactory() {
        try {
            Date d = readDate();
            List<FactoryBatch> list = factoryDao.getByDate(d, scopeCollectorId);
            if (list.isEmpty() && dbDown()) return;
            StringBuilder sb = new StringBuilder("Factory batches " + (d == null ? "(all dates)" : "dispatched on " + d) + "\n\n");
            sb.append(String.format("%-8s %-11s %11s %11s %7s %-22s %s%n",
                "Factory", "Dispatched", "Weight (kg)", "Cap. (kg)", "Fill %", "Factory name", "Tea batches"));
            for (FactoryBatch f : list) {
                sb.append(String.format("%-8s %-11s %11s %11s %6.1f%% %-22s %s%n",
                    "F" + String.format("%03d", f.getFactoryBatchId()),
                    f.getDispatchDate(), fmt(f.getTotalWeight()), fmt(f.getCapacity()),
                    f.getFillPercent(), f.getFactoryName(), f.getBatchSummary()));
            }
            if (list.isEmpty()) sb.append("(no factory batches found)\n");
            say(sb.toString());
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        }
    }

    private void reloadTeaBatches() {
        Set<Integer> selectedIds = new HashSet<>();
        for (TeaBatch b : lstTeaBatches.getSelectedValuesList()) selectedIds.add(b.getBatchId());
        teaListModel.clear();
        for (TeaBatch b : teaDao.getByDate(null)) teaListModel.addElement(b);
        selectTeaBatchIds(selectedIds);
        updateFillStatus();
    }

    private void selectTeaBatchIds(Set<Integer> ids) {
        if (ids == null || ids.isEmpty()) {
            lstTeaBatches.clearSelection();
            return;
        }
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < teaListModel.size(); i++) {
            if (ids.contains(teaListModel.getElementAt(i).getBatchId())) indices.add(i);
        }
        int[] idxArr = new int[indices.size()];
        for (int i = 0; i < indices.size(); i++) idxArr[i] = indices.get(i);
        lstTeaBatches.setSelectedIndices(idxArr);
    }

    private void addTea() {
        try {
            Date d = pastOrTodayDate(txtDate.getText(), "Dispatch date");
            String grade = txtGrade.getText().trim();
            String gradeErr = com.tea.util.Validator.text(grade, "Quality grade", com.tea.util.Validator.GRADE_MAX);
            if (gradeErr != null) throw new IllegalArgumentException(gradeErr);
            Collector c = (Collector) cmbCollector.getSelectedItem();
            if (c == null) throw new IllegalArgumentException("Please select a collector.");
            if (!teaDao.add(new TeaBatch(0, d, 0, grade, c.getId()))) { error(teaDao.getLastError()); loadChoices(); return; }   // weight starts at 0 and follows its collection records
            reloadTeaBatches();
            showTea();
            output.setText("Tea batch added. Its weight is filled in automatically from collection records.\n\n" + output.getText());
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        }
    }

    /** Accepts F001 or 1; rejects 0, negative, or malformed IDs. */
    private int factoryId() {
        String t = txtFactoryId.getText().trim().toUpperCase();
        if (t.startsWith("F")) t = t.substring(1);
        if (!t.matches("[0-9]{1,9}")) throw new IllegalArgumentException("Factory batch ID must be a positive number (e.g. F001 or 1).");
        int id = Integer.parseInt(t);
        if (id <= 0) throw new IllegalArgumentException("Factory batch ID must be a positive number (e.g. F001 or 1).");
        return id;
    }

    private void loadFactory() {
        try {
            int id = factoryId();
            FactoryBatch f = factoryDao.getById(id);
            if (f == null) { if (!dbDown()) error("Factory batch F" + String.format("%03d", id) + " was not found."); return; }
            txtDate.setText(f.getDispatchDate() != null ? f.getDispatchDate().toString() : "");
            txtFactory.setText(f.getFactoryName());
            txtCapacity.setText(fmt(f.getCapacity()));
            reloadTeaBatches();
            selectTeaBatchIds(new HashSet<>(f.getBatchIds()));
            updateFillStatus();
            say("Loaded F" + String.format("%03d", id) + ". Change date / factory / capacity / tea batches and press Update Factory Batch.");
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        }
    }

    private void saveFactory(boolean add) {
        try {
            int id = add ? 0 : factoryId();
            if (!add && factoryDao.getById(id) == null) {
                if (!dbDown()) error("Factory batch F" + String.format("%03d", id) + " was not found.");
                return;
            }
            Date d = pastOrTodayDate(txtDate.getText(), "Dispatch date");
            String name = txtFactory.getText().trim();
            String nameErr = com.tea.util.Validator.text(name, "Factory name", com.tea.util.Validator.FACTORY_MAX);
            if (nameErr != null) throw new IllegalArgumentException(nameErr);
            double capacity = number(txtCapacity.getText(), "Capacity");
            if (capacity <= 0) throw new IllegalArgumentException("Capacity must be greater than 0.");
            if (capacity > MAX_CAPACITY) throw new IllegalArgumentException("Capacity looks too large (max " + (int) MAX_CAPACITY + " kg).");

            List<TeaBatch> selected = lstTeaBatches.getSelectedValuesList();
            if (selected.isEmpty()) {
                throw new IllegalArgumentException("Please select one or more tea batches (hold Ctrl to select multiple).");
            }

            List<Integer> batchIds = new ArrayList<>();
            double totalWeight = 0.0;
            for (TeaBatch b : selected) {
                if (b.getFactoryBatchId() > 0 && b.getFactoryBatchId() != id) {
                    throw new IllegalArgumentException(String.format(
                        "Tea batch B%03d is already assigned to factory batch F%03d.", b.getBatchId(), b.getFactoryBatchId()));
                }
                if (b.getBatchDate() != null && d.before(b.getBatchDate())) {
                    throw new IllegalArgumentException(String.format(
                        "Dispatch date (%s) cannot be earlier than tea batch B%03d date (%s).", d, b.getBatchId(), b.getBatchDate()));
                }
                batchIds.add(b.getBatchId());
                totalWeight += b.getTotalWeight();
            }
            totalWeight = TeaCalc.round2(totalWeight);
            if (totalWeight > capacity + 0.0001) {
                throw new IllegalArgumentException(String.format(
                    "Total weight (%.2f kg) exceeds factory batch capacity (%.2f kg). Remove a tea batch or increase capacity.",
                    totalWeight, capacity));
            }
            if (totalWeight < capacity * FactoryBatch.MIN_FILL_RATIO) {
                double pct = totalWeight * 100.0 / capacity;
                if (JOptionPane.showConfirmDialog(this,
                        String.format("Total weight (%.2f kg) is %.1f%% of capacity (%.2f kg), which is below 80%%.\n" +
                            "Factory batch weight should be close to or equal to capacity. Save anyway?",
                            totalWeight, pct, capacity),
                        "Under capacity warning", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
                    return;
                }
            }

            FactoryBatch fb = new FactoryBatch(id, d, totalWeight, capacity, name, batchIds);
            if (!(add ? factoryDao.add(fb) : factoryDao.update(fb))) {
                error(factoryDao.getLastError());
                reloadTeaBatches();
                return;
            }
            reloadTeaBatches();
            showFactory();
            String msg = add
                ? "Factory batch added (" + batchIds.size() + " tea batch(es), total " + fmt(totalWeight) + " / " + fmt(capacity) + " kg)."
                : "Factory batch F" + String.format("%03d", id) + " updated (" + batchIds.size() + " tea batch(es), total " + fmt(totalWeight) + " / " + fmt(capacity) + " kg).";
            output.setText(msg + "\n\n" + output.getText());
            output.setCaretPosition(0);
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        }
    }

    private void deleteFactory() {
        try {
            int id = factoryId();
            if (factoryDao.getById(id) == null) { if (!dbDown()) error("Factory batch F" + String.format("%03d", id) + " was not found."); return; }
            if (JOptionPane.showConfirmDialog(this, "Delete factory batch F" + String.format("%03d", id) + "?", "Confirm delete",
                    JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) return;
            if (!factoryDao.delete(id)) { error(factoryDao.getLastError()); return; }
            txtFactoryId.setText("");
            reloadTeaBatches();
            showFactory();
            output.setText("Factory batch F" + String.format("%03d", id) + " deleted (linked tea batches are now unassigned).\n\n" + output.getText());
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        }
    }
}
