package com.motrilog.app.ui;

import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.google.android.material.textfield.TextInputLayout;
import com.motrilog.app.R;
import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.databinding.ActivityAddEditReminderBinding;
import com.motrilog.app.model.Reminder;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.reminder.ReminderScheduler;
import com.motrilog.app.util.AppExecutors;
import com.motrilog.app.util.CarCatalog;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.Format;
import com.motrilog.app.util.OdometerInput;
import com.motrilog.app.util.ServiceTypes;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Form to create or edit a date-based and/or mileage-based reminder. */
public class AddEditReminderActivity extends BaseActivity {

    /** Document reminders shown before the service types in the "Reminder for" list. */
    private static final String[] DOCUMENT_TYPES = {
            Reminder.TYPE_INSPECTION, Reminder.TYPE_REGISTRATION, Reminder.TYPE_INSURANCE};
    private static final int[] DOCUMENT_LABELS = {
            R.string.rt_inspection, R.string.rt_registration, R.string.rt_insurance};
    private static final int DOCUMENT_REPEAT_DAYS = 365;

    private static final String STATE_VEHICLE = "vehicle";
    private static final String STATE_KIND = "kind";
    private static final String STATE_DUE_DATE = "due_date";

    private ActivityAddEditReminderBinding b;
    private DatabaseHelper db;
    private Reminder reminder; // null when adding
    private List<Vehicle> vehicles;
    private Vehicle selectedVehicle;
    private int selectedKind = -1;
    private LocalDate dueDate;
    private OdometerInput dueOdometer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityAddEditReminderBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        db = DatabaseHelper.getInstance(this);

        long id = getIntent().getLongExtra(EXTRA_REMINDER_ID, -1);
        if (id > 0) reminder = db.getReminder(id);
        enableUp(reminder == null ? R.string.title_add_reminder : R.string.title_edit_reminder);
        dueOdometer = new OdometerInput(b.dueOdometerInput, R.string.hint_due_odometer);

