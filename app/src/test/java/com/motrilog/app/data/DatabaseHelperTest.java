package com.motrilog.app.data;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteDatabase;

import com.motrilog.app.DatabaseTest;
import com.motrilog.app.model.FuelEntry;
import com.motrilog.app.model.MaintenanceRecord;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.File;
import java.time.LocalDate;
import java.util.Collections;

@RunWith(RobolectricTestRunner.class)
public class DatabaseHelperTest extends DatabaseTest {

    @Test
    public void updatingFromVersion1KeepsTheData() {
        createOldDatabase(1);
        assertEquals("Camry", db.getVehicle(1).model);
        assertEquals(0, db.getVehicle(1).monthlyKm);
        assertEquals(150, db.getTotalCost(1), 0);
        addFuel(1, "2026-02-01", 50_500, 40, 93.2);
        assertEquals(1, db.getFuelEntries(1).size());
    }

    @Test
    public void updatingFromVersion2KeepsTheData() {
        createOldDatabase(2);
        assertEquals("Camry", db.getVehicle(1).model);
        assertEquals(1500, db.getVehicle(1).monthlyKm);
        assertEquals(150, db.getTotalCost(1), 0);
        assertTrue(db.getFuelEntries(1).isEmpty());
    }

    @Test
    public void updatingFromVersion3KeepsTheData() {
        createOldDatabase(3);
        assertEquals(1, db.getFuelEntries(1).size());
        MaintenanceRecord old = db.getRecord(1);
        assertEquals("oil_change", old.serviceType);
        assertNull("The app did not keep the day it was typed", old.recordedOn);

        old.notes = "5W-30";
        db.updateRecord(old);
        assertNull(db.getRecord(1).recordedOn);
    }

    @Test
    public void updatingFromVersion4KeepsTheDataWithoutAFuel() {
        createOldDatabase(4);
        assertEquals(1, db.getFuelEntries(1).size());
        assertNull("No fuel was chosen before", db.getVehicle(1).fuelType);
        assertNull(db.getFuelEntries(1).get(0).fuelType);
        assertEquals("Fill-ups without a fuel give no price", 0, db.getLastPricePerLiter("95"), 0);
    }

    /** A database as the older versions of the app created it, with one car and one service. */
    private void createOldDatabase(int version) {
        synchronized (db) { // the app opens the database when it starts, on a thread of its own
            db.close();
            context.deleteDatabase("motrilog.db");
            writeOldDatabase(version);
        }
    }

    private void writeOldDatabase(int version) {
        File file = context.getDatabasePath("motrilog.db");
        file.getParentFile().mkdirs();
        SQLiteDatabase old = SQLiteDatabase.openOrCreateDatabase(file, null);
        old.execSQL("CREATE TABLE vehicles (id INTEGER PRIMARY KEY AUTOINCREMENT, make TEXT NOT NULL, model TEXT NOT NULL, "
                + "year INTEGER, plate_number TEXT, color TEXT, current_odometer INTEGER DEFAULT 0, created_at TEXT"
                + (version >= 2 ? ", monthly_km INTEGER DEFAULT 0)" : ")"));
        old.execSQL("CREATE TABLE maintenance_records (id INTEGER PRIMARY KEY AUTOINCREMENT, vehicle_id INTEGER NOT NULL "
                + "REFERENCES vehicles(id) ON DELETE CASCADE, service_type TEXT NOT NULL, service_date TEXT NOT NULL, "
                + "odometer INTEGER, cost REAL, workshop_name TEXT, workshop_phone TEXT, notes TEXT, receipt_photo_path TEXT"
                + (version >= 4 ? ", recorded_on TEXT)" : ")"));
        old.execSQL("CREATE TABLE odometer_readings (id INTEGER PRIMARY KEY AUTOINCREMENT, vehicle_id INTEGER NOT NULL "
                + "REFERENCES vehicles(id) ON DELETE CASCADE, reading INTEGER NOT NULL, reading_date TEXT NOT NULL)");
        old.execSQL("INSERT INTO vehicles (make, model, year, current_odometer) VALUES ('Toyota', 'Camry', 2021, 50000)");
        if (version >= 2) old.execSQL("UPDATE vehicles SET monthly_km = 1500");
        old.execSQL("INSERT INTO maintenance_records (vehicle_id, service_type, service_date, cost) "
                + "VALUES (1, 'oil_change', '2026-01-10', 150)");
        if (version >= 3) {
            old.execSQL("CREATE TABLE fuel_entries (id INTEGER PRIMARY KEY AUTOINCREMENT, vehicle_id INTEGER NOT NULL "
                    + "REFERENCES vehicles(id) ON DELETE CASCADE, fill_date TEXT NOT NULL, odometer INTEGER NOT NULL, "
                    + "liters REAL NOT NULL, cost REAL NOT NULL, full_tank INTEGER NOT NULL DEFAULT 1)");
            old.execSQL("INSERT INTO fuel_entries (vehicle_id, fill_date, odometer, liters, cost) "
                    + "VALUES (1, '2026-01-20', 50400, 40, 93)");
        }
        old.setVersion(version);
        old.close();
    }

