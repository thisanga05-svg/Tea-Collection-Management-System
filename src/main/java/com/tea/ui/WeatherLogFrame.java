package com.tea.ui;

import com.tea.dao.WeatherLogDAO;
import com.tea.model.WeatherLog;
import com.tea.util.TeaCalc;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

public class WeatherLogFrame extends FormFrame {
    private final WeatherLogDAO dao = new WeatherLogDAO();
    private final JTextField txtCode = new JTextField();
    private final JTextField txtDate = new JTextField();
    private final JTextField txtTemp = new JTextField();
    private final JTextField txtHumidity = new JTextField();
    private final JTextField txtMoist = readOnlyField();
    private final JLabel lblCondition = new JLabel("-");

    public WeatherLogFrame(String role, int userId) {
        super("Weather Log Management", 600, 640);

        addRow("Weather code", txtCode);
        addRow("Date (yyyy-mm-dd)", txtDate);
        addRow("Temperature (C)", txtTemp);
        addRow("Humidity (%)", txtHumidity);
        addRow("Moist % (automatic from humidity)", txtMoist);
        addRow("Weather condition", lblCondition);

        JButton btnAdd = new JButton("Add Log");
        JButton btnView = new JButton("View All");
        JButton btnUpdate = new JButton("Update Log");
        JButton btnDelete = new JButton("Delete Log");
        JButton btnClear = new JButton("Clear");
        boolean canEdit = "Admin".equalsIgnoreCase(role);
        if (canEdit) { buttons.add(btnAdd); }
        buttons.add(btnView);
        if (canEdit) { buttons.add(btnUpdate); buttons.add(btnDelete); buttons.add(btnClear); }

        txtHumidity.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { refreshAuto(); }
            public void removeUpdate(DocumentEvent e) { refreshAuto(); }
            public void changedUpdate(DocumentEvent e) { refreshAuto(); }
        });

        btnAdd.addActionListener(e -> save(true));
        btnUpdate.addActionListener(e -> save(false));
        btnDelete.addActionListener(e -> deleteLog());
        btnView.addActionListener(e -> viewAll());
        btnClear.addActionListener(e -> clearForm());
        txtCode.addActionListener(e -> loadByCode());   // press Enter in the code box to load a log

        if (!canEdit) {
            for (JTextField t : new JTextField[]{txtCode, txtDate, txtTemp, txtHumidity}) t.setEditable(false);
        }
        clearForm();
        viewAll();
    }

    private void refreshAuto() {
        try {
            double h = number(txtHumidity.getText(), "Humidity");
            if (h < 0 || h > 100) throw new IllegalArgumentException();
            txtMoist.setText(fmt(TeaCalc.moistFromHumidity(h)));
            lblCondition.setText(TeaCalc.conditionFromHumidity(h));
        } catch (IllegalArgumentException ex) {
            txtMoist.setText("");
            lblCondition.setText("-");
        }
    }

    private void clearForm() {
        txtCode.setText(dao.nextCode());
        txtDate.setText(LocalDate.now().toString());
        txtTemp.setText("");
        txtHumidity.setText("");
        txtMoist.setText("");
        lblCondition.setText("-");
    }

    private WeatherLog readForm() {
        String code = code(txtCode.getText(), "Weather code", "W");
        Date d = pastOrTodayDate(txtDate.getText(), "Weather date");
        double temp = number(txtTemp.getText(), "Temperature");
        double hum = number(txtHumidity.getText(), "Humidity");
        if (temp < -20 || temp > 60) throw new IllegalArgumentException("Temperature must be between -20 and 60 C.");
        if (hum < 0 || hum > 100) throw new IllegalArgumentException("Humidity must be between 0 and 100 %.");
        return new WeatherLog(0, code, d, temp, hum, TeaCalc.moistFromHumidity(hum), TeaCalc.conditionFromHumidity(hum));
    }

    private void save(boolean add) {
        try {
            WeatherLog w = readForm();
            boolean exists = dao.getByCode(w.getCode()) != null;
            if (!exists && dbDown()) return;
            if (add && exists) { error("Weather code " + w.getCode() + " already exists. Use Update Log, or Clear for a new code."); return; }
            if (!add && !exists) { error("Weather code " + w.getCode() + " was not found. Use Add Log for a new entry."); return; }
            boolean ok = add ? dao.add(w) : dao.update(w);
            if (!ok) {
                if (add && com.tea.db.DBConnection.hasDuplicateError()) {
                    txtCode.setText(dao.nextCode());
                    error("That Weather code was just used by someone else. A new code (" + txtCode.getText() + ") has been filled in; press Add Log again.");
                } else error(dao.getLastError());
                return;
            }
            String msg = "Weather log " + w.getCode() + (add ? " added." : " updated (any linked Due records and batch totals were recalculated).");
            clearForm();
            viewAll();
            output.setText(msg + "\n\n" + output.getText());
            output.setCaretPosition(0);
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        }
    }

    private void deleteLog() {
        try {
            String c = code(txtCode.getText(), "Weather code", "W");
            WeatherLog w = dao.getByCode(c);
            if (w == null && dbDown()) return;
            if (w == null) { error("Weather code " + c + " was not found."); return; }
            if (JOptionPane.showConfirmDialog(this, "Delete weather log " + c + "?", "Confirm delete",
                    JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) return;
            if (!dao.delete(c)) { error(dao.getLastError()); return; }
            clearForm();
            viewAll();
            output.setText("Weather log " + c + " deleted.\n\n" + output.getText());
            output.setCaretPosition(0);
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        }
    }

    private void loadByCode() {
        try {
            String c = code(txtCode.getText(), "Weather code", "W");
            WeatherLog w = dao.getByCode(c);
            if (w == null && dbDown()) return;
            if (w == null) { say("No weather log with code " + c + "."); return; }
            txtDate.setText(w.getLogDate() != null ? w.getLogDate().toString() : "");
            txtTemp.setText(String.valueOf(w.getTemperature()));
            txtHumidity.setText(String.valueOf(w.getHumidity()));
            say("Loaded " + c + ". Change the values and press Update Log.");
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        }
    }

    private void viewAll() {
        List<WeatherLog> list = dao.getAll();
        if (list.isEmpty() && dbDown()) return;
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("%-7s %-11s %8s %9s %8s  %s%n", "Code", "Date", "Temp C", "Humidity", "Moist %", "Condition"));
        for (WeatherLog w : list) {
            sb.append(String.format("%-7s %-11s %8s %8s%% %7s%%  %s%n", w.getCode(), w.getLogDate(),
                fmt(w.getTemperature()), fmt(w.getHumidity()), fmt(w.getMoistPercent()), w.getCondition()));
        }
        if (list.isEmpty()) sb.append("(no weather logs yet)\n");
        say(sb.toString());
    }
}
