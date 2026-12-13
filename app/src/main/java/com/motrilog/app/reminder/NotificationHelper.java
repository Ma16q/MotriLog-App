package com.motrilog.app.reminder;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.motrilog.app.R;
import com.motrilog.app.data.DrivingStats;
import com.motrilog.app.model.Reminder;
import com.motrilog.app.util.CarCatalog;
import com.motrilog.app.ui.MainActivity;
import com.motrilog.app.ui.RemindersActivity;

/** Creates the notification channel and builds the app's notifications. */
public final class NotificationHelper {

    public static final String CHANNEL_ID = "reminders";
    private static final int ODOMETER_NOTIFICATION_ID = 900_000;

    private NotificationHelper() {
    }

    public static void createChannel(Context c) {
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                c.getString(R.string.channel_name), NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(c.getString(R.string.channel_description));
        c.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    /** Returns true only if the notification was actually shown. */
    public static boolean showReminder(Context c, Reminder r, DrivingStats stats) {
        Intent open = new Intent(c, RemindersActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, (int) r.id, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = c.getString(R.string.notification_title, ReminderLogic.label(c, r), CarCatalog.vehicleName(c, r.vehicleMake, r.vehicleModel, 0));
        String text = ReminderLogic.describeDue(c, r, stats);
        return notify(c, (int) r.id, new NotificationCompat.Builder(c, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true));
    }

    public static boolean showOdometerPrompt(Context c) {
        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, ODOMETER_NOTIFICATION_ID, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return notify(c, ODOMETER_NOTIFICATION_ID, new NotificationCompat.Builder(c, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(c.getString(R.string.odometer_prompt_title))
                .setContentText(c.getString(R.string.odometer_prompt_text))
                .setContentIntent(pi)
                .setAutoCancel(true));
    }

    /**
     * Shows the notification if the user allows notifications.
     * areNotificationsEnabled() is false when the permission was refused
     * or notifications were turned off in the phone settings.
     */
    @SuppressWarnings("MissingPermission")
    private static boolean notify(Context c, int id, NotificationCompat.Builder builder) {
        NotificationManagerCompat manager = NotificationManagerCompat.from(c);
        if (!manager.areNotificationsEnabled()) return false;
        manager.notify(id, builder.build());
        return true;
    }
}
