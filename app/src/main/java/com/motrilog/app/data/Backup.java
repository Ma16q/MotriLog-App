package com.motrilog.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.net.Uri;
import android.provider.DocumentsContract;

import com.motrilog.app.model.Reminder;
import com.motrilog.app.reminder.ReminderScheduler;
import com.motrilog.app.ui.SettingsActivity;
import com.motrilog.app.util.DateUtils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Saves everything the app keeps to one zip file and brings it back. The zip starts with
 * backup.json (the rows of every table and the odometer reminder day), then the receipt photos.
 * The user picks the file in the system file picker, so no storage permission is needed.
 * Call these methods on the database thread.
 */
public final class Backup {

    /** The file is not a MotriLog backup, or it is damaged. */
    public static class InvalidException extends IOException {
        InvalidException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** The backup was saved by a newer version of the app. */
    public static class NewerVersionException extends IOException {
    }

    private static final String APP = "com.motrilog.app";
    private static final String JSON_ENTRY = "backup.json";
    /** Folder of the photos, in the zip and in the app's files (see AddEditRecordActivity). */
    private static final String PHOTO_FOLDER = "receipts";
    private static final String PHOTO_COLUMN = "receipt_photo_path";
    /** Far more than a lifetime of records needs; stops a damaged file from filling the memory. */
    private static final int MAX_JSON_BYTES = 20_000_000;

    private Backup() {
    }

    // ------------------------------------------------------------------ save

