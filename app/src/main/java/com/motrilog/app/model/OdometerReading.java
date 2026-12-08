package com.motrilog.app.model;

/** One row of the "odometer_readings" table. */
public class OdometerReading {
    public long id;
    public long vehicleId;
    public long reading;
    /** yyyy-MM-dd */
    public String readingDate;
}
