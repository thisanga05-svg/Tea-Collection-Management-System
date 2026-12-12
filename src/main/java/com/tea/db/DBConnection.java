package com.tea.db;

import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public class DBConnection {
    private static final String DEFAULT_URL =
        "jdbc:mysql://localhost:3306/tea_management?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&useUnicode=true&characterEncoding=UTF-8";
    private static String url = DEFAULT_URL;
    private static String user = "root";
    private static String password = "1234";

    /** Message of the most recent database problem; cleared again by the next successful connection. */
    public static volatile String lastError = "";

    static {
        DriverManager.setLoginTimeout(10);
        try (InputStream in = DBConnection.class.getResourceAsStream("/com/tea/db/db.properties")) {
            if (in != null) {
                Properties props = new Properties();
                props.load(in);
                String propUrl = props.getProperty("db.url");
                String propUser = props.getProperty("db.user");
                String propPass = props.getProperty("db.password");
                if (propUrl != null && !propUrl.trim().isEmpty()) url = propUrl.trim();
                if (propUser != null && !propUser.trim().isEmpty()) user = propUser.trim();
                if (propPass != null) password = propPass;
            }
        } catch (Exception e) {
            lastError = safeMessage(e, "Could not read db.properties.");
            e.printStackTrace();
        }
    }

    public static Connection getConnection() throws SQLException {
        try {
            Connection con = DriverManager.getConnection(url, user, password);
            lastError = "";   // connection works, so any older error text is stale
            return con;
        } catch (SQLException e) {
            lastError = safeMessage(e, "Database connection failed.");
            throw e;
        }
    }

    /** Returns a non-null, non-empty message for an exception. */
    public static String safeMessage(Throwable t, String fallback) {
        if (t == null || t.getMessage() == null || t.getMessage().trim().isEmpty()) return fallback;
        return t.getMessage();
    }

    /** True when the last database call failed (e.g. MySQL not running); lets screens tell "no data" from "no database". */
    public static boolean hasError() {
        return lastError != null && !lastError.isEmpty();
    }

    /** Null-safe check for MySQL duplicate-key errors recorded in lastError. */
    public static boolean hasDuplicateError() {
        return lastError != null && lastError.contains("Duplicate entry");
    }

    /** Rolls back a transaction without masking an earlier exception if rollback itself fails. */
    public static void rollbackQuietly(Connection con) {
        if (con == null) return;
        try {
            con.rollback();
        } catch (SQLException ignored) {
        }
    }
}
