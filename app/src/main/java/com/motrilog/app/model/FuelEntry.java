package com.motrilog.app.model;

/** One row of the "fuel_entries" table: one fill-up at the petrol station. */
public class FuelEntry {
    public long id;
    public long vehicleId;
    /** yyyy-MM-dd */
    public String fillDate;
    public long odometer;
    public double liters;
    public double cost;
    /** True when the tank was filled completely. Consumption is measured between two full tanks. */
    public boolean fullTank = true;
    /** "91" or "95" (FuelTypes). Null for a fill-up from before the app kept it. */
    public String fuelType;
}
