package com.tea.model;
import java.sql.Date;

public class WeatherLog {
    private int id;
    private String code;
    private Date logDate;
    private double temperature;
    private double humidity;
    private double moistPercent;
    private String condition;

    public WeatherLog(int id, String code, Date logDate, double temperature, double humidity, double moistPercent, String condition) {
        this.id = id;
        this.code = code;
        this.logDate = logDate;
        this.temperature = temperature;
        this.humidity = humidity;
        this.moistPercent = moistPercent;
        this.condition = condition;
    }
    public int getId() { return id; }
    public String getCode() { return code; }
    public Date getLogDate() { return logDate; }
    public double getTemperature() { return temperature; }
    public double getHumidity() { return humidity; }
    public double getMoistPercent() { return moistPercent; }
    public String getCondition() { return condition; }

    @Override
    public String toString() { return code + " - " + logDate; }
}
