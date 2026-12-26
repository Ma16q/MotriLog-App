package com.motrilog.app.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.motrilog.app.R;
import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.data.DrivingStats;
import com.motrilog.app.data.FuelStats;
import com.motrilog.app.databinding.ActivityVehicleDetailsBinding;
import com.motrilog.app.databinding.ViewOdometerInputBinding;
import com.motrilog.app.model.MaintenanceRecord;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.reminder.ReminderScheduler;
import com.motrilog.app.util.AppExecutors;
import com.motrilog.app.util.CarCatalog;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.Format;
import com.motrilog.app.util.OdometerInput;

import java.util.List;
import java.util.Locale;

/** One vehicle: its information and maintenance history. */
public class VehicleDetailsActivity extends BaseActivity {

    private ActivityVehicleDetailsBinding b;
    private DatabaseHelper db;
    private long vehicleId;
    private Vehicle vehicle;
    private RecordAdapter adapter;

    /** Closes this screen if the vehicle was deleted in the edit screen. */
    private final ActivityResultLauncher<Intent> editVehicle =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_FIRST_USER) finish();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityVehicleDetailsBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        db = DatabaseHelper.getInstance(this);
        vehicleId = getIntent().getLongExtra(EXTRA_VEHICLE_ID, -1);
        enableUp(R.string.title_vehicle_details);

        adapter = new RecordAdapter(r -> {
            Intent i = new Intent(this, AddEditRecordActivity.class);
            i.putExtra(EXTRA_VEHICLE_ID, vehicleId);
            i.putExtra(EXTRA_RECORD_ID, r.id);
            startActivity(i);
        });
        b.recyclerRecords.setLayoutManager(new LinearLayoutManager(this));
        b.recyclerRecords.setAdapter(adapter);

        b.fabAddRecord.setOnClickListener(v -> openNewRecord());
        b.btnEmptyAdd.setOnClickListener(v -> openNewRecord());
        b.btnUpdateOdometer.setOnClickListener(v -> showOdometerDialog());
        b.btnFindWorkshop.setOnClickListener(v -> findNearbyWorkshops());
        b.btnFuelLog.setOnClickListener(v -> {
            Intent i = new Intent(this, FuelLogActivity.class);
            i.putExtra(EXTRA_VEHICLE_ID, vehicleId);
            startActivity(i);
        });
        b.btnSaleReport.setOnClickListener(v -> {
            Intent i = new Intent(this, SaleReportActivity.class); // explicit Intent
            i.putExtra(EXTRA_VEHICLE_ID, vehicleId);
            startActivity(i);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    /** Everything this screen shows, read on the background thread. */
    private static class Details {
        Vehicle vehicle;
        DrivingStats stats;
        double total;
        double kmPerLiter;
        List<MaintenanceRecord> records;
    }

    private void load() {
        loadInBackground(() -> {
            Details d = new Details();
            d.vehicle = db.getVehicle(vehicleId);
            if (d.vehicle == null) return d;
            d.stats = db.getDrivingStats(vehicleId);
            d.total = db.getTotalCost(vehicleId);
            d.kmPerLiter = new FuelStats(db.getFuelEntries(vehicleId)).average();
            d.records = db.getRecordsForVehicle(vehicleId);
            return d;
        }, this::show);
    }

    private void show(Details d) {
        vehicle = d.vehicle;
        if (vehicle == null) {
            finish();
            return;
        }
        b.tvVehicleName.setText(CarCatalog.vehicleName(this, vehicle.make, vehicle.model, vehicle.year));
        b.tvPlate.setText(vehicle.plateNumber);
        b.tvPlate.setVisibility(vehicle.plateNumber == null || vehicle.plateNumber.isEmpty() ? View.GONE : View.VISIBLE);
        long estimated = d.stats.estimatedOdometer();
        b.tvOdometer.setText((estimated > vehicle.currentOdometer ? "≈ " : "") + Format.km(this, estimated));
        if (d.stats.hasRate()) {
            b.tvAverage.setText(Format.km(this, Math.round(d.stats.kmPerDay)));
            b.tvRateSource.setText(d.stats.measured
                    ? getString(R.string.rate_source_measured, DateUtils.display(d.stats.lastReadingDate))
                    : getString(R.string.rate_source_estimate));
        } else {
            b.tvAverage.setText("—");
            b.tvRateSource.setText(R.string.average_unknown);
        }
        b.tvTotalCost.setText(Format.money(this, d.total));
        String fuelLog = getString(R.string.title_fuel_log);
        b.btnFuelLog.setText(d.kmPerLiter > 0 ? fuelLog + "  •  " + Format.kmPerLiter(this, d.kmPerLiter) : fuelLog);
        adapter.setItems(d.records);
        b.emptyState.setVisibility(d.records.isEmpty() ? View.VISIBLE : View.GONE);
        if (d.records.isEmpty()) b.fabAddRecord.hide(); else b.fabAddRecord.show();
    }

    private void openNewRecord() {
        Intent i = new Intent(this, AddEditRecordActivity.class);
        i.putExtra(EXTRA_VEHICLE_ID, vehicleId);
        startActivity(i);
    }

    private void showOdometerDialog() {
        ViewOdometerInputBinding field = ViewOdometerInputBinding.inflate(getLayoutInflater());
        OdometerInput input = new OdometerInput(field, R.string.hint_odometer);
        // Start from the current reading; the user edits it or taps +1,000 / +5,000 / +10,000.
        input.setKm(vehicle.currentOdometer);
        input.enableQuickAdd();
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        field.getRoot().setPadding(pad, 0, pad, 0);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.update_odometer)
                .setMessage(getString(R.string.current_odometer_is, Format.km(this, vehicle.currentOdometer)))
                .setView(field.getRoot())
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, w) -> {
                    long value = input.getKm();
                    if (value <= vehicle.currentOdometer) {
                        Toast.makeText(this, getString(R.string.error_odometer_lower,
                                Format.km(this, vehicle.currentOdometer)), Toast.LENGTH_LONG).show();
                        return;
                    }
                    // Save on the background thread; the new reading changes the estimated due dates.
                    android.content.Context app = getApplicationContext();
                    AppExecutors.db(() -> {
                        db.addOdometerReading(vehicleId, value, DateUtils.today().toString());
                        ReminderScheduler.scheduleAll(app);
                    });
                    load(); // queued after the save on the same thread
                })
                .show();
    }

    /** Implicit Intent: open a map app searching for car workshops near the user. */
    private void findNearbyWorkshops() {
        Uri uri = Uri.parse("geo:0,0?q=" + Uri.encode(getString(R.string.map_query)));
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.error_no_app, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_vehicle_details, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_edit) {
            Intent i = new Intent(this, AddEditVehicleActivity.class);
            i.putExtra(EXTRA_VEHICLE_ID, vehicleId);
            editVehicle.launch(i);
            return true;
        } else if (id == R.id.action_reminders) {
            Intent i = new Intent(this, RemindersActivity.class);
            i.putExtra(EXTRA_VEHICLE_ID, vehicleId);
            startActivity(i);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
