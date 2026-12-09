package com.tea.model;

public class Collector extends Person {
    public Collector() {}

    public Collector(int id, String name, String contactNo, String username, String password) {
        super(id, name, contactNo, username, password);
    }

    @Override
    public String toString() {
        return id + " - " + name;
    }
}
