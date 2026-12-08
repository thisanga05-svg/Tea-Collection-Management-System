package com.tea.dao;

import com.tea.db.DBConnection;
import com.tea.model.WeatherLog;
import com.tea.util.CodeGenerator;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class WeatherLogDAO {
    private static final String COLS = "weather_id, weather_code, log_date, temperature, humidity, moist_percent, weather_condition";
    private String lastError = "";

    public String getLastError() { return lastError; }

    private boolean fail(String msg) {
        lastError = msg == null || msg.trim().isEmpty() ? "Database operation failed." : msg;
        DBConnection.lastError = lastError;
        return false;
    }

    private WeatherLog map(ResultSet rs) throws SQLException {
        return new WeatherLog(
            rs.getInt("weather_id"), rs.getString("weather_code"), rs.getDate("log_date"),
            rs.getDouble("temperature"), rs.getDouble("humidity"),
            rs.getDouble("moist_percent"), rs.getString("weather_condition"));
    }

    public String nextCode() {
        return CodeGenerator.next("weather_log", "weather_code", "W");
    }

    public List<WeatherLog> getAll() {
        List<WeatherLog> list = new ArrayList<>();
        String sql = "SELECT " + COLS + " FROM weather_log ORDER BY weather_id";
        try (Connection con = DBConnection.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) list.add(map(rs));
        } catch (SQLException e) {
            DBConnection.lastError = DBConnection.safeMessage(e, "Failed to load weather logs.");
            e.printStackTrace();
        }
        return list;
    }

    public WeatherLog getByCode(String code) {
        if (code == null || code.trim().isEmpty()) return null;
        String sql = "SELECT " + COLS + " FROM weather_log WHERE weather_code = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, code);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return map(rs);
            }
        } catch (SQLException e) {
            DBConnection.lastError = DBConnection.safeMessage(e, "Failed to load weather log.");
            e.printStackTrace();
        }
        return null;
    }

    public boolean add(WeatherLog w) {
        lastError = "";
        if (w == null || w.getLogDate() == null || w.getCode() == null || w.getCondition() == null) {
            return fail("Weather log code, date, and condition are required.");
        }
        String sql = "INSERT INTO weather_log (weather_code, log_date, temperature, humidity, moist_percent, weather_condition) VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, w.getCode());
            ps.setDate(2, w.getLogDate());
            ps.setDouble(3, w.getTemperature());
            ps.setDouble(4, w.getHumidity());
            ps.setDouble(5, w.getMoistPercent());
            ps.setString(6, w.getCondition());
            if (ps.executeUpdate() > 0) return true;
            return fail("Could not add weather log " + w.getCode() + ".");
        } catch (SQLException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not add weather log."));
        }
    }

    /**
     * Updates a weather log. Collection records that use it take their moisture % from it, so when moisture %
     * changes, any linked collection records and batch totals are recalculated in the SAME transaction.
     * Changing humidity/moisture % is blocked if any linked record belongs to an already-Received payment.
     */
    public boolean update(WeatherLog w) {
        lastError = "";
        if (w == null || w.getLogDate() == null || w.getCode() == null || w.getCondition() == null) {
            return fail("Weather log code, date, and condition are required.");
        }
        String sql = "UPDATE weather_log SET log_date=?, temperature=?, humidity=?, moist_percent=?, weather_condition=? WHERE weather_code=?";
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                int weatherId = 0;
                double oldMoist = 0;
                try (PreparedStatement ps = con.prepareStatement("SELECT weather_id, moist_percent FROM weather_log WHERE weather_code=?")) {
                    ps.setString(1, w.getCode());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) { weatherId = rs.getInt(1); oldMoist = rs.getDouble(2); }
                    }
                }
                if (weatherId == 0) {
                    con.rollback();
                    return fail("Weather log " + w.getCode() + " was not found.");
                }
                boolean moistChanged = Double.compare(oldMoist, w.getMoistPercent()) != 0;
                if (moistChanged) {
                    try (PreparedStatement ps = con.prepareStatement(
                            "SELECT COUNT(*) FROM collection_record r JOIN payment p ON p.payment_id = r.payment_id " +
                            "WHERE r.weather_id = ? AND LOWER(p.status) = 'received'")) {
                        ps.setInt(1, weatherId);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next() && rs.getInt(1) > 0) {
                                con.rollback();
                                return fail("Cannot change humidity for " + w.getCode() + ": " + rs.getInt(1) +
                                    " linked collection record(s) belong to a Received (paid) payment.");
                            }
                        }
                    }
                }
                try (PreparedStatement ps = con.prepareStatement(sql)) {
                    ps.setDate(1, w.getLogDate());
                    ps.setDouble(2, w.getTemperature());
                    ps.setDouble(3, w.getHumidity());
                    ps.setDouble(4, w.getMoistPercent());
                    ps.setString(5, w.getCondition());
                    ps.setString(6, w.getCode());
                    if (ps.executeUpdate() == 0) {
                        con.rollback();
                        return fail("Weather log " + w.getCode() + " was not found.");
                    }
                }
                if (moistChanged) {
                    List<Integer> batches = new ArrayList<>();
                    try (PreparedStatement ps = con.prepareStatement(
                            "SELECT DISTINCT batch_id FROM collection_record WHERE weather_id=? AND batch_id IS NOT NULL")) {
                        ps.setInt(1, weatherId);
                        try (ResultSet rs = ps.executeQuery()) { while (rs.next()) batches.add(rs.getInt(1)); }
                    }
                    // MySQL applies the SET list left to right, so each column below sees the one before it.
                    try (PreparedStatement ps = con.prepareStatement(
                            "UPDATE collection_record SET moist_percent = ?, " +
                            "deduction_weight = ROUND(leaf_weight * ? / 100, 2), " +
                            "net_weight = ROUND(leaf_weight - deduction_weight, 2), " +
                            "amount_to_pay = ROUND(net_weight * price_per_kg, 2) WHERE weather_id = ?")) {
                        ps.setDouble(1, w.getMoistPercent());
                        ps.setDouble(2, w.getMoistPercent());
                        ps.setInt(3, weatherId);
                        ps.executeUpdate();
                    }
                    TeaBatchDAO teaDao = new TeaBatchDAO();
                    for (int b : batches) teaDao.recalcTotal(con, b);
                }
                con.commit();
                return true;
            } catch (SQLException | RuntimeException e) {
                DBConnection.rollbackQuietly(con);
                throw e;
            }
        } catch (SQLException | RuntimeException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not update weather log."));
        }
    }

    /** Deletes a weather log only when no collection records reference it. */
    public boolean delete(String code) {
        lastError = "";
        if (code == null || code.trim().isEmpty()) return fail("Weather code is required.");
        try (Connection con = DBConnection.getConnection()) {
            int weatherId = 0;
            try (PreparedStatement ps = con.prepareStatement("SELECT weather_id FROM weather_log WHERE weather_code = ?")) {
                ps.setString(1, code);
                try (ResultSet rs = ps.executeQuery()) { if (rs.next()) weatherId = rs.getInt(1); }
            }
            if (weatherId == 0) return fail("Weather log " + code + " was not found.");
            try (PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM collection_record WHERE weather_id = ?")) {
                ps.setInt(1, weatherId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next() && rs.getInt(1) > 0)
                        return fail("Weather log " + code + " still has " + rs.getInt(1) + " collection record(s) linked to it, so it cannot be deleted.");
                }
            }
            try (PreparedStatement ps = con.prepareStatement("DELETE FROM weather_log WHERE weather_id = ?")) {
                ps.setInt(1, weatherId);
                if (ps.executeUpdate() > 0) return true;
                return fail("Weather log " + code + " was not found.");
            }
        } catch (SQLException e) {
            e.printStackTrace();
            return fail(DBConnection.safeMessage(e, "Could not delete weather log."));
        }
    }
}
