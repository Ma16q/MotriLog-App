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
    public String createdAt;

    /** "Toyota Camry 2020" */
    public String displayName() {
        String name = make + " " + model;
        return year > 0 ? name + " " + year : name;
    }
}
