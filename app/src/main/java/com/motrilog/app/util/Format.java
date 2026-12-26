package com.motrilog.app.util;

import android.content.Context;

import com.motrilog.app.R;

import java.util.Locale;

/** Number formatting helpers (money, kilometres and litres). */
public final class Format {

    private Format() {
    }

    public static String money(Context c, double amount) {
        return c.getString(R.string.amount_sar, String.format(Locale.getDefault(), "%,.2f", amount));
    }

    public static String km(Context c, long km) {
        return c.getString(R.string.amount_km, String.format(Locale.getDefault(), "%,d", km));
    }

    /** Whole litres without decimals, otherwise two: "40 L", "42.35 L". */
    public static String liters(Context c, double liters) {
        String pattern = liters == Math.rint(liters) ? "%,.0f" : "%,.2f";
        return c.getString(R.string.amount_liters, String.format(Locale.getDefault(), pattern, liters));
    }

    /** Fuel consumption, or a dash when it is not known yet (0). */
    public static String kmPerLiter(Context c, double value) {
        return value > 0
                ? c.getString(R.string.amount_km_per_liter, String.format(Locale.getDefault(), "%.1f", value))
                : "—";
    }

    /** Parses a number typed by the user; returns 0 for empty or invalid text. */
    public static long parseLong(CharSequence text) {
        try {
            return Long.parseLong(text.toString().trim());
        } catch (Exception e) {
            return 0;
        }
    }

    public static double parseDouble(CharSequence text) {
        try {
            return Double.parseDouble(text.toString().trim());
        } catch (Exception e) {
            return 0;
        }
    }

    /** Amount for an EditText without trailing zeros: 150.0 -> "150", 12.50 -> "12.5". */
    public static String plain(double value) {
        return value > 0 ? java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString() : "";
    }

    /** Text for an EditText: empty when the value is 0. */
    public static String plain(long value) {
        return value > 0 ? String.valueOf(value) : "";
    }
}
