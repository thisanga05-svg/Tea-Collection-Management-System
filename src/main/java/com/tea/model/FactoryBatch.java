package com.tea.model;
import java.sql.Date;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class FactoryBatch {
    public static final double DEFAULT_CAPACITY = 100.0;
    public static final double MIN_FILL_RATIO = 0.80;

    private int factoryBatchId;
    private Date dispatchDate;
    private double totalWeight;
    private double capacity;
    private String factoryName;
    private List<Integer> batchIds;

    public FactoryBatch(int factoryBatchId, Date dispatchDate, double totalWeight, double capacity, String factoryName, List<Integer> batchIds) {
        this.factoryBatchId = factoryBatchId;
        this.dispatchDate = dispatchDate;
        this.totalWeight = totalWeight;
        this.capacity = capacity;
        this.factoryName = factoryName;
        this.batchIds = batchIds == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(batchIds));
    }

    public int getFactoryBatchId() { return factoryBatchId; }
    public Date getDispatchDate() { return dispatchDate; }
    public double getTotalWeight() { return totalWeight; }
    public double getCapacity() { return capacity; }
    public String getFactoryName() { return factoryName; }
    public List<Integer> getBatchIds() { return batchIds; }

    public double getFillPercent() {
        return capacity > 0 ? (totalWeight * 100.0 / capacity) : 0.0;
    }

    public String getBatchSummary() {
        if (batchIds.isEmpty()) return "-";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < batchIds.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(String.format("B%03d", batchIds.get(i)));
        }
        return sb.toString();
    }
}
