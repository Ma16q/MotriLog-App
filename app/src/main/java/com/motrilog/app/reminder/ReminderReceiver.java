package com.motrilog.app.reminder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.model.Reminder;

/** Receives the AlarmManager alarm of a reminder and shows its notification. */
public class ReminderReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        long id = intent.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, -1);
        if (id < 0) return;
        final PendingResult result = goAsync();
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                DatabaseHelper db = DatabaseHelper.getInstance(app);
                Reminder r = db.getReminder(id);
                if (r != null && r.active && !r.notified) {
                    boolean shown = NotificationHelper.showReminder(app, r, db.getDrivingStats(r.vehicleId));
                    // Mark it as sent only if the user really saw it. Otherwise the next
                    // scheduleAll() (app start, daily check, reboot, any edit) shows it again.
                    if (shown) db.setReminderNotified(id, true);
                }
            } finally {
                result.finish();
            }
        }).start();
    }
}