        vehicles = db.getAllVehicles();
        if (vehicles.isEmpty()) {
            Toast.makeText(this, R.string.error_add_vehicle_first, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        // Vehicle list
        String[] names = new String[vehicles.size()];
        for (int i = 0; i < names.length; i++) {
            Vehicle v = vehicles.get(i);
            names[i] = CarCatalog.vehicleName(this, v.make, v.model, v.year) + (v.plateNumber == null || v.plateNumber.isEmpty() ? "" : " (" + v.plateNumber + ")");
        }
        b.dropVehicle.setSimpleItems(names);
        b.dropVehicle.setOnItemClickListener((p, v, pos, i) -> {
            selectedVehicle = vehicles.get(pos);
            b.tilVehicle.setError(null);
            updateOdometerInfo();
        });

        // "Reminder for" list: documents, then service types
        List<String> kinds = new ArrayList<>();
        for (int res : DOCUMENT_LABELS) kinds.add(getString(res));
        for (String s : ServiceTypes.labels(this)) kinds.add(s);
        b.dropKind.setSimpleItems(kinds.toArray(new String[0]));
        b.dropKind.setOnItemClickListener((p, v, pos, i) -> {
            selectedKind = pos;
            b.tilKind.setError(null);
            if (reminder == null) applyDefaults();
        });

        // Due date with a "clear" icon
        b.etDueDate.setOnClickListener(v -> DateUtils.pickDate(this, dueDate, d -> {
            dueDate = d;
            b.etDueDate.setText(DateUtils.display(d));
            b.tilDueDate.setError(null);
        }));
        b.tilDueDate.setEndIconMode(TextInputLayout.END_ICON_CUSTOM);
        b.tilDueDate.setEndIconDrawable(R.drawable.ic_clear);
        b.tilDueDate.setEndIconContentDescription(R.string.clear);
        b.tilDueDate.setEndIconOnClickListener(v -> {
            dueDate = null;
            b.etDueDate.setText("");
        });

        if (reminder != null) {
            fillFrom(reminder);
        } else {
            long preselect = getIntent().getLongExtra(EXTRA_VEHICLE_ID, -1);
            int index = 0;
            for (int i = 0; i < vehicles.size(); i++) if (vehicles.get(i).id == preselect) index = i;
            selectedVehicle = vehicles.get(index);
            b.dropVehicle.setText(names[index], false);
        }
        // After the screen turns: what was chosen. The fields put back what was typed in them by themselves.
        if (savedInstanceState != null) {
            long chosenVehicle = savedInstanceState.getLong(STATE_VEHICLE, -1);
            for (Vehicle v : vehicles) if (v.id == chosenVehicle) selectedVehicle = v;
            selectedKind = savedInstanceState.getInt(STATE_KIND, selectedKind);
            dueDate = DateUtils.parse(savedInstanceState.getString(STATE_DUE_DATE));
        }
        updateOdometerInfo();
        b.btnSave.setOnClickListener(v -> save());
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong(STATE_VEHICLE, selectedVehicle != null ? selectedVehicle.id : -1);
        out.putInt(STATE_KIND, selectedKind);
        out.putString(STATE_DUE_DATE, dueDate != null ? dueDate.toString() : null);
    }

    private void fillFrom(Reminder r) {
        for (int i = 0; i < vehicles.size(); i++) {
            if (vehicles.get(i).id == r.vehicleId) {
                selectedVehicle = vehicles.get(i);
                b.dropVehicle.setText(b.dropVehicle.getAdapter().getItem(i).toString(), false);
            }
        }
        selectedKind = kindIndex(r);
        if (selectedKind >= 0) b.dropKind.setText(b.dropKind.getAdapter().getItem(selectedKind).toString(), false);
        dueDate = DateUtils.parse(r.dueDate);
        b.etDueDate.setText(DateUtils.display(dueDate));
        dueOdometer.setKm(r.dueOdometer);
        b.etRepeatDays.setText(r.repeatDays > 0 ? String.valueOf(r.repeatDays) : "");
        b.etRepeatKm.setText(r.repeatKm > 0 ? String.valueOf(r.repeatKm) : "");
    }

    private int kindIndex(Reminder r) {
        for (int i = 0; i < DOCUMENT_TYPES.length; i++) if (DOCUMENT_TYPES[i].equals(r.type)) return i;
        for (int i = 0; i < ServiceTypes.ALL.size(); i++) {
            if (ServiceTypes.ALL.get(i).key.equals(r.title)) return DOCUMENT_TYPES.length + i;
        }
        return -1;
    }

    /** Fills repeat interval and first due date/mileage from the default life span. */
    private void applyDefaults() {
        int days;
        int km;
        if (selectedKind < DOCUMENT_TYPES.length) {
            days = DOCUMENT_REPEAT_DAYS;
            km = 0;
        } else {
            ServiceTypes.Type t = ServiceTypes.ALL.get(selectedKind - DOCUMENT_TYPES.length);
            days = t.defaultDays;
            km = t.defaultKm;
        }
        b.etRepeatDays.setText(days > 0 ? String.valueOf(days) : "");
        b.etRepeatKm.setText(km > 0 ? String.valueOf(km) : "");
        if (selectedKind >= DOCUMENT_TYPES.length) {
            // Maintenance: first reminder after one interval from today
            dueDate = days > 0 ? DateUtils.today().plusDays(days) : null;
            b.etDueDate.setText(DateUtils.display(dueDate));
            long odo = selectedVehicle != null ? selectedVehicle.currentOdometer : 0;
            dueOdometer.setKm(km > 0 && odo > 0 ? odo + km : 0);
        } else {
            // Documents: the user enters the expiry date
            dueDate = null;
            b.etDueDate.setText("");
            dueOdometer.setKm(0);
        }
    }

    private void updateOdometerInfo() {
        if (selectedVehicle == null) return;
        long id = selectedVehicle.id;
        long recorded = selectedVehicle.currentOdometer;
        loadInBackground(() -> db.getDrivingStats(id), s -> {
            String text = getString(R.string.current_odometer_is, Format.km(this, recorded));
            if (s.hasRate()) {
                text += "  •  " + getString(R.string.average_per_day, String.format(Locale.getDefault(), "%.0f", s.kmPerDay));
                long estimated = s.estimatedOdometer();
                if (estimated > recorded) {
                    text += "\n" + getString(R.string.odometer_estimated_today, Format.km(this, estimated));
                }
            }
            b.tvOdometerInfo.setText(text);
        });
    }

    private void save() {
        long dueKm = dueOdometer.getKm();
        b.tilVehicle.setError(selectedVehicle == null ? getString(R.string.error_required) : null);
        b.tilKind.setError(selectedKind < 0 ? getString(R.string.error_required) : null);
        boolean hasDue = dueDate != null || dueKm > 0;
        b.tilDueDate.setError(hasDue ? null : getString(R.string.error_due_needed));
        if (selectedVehicle == null || selectedKind < 0 || !hasDue) return;

        Reminder r = reminder != null ? reminder : new Reminder();
        r.vehicleId = selectedVehicle.id;
        if (selectedKind < DOCUMENT_TYPES.length) {
            r.type = DOCUMENT_TYPES[selectedKind];
            r.title = r.type;
        } else {
            r.type = Reminder.TYPE_MAINTENANCE;
            r.title = ServiceTypes.ALL.get(selectedKind - DOCUMENT_TYPES.length).key;
        }
        r.dueDate = dueDate != null ? dueDate.toString() : null;
        r.dueOdometer = dueKm;
        r.repeatDays = (int) Format.parseLong(b.etRepeatDays.getText());
        r.repeatKm = (int) Format.parseLong(b.etRepeatKm.getText());
        r.active = true;
        r.notified = false;
        r.vehicleOdometer = selectedVehicle.currentOdometer;

        boolean isNew = reminder == null;
        android.content.Context app = getApplicationContext();
        AppExecutors.db(() -> {
            if (isNew) db.insertReminder(r);
            else db.updateReminder(r);
            ReminderScheduler.schedule(app, r, db.getDrivingStats(r.vehicleId));
        });
        finish();
    }

    private void confirmDelete() {
        showDeleteDialog(R.string.delete_reminder_title, R.string.delete_reminder_message, () -> {
            long id = reminder.id;
            ReminderScheduler.cancel(this, id);
            AppExecutors.db(() -> db.deleteReminder(id));
            finish();
        });
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        if (reminder != null) getMenuInflater().inflate(R.menu.menu_delete, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_delete) {
            confirmDelete();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
