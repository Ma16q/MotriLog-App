package com.motrilog.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.recyclerview.widget.LinearLayoutManager;

import com.motrilog.app.R;
import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.data.FuelStats;
import com.motrilog.app.databinding.ActivityFuelLogBinding;
import com.motrilog.app.model.FuelEntry;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.util.CarCatalog;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.Format;

import java.time.LocalDate;
import java.util.List;

/** Fill-ups of one vehicle, its km per litre and what the fuel cost. */
public class FuelLogActivity extends BaseActivity {

    private ActivityFuelLogBinding b;
    private DatabaseHelper db;
    private long vehicleId;
    private FuelAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityFuelLogBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        db = DatabaseHelper.getInstance(this);
        vehicleId = getIntent().getLongExtra(EXTRA_VEHICLE_ID, -1);
        enableUp(R.string.title_fuel_log);

        adapter = new FuelAdapter(f -> openEntry(f.id));
        b.recyclerFuel.setLayoutManager(new LinearLayoutManager(this));
        b.recyclerFuel.setAdapter(adapter);
        b.fabAddFuel.setOnClickListener(v -> openEntry(-1));
        b.btnEmptyAdd.setOnClickListener(v -> openEntry(-1));
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadInBackground(this::read, this::show);
    }

    /** Everything this screen shows, read on the background thread. */
    private static class FuelLog {
        Vehicle vehicle;
        List<FuelEntry> entries;
        FuelStats stats;
        double monthCost;
        double totalCost;
    }

    private FuelLog read() {
        FuelLog log = new FuelLog();
        log.vehicle = db.getVehicle(vehicleId);
        log.entries = db.getFuelEntries(vehicleId);
        log.stats = new FuelStats(log.entries);
        LocalDate today = DateUtils.today();
        log.monthCost = db.getFuelCost(vehicleId, today.withDayOfMonth(1), today.withDayOfMonth(today.lengthOfMonth()));
        for (FuelEntry f : log.entries) log.totalCost += f.cost;
        return log;
    }

    private void show(FuelLog log) {
        if (log.vehicle == null) {
            finish();
            return;
        }
        b.tvVehicleName.setText(CarCatalog.vehicleName(this, log.vehicle.make, log.vehicle.model, log.vehicle.year));
        double average = log.stats.average();
        b.tvAverage.setText(Format.kmPerLiter(this, average));
        b.tvAverageHint.setText(average > 0 ? R.string.fuel_average_measured : R.string.fuel_average_unknown);
        b.tvLastTank.setText(Format.kmPerLiter(this, log.stats.lastTank()));
        b.tvMonthCost.setText(Format.money(this, log.monthCost));
        b.tvTotalCost.setText(Format.money(this, log.totalCost));
        adapter.setItems(log.entries, log.stats);
        b.emptyState.setVisibility(log.entries.isEmpty() ? View.VISIBLE : View.GONE);
        if (log.entries.isEmpty()) b.fabAddFuel.hide(); else b.fabAddFuel.show();
    }

    /** Opens the form for one fill-up, or for a new one when id is -1. */
    private void openEntry(long id) {
        Intent i = new Intent(this, AddEditFuelActivity.class);
        i.putExtra(EXTRA_VEHICLE_ID, vehicleId);
        i.putExtra(EXTRA_FUEL_ID, id);
        startActivity(i);
    }
}