    @Test
    public void costsCoverServicesAndFuel() {
        long car = addVehicle(50_000);
        long otherCar = addVehicle(20_000);
        addService(car, "oil_change", "2026-01-10", 0, 150);
        addFuel(car, "2026-01-20", 50_400, 40, 93);
        addFuel(car, "2025-12-31", 50_100, 10, 23);
        addFuel(otherCar, "2026-03-01", 20_300, 30, 70);

        LocalDate from = LocalDate.of(2026, 1, 1);
        LocalDate to = LocalDate.of(2026, 12, 31);
        assertEquals(266, db.getTotalCost(car), 0.001);
        assertEquals(243, db.getTotalCost(car, from, to), 0.001);
        assertEquals(93, db.getFuelCost(car, from, to), 0.001);
        assertEquals(163, db.getFuelCost(DatabaseHelper.ALL_VEHICLES, from, to), 0.001);
        assertArrayEquals(new double[]{243, 0, 70, 0, 0, 0, 0, 0, 0, 0, 0, 0},
                db.getMonthlyCosts(DatabaseHelper.ALL_VEHICLES, 2026), 0.001);
        assertTrue(db.getYearsWithRecords().contains(2025));
    }

    @Test
    public void aFillUpUpdatesTheOdometer() {
        long car = addVehicle(50_000);
        addFuel(car, "2026-01-20", 50_400, 40, 93);
        assertEquals(50_400, db.getVehicle(car).currentOdometer);
    }

    @Test
    public void correctingAFillUpCorrectsTheOdometer() {
        long car = addVehicle(50_000);
        FuelEntry typo = addFuel(car, "2026-01-20", 504_000, 40, 93);
        assertEquals(504_000, db.getVehicle(car).currentOdometer);

        typo.odometer = 50_400;
        db.updateFuelEntry(typo);
        assertEquals(50_400, db.getVehicle(car).currentOdometer);

        db.deleteFuelEntry(typo.id);
        assertNull(db.getFuelEntry(typo.id));
        assertEquals(50_000, db.getVehicle(car).currentOdometer);
    }

    @Test
    public void deletingAFillUpKeepsTheReadingOfAServiceOnTheSameDay() {
        long car = addVehicle(50_000);
        db.addOdometerReading(car, 50_400, "2026-01-20");
        FuelEntry f = addFuel(car, "2026-01-20", 50_400, 40, 93);
        db.deleteFuelEntry(f.id);
        assertEquals(50_400, db.getVehicle(car).currentOdometer);
    }

    @Test
    public void correctingAServiceCorrectsTheOdometer() {
        long car = addVehicle(50_000);
        MaintenanceRecord typo = addService(car, "oil_change", "2026-01-20", 504_000, 150);
        assertEquals(504_000, db.getVehicle(car).currentOdometer);

        typo.odometer = 50_400;
        db.updateRecord(typo);
        assertEquals(50_400, db.getVehicle(car).currentOdometer);

        db.deleteRecord(typo.id);
        assertNull(db.getRecord(typo.id));
        assertEquals(50_000, db.getVehicle(car).currentOdometer);
    }

    @Test
    public void aServiceKeepsTheDayItWasTyped() {
        long car = addVehicle(50_000);
        MaintenanceRecord oil = addService(car, "oil_change", "2026-01-20", 50_400, 150);
        String today = LocalDate.now().toString();
        assertEquals(today, db.getRecord(oil.id).recordedOn);

        setTypedOn(oil, "2026-01-21");
        oil.notes = "5W-30";
        db.updateRecord(oil);
        assertEquals("A note does not change what was typed on that day", "2026-01-21", db.getRecord(oil.id).recordedOn);

        oil.serviceDate = "2026-01-15";
        db.updateRecord(oil);
        assertEquals("Another date is a new claim", today, db.getRecord(oil.id).recordedOn);
    }

    @Test
    public void deletingAVehicleDeletesItsFillUps() {
        long car = addVehicle(50_000);
        addFuel(car, "2026-01-20", 50_400, 40, 93);
        db.deleteVehicle(car);
        assertEquals(Collections.emptyList(), db.getFuelEntries(car));
        assertEquals(0, db.getTotalCost(DatabaseHelper.ALL_VEHICLES), 0);
    }
}
