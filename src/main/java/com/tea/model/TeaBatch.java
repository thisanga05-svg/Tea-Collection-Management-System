package com.tea.model;
import java.sql.Date;

public class TeaBatch {
    private int batchId;
    private Date batchDate;
    private double totalWeight;
    private String qualityGrade;
    private int collectorId;
    private int factoryBatchId;

    public TeaBatch(int batchId, Date batchDate, double totalWeight, String qualityGrade, int collectorId) {
        this(batchId, batchDate, totalWeight, qualityGrade, collectorId, 0);
    }

    public TeaBatch(int batchId, Date batchDate, double totalWeight, String qualityGrade, int collectorId, int factoryBatchId) {
        this.batchId = batchId;
        this.batchDate = batchDate;
        this.totalWeight = totalWeight;
        this.qualityGrade = qualityGrade;
        this.collectorId = collectorId;
        this.factoryBatchId = factoryBatchId;
    }

    public int getBatchId() { return batchId; }
    public Date getBatchDate() { return batchDate; }
    public double getTotalWeight() { return totalWeight; }
    public String getQualityGrade() { return qualityGrade; }
    public int getCollectorId() { return collectorId; }
    public int getFactoryBatchId() { return factoryBatchId; }
    public void setFactoryBatchId(int factoryBatchId) { this.factoryBatchId = factoryBatchId; }

    @Override
    public String toString() {
        String base = String.format("B%03d - %s - %.2f kg", batchId, batchDate, totalWeight);
        return factoryBatchId > 0 ? base + String.format(" [F%03d]", factoryBatchId) : base;
    }
}
