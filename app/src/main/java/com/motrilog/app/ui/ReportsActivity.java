package com.motrilog.app.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import com.motrilog.app.R;
import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.databinding.ActivityReportsBinding;
import com.motrilog.app.databinding.ItemMonthRowBinding;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.util.CarCatalog;
import com.motrilog.app.util.Format;

import java.time.Month;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;

/** Maintenance cost per month for a chosen vehicle and year, with sharing. */
public class ReportsActivity extends BaseActivity {

    private ActivityReportsBinding b;
    private DatabaseHelper db;
    private List<Vehicle> vehicles;
    private List<Integer> years;
    private long vehicleId = DatabaseHelper.ALL_VEHICLES;
    private String vehicleLabel;
    private int year;
    private double[] months = new double[12];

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

        b.btnShare.setOnClickListener(v -> share());
        refresh();
    }

    /** Report numbers, calculated on the background thread. */
    private static class Report {
        double[] months;
        double allTime;
    }

    private void refresh() {
        long v = vehicleId;
        int y = year;
        loadInBackground(() -> {
            Report r = new Report();
            r.months = db.getMonthlyCosts(v, y);
            r.allTime = db.getTotalCost(v);
            return r;
        }, this::show);
    }

    private void show(Report r) {
        months = r.months;
        double total = 0;
        double max = 0;
        for (double m : months) {
            total += m;
            max = Math.max(max, m);
        }
        b.tvYearTotal.setText(Format.money(this, total));
        b.tvAllTimeTotal.setText(getString(R.string.all_time_total, Format.money(this, r.allTime)));

        b.monthsContainer.removeAllViews();
        for (int i = 0; i < 12; i++) {
            ItemMonthRowBinding row = ItemMonthRowBinding.inflate(getLayoutInflater(), b.monthsContainer, true);
            row.tvMonth.setText(monthName(i));
            row.tvAmount.setText(Format.money(this, months[i]));
            row.barMonth.setMax(1000);
            row.barMonth.setProgress(max > 0 ? (int) Math.round(months[i] / max * 1000) : 0);
        }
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
        double total = 0;
        for (int i = 0; i < 12; i++) {
            if (months[i] > 0) {
                sb.append(monthName(i)).append(": ").append(Format.money(this, months[i])).append('\n');
                total += months[i];
            }
        }
        if (total == 0) sb.append(getString(R.string.report_no_costs)).append('\n');
        sb.append('\n').append(getString(R.string.report_total, Format.money(this, total)));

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
