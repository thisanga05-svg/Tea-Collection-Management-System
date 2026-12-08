package com.tea.dao;

import com.tea.db.DBConnection;
import com.tea.model.CollectionRecord;
import com.tea.util.CodeGenerator;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class CollectionRecordDAO {
    private final TeaBatchDAO batchDao = new TeaBatchDAO();
    private String lastError = "";

    public String getLastError() { return lastError; }

    private boolean fail(String msg) {
        lastError = msg == null || msg.trim().isEmpty() ? "Database operation failed." : msg;
        DBConnection.lastError = lastError;
        return false;
    }

    private static final String SELECT =
        "SELECT r.*, p.payment_code, p.status AS payment_status, w.weather_code FROM collection_record r " +
        "LEFT JOIN payment p ON p.payment_id = r.payment_id " +
        "LEFT JOIN weather_log w ON w.weather_id = r.weather_id ";

    private CollectionRecord map(ResultSet rs) throws SQLException {
        CollectionRecord r = new CollectionRecord();
        r.setId(rs.getInt("record_id"));
        r.setCode(rs.getString("record_code"));
        r.setCollectionDate(rs.getDate("collection_date"));
        r.setSupplierId(rs.getInt("supplier_id"));
        r.setCollectorId(rs.getInt("collector_id"));   // 0 when NULL
        r.setPaymentId(rs.getInt("payment_id"));
        r.setWeatherId(rs.getInt("weather_id"));
        r.setBatchId(rs.getInt("batch_id"));           // 0 when NULL
        r.setGrossWeight(rs.getDouble("gross_weight"));
        r.setBagWeight(rs.getDouble("bag_weight"));
        r.setPricePerKg(rs.getDouble("price_per_kg"));
        r.setLeafWeight(rs.getDouble("leaf_weight"));
        r.setMoistPercent(rs.getDouble("moist_percent"));
        r.setDeductionWeight(rs.getDouble("deduction_weight"));
        r.setNetWeight(rs.getDouble("net_weight"));
        r.setAmountToPay(rs.getDouble("amount_to_pay"));
        String pc = rs.getString("payment_code");
        String ps = rs.getString("payment_status");
        String wc = rs.getString("weather_code");
        r.setPaymentCode(pc == null ? "-" : pc);
        r.setPaymentStatus(ps == null ? "-" : ps);
        r.setWeatherCode(wc == null ? "-" : wc);
        return r;
    }

    public String nextCode() {
        return CodeGenerator.next("collection_record", "record_code", "CR");
    }

    public List<CollectionRecord> getByRole(String role, int userId) {
        List<CollectionRecord> list = new ArrayList<>();
        boolean sup = "Supplier".equalsIgnoreCase(role);
        boolean col = "Collector".equalsIgnoreCase(role);
        if (!sup && !col && !"Admin".equalsIgnoreCase(role)) return list;
        String sql = SELECT;
        if (sup) sql += "WHERE r.supplier_id = ? ";
        else if (col) sql += "WHERE r.collector_id = ? ";
        sql += "ORDER BY r.record_id";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            if (sup || col) ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(rs));
            }
        } catch (SQLException e) {
            DBConnection.lastError = DBConnection.safeMessage(e, "Failed to load collection records.");
            e.printStackTrace();
        }
        return list;
    }

    public CollectionRecord getByCode(String code) {
        if (code == null || code.trim().isEmpty()) return null;
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(SELECT + "WHERE r.record_code = ?")) {
            ps.setString(1, code);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return map(rs);
            }
        } catch (SQLException e) {
            DBConnection.lastError = DBConnection.safeMessage(e, "Failed to load collection record.");
            e.printStackTrace();
        }
        return null;
    }

    private void setNullableInt(PreparedStatement ps, int idx, int value) throws SQLException {
        if (value > 0) ps.setInt(idx, value); else ps.setNull(idx, Types.INTEGER);
    }

    private int createAutoDuePayment(Connection con, int supplierId, Date date, String[] codeOut) throws SQLException {
        String payCode = CodeGenerator.next(con, "payment", "payment_code", "P");
        String sql = "INSERT INTO payment (payment_code, supplier_id, admin_id, payment_date, status) VALUES (?, ?, NULL, ?, 'Due')";
        try (PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, payCode);
            ps.setInt(2, supplierId);
            ps.setDate(3, date);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    if (codeOut != null && codeOut.length > 0) codeOut[0] = payCode;
                    return keys.getInt(1);
                }
            }
        }
        throw new SQLException("Could not create automatic Due payment for collection record.");
    }

    /**
     * Adds a record. In ONE transaction it: automatically creates a Due payment if none was chosen,
     * finds (or creates) the collector's tea batch for the record's date, saves the record with that
     * batch_id, then recalculates the tea batch total and the linked factory batch total.
     */
    public boolean add(CollectionRecord r) {
        lastError = "";
        if (r == null || r.getCollectionDate() == null || r.getSupplierId() <= 0 || r.getCode() == null || r.getCode().trim().isEmpty()) {
            return fail("Collection record code, date, and supplier are required.");
        }
        String sql = "INSERT INTO collection_record (record_code, collection_date, supplier_id, collector_id, payment_id, weather_id, batch_id, " +
                     "gross_weight, bag_weight, price_per_kg, leaf_weight, moist_percent, deduction_weight, net_weight, amount_to_pay) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                int paymentId = r.getPaymentId();
                if (paymentId > 0) {
                    if (isPaymentReceived(con, paymentId)) {
                        con.rollback();
                        return fail("The selected payment is already Received (paid out), so a new record cannot be attached to it.");
                    }
                } else {
                    String[] payCodeOut = new String[1];
                    paymentId = createAutoDuePayment(con, r.getSupplierId(), r.getCollectionDate(), payCodeOut);
                    r.setPaymentId(paymentId);
                    r.setPaymentCode(payCodeOut[0]);
                    r.setPaymentStatus("Due");
                }

                int batchId = r.getCollectorId() > 0 ? batchDao.findOrCreate(con, r.getCollectorId(), r.getCollectionDate()) : 0;
                try (PreparedStatement ps = con.prepareStatement(sql)) {
                    ps.setString(1, r.getCode());
                    ps.setDate(2, r.getCollectionDate());
                    ps.setInt(3, r.getSupplierId());
                    setNullableInt(ps, 4, r.getCollectorId());
                    setNullableInt(ps, 5, paymentId);
                    setNullableInt(ps, 6, r.getWeatherId());
                    setNullableInt(ps, 7, batchId);
                    ps.setDouble(8, r.getGrossWeight());
                    ps.setDouble(9, r.getBagWeight());
                    ps.setDouble(10, r.getPricePerKg());
                    ps.setDouble(11, r.getLeafWeight());
                    ps.setDouble(12, r.getMoistPercent());
                    ps.setDouble(13, r.getDeductionWeight());
                    ps.setDouble(14, r.getNetWeight());
                    ps.setDouble(15, r.getAmountToPay());
                    if (ps.executeUpdate() == 0) {
                        con.rollback();
                        return fail("Could not add record " + r.getCode() + ".");
                    }
                }
                if (batchId > 0) batchDao.recalcTotal(con, batchId);
                con.commit();
                r.setBatchId(batchId);
                return true;
            } catch (SQLException | RuntimeException e) {
                DBConnection.rollbackQuietly(con);
                throw e;
            }
        } catch (SQLException | RuntimeException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not add collection record."));
        }
    }

    /**
     * Updates a record, then recalculates its batch totals (same transaction). If the record has no batch yet
     * or its collection date changed, it is attached to its collector's batch for that date and both old and new
     * batch totals are recalculated. Blocks changes if the existing or target payment is already Received.
     */
    public boolean update(CollectionRecord r) {
        lastError = "";
        if (r == null || r.getCode() == null || r.getCode().trim().isEmpty()) {
            return fail("Collection record details are required.");
        }
        String sql = "UPDATE collection_record SET collection_date=?, supplier_id=?, collector_id=?, payment_id=?, weather_id=?, batch_id=?, " +
                     "gross_weight=?, bag_weight=?, price_per_kg=?, leaf_weight=?, moist_percent=?, deduction_weight=?, net_weight=?, amount_to_pay=? " +
                     "WHERE record_code=?";
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                int oldBatchId = 0, oldCollectorId = 0, oldPaymentId = 0;
                Date oldDate = null;
                try (PreparedStatement ps = con.prepareStatement(
                        "SELECT batch_id, collector_id, collection_date, payment_id FROM collection_record WHERE record_code=?")) {
                    ps.setString(1, r.getCode());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            con.rollback();
                            return fail("Record " + r.getCode() + " was not found.");
                        }
                        oldBatchId = rs.getInt(1);
                        oldCollectorId = rs.getInt(2);
                        oldDate = rs.getDate(3);
                        oldPaymentId = rs.getInt(4);
                    }
                }
                if (isPaymentReceived(con, oldPaymentId)) {
                    con.rollback();
                    return fail("Record " + r.getCode() + " belongs to a Received (paid) payment, so it can no longer be changed.");
                }
                int paymentId = r.getPaymentId();
                if (paymentId <= 0) {
                    if (oldPaymentId > 0) {
                        paymentId = oldPaymentId;
                    } else {
                        String[] payCodeOut = new String[1];
                        Date payDate = r.getCollectionDate() != null ? r.getCollectionDate() : oldDate;
                        paymentId = createAutoDuePayment(con, r.getSupplierId(), payDate, payCodeOut);
                        r.setPaymentCode(payCodeOut[0]);
                        r.setPaymentStatus("Due");
                    }
                    r.setPaymentId(paymentId);
                } else if (paymentId != oldPaymentId && isPaymentReceived(con, paymentId)) {
                    con.rollback();
                    return fail("The selected payment is already Received (paid out), so the record cannot be moved to it.");
                }

                int collectorId = oldCollectorId > 0 ? oldCollectorId : r.getCollectorId();
                Date date = r.getCollectionDate() != null ? r.getCollectionDate() : oldDate;
                int batchId = oldBatchId;
                boolean needBatch = collectorId > 0 && date != null && (oldBatchId == 0 || !date.equals(oldDate) || oldCollectorId != collectorId);
                if (needBatch) batchId = batchDao.findOrCreate(con, collectorId, date);

                try (PreparedStatement ps = con.prepareStatement(sql)) {
                    ps.setDate(1, date);
                    ps.setInt(2, r.getSupplierId());
                    setNullableInt(ps, 3, collectorId);
                    setNullableInt(ps, 4, paymentId);
                    setNullableInt(ps, 5, r.getWeatherId());
                    setNullableInt(ps, 6, batchId);
                    ps.setDouble(7, r.getGrossWeight());
                    ps.setDouble(8, r.getBagWeight());
                    ps.setDouble(9, r.getPricePerKg());
                    ps.setDouble(10, r.getLeafWeight());
                    ps.setDouble(11, r.getMoistPercent());
                    ps.setDouble(12, r.getDeductionWeight());
                    ps.setDouble(13, r.getNetWeight());
                    ps.setDouble(14, r.getAmountToPay());
                    ps.setString(15, r.getCode());
                    if (ps.executeUpdate() == 0) {
                        con.rollback();
                        return fail("Record " + r.getCode() + " was not found.");
                    }
                }
                if (batchId > 0) batchDao.recalcTotal(con, batchId);
                if (oldBatchId > 0 && oldBatchId != batchId) batchDao.recalcTotal(con, oldBatchId);
                con.commit();
                r.setBatchId(batchId);
                return true;
            } catch (SQLException | RuntimeException e) {
                DBConnection.rollbackQuietly(con);
                throw e;
            }
        } catch (SQLException | RuntimeException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not update collection record."));
        }
    }

    /** Deletes a record (unless under a Received payment), cleans up any now-empty Due payment, and recalculates batch totals. */
    public boolean delete(String code) {
        lastError = "";
        if (code == null || code.trim().isEmpty()) return fail("Record code is required.");
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                int batchId = 0, paymentId = 0;
                try (PreparedStatement ps = con.prepareStatement(
                        "SELECT batch_id, payment_id FROM collection_record WHERE record_code = ?")) {
                    ps.setString(1, code);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            con.rollback();
                            return fail("Record " + code + " was not found.");
                        }
                        batchId = rs.getInt(1);
                        paymentId = rs.getInt(2);
                    }
                }
                if (isPaymentReceived(con, paymentId)) {
                    con.rollback();
                    return fail("Record " + code + " belongs to a Received (paid) payment, so it cannot be deleted.");
                }
                try (PreparedStatement ps = con.prepareStatement("DELETE FROM collection_record WHERE record_code = ?")) {
                    ps.setString(1, code);
                    if (ps.executeUpdate() == 0) {
                        con.rollback();
                        return fail("Record " + code + " was not found.");
                    }
                }
                if (paymentId > 0) {
                    boolean hasRemaining = true;
                    try (PreparedStatement chk = con.prepareStatement("SELECT COUNT(*) FROM collection_record WHERE payment_id = ?")) {
                        chk.setInt(1, paymentId);
                        try (ResultSet rs = chk.executeQuery()) {
                            hasRemaining = rs.next() && rs.getInt(1) > 0;
                        }
                    }
                    if (!hasRemaining) {
                        try (PreparedStatement delPay = con.prepareStatement(
                                "DELETE FROM payment WHERE payment_id = ? AND LOWER(status) = 'due'")) {
                            delPay.setInt(1, paymentId);
                            delPay.executeUpdate();
                        }
                    }
                }
                if (batchId > 0) batchDao.recalcTotal(con, batchId);
                con.commit();
                return true;
            } catch (SQLException | RuntimeException e) {
                DBConnection.rollbackQuietly(con);
                throw e;
            }
        } catch (SQLException | RuntimeException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not delete collection record."));
        }
    }

    private boolean isPaymentReceived(Connection con, int paymentId) throws SQLException {
        if (paymentId <= 0) return false;
        try (PreparedStatement ps = con.prepareStatement("SELECT status FROM payment WHERE payment_id = ?")) {
            ps.setInt(1, paymentId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && "Received".equalsIgnoreCase(rs.getString(1));
            }
        }
    }
}
