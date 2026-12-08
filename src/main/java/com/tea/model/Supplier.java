package com.tea.model;

public class Supplier extends Person {
    private String location;
    private String accountDetails;
    private int collectorId;

    public Supplier() {}

    public Supplier(int id, String name, String contactNo, String location, String accountDetails, int collectorId, String username, String password) {
        super(id, name, contactNo, username, password);
        this.location = location;
        this.accountDetails = accountDetails;
        this.collectorId = collectorId;
    }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getAccountDetails() { return accountDetails; }
    public void setAccountDetails(String accountDetails) { this.accountDetails = accountDetails; }
    public int getCollectorId() { return collectorId; }
    public void setCollectorId(int collectorId) { this.collectorId = collectorId; }
}
