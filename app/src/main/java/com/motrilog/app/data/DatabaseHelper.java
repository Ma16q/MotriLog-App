package com.motrilog.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.motrilog.app.model.FuelEntry;
import com.motrilog.app.model.MaintenanceRecord;
import com.motrilog.app.model.OdometerReading;
import com.motrilog.app.model.Reminder;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.util.DateUtils;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Creates the SQLite database (motrilog.db) and gives CRUD and report queries
 * for the five tables: vehicles, maintenance_records, fuel_entries, reminders, odometer_readings.
 */
public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "motrilog.db";
    static final int DB_VERSION = 5;

    public static final String T_VEHICLES = "vehicles";
    public static final String T_RECORDS = "maintenance_records";
    public static final String T_FUEL = "fuel_entries";
    public static final String T_REMINDERS = "reminders";
    public static final String T_ODOMETER = "odometer_readings";
    /** Every table; vehicles first, because the others point to it. */
    static final String[] TABLES = {T_VEHICLES, T_RECORDS, T_FUEL, T_REMINDERS, T_ODOMETER};

    /** Used when a query should cover all vehicles. */
    public static final long ALL_VEHICLES = -1;

    private static DatabaseHelper instance;

    public static synchronized DatabaseHelper getInstance(Context context) {
        if (instance == null) {
            instance = new DatabaseHelper(context.getApplicationContext());
        }
        return instance;
    }

    private DatabaseHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        // Needed so ON DELETE CASCADE works.
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + T_VEHICLES + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "make TEXT NOT NULL, "
                + "model TEXT NOT NULL, "
                + "year INTEGER, "
                + "plate_number TEXT, "
                + "color TEXT, "
                + "current_odometer INTEGER DEFAULT 0, "
                + "created_at TEXT, "
                + "monthly_km INTEGER DEFAULT 0, "
                + "fuel_type TEXT)");

        db.execSQL("CREATE TABLE " + T_RECORDS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "vehicle_id INTEGER NOT NULL REFERENCES " + T_VEHICLES + "(id) ON DELETE CASCADE, "
                + "service_type TEXT NOT NULL, "
                + "service_date TEXT NOT NULL, "
                + "odometer INTEGER, "
                + "cost REAL, "
                + "workshop_name TEXT, "
                + "workshop_phone TEXT, "
                + "notes TEXT, "
                + "receipt_photo_path TEXT, "
                + "recorded_on TEXT)");

        createFuelTable(db);

        db.execSQL("CREATE TABLE " + T_REMINDERS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "vehicle_id INTEGER NOT NULL REFERENCES " + T_VEHICLES + "(id) ON DELETE CASCADE, "
                + "title TEXT NOT NULL, "
                + "type TEXT NOT NULL, "
                + "due_date TEXT, "
                + "due_odometer INTEGER DEFAULT 0, "
                + "repeat_days INTEGER DEFAULT 0, "
                + "repeat_km INTEGER DEFAULT 0, "
                + "is_active INTEGER DEFAULT 1, "
                + "notified INTEGER DEFAULT 0)");

        db.execSQL("CREATE TABLE " + T_ODOMETER + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "vehicle_id INTEGER NOT NULL REFERENCES " + T_VEHICLES + "(id) ON DELETE CASCADE, "
                + "reading INTEGER NOT NULL, "
                + "reading_date TEXT NOT NULL)");

        db.execSQL("CREATE INDEX idx_records_vehicle ON " + T_RECORDS + "(vehicle_id)");
        db.execSQL("CREATE INDEX idx_reminders_vehicle ON " + T_REMINDERS + "(vehicle_id)");
        db.execSQL("CREATE INDEX idx_odometer_vehicle ON " + T_ODOMETER + "(vehicle_id)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Each step upgrades one version, so a phone on any old version reaches the newest.
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE " + T_VEHICLES + " ADD COLUMN monthly_km INTEGER DEFAULT 0");
        }
        if (oldVersion < 3) {
            createFuelTable(db);
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE " + T_RECORDS + " ADD COLUMN recorded_on TEXT");
        }
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE " + T_VEHICLES + " ADD COLUMN fuel_type TEXT");
            if (oldVersion >= 3) db.execSQL("ALTER TABLE " + T_FUEL + " ADD COLUMN fuel_type TEXT");
        }
    }

    private void createFuelTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + T_FUEL + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "vehicle_id INTEGER NOT NULL REFERENCES " + T_VEHICLES + "(id) ON DELETE CASCADE, "
                + "fill_date TEXT NOT NULL, "
                + "odometer INTEGER NOT NULL, "
                + "liters REAL NOT NULL, "
                + "cost REAL NOT NULL, "
                + "full_tank INTEGER NOT NULL DEFAULT 1, "
                + "fuel_type TEXT)");
        db.execSQL("CREATE INDEX idx_fuel_vehicle ON " + T_FUEL + "(vehicle_id)");
    }

    // ------------------------------------------------------------------ vehicles

    public long insertVehicle(Vehicle v) {
        v.createdAt = DateUtils.today().toString();
        v.id = getWritableDatabase().insert(T_VEHICLES, null, vehicleValues(v));
        if (v.currentOdometer > 0) {
            addOdometerReading(v.id, v.currentOdometer, v.createdAt);
        }
        return v.id;
    }

    public void updateVehicle(Vehicle v) {
        Vehicle old = getVehicle(v.id);
        getWritableDatabase().update(T_VEHICLES, vehicleValues(v), "id = ?", args(v.id));
        if (old != null && v.currentOdometer > old.currentOdometer) {
            addOdometerReading(v.id, v.currentOdometer, DateUtils.today().toString());
        }
    }

    public void deleteVehicle(long id) {
        // Records, fill-ups, reminders and odometer readings are removed by ON DELETE CASCADE.
        getWritableDatabase().delete(T_VEHICLES, "id = ?", args(id));
    }

    public Vehicle getVehicle(long id) {
        try (Cursor c = getReadableDatabase().query(T_VEHICLES, null, "id = ?", args(id), null, null, null)) {
            return c.moveToFirst() ? readVehicle(c) : null;
        }
    }

    public List<Vehicle> getAllVehicles() {
        List<Vehicle> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(T_VEHICLES, null, null, null, null, null, "make, model")) {
            while (c.moveToNext()) list.add(readVehicle(c));
        }
        return list;
    }

    private ContentValues vehicleValues(Vehicle v) {
        ContentValues cv = new ContentValues();
        cv.put("make", v.make);
        cv.put("model", v.model);
        cv.put("year", v.year);
        cv.put("plate_number", v.plateNumber);
        cv.put("color", v.color);
        cv.put("current_odometer", v.currentOdometer);
        cv.put("monthly_km", v.monthlyKm);
        cv.put("fuel_type", v.fuelType);
        if (v.createdAt != null) cv.put("created_at", v.createdAt);
        return cv;
    }

    private Vehicle readVehicle(Cursor c) {
        Vehicle v = new Vehicle();
        v.id = c.getLong(c.getColumnIndexOrThrow("id"));
        v.make = c.getString(c.getColumnIndexOrThrow("make"));
        v.model = c.getString(c.getColumnIndexOrThrow("model"));
        v.year = c.getInt(c.getColumnIndexOrThrow("year"));
        v.plateNumber = c.getString(c.getColumnIndexOrThrow("plate_number"));
        v.color = c.getString(c.getColumnIndexOrThrow("color"));
        v.currentOdometer = c.getLong(c.getColumnIndexOrThrow("current_odometer"));
        v.createdAt = c.getString(c.getColumnIndexOrThrow("created_at"));
        v.monthlyKm = c.getInt(c.getColumnIndexOrThrow("monthly_km"));
        v.fuelType = c.getString(c.getColumnIndexOrThrow("fuel_type"));
        return v;
    }

    // ------------------------------------------------------------------ maintenance records

    public long insertRecord(MaintenanceRecord r) {
        r.recordedOn = DateUtils.today().toString();
        r.id = getWritableDatabase().insert(T_RECORDS, null, recordValues(r));
        if (r.odometer > 0) addOdometerReading(r.vehicleId, r.odometer, r.serviceDate);
        return r.id;
    }

    public void updateRecord(MaintenanceRecord r) {
        MaintenanceRecord old = getRecord(r.id);
        if (old == null) return;
        boolean sameService = old.serviceType.equals(r.serviceType) && old.serviceDate.equals(r.serviceDate)
                && old.odometer == r.odometer;
        r.recordedOn = sameService ? old.recordedOn : DateUtils.today().toString();
        getWritableDatabase().update(T_RECORDS, recordValues(r), "id = ?", args(r.id));
        if (sameService) return;
        if (old.odometer > 0) removeOdometerReading(old.vehicleId, old.odometer, old.serviceDate);
        if (r.odometer > 0) addOdometerReading(r.vehicleId, r.odometer, r.serviceDate);
    }

    public void deleteRecord(long id) {
        MaintenanceRecord old = getRecord(id);
        getWritableDatabase().delete(T_RECORDS, "id = ?", args(id));
        if (old != null && old.odometer > 0) removeOdometerReading(old.vehicleId, old.odometer, old.serviceDate);
    }

    public MaintenanceRecord getRecord(long id) {
        try (Cursor c = getReadableDatabase().query(T_RECORDS, null, "id = ?", args(id), null, null, null)) {
            return c.moveToFirst() ? readRecord(c) : null;
        }
    }

    public List<MaintenanceRecord> getRecordsForVehicle(long vehicleId) {
        List<MaintenanceRecord> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(T_RECORDS, null, "vehicle_id = ?", args(vehicleId),
                null, null, "service_date DESC, id DESC")) {
            while (c.moveToNext()) list.add(readRecord(c));
        }
        return list;
    }

    private ContentValues recordValues(MaintenanceRecord r) {
        ContentValues cv = new ContentValues();
        cv.put("vehicle_id", r.vehicleId);
        cv.put("service_type", r.serviceType);
        cv.put("service_date", r.serviceDate);
        cv.put("odometer", r.odometer);
        cv.put("cost", r.cost);
        cv.put("workshop_name", r.workshopName);
        cv.put("workshop_phone", r.workshopPhone);
        cv.put("notes", r.notes);
        cv.put("receipt_photo_path", r.receiptPhotoPath);
        cv.put("recorded_on", r.recordedOn);
        return cv;
    }

    private MaintenanceRecord readRecord(Cursor c) {
        MaintenanceRecord r = new MaintenanceRecord();
        r.id = c.getLong(c.getColumnIndexOrThrow("id"));
        r.vehicleId = c.getLong(c.getColumnIndexOrThrow("vehicle_id"));
        r.serviceType = c.getString(c.getColumnIndexOrThrow("service_type"));
        r.serviceDate = c.getString(c.getColumnIndexOrThrow("service_date"));
        r.odometer = c.getLong(c.getColumnIndexOrThrow("odometer"));
        r.cost = c.getDouble(c.getColumnIndexOrThrow("cost"));
        r.workshopName = c.getString(c.getColumnIndexOrThrow("workshop_name"));
        r.workshopPhone = c.getString(c.getColumnIndexOrThrow("workshop_phone"));
        r.notes = c.getString(c.getColumnIndexOrThrow("notes"));
        r.receiptPhotoPath = c.getString(c.getColumnIndexOrThrow("receipt_photo_path"));
        r.recordedOn = c.getString(c.getColumnIndexOrThrow("recorded_on"));
        return r;
    }

    // ------------------------------------------------------------------ fuel

    public long insertFuelEntry(FuelEntry f) {
        f.id = getWritableDatabase().insert(T_FUEL, null, fuelValues(f));
        addOdometerReading(f.vehicleId, f.odometer, f.fillDate);
        return f.id;
    }

    public void updateFuelEntry(FuelEntry f) {
        FuelEntry old = getFuelEntry(f.id);
        getWritableDatabase().update(T_FUEL, fuelValues(f), "id = ?", args(f.id));
        if (old != null) removeOdometerReading(old.vehicleId, old.odometer, old.fillDate);
        addOdometerReading(f.vehicleId, f.odometer, f.fillDate);
    }

    public void deleteFuelEntry(long id) {
        FuelEntry old = getFuelEntry(id);
        getWritableDatabase().delete(T_FUEL, "id = ?", args(id));
        if (old != null) removeOdometerReading(old.vehicleId, old.odometer, old.fillDate);
    }

    /** The fuel the next fill-up of this vehicle starts with. */
    public void setVehicleFuelType(long vehicleId, String fuelType) {
        ContentValues cv = new ContentValues();
        cv.put("fuel_type", fuelType);
        getWritableDatabase().update(T_VEHICLES, cv, "id = ?", args(vehicleId));
    }

    /** SAR per litre at the newest fill-up of this fuel on any vehicle, or 0 when there is none. */
    public double getLastPricePerLiter(String fuelType) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT cost / liters FROM " + T_FUEL
                + " WHERE fuel_type = ? AND liters > 0 AND cost > 0 ORDER BY fill_date DESC, id DESC LIMIT 1",
                new String[]{fuelType})) {
            return c.moveToFirst() ? c.getDouble(0) : 0;
        }
    }

    public FuelEntry getFuelEntry(long id) {
        try (Cursor c = getReadableDatabase().query(T_FUEL, null, "id = ?", args(id), null, null, null)) {
            return c.moveToFirst() ? readFuelEntry(c) : null;
        }
    }

    /** Fill-ups of one vehicle, newest first. */
    public List<FuelEntry> getFuelEntries(long vehicleId) {
        List<FuelEntry> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(T_FUEL, null, "vehicle_id = ?", args(vehicleId),
                null, null, "fill_date DESC, odometer DESC, id DESC")) {
            while (c.moveToNext()) list.add(readFuelEntry(c));
        }
        return list;
    }

    private ContentValues fuelValues(FuelEntry f) {
        ContentValues cv = new ContentValues();
        cv.put("vehicle_id", f.vehicleId);
        cv.put("fill_date", f.fillDate);
        cv.put("odometer", f.odometer);
        cv.put("liters", f.liters);
        cv.put("cost", f.cost);
        cv.put("full_tank", f.fullTank ? 1 : 0);
        cv.put("fuel_type", f.fuelType);
        return cv;
    }

    private FuelEntry readFuelEntry(Cursor c) {
        FuelEntry f = new FuelEntry();
        f.id = c.getLong(c.getColumnIndexOrThrow("id"));
        f.vehicleId = c.getLong(c.getColumnIndexOrThrow("vehicle_id"));
        f.fillDate = c.getString(c.getColumnIndexOrThrow("fill_date"));
        f.odometer = c.getLong(c.getColumnIndexOrThrow("odometer"));
        f.liters = c.getDouble(c.getColumnIndexOrThrow("liters"));
        f.cost = c.getDouble(c.getColumnIndexOrThrow("cost"));
        f.fullTank = c.getInt(c.getColumnIndexOrThrow("full_tank")) == 1;
        f.fuelType = c.getString(c.getColumnIndexOrThrow("fuel_type"));
        return f;
    }

    // ------------------------------------------------------------------ reminders

    private static final String REMINDER_SELECT = "SELECT r.*, v.make || ' ' || v.model AS vehicle_name, v.make AS vehicle_make, v.model AS vehicle_model, "
            + "v.current_odometer AS vehicle_odometer FROM " + T_REMINDERS + " r JOIN " + T_VEHICLES
            + " v ON v.id = r.vehicle_id ";

    public long insertReminder(Reminder r) {
        r.id = getWritableDatabase().insert(T_REMINDERS, null, reminderValues(r));
        return r.id;
    }

    public void updateReminder(Reminder r) {
        getWritableDatabase().update(T_REMINDERS, reminderValues(r), "id = ?", args(r.id));
    }

    public void deleteReminder(long id) {
        getWritableDatabase().delete(T_REMINDERS, "id = ?", args(id));
    }

    public void setReminderNotified(long id, boolean notified) {
        ContentValues cv = new ContentValues();
        cv.put("notified", notified ? 1 : 0);
        getWritableDatabase().update(T_REMINDERS, cv, "id = ?", args(id));
    }

    public Reminder getReminder(long id) {
        List<Reminder> list = queryReminders("WHERE r.id = ?", args(id));
        return list.isEmpty() ? null : list.get(0);
    }

    public List<Reminder> getAllReminders() {
        return queryReminders("", null);
    }

    public List<Reminder> getRemindersForVehicle(long vehicleId) {
        return queryReminders("WHERE r.vehicle_id = ?", args(vehicleId));
    }

    /** Maintenance reminders of one vehicle for one service type (used when a service is logged). */
    public List<Reminder> getMaintenanceReminders(long vehicleId, String serviceType) {
        return queryReminders("WHERE r.vehicle_id = ? AND r.type = ? AND r.title = ?",
                new String[]{String.valueOf(vehicleId), Reminder.TYPE_MAINTENANCE, serviceType});
    }

    private List<Reminder> queryReminders(String where, String[] whereArgs) {
        List<Reminder> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(REMINDER_SELECT + where + " ORDER BY r.id", whereArgs)) {
            while (c.moveToNext()) list.add(readReminder(c));
        }
        return list;
    }

    private ContentValues reminderValues(Reminder r) {
        ContentValues cv = new ContentValues();
        cv.put("vehicle_id", r.vehicleId);
        cv.put("title", r.title);
        cv.put("type", r.type);
        cv.put("due_date", r.dueDate);
        cv.put("due_odometer", r.dueOdometer);
        cv.put("repeat_days", r.repeatDays);
        cv.put("repeat_km", r.repeatKm);
        cv.put("is_active", r.active ? 1 : 0);
        cv.put("notified", r.notified ? 1 : 0);
        return cv;
    }

    private Reminder readReminder(Cursor c) {
        Reminder r = new Reminder();
        r.id = c.getLong(c.getColumnIndexOrThrow("id"));
        r.vehicleId = c.getLong(c.getColumnIndexOrThrow("vehicle_id"));
        r.title = c.getString(c.getColumnIndexOrThrow("title"));
        r.type = c.getString(c.getColumnIndexOrThrow("type"));
        r.dueDate = c.getString(c.getColumnIndexOrThrow("due_date"));
        r.dueOdometer = c.getLong(c.getColumnIndexOrThrow("due_odometer"));
        r.repeatDays = c.getInt(c.getColumnIndexOrThrow("repeat_days"));
        r.repeatKm = c.getInt(c.getColumnIndexOrThrow("repeat_km"));
        r.active = c.getInt(c.getColumnIndexOrThrow("is_active")) == 1;
        r.notified = c.getInt(c.getColumnIndexOrThrow("notified")) == 1;
        r.vehicleName = c.getString(c.getColumnIndexOrThrow("vehicle_name"));
        r.vehicleMake = c.getString(c.getColumnIndexOrThrow("vehicle_make"));
        r.vehicleModel = c.getString(c.getColumnIndexOrThrow("vehicle_model"));
        r.vehicleOdometer = c.getLong(c.getColumnIndexOrThrow("vehicle_odometer"));
        return r;
    }

    // ------------------------------------------------------------------ odometer readings

    /** Saves a reading and raises the vehicle's current odometer if the reading is higher. */
    public void addOdometerReading(long vehicleId, long reading, String date) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("vehicle_id", vehicleId);
        cv.put("reading", reading);
        cv.put("reading_date", date);
        db.insert(T_ODOMETER, null, cv);
        db.execSQL("UPDATE " + T_VEHICLES + " SET current_odometer = ? WHERE id = ? AND current_odometer < ?",
                new Object[]{reading, vehicleId, reading});
    }

    /** Every reading of one vehicle, oldest first. */
    public List<OdometerReading> getOdometerReadings(long vehicleId) {
        List<OdometerReading> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(T_ODOMETER, null, "vehicle_id = ?", args(vehicleId),
                null, null, "reading_date, reading")) {
            while (c.moveToNext()) {
                OdometerReading r = new OdometerReading();
                r.id = c.getLong(c.getColumnIndexOrThrow("id"));
                r.vehicleId = vehicleId;
                r.reading = c.getLong(c.getColumnIndexOrThrow("reading"));
                r.readingDate = c.getString(c.getColumnIndexOrThrow("reading_date"));
                list.add(r);
            }
        }
        return list;
    }

    /**
     * Takes back the reading of a service or a fill-up that was changed or deleted, so a mistyped
     * odometer does not stay on the vehicle, in its km per day and in the report for its buyer.
     */
    private void removeOdometerReading(long vehicleId, long reading, String date) {
        SQLiteDatabase db = getWritableDatabase();
        // Only one row: a service and a fill-up on the same day may have the same reading.
        db.execSQL("DELETE FROM " + T_ODOMETER + " WHERE id = (SELECT id FROM " + T_ODOMETER
                        + " WHERE vehicle_id = ? AND reading = ? AND reading_date = ? LIMIT 1)",
                new Object[]{vehicleId, reading, date});
        db.execSQL("UPDATE " + T_VEHICLES + " SET current_odometer = (SELECT IFNULL(MAX(reading), 0) FROM "
                        + T_ODOMETER + " WHERE vehicle_id = ?) WHERE id = ? AND current_odometer = ?",
                new Object[]{vehicleId, vehicleId, reading});
    }

    /**
     * Driving rate and last known odometer of a vehicle.
     * Rate = (newest reading - oldest reading) / days between them, when the readings cover
     * at least {@link DrivingStats#MIN_MEASURED_DAYS} days; otherwise the user's monthly estimate / 30.
     */
    public DrivingStats getDrivingStats(long vehicleId) {
        Vehicle v = getVehicle(vehicleId);
        if (v == null) return new DrivingStats(0, false, 0, null);

        LocalDate first = null;
        LocalDate last = null;
        long minReading = 0;
        long maxReading = 0;
        String sql = "SELECT MIN(reading_date), MAX(reading_date), MIN(reading), MAX(reading) FROM "
                + T_ODOMETER + " WHERE vehicle_id = ?";
        try (Cursor c = getReadableDatabase().rawQuery(sql, args(vehicleId))) {
            if (c.moveToFirst() && !c.isNull(0)) {
                first = DateUtils.parse(c.getString(0));
                last = DateUtils.parse(c.getString(1));
                minReading = c.getLong(2);
                maxReading = c.getLong(3);
            }
        }
        // Date of the highest reading = date of the current odometer value.
        LocalDate lastDate = DateUtils.parse(v.createdAt);
        try (Cursor c = getReadableDatabase().rawQuery("SELECT reading_date FROM " + T_ODOMETER
                + " WHERE vehicle_id = ? ORDER BY reading DESC, reading_date DESC LIMIT 1", args(vehicleId))) {
            if (c.moveToFirst()) lastDate = DateUtils.parse(c.getString(0));
        }

        long days = (first != null && last != null) ? ChronoUnit.DAYS.between(first, last) : 0;
        long km = maxReading - minReading;
        double rate = 0;
        boolean measured = false;
        // Prefer two weeks of readings, then the monthly estimate converted to km/day.
        // Use a shorter measured interval only when there is no monthly estimate.
        if (days >= DrivingStats.MIN_MEASURED_DAYS && km > 0) {
            rate = (double) km / days;
            measured = true;
        } else if (v.monthlyKm > 0) {
            rate = v.monthlyKm / 30.0;
        } else if (days >= 1 && km > 0) {
            rate = (double) km / days; // few readings, but better than nothing
            measured = true;
        }
        return new DrivingStats(rate, measured, v.currentOdometer, lastDate);
    }

    // ------------------------------------------------------------------ reports

    private static final String FUEL_COSTS = "SELECT vehicle_id, fill_date AS cost_date, cost FROM " + T_FUEL;
    /** Services and fuel together. */
    private static final String ALL_COSTS = "SELECT vehicle_id, service_date AS cost_date, cost FROM " + T_RECORDS
            + " UNION ALL " + FUEL_COSTS;

    /** Services and fuel between two dates (inclusive). vehicleId = ALL_VEHICLES for every car. */
    public double getTotalCost(long vehicleId, LocalDate from, LocalDate to) {
        return sumCosts(ALL_COSTS, vehicleId, from, to);
    }

    /** The fuel part of the total cost between two dates (inclusive). */
    public double getFuelCost(long vehicleId, LocalDate from, LocalDate to) {
        return sumCosts(FUEL_COSTS, vehicleId, from, to);
    }

    private double sumCosts(String costs, long vehicleId, LocalDate from, LocalDate to) {
        String sql = "SELECT IFNULL(SUM(cost), 0) FROM (" + costs + ") WHERE cost_date BETWEEN ? AND ?";
        String[] a = {from.toString(), to.toString()};
        if (vehicleId != ALL_VEHICLES) {
            sql += " AND vehicle_id = ?";
            a = new String[]{from.toString(), to.toString(), String.valueOf(vehicleId)};
        }
        try (Cursor c = getReadableDatabase().rawQuery(sql, a)) {
            return c.moveToFirst() ? c.getDouble(0) : 0;
        }
    }

    /** Total cost of all time for one vehicle (or all vehicles). */
    public double getTotalCost(long vehicleId) {
        return getTotalCost(vehicleId, LocalDate.of(1900, 1, 1), LocalDate.of(9999, 12, 31));
    }

    /** Cost of services and fuel in each month (index 0 = January) of one year. */
    public double[] getMonthlyCosts(long vehicleId, int year) {
        double[] months = new double[12];
        String sql = "SELECT CAST(strftime('%m', cost_date) AS INTEGER) AS month, SUM(cost) FROM (" + ALL_COSTS
                + ") WHERE strftime('%Y', cost_date) = ?";
        String[] a = {String.valueOf(year)};
        if (vehicleId != ALL_VEHICLES) {
            sql += " AND vehicle_id = ?";
            a = new String[]{String.valueOf(year), String.valueOf(vehicleId)};
        }
        sql += " GROUP BY month ORDER BY month";
        try (Cursor c = getReadableDatabase().rawQuery(sql, a)) {
            while (c.moveToNext()) {
                int m = c.getInt(0);
                if (m >= 1 && m <= 12) months[m - 1] = c.getDouble(1);
            }
        }
        return months;
    }

    /** Years that have at least one service or fill-up, newest first (always includes the current year). */
    public List<Integer> getYearsWithRecords() {
        List<Integer> years = new ArrayList<>();
        int thisYear = DateUtils.today().getYear();
        years.add(thisYear);
        try (Cursor c = getReadableDatabase().rawQuery("SELECT DISTINCT CAST(strftime('%Y', cost_date) AS INTEGER) AS y FROM ("
                + ALL_COSTS + ") ORDER BY y DESC", null)) {
            while (c.moveToNext()) {
                int y = c.getInt(0);
                if (y != thisYear && y > 0) years.add(y);
            }
        }
        return years;
    }

    private static String[] args(long id) {
        return new String[]{String.valueOf(id)};
    }
}
