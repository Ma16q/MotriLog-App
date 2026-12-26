package com.motrilog.app.report;

import android.graphics.Bitmap;

import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.data.FuelStats;
import com.motrilog.app.model.MaintenanceRecord;
import com.motrilog.app.model.OdometerReading;
import com.motrilog.app.model.Reminder;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.ServiceTypes;

import java.io.File;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What the buyer of a car is told about it: only what was written in the app, never an estimate. */
public final class CarHistory {

    /** A service typed within this many days of its date was written at the time, not from memory before the sale. */
    private static final int ON_TIME_DAYS = 7;
    /** Shorter than this, the readings do not say how far the car goes in a month. */
    private static final int MONTH_DAYS = 30;
    /** Long side of a receipt photo in the report, in pixels: small text stays readable, and the file stays small. */
    private static final int PHOTO_SIZE = 1100;

    /** The newest service of one type, and when the next one is due. */
    public static final class Latest {
        public final MaintenanceRecord record;
        /** Null when no reminder is on for this type. */
        public final Reminder next;

        private Latest(MaintenanceRecord record, Reminder next) {
            this.record = record;
            this.next = next;
        }
    }

    public final Vehicle vehicle;
    /** Newest first. */
    public final List<MaintenanceRecord> records;
    /** Services whose receipt photo is on this phone, newest first. */
    public final List<MaintenanceRecord> withReceipt = new ArrayList<>();
    /** One for each type that has a life span, so not for repairs. */
    public final List<Latest> latest = new ArrayList<>();
    /** Inspection, registration and insurance with a renewal date. */
    public final List<Reminder> documents = new ArrayList<>();
    /** Oldest first. */
    public final List<OdometerReading> readings;
    /** Readings that cannot be right together with the others: the odometer would have gone down. */
    public final List<OdometerReading> oddReadings;
    /** The day of the highest reading. */
    public final LocalDate odometerDate;
    /** 0 when it is not known yet. */
    public final long kmPerMonth;
    /** 0 when it is not known yet. */
    public final double kmPerLiter;

    private final Map<Long, Bitmap> photos = new HashMap<>(); // by service, null when a photo cannot be opened

    /** Reads everything from the database; call it on the background thread. Null when the car is gone. */
    public static CarHistory load(DatabaseHelper db, long vehicleId) {
        Vehicle vehicle = db.getVehicle(vehicleId);
        return vehicle == null ? null : new CarHistory(db, vehicle);
    }

    private CarHistory(DatabaseHelper db, Vehicle vehicle) {
        this.vehicle = vehicle;
        records = db.getRecordsForVehicle(vehicle.id);
        for (MaintenanceRecord r : records) {
            if (r.receiptPhotoPath != null && new File(r.receiptPhotoPath).isFile()) withReceipt.add(r);
        }

        List<Reminder> reminders = db.getRemindersForVehicle(vehicle.id);
        for (Reminder r : reminders) {
            if (r.active && r.isDocument() && r.dueDate != null) documents.add(r);
        }
        for (ServiceTypes.Type type : ServiceTypes.ALL) {
            MaintenanceRecord newest = type.hasDefaultInterval() ? newestOf(type.key) : null;
            if (newest != null) latest.add(new Latest(newest, nextOf(type.key, reminders)));
        }

        readings = db.getOdometerReadings(vehicle.id);
        oddReadings = findOddReadings(readings);
        odometerDate = db.getDrivingStats(vehicle.id).lastReadingDate;
        kmPerMonth = kmPerMonth(readings, oddReadings);
        kmPerLiter = new FuelStats(db.getFuelEntries(vehicle.id)).average();
    }

    private MaintenanceRecord newestOf(String type) {
        for (MaintenanceRecord r : records) {
            if (type.equals(r.serviceType)) return r;
        }
        return null;
    }

    private static Reminder nextOf(String type, List<Reminder> reminders) {
        for (Reminder r : reminders) {
            if (r.active && !r.isDocument() && type.equals(r.title)) return r;
        }
        return null;
    }

    /** True when the date has passed or the odometer has reached it. Unlike the app's reminders, this estimates nothing. */
    public boolean isOverdue(Reminder r) {
        LocalDate due = DateUtils.parse(r.dueDate);
        return (due != null && due.isBefore(DateUtils.today()))
                || (r.dueOdometer > 0 && r.dueOdometer <= vehicle.currentOdometer);
    }

    /** False when no service says when it was typed, because they are all from before the app kept it. */
    public boolean knowsWhenTyped() {
        for (MaintenanceRecord r : records) {
            if (r.recordedOn != null) return true;
        }
        return false;
    }

    public int typedOnTime() {
        int count = 0;
        for (MaintenanceRecord r : records) {
            LocalDate typed = DateUtils.parse(r.recordedOn);
            LocalDate done = DateUtils.parse(r.serviceDate);
            if (typed != null && done != null && ChronoUnit.DAYS.between(done, typed) <= ON_TIME_DAYS) count++;
        }
        return count;
    }

    public double totalCost() {
        double sum = 0;
        for (MaintenanceRecord r : records) sum += r.cost;
        return sum;
    }

    public boolean hasNotes() {
        for (MaintenanceRecord r : records) {
            if (r.notes != null && !r.notes.isEmpty()) return true;
        }
        return false;
    }

    /** The receipt photo, or null when it cannot be opened. Read once, because the seller may change the report many times. */
    Bitmap photo(MaintenanceRecord r) {
        if (!photos.containsKey(r.id)) photos.put(r.id, ReceiptPhoto.load(r.receiptPhotoPath, PHOTO_SIZE));
        return photos.get(r.id);
    }

    private static long kmPerMonth(List<OdometerReading> readings, List<OdometerReading> oddReadings) {
        List<OdometerReading> good = new ArrayList<>(readings);
        good.removeAll(oddReadings);
        if (good.isEmpty()) return 0;
        OdometerReading first = good.get(0);
        OdometerReading last = good.get(good.size() - 1);
        long days = ChronoUnit.DAYS.between(DateUtils.parse(first.readingDate), DateUtils.parse(last.readingDate));
        return days < MONTH_DAYS ? 0 : (last.reading - first.reading) * MONTH_DAYS / days;
    }

    /**
     * The fewest readings to leave out so that the odometer never goes down. One mistyped number is then one
     * odd reading, not every reading after it: this keeps the longest run that never goes down.
     */
    static List<OdometerReading> findOddReadings(List<OdometerReading> readings) {
        int n = readings.size();
        int[] length = new int[n]; // of the longest run that ends here
        int[] before = new int[n]; // the reading before this one in that run, or -1
        int end = -1;
        for (int i = 0; i < n; i++) {
            length[i] = 1;
            before[i] = -1;
            for (int j = 0; j < i; j++) {
                if (readings.get(j).reading <= readings.get(i).reading && length[j] + 1 > length[i]) {
                    length[i] = length[j] + 1;
                    before[i] = j;
                }
            }
            if (end < 0 || length[i] >= length[end]) end = i;
        }
        List<OdometerReading> odd = new ArrayList<>(readings);
        for (int i = end; i >= 0; i = before[i]) odd.remove(readings.get(i));
        return odd;
    }
}
