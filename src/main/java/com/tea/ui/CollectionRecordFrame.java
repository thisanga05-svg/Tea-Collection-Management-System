package com.tea.ui;

import com.tea.dao.CollectionRecordDAO;
import com.tea.dao.PaymentDAO;
import com.tea.dao.SupplierDAO;
import com.tea.dao.WeatherLogDAO;
import com.tea.model.CollectionRecord;
import com.tea.model.Payment;
import com.tea.model.Supplier;
import com.tea.model.WeatherLog;
import com.tea.util.Codes;
import com.tea.util.TeaCalc;
import javax.swing.*;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

public class CollectionRecordFrame extends FormFrame {
    /** Drop-down entry, shown as "S001 - Kamal". */
    private static class SupplierItem {
        final Supplier s;
        SupplierItem(Supplier s) { this.s = s; }
        @Override public String toString() { return Codes.supplier(s.getId()) + " - " + s.getName(); }
    }

    private static final Payment AUTO_PAYMENT = new Payment(0, "AUTO", 0, 0, null, "Due") {
        @Override public String toString() { return "<Auto-create new Due payment>"; }
    };

    private List<Payment> allPayments = new java.util.ArrayList<>();
    private static final String NO_WEATHER = "";
    private static final double MAX_GROSS = 10000, MAX_PRICE = 100000;
    private boolean loadingChoices = false;

    private final CollectionRecordDAO dao = new CollectionRecordDAO();
    private final String role;
    private final int userId;

    private final JTextField txtCode = new JTextField();
    private final JTextField txtDate = new JTextField();
    private final JComboBox<SupplierItem> cmbSupplier = new JComboBox<>();
    private final JTextField txtGross = new JTextField();
    private final JTextField txtBag = new JTextField();
    private final JTextField txtPrice = new JTextField();
    private final JComboBox<Payment> cmbPayment = new JComboBox<>();
    private final JComboBox<Object> cmbWeather = new JComboBox<>();
    private final JTextField txtLeaf = readOnlyField();
    private final JTextField txtMoist = readOnlyField();
    private final JTextField txtDeduction = readOnlyField();
    private final JTextField txtNet = readOnlyField();
    private final JTextField txtAmount = readOnlyField();

    public CollectionRecordFrame(String role, int userId) {
        super("Collection Record Management", 940, 860);
        this.role = role;
        this.userId = userId;

        addRow("Record ID", txtCode);
        addRow("Collection date (yyyy-MM-dd)", txtDate);
        addRow("Supplier", cmbSupplier);
        addRow("Gross weight (kg)", txtGross);
        addRow("Bag weight (kg)", txtBag);
        addRow("Price per kg (Rs.)", txtPrice);
        addRow("Payment", cmbPayment);
        addRow("Weather log", cmbWeather);
        addRow("Leaf weight (gross - bag)", txtLeaf);
        addRow("Moist % (from weather log)", txtMoist);
        addRow("Deduction weight (kg)", txtDeduction);
        addRow("Net weight to pay (kg)", txtNet);
        addRow("Amount to pay (Rs.)", txtAmount);

        JButton btnCalc = new JButton("Calculate Deduction");
        JButton btnAdd = new JButton("Add Record");
        JButton btnUpdate = new JButton("Update Record");
        JButton btnDelete = new JButton("Delete Record");
        JButton btnView = new JButton("View All");
        JButton btnClear = new JButton("Clear");
        boolean canEdit = "Admin".equalsIgnoreCase(role) || "Collector".equalsIgnoreCase(role);
        if (canEdit) { buttons.add(btnCalc); buttons.add(btnAdd); buttons.add(btnUpdate); buttons.add(btnDelete); }
        buttons.add(btnView);
        if (canEdit) buttons.add(btnClear);

        loadChoices();

        cmbSupplier.addActionListener(e -> {
            if (!loadingChoices) reloadPayments();
        });
        cmbWeather.addActionListener(e -> {
            Object o = cmbWeather.getSelectedItem();
            txtMoist.setText(o instanceof WeatherLog ? fmt(((WeatherLog) o).getMoistPercent()) : "");
        });
        btnCalc.addActionListener(e -> { try { calculate(); say("Calculated. Check the figures, then press Add Record."); }
                                          catch (IllegalArgumentException ex) { error(ex.getMessage()); } });
        btnAdd.addActionListener(e -> save(true));
        btnUpdate.addActionListener(e -> save(false));
        btnDelete.addActionListener(e -> deleteRecord());
        btnView.addActionListener(e -> viewAll());
        btnClear.addActionListener(e -> clearForm());
        txtCode.addActionListener(e -> loadByCode());   // Enter loads an existing record

        if (!canEdit) {
            txtCode.setEditable(false); txtDate.setEditable(false); txtGross.setEditable(false); txtBag.setEditable(false); txtPrice.setEditable(false);
            cmbSupplier.setEnabled(false); cmbPayment.setEnabled(false); cmbWeather.setEnabled(false);
        }
        clearForm();
        viewAll();
    }

