package com.motrilog.app;

import android.app.Application;

import com.motrilog.app.reminder.NotificationHelper;
import com.motrilog.app.reminder.ReminderCheckService;
import com.motrilog.app.reminder.ReminderScheduler;

public class MotriLogApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationHelper.createChannel(this);
        ReminderCheckService.schedule(this);
        // Alarms are cleared when the app is force-stopped or updated, so set them again.
        new Thread(() -> ReminderScheduler.scheduleAll(this)).start();
    }
}
