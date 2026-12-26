package com.motrilog.app.util;

import com.motrilog.app.data.DatabaseHelper;

/**
 * Petrol sold in Saudi Arabia, by octane. Used to estimate the litres of a fill-up from what it cost,
 * because the receipt at the pump shows the amount paid first.
 */
public final class FuelTypes {

    public static final String OCTANE_91 = "91";
    public static final String OCTANE_95 = "95";

    /**
     * SAR per litre until the first fill-up of that fuel is saved with its real litres. After that the
     * price of the newest fill-up is used, so a change of the price at the pump is followed by itself.
     */
    private static final double DEFAULT_91 = 2.18;
    private static final double DEFAULT_95 = 2.33;

    private FuelTypes() {
    }

    /** Call it on the background thread: it reads the newest fill-up. */
    public static double pricePerLiter(DatabaseHelper db, String fuelType) {
        double last = db.getLastPricePerLiter(fuelType);
        if (last > 0) return last;
        return OCTANE_91.equals(fuelType) ? DEFAULT_91 : DEFAULT_95;
    }

    /** Litres for a cost, with one decimal: 100 SAR of 95 at 2.33 is 42.9 L. 0 when it cannot be known. */
    public static double estimateLiters(double cost, double pricePerLiter) {
        if (cost <= 0 || pricePerLiter <= 0) return 0;
        return Math.round(cost / pricePerLiter * 10) / 10.0;
    }
}