    /** Re-reads the drop-downs when the window is brought to the front, keeping the current selections. */
    @Override
    protected void onActivated() {
        loadChoices();
    }

    /** Fills the three drop-downs. A supplier only ever sees themselves. Selections are kept when it is called again. */
    private void loadChoices() {
        loadingChoices = true;
        try {
            SupplierItem selSup = (SupplierItem) cmbSupplier.getSelectedItem();
            Payment selPay = (Payment) cmbPayment.getSelectedItem();
            Object selW = cmbWeather.getSelectedItem();

            allPayments = new PaymentDAO().getAll();
            cmbSupplier.removeAllItems();
            for (Supplier s : new SupplierDAO().getAll()) {
                if ("Supplier".equalsIgnoreCase(role) && s.getId() != userId) continue;
                cmbSupplier.addItem(new SupplierItem(s));
            }
            if (selSup != null)
                for (int i = 0; i < cmbSupplier.getItemCount(); i++)
                    if (cmbSupplier.getItemAt(i).s.getId() == selSup.s.getId()) cmbSupplier.setSelectedIndex(i);
            reloadPayments();
            if (selPay != null && selPay.getId() > 0) {
                boolean matched = false;
                for (int i = 0; i < cmbPayment.getItemCount(); i++) {
                    if (cmbPayment.getItemAt(i).getId() == selPay.getId()) {
                        cmbPayment.setSelectedIndex(i);
                        matched = true;
                        break;
                    }
                }
                if (!matched) {
                    Payment refreshed = paymentById(selPay.getId());
                    if (refreshed != null) {
                        cmbPayment.addItem(refreshed);
                        cmbPayment.setSelectedItem(refreshed);
                    }
                }
            }

            cmbWeather.removeAllItems();
            cmbWeather.addItem(NO_WEATHER);
            for (WeatherLog w : new WeatherLogDAO().getAll()) cmbWeather.addItem(w);
            if (selW instanceof WeatherLog)
                for (int i = 1; i < cmbWeather.getItemCount(); i++)
                    if (((WeatherLog) cmbWeather.getItemAt(i)).getId() == ((WeatherLog) selW).getId()) cmbWeather.setSelectedIndex(i);
        } finally {
            loadingChoices = false;
        }
    }

    private Payment paymentById(int id) {
        for (Payment p : allPayments) if (p.getId() == id) return p;
        return null;
    }

    /** Lists auto-create option first, followed by Due payments for the selected supplier. */
    private void reloadPayments() {
        SupplierItem sup = (SupplierItem) cmbSupplier.getSelectedItem();
        cmbPayment.removeAllItems();
        cmbPayment.addItem(AUTO_PAYMENT);
        for (Payment p : allPayments) {
            if (sup != null && p.getSupplierId() == sup.s.getId() && "Due".equalsIgnoreCase(p.getStatus())) {
                cmbPayment.addItem(p);
            }
        }
        cmbPayment.setSelectedIndex(0);
    }

