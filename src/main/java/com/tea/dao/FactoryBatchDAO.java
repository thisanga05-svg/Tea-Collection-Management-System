package com.tea.dao;

import com.tea.db.DBConnection;
import com.tea.model.FactoryBatch;
import com.tea.util.TeaCalc;
import com.tea.util.Validator;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class FactoryBatchDAO {
    private String lastError = "";

    public String getLastError() { return lastError; }

    private boolean fail(String msg) {
        lastError = msg == null || msg.trim().isEmpty() ? "Database operation failed." : msg;
        DBConnection.lastError = lastError;
        return false;
    }

    private List<Integer> loadBatchIds(Connection con, int factoryBatchId) throws SQLException {
        List<Integer> ids = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement(
                "SELECT batch_id FROM tea_batch WHERE factory_batch_id = ? ORDER BY batch_id")) {
            ps.setInt(1, factoryBatchId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) ids.add(rs.getInt(1));
            }
        }
        return ids;
    }

    private FactoryBatch map(Connection con, ResultSet rs) throws SQLException {
        int id = rs.getInt("factory_batch_id");
        return new FactoryBatch(
            id,
            rs.getDate("dispatch_date"),
            rs.getDouble("total_weight"),
            rs.getDouble("capacity"),
            rs.getString("factory_name"),
            loadBatchIds(con, id)
        );
    }

    public List<FactoryBatch> getAll() {
        return getByDate(null, 0);
    }

    public FactoryBatch getById(int id) {
        String sql = "SELECT * FROM factory_batch WHERE factory_batch_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return map(con, rs);
            }
        } catch (SQLException e) {
            DBConnection.lastError = DBConnection.safeMessage(e, "Failed to load factory batch.");
            e.printStackTrace();
        }
        return null;
    }

    /** Validates capacity, date ordering, and exclusivity for all selected tea batches, returning their summed weight. */
    private double validateAndSum(Connection con, FactoryBatch fb, int existingFactoryId, Set<Integer> cleanIds)
            throws SQLException, IllegalArgumentException {
        if (!Double.isFinite(fb.getCapacity()) || fb.getCapacity() <= 0) {
            throw new IllegalArgumentException("Factory batch capacity must be greater than 0.");
        }
        for (Integer id : fb.getBatchIds()) {
            if (id != null && id > 0) cleanIds.add(id);
        }
        if (cleanIds.isEmpty()) {
            throw new IllegalArgumentException("Select at least one tea batch for this factory batch.");
        }
        double sum = 0.0;
        String q = "SELECT batch_date, total_weight, factory_batch_id FROM tea_batch WHERE batch_id = ? FOR UPDATE";
        try (PreparedStatement ps = con.prepareStatement(q)) {
            for (int batchId : cleanIds) {
                ps.setInt(1, batchId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException(String.format("Tea batch B%03d was not found.", batchId));
                    }
                    Date batchDate = rs.getDate(1);
                    double w = rs.getDouble(2);
                    int assigned = rs.getInt(3);
                    if (assigned > 0 && assigned != existingFactoryId) {
                        throw new IllegalArgumentException(
                            String.format("Tea batch B%03d is already assigned to factory batch F%03d.", batchId, assigned));
                    }
                    if (batchDate != null && fb.getDispatchDate().before(batchDate)) {
                        throw new IllegalArgumentException(
                            String.format("Dispatch date (%s) cannot be earlier than tea batch B%03d date (%s).",
                                fb.getDispatchDate(), batchId, batchDate));
                    }
                    sum += w;
                }
            }
        }
        sum = TeaCalc.round2(sum);
        if (sum > fb.getCapacity() + 0.0001) {
            throw new IllegalArgumentException(
                String.format("Total weight (%.2f kg) exceeds factory batch capacity (%.2f kg).", sum, fb.getCapacity()));
        }
        return sum;
    }

    public boolean add(FactoryBatch fb) {
        lastError = "";
        if (fb == null || fb.getDispatchDate() == null) {
            return fail("Dispatch date and factory name are required.");
        }
        if (fb.getDispatchDate().toLocalDate().isAfter(LocalDate.now())) {
            return fail("Dispatch date cannot be in the future (after " + LocalDate.now() + ").");
        }
        String nameErr = Validator.text(fb.getFactoryName(), "Factory name", Validator.FACTORY_MAX);
        if (nameErr != null) return fail(nameErr);
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                Set<Integer> cleanIds = new LinkedHashSet<>();
                double totalWeight = validateAndSum(con, fb, 0, cleanIds);
                int newId;
                String sql = "INSERT INTO factory_batch (dispatch_date, total_weight, capacity, factory_name) VALUES (?, ?, ?, ?)";
                try (PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setDate(1, fb.getDispatchDate());
                    ps.setDouble(2, totalWeight);
                    ps.setDouble(3, TeaCalc.round2(fb.getCapacity()));
                    ps.setString(4, fb.getFactoryName().trim());
                    if (ps.executeUpdate() == 0) {
                        con.rollback();
                        return fail("Could not add factory batch.");
                    }
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) {
                            con.rollback();
                            return fail("Could not read new factory batch ID.");
                        }
                        newId = keys.getInt(1);
                    }
                }
                try (PreparedStatement link = con.prepareStatement("UPDATE tea_batch SET factory_batch_id = ? WHERE batch_id = ?")) {
                    for (int batchId : cleanIds) {
                        link.setInt(1, newId);
                        link.setInt(2, batchId);
                        link.executeUpdate();
                    }
                }
                con.commit();
                return true;
            } catch (IllegalArgumentException ex) {
                DBConnection.rollbackQuietly(con);
                return fail(ex.getMessage());
            } catch (SQLException | RuntimeException e) {
                DBConnection.rollbackQuietly(con);
                throw e;
            }
        } catch (SQLException | RuntimeException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not add factory batch."));
        }
    }

    public boolean update(FactoryBatch fb) {
        lastError = "";
        if (fb == null || fb.getFactoryBatchId() <= 0 || fb.getDispatchDate() == null) {
            return fail("Factory batch ID, dispatch date, and factory name are required.");
        }
        if (fb.getDispatchDate().toLocalDate().isAfter(LocalDate.now())) {
            return fail("Dispatch date cannot be in the future (after " + LocalDate.now() + ").");
        }
        String nameErr = Validator.text(fb.getFactoryName(), "Factory name", Validator.FACTORY_MAX);
        if (nameErr != null) return fail(nameErr);
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                try (PreparedStatement chk = con.prepareStatement("SELECT 1 FROM factory_batch WHERE factory_batch_id = ?")) {
                    chk.setInt(1, fb.getFactoryBatchId());
                    try (ResultSet rs = chk.executeQuery()) {
                        if (!rs.next()) {
                            con.rollback();
                            return fail(String.format("Factory batch F%03d was not found.", fb.getFactoryBatchId()));
                        }
                    }
                }
                Set<Integer> cleanIds = new LinkedHashSet<>();
                double totalWeight = validateAndSum(con, fb, fb.getFactoryBatchId(), cleanIds);

                try (PreparedStatement clear = con.prepareStatement("UPDATE tea_batch SET factory_batch_id = NULL WHERE factory_batch_id = ?")) {
                    clear.setInt(1, fb.getFactoryBatchId());
                    clear.executeUpdate();
                }
                try (PreparedStatement link = con.prepareStatement("UPDATE tea_batch SET factory_batch_id = ? WHERE batch_id = ?")) {
                    for (int batchId : cleanIds) {
                        link.setInt(1, fb.getFactoryBatchId());
                        link.setInt(2, batchId);
                        link.executeUpdate();
                    }
                }
                String sql = "UPDATE factory_batch SET dispatch_date=?, total_weight=?, capacity=?, factory_name=? WHERE factory_batch_id=?";
                try (PreparedStatement ps = con.prepareStatement(sql)) {
                    ps.setDate(1, fb.getDispatchDate());
                    ps.setDouble(2, totalWeight);
                    ps.setDouble(3, TeaCalc.round2(fb.getCapacity()));
                    ps.setString(4, fb.getFactoryName().trim());
                    ps.setInt(5, fb.getFactoryBatchId());
                    ps.executeUpdate();
                }
                con.commit();
                return true;
            } catch (IllegalArgumentException ex) {
                DBConnection.rollbackQuietly(con);
                return fail(ex.getMessage());
            } catch (SQLException | RuntimeException e) {
                DBConnection.rollbackQuietly(con);
                throw e;
            }
        } catch (SQLException | RuntimeException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not update factory batch."));
        }
    }

    public boolean delete(int id) {
        lastError = "";
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                try (PreparedStatement unlink = con.prepareStatement("UPDATE tea_batch SET factory_batch_id = NULL WHERE factory_batch_id = ?")) {
                    unlink.setInt(1, id);
                    unlink.executeUpdate();
                }
                try (PreparedStatement ps = con.prepareStatement("DELETE FROM factory_batch WHERE factory_batch_id = ?")) {
                    ps.setInt(1, id);
                    if (ps.executeUpdate() == 0) {
                        con.rollback();
                        return fail(String.format("Factory batch F%03d was not found.", id));
                    }
                }
                con.commit();
                return true;
            } catch (SQLException | RuntimeException e) {
                DBConnection.rollbackQuietly(con);
                throw e;
            }
        } catch (SQLException | RuntimeException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not delete factory batch."));
        }
    }

    /**
     * Recalculates a factory batch's total_weight from all tea batches assigned to it and enforces capacity.
     * Runs on the caller's connection so it is part of the caller's transaction.
     */
    public void syncTotalByFactoryId(Connection con, int factoryBatchId) throws SQLException {
        double capacity = 0.0;
        try (PreparedStatement ps = con.prepareStatement("SELECT capacity FROM factory_batch WHERE factory_batch_id = ?")) {
            ps.setInt(1, factoryBatchId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return;
                capacity = rs.getDouble(1);
            }
        }
        double total = 0.0;
        try (PreparedStatement ps = con.prepareStatement(
                "SELECT ROUND(COALESCE(SUM(total_weight), 0), 2) FROM tea_batch WHERE factory_batch_id = ?")) {
            ps.setInt(1, factoryBatchId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) total = rs.getDouble(1);
            }
        }
        if (capacity > 0 && total > capacity + 0.0001) {
            throw new SQLException(String.format(
                "This change brings factory batch F%03d to %.2f kg, exceeding its capacity of %.2f kg.",
                factoryBatchId, total, capacity));
        }
        try (PreparedStatement ps = con.prepareStatement("UPDATE factory_batch SET total_weight = ? WHERE factory_batch_id = ?")) {
            ps.setDouble(1, total);
            ps.setInt(2, factoryBatchId);
            ps.executeUpdate();
        }
    }

    /** Factory batches dispatched on one date (null = every date). */
    public List<FactoryBatch> getByDate(Date date) {
        return getByDate(date, 0);
    }

    /** Same, but only factory batches containing at least one of the collector's tea batches when collectorId > 0. */
    public List<FactoryBatch> getByDate(Date date, int collectorId) {
        List<FactoryBatch> list = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT DISTINCT f.* FROM factory_batch f");
        if (collectorId > 0) sql.append(" JOIN tea_batch t ON t.factory_batch_id = f.factory_batch_id AND t.collector_id = ?");
        sql.append(" WHERE 1=1");
        if (date != null) sql.append(" AND f.dispatch_date = ?");
        sql.append(" ORDER BY f.factory_batch_id");
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql.toString())) {
            int i = 1;
            if (collectorId > 0) ps.setInt(i++, collectorId);
            if (date != null) ps.setDate(i, date);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(con, rs));
            }
        } catch (SQLException e) {
            DBConnection.lastError = e.getMessage();
            e.printStackTrace();
        }
        return list;
    }
}
