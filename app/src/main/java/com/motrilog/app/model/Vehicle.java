package com.motrilog.app.model;

/** One row of the "vehicles" table. */
public class Vehicle {
    public long id;
    public String make;
    public String model;
    public int year;
    public String plateNumber;
    public String color;
    public long currentOdometer;
    /** User's estimate of km driven per month (0 = not given). */
    public int monthlyKm;
    public String createdAt;
    /** "91" or "95" (FuelTypes), the fuel chosen at its last fill-up. Null until the first one. */
    public String fuelType;

    /** "Toyota Camry 2020" */
    public String displayName() {
        String name = make + " " + model;
        return year > 0 ? name + " " + year : name;
    }
}
