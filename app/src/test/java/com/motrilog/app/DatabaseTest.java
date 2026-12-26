package com.motrilog.app;

import android.content.Context;

import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.model.FuelEntry;
import com.motrilog.app.model.MaintenanceRecord;
import com.motrilog.app.model.Vehicle;

import org.junit.After;
import org.junit.Before;
import org.robolectric.RuntimeEnvironment;

import java.lang.reflect.Field;

/** Gives every test its own empty database, and helpers to fill it. */
public abstract class DatabaseTest {

    protected Context context;
    protected DatabaseHelper db;

    @Before
    public void openDatabase() {
        context = RuntimeEnvironment.getApplication();
        db = DatabaseHelper.getInstance(context);
    }

    @After
    public void closeDatabase() throws Exception {
        DatabaseHelper.getInstance(context).close();
        Field instance = DatabaseHelper.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, null);
    }

    protected long addVehicle(long odometer) {
        Vehicle v = new Vehicle();
        v.make = "Toyota";
        v.model = "Camry";
        v.year = 2021;
        v.plateNumber = "ABC 1234";
        v.currentOdometer = odometer;
        v.monthlyKm = 1500;
        return db.insertVehicle(v);
    }

    protected MaintenanceRecord addService(long vehicleId, String type, String date, long odometer, double cost) {
        MaintenanceRecord r = new MaintenanceRecord();
        r.vehicleId = vehicleId;
        r.serviceType = type;
        r.serviceDate = date;
        r.odometer = odometer;
        r.cost = cost;
        db.insertRecord(r);
        return r;
    }

    /** As if the service had been typed on another day than today. */
    protected void setTypedOn(MaintenanceRecord r, String date) {
        db.getWritableDatabase().execSQL("UPDATE maintenance_records SET recorded_on = ? WHERE id = ?",
                new Object[]{date, r.id});
    }

    protected FuelEntry addFuel(long vehicleId, String date, long odometer, double liters, double cost) {
        FuelEntry f = new FuelEntry();
        f.vehicleId = vehicleId;
        f.fillDate = date;
        f.odometer = odometer;
        f.liters = liters;
        f.cost = cost;
        db.insertFuelEntry(f);
        return f;
    }
}
