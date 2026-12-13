package com.motrilog.app.reminder;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;

import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.ui.SettingsActivity;
import com.motrilog.app.util.DateUtils;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.concurrent.TimeUnit;

/**
 * Background service run once a day by JobScheduler. It recalculates the estimated
 * due dates of mileage reminders (the average km per day changes over time) and
 * posts the monthly "update your odometer" notification.
 */
public class ReminderCheckService extends JobService {

    private static final int JOB_ID = 1001;
    private static final String PREF_LAST_ODOMETER_PROMPT = "last_odometer_prompt";

    public static void schedule(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js.getPendingJob(JOB_ID) != null) return;
        JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(c, ReminderCheckService.class))
                .setPeriodic(TimeUnit.HOURS.toMillis(24))
                .setPersisted(true) // survives a restart (needs RECEIVE_BOOT_COMPLETED)
                .build();
        js.schedule(job);
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            runDailyCheck(getApplicationContext());
            jobFinished(params, false);
        }).start();
        return true; // work continues on the thread above
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true; // retry later
    }

    static void runDailyCheck(Context c) {
        ReminderScheduler.scheduleAll(c);

        SharedPreferences prefs = c.getSharedPreferences(SettingsActivity.PREFS, MODE_PRIVATE);
        int day = prefs.getInt(SettingsActivity.KEY_ODOMETER_DAY, SettingsActivity.DEFAULT_ODOMETER_DAY);
        LocalDate today = DateUtils.today();
        String thisMonth = YearMonth.from(today).toString();
        boolean alreadySent = thisMonth.equals(prefs.getString(PREF_LAST_ODOMETER_PROMPT, null));
        boolean hasVehicles = !DatabaseHelper.getInstance(c).getAllVehicles().isEmpty();
        if (today.getDayOfMonth() >= day && !alreadySent && hasVehicles) {
            if (NotificationHelper.showOdometerPrompt(c)) {
                prefs.edit().putString(PREF_LAST_ODOMETER_PROMPT, thisMonth).apply();
            }
        }
    }
}