    private void clearForm() {
        txtCode.setText(dao.nextCode());
        txtDate.setText(LocalDate.now().toString());
        txtGross.setText("");
        txtBag.setText(String.valueOf(TeaCalc.BAG_WEIGHT));
        txtPrice.setText("");
        if (cmbSupplier.getItemCount() > 0) cmbSupplier.setSelectedIndex(0);
        reloadPayments();
        cmbWeather.setSelectedIndex(0);
        txtLeaf.setText(""); txtMoist.setText(""); txtDeduction.setText(""); txtNet.setText(""); txtAmount.setText("");
    }

    /** Validates the inputs and fills leaf / moist / deduction / net / amount. */
    private CollectionRecord calculate() {
        SupplierItem sup = (SupplierItem) cmbSupplier.getSelectedItem();
        if (sup == null) throw new IllegalArgumentException("Please select a supplier.");
        Payment pay = (Payment) cmbPayment.getSelectedItem();
        if (pay != null && pay.getId() > 0 && "Received".equalsIgnoreCase(pay.getStatus())) {
            throw new IllegalArgumentException("Payment " + pay.getCode() + " is already Received (paid out). Choose a Due payment or Auto-create.");
        }

        Date colDate = date(txtDate.getText(), "Collection date");
        double gross = number(txtGross.getText(), "Gross weight");
        double bag = number(txtBag.getText(), "Bag weight");
        double price = number(txtPrice.getText(), "Price per kg");
        if (bag < 0) throw new IllegalArgumentException("Bag weight cannot be negative.");
        if (bag > MAX_GROSS) throw new IllegalArgumentException("Bag weight looks too large.");
        if (gross <= bag) throw new IllegalArgumentException("Gross weight must be more than the bag weight (" + fmt(bag) + " kg), otherwise there is no leaf to pay for.");
        if (gross > MAX_GROSS) throw new IllegalArgumentException("Gross weight looks too large (max " + (int) MAX_GROSS + " kg per record).");
        if (price <= 0) throw new IllegalArgumentException("Price per kg must be greater than 0.");
        if (price > MAX_PRICE) throw new IllegalArgumentException("Price per kg looks too large (max Rs. " + (int) MAX_PRICE + ").");
        Object w = cmbWeather.getSelectedItem();
        if (!(w instanceof WeatherLog)) throw new IllegalArgumentException("Please select a weather log (its Moist % is used for the deduction).");
        WeatherLog weather = (WeatherLog) w;

        double leaf = TeaCalc.leafWeight(gross, bag);
        double moist = weather.getMoistPercent();
        double ded = TeaCalc.deductionWeight(leaf, moist);
        double net = TeaCalc.netWeight(leaf, ded);
        double amount = TeaCalc.amount(net, price);

        txtLeaf.setText(fmt(leaf));
        txtMoist.setText(fmt(moist));
        txtDeduction.setText(fmt(ded));
        txtNet.setText(fmt(net));
        txtAmount.setText(fmt(amount));

        CollectionRecord r = new CollectionRecord();
        r.setCollectionDate(colDate);
        r.setSupplierId(sup.s.getId());
        r.setPaymentId(pay != null ? pay.getId() : 0);
        r.setWeatherId(weather.getId());
        r.setGrossWeight(gross);
        r.setBagWeight(bag);
        r.setPricePerKg(price);
        r.setLeafWeight(leaf);
        r.setMoistPercent(moist);
        r.setDeductionWeight(ded);
        r.setNetWeight(net);
        r.setAmountToPay(amount);
        return r;
    }

    private int resolveCollectorId(CollectionRecord existing, SupplierItem sup) {
        if ("Collector".equalsIgnoreCase(role)) return userId;
        if (existing != null && existing.getCollectorId() > 0) return existing.getCollectorId();
        int colId = sup.s.getCollectorId();
        if (colId <= 0)
            throw new IllegalArgumentException("This supplier has no collector assigned. Assign one in Manage Suppliers first, so the record can join a tea batch.");
        return colId;
    }

