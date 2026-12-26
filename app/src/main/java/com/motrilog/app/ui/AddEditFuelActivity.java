package com.motrilog.app.ui;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;

import com.motrilog.app.R;
import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.databinding.ActivityAddEditFuelBinding;
import com.motrilog.app.model.FuelEntry;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.reminder.ReminderScheduler;
import com.motrilog.app.util.AppExecutors;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.Format;
import com.motrilog.app.util.OdometerInput;

import java.time.LocalDate;
import java.util.List;

/** Form to add or edit a fill-up. */
public class AddEditFuelActivity extends BaseActivity {

    private static final String STATE_DATE = "date";

    private ActivityAddEditFuelBinding b;
    private DatabaseHelper db;
    private long vehicleId;
    private List<FuelEntry> entries; // all fill-ups of the vehicle, newest first
    private FuelEntry entry; // null when adding
    private LocalDate selectedDate;
    private OdometerInput odometerInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityAddEditFuelBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        db = DatabaseHelper.getInstance(this);

        vehicleId = getIntent().getLongExtra(EXTRA_VEHICLE_ID, -1);
        Vehicle vehicle = db.getVehicle(vehicleId);
        if (vehicle == null) {
            finish();
            return;
        }
        entries = db.getFuelEntries(vehicleId);
        long fuelId = getIntent().getLongExtra(EXTRA_FUEL_ID, -1);
        if (fuelId > 0) entry = db.getFuelEntry(fuelId);
        enableUp(entry == null ? R.string.title_add_fuel : R.string.title_edit_fuel);
        odometerInput = new OdometerInput(b.odometerInput, R.string.hint_odometer);

        if (savedInstanceState != null) {
            selectedDate = DateUtils.parse(savedInstanceState.getString(STATE_DATE));
        } else if (entry != null) {
            selectedDate = DateUtils.parse(entry.fillDate);
            odometerInput.setKm(entry.odometer);
            b.etLiters.setText(Format.plain(entry.liters));
            b.etCost.setText(entry.cost > 0 ? Format.plain(entry.cost) : "0");
            b.cbFullTank.setChecked(entry.fullTank);
        } else {
            odometerInput.setKm(vehicle.currentOdometer);
        }
        if (selectedDate == null) selectedDate = DateUtils.today();
        b.etDate.setText(DateUtils.display(selectedDate));
        b.etDate.setOnClickListener(v -> DateUtils.pickDate(this, selectedDate, d -> {
            selectedDate = d;
            b.etDate.setText(DateUtils.display(d));
        }));

        TextWatcher priceUpdater = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                showPricePerLiter();
            }
        };
        b.etLiters.addTextChangedListener(priceUpdater);
        b.etCost.addTextChangedListener(priceUpdater);
        showPricePerLiter();
        b.btnSave.setOnClickListener(v -> save());
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(STATE_DATE, selectedDate != null ? selectedDate.toString() : null);
    }

    /** "= 2.33 SAR per litre" under the cost, so a wrong number is easy to notice. */
    private void showPricePerLiter() {
        double liters = Format.parseDouble(b.etLiters.getText());
        double cost = Format.parseDouble(b.etCost.getText());
        b.tilCost.setHelperText(liters > 0 && cost > 0
                ? getString(R.string.price_per_liter, Format.money(this, cost / liters)) : null);
    }

    private void save() {
        long odometer = odometerInput.getKm();
        double liters = Format.parseDouble(b.etLiters.getText());
        double cost = Format.parseDouble(b.etCost.getText());
        boolean costTyped = b.etCost.getText() != null && !b.etCost.getText().toString().trim().isEmpty();

        String dateError = selectedDate.isAfter(DateUtils.today()) ? getString(R.string.error_future_date) : null;
        String odometerError = odometerError(odometer);
        String litersError = liters > 0 ? null : getString(R.string.error_liters);
        String costError = costTyped && cost >= 0 ? null : getString(R.string.error_cost);
        b.tilDate.setError(dateError);
        odometerInput.setError(odometerError);
        b.tilLiters.setError(litersError);
        b.tilCost.setError(costError);
        if (dateError != null || odometerError != null || litersError != null || costError != null) return;

        FuelEntry f = new FuelEntry();
        f.vehicleId = vehicleId;
        f.fillDate = selectedDate.toString();
        f.odometer = odometer;
        f.liters = liters;
        f.cost = cost;
        f.fullTank = b.cbFullTank.isChecked();
        if (entry != null) f.id = entry.id;
        saveInBackground(() -> {
            if (f.id > 0) db.updateFuelEntry(f);
            else db.insertFuelEntry(f);
        });
    }

    /** The odometer has to fit between the fill-ups before and after this one. */
    private String odometerError(long odometer) {
        if (odometer <= 0) return getString(R.string.error_required);
        FuelEntry before = null;
        FuelEntry after = null;
        for (FuelEntry e : entries) { // newest first
            if (entry != null && e.id == entry.id) continue;
            int order = e.fillDate.compareTo(selectedDate.toString());
            if (order > 0) after = e;
            else if (order < 0 && before == null) before = e;
        }
        if (before != null && odometer <= before.odometer) {
            return getString(R.string.error_fuel_odometer_low, Format.km(this, before.odometer), DateUtils.display(before.fillDate));
        }
        if (after != null && odometer >= after.odometer) {
            return getString(R.string.error_fuel_odometer_high, Format.km(this, after.odometer), DateUtils.display(after.fillDate));
        }
        return null;
    }

    /** Changes the database, then the reminders: a new odometer moves the estimated due dates. */
    private void saveInBackground(Runnable change) {
        Context app = getApplicationContext();
        AppExecutors.db(() -> {
            change.run();
            ReminderScheduler.scheduleAll(app);
        });
        finish(); // the fuel log reloads after the change, on the same thread
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        if (entry != null) getMenuInflater().inflate(R.menu.menu_delete, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_delete) {
            showDeleteDialog(R.string.delete_fuel_title, R.string.delete_fuel_message,
                    () -> saveInBackground(() -> db.deleteFuelEntry(entry.id)));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
