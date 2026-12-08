package com.tea.model;

public abstract class Person {
    protected int id;
    protected String name;
    protected String contactNo;
    protected String username;
    protected String password;

    public Person() {}

    public Person(int id, String name, String contactNo, String username, String password) {
        this.id = id;
        this.name = name;
        this.contactNo = contactNo;
        this.username = username;
        this.password = password;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getContactNo() { return contactNo; }
    public void setContactNo(String contactNo) { this.contactNo = contactNo; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
}
