package com.motrilog.app.reminder;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.data.DrivingStats;
import com.motrilog.app.model.Reminder;

import java.time.LocalDate;
import java.time.ZoneId;

/** Schedules one AlarmManager alarm per active reminder. */
public final class ReminderScheduler {

    public static final String EXTRA_REMINDER_ID = "reminder_id";
    /** Notifications are shown at this hour of the notify day. */
    private static final int NOTIFY_HOUR = 9;

    private ReminderScheduler() {
    }

    public static void scheduleAll(Context c) {
        DatabaseHelper db = DatabaseHelper.getInstance(c);
        for (Reminder r : db.getAllReminders()) {
            schedule(c, r, db.getDrivingStats(r.vehicleId));
        }
    }

    public static void schedule(Context c, Reminder r, DrivingStats stats) {
        cancel(c, r.id);
        if (!r.active || r.notified) return;

        LocalDate when = ReminderLogic.notifyDate(r, stats);
        if (when == null) return;

        long trigger = when.atTime(NOTIFY_HOUR, 0)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long now = System.currentTimeMillis();
        if (trigger < now) trigger = now + 5_000; // missed (e.g. phone was off): show it now

        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        // Inexact alarm that still fires in Doze mode; no exact-alarm permission needed.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pendingIntent(c, r.id));
    }

    public static void cancel(Context c, long reminderId) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.cancel(pendingIntent(c, reminderId));
    }

    private static PendingIntent pendingIntent(Context c, long reminderId) {
        Intent i = new Intent(c, ReminderReceiver.class);
        i.putExtra(EXTRA_REMINDER_ID, reminderId);
        return PendingIntent.getBroadcast(c, (int) reminderId, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
