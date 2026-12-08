package com.tea.util;

import com.tea.db.DBConnection;
import java.sql.*;

/** Produces the next free code such as W003, P004 or CR003 for a table. */
public final class CodeGenerator {
    private CodeGenerator() {}

    /** table/column/prefix come from our own code, never from user input. */
    public static String next(String table, String column, String prefix) {
        if (table == null || column == null || prefix == null || table.trim().isEmpty() || column.trim().isEmpty()) {
            throw new IllegalArgumentException("CodeGenerator arguments must not be null or empty.");
        }
        try (Connection con = DBConnection.getConnection()) {
            return next(con, table, column, prefix);
        } catch (SQLException e) {
            DBConnection.lastError = DBConnection.safeMessage(e, "Failed to generate next code.");
            e.printStackTrace();
            return prefix + "001";
        }
    }

    /** Same, using the caller's existing connection/transaction. */
    public static String next(Connection con, String table, String column, String prefix) throws SQLException {
        if (con == null || table == null || column == null || prefix == null
                || table.trim().isEmpty() || column.trim().isEmpty()) {
            throw new IllegalArgumentException("CodeGenerator arguments must not be null or empty.");
        }
        String sql = "SELECT COALESCE(MAX(CAST(SUBSTRING(" + column + ", " + (prefix.length() + 1) + ") AS UNSIGNED)), 0) + 1 FROM " + table +
                     " WHERE " + column + " REGEXP '^" + prefix + "[0-9]+$'";   // ignore codes that do not follow PREFIX+number
        int n = 1;
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            if (rs.next()) n = Math.max(1, rs.getInt(1));
        }
        return prefix + String.format("%03d", n);
    }
}
