package com.tea.dao;

import com.tea.db.DBConnection;
import com.tea.model.TeaBatch;
import com.tea.util.Validator;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class TeaBatchDAO {
    private String lastError = "";

    /** Reason for the last failed add/delete/update (friendly text), also copied to DBConnection.lastError. */
    public String getLastError() { return lastError; }

    private boolean fail(String msg) {
        lastError = msg == null || msg.trim().isEmpty() ? "Database operation failed." : msg;
        DBConnection.lastError = lastError;
        return false;
    }
    /** Grade given to a batch the system creates automatically; the admin can change it later. */
    public static final String DEFAULT_GRADE = "Pending";

    /**
     * Returns the collector's tea batch for that date, creating an empty one (weight 0) if none exists yet.
     * Runs on the caller's connection so it is part of the caller's transaction.
     */
    public int findOrCreate(Connection con, int collectorId, Date date) throws SQLException {
        if (con == null || collectorId <= 0 || date == null) {
            throw new SQLException("Collector and date are required to link a tea batch.");
        }
        String select = "SELECT batch_id FROM tea_batch WHERE collector_id = ? AND batch_date = ? ORDER BY batch_id LIMIT 1";
        try (PreparedStatement ps = con.prepareStatement(select)) {
            ps.setInt(1, collectorId);
            ps.setDate(2, date);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        }
        String insert = "INSERT INTO tea_batch (batch_date, total_weight, quality_grade, collector_id) VALUES (?, 0, ?, ?)";
        try (PreparedStatement ps = con.prepareStatement(insert, Statement.RETURN_GENERATED_KEYS)) {
            ps.setDate(1, date);
            ps.setString(2, DEFAULT_GRADE);
            ps.setInt(3, collectorId);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) return keys.getInt(1);
            }
        } catch (SQLException e) {
            if ("23000".equals(e.getSQLState()) || e.getErrorCode() == 1062) {
                try (PreparedStatement ps = con.prepareStatement(select)) {
                    ps.setInt(1, collectorId);
                    ps.setDate(2, date);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) return rs.getInt(1);
                    }
                }
            }
            throw e;
        }
        throw new SQLException("Could not create a tea batch for collector " + collectorId + " on " + date);
    }

    /**
     * Tea batch total = sum of the net weights of its collection records, then the linked factory
     * batch total is updated from it. Runs on the caller's connection (same transaction).
     */
    public void recalcTotal(Connection con, int batchId) throws SQLException {
        String sql = "UPDATE tea_batch SET total_weight = " +
                     "(SELECT ROUND(COALESCE(SUM(net_weight), 0), 2) FROM collection_record WHERE batch_id = ?) WHERE batch_id = ?";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, batchId);
            ps.setInt(2, batchId);
            ps.executeUpdate();
        }
        int factoryBatchId = 0;
        try (PreparedStatement ps = con.prepareStatement("SELECT factory_batch_id FROM tea_batch WHERE batch_id = ?")) {
            ps.setInt(1, batchId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) factoryBatchId = rs.getInt(1);
            }
        }
        if (factoryBatchId > 0) {
            new FactoryBatchDAO().syncTotalByFactoryId(con, factoryBatchId);
        }
    }

    public List<TeaBatch> getAll() {
        List<TeaBatch> list = new ArrayList<>();
        String sql = "SELECT * FROM tea_batch ORDER BY batch_id";
        try (Connection con = DBConnection.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                list.add(map(rs));
            }
        } catch (SQLException e) {
            DBConnection.lastError = e.getMessage();
            e.printStackTrace();
        }
        return list;
    }

    private TeaBatch map(ResultSet rs) throws SQLException {
        return new TeaBatch(
            rs.getInt("batch_id"),
            rs.getDate("batch_date"),
            rs.getDouble("total_weight"),
            rs.getString("quality_grade"),
            rs.getInt("collector_id"),
            rs.getInt("factory_batch_id")
        );
    }

    /** One tea batch per collector per date: a second one would stay at 0 kg because records go to the first. */
    public boolean add(TeaBatch b) {
        lastError = "";
        if (b == null || b.getBatchDate() == null) {
            return fail("Tea batch date and quality grade are required.");
        }
        String gradeErr = Validator.text(b.getQualityGrade(), "Quality grade", Validator.GRADE_MAX);
        if (gradeErr != null) return fail(gradeErr);
        if (b.getCollectorId() <= 0) {
            return fail("Please select a valid collector.");
        }
        try (Connection con = DBConnection.getConnection()) {
            try (PreparedStatement chkCol = con.prepareStatement("SELECT 1 FROM collector WHERE collector_id = ?")) {
                chkCol.setInt(1, b.getCollectorId());
                try (ResultSet rs = chkCol.executeQuery()) {
                    if (!rs.next()) return fail("Selected collector no longer exists. Please refresh and select a valid collector.");
                }
            }
            try (PreparedStatement ps = con.prepareStatement("SELECT batch_id FROM tea_batch WHERE collector_id = ? AND batch_date = ?")) {
                ps.setInt(1, b.getCollectorId());
                ps.setDate(2, b.getBatchDate());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return fail(String.format("This collector already has tea batch B%03d on %s.", rs.getInt(1), b.getBatchDate()));
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Failed to verify collector and existing tea batches."));
        }
        String sql = "INSERT INTO tea_batch (batch_date, total_weight, quality_grade, collector_id) VALUES (?, ?, ?, ?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setDate(1, b.getBatchDate());
            ps.setDouble(2, b.getTotalWeight());
            ps.setString(3, b.getQualityGrade().trim());
            ps.setInt(4, b.getCollectorId());
            if (ps.executeUpdate() > 0) return true;
            return fail("Could not add tea batch.");
        } catch (SQLException e) {
            e.printStackTrace();
            if ("23000".equals(e.getSQLState()) || e.getErrorCode() == 1062) {
                return fail("This collector already has a tea batch on " + b.getBatchDate() + ".");
            }
            return fail(DBConnection.safeMessage(e, "Could not add tea batch."));
        }
    }

    /** Lets the admin replace the automatic "Pending" grade. */
    public boolean updateGrade(int batchId, String grade) {
        lastError = "";
        String gradeErr = Validator.text(grade, "Quality grade", Validator.GRADE_MAX);
        if (gradeErr != null) return fail(gradeErr);
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("UPDATE tea_batch SET quality_grade = ? WHERE batch_id = ?")) {
            ps.setString(1, grade.trim());
            ps.setInt(2, batchId);
            if (ps.executeUpdate() > 0) return true;
            return fail(String.format("Tea batch B%03d was not found.", batchId));
        } catch (SQLException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not update tea batch grade."));
        }
    }

    /**
     * Deletes a tea batch only when nothing depends on it. Deleting a batch that still has collection records or
     * factory batches would detach them (batch_id = NULL) and leave stale weights behind.
     */
    public boolean delete(int batchId) {
        lastError = "";
        try (Connection con = DBConnection.getConnection()) {
            try (PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM collection_record WHERE batch_id = ?")) {
                ps.setInt(1, batchId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next() && rs.getInt(1) > 0)
                        return fail("This tea batch still has " + rs.getInt(1) + " collection records linked to it, so it cannot be deleted.");
                }
            }
            try (PreparedStatement ps = con.prepareStatement("SELECT factory_batch_id FROM tea_batch WHERE batch_id = ?")) {
                ps.setInt(1, batchId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return fail(String.format("Tea batch B%03d was not found.", batchId));
                    int fbId = rs.getInt(1);
                    if (fbId > 0) {
                        return fail(String.format("This tea batch is assigned to factory batch F%03d, so it cannot be deleted.", fbId));
                    }
                }
            }
            try (PreparedStatement ps = con.prepareStatement("DELETE FROM tea_batch WHERE batch_id=?")) {
                ps.setInt(1, batchId);
                if (ps.executeUpdate() > 0) return true;
                return fail(String.format("Tea batch B%03d was not found.", batchId));
            }
        } catch (SQLException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not delete tea batch."));
        }
    }

    /** Tea batches for one date (null = every date). */
    public List<TeaBatch> getByDate(Date date) {
        return getByDate(date, 0);
    }

    /** Same, but only one collector's batches when collectorId > 0 (a collector must not see other collectors' batches). */
    public List<TeaBatch> getByDate(Date date, int collectorId) {
        List<TeaBatch> list = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT * FROM tea_batch WHERE 1=1");
        if (date != null) sql.append(" AND batch_date = ?");
        if (collectorId > 0) sql.append(" AND collector_id = ?");
        sql.append(" ORDER BY batch_id");
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql.toString())) {
            int i = 1;
            if (date != null) ps.setDate(i++, date);
            if (collectorId > 0) ps.setInt(i, collectorId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(rs));
            }
        } catch (SQLException e) {
            DBConnection.lastError = e.getMessage();
            e.printStackTrace();
        }
        return list;
    }
}
