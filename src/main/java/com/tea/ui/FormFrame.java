package com.tea.ui;

import javax.swing.*;
import java.awt.*;
import java.sql.Date;

/** Common look for the four management windows: title, label/field rows, a button row and an output box. */
public abstract class FormFrame extends JFrame {
    protected final JPanel form = new JPanel(new GridBagLayout());
    protected final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
    protected final JTextArea output = new JTextArea();
    private int row = 0;

    protected FormFrame(String title, int width, int height) {
        super(title);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(width, height);
        setLocationRelativeTo(null);

        JLabel heading = new JLabel(title);
        heading.setFont(heading.getFont().deriveFont(Font.PLAIN, 20f));

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.setBorder(BorderFactory.createEmptyBorder(8, 12, 4, 12));
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.setAlignmentX(Component.LEFT_ALIGNMENT);
        buttons.setAlignmentX(Component.LEFT_ALIGNMENT);
        top.add(heading);
        top.add(Box.createVerticalStrut(8));
        top.add(form);
        top.add(Box.createVerticalStrut(8));
        top.add(buttons);

        output.setEditable(false);
        output.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane scroll = new JScrollPane(output);
        scroll.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createEmptyBorder(8, 12, 12, 12), scroll.getBorder()));

        // drop-downs are filled once; re-read them whenever the window is brought to the front so records
        // added in another window show up without closing and reopening this one (ignore JDialog closures)
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowActivated(java.awt.event.WindowEvent e) {
                if (!(e.getOppositeWindow() instanceof JDialog)) onActivated();
            }
        });

        setLayout(new BorderLayout());
        add(top, BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);
    }

    /** Override to refresh drop-down lists; called each time the window becomes active. */
    protected void onActivated() {}

    protected void addRow(String label, Component field) {
        GridBagConstraints l = new GridBagConstraints();
        l.gridx = 0; l.gridy = row; l.anchor = GridBagConstraints.WEST;
        l.insets = new Insets(4, 0, 4, 12);
        form.add(new JLabel(label), l);

        GridBagConstraints f = new GridBagConstraints();
        f.gridx = 1; f.gridy = row; f.weightx = 1; f.fill = GridBagConstraints.HORIZONTAL;
        f.insets = new Insets(4, 0, 4, 0);
        form.add(field, f);
        row++;
    }

    protected static JTextField readOnlyField() {
        JTextField t = new JTextField();
        t.setEditable(false);
        return t;
    }

    protected void say(String text)   { output.setText(text); output.setCaretPosition(0); }
    protected void error(String text) { say("Error: " + text); }
    protected void dbError()          { say("Database error: " + com.tea.db.DBConnection.lastError); }

    /** True (and shows the DB error) when a lookup returned nothing because the database itself failed. */
    protected boolean dbDown() {
        if (!com.tea.db.DBConnection.hasError()) return false;
        dbError();
        return true;
    }

    private static final java.util.regex.Pattern PLAIN_NUMBER = java.util.regex.Pattern.compile("^[+-]?(\\d+(\\.\\d*)?|\\.\\d+)$");

    // ---- input parsing with readable messages ----
    protected static double number(String text, String name) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) throw new IllegalArgumentException(name + " is required.");
        try {
            if (!PLAIN_NUMBER.matcher(t).matches()) throw new NumberFormatException();   // rejects 10d, 10f, 1e3, hex ...
            double v = Double.parseDouble(t);
            if (Double.isNaN(v) || Double.isInfinite(v)) throw new NumberFormatException();
            return v;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + " must be a number.");
        }
    }

    protected static Date date(String text, String name) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) throw new IllegalArgumentException(name + " is required (yyyy-MM-dd).");
        try {
            java.time.LocalDate parsed = java.time.LocalDate.parse(t);
            if (parsed.getYear() < 1000 || parsed.getYear() > 9999) {
                throw new IllegalArgumentException(name + " year must be between 1000 and 9999.");
            }
            return Date.valueOf(parsed);
        } catch (java.time.format.DateTimeParseException e) {
            throw new IllegalArgumentException(name + " must be a valid date in yyyy-MM-dd format.");
        }
    }

    /** Same as date(), but also rejects future dates (after today). */
    protected static Date pastOrTodayDate(String text, String name) {
        Date d = date(text, name);
        if (d.toLocalDate().isAfter(java.time.LocalDate.now())) {
            throw new IllegalArgumentException(name + " cannot be in the future (after " + java.time.LocalDate.now() + ").");
        }
        return d;
    }

    protected static String code(String text, String name) {
        String t = text == null ? "" : text.trim().toUpperCase();
        if (t.isEmpty()) throw new IllegalArgumentException(name + " is required.");
        if (t.length() > 10) throw new IllegalArgumentException(name + " is too long (max 10 characters).");
        return t;
    }

    /** Like code(), but the code must be the prefix followed by digits (e.g. CR012), which CodeGenerator relies on. */
    protected static String code(String text, String name, String prefix) {
        String c = code(text, name);
        if (!c.matches(prefix + "[0-9]{1," + (10 - prefix.length()) + "}"))
            throw new IllegalArgumentException(name + " must look like " + prefix + "001 (" + prefix + " followed by digits).");
        return c;
    }

    protected static String fmt(double v) { return String.format("%.2f", v); }
}
