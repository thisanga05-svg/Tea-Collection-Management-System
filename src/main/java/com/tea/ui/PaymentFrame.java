package com.tea.ui;

import com.tea.dao.AdminDAO;
import com.tea.dao.PaymentDAO;
import com.tea.dao.SupplierDAO;
import com.tea.model.Admin;
import com.tea.model.Payment;
import com.tea.model.Supplier;
import com.tea.util.Codes;
import javax.swing.*;
import java.awt.*;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

public class PaymentFrame extends FormFrame {
    /** Drop-down entry, shown as "A001 - System Admin". */
    private static class AdminItem {
        final Admin admin;
        AdminItem(Admin a) { this.admin = a; }
        @Override public String toString() { return Codes.admin(admin.getId()) + " - " + admin.getName(); }
    }

    private static class SupplierItem {
        final Supplier s;
        SupplierItem(Supplier s) { this.s = s; }
        @Override public String toString() { return Codes.supplier(s.getId()) + " - " + s.getName(); }
    }

    private final PaymentDAO dao = new PaymentDAO();
    private final AdminDAO adminDao = new AdminDAO();
    private final String role;
    private final int userId;
    private final JTextField txtId = new JTextField();
    private final JTextField txtDate = new JTextField();
    private final JComboBox<SupplierItem> cmbSupplier = new JComboBox<>();
    private final JComboBox<AdminItem> cmbAdmin = new JComboBox<>();
    private final JComboBox<String> cmbStatus = new JComboBox<>(new String[]{"Due", "Received"});
    private final JTextField txtFilterSupplier = new JTextField();
    private final JCheckBox chkDueOnly = new JCheckBox("Due payments only");

    public PaymentFrame(String role, int userId) {
        super("Payment Management", 860, 680);
        this.role = role;
        this.userId = userId;
        boolean canEdit = "Admin".equalsIgnoreCase(role);

        addRow("Payment ID", txtId);
        addRow("Date (yyyy-MM-dd)", txtDate);
        addRow("Supplier", cmbSupplier);
        addRow("Admin", cmbAdmin);
        addRow("Status", cmbStatus);

        JButton btnAdd = new JButton("Add Payment");
        JButton btnView = new JButton(canEdit ? "Filter" : "View All");
        JButton btnPay = new JButton("Pay Selected");
        JButton btnPayAll = new JButton("Pay All Due");
        JButton btnUpdate = new JButton("Update Payment");
        JButton btnDelete = new JButton("Delete Payment");
        JButton btnClear = new JButton("Clear");

        if (canEdit) {
            JPanel filterControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
            filterControls.add(chkDueOnly);
            filterControls.add(btnView);
            JPanel filterBox = new JPanel(new BorderLayout(8, 0));
            filterBox.add(txtFilterSupplier, BorderLayout.CENTER);
            filterBox.add(filterControls, BorderLayout.EAST);
            addRow("Filter by supplier name", filterBox);

            buttons.add(btnAdd);
            buttons.add(btnPay);
            buttons.add(btnPayAll);
            buttons.add(btnUpdate);
            buttons.add(btnDelete);
            buttons.add(btnClear);
        } else {
            buttons.add(btnView);
        }

        loadChoices();

        btnAdd.addActionListener(e -> save(true));
        btnUpdate.addActionListener(e -> save(false));
        btnDelete.addActionListener(e -> deletePayment());
        btnPay.addActionListener(e -> paySelected());
        btnPayAll.addActionListener(e -> payAllDue());
        btnView.addActionListener(e -> viewAll());
        btnClear.addActionListener(e -> clearForm());
        txtId.addActionListener(e -> loadByCode());   // Enter loads an existing payment
        txtFilterSupplier.addActionListener(e -> viewAll());
        chkDueOnly.addActionListener(e -> viewAll());

        if (!canEdit) {
            txtId.setEditable(false); txtDate.setEditable(false);
            cmbAdmin.setEnabled(false); cmbSupplier.setEnabled(false); cmbStatus.setEnabled(false);
        }
        clearForm();
        viewAll();
    }