    private void save(boolean add) {
        try {
            String code = code(txtCode.getText(), "Record ID", "CR");
            CollectionRecord existing = dao.getByCode(code);
            if (existing == null && dbDown()) return;
            if (add && existing != null) { error("Record " + code + " already exists. Use Update Record, or Clear for a new ID."); return; }
            if (!add && (existing == null || !allowed(existing))) { error("Record " + code + " was not found. Use Add Record for a new entry."); return; }

            if (!add) {
                SupplierItem selectedSup = (SupplierItem) cmbSupplier.getSelectedItem();
                if (selectedSup != null && selectedSup.s.getId() != existing.getSupplierId()) {
                    error("The supplier of an existing record cannot be changed (it would move the record to another collector's batch). Delete and re-add the record instead.");
                    return;
                }
                Payment oldPay = paymentById(existing.getPaymentId());
                if (oldPay != null && "Received".equalsIgnoreCase(oldPay.getStatus())) {
                    error("Record " + code + " belongs to payment " + oldPay.getCode() + ", which is already Received, so it can no longer be changed.");
                    return;
                }
            }

            CollectionRecord r = calculate();
            SupplierItem sup = (SupplierItem) cmbSupplier.getSelectedItem();
            WeatherLog weather = (WeatherLog) cmbWeather.getSelectedItem();
            if (weather.getLogDate() != null && !r.getCollectionDate().equals(weather.getLogDate())
                    && JOptionPane.showConfirmDialog(this,
                        "Weather log " + weather.getCode() + " is for " + weather.getLogDate() + ", which differs from collection date " + r.getCollectionDate() + ".\nContinue anyway?",
                        "Date mismatch", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
                return;
            }
            r.setCode(code);
            r.setCollectorId(resolveCollectorId(existing, sup));

            if (!(add ? dao.add(r) : dao.update(r))) {
                if (add && com.tea.db.DBConnection.hasDuplicateError()) {   // another user took this ID meanwhile
                    txtCode.setText(dao.nextCode());
                    error("That Record ID was just used by someone else. A new ID (" + txtCode.getText() + ") has been filled in; press Add Record again.");
                } else error(dao.getLastError());
                return;
            }
            String payNote = r.getPaymentCode() != null && !"-".equals(r.getPaymentCode())
                ? "  Payment: " + r.getPaymentCode() + " (" + r.getPaymentStatus() + ")"
                : "";
            String msg = "Record " + code + (add ? " added." : " updated.") + payNote
                       + "  Amount to pay: Rs. " + fmt(r.getAmountToPay())
                       + (r.getBatchId() > 0 ? "  Tea batch: " + String.format("B%03d", r.getBatchId()) + " (total updated)" : "");
            loadChoices();
            clearForm();
            viewAll();
            output.setText(msg + "\n\n" + output.getText());
            output.setCaretPosition(0);
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        }
    }

    private void deleteRecord() {
        try {
            String code = code(txtCode.getText(), "Record ID", "CR");
            CollectionRecord existing = dao.getByCode(code);
            if (existing == null && dbDown()) return;
            if (existing == null || !allowed(existing)) { error("Record " + code + " was not found."); return; }
            Payment oldPay = paymentById(existing.getPaymentId());
            if (oldPay != null && "Received".equalsIgnoreCase(oldPay.getStatus())) {
                error("Record " + code + " belongs to payment " + oldPay.getCode() + ", which is already Received, so it cannot be deleted.");
                return;
            }
            if (JOptionPane.showConfirmDialog(this, "Delete collection record " + code + "?\nIts tea and factory batch totals will be recalculated.",
                    "Confirm delete", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) return;
            if (!dao.delete(code)) { error(dao.getLastError()); return; }
            loadChoices();
            clearForm();
            viewAll();
            output.setText("Record " + code + " deleted.\n\n" + output.getText());
            output.setCaretPosition(0);
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        }
    }

    /** A collector may only touch their own records. */
    private boolean allowed(CollectionRecord r) {
        return !"Collector".equalsIgnoreCase(role) || r.getCollectorId() == userId;
    }

    private void loadByCode() {
        try {
            String c = code(txtCode.getText(), "Record ID", "CR");
            CollectionRecord r = dao.getByCode(c);
            if (r == null && dbDown()) return;
            if (r == null || !allowed(r)) { say("No record with ID " + c + "."); return; }
            loadingChoices = true;
            try {
                for (int i = 0; i < cmbSupplier.getItemCount(); i++)
                    if (cmbSupplier.getItemAt(i).s.getId() == r.getSupplierId()) cmbSupplier.setSelectedIndex(i);
                reloadPayments();
                if (r.getPaymentId() > 0) {
                    boolean found = false;
                    for (int i = 0; i < cmbPayment.getItemCount(); i++) {
                        if (cmbPayment.getItemAt(i).getId() == r.getPaymentId()) {
                            cmbPayment.setSelectedIndex(i);
                            found = true;
                            break;
                        }
                    }
                    if (!found) {
                        Payment p = paymentById(r.getPaymentId());
                        if (p != null) {
                            cmbPayment.addItem(p);
                            cmbPayment.setSelectedItem(p);
                        }
                    }
                } else {
                    cmbPayment.setSelectedIndex(0);
                }
                cmbWeather.setSelectedIndex(0);
                for (int i = 1; i < cmbWeather.getItemCount(); i++) {
                    Object item = cmbWeather.getItemAt(i);
                    if (item instanceof WeatherLog && ((WeatherLog) item).getId() == r.getWeatherId()) cmbWeather.setSelectedIndex(i);
                }
            } finally {
                loadingChoices = false;
            }
            txtDate.setText(r.getCollectionDate() != null ? r.getCollectionDate().toString() : "");
            txtGross.setText(String.valueOf(r.getGrossWeight()));
            txtBag.setText(String.valueOf(r.getBagWeight()));
            txtPrice.setText(String.valueOf(r.getPricePerKg()));
            txtLeaf.setText(fmt(r.getLeafWeight()));
            txtMoist.setText(fmt(r.getMoistPercent()));
            txtDeduction.setText(fmt(r.getDeductionWeight()));
            txtNet.setText(fmt(r.getNetWeight()));
            txtAmount.setText(fmt(r.getAmountToPay()));
            say("Loaded " + c + ". Change the values and press Update Record (or Delete Record).");
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        }
    }

    private void viewAll() {
        List<CollectionRecord> list = dao.getByRole(role, userId);
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("%-7s %-11s %-6s %8s %6s %8s %7s %8s %8s %11s %-6s %-9s %-6s %-6s%n",
            "Record", "Date", "Suppl.", "Gross", "Bag", "Leaf", "Moist%", "Deduct", "Net", "Amount Rs.", "Pay", "PayStat", "Wthr", "Batch"));
        for (CollectionRecord r : list) {
            sb.append(String.format("%-7s %-11s %-6s %8s %6s %8s %7s %8s %8s %11s %-6s %-9s %-6s %-6s%n",
                r.getCode(), r.getCollectionDate(), Codes.supplier(r.getSupplierId()),
                fmt(r.getGrossWeight()), fmt(r.getBagWeight()), fmt(r.getLeafWeight()), fmt(r.getMoistPercent()),
                fmt(r.getDeductionWeight()), fmt(r.getNetWeight()), fmt(r.getAmountToPay()),
                r.getPaymentCode(), r.getPaymentStatus(), r.getWeatherCode(),
                r.getBatchId() > 0 ? String.format("B%03d", r.getBatchId()) : "-"));
        }
        if (list.isEmpty() && dbDown()) return;
        if (list.isEmpty()) sb.append("(no collection records)\n");
        say(sb.toString());
    }
}
