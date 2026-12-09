package com.motrilog.app.data;

import com.motrilog.app.util.DateUtils;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * How much a vehicle is driven. The rate comes from the odometer readings once they
 * cover at least {@link #MIN_MEASURED_DAYS} days; before that, from the user's monthly estimate.
 */
public class DrivingStats {

    public static final int MIN_MEASURED_DAYS = 14;

    public final double kmPerDay;
    /** True when the rate is calculated from real odometer readings. */
    public final boolean measured;
    public final long lastOdometer;
    public final LocalDate lastReadingDate;

    public DrivingStats(double kmPerDay, boolean measured, long lastOdometer, LocalDate lastReadingDate) {
        this.kmPerDay = kmPerDay;
        this.measured = measured;
        this.lastOdometer = lastOdometer;
        this.lastReadingDate = lastReadingDate;
    }

    public boolean hasRate() {
        return kmPerDay > 0;
    }

    /** Estimated odometer today: last reading + km per day x days since that reading. */
    public long estimatedOdometer() {
        if (!hasRate() || lastReadingDate == null) return lastOdometer;
        long days = Math.max(0, ChronoUnit.DAYS.between(lastReadingDate, DateUtils.today()));
        return lastOdometer + Math.round(kmPerDay * days);
    }

    /** Date on which the vehicle is expected to reach the given odometer, or null if unknown. */
    public LocalDate dateAtOdometer(long odometer) {
        if (odometer <= lastOdometer) return lastReadingDate != null ? lastReadingDate : DateUtils.today();
        if (!hasRate()) return null;
        LocalDate from = lastReadingDate != null ? lastReadingDate : DateUtils.today();
        return from.plusDays((long) Math.ceil((odometer - lastOdometer) / kmPerDay));
    }
}
