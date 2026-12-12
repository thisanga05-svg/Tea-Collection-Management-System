package com.tea.ui;

import com.tea.dao.CollectorDAO;
import com.tea.dao.SupplierDAO;
import com.tea.model.Collector;
import com.tea.model.Supplier;
import com.tea.util.Validator;
import javax.swing.*;
import java.util.List;

public class SupplierPanel extends BasePanel {
    private final SupplierDAO supplierDAO = new SupplierDAO();
    private final CollectorDAO collectorDAO = new CollectorDAO();
    private final JComboBox<Collector> cmbCollector = new JComboBox<>();
    private final JTextField txtName = new JTextField();
    private final JTextField txtContact = new JTextField();
    private final JComboBox<String> cmbLocation = new JComboBox<>(Validator.SUPPLIER_LOCATIONS);
    private final JTextField txtAccount = new JTextField();
    private final JTextField txtUser = new JTextField();
    private final JPasswordField txtPass = new JPasswordField();
    private List<Supplier> shown = new java.util.ArrayList<>();

    public SupplierPanel(String role, int userId) {
        super(role, userId, new String[]{"Supplier ID", "Name", "Contact No", "Location", "Account Details", "Collector ID", "Username"});

        formPanel.add(new JLabel("Name:")); formPanel.add(txtName);
        formPanel.add(new JLabel("Contact No:")); formPanel.add(txtContact);
        cmbLocation.setSelectedIndex(-1);
        formPanel.add(new JLabel("Location:")); formPanel.add(cmbLocation);
        formPanel.add(new JLabel("Account Details:")); formPanel.add(txtAccount);
        formPanel.add(new JLabel("Collector:")); formPanel.add(cmbCollector);
        formPanel.add(new JLabel("Username:")); formPanel.add(txtUser);
        formPanel.add(new JLabel("Password (blank = keep, when updating):")); formPanel.add(txtPass);

        JButton btnAdd = new JButton("Add Supplier");
        JButton btnUpdate = new JButton("Update Selected");
        JButton btnRemove = new JButton("Remove Selected");
        JButton btnClear = new JButton("Clear");

        // selecting a row loads it into the form so it can be edited (e.g. reassigned to another collector)
        table.getSelectionModel().addListSelectionListener(ev -> {
            int row = table.getSelectedRow();
            if (ev.getValueIsAdjusting() || row < 0 || row >= shown.size()) return;
            Supplier s = shown.get(row);
            txtName.setText(s.getName()); txtContact.setText(s.getContactNo());
            cmbLocation.setSelectedIndex(-1);
            if (s.getLocation() != null) {
                for (int i = 0; i < cmbLocation.getItemCount(); i++) {
                    if (cmbLocation.getItemAt(i).equalsIgnoreCase(s.getLocation().trim())) {
                        cmbLocation.setSelectedIndex(i);
                        break;
                    }
                }
            }
            txtAccount.setText(s.getAccountDetails());
            txtUser.setText(s.getUsername()); txtPass.setText("");
            cmbCollector.setSelectedIndex(-1);   // unassigned supplier (collector_id = 0) must not inherit a previous selection
            if (s.getCollectorId() > 0) {
                for (int i = 0; i < cmbCollector.getItemCount(); i++)
                    if (cmbCollector.getItemAt(i).getId() == s.getCollectorId()) cmbCollector.setSelectedIndex(i);
            }
        });

        btnAdd.addActionListener(e -> {
            String err = check(true);
            if (err != null) { showError(err); return; }
            if (supplierDAO.register(build(0))) {
                clearForm();
                refreshData();
            } else showError(supplierDAO.getLastError());
        });

        btnUpdate.addActionListener(e -> {
            int id = selectedId();
            if (id < 0) return;
            String err = check(false);
            if (err != null) { showError(err); return; }
            if (supplierDAO.update(build(id), new String(txtPass.getPassword()))) {
                clearForm();
                refreshData();
            } else showError(supplierDAO.getLastError());
        });

        btnRemove.addActionListener(e -> {
            int id = selectedId();
            if (id < 0) return;
            if (!confirm("Delete supplier S" + String.format("%03d", id) + "?\nTheir payments and collection records are deleted too, and batch totals are recalculated.")) return;
            if (supplierDAO.delete(id)) { clearForm(); refreshData(); } else showError(supplierDAO.getLastError());
        });

        btnClear.addActionListener(e -> clearForm());

        buttonPanel.add(btnAdd);
        buttonPanel.add(btnUpdate);
        buttonPanel.add(btnRemove);
        buttonPanel.add(btnClear);
        applyPermissions("Admin".equalsIgnoreCase(role));
        refreshData();
    }

    /** Validation shared by Add and Update. Password is only required when adding. */
    private String check(boolean adding) {
        String e = Validator.text(txtName.getText(), "Name", Validator.NAME_MAX);
        if (e == null) e = Validator.contact(txtContact.getText());
        if (e == null) e = Validator.supplierLocation((String) cmbLocation.getSelectedItem());
        if (e == null) e = Validator.text(txtAccount.getText(), "Account details", Validator.ACCOUNT_MAX);
        if (e == null && cmbCollector.getSelectedItem() == null) e = "Please select a collector (add a collector first if none exist).";
        if (e == null) e = Validator.username(txtUser.getText());
        if (e == null && (adding || txtPass.getPassword().length > 0)) e = Validator.password(new String(txtPass.getPassword()));
        return e;
    }

    private Supplier build(int id) {
        Collector sel = (Collector) cmbCollector.getSelectedItem();
        String loc = (String) cmbLocation.getSelectedItem();
        return new Supplier(id, txtName.getText().trim(), txtContact.getText().trim(), loc != null ? loc.trim() : "",
            txtAccount.getText().trim(), sel != null ? sel.getId() : 0, txtUser.getText().trim(), new String(txtPass.getPassword()));
    }

    private void clearForm() {
        txtName.setText(""); txtContact.setText(""); cmbLocation.setSelectedIndex(-1); txtAccount.setText("");
        txtUser.setText(""); txtPass.setText("");
        cmbCollector.setSelectedIndex(-1);
        table.clearSelection();
    }

    @Override
    public void refreshData() {
        // the collector list is re-read too, so collectors added later show up here
        Collector sel = (Collector) cmbCollector.getSelectedItem();
        cmbCollector.removeAllItems();
        List<Collector> cols = collectorDAO.getAll();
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
        shown = supplierDAO.getAll();
        if (shown.isEmpty() && checkDbDown()) return;
        for (Supplier s : shown) {
            tableModel.addRow(new Object[]{
                s.getId(), s.getName(), s.getContactNo(), s.getLocation(),
                s.getAccountDetails(), s.getCollectorId(), s.getUsername()
            });
        }
    }
}
