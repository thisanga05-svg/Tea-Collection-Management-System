package com.tea.util;

/** Business rules: humidity -> moisture %, weather condition, and the weight/amount calculation. */
public final class TeaCalc {
    private TeaCalc() {}

    /** Fixed weight of one collection bag in kg. */
    public static final double BAG_WEIGHT = 2.0;

    /** Moisture % (water-weight deduction) worked out from the humidity %. */
    public static double moistFromHumidity(double humidity) {
        if (!Double.isFinite(humidity)) throw new IllegalArgumentException("Humidity must be a valid number.");
        if (humidity <= 60) return 0;
        if (humidity <= 70) return 2;
        if (humidity <= 80) return 4;
        if (humidity <= 90) return 6;
        return 8;
    }

    public static String conditionFromHumidity(double humidity) {
        if (!Double.isFinite(humidity)) throw new IllegalArgumentException("Humidity must be a valid number.");
        if (humidity <= 60) return "Dry";
        if (humidity <= 75) return "Normal";
        if (humidity <= 90) return "Humid";
        return "Rainy";
    }

    /** Rounds to 2 decimals so stored values match what the screens show and batch totals do not drift. */
    public static double round2(double v) {
        if (!Double.isFinite(v)) throw new IllegalArgumentException("Numeric value must be finite.");
        return Math.round(v * 100.0) / 100.0;
    }

    public static double leafWeight(double gross)                   { return leafWeight(gross, BAG_WEIGHT); }
    public static double leafWeight(double gross, double bagWeight) { return round2(gross - bagWeight); }
    public static double deductionWeight(double leaf, double moistPercent) { return round2(leaf * moistPercent / 100.0); }
    public static double netWeight(double leaf, double deduction)          { return round2(leaf - deduction); }
    public static double amount(double net, double pricePerKg)             { return round2(net * pricePerKg); }
}
