package com.tea.dao;

import com.tea.db.DBConnection;
import com.tea.model.Payment;
import com.tea.util.CodeGenerator;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class PaymentDAO {
    private String lastError = "";

    public String getLastError() { return lastError; }

    private boolean fail(String msg) {
        lastError = msg == null || msg.trim().isEmpty() ? "Database operation failed." : msg;
        DBConnection.lastError = lastError;
        return false;
    }

    private Payment map(ResultSet rs) throws SQLException {
        return new Payment(rs.getInt("payment_id"), rs.getString("payment_code"),
                rs.getInt("supplier_id"), rs.getInt("admin_id"), rs.getDate("payment_date"), rs.getString("status"));
    }

    public String nextCode() {
        return CodeGenerator.next("payment", "payment_code", "P");
    }

    /** Admin sees every payment; a supplier/collector only sees payments used by their own collection records. */
    public List<Payment> getByRole(String role, int userId) {
        List<Payment> list = new ArrayList<>();
        boolean sup = "Supplier".equalsIgnoreCase(role);
        boolean col = "Collector".equalsIgnoreCase(role);
        if (!sup && !col && !"Admin".equalsIgnoreCase(role)) return list;
        String sql = "SELECT payment_id, payment_code, supplier_id, admin_id, payment_date, status FROM payment";
        if (sup) {
            sql += " WHERE supplier_id = ?";
        } else if (col) {
            sql += " WHERE payment_id IN (SELECT payment_id FROM collection_record WHERE collector_id = ?)";
        }
        sql += " ORDER BY payment_id";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            if (sup || col) ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(rs));
            }
        } catch (SQLException e) {
            DBConnection.lastError = DBConnection.safeMessage(e, "Failed to load payments.");
            e.printStackTrace();
        }
        return list;
    }

    public List<Payment> getAll() {
        return getByRole("Admin", 0);
    }

    public Payment getByCode(String code) {
        if (code == null || code.trim().isEmpty()) return null;
        String sql = "SELECT payment_id, payment_code, supplier_id, admin_id, payment_date, status FROM payment WHERE payment_code = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, code);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return map(rs);
            }
        } catch (SQLException e) {
            DBConnection.lastError = DBConnection.safeMessage(e, "Failed to load payment.");
            e.printStackTrace();
        }
        return null;
    }

    public boolean add(Payment p) {
        lastError = "";
        if (p == null || p.getPaymentDate() == null) return fail("Payment details and date are required.");
        String sql = "INSERT INTO payment (payment_code, supplier_id, admin_id, payment_date, status) VALUES (?, ?, ?, ?, ?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, p.getCode());
            ps.setInt(2, p.getSupplierId());
            if (p.getAdminId() > 0) ps.setInt(3, p.getAdminId()); else ps.setNull(3, Types.INTEGER);
            ps.setDate(4, p.getPaymentDate());
            ps.setString(5, p.getStatus());
            if (ps.executeUpdate() > 0) return true;
            return fail("Could not add payment " + p.getCode() + ".");
        } catch (SQLException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not add payment."));
        }
    }

    public boolean update(Payment p) {
        lastError = "";
        if (p == null || p.getPaymentDate() == null) return fail("Payment details and date are required.");
        String sql = "UPDATE payment SET admin_id=?, payment_date=?, status=? WHERE payment_code=?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            if (p.getAdminId() > 0) ps.setInt(1, p.getAdminId()); else ps.setNull(1, Types.INTEGER);
            ps.setDate(2, p.getPaymentDate());
            ps.setString(3, p.getStatus());
            ps.setString(4, p.getCode());
            if (ps.executeUpdate() > 0) return true;
            return fail("Payment " + p.getCode() + " was not found.");
        } catch (SQLException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not update payment."));
        }
    }

    /** Marks a single Due payment as Received (paid out) by the given admin on paidDate. */
    public boolean pay(String code, int adminId, Date paidDate) {
        lastError = "";
        if (code == null || code.trim().isEmpty() || paidDate == null) {
            return fail("Payment code and date are required.");
        }
        try (Connection con = DBConnection.getConnection()) {
            String status = null;
            try (PreparedStatement chk = con.prepareStatement("SELECT status FROM payment WHERE payment_code = ?")) {
                chk.setString(1, code);
                try (ResultSet rs = chk.executeQuery()) {
                    if (rs.next()) status = rs.getString(1);
                }
            }
            if (status == null) return fail("Payment " + code + " was not found.");
            if ("Received".equalsIgnoreCase(status)) {
                return fail("Payment " + code + " is already Received (paid out).");
            }
            try (PreparedStatement ps = con.prepareStatement(
                    "UPDATE payment SET status = 'Received', admin_id = ?, payment_date = ? WHERE payment_code = ?")) {
                if (adminId > 0) ps.setInt(1, adminId); else ps.setNull(1, Types.INTEGER);
                ps.setDate(2, paidDate);
                ps.setString(3, code);
                if (ps.executeUpdate() > 0) return true;
                return fail("Could not pay payment " + code + ".");
            }
        } catch (SQLException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not mark payment as Received."));
        }
    }

    /** Marks all Due payments (optionally filtered by supplier name) as Received. Returns count paid, or -1 on error. */
    public int payAllDue(String supplierNameFilter, int adminId, Date paidDate) {
        lastError = "";
        if (paidDate == null) {
            fail("Payment date is required.");
            return -1;
        }
        String filter = supplierNameFilter == null ? "" : supplierNameFilter.trim().toLowerCase();
        String sql = "UPDATE payment p JOIN supplier s ON s.supplier_id = p.supplier_id " +
                     "SET p.status = 'Received', p.admin_id = ?, p.payment_date = ? " +
                     "WHERE LOWER(p.status) = 'due'" +
                     (filter.isEmpty() ? "" : " AND LOWER(s.name) LIKE ?");
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            if (adminId > 0) ps.setInt(1, adminId); else ps.setNull(1, Types.INTEGER);
            ps.setDate(2, paidDate);
            if (!filter.isEmpty()) ps.setString(3, "%" + filter + "%");
            return ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
            fail(DBConnection.safeMessage(e, "Could not pay due payments."));
            return -1;
        }
    }

    /** Deletes a payment only when it is not Received and has no collection records referencing it. */
    public boolean delete(String code) {
        lastError = "";
        if (code == null || code.trim().isEmpty()) return fail("Payment code is required.");
        try (Connection con = DBConnection.getConnection()) {
            int paymentId = 0;
            String status = null;
            try (PreparedStatement ps = con.prepareStatement("SELECT payment_id, status FROM payment WHERE payment_code = ?")) {
                ps.setString(1, code);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) { paymentId = rs.getInt(1); status = rs.getString(2); }
                }
            }
            if (paymentId == 0) return fail("Payment " + code + " was not found.");
            if ("Received".equalsIgnoreCase(status))
                return fail("Payment " + code + " is already Received (paid out), so it cannot be deleted.");
            try (PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM collection_record WHERE payment_id = ?")) {
                ps.setInt(1, paymentId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next() && rs.getInt(1) > 0)
                        return fail("Payment " + code + " still has " + rs.getInt(1) + " collection record(s) linked to it, so it cannot be deleted.");
                }
            }
            try (PreparedStatement ps = con.prepareStatement("DELETE FROM payment WHERE payment_id = ?")) {
                ps.setInt(1, paymentId);
                if (ps.executeUpdate() > 0) return true;
                return fail("Payment " + code + " was not found.");
            }
        } catch (SQLException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not delete payment."));
        }
    }

    /**
     * One row per payment: {code, supplierCode, supplierName, adminCode, date, status, totalAmount}.
     */
    public List<Object[]> getSummaries(String role, int userId) {
        return getSummaries(role, userId, null, false);
    }

    /**
     * Filtered summaries by supplier name (substring, case-insensitive) and/or Due-only status.
     * Row columns: {code, supplierCode, supplierName, adminCode, date, status, totalAmount}.
     */
    public List<Object[]> getSummaries(String role, int userId, String supplierNameFilter, boolean dueOnly) {
        List<Object[]> list = new ArrayList<>();
        boolean sup = "Supplier".equalsIgnoreCase(role), col = "Collector".equalsIgnoreCase(role);
        if (!sup && !col && !"Admin".equalsIgnoreCase(role)) return list;
        String filter = supplierNameFilter == null ? "" : supplierNameFilter.trim().toLowerCase();

        StringBuilder sql = new StringBuilder(
            "SELECT p.payment_code, p.supplier_id, s.name AS supplier_name, p.admin_id, p.payment_date, p.status, " +
            "COALESCE(SUM(r.amount_to_pay), 0) AS total " +
            "FROM payment p " +
            "JOIN supplier s ON s.supplier_id = p.supplier_id " +
            (col ? "JOIN" : "LEFT JOIN") + " collection_record r ON r.payment_id = p.payment_id " +
            "WHERE 1=1 ");
        if (sup) sql.append("AND p.supplier_id = ? ");
        else if (col) sql.append("AND r.collector_id = ? ");
        if (!filter.isEmpty()) sql.append("AND LOWER(s.name) LIKE ? ");
        if (dueOnly) sql.append("AND LOWER(p.status) = 'due' ");
        sql.append("GROUP BY p.payment_id, p.payment_code, p.supplier_id, s.name, p.admin_id, p.payment_date, p.status " +
                   "ORDER BY p.payment_id");

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql.toString())) {
            int idx = 1;
            if (sup || col) ps.setInt(idx++, userId);
            if (!filter.isEmpty()) ps.setString(idx, "%" + filter + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int adminId = rs.getInt("admin_id");
                    list.add(new Object[]{
                        rs.getString("payment_code"),
                        com.tea.util.Codes.supplier(rs.getInt("supplier_id")),
                        rs.getString("supplier_name"),
                        adminId > 0 ? com.tea.util.Codes.admin(adminId) : "-",
                        rs.getDate("payment_date"),
                        rs.getString("status"),
                        rs.getDouble("total")
                    });
                }
            }
        } catch (SQLException e) {
            DBConnection.lastError = DBConnection.safeMessage(e, "Failed to load payment summaries.");
            e.printStackTrace();
        }
        return list;
    }
}