    public static void save(Context c, Uri target) throws IOException {
        Set<File> photos = new LinkedHashSet<>();
        byte[] json;
        try {
            json = toJson(c, photos).toString().getBytes(StandardCharsets.UTF_8);
        } catch (JSONException e) {
            throw new IOException(e);
        }

        // "t" empties the file first, when the user picked one that already exists.
        OutputStream out = c.getContentResolver().openOutputStream(target, "wt");
        if (out == null) throw new FileNotFoundException(target.toString());
        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(out))) {
            zip.putNextEntry(new ZipEntry(JSON_ENTRY));
            zip.write(json);
            for (File photo : photos) {
                zip.putNextEntry(new ZipEntry(PHOTO_FOLDER + "/" + photo.getName()));
                Files.copy(photo.toPath(), zip);
            }
        } catch (IOException | RuntimeException e) {
            deleteUnfinished(c, target);
            throw e;
        }
    }

    private static JSONObject toJson(Context c, Set<File> photos) throws JSONException {
        SQLiteDatabase db = DatabaseHelper.getInstance(c).getReadableDatabase();
        JSONObject tables = new JSONObject();
        for (String table : DatabaseHelper.TABLES) {
            JSONArray rows = new JSONArray();
            try (Cursor cursor = db.query(table, null, null, null, null, null, "id")) {
                while (cursor.moveToNext()) rows.put(toJson(cursor, photos));
            }
            tables.put(table, rows);
        }
        return new JSONObject()
                .put("app", APP)
                .put("db_version", DatabaseHelper.DB_VERSION)
                .put("created_on", DateUtils.today().toString())
                .put("odometer_day", prefs(c).getInt(SettingsActivity.KEY_ODOMETER_DAY, SettingsActivity.DEFAULT_ODOMETER_DAY))
                .put("tables", tables);
    }

    /** One row as {column: value}. A photo is written as its file name, because folders differ between phones. */
    private static JSONObject toJson(Cursor c, Set<File> photos) throws JSONException {
        JSONObject row = new JSONObject();
        for (int i = 0; i < c.getColumnCount(); i++) {
            Object value;
            switch (c.getType(i)) {
                case Cursor.FIELD_TYPE_INTEGER:
                    value = c.getLong(i);
                    break;
                case Cursor.FIELD_TYPE_FLOAT:
                    value = c.getDouble(i);
                    break;
                case Cursor.FIELD_TYPE_STRING:
                    value = c.getString(i);
                    break;
                default:
                    value = JSONObject.NULL;
            }
            if (c.getColumnName(i).equals(PHOTO_COLUMN) && value != JSONObject.NULL) {
                File photo = new File((String) value);
                if (photo.isFile()) photos.add(photo);
                value = photo.isFile() ? photo.getName() : JSONObject.NULL;
            }
            row.put(c.getColumnName(i), value);
        }
        return row;
    }

    /** A half-written file would look like a good backup, so it is removed. */
    private static void deleteUnfinished(Context c, Uri target) {
        try {
            DocumentsContract.deleteDocument(c.getContentResolver(), target);
        } catch (IOException | RuntimeException e) {
            // Not every storage app allows it; the user already sees that saving failed.
        }
    }

    // ------------------------------------------------------------------ restore

    /** What a backup contains, to show before it replaces the current data. */
    public static class Summary {
        public final LocalDate createdOn;
        public final int vehicles;
        public final int records;
        public final int fuelEntries;
        public final int reminders;

        private Summary(Contents contents) {
            createdOn = contents.createdOn;
            vehicles = contents.rows.get(DatabaseHelper.T_VEHICLES).size();
            records = contents.rows.get(DatabaseHelper.T_RECORDS).size();
            fuelEntries = contents.rows.get(DatabaseHelper.T_FUEL).size();
            reminders = contents.rows.get(DatabaseHelper.T_REMINDERS).size();
        }
    }

    /** The checked contents of backup.json. */
    private static class Contents {
        LocalDate createdOn;
        int odometerDay;
        final Map<String, List<ContentValues>> rows = new HashMap<>();
        final Set<String> photoNames = new HashSet<>();
    }

    /** Reads and checks a backup without changing anything. */
    public static Summary describe(Context c, Uri source) throws IOException {
        try (ZipInputStream zip = open(c, source)) {
            return new Summary(readContents(c, zip));
        }
    }

    /**
     * Replaces all data with the backup. The rows are written in one transaction after the whole
     * file was read, so if anything fails the current data stays as it was.
     */
    public static void restore(Context c, Uri source) throws IOException {
        DatabaseHelper helper = DatabaseHelper.getInstance(c);
        File folder = new File(c.getFilesDir(), PHOTO_FOLDER);
        Map<String, File> photos = new HashMap<>(); // name in the backup -> its copy on this phone
        List<Reminder> oldReminders = helper.getAllReminders();
        Contents contents;
        try {
            try (ZipInputStream zip = open(c, source)) {
                contents = readContents(c, zip);
                copyPhotos(zip, contents.photoNames, folder, photos);
            }
            replaceRows(helper.getWritableDatabase(), contents, photos);
        } catch (SQLiteException e) {
            deleteAll(photos.values());
            throw new InvalidException("The rows do not fit the tables", e);
        } catch (IOException | RuntimeException e) {
            deleteAll(photos.values());
            throw e;
        }

        // The backup is in place: tidy up what belonged to the old data.
        File[] files = folder.listFiles(file -> !photos.containsValue(file));
        if (files != null) deleteAll(Arrays.asList(files));
        prefs(c).edit().putInt(SettingsActivity.KEY_ODOMETER_DAY, contents.odometerDay).apply();
        for (Reminder r : oldReminders) ReminderScheduler.cancel(c, r.id);
        ReminderScheduler.scheduleAll(c);
    }

    private static ZipInputStream open(Context c, Uri source) throws IOException {
        InputStream in = c.getContentResolver().openInputStream(source);
        if (in == null) throw new FileNotFoundException(source.toString());
        return new ZipInputStream(new BufferedInputStream(in));
    }

    private static Contents readContents(Context c, ZipInputStream zip) throws IOException {
        ZipEntry first = zip.getNextEntry(); // null when the file is not a zip
        if (first == null || !first.getName().equals(JSON_ENTRY)) {
            throw new InvalidException("No " + JSON_ENTRY, null);
        }
        try {
            JSONObject json = new JSONObject(new String(readJsonBytes(zip), StandardCharsets.UTF_8));
            if (!APP.equals(json.getString("app"))) throw new JSONException("Another app");
            if (json.getInt("db_version") > DatabaseHelper.DB_VERSION) throw new NewerVersionException();

            Contents contents = new Contents();
            contents.createdOn = LocalDate.parse(json.getString("created_on"));
            contents.odometerDay = json.getInt("odometer_day");
            if (contents.odometerDay < 1 || contents.odometerDay > 28) throw new JSONException("odometer_day");
            SQLiteDatabase db = DatabaseHelper.getInstance(c).getReadableDatabase();
            JSONObject tables = json.getJSONObject("tables");
            for (String table : DatabaseHelper.TABLES) {
                List<ContentValues> values = new ArrayList<>();
                contents.rows.put(table, values);
                if (!tables.has(table)) continue; // the app got this table after the backup was saved
                JSONArray rows = tables.getJSONArray(table);
                String[] columns = columns(db, table);
                for (int i = 0; i < rows.length(); i++) {
                    values.add(toValues(rows.getJSONObject(i), columns, contents.photoNames));
                }
            }
            return contents;
        } catch (JSONException | DateTimeException e) {
            throw new InvalidException("Bad " + JSON_ENTRY, e);
        }
    }

    private static byte[] readJsonBytes(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16_384];
        for (int n = in.read(buffer); n > 0; n = in.read(buffer)) {
            if (out.size() + n > MAX_JSON_BYTES) throw new InvalidException(JSON_ENTRY + " is too large", null);
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    private static String[] columns(SQLiteDatabase db, String table) {
        try (Cursor c = db.query(table, null, "0", null, null, null, null)) {
            return c.getColumnNames();
        }
    }

    private static ContentValues toValues(JSONObject row, String[] columns, Set<String> photoNames) throws JSONException {
        ContentValues values = new ContentValues();
        for (String column : columns) {
            if (!row.has(column)) continue; // a newer column gets its default value
            if (row.isNull(column)) {
                values.putNull(column);
                continue;
            }
            Object value = row.get(column);
            // The app does not expect a date it cannot read (yyyy-MM-dd), so it is refused here.
            if (column.endsWith("_date")) LocalDate.parse(value.toString());
            if (column.equals(PHOTO_COLUMN)) photoNames.add(value.toString());

            if (value instanceof Double) values.put(column, (Double) value);
            else if (value instanceof Number) values.put(column, ((Number) value).longValue());
            else if (value instanceof String) values.put(column, (String) value);
            else throw new JSONException(column);
        }
        return values;
    }

    /** Copies the photos to new files, so the current photos stay until the rows are replaced. */
    private static void copyPhotos(ZipInputStream zip, Set<String> names, File folder, Map<String, File> copies)
            throws IOException {
        Files.createDirectories(folder.toPath());
        for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
            String name = new File(e.getName()).getName();
            if (!names.contains(name) || copies.containsKey(name)) continue;
            File copy = File.createTempFile("receipt_", ".jpg", folder);
            copies.put(name, copy);
            Files.copy(zip, copy.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        if (!copies.keySet().containsAll(names)) throw new InvalidException("A receipt photo is missing", null);
    }

    private static void replaceRows(SQLiteDatabase db, Contents contents, Map<String, File> photos) {
        db.beginTransaction();
        try {
            db.delete(DatabaseHelper.T_VEHICLES, null, null); // the other tables follow (ON DELETE CASCADE)
            for (String table : DatabaseHelper.TABLES) {
                for (ContentValues row : contents.rows.get(table)) {
                    String photo = row.getAsString(PHOTO_COLUMN);
                    if (photo != null) row.put(PHOTO_COLUMN, photos.get(photo).getAbsolutePath());
                    db.insertOrThrow(table, null, row);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static void deleteAll(Iterable<File> files) {
        for (File file : files) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE);
    }
}
