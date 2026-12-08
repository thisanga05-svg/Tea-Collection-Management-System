package com.tea.ui;

import com.tea.dao.AdminDAO;
import com.tea.model.Admin;
import com.tea.util.Validator;
import javax.swing.*;
import java.util.ArrayList;
import java.util.List;

public class AdminPanel extends BasePanel {
    private final AdminDAO dao = new AdminDAO();
    private final JTextField txtName = new JTextField();
    private final JTextField txtContact = new JTextField();
    private final JTextField txtUser = new JTextField();
    private final JPasswordField txtPass = new JPasswordField();
    private List<Admin> shown = new ArrayList<>();

    public AdminPanel(String role, int userId) {
        super(role, userId, new String[]{"Admin ID", "Name", "Contact No", "Username"});

        formPanel.add(new JLabel("Name:")); formPanel.add(txtName);
        formPanel.add(new JLabel("Contact No:")); formPanel.add(txtContact);
        formPanel.add(new JLabel("Username:")); formPanel.add(txtUser);
        formPanel.add(new JLabel("Password (blank = keep, when updating):")); formPanel.add(txtPass);

        JButton btnAdd = new JButton("Add Admin");
        JButton btnUpdate = new JButton("Update Selected");
        JButton btnRemove = new JButton("Remove Selected");
        JButton btnClear = new JButton("Clear");

        table.getSelectionModel().addListSelectionListener(ev -> {
            int row = table.getSelectedRow();
            if (ev.getValueIsAdjusting() || row < 0 || row >= shown.size()) return;
            Admin a = shown.get(row);
            txtName.setText(a.getName());
            txtContact.setText(a.getContactNo());
            txtUser.setText(a.getUsername());
            txtPass.setText("");
        });

        btnAdd.addActionListener(e -> {
            String err = check(true);
            if (err != null) { showError(err); return; }
            Admin a = new Admin(0, txtName.getText().trim(), txtContact.getText().trim(), txtUser.getText().trim(), new String(txtPass.getPassword()));
            if (dao.register(a)) {
                clearForm();
                refreshData();
            } else showError(dao.getLastError());
        });

        btnUpdate.addActionListener(e -> {
            int id = selectedId();
            if (id < 0) return;
            String err = check(false);
            if (err != null) { showError(err); return; }
            Admin a = new Admin(id, txtName.getText().trim(), txtContact.getText().trim(), txtUser.getText().trim(), "");
            if (dao.update(a, new String(txtPass.getPassword()))) {
                clearForm();
                refreshData();
            } else showError(dao.getLastError());
        });

        btnRemove.addActionListener(e -> {
            int id = selectedId();
            if (id < 0) return;
            if (id == currentUserId) { showError("You cannot delete the account you are logged in with."); return; }
            if (dao.hasPayments(id)) {
                showError("This admin created payments. Deleting the admin would delete those payments too, so it is blocked.");
                return;
            }
            if (!confirm("Delete admin A" + String.format("%03d", id) + "?")) return;
            if (dao.delete(id)) { clearForm(); refreshData(); } else showError(dao.getLastError());
        });

        btnClear.addActionListener(e -> clearForm());

        buttonPanel.add(btnAdd);
        buttonPanel.add(btnUpdate);
        buttonPanel.add(btnRemove);
        buttonPanel.add(btnClear);
        applyPermissions("Admin".equalsIgnoreCase(role));
        refreshData();
    }

    private String check(boolean adding) {
        String e = Validator.text(txtName.getText(), "Name", Validator.NAME_MAX);
        if (e == null) e = Validator.contact(txtContact.getText());
        if (e == null) e = Validator.username(txtUser.getText());
        if (e == null && (adding || txtPass.getPassword().length > 0)) e = Validator.password(new String(txtPass.getPassword()));
        return e;
    }

    private void clearForm() {
        txtName.setText(""); txtContact.setText(""); txtUser.setText(""); txtPass.setText("");
        table.clearSelection();
    }

    @Override
    public void refreshData() {
        tableModel.setRowCount(0);
        shown = dao.getAll();
        if (shown.isEmpty() && checkDbDown()) return;
        for (Admin a : shown) {
            tableModel.addRow(new Object[]{a.getId(), a.getName(), a.getContactNo(), a.getUsername()});
        }
    }
}
