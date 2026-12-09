package com.motrilog.app.model;

/** One row of the "reminders" table. */
public class Reminder {
    public static final String TYPE_MAINTENANCE = "MAINTENANCE";
    public static final String TYPE_INSPECTION = "INSPECTION";
    public static final String TYPE_REGISTRATION = "REGISTRATION";
    public static final String TYPE_INSURANCE = "INSURANCE";

    public long id;
    public long vehicleId;
    /** For MAINTENANCE: the service type key (e.g. "OIL_CHANGE"). For documents: same as type. */
    public String title;
    public String type;
    /** yyyy-MM-dd, or null for a mileage-only reminder. */
    public String dueDate;
    /** Due odometer in km, 0 = not mileage based. */
    public long dueOdometer;
    public int repeatDays;
    public int repeatKm;
    public boolean active = true;
    /** True once the notification for the current due date has been shown. */
    public boolean notified;

    // Filled from a JOIN with the vehicles table (not stored in "reminders").
    public String vehicleName;
    public String vehicleMake;
    public String vehicleModel;
    public long vehicleOdometer;

    public boolean isDocument() {
        return !TYPE_MAINTENANCE.equals(type);
    }
}
