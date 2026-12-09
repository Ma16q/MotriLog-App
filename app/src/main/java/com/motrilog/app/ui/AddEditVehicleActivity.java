package com.motrilog.app.ui;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.motrilog.app.R;
import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.databinding.ActivityAddEditVehicleBinding;
import com.motrilog.app.model.Reminder;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.reminder.ReminderScheduler;
import com.motrilog.app.util.AppExecutors;
import com.motrilog.app.util.CarCatalog;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.Format;
import com.motrilog.app.util.OdometerInput;

/** Form to add a new vehicle or edit an existing one. */
public class AddEditVehicleActivity extends BaseActivity {

    private ActivityAddEditVehicleBinding b;
    private DatabaseHelper db;
    private Vehicle vehicle; // null when adding
    private OdometerInput odometer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityAddEditVehicleBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        db = DatabaseHelper.getInstance(this);

        long id = getIntent().getLongExtra(EXTRA_VEHICLE_ID, -1);
        if (id > 0) vehicle = db.getVehicle(id);
        enableUp(vehicle == null ? R.string.title_add_vehicle : R.string.title_edit_vehicle);
        odometer = new OdometerInput(b.odometerInput, R.string.hint_odometer);

        // Suggestions: common makes in Saudi Arabia, and the models of the chosen make.
        b.etMake.setSimpleItems(CarCatalog.makeSuggestions(this));
        b.etMake.setOnItemClickListener((parent, view, position, rowId) -> {
            // "تويوتا (Toyota)" -> keep "تويوتا" in the field; it is saved as "Toyota".
            b.etMake.setText(CarCatalog.fromSuggestion(String.valueOf(parent.getItemAtPosition(position))), false);
            updateModels();
        });
        b.etMake.setOnFocusChangeListener((view, hasFocus) -> {
            if (!hasFocus) updateModels();
        });

        if (vehicle != null && savedInstanceState == null) {
            b.etMake.setText(CarCatalog.localizedMake(this, vehicle.make), false);
            b.etModel.setText(vehicle.model, false);
            updateModels();
            b.etYear.setText(vehicle.year > 0 ? String.valueOf(vehicle.year) : "");
            b.etPlate.setText(vehicle.plateNumber);
            b.etColor.setText(vehicle.color);
            odometer.setKm(vehicle.currentOdometer);
            odometer.enableQuickAdd();
            b.etMonthlyKm.setText(vehicle.monthlyKm > 0 ? String.valueOf(vehicle.monthlyKm) : "");
        }
        b.btnSave.setOnClickListener(v -> save());
    }

    private void updateModels() {
        b.etModel.setSimpleItems(CarCatalog.models(text(b.etMake.getText())));
    }

    private void save() {
        String make = text(b.etMake.getText());
        String model = text(b.etModel.getText());
        long year = Format.parseLong(b.etYear.getText());
        long km = odometer.getKm();
        int maxYear = DateUtils.today().getYear() + 1;

        b.tilMake.setError(TextUtils.isEmpty(make) ? getString(R.string.error_required) : null);
        b.tilModel.setError(TextUtils.isEmpty(model) ? getString(R.string.error_required) : null);
        boolean yearOk = text(b.etYear.getText()).isEmpty() || (year >= 1950 && year <= maxYear);
        b.tilYear.setError(yearOk ? null : getString(R.string.error_year, maxYear));
        boolean odoOk = vehicle == null || km >= vehicle.currentOdometer;
        odometer.setError(odoOk ? null
                : getString(R.string.error_odometer_lower, Format.km(this, vehicle.currentOdometer)));
        if (TextUtils.isEmpty(make) || TextUtils.isEmpty(model) || !yearOk || !odoOk) return;

        Vehicle v = vehicle != null ? vehicle : new Vehicle();
        v.make = CarCatalog.normalizeMake(make);
        v.model = model;
        v.year = (int) year;
        v.plateNumber = text(b.etPlate.getText());
        v.color = text(b.etColor.getText());
        v.currentOdometer = km;
        v.monthlyKm = (int) Math.min(Format.parseLong(b.etMonthlyKm.getText()), 50_000);
        boolean isNew = vehicle == null;
        android.content.Context app = getApplicationContext();
        // Saved on the background thread; the previous screen reloads after it (same thread).
        AppExecutors.db(() -> {
            if (isNew) {
                db.insertVehicle(v);
            } else {
                db.updateVehicle(v);
                ReminderScheduler.scheduleAll(app); // mileage estimates may change
            }
        });
        finish();
    }

    private void confirmDelete() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_vehicle_title)
                .setMessage(R.string.delete_vehicle_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    android.content.Context app = getApplicationContext();
                    long id = vehicle.id;
                    AppExecutors.db(() -> {
                        for (Reminder r : db.getRemindersForVehicle(id)) {
                            ReminderScheduler.cancel(app, r.id);
                        }
                        db.deleteVehicle(id);
                    });
                    setResult(RESULT_FIRST_USER); // tells VehicleDetailsActivity to close
                    finish();
                })
                .show();
    }

    private static String text(CharSequence s) {
        return s == null ? "" : s.toString().trim();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        if (vehicle != null) getMenuInflater().inflate(R.menu.menu_delete, menu);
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
