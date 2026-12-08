package com.tea.dao;

import com.tea.db.DBConnection;
import com.tea.model.Collector;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class CollectorDAO {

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
        String sql = "SELECT AUTO_INCREMENT FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'collector'";
        try (Connection con = DBConnection.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            if (rs.next()) {
                int next = rs.getInt(1);
                return next > 0 ? next : 1;
            }
        } catch (SQLException e) {
            DBConnection.lastError = DBConnection.safeMessage(e, "Failed to read next collector ID.");
            e.printStackTrace();
        }
        return 1;
    }

    public boolean usernameExists(String username) {
        if (username == null) return false;
        String sql = "SELECT 1 FROM collector WHERE username = ?";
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

    public boolean register(Collector c) {
        lastError = "";
        if (c == null) return fail("Collector details are required.");
        if (usernameExists(c.getUsername())) {
            lastError = "Username '" + c.getUsername() + "' is already taken.";
            return false;
        }
        if (DBConnection.hasError()) return fail(DBConnection.lastError);
        String sql = "INSERT INTO collector (name, contact_no, username, password) VALUES (?, ?, ?, ?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, c.getName());
            ps.setString(2, c.getContactNo());
            ps.setString(3, c.getUsername());
            ps.setString(4, com.tea.util.PasswordUtil.hash(c.getPassword()));
            if (ps.executeUpdate() > 0) return true;
            return fail("Could not register collector.");
        } catch (SQLException e) {
            lastError = DBConnection.safeMessage(e, "Registration failed.") + " (SQLState: " + e.getSQLState() + ", Code: " + e.getErrorCode() + ")";
            DBConnection.lastError = DBConnection.safeMessage(e, "Registration failed.");
            e.printStackTrace();
            return false;
        } catch (RuntimeException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not hash password or save collector."));
        }
    }

    public Collector login(String username, String password) {
        lastError = "";
        if (username == null || password == null) return null;
        String sql = "SELECT * FROM collector WHERE username = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next() && com.tea.util.PasswordUtil.verify(password, rs.getString("password"))) {
                    if (!com.tea.util.PasswordUtil.isHashed(rs.getString("password")))
                        com.tea.util.PasswordUtil.upgradeLegacy(con, "collector", "collector_id", rs.getInt("collector_id"), password);
                    return new Collector(
                        rs.getInt("collector_id"),
                        rs.getString("name"),
                        rs.getString("contact_no"),
                        rs.getString("username"),
                        ""   // password hash is never kept in memory
                    );
                }
            }
        } catch (SQLException | RuntimeException e) {
            DBConnection.lastError = DBConnection.safeMessage(e, "Collector login failed.");
            e.printStackTrace();
        }
        return null;
    }

    public List<Collector> getAll() {
        List<Collector> list = new ArrayList<>();
        String sql = "SELECT * FROM collector";
        try (Connection con = DBConnection.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new Collector(
                    rs.getInt("collector_id"),
                    rs.getString("name"),
                    rs.getString("contact_no"),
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

    public boolean update(Collector c, String newPassword) {
        lastError = "";
        if (c == null) return fail("Collector details are required.");
        try (Connection con = DBConnection.getConnection()) {
            try (PreparedStatement chk = con.prepareStatement("SELECT 1 FROM collector WHERE username = ? AND collector_id <> ?")) {
                chk.setString(1, c.getUsername());
                chk.setInt(2, c.getId());
                try (ResultSet rs = chk.executeQuery()) {
                    if (rs.next()) {
                        lastError = "Username '" + c.getUsername() + "' is already taken.";
                        return false;
                    }
                }
            }
            boolean pw = newPassword != null && !newPassword.isEmpty();
            String sql = "UPDATE collector SET name=?, contact_no=?, username=?" + (pw ? ", password=?" : "") + " WHERE collector_id=?";
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                int i = 1;
                ps.setString(i++, c.getName());
                ps.setString(i++, c.getContactNo());
                ps.setString(i++, c.getUsername());
                if (pw) ps.setString(i++, com.tea.util.PasswordUtil.hash(newPassword));
                ps.setInt(i, c.getId());
                if (ps.executeUpdate() > 0) return true;
                return fail("Collector record was not found.");
            }
        } catch (SQLException | RuntimeException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not update collector."));
        }
    }

    public boolean delete(int id) {
        lastError = "";
        String sql = "DELETE FROM collector WHERE collector_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            if (ps.executeUpdate() > 0) return true;
            return fail("Collector record was not found.");
        } catch (SQLException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not delete collector."));
        }
    }
}
