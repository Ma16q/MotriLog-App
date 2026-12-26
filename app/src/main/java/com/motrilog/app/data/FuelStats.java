package com.motrilog.app.data;

import com.motrilog.app.model.FuelEntry;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * Fuel consumption of one vehicle in km per litre. It is measured from one full tank to the next:
 * the distance between them divided by all the litres added since the first one, partial fill-ups
 * included. Every method returns 0 when there is nothing to measure yet.
 */
public class FuelStats {

    /** The fuel used between two full tanks. */
    private static class Tank {
        /** The full fill-up that ended this tank. */
        final FuelEntry end;
        final long km;
        final double liters;

        Tank(FuelEntry end, long km, double liters) {
            this.end = end;
            this.km = km;
            this.liters = liters;
        }
    }

    private final List<Tank> tanks = new ArrayList<>(); // oldest first

    /** @param entries all fill-ups of one vehicle, in any order */
    public FuelStats(List<FuelEntry> entries) {
        List<FuelEntry> sorted = new ArrayList<>(entries);
        sorted.sort(Comparator.<FuelEntry>comparingLong(e -> e.odometer).thenComparingLong(e -> e.id));

        FuelEntry lastFull = null;
        double liters = 0; // added since lastFull
        for (FuelEntry e : sorted) {
            liters += e.liters;
            if (!e.fullTank) continue;
            if (lastFull != null && e.odometer > lastFull.odometer && liters > 0) {
                tanks.add(new Tank(e, e.odometer - lastFull.odometer, liters));
            }
            lastFull = e;
            liters = 0;
        }
    }

    /** Average of all tanks. */
    public double average() {
        return average(t -> true);
    }

    public double averageOfYear(int year) {
        return average(t -> t.end.fillDate.startsWith(year + "-"));
    }

    /** Average of each month (index 0 = January); a tank counts in the month it was refilled. */
    public double[] monthlyAverages(int year) {
        double[] months = new double[12];
        for (int i = 0; i < 12; i++) {
            String month = YearMonth.of(year, i + 1).toString(); // yyyy-MM
            months[i] = average(t -> t.end.fillDate.startsWith(month));
        }
        return months;
    }

    /** Consumption of the tank that this fill-up ended. */
    public double ofEntry(FuelEntry entry) {
        return average(t -> t.end.id == entry.id);
    }

    public double lastTank() {
        return tanks.isEmpty() ? 0 : ofEntry(tanks.get(tanks.size() - 1).end);
    }

    /** All km divided by all litres, so a long tank counts more than a short one. */
    private double average(Predicate<Tank> which) {
        long km = 0;
        double liters = 0;
        for (Tank t : tanks) {
            if (!which.test(t)) continue;
            km += t.km;
            liters += t.liters;
        }
        return liters > 0 ? km / liters : 0;
    }
}
