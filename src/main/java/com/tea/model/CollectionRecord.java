package com.tea.model;
import java.sql.Date;

public class CollectionRecord {
    private int id;
    private String code;
    private Date collectionDate;
    private int supplierId;
    private int collectorId;   // 0 = none
    private int paymentId;     // 0 = none
    private int weatherId;     // 0 = none
    private int batchId;       // 0 = none (set automatically by the DAO)
    private double grossWeight;
    private double bagWeight = com.tea.util.TeaCalc.BAG_WEIGHT;
    private double pricePerKg;
    private double leafWeight;
    private double moistPercent;
    private double deductionWeight;
    private double netWeight;
    private double amountToPay;
    private String paymentCode = "-";   // filled by the DAO for display
    private String paymentStatus = "-";
    private String weatherCode = "-";

    public CollectionRecord() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public Date getCollectionDate() { return collectionDate; }
    public void setCollectionDate(Date d) { this.collectionDate = d; }
    public int getSupplierId() { return supplierId; }
    public void setSupplierId(int v) { this.supplierId = v; }
    public int getCollectorId() { return collectorId; }
    public void setCollectorId(int v) { this.collectorId = v; }
    public int getPaymentId() { return paymentId; }
    public void setPaymentId(int v) { this.paymentId = v; }
    public int getWeatherId() { return weatherId; }
    public void setWeatherId(int v) { this.weatherId = v; }
    public int getBatchId() { return batchId; }
    public void setBatchId(int v) { this.batchId = v; }
    public double getGrossWeight() { return grossWeight; }
    public void setGrossWeight(double v) { this.grossWeight = v; }
    public double getBagWeight() { return bagWeight; }
    public void setBagWeight(double v) { this.bagWeight = v; }
    public double getPricePerKg() { return pricePerKg; }
    public void setPricePerKg(double v) { this.pricePerKg = v; }
    public double getLeafWeight() { return leafWeight; }
    public void setLeafWeight(double v) { this.leafWeight = v; }
    public double getMoistPercent() { return moistPercent; }
    public void setMoistPercent(double v) { this.moistPercent = v; }
    public double getDeductionWeight() { return deductionWeight; }
    public void setDeductionWeight(double v) { this.deductionWeight = v; }
    public double getNetWeight() { return netWeight; }
    public void setNetWeight(double v) { this.netWeight = v; }
    public String getPaymentCode() { return paymentCode; }
    public void setPaymentCode(String v) { this.paymentCode = v; }
    public String getPaymentStatus() { return paymentStatus; }
    public void setPaymentStatus(String v) { this.paymentStatus = v; }
    public String getWeatherCode() { return weatherCode; }
    public void setWeatherCode(String v) { this.weatherCode = v; }
    public double getAmountToPay() { return amountToPay; }
    public void setAmountToPay(double v) { this.amountToPay = v; }
}
