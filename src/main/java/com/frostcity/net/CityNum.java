package com.frostcity.net;

/** Короткая запись чисел (общая для сервера и клиента). */
public final class CityNum {
    private CityNum() {}

    public static String n(double v) {
        double a = Math.abs(v);
        if (a >= 100000) return Math.round(v / 1000) + "к";
        if (a >= 10000) return String.format(java.util.Locale.ROOT, "%.1fк", v / 1000);
        return String.valueOf(Math.round(v));
    }
}
