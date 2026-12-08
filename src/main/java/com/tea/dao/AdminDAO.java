package com.tea.dao;

import com.tea.db.DBConnection;
import com.tea.model.Admin;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class AdminDAO {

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
        String sql = "SELECT AUTO_INCREMENT FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'admin'";
        try (Connection con = DBConnection.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            if (rs.next()) {
                int next = rs.getInt(1);
                return next > 0 ? next : 1;
            }
        } catch (SQLException e) {
            DBConnection.lastError = DBConnection.safeMessage(e, "Failed to read next admin ID.");
            e.printStackTrace();
        }
        return 1;
    }

    public boolean usernameExists(String username) {
        if (username == null) return false;
        String sql = "SELECT 1 FROM admin WHERE username = ?";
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

    public boolean register(Admin a) {
        lastError = "";
        if (a == null) return fail("Admin details are required.");
        if (usernameExists(a.getUsername())) {
            lastError = "Username '" + a.getUsername() + "' is already taken.";
            return false;
        }
        if (DBConnection.hasError()) return fail(DBConnection.lastError);
        String sql = "INSERT INTO admin (name, contact_no, username, password) VALUES (?, ?, ?, ?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, a.getName());
            ps.setString(2, a.getContactNo());
            ps.setString(3, a.getUsername());
            ps.setString(4, com.tea.util.PasswordUtil.hash(a.getPassword()));
            if (ps.executeUpdate() > 0) return true;
            return fail("Could not register admin.");
        } catch (SQLException e) {
            lastError = DBConnection.safeMessage(e, "Registration failed.") + " (SQLState: " + e.getSQLState() + ", Code: " + e.getErrorCode() + ")";
            DBConnection.lastError = DBConnection.safeMessage(e, "Registration failed.");
            e.printStackTrace();
            return false;
        } catch (RuntimeException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not hash password or save admin."));
        }
    }

    public Admin login(String username, String password) {
        lastError = "";
        if (username == null || password == null) return null;
        String sql = "SELECT * FROM admin WHERE username = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next() && com.tea.util.PasswordUtil.verify(password, rs.getString("password"))) {
                    if (!com.tea.util.PasswordUtil.isHashed(rs.getString("password")))
                        com.tea.util.PasswordUtil.upgradeLegacy(con, "admin", "admin_id", rs.getInt("admin_id"), password);
                    return new Admin(
                        rs.getInt("admin_id"),
                        rs.getString("name"),
                        rs.getString("contact_no"),
                        rs.getString("username"),
                        ""   // password hash is never kept in memory
                    );
                }
            }
        } catch (SQLException | RuntimeException e) {
            DBConnection.lastError = DBConnection.safeMessage(e, "Admin login failed.");
            e.printStackTrace();
        }
        return null;
    }

    public List<Admin> getAll() {
        List<Admin> list = new ArrayList<>();
        String sql = "SELECT * FROM admin";
        try (Connection con = DBConnection.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new Admin(
                    rs.getInt("admin_id"),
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

    public int count() {
        try (Connection con = DBConnection.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM admin")) {
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) {
            DBConnection.lastError = e.getMessage();
            e.printStackTrace();
        }
        return -1;   // -1 = could not be read
    }

    /** True when this admin created any payment (deleting the admin would silently delete those payments). */
    public boolean hasPayments(int adminId) {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT 1 FROM payment WHERE admin_id = ? LIMIT 1")) {
            ps.setInt(1, adminId);
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        } catch (SQLException e) {
            DBConnection.lastError = e.getMessage();
            e.printStackTrace();
            return true;   // when unsure, do not allow the delete
        }
    }

    public boolean update(Admin a, String newPassword) {
        lastError = "";
        if (a == null) return fail("Admin details are required.");
        try (Connection con = DBConnection.getConnection()) {
            try (PreparedStatement chk = con.prepareStatement("SELECT 1 FROM admin WHERE username = ? AND admin_id <> ?")) {
                chk.setString(1, a.getUsername());
                chk.setInt(2, a.getId());
                try (ResultSet rs = chk.executeQuery()) {
                    if (rs.next()) {
                        lastError = "Username '" + a.getUsername() + "' is already taken.";
                        return false;
                    }
                }
            }
            boolean pw = newPassword != null && !newPassword.isEmpty();
            String sql = "UPDATE admin SET name=?, contact_no=?, username=?" + (pw ? ", password=?" : "") + " WHERE admin_id=?";
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                int i = 1;
                ps.setString(i++, a.getName());
                ps.setString(i++, a.getContactNo());
                ps.setString(i++, a.getUsername());
                if (pw) ps.setString(i++, com.tea.util.PasswordUtil.hash(newPassword));
                ps.setInt(i, a.getId());
                if (ps.executeUpdate() > 0) return true;
                return fail("Admin record was not found.");
            }
        } catch (SQLException | RuntimeException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not update admin."));
        }
    }

    public boolean delete(int id) {
        lastError = "";
        String sql = "DELETE FROM admin WHERE admin_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            if (ps.executeUpdate() > 0) return true;
            return fail("Admin record was not found.");
        } catch (SQLException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not delete admin."));
        }
    }
}
