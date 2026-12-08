package com.motrilog.app.ui;

import android.Manifest;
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
import com.motrilog.app.databinding.ActivityMainBinding;
import com.motrilog.app.model.Reminder;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.reminder.ReminderLogic;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.Format;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Dashboard: cost summary and the list of vehicles. */
public class MainActivity extends BaseActivity {

    private ActivityMainBinding b;
    private DatabaseHelper db;
    private VehicleAdapter adapter;

    private final ActivityResultLauncher<String> notificationPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            });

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

        askNotificationPermission();
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        LocalDate today = DateUtils.today();
        b.tvMonthTotal.setText(Format.money(this,
                db.getTotalCost(DatabaseHelper.ALL_VEHICLES, today.withDayOfMonth(1), today.withDayOfMonth(today.lengthOfMonth()))));
        b.tvYearTotal.setText(Format.money(this,
                db.getTotalCost(DatabaseHelper.ALL_VEHICLES, today.withDayOfYear(1), today.withDayOfYear(today.lengthOfYear()))));

        List<Vehicle> vehicles = db.getAllVehicles();
        List<String> next = new ArrayList<>();
        for (Vehicle v : vehicles) next.add(nextReminderText(v));
        adapter.setItems(vehicles, next);
        b.tvEmpty.setVisibility(vehicles.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /** "Next: Oil change – 12 Jan 2027" for the earliest active reminder of the vehicle. */
    private String nextReminderText(Vehicle v) {
        double avg = db.getAverageDailyKm(v.id);
        Reminder best = null;
        LocalDate bestDue = null;
        for (Reminder r : db.getRemindersForVehicle(v.id)) {
            if (!r.active) continue;
            LocalDate due = ReminderLogic.dueDate(r, avg);
            if (due != null && (bestDue == null || due.isBefore(bestDue))) {
                best = r;
                bestDue = due;
            }
        }
        if (best == null) return getString(R.string.no_upcoming_reminders);
        return getString(R.string.next_reminder, ReminderLogic.label(this, best), DateUtils.display(bestDue));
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
