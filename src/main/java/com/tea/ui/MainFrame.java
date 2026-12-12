package com.tea.ui;

import com.tea.dao.AdminDAO;
import com.tea.dao.CollectorDAO;
import com.tea.dao.SupplierDAO;
import com.tea.model.Admin;
import com.tea.model.Collector;
import com.tea.model.Supplier;

import com.tea.db.DBConnection;
import com.tea.util.Validator;
import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainFrame extends JFrame {
    private static final Color DUOTONE_DARK = new Color(27, 67, 50);       // Deep Tea Forest Green
    private static final Color DUOTONE_ACCENT = new Color(45, 106, 79);    // Fresh Tea Leaf Green
    private static final Color DUOTONE_SECONDARY = new Color(64, 145, 108); // Soft Emerald
    private static final Color DUOTONE_LIGHT_BG = new Color(240, 247, 244); // Soft Mint Cream
    private static final Color DUOTONE_CARD_BORDER = new Color(196, 219, 208);
    private static final Color DUOTONE_MUTED_BTN = new Color(224, 236, 230);
    private static final Color DUOTONE_TEXT = new Color(24, 42, 34);
    private static final Color DUOTONE_SUBTEXT = new Color(205, 230, 217);

    private static final Font FONT_TITLE = new Font("Segoe UI", Font.BOLD, 22);
    private static final Font FONT_CARD_HEADING = new Font("Segoe UI", Font.BOLD, 18);
    private static final Font FONT_SUBTITLE = new Font("Segoe UI", Font.PLAIN, 13);
    private static final Font FONT_LABEL = new Font("Segoe UI", Font.BOLD, 13);
    private static final Font FONT_INPUT = new Font("Segoe UI", Font.PLAIN, 14);
    private static final Font FONT_BUTTON = new Font("Segoe UI", Font.BOLD, 13);

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel container = new JPanel(cardLayout);

    private String selectedRole = "collector";
    /** Management windows opened from the dashboard; closed on logout so they cannot outlive the session. */
    private final List<JFrame> openWindows = new ArrayList<>();
    /** One panel per card name, so re-opening a screen replaces the old panel instead of piling up. */
    private final Map<String, Component> cards = new HashMap<>();
    private JTabbedPane activeTabs;
    private final CollectorDAO collectorDAO = new CollectorDAO();
    private final SupplierDAO supplierDAO = new SupplierDAO();
    private final AdminDAO adminDAO = new AdminDAO();

    public MainFrame() {
        setTitle("Tea Collection Management System");
        setSize(850, 550);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowActivated(java.awt.event.WindowEvent e) {
                if (activeTabs != null && !(e.getOppositeWindow() instanceof JDialog)) {
                    Component c = activeTabs.getSelectedComponent();
                    if (c instanceof Refreshable) ((Refreshable) c).refreshData();
                }
            }
        });

        container.add(createWelcomePanel(), "WELCOME");
        add(container);
        cardLayout.show(container, "WELCOME");
    }

    /** Adds (or replaces) the card called name and shows it. */
    private void showCard(String name, JPanel panel) {
        Component old = cards.put(name, panel);
        if (old != null) container.remove(old);
        container.add(panel, name);
        cardLayout.show(container, name);
        container.revalidate();
    }

    private void dropCard(String name) {
        Component old = cards.remove(name);
        if (old != null) container.remove(old);
    }

    private void closeOpenWindows() {
        for (JFrame f : openWindows) f.dispose();
        openWindows.clear();
    }

    private void open(java.util.function.Supplier<JFrame> factory) {
        try {
            openWindows.removeIf(w -> !w.isDisplayable());
            JFrame f = factory.get();
            openWindows.add(f);
            f.setVisible(true);
        } catch (RuntimeException ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(this,
                "Could not open window: " + DBConnection.safeMessage(ex, ex.getClass().getSimpleName()),
                "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    /**
     * Wraps a form card inside a duotone layout: deep tea-green header banner at the top
     * and a centered white card on a soft mint background.
     */
    private JPanel createDuotoneScreen(String subtitle, JPanel cardContent) {
        JPanel outer = new JPanel(new BorderLayout());
        outer.setBackground(DUOTONE_LIGHT_BG);

        JPanel banner = new JPanel(new GridBagLayout());
        banner.setBackground(DUOTONE_DARK);
        banner.setBorder(BorderFactory.createEmptyBorder(22, 24, 22, 24));
        GridBagConstraints bg = new GridBagConstraints();
        bg.gridx = 0; bg.gridy = 0; bg.anchor = GridBagConstraints.CENTER;
        JLabel lblApp = new JLabel("Tea Collection Management System");
        lblApp.setFont(FONT_TITLE);
        lblApp.setForeground(Color.WHITE);
        banner.add(lblApp, bg);

        bg.gridy = 1;
        bg.insets = new Insets(4, 0, 0, 0);
        JLabel lblSub = new JLabel(subtitle);
        lblSub.setFont(FONT_SUBTITLE);
        lblSub.setForeground(DUOTONE_SUBTEXT);
        banner.add(lblSub, bg);

        JPanel centerWrap = new JPanel(new GridBagLayout());
        centerWrap.setBackground(DUOTONE_LIGHT_BG);

        cardContent.setBackground(Color.WHITE);
        cardContent.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(DUOTONE_CARD_BORDER, 1, true),
            BorderFactory.createEmptyBorder(26, 34, 26, 34)
        ));
        centerWrap.add(cardContent);

        outer.add(banner, BorderLayout.NORTH);
        outer.add(centerWrap, BorderLayout.CENTER);
        return outer;
    }

    /** Styles a button with a solid duotone fill that renders reliably under the Windows Look & Feel. */
    private JButton createColoredButton(String text, Color bg, Color fg) {
        JButton btn = new JButton(text);
        btn.setUI(new javax.swing.plaf.basic.BasicButtonUI());
        btn.setFont(FONT_BUTTON);
        btn.setBackground(bg);
        btn.setForeground(fg);
        btn.setOpaque(true);
        btn.setFocusPainted(false);
        btn.setBorderPainted(true);
        btn.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(bg.darker(), 1),
            BorderFactory.createEmptyBorder(8, 22, 8, 22)
        ));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    private void styleField(JComponent comp) {
        comp.setFont(FONT_INPUT);
        comp.setPreferredSize(new Dimension(210, 32));
    }

    private JPanel createWelcomePanel() {
        JPanel card = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 8, 8, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JLabel lblWelcome = new JLabel("Welcome", SwingConstants.CENTER);
        lblWelcome.setFont(FONT_CARD_HEADING);
        lblWelcome.setForeground(DUOTONE_DARK);

        JLabel lblPrompt = new JLabel("Select your role to continue", SwingConstants.CENTER);
        lblPrompt.setFont(FONT_SUBTITLE);
        lblPrompt.setForeground(DUOTONE_TEXT);

        JLabel lblRole = new JLabel("Role:");
        lblRole.setFont(FONT_LABEL);
        lblRole.setForeground(DUOTONE_TEXT);

        JComboBox<String> cmbRole = new JComboBox<>(new String[]{"collector", "supplier", "admin"});
        styleField(cmbRole);
        cmbRole.setBackground(Color.WHITE);

        JButton btnOk = createColoredButton("Continue", DUOTONE_ACCENT, Color.WHITE);

        btnOk.addActionListener(e -> {
            selectedRole = (String) cmbRole.getSelectedItem();
            showCard("CHOICE", createRoleChoicePanel(selectedRole));
        });

        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 2;
        card.add(lblWelcome, gbc);

        gbc.gridy = 1; gbc.insets = new Insets(0, 8, 14, 8);
        card.add(lblPrompt, gbc);

        gbc.gridy = 2; gbc.gridwidth = 1; gbc.insets = new Insets(6, 8, 6, 8);
        card.add(lblRole, gbc);
        gbc.gridx = 1;
        card.add(cmbRole, gbc);

        gbc.gridx = 0; gbc.gridy = 3; gbc.gridwidth = 2; gbc.insets = new Insets(16, 8, 4, 8);
        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        btnRow.setOpaque(false);
        btnRow.add(btnOk);
        card.add(btnRow, gbc);

        return createDuotoneScreen("Leaf Collection, Batching & Factory Dispatch", card);
    }

    private JPanel createRoleChoicePanel(String role) {
        JPanel card = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(10, 10, 10, 10);

        String capRole = role.substring(0, 1).toUpperCase() + role.substring(1).toLowerCase();
        JLabel lblHi = new JLabel("Hello, " + capRole, SwingConstants.CENTER);
        lblHi.setFont(FONT_CARD_HEADING);
        lblHi.setForeground(DUOTONE_DARK);

        JLabel lblHint = new JLabel("Choose an option below", SwingConstants.CENTER);
        lblHint.setFont(FONT_SUBTITLE);
        lblHint.setForeground(DUOTONE_TEXT);

        JButton btnLogin = createColoredButton("Login", DUOTONE_ACCENT, Color.WHITE);
        JButton btnSignup = createColoredButton("Signup", DUOTONE_SECONDARY, Color.WHITE);
        JButton btnBack = createColoredButton("Back", DUOTONE_MUTED_BTN, DUOTONE_DARK);

        btnLogin.addActionListener(e -> {
            showCard("LOGIN", createLoginPanel(role));
        });

        btnSignup.addActionListener(e -> {
            if ("collector".equalsIgnoreCase(role)) {
                showCard("SIGNUP", createCollectorSignupPanel());
            } else if ("supplier".equalsIgnoreCase(role)) {
                showCard("SIGNUP", createSupplierSignupPanel());
            } else {
                // Open admin sign-up would let anyone make themselves an admin. It is only allowed to create the
                // very first admin; after that, admins are added by an existing admin (Manage Admins tab).
                int admins = adminDAO.count();
                if (admins < 0) {
                    JOptionPane.showMessageDialog(this, "Database error: " + DBConnection.lastError, "Signup", JOptionPane.ERROR_MESSAGE);
                } else if (admins > 0) {
                    JOptionPane.showMessageDialog(this,
                        "Admin accounts can only be created by an existing admin (Manage Admins tab after login).",
                        "Signup not available", JOptionPane.INFORMATION_MESSAGE);
                } else {
                    showCard("SIGNUP", createAdminSignupPanel());
                }
            }
        });

        btnBack.addActionListener(e -> cardLayout.show(container, "WELCOME"));

        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 2; gbc.fill = GridBagConstraints.HORIZONTAL;
        card.add(lblHi, gbc);

        gbc.gridy = 1; gbc.insets = new Insets(0, 10, 14, 10);
        card.add(lblHint, gbc);

        gbc.gridy = 2; gbc.gridwidth = 1; gbc.insets = new Insets(8, 8, 8, 8);
        card.add(btnLogin, gbc);
        gbc.gridx = 1;
        card.add(btnSignup, gbc);

        gbc.gridx = 0; gbc.gridy = 3; gbc.gridwidth = 2; gbc.fill = GridBagConstraints.NONE;
        gbc.insets = new Insets(10, 8, 4, 8);
        card.add(btnBack, gbc);

        return createDuotoneScreen(capRole + " Portal", card);
    }

    private JPanel createLoginPanel(String role) {
        JPanel card = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 8, 8, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JLabel lblTitle = new JLabel(role.toUpperCase() + " LOGIN", SwingConstants.CENTER);
        lblTitle.setFont(FONT_CARD_HEADING);
        lblTitle.setForeground(DUOTONE_DARK);

        JLabel lblUser = new JLabel("Username:");
        lblUser.setFont(FONT_LABEL);
        lblUser.setForeground(DUOTONE_TEXT);

        JLabel lblPass = new JLabel("Password:");
        lblPass.setFont(FONT_LABEL);
        lblPass.setForeground(DUOTONE_TEXT);

        JTextField txtUsername = new JTextField(15);
        styleField(txtUsername);
        JPasswordField txtPassword = new JPasswordField(15);
        styleField(txtPassword);

        JButton btnOk = createColoredButton("Login", DUOTONE_ACCENT, Color.WHITE);
        JButton btnBack = createColoredButton("Back", DUOTONE_MUTED_BTN, DUOTONE_DARK);

        btnOk.addActionListener(e -> {
            String user = txtUsername.getText().trim();
            String pass = new String(txtPassword.getPassword());
            if (user.isEmpty() || pass.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Please enter both username and password.");
                return;
            }

            if ("collector".equalsIgnoreCase(role)) {
                Collector c = collectorDAO.login(user, pass);
                if (c != null) openDashboard("Collector", c.getId(), c.getName());
                else showLoginError();
            } else if ("supplier".equalsIgnoreCase(role)) {
                Supplier s = supplierDAO.login(user, pass);
                if (s != null) openDashboard("Supplier", s.getId(), s.getName());
                else showLoginError();
            } else {
                Admin a = adminDAO.login(user, pass);
                if (a != null) openDashboard("Admin", a.getId(), a.getName());
                else showLoginError();
            }
        });

        btnBack.addActionListener(e -> { dropCard("LOGIN"); cardLayout.show(container, "CHOICE"); });

        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 2; gbc.insets = new Insets(4, 8, 16, 8);
        card.add(lblTitle, gbc);

        gbc.gridy = 1; gbc.gridwidth = 1; gbc.insets = new Insets(6, 8, 6, 8);
        card.add(lblUser, gbc);
        gbc.gridx = 1;
        card.add(txtUsername, gbc);

        gbc.gridx = 0; gbc.gridy = 2;
        card.add(lblPass, gbc);
        gbc.gridx = 1;
        card.add(txtPassword, gbc);

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        btnRow.setOpaque(false);
        btnRow.add(btnBack);
        btnRow.add(btnOk);

        gbc.gridx = 0; gbc.gridy = 3; gbc.gridwidth = 2; gbc.insets = new Insets(16, 8, 4, 8);
        card.add(btnRow, gbc);

        return createDuotoneScreen("Sign in to your account", card);
    }

    private void showLoginError() {
        if (DBConnection.hasError()) {   // the lookup failed because of the database, not because the password was wrong
            JOptionPane.showMessageDialog(this, "Cannot reach the database: " + DBConnection.lastError,
                    "Login Failed", JOptionPane.ERROR_MESSAGE);
            return;
        }
        JOptionPane.showMessageDialog(this,
                "Your username or password is not correct. Please insert your correct username and password.",
                "Login Failed", JOptionPane.ERROR_MESSAGE);
    }

    private JPanel createCollectorSignupPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        int nextColId = collectorDAO.getNextId();
        JTextField txtId = new JTextField(DBConnection.hasError() ? "?" : String.valueOf(nextColId), 15);
        txtId.setEditable(false);
        JTextField txtName = new JTextField(15);
        JTextField txtContact = new JTextField(15);
        JTextField txtUser = new JTextField(15);
        JPasswordField txtPass = new JPasswordField(15);

        JButton btnBack = new JButton("Back");
        JButton btnClear = new JButton("Clear");
        JButton btnOk = new JButton("OK");

        btnBack.addActionListener(e -> { dropCard("SIGNUP"); cardLayout.show(container, "CHOICE"); });

        btnClear.addActionListener(e -> {
            txtName.setText("");
            txtContact.setText("");
            txtUser.setText("");
            txtPass.setText("");
        });

        btnOk.addActionListener(e -> {
            String name = txtName.getText().trim();
            String contact = txtContact.getText().trim();
            String user = txtUser.getText().trim();
            String pass = new String(txtPass.getPassword());

            String err = Validator.person(name, contact, user, pass);
            if (err != null) {
                JOptionPane.showMessageDialog(this, err, "Check your details", JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (collectorDAO.register(new Collector(0, name, contact, user, pass))) {
                JOptionPane.showMessageDialog(this, "Signup successful! Please log in.");
                showCard("LOGIN", createLoginPanel("collector"));
            } else {
                JOptionPane.showMessageDialog(this,
                        "Registration failed: " + collectorDAO.getLastError(),
                        "Signup Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        addFormRow(panel, gbc, 0, "Collector ID:", txtId);
        addFormRow(panel, gbc, 1, "Name:", txtName);
        addFormRow(panel, gbc, 2, "Contact Number:", txtContact);
        addFormRow(panel, gbc, 3, "Username:", txtUser);
        addFormRow(panel, gbc, 4, "Password:", txtPass);

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        btnPanel.add(btnBack);
        btnPanel.add(btnClear);
        btnPanel.add(btnOk);

        gbc.gridx = 0; gbc.gridy = 5; gbc.gridwidth = 2;
        panel.add(btnPanel, gbc);

        return panel;
    }

    private JPanel createSupplierSignupPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        int nextSupId = supplierDAO.getNextId();
        JTextField txtId = new JTextField(DBConnection.hasError() ? "?" : String.valueOf(nextSupId), 15);
        txtId.setEditable(false);
        JTextField txtName = new JTextField(15);
        JTextField txtContact = new JTextField(15);
        JComboBox<String> cmbLocation = new JComboBox<>(Validator.SUPPLIER_LOCATIONS);
        cmbLocation.setSelectedIndex(-1);
        JTextField txtAccount = new JTextField(15);
        JComboBox<Collector> cmbCollector = new JComboBox<>();
        List<Collector> collectors = collectorDAO.getAll();
        boolean dbOffline = DBConnection.hasError();
        for (Collector c : collectors) cmbCollector.addItem(c);

        JTextField txtUser = new JTextField(15);
        JPasswordField txtPass = new JPasswordField(15);

        JButton btnBack = new JButton("Back");
        JButton btnOk = new JButton("OK");
        JButton btnClear = new JButton("Clear");

        btnBack.addActionListener(e -> { dropCard("SIGNUP"); cardLayout.show(container, "CHOICE"); });

        btnClear.addActionListener(e -> {
            txtName.setText("");
            txtContact.setText("");
            cmbLocation.setSelectedIndex(-1);
            txtAccount.setText("");
            txtUser.setText("");
            txtPass.setText("");
        });

        btnOk.addActionListener(e -> {
            String name = txtName.getText().trim();
            String contact = txtContact.getText().trim();
            String loc = cmbLocation.getSelectedItem() == null ? "" : ((String) cmbLocation.getSelectedItem()).trim();
            String acc = txtAccount.getText().trim();
            String user = txtUser.getText().trim();
            String pass = new String(txtPass.getPassword());
            Collector selectedCol = (Collector) cmbCollector.getSelectedItem();

            String err = Validator.person(name, contact, user, pass);
            if (err == null) err = Validator.supplierLocation(loc);
            if (err == null) err = Validator.text(acc, "Account details", Validator.ACCOUNT_MAX);
            if (err == null && selectedCol == null) {
                if (dbOffline || DBConnection.hasError()) {
                    JOptionPane.showMessageDialog(this, "Cannot reach the database: " + DBConnection.lastError,
                        "Signup Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                err = "No collector exists yet. A collector must sign up first, because every supplier needs one.";
            }
            if (err != null) {
                JOptionPane.showMessageDialog(this, err, "Check your details", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int colId = selectedCol.getId();
            Supplier s = new Supplier(0, name, contact, loc, acc, colId, user, pass);
            if (supplierDAO.register(s)) {
                JOptionPane.showMessageDialog(this, "Signup successful! Please log in.");
                showCard("LOGIN", createLoginPanel("supplier"));
            } else {
                JOptionPane.showMessageDialog(this,
                        "Registration failed: " + supplierDAO.getLastError(),
                        "Signup Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        addFormRow(panel, gbc, 0, "Supplier ID:", txtId);
        addFormRow(panel, gbc, 1, "Name:", txtName);
        addFormRow(panel, gbc, 2, "Contact No:", txtContact);
        addFormRow(panel, gbc, 3, "Location:", cmbLocation);
        addFormRow(panel, gbc, 4, "Account Details:", txtAccount);
        addFormRow(panel, gbc, 5, "Collector:", cmbCollector);
        addFormRow(panel, gbc, 6, "Username:", txtUser);
        addFormRow(panel, gbc, 7, "Password:", txtPass);

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        btnPanel.add(btnBack);
        btnPanel.add(btnOk);
        btnPanel.add(btnClear);

        gbc.gridx = 0; gbc.gridy = 8; gbc.gridwidth = 2;
        panel.add(btnPanel, gbc);

        return panel;
    }

    private JPanel createAdminSignupPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        int nextAdmId = adminDAO.getNextId();
        JTextField txtId = new JTextField(DBConnection.hasError() ? "?" : String.valueOf(nextAdmId), 15);
        txtId.setEditable(false);
        JTextField txtName = new JTextField(15);
        JTextField txtContact = new JTextField(15);
        JTextField txtUser = new JTextField(15);
        JPasswordField txtPass = new JPasswordField(15);

        JButton btnBack = new JButton("Back");
        JButton btnOk = new JButton("OK");
        JButton btnClear = new JButton("Clear");

        btnBack.addActionListener(e -> { dropCard("SIGNUP"); cardLayout.show(container, "CHOICE"); });

        btnClear.addActionListener(e -> {
            txtName.setText("");
            txtContact.setText("");
            txtUser.setText("");
            txtPass.setText("");
        });

        btnOk.addActionListener(e -> {
            String name = txtName.getText().trim();
            String contact = txtContact.getText().trim();
            String user = txtUser.getText().trim();
            String pass = new String(txtPass.getPassword());

            String err = Validator.person(name, contact, user, pass);
            if (err != null) {
                JOptionPane.showMessageDialog(this, err, "Check your details", JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (adminDAO.register(new Admin(0, name, contact, user, pass))) {
                JOptionPane.showMessageDialog(this, "Signup successful! Please log in.");
                showCard("LOGIN", createLoginPanel("admin"));
            } else {
                JOptionPane.showMessageDialog(this,
                        "Registration failed: " + adminDAO.getLastError(),
                        "Signup Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        addFormRow(panel, gbc, 0, "Admin ID:", txtId);
        addFormRow(panel, gbc, 1, "Name:", txtName);
        addFormRow(panel, gbc, 2, "Contact No:", txtContact);
        addFormRow(panel, gbc, 3, "Username:", txtUser);
        addFormRow(panel, gbc, 4, "Password:", txtPass);

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        btnPanel.add(btnBack);
        btnPanel.add(btnOk);
        btnPanel.add(btnClear);

        gbc.gridx = 0; gbc.gridy = 5; gbc.gridwidth = 2;
        panel.add(btnPanel, gbc);

        return panel;
    }

    private void addFormRow(JPanel panel, GridBagConstraints gbc, int row, String label, Component comp) {
        gbc.gridx = 0; gbc.gridy = row;
        panel.add(new JLabel(label), gbc);
        gbc.gridx = 1;
        panel.add(comp, gbc);
    }

    /** Buttons that open the four management windows. */
    private JPanel createWindowsMenu(String role, int userId) {
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(10, 10, 10, 10);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridx = 0;

        JButton btnCollection = new JButton("Collection Records");
        JButton btnPayment = new JButton("Payments");
        JButton btnWeather = new JButton("Weather Log");
        JButton btnBatch = new JButton("Batch Details");

        btnCollection.addActionListener(e -> open(() -> new CollectionRecordFrame(role, userId)));
        btnPayment.addActionListener(e -> open(() -> new PaymentFrame(role, userId)));
        btnWeather.addActionListener(e -> open(() -> new WeatherLogFrame(role, userId)));
        btnBatch.addActionListener(e -> open(() -> new BatchDetailsFrame(role, userId)));

        gbc.gridy = 0; panel.add(btnCollection, gbc);
        gbc.gridy = 1; panel.add(btnPayment, gbc);
        gbc.gridy = 2; panel.add(btnWeather, gbc);
        if ("Collector".equalsIgnoreCase(role) || "Admin".equalsIgnoreCase(role)) {
            gbc.gridy = 3; panel.add(btnBatch, gbc);
        }
        return panel;
    }

    private void openDashboard(String role, int userId, String userName) {
        JPanel dashboard = new JPanel(new BorderLayout());

        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        topBar.add(new JLabel("Logged in as: " + userName + " (" + role + ")"), BorderLayout.WEST);

        JPanel navButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        JButton btnBack = new JButton("Back");
        JButton btnLogout = new JButton("Logout");

        // Back and Logout both end the session: child windows are closed and the old login/dashboard panels
        // (which still hold the typed username/password and the user's data) are discarded.
        btnBack.addActionListener(e -> endSession("CHOICE"));
        btnLogout.addActionListener(e -> endSession("WELCOME"));

        navButtons.add(btnBack);
        navButtons.add(btnLogout);
        topBar.add(navButtons, BorderLayout.EAST);

        JTabbedPane tabs = new JTabbedPane();

        tabs.addTab("Windows", createWindowsMenu(role, userId));

        if ("Collector".equalsIgnoreCase(role) || "Admin".equalsIgnoreCase(role)) {
            tabs.addTab("Manage Batches", new BatchPanel(role, userId));
        }

        if ("Admin".equalsIgnoreCase(role)) {
            tabs.addTab("Manage Suppliers", new SupplierPanel(role, userId));
            tabs.addTab("Manage Collectors", new CollectorPanel(role, userId));
            tabs.addTab("Manage Admins", new AdminPanel(role, userId));
        }

        tabs.addChangeListener(e -> {
            Component c = tabs.getSelectedComponent();
            if (c instanceof Refreshable) ((Refreshable) c).refreshData();
        });
        activeTabs = tabs;

        dashboard.add(topBar, BorderLayout.NORTH);
        dashboard.add(tabs, BorderLayout.CENTER);

        dropCard("LOGIN");
        showCard("DASHBOARD", dashboard);
    }

    private void endSession(String nextCard) {
        activeTabs = null;
        closeOpenWindows();
        dropCard("DASHBOARD");
        dropCard("LOGIN");
        cardLayout.show(container, nextCard);
    }

    public static void main(String[] args) {
        com.tea.Main.main(args);
    }
}
