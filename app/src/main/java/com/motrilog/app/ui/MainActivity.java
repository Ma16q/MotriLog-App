package com.motrilog.app.ui;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.motrilog.app.R;
import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.data.DrivingStats;
import com.motrilog.app.databinding.ActivityMainBinding;
import com.motrilog.app.model.Reminder;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.reminder.ReminderLogic;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.Format;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Dashboard: cost summary and the list of vehicles with their next reminder. */
public class MainActivity extends BaseActivity {

    private ActivityMainBinding b;
    private DatabaseHelper db;
    private VehicleAdapter adapter;

    private final ActivityResultLauncher<String> notificationPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            });

    /** Everything the dashboard shows, built on the background thread. */
    private static class DashboardData {
        double monthTotal;
        double yearTotal;
        int attention; // reminders overdue or due soon
        final List<VehicleAdapter.Row> rows = new ArrayList<>();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        b = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        db = DatabaseHelper.getInstance(this);

        adapter = new VehicleAdapter(v -> {
            Intent i = new Intent(this, VehicleDetailsActivity.class); // explicit Intent
            i.putExtra(EXTRA_VEHICLE_ID, v.id);
            startActivity(i);
        });
        b.recyclerVehicles.setLayoutManager(new LinearLayoutManager(this));
        b.recyclerVehicles.setAdapter(adapter);
        b.fabAddVehicle.setOnClickListener(v -> startActivity(new Intent(this, AddEditVehicleActivity.class)));
        b.btnEmptyAdd.setOnClickListener(v -> startActivity(new Intent(this, AddEditVehicleActivity.class)));

        // First launch: show the tutorial (it asks for the notification permission at its end).
        if (!OnboardingActivity.isDone(this)) {
            startActivity(new Intent(this, OnboardingActivity.class));
        } else {
            askNotificationPermission();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Context app = getApplicationContext();
        loadInBackground(() -> buildDashboard(app), this::show);
    }

    /** Runs on the background thread. */
    private DashboardData buildDashboard(Context c) {
        DashboardData dashboard = new DashboardData();
        LocalDate today = DateUtils.today();
        dashboard.monthTotal = db.getTotalCost(DatabaseHelper.ALL_VEHICLES,
                today.withDayOfMonth(1), today.withDayOfMonth(today.lengthOfMonth()));
        dashboard.yearTotal = db.getTotalCost(DatabaseHelper.ALL_VEHICLES,
                today.withDayOfYear(1), today.withDayOfYear(today.lengthOfYear()));

        for (Vehicle vehicle : db.getAllVehicles()) {
            DrivingStats stats = db.getDrivingStats(vehicle.id);
            VehicleAdapter.Row row = new VehicleAdapter.Row(vehicle, stats);

            // The reminder due first is shown on the card.
            Reminder next = null;
            LocalDate nextDue = null;
            for (Reminder reminder : db.getRemindersForVehicle(vehicle.id)) {
                if (!reminder.active) continue;
                int status = ReminderLogic.status(reminder, stats);
                if (status == ReminderLogic.STATUS_OVERDUE || status == ReminderLogic.STATUS_SOON) {
                    dashboard.attention++;
                }

                LocalDate due = ReminderLogic.dueDate(reminder, stats);
                if (due != null && (nextDue == null || due.isBefore(nextDue))) {
                    next = reminder;
                    nextDue = due;
                }
            }
            if (next == null) {
                row.nextText = c.getString(R.string.no_upcoming_reminders);
            } else {
                long remainingKm = ReminderLogic.kmLeft(next, stats);
                boolean showDistance = next.dueOdometer > 0 && remainingKm > 0
                        && (stats.hasRate() || next.dueOdometer <= stats.lastOdometer);
                String when = showDistance
                        ? c.getString(R.string.km_left, Format.km(c, remainingKm))
                        : DateUtils.display(nextDue);
                row.nextText = c.getString(R.string.next_reminder, ReminderLogic.label(c, next), when);
                row.percent = ReminderLogic.percentUsed(next, stats);
                row.status = ReminderLogic.status(next, stats);
            }
            dashboard.rows.add(row);
        }
        return dashboard;
    }

    private void show(DashboardData d) {
        b.tvMonthTotal.setText(Format.money(this, d.monthTotal));
        b.tvYearTotal.setText(Format.money(this, d.yearTotal));
        b.tvVehicleCount.setText(String.valueOf(d.rows.size()));
        b.tvAttention.setText(String.valueOf(d.attention));
        adapter.setItems(d.rows);
        b.emptyState.setVisibility(d.rows.isEmpty() ? View.VISIBLE : View.GONE);
        // With no vehicles the big button in the middle is the only "add" action.
        if (d.rows.isEmpty()) b.fabAddVehicle.hide(); else b.fabAddVehicle.show();
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_reminders) {
            startActivity(new Intent(this, RemindersActivity.class));
        } else if (id == R.id.action_reports) {
            startActivity(new Intent(this, ReportsActivity.class));
        } else if (id == R.id.action_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
        } else {
            return super.onOptionsItemSelected(item);
        }
        return true;
    }
}
