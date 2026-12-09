package com.tea.dao;

import com.tea.db.DBConnection;
import com.tea.model.Supplier;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class SupplierDAO {

    private String lastError = "";

    public String getLastError() {
        return lastError;
    }

    private boolean fail(String msg) {
        lastError = msg == null || msg.trim().isEmpty() ? "Database operation failed." : msg;
        DBConnection.lastError = lastError;
        return false;
    }

    public int getNextId() {
        String sql = "SELECT AUTO_INCREMENT FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'supplier'";
        try (Connection con = DBConnection.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            if (rs.next()) {
                int next = rs.getInt(1);
                return next > 0 ? next : 1;
            }
        } catch (SQLException e) {
            DBConnection.lastError = DBConnection.safeMessage(e, "Failed to read next supplier ID.");
            e.printStackTrace();
        }
        return 1;
    }

    public boolean usernameExists(String username) {
        if (username == null) return false;
        String sql = "SELECT 1 FROM supplier WHERE username = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            fail(DBConnection.safeMessage(e, "Failed to check username."));
            e.printStackTrace();
        }
        return false;
    }

    public boolean register(Supplier s) {
        lastError = "";
        if (s == null) return fail("Supplier details are required.");
        if (usernameExists(s.getUsername())) {
            lastError = "Username '" + s.getUsername() + "' is already taken.";
            return false;
        }
        if (DBConnection.hasError()) return fail(DBConnection.lastError);
        String sql = "INSERT INTO supplier (name, contact_no, location, account_details, collector_id, username, password) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, s.getName());
            ps.setString(2, s.getContactNo());
            ps.setString(3, s.getLocation());
            ps.setString(4, s.getAccountDetails());
            if (s.getCollectorId() > 0) {
                ps.setInt(5, s.getCollectorId());
            } else {
                ps.setNull(5, Types.INTEGER);
            }
            ps.setString(6, s.getUsername());
            ps.setString(7, com.tea.util.PasswordUtil.hash(s.getPassword()));
            if (ps.executeUpdate() > 0) return true;
            return fail("Could not register supplier.");
        } catch (SQLException e) {
            lastError = DBConnection.safeMessage(e, "Registration failed.") + " (SQLState: " + e.getSQLState() + ", Code: " + e.getErrorCode() + ")";
            DBConnection.lastError = DBConnection.safeMessage(e, "Registration failed.");
            e.printStackTrace();
            return false;
        } catch (RuntimeException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not hash password or save supplier."));
        }
    }

    public Supplier login(String username, String password) {
        lastError = "";
        if (username == null || password == null) return null;
        String sql = "SELECT * FROM supplier WHERE username = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next() && com.tea.util.PasswordUtil.verify(password, rs.getString("password"))) {
                    if (!com.tea.util.PasswordUtil.isHashed(rs.getString("password")))
                        com.tea.util.PasswordUtil.upgradeLegacy(con, "supplier", "supplier_id", rs.getInt("supplier_id"), password);
                    return new Supplier(
                        rs.getInt("supplier_id"),
                        rs.getString("name"),
                        rs.getString("contact_no"),
                        rs.getString("location"),
                        rs.getString("account_details"),
                        rs.getInt("collector_id"),
                        rs.getString("username"),
                        ""   // password hash is never kept in memory
                    );
                }
            }
        } catch (SQLException | RuntimeException e) {
            DBConnection.lastError = DBConnection.safeMessage(e, "Supplier login failed.");
            e.printStackTrace();
        }
        return null;
    }

    public List<Supplier> getAll() {
        List<Supplier> list = new ArrayList<>();
        String sql = "SELECT * FROM supplier";
        try (Connection con = DBConnection.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new Supplier(
                    rs.getInt("supplier_id"),
                    rs.getString("name"),
                    rs.getString("contact_no"),
                    rs.getString("location"),
                    rs.getString("account_details"),
                    rs.getInt("collector_id"),
                    rs.getString("username"),
                    ""   // password hash is never kept in memory
                ));
            }
        } catch (SQLException e) {
            DBConnection.lastError = e.getMessage();
            e.printStackTrace();
        }
        return list;
    }

    /**
     * Deletes a supplier. The supplier's collection records are deleted with it (FK cascade), so in the SAME
     * transaction the totals of every tea batch / factory batch those records belonged to are recalculated.
     */
    public boolean delete(int id) {
        lastError = "";
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                List<Integer> batches = new ArrayList<>();
                try (PreparedStatement ps = con.prepareStatement(
                        "SELECT DISTINCT batch_id FROM collection_record WHERE supplier_id = ? AND batch_id IS NOT NULL")) {
                    ps.setInt(1, id);
                    try (ResultSet rs = ps.executeQuery()) { while (rs.next()) batches.add(rs.getInt(1)); }
                }
                int deleted;
                try (PreparedStatement ps = con.prepareStatement("DELETE FROM supplier WHERE supplier_id = ?")) {
                    ps.setInt(1, id);
                    deleted = ps.executeUpdate();
                }
                TeaBatchDAO teaDao = new TeaBatchDAO();
                for (int b : batches) teaDao.recalcTotal(con, b);
                con.commit();
                if (deleted > 0) return true;
                return fail("Supplier record was not found.");
            } catch (SQLException | RuntimeException e) {
                DBConnection.rollbackQuietly(con);
                throw e;
            }
        } catch (SQLException | RuntimeException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not delete supplier."));
        }
    }

    /** Updates contact / location / bank details / collector / username. An empty newPassword keeps the current password. */
    public boolean update(Supplier s, String newPassword) {
        lastError = "";
        if (s == null) return fail("Supplier details are required.");
        try (Connection con = DBConnection.getConnection()) {
            try (PreparedStatement chk = con.prepareStatement("SELECT 1 FROM supplier WHERE username = ? AND supplier_id <> ?")) {
                chk.setString(1, s.getUsername());
                chk.setInt(2, s.getId());
                try (ResultSet rs = chk.executeQuery()) {
                    if (rs.next()) {
                        lastError = "Username '" + s.getUsername() + "' is already taken.";
                        return false;
                    }
                }
            }
            boolean pw = newPassword != null && !newPassword.isEmpty();
            String sql = "UPDATE supplier SET name=?, contact_no=?, location=?, account_details=?, collector_id=?, username=?" +
                         (pw ? ", password=?" : "") + " WHERE supplier_id=?";
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                int i = 1;
                ps.setString(i++, s.getName());
                ps.setString(i++, s.getContactNo());
                ps.setString(i++, s.getLocation());
                ps.setString(i++, s.getAccountDetails());
                if (s.getCollectorId() > 0) ps.setInt(i++, s.getCollectorId()); else ps.setNull(i++, Types.INTEGER);
                ps.setString(i++, s.getUsername());
                if (pw) ps.setString(i++, com.tea.util.PasswordUtil.hash(newPassword));
                ps.setInt(i, s.getId());
                if (ps.executeUpdate() > 0) return true;
                return fail("Supplier record was not found.");
            }
        } catch (SQLException | RuntimeException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not update supplier."));
        }
    }
}
