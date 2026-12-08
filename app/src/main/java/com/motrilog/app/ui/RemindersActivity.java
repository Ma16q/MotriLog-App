package com.motrilog.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;

import com.motrilog.app.R;
import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.databinding.ActivityRemindersBinding;
import com.motrilog.app.model.Reminder;
import com.motrilog.app.reminder.ReminderLogic;
import com.motrilog.app.reminder.ReminderScheduler;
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
        b.fabAddReminder.setOnClickListener(v -> {
            Intent i = new Intent(this, AddEditReminderActivity.class);
            if (vehicleId > 0) i.putExtra(EXTRA_VEHICLE_ID, vehicleId);
            startActivity(i);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        List<Reminder> list = vehicleId > 0 ? db.getRemindersForVehicle(vehicleId) : db.getAllReminders();
        Map<Long, Double> avg = new HashMap<>();
        for (Reminder r : list) {
            if (!avg.containsKey(r.vehicleId)) avg.put(r.vehicleId, db.getAverageDailyKm(r.vehicleId));
        }
        // Active first, then by due date (unknown dates last).
        List<Reminder> sorted = new ArrayList<>(list);
        LocalDate far = LocalDate.of(9999, 1, 1);
        sorted.sort(Comparator.<Reminder, Boolean>comparing(r -> !r.active)
                .thenComparing(r -> {
                    LocalDate d = ReminderLogic.dueDate(r, avg.get(r.vehicleId));
                    return d != null ? d : far;
                }));
        adapter.setItems(sorted, avg);
        b.tvEmpty.setVisibility(sorted.isEmpty() ? View.VISIBLE : View.GONE);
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
        db.updateReminder(r);
        ReminderScheduler.schedule(this, r, db.getAverageDailyKm(r.vehicleId));
        b.recyclerReminders.post(this::load);
    }

    /** The service was done / the document was renewed: move to the next due date or switch off. */
    @Override
    public void onDone(Reminder r) {
        if (r.repeatDays == 0 && r.repeatKm == 0) {
            r.active = false;
        } else {
            ReminderLogic.advance(r, DateUtils.today(), r.vehicleOdometer);
        }
        db.updateReminder(r);
        ReminderScheduler.schedule(this, r, db.getAverageDailyKm(r.vehicleId));
        Toast.makeText(this, r.active ? R.string.reminder_moved_next : R.string.reminder_completed,
                Toast.LENGTH_SHORT).show();
        load();
    }
}
