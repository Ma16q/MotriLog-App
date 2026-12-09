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
import com.motrilog.app.databinding.ActivityVehicleDetailsBinding;
import com.motrilog.app.model.MaintenanceRecord;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.reminder.ReminderScheduler;
import com.motrilog.app.util.AppExecutors;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.Format;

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

        b.fabAddRecord.setOnClickListener(v -> {
            Intent i = new Intent(this, AddEditRecordActivity.class);
            i.putExtra(EXTRA_VEHICLE_ID, vehicleId);
            startActivity(i);
        });
        b.btnUpdateOdometer.setOnClickListener(v -> showOdometerDialog());
        b.btnFindWorkshop.setOnClickListener(v -> findNearbyWorkshops());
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
        List<MaintenanceRecord> records;
    }

    private void load() {
        loadInBackground(() -> {
            Details d = new Details();
            d.vehicle = db.getVehicle(vehicleId);
            if (d.vehicle == null) return d;
            d.stats = db.getDrivingStats(vehicleId);
            d.total = db.getTotalCost(vehicleId);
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
        b.tvVehicleName.setText(vehicle.displayName());
        b.tvPlate.setText(vehicle.plateNumber);
        String odo = getString(R.string.odometer_value, Format.km(this, vehicle.currentOdometer));
        if (d.stats.lastReadingDate != null) odo += " (" + DateUtils.display(d.stats.lastReadingDate) + ")";
        b.tvOdometer.setText(odo);

        if (d.stats.hasRate()) {
            String rate = String.format(Locale.getDefault(), "%.0f", d.stats.kmPerDay);
            String text = getString(d.stats.measured ? R.string.average_measured : R.string.average_from_estimate, rate);
            long estimated = d.stats.estimatedOdometer();
            if (estimated > vehicle.currentOdometer) {
                text += "\n" + getString(R.string.odometer_estimated_today, Format.km(this, estimated));
            }
            b.tvAverage.setText(text);
        } else {
            b.tvAverage.setText(R.string.average_unknown);
        }
        b.tvTotalCost.setText(getString(R.string.total_spent, Format.money(this, d.total)));
        adapter.setItems(d.records);
        b.tvEmpty.setVisibility(d.records.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showOdometerDialog() {
        TextInputLayout til = new TextInputLayout(this);
        TextInputEditText et = new TextInputEditText(til.getContext());
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setHint(R.string.hint_odometer);
        til.addView(et);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        til.setPadding(pad, pad / 2, pad, 0);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.update_odometer)
                .setMessage(getString(R.string.current_odometer_is, Format.km(this, vehicle.currentOdometer)))
                .setView(til)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, w) -> {
                    long value = Format.parseLong(et.getText());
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