    /** Re-reads the admin / supplier lists when the window is brought to the front, keeping the selections. */
    @Override
    protected void onActivated() {
        loadChoices();
    }

    private void loadChoices() {
        AdminItem selA = (AdminItem) cmbAdmin.getSelectedItem();
        SupplierItem selS = (SupplierItem) cmbSupplier.getSelectedItem();
        cmbAdmin.removeAllItems();
        for (Admin a : adminDao.getAll()) cmbAdmin.addItem(new AdminItem(a));
        cmbSupplier.removeAllItems();
        for (Supplier sp : new SupplierDAO().getAll()) cmbSupplier.addItem(new SupplierItem(sp));
        if (selA != null) selectAdmin(selA.admin.getId());
        if (selS != null)
            for (int i = 0; i < cmbSupplier.getItemCount(); i++)
                if (cmbSupplier.getItemAt(i).s.getId() == selS.s.getId()) cmbSupplier.setSelectedIndex(i);
    }

    private void selectAdmin(int adminId) {
        if (adminId <= 0) {
            cmbAdmin.setSelectedIndex(-1);
            return;
        }
        for (int i = 0; i < cmbAdmin.getItemCount(); i++) {
            if (cmbAdmin.getItemAt(i).admin.getId() == adminId) { cmbAdmin.setSelectedIndex(i); return; }
        }
    }

    private void clearForm() {
        txtId.setText(dao.nextCode());
        txtDate.setText(LocalDate.now().toString());
        cmbStatus.setSelectedItem("Due");
        if (cmbSupplier.getItemCount() > 0) cmbSupplier.setSelectedIndex(0);
        if ("Admin".equalsIgnoreCase(role)) selectAdmin(userId);   // default to the logged-in admin
    }

    private Payment readForm() {
        String code = code(txtId.getText(), "Payment ID", "P");
        Date d = date(txtDate.getText(), "Date");
        AdminItem item = (AdminItem) cmbAdmin.getSelectedItem();
        String status = (String) cmbStatus.getSelectedItem();
        if (item == null && "Received".equalsIgnoreCase(status)) {
            throw new IllegalArgumentException("Please select the Admin who paid out this payment.");
        }
        SupplierItem sup = (SupplierItem) cmbSupplier.getSelectedItem();
        if (sup == null) throw new IllegalArgumentException("Please select a supplier (no suppliers exist yet).");
        return new Payment(0, code, sup.s.getId(), item != null ? item.admin.getId() : 0, d, status);
    }

