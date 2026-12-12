package com.tea.util;

import java.util.regex.Pattern;

/** Input checks shared by the sign-up screens and the admin panels. Each method returns an error message, or null when OK. */
public final class Validator {
    private Validator() {}

    // limits match the column sizes in database/tea_project.sql
    public static final int NAME_MAX = 100, CONTACT_MAX = 20, LOCATION_MAX = 100, ACCOUNT_MAX = 150,
                            USERNAME_MAX = 50, PASSWORD_MIN = 6, PASSWORD_MAX = 100, GRADE_MAX = 50, FACTORY_MAX = 100;

    /** Allowed supplier locations (used in Admin SupplierPanel and Supplier Signup). */
    public static final String[] SUPPLIER_LOCATIONS = {
        "Baduraliya",
        "Agalawatta",
        "Pelawatta",
        "Kalugala",
        "Polgampala",
        "Mathugama",
        "Kalawana",
        "Bulathsinghala",
        "Molkawa",
        "Ingiriya"
    };

    private static final Pattern CONTACT = Pattern.compile("^\\+?[0-9][0-9 \\-]{6,18}$");
    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9_.]{3,50}$");

    public static String text(String value, String field, int max) {
        if (value == null || value.trim().isEmpty()) return field + " is required.";
        if (value.trim().length() > max) return field + " is too long (max " + max + " characters).";
        return null;
    }

    public static String supplierLocation(String value) {
        if (value == null || value.trim().isEmpty()) return "Please select a location.";
        String trimmed = value.trim();
        for (String loc : SUPPLIER_LOCATIONS) {
            if (loc.equals(trimmed)) return null;
        }
        return "Location must be one of the allowed areas.";
    }

    public static String contact(String value) {
        String e = text(value, "Contact number", CONTACT_MAX);
        if (e != null) return e;
        if (!CONTACT.matcher(value.trim()).matches()) return "Contact number must be 7-20 digits (spaces, dashes and a leading + are allowed).";
        return null;
    }

    public static String username(String value) {
        String e = text(value, "Username", USERNAME_MAX);
        if (e != null) return e;
        if (!USERNAME.matcher(value.trim()).matches()) return "Username must be 3-50 characters: letters, digits, '_' or '.' only (no spaces).";
        return null;
    }

    public static String password(String value) {
        if (value == null || value.isEmpty()) return "Password is required.";
        if (value.length() < PASSWORD_MIN) return "Password must be at least " + PASSWORD_MIN + " characters.";
        if (value.length() > PASSWORD_MAX) return "Password is too long (max " + PASSWORD_MAX + " characters).";
        return null;
    }

    /** Name + contact + username + password, the four fields every user type has. Returns the first problem found. */
    public static String person(String name, String contact, String user, String pass) {
        String e = text(name, "Name", NAME_MAX);
        if (e == null) e = contact(contact);
        if (e == null) e = username(user);
        if (e == null) e = password(pass);
        return e;
    }
}
