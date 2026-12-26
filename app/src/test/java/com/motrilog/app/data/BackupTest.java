package com.motrilog.app.data;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;

import com.motrilog.app.DatabaseTest;
import com.motrilog.app.model.MaintenanceRecord;
import com.motrilog.app.model.Reminder;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.ui.SettingsActivity;
import com.motrilog.app.util.DateUtils;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowContentResolver;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

@RunWith(RobolectricTestRunner.class)
public class BackupTest extends DatabaseTest {

    private static final byte[] PHOTO = {1, 2, 3, 4, 5, 6, 7, 8};
    /** The file that the user picked in the system file picker. */
    private static final Uri FILE = Uri.parse("content://files/backup.zip");

    private byte[] file; // the contents of FILE
    private SharedPreferences prefs;
    private File photoFolder;

    @Before
    public void createFiles() {
        prefs = context.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE);
        photoFolder = new File(context.getFilesDir(), "receipts");
        photoFolder.mkdirs();
        ShadowContentResolver resolver = Shadows.shadowOf(context.getContentResolver());
        resolver.registerInputStreamSupplier(FILE, () -> new ByteArrayInputStream(file));
        resolver.registerOutputStreamSupplier(FILE, () -> new ByteArrayOutputStream() {
            @Override
            public void close() {
                file = toByteArray();
            }
        });
    }

    // ------------------------------------------------------------------ save and restore

    @Test
    public void restoreBringsEverythingBack() throws Exception {
        addSampleData("receipt_1.jpg");
        prefs.edit().putInt(SettingsActivity.KEY_ODOMETER_DAY, 12).apply();
        String before = allRows();
        Backup.save(context, FILE);

        // The new phone: nothing but one other car, with its own receipt.
        db.deleteVehicle(1);
        addSampleData("receipt_9.jpg");
        prefs.edit().clear().apply();
        Backup.restore(context, FILE);

        assertEquals(before, allRows());
        assertEquals(12, prefs.getInt(SettingsActivity.KEY_ODOMETER_DAY, 0));
        File photo = new File(db.getRecordsForVehicle(1).get(0).receiptPhotoPath);
        assertArrayEquals(PHOTO, Files.readAllBytes(photo.toPath()));
        assertArrayEquals("only the restored photo is left", new File[]{photo}, photoFolder.listFiles());
    }

    @Test
    public void describeCountsTheRowsWithoutChangingAnything() throws Exception {
        addSampleData("receipt_1.jpg");
        Backup.save(context, FILE);
        db.deleteVehicle(1);

        Backup.Summary s = Backup.describe(context, FILE);
        assertEquals(DateUtils.today(), s.createdOn);
        assertEquals(1, s.vehicles);
        assertEquals(1, s.records);
        assertEquals(2, s.fuelEntries);
        assertEquals(1, s.reminders);
        assertTrue(db.getAllVehicles().isEmpty());
    }

    @Test
    public void anEmptyAppCanBeSavedAndRestored() throws Exception {
        Backup.save(context, FILE);
        addVehicle(100);
        Backup.restore(context, FILE);
        assertTrue(db.getAllVehicles().isEmpty());
    }

    @Test
    public void aLostPhotoDoesNotStopTheBackup() throws Exception {
        addSampleData("receipt_1.jpg");
        assertTrue(new File(photoFolder, "receipt_1.jpg").delete());
        Backup.save(context, FILE);
        Backup.restore(context, FILE);
        assertEquals(1, db.getRecordsForVehicle(1).size());
        assertNull(db.getRecordsForVehicle(1).get(0).receiptPhotoPath);
    }

    @Test
    public void aBackupOfAnOlderVersionCanBeRestored() throws Exception {
        addVehicle(50_000);
        Backup.save(context, FILE);
        // Version 1 had no fuel log and no km per month.
        editJson("\"db_version\":" + DatabaseHelper.DB_VERSION, "\"db_version\":1");
        editJson("\"fuel_entries\":[],", "");
        editJson(",\"monthly_km\":1500", "");
        db.deleteVehicle(1);

        Backup.restore(context, FILE);
        Vehicle car = db.getVehicle(1);
        assertEquals(50_000, car.currentOdometer);
        assertEquals(0, car.monthlyKm);
    }

    // ------------------------------------------------------------------ files that must be refused

    @Test
    public void otherFilesAreRefused() throws Exception {
        file = "Not a zip".getBytes(StandardCharsets.UTF_8);
        assertRefused(Backup.InvalidException.class);

        ByteArrayOutputStream zip = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(zip)) {
            out.putNextEntry(new ZipEntry("photo.jpg"));
            out.write(PHOTO);
        }
        file = zip.toByteArray();
        assertRefused(Backup.InvalidException.class);
    }

    @Test
    public void aBackupOfANewerVersionIsRefused() throws Exception {
        Backup.save(context, FILE);
        editJson("\"db_version\":" + DatabaseHelper.DB_VERSION, "\"db_version\":" + (DatabaseHelper.DB_VERSION + 1));
        assertRefused(Backup.NewerVersionException.class);
    }

    @Test
    public void damagedRowsAreRefused() throws Exception {
        addSampleData("receipt_1.jpg");
        Backup.save(context, FILE);
        byte[] good = file;

        editJson("2026-01-20", "20 January"); // a date the app cannot read
        assertRefused(Backup.InvalidException.class);

        file = good;
        editJson("\"vehicle_id\":1", "\"vehicle_id\":7"); // a car that is not in the file
        assertRefused(Backup.InvalidException.class);

        file = good;
        editJson("receipt_1.jpg", "receipt_2.jpg"); // a photo that is not in the file
        assertRefused(Backup.InvalidException.class);
    }

    @Test
    public void aFileThatWasCutOffIsRefused() throws Exception {
        addSampleData("receipt_1.jpg");
        Backup.save(context, FILE);
        byte[] good = file;
        for (int size : new int[]{0, 10, good.length / 4, good.length / 2}) {
            file = Arrays.copyOf(good, size);
            assertRefused(IOException.class);
        }
    }

    /** The backup is not restored, and the data and photos on the phone stay as they were. */
    private void assertRefused(Class<? extends IOException> reason) {
        String rows = allRows();
        String[] photos = photoFolder.list();
        assertThrows(reason, () -> Backup.restore(context, FILE));
        assertEquals(rows, allRows());
        assertArrayEquals(photos, photoFolder.list());
    }

    // ------------------------------------------------------------------ helpers

    /** One car with a service (and its receipt photo), two fill-ups and a reminder. */
    private void addSampleData(String photoName) throws IOException {
        long car = addVehicle(50_000);
        File photo = new File(photoFolder, photoName);
        Files.write(photo.toPath(), PHOTO);
        MaintenanceRecord oil = new MaintenanceRecord();
        oil.vehicleId = car;
        oil.serviceType = "oil_change";
        oil.serviceDate = "2026-01-10";
        oil.odometer = 50_100;
        oil.cost = 149.5;
        oil.workshopName = "ورشة النخيل \"1\"";
        oil.notes = "";
        oil.receiptPhotoPath = photo.getAbsolutePath();
        db.insertRecord(oil);
        addFuel(car, "2026-01-12", 50_200, 40, 93);
        addFuel(car, "2026-01-20", 50_700, 42.35, 98.68);

        Reminder r = new Reminder();
        r.vehicleId = car;
        r.type = Reminder.TYPE_MAINTENANCE;
        r.title = "oil_change";
        r.dueOdometer = 60_100;
        r.repeatKm = 10_000;
        r.active = true;
        db.insertReminder(r);
    }

    /** Every row of every table as text, with the photo as its content instead of its path. */
    private String allRows() {
        StringBuilder sb = new StringBuilder();
        for (String table : DatabaseHelper.TABLES) {
            try (Cursor c = db.getReadableDatabase().query(table, null, null, null, null, null, "id")) {
                while (c.moveToNext()) {
                    sb.append(table);
                    for (int i = 0; i < c.getColumnCount(); i++) {
                        boolean photo = c.getColumnName(i).equals("receipt_photo_path") && !c.isNull(i);
                        sb.append('|').append(c.getType(i)).append(photo ? "photo" : c.getString(i));
                    }
                    sb.append('\n');
                }
            }
        }
        return sb.toString();
    }

    /** Changes text in the backup's JSON and keeps the photos. */
    private void editJson(String from, String to) throws IOException {
        ByteArrayOutputStream edited = new ByteArrayOutputStream();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(file));
             ZipOutputStream out = new ZipOutputStream(edited)) {
            for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                byte[] content = in.readAllBytes();
                if (e.getName().equals("backup.json")) {
                    String json = new String(content, StandardCharsets.UTF_8);
                    assertFalse("nothing to change: " + from, json.replace(from, to).equals(json));
                    content = json.replace(from, to).getBytes(StandardCharsets.UTF_8);
                }
                out.putNextEntry(new ZipEntry(e.getName()));
                out.write(content);
            }
        }
        file = edited.toByteArray();
    }
}