    private void save(boolean add) {
        try {
            Payment p = readForm();
            Payment existing = dao.getByCode(p.getCode());
            boolean exists = existing != null;
            if (!exists && dbDown()) return;
            if (add && exists) { error("Payment " + p.getCode() + " already exists. Use Update Payment, or Clear for a new ID."); return; }
            if (!add && !exists) { error("Payment " + p.getCode() + " was not found. Use Add Payment for a new entry."); return; }
            if (!add && existing.getSupplierId() != p.getSupplierId()) {
                error("The supplier of an existing payment cannot be changed."); return;
            }
            if (!add && "Received".equalsIgnoreCase(existing.getStatus()) && "Due".equalsIgnoreCase(p.getStatus())
                    && JOptionPane.showConfirmDialog(this, "Payment " + p.getCode() + " was already paid out (Received).\nSet it back to Due?",
                        "Confirm status change", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
                say("Status change cancelled."); return;
            }
            if (!(add ? dao.add(p) : dao.update(p))) {
                if (add && com.tea.db.DBConnection.hasDuplicateError()) {
                    txtId.setText(dao.nextCode());
                    error("That Payment ID was just used by someone else. A new ID (" + txtId.getText() + ") has been filled in; press Add Payment again.");
                } else error(dao.getLastError());
                return;
            }
            String msg = "Payment " + p.getCode() + (add ? " added." : " updated.");
            clearForm();
            viewAll();
            output.setText(msg + "\n\n" + output.getText());
            output.setCaretPosition(0);
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        }
    }

    private void paySelected() {
        try {
            String c = code(txtId.getText(), "Payment ID", "P");
            Payment p = dao.getByCode(c);
            if (p == null && dbDown()) return;
            if (p == null) { error("Payment " + c + " was not found. Enter a Due payment ID (e.g. P002) and press Pay Selected."); return; }
            if ("Received".equalsIgnoreCase(p.getStatus())) {
                error("Payment " + c + " is already Received (paid out).");
                return;
            }
            String supLabel = Codes.supplier(p.getSupplierId());
            double amount = 0.0;
            for (Object[] r : dao.getSummaries("Admin", userId, null, false)) {
                if (c.equals(r[0])) {
                    supLabel = r[1] + " (" + r[2] + ")";
                    amount = r[6] instanceof Number ? ((Number) r[6]).doubleValue() : 0.0;
                    break;
                }
            }
            if (JOptionPane.showConfirmDialog(this,
                    String.format("Pay Due payment %s for %s%nAmount: Rs. %s%nMark as Received today?",
                        c, supLabel, fmt(amount)),
                    "Confirm payment", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE) != JOptionPane.YES_OPTION) {
                return;
            }
            if (!dao.pay(c, userId, Date.valueOf(LocalDate.now()))) {
                error(dao.getLastError());
                return;
            }
            clearForm();
            viewAll();
            output.setText("Payment " + c + " paid (marked Received).\n\n" + output.getText());
            output.setCaretPosition(0);
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        }
    }

    private void payAllDue() {
        String filter = txtFilterSupplier.getText().trim();
        List<Object[]> dueRows = dao.getSummaries("Admin", userId, filter, true);
        if (dueRows.isEmpty() && dbDown()) return;
        if (dueRows.isEmpty()) {
            say("No Due payments found" + (filter.isEmpty() ? "." : " matching supplier '" + filter + "'."));
            return;
        }
        double total = 0.0;
        for (Object[] r : dueRows) {
            if (r[6] instanceof Number) total += ((Number) r[6]).doubleValue();
        }
        String scope = filter.isEmpty() ? "all suppliers" : "supplier filter '" + filter + "'";
        if (JOptionPane.showConfirmDialog(this,
                String.format("Pay %d Due payment(s) for %s%nTotal amount: Rs. %s%nMark all as Received today?",
                    dueRows.size(), scope, fmt(total)),
                "Confirm bulk payment", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE) != JOptionPane.YES_OPTION) {
            return;
        }
        int paid = dao.payAllDue(filter, userId, Date.valueOf(LocalDate.now()));
        if (paid < 0) {
            error(dao.getLastError());
            return;
        }
        clearForm();
        viewAll();
        output.setText(String.format("%d Due payment(s) paid (Rs. %s marked Received).%n%n%s",
            paid, fmt(total), output.getText()));
        output.setCaretPosition(0);
    }

    private void deletePayment() {
        try {
            String c = code(txtId.getText(), "Payment ID", "P");
            Payment p = dao.getByCode(c);
            if (p == null && dbDown()) return;
            if (p == null) { error("Payment " + c + " was not found."); return; }
            if ("Received".equalsIgnoreCase(p.getStatus())) {
                error("Payment " + c + " is already Received (paid out), so it cannot be deleted.");
                return;
            }
            if (JOptionPane.showConfirmDialog(this, "Delete payment " + c + "?", "Confirm delete",
                    JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) return;
            if (!dao.delete(c)) { error(dao.getLastError()); return; }
            clearForm();
            viewAll();
            output.setText("Payment " + c + " deleted.\n\n" + output.getText());
            output.setCaretPosition(0);
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        }
    }

    private void loadByCode() {
        try {
            String c = code(txtId.getText(), "Payment ID", "P");
            Payment p = dao.getByCode(c);
            if (p == null && dbDown()) return;
            if (p == null) { say("No payment with ID " + c + "."); return; }
            txtDate.setText(p.getPaymentDate() != null ? p.getPaymentDate().toString() : "");
            if (p.getAdminId() > 0) selectAdmin(p.getAdminId());
            else if ("Admin".equalsIgnoreCase(role)) selectAdmin(userId);
            else cmbAdmin.setSelectedIndex(-1);
            cmbSupplier.setSelectedIndex(-1);
            for (int i = 0; i < cmbSupplier.getItemCount(); i++)
                if (cmbSupplier.getItemAt(i).s.getId() == p.getSupplierId()) cmbSupplier.setSelectedIndex(i);
            cmbStatus.setSelectedItem(p.getStatus());
            say("Loaded " + c + ". Press Pay Selected (if Due), Update Payment, or Delete Payment.");
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        }
    }

    private void viewAll() {
        String filter = "Admin".equalsIgnoreCase(role) ? txtFilterSupplier.getText().trim() : "";
        boolean dueOnly = "Admin".equalsIgnoreCase(role) && chkDueOnly.isSelected();
        List<Object[]> rows = dao.getSummaries(role, userId, filter, dueOnly);
        if (rows.isEmpty() && dbDown()) return;
        StringBuilder sb = new StringBuilder();
        if ("Supplier".equalsIgnoreCase(role)) {
            appendSection(sb, "DUE TO BE RECEIVED", "Due", rows);
            sb.append('\n');
            appendSection(sb, "ALREADY RECEIVED", "Received", rows);
        } else {
            sb.append(String.format("%-9s %-8s %-20s %-8s %-11s %-9s %12s%n",
                "Payment", "Supplier", "Supplier Name", "Admin", "Date", "Status", "Amount Rs."));
            double totalDue = 0, totalReceived = 0;
            for (Object[] r : rows) {
                sb.append(line(r));
                double amt = r[6] instanceof Number ? ((Number) r[6]).doubleValue() : 0.0;
                if ("Due".equalsIgnoreCase(String.valueOf(r[5]))) totalDue += amt;
                else totalReceived += amt;
            }
            if (rows.isEmpty()) sb.append("(no matching payments)\n");
            sb.append(String.format("%nShowing %d payment(s) | Total Due: Rs. %s | Total Received: Rs. %s%n",
                rows.size(), fmt(totalDue), fmt(totalReceived)));
        }
        say(sb.toString());
    }

    private String line(Object[] r) {
        double amt = r[6] instanceof Number ? ((Number) r[6]).doubleValue() : 0.0;
        String supName = String.valueOf(r[2]);
        if (supName.length() > 20) supName = supName.substring(0, 17) + "...";
        return String.format("%-9s %-8s %-20s %-8s %-11s %-9s %12s%n",
            r[0], r[1], supName, r[3], r[4], r[5], fmt(amt));
    }

    private void appendSection(StringBuilder sb, String title, String status, List<Object[]> rows) {
        double total = 0;
        sb.append(title).append('\n');
        sb.append(String.format("%-9s %-8s %-11s %12s%n", "Payment", "Admin", "Date", "Amount Rs."));
        int n = 0;
        for (Object[] r : rows) {
            if (!status.equalsIgnoreCase(String.valueOf(r[5]))) continue;
            double amt = r[6] instanceof Number ? ((Number) r[6]).doubleValue() : 0.0;
            sb.append(String.format("%-9s %-8s %-11s %12s%n", r[0], r[3], r[4], fmt(amt)));
            total += amt;
            n++;
        }
        if (n == 0) sb.append("(none)\n");
        sb.append(String.format("Total %s: Rs. %s%n", status.equals("Due") ? "due" : "received", fmt(total)));
    }
}
