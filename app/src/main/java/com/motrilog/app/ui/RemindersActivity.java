package com.motrilog.app.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;

import com.motrilog.app.R;
import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.data.DrivingStats;
import com.motrilog.app.databinding.ActivityRemindersBinding;
import com.motrilog.app.model.Reminder;
import com.motrilog.app.reminder.ReminderLogic;
import com.motrilog.app.reminder.ReminderScheduler;
import com.motrilog.app.util.AppExecutors;
import com.motrilog.app.util.DateUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** All reminders (or those of one vehicle), soonest first. */
public class RemindersActivity extends BaseActivity implements ReminderAdapter.Listener {

    private ActivityRemindersBinding b;
    private DatabaseHelper db;
    private ReminderAdapter adapter;
    private long vehicleId; // -1 = all vehicles

    /** The list and each vehicle's driving stats, read on the background thread. */
    private static class Data {
        List<Reminder> reminders;
        final Map<Long, DrivingStats> stats = new HashMap<>();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityRemindersBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        db = DatabaseHelper.getInstance(this);
        vehicleId = getIntent().getLongExtra(EXTRA_VEHICLE_ID, -1);
        enableUp(R.string.title_reminders);

        adapter = new ReminderAdapter(this);
        b.recyclerReminders.setLayoutManager(new LinearLayoutManager(this));
        b.recyclerReminders.setAdapter(adapter);
        b.fabAddReminder.setOnClickListener(v -> openNewReminder());
        b.btnEmptyAdd.setOnClickListener(v -> openNewReminder());
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        loadInBackground(() -> {
            Data d = new Data();
            List<Reminder> list = vehicleId > 0 ? db.getRemindersForVehicle(vehicleId) : db.getAllReminders();
            for (Reminder r : list) {
                if (!d.stats.containsKey(r.vehicleId)) d.stats.put(r.vehicleId, db.getDrivingStats(r.vehicleId));
            }
            // Active first, then by due date (unknown dates last).
            LocalDate far = LocalDate.of(9999, 1, 1);
            d.reminders = new ArrayList<>(list);
            d.reminders.sort(Comparator.<Reminder, Boolean>comparing(r -> !r.active)
                    .thenComparing(r -> {
                        LocalDate due = ReminderLogic.dueDate(r, d.stats.get(r.vehicleId));
                        return due != null ? due : far;
                    }));
            return d;
        }, d -> {
            adapter.setItems(d.reminders, d.stats);
            b.emptyState.setVisibility(d.reminders.isEmpty() ? View.VISIBLE : View.GONE);
            if (d.reminders.isEmpty()) b.fabAddReminder.hide(); else b.fabAddReminder.show();
        });
    }

    private void openNewReminder() {
        Intent i = new Intent(this, AddEditReminderActivity.class);
        if (vehicleId > 0) i.putExtra(EXTRA_VEHICLE_ID, vehicleId);
        startActivity(i);
    }

    @Override
    public void onClick(Reminder r) {
        Intent i = new Intent(this, AddEditReminderActivity.class);
        i.putExtra(EXTRA_REMINDER_ID, r.id);
        startActivity(i);
    }

    @Override
    public void onActiveChanged(Reminder r, boolean active) {
        r.active = active;
        r.notified = false;
        save(r);
    }

    /** The service was done / the document was renewed: move to the next due date or switch off. */
    @Override
    public void onDone(Reminder r) {
        Context app = getApplicationContext();
        AppExecutors.db(() -> {
            if (r.repeatDays == 0 && r.repeatKm == 0) {
                r.active = false;
            } else {
                ReminderLogic.advance(r, DateUtils.today(), db.getDrivingStats(r.vehicleId).estimatedOdometer());
            }
            db.updateReminder(r);
            ReminderScheduler.schedule(app, r, db.getDrivingStats(r.vehicleId));
            AppExecutors.main(() -> Toast.makeText(app, r.active ? R.string.reminder_moved_next
                    : R.string.reminder_completed, Toast.LENGTH_SHORT).show());
        });
        load();
    }

    private void save(Reminder r) {
        Context app = getApplicationContext();
        AppExecutors.db(() -> {
            db.updateReminder(r);
            ReminderScheduler.schedule(app, r, db.getDrivingStats(r.vehicleId));
        });
        b.recyclerReminders.post(this::load);
    }
}
