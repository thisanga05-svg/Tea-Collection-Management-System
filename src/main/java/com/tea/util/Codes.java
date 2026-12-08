package com.tea.util;

/** Helpers for the display codes shown in the windows (A001, S001, C001 ...). */
public final class Codes {
    private Codes() {}

    public static String admin(int id)     { return String.format("A%03d", id); }
    public static String supplier(int id)  { return String.format("S%03d", id); }
    public static String collector(int id) { return String.format("C%03d", id); }
}
