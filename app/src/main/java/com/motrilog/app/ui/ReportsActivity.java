package com.motrilog.app.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.motrilog.app.R;
import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.data.FuelStats;
import com.motrilog.app.databinding.ActivityReportsBinding;
import com.motrilog.app.databinding.ItemMonthRowBinding;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.util.CarCatalog;
import com.motrilog.app.util.Format;

import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleFunction;

/** Costs and fuel consumption per month for a chosen vehicle and year, with sharing. */
public class ReportsActivity extends BaseActivity {

    private static final String STATE_VEHICLE = "vehicle";
    private static final String STATE_YEAR = "year";

    private ActivityReportsBinding b;
    private DatabaseHelper db;
    private List<Vehicle> vehicles;
    private List<Integer> years;
    private long vehicleId = DatabaseHelper.ALL_VEHICLES;
    private String vehicleLabel;
    private int year;
    private Report report = new Report();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityReportsBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        db = DatabaseHelper.getInstance(this);
        enableUp(R.string.title_reports);

        vehicles = db.getAllVehicles();
        String[] vehicleItems = new String[vehicles.size() + 1];
        vehicleItems[0] = getString(R.string.all_vehicles);
        for (int i = 0; i < vehicles.size(); i++) vehicleItems[i + 1] = CarCatalog.vehicleName(this, vehicles.get(i).make, vehicles.get(i).model, vehicles.get(i).year);
        vehicleLabel = vehicleItems[0];
        b.dropVehicle.setSimpleItems(vehicleItems);
        b.dropVehicle.setText(vehicleItems[0], false);
        b.dropVehicle.setOnItemClickListener((p, v, pos, id) -> {
            vehicleId = pos == 0 ? DatabaseHelper.ALL_VEHICLES : vehicles.get(pos - 1).id;
            vehicleLabel = vehicleItems[pos];
            refresh();
        });

        years = db.getYearsWithRecords();
        String[] yearItems = new String[years.size()];
        for (int i = 0; i < yearItems.length; i++) yearItems[i] = String.valueOf(years.get(i));
        year = years.get(0);
        b.dropYear.setSimpleItems(yearItems);
        b.dropYear.setText(yearItems[0], false);
        b.dropYear.setOnItemClickListener((p, v, pos, id) -> {
            year = years.get(pos);
            refresh();
        });

        // After the screen turns: the vehicle and year that were chosen.
        if (savedInstanceState != null) {
            long chosenVehicle = savedInstanceState.getLong(STATE_VEHICLE, DatabaseHelper.ALL_VEHICLES);
            for (int i = 0; i < vehicles.size(); i++) {
                if (vehicles.get(i).id == chosenVehicle) {
                    vehicleId = chosenVehicle;
                    vehicleLabel = vehicleItems[i + 1];
                }
            }
            int chosenYear = savedInstanceState.getInt(STATE_YEAR, year);
            if (years.contains(chosenYear)) year = chosenYear;
            b.dropVehicle.setText(vehicleLabel, false);
            b.dropYear.setText(String.valueOf(year), false);
        }

        b.btnShare.setOnClickListener(v -> share());
        refresh();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong(STATE_VEHICLE, vehicleId);
        out.putInt(STATE_YEAR, year);
    }

    /** Report numbers, calculated on the background thread. */
    private static class Report {
        double[] months = new double[12];
        double total; // of the year
        double fuel; // the fuel part of the total
        double allTime;
        double[] monthlyKmPerLiter = new double[12];
        double yearKmPerLiter;
    }

    private void refresh() {
        long v = vehicleId;
        int y = year;
        // Consumption belongs to one car, so it is not calculated for several cars together.
        long fuelVehicle = v == DatabaseHelper.ALL_VEHICLES && vehicles.size() == 1 ? vehicles.get(0).id : v;
        loadInBackground(() -> {
            Report r = new Report();
            LocalDate from = LocalDate.of(y, 1, 1);
            LocalDate to = LocalDate.of(y, 12, 31);
            r.months = db.getMonthlyCosts(v, y);
            r.total = db.getTotalCost(v, from, to);
            r.fuel = db.getFuelCost(v, from, to);
            r.allTime = db.getTotalCost(v);
            FuelStats stats = new FuelStats(fuelVehicle == DatabaseHelper.ALL_VEHICLES
                    ? Collections.emptyList() : db.getFuelEntries(fuelVehicle));
            r.monthlyKmPerLiter = stats.monthlyAverages(y);
            r.yearKmPerLiter = stats.averageOfYear(y);
            return r;
        }, this::show);
    }

    private void show(Report r) {
        report = r;
        b.tvYearTotal.setText(Format.money(this, r.total));
        b.tvCostSplit.setText(costSplit(r));
        b.tvCostSplit.setVisibility(r.fuel > 0 ? View.VISIBLE : View.GONE);
        b.tvAllTimeTotal.setText(getString(R.string.all_time_total, Format.money(this, r.allTime)));
        showMonths(b.monthsContainer, r.months, true, v -> Format.money(this, v));

        b.cardConsumption.setVisibility(r.yearKmPerLiter > 0 ? View.VISIBLE : View.GONE);
        b.tvYearConsumption.setText(yearConsumption(r));
        showMonths(b.consumptionContainer, r.monthlyKmPerLiter, false, v -> Format.kmPerLiter(this, v));
    }

    /** One row with a bar per month; months without a value are left out unless showEmpty. */
    private void showMonths(LinearLayout container, double[] values, boolean showEmpty, DoubleFunction<String> format) {
        double max = 0;
        for (double value : values) max = Math.max(max, value);
        container.removeAllViews();
        for (int i = 0; i < values.length; i++) {
            if (values[i] == 0 && !showEmpty) continue;
            ItemMonthRowBinding row = ItemMonthRowBinding.inflate(getLayoutInflater(), container, true);
            row.tvMonth.setText(monthName(i));
            row.tvAmount.setText(format.apply(values[i]));
            row.barMonth.setMax(1000);
            row.barMonth.setProgress(max > 0 ? (int) Math.round(values[i] / max * 1000) : 0);
        }
    }

    private String costSplit(Report r) {
        return getString(R.string.cost_split, Format.money(this, r.total - r.fuel), Format.money(this, r.fuel));
    }

    private String yearConsumption(Report r) {
        return getString(R.string.year_consumption, Format.kmPerLiter(this, r.yearKmPerLiter));
    }

    private static String monthName(int index) {
        return Month.of(index + 1).getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault());
    }

    /** Implicit Intent: share the report as text through any app (WhatsApp, e-mail, ...). */
    private void share() {
        StringBuilder sb = new StringBuilder();
        sb.append(getString(R.string.report_header)).append('\n');
        sb.append(getString(R.string.report_vehicle, vehicleLabel)).append('\n');
        sb.append(getString(R.string.report_year, String.valueOf(year))).append("\n\n");
        for (int i = 0; i < 12; i++) {
            if (report.months[i] > 0) {
                sb.append(monthName(i)).append(": ").append(Format.money(this, report.months[i])).append('\n');
            }
        }
        if (report.total == 0) sb.append(getString(R.string.report_no_costs)).append('\n');
        sb.append('\n').append(getString(R.string.report_total, Format.money(this, report.total)));
        if (report.fuel > 0) sb.append('\n').append(costSplit(report));
        if (report.yearKmPerLiter > 0) sb.append('\n').append(yearConsumption(report));

        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.report_header));
        send.putExtra(Intent.EXTRA_TEXT, sb.toString());
        try {
            startActivity(Intent.createChooser(send, getString(R.string.share_report)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.error_no_app, Toast.LENGTH_SHORT).show();
        }
    }
}
