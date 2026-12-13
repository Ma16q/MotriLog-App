package com.motrilog.app.reminder;

import android.content.Context;

import com.motrilog.app.R;
import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.data.DrivingStats;
import com.motrilog.app.model.Reminder;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.Format;
import com.motrilog.app.util.ServiceTypes;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** Due dates, km left and progress for date-based and mileage-based reminders. */
public final class ReminderLogic {

    /** Documents (inspection, registration, insurance) are notified this many days early. */
    public static final int DOCUMENT_LEAD_DAYS = 7;
    /** Mileage services are notified when about this many km are left. */
    public static final int KM_WARNING = 500;
    /** Date-based services are notified this many days early. */
    public static final int SERVICE_LEAD_DAYS = 3;
    /** "Due soon" thresholds. */
    public static final int SOON_DAYS = 14;
    public static final int SOON_KM = 1000;

    public static final int STATUS_UNKNOWN = 0;
    public static final int STATUS_OK = 1;
    public static final int STATUS_SOON = 2;
    public static final int STATUS_OVERDUE = 3;

    private ReminderLogic() {
    }

    /**
     * The date the reminder is due. A mileage reminder's date is estimated from the
     * driving rate. When both a date and a mileage are set, the earlier one wins.
     * Returns null if it cannot be calculated yet.
     */
    public static LocalDate dueDate(Reminder r, DrivingStats s) {
        LocalDate byDate = DateUtils.parse(r.dueDate);
        LocalDate byKm = r.dueOdometer > 0 ? s.dateAtOdometer(r.dueOdometer) : null;
        return earliest(byDate, byKm);
    }

    /** Km left until a mileage reminder is due, using today's estimated odometer. */
    public static long kmLeft(Reminder r, DrivingStats s) {
        return r.dueOdometer - s.estimatedOdometer();
    }

    /** The day the notification should appear (a little before the due date). */
    public static LocalDate notifyDate(Reminder r, DrivingStats s) {
        LocalDate due = dueDate(r, s);
        if (due == null) return null;
        if (r.isDocument()) return due.minusDays(DOCUMENT_LEAD_DAYS);
        LocalDate byDate = r.dueDate != null ? DateUtils.parse(r.dueDate).minusDays(SERVICE_LEAD_DAYS) : null;
        LocalDate byKm = r.dueOdometer > 0 ? s.dateAtOdometer(Math.max(0, r.dueOdometer - KM_WARNING)) : null;
        LocalDate when = earliest(byDate, byKm);
        return when != null ? when : due;
    }

    public static int status(Reminder r, DrivingStats s) {
        LocalDate due = dueDate(r, s);
        if (r.dueOdometer > 0 && (s.hasRate() || r.dueOdometer <= s.lastOdometer)) {
            long left = kmLeft(r, s);
            if (left <= 0) return STATUS_OVERDUE;
            if (left <= SOON_KM) return STATUS_SOON;
        }
        if (due == null) return STATUS_UNKNOWN;
        long days = ChronoUnit.DAYS.between(DateUtils.today(), due);
        if (days < 0) return STATUS_OVERDUE;
        if (days <= SOON_DAYS) return STATUS_SOON;
        return STATUS_OK;
    }

    /**
     * How much of the service interval is used, 0-100, or -1 when it cannot be shown
     * (no repeat interval). Uses whichever of km or days is further along.
     */
    public static int percentUsed(Reminder r, DrivingStats s) {
        double used = -1;
        if (r.repeatKm > 0 && r.dueOdometer > 0) {
            used = Math.max(used, 1.0 - (double) kmLeft(r, s) / r.repeatKm);
        }
        if (r.repeatDays > 0 && r.dueDate != null) {
            long daysLeft = ChronoUnit.DAYS.between(DateUtils.today(), DateUtils.parse(r.dueDate));
            used = Math.max(used, 1.0 - (double) daysLeft / r.repeatDays);
        }
        if (used < 0) return -1;
        return (int) Math.round(Math.max(0, Math.min(1, used)) * 100);
    }

    /** "Oil change", "Insurance renewal", ... */
    public static String label(Context c, Reminder r) {
        switch (r.type) {
            case Reminder.TYPE_INSPECTION:
                return c.getString(R.string.rt_inspection);
            case Reminder.TYPE_REGISTRATION:
                return c.getString(R.string.rt_registration);
            case Reminder.TYPE_INSURANCE:
                return c.getString(R.string.rt_insurance);
            default:
                return ServiceTypes.label(c, r.title);
        }
    }

    /** Human readable due text, e.g. "Due at 90,900 km • ≈ 1,400 km left (about 3 Mar 2027)". */
    public static String describeDue(Context c, Reminder r, DrivingStats s) {
        StringBuilder sb = new StringBuilder();
        if (r.dueDate != null) {
            sb.append(c.getString(R.string.due_on, DateUtils.display(r.dueDate)));
        }
        if (r.dueOdometer > 0) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(c.getString(R.string.due_at_km, Format.km(c, r.dueOdometer)));
            if (s.hasRate() || r.dueOdometer <= s.lastOdometer) {
                long left = kmLeft(r, s);
                sb.append("  •  ").append(left > 0
                        ? c.getString(R.string.km_left, Format.km(c, left))
                        : c.getString(R.string.km_passed, Format.km(c, -left)));
            }
            // Show the estimated date of the mileage when there is no date, or when the mileage comes first.
            LocalDate kmDate = s.hasRate() ? s.dateAtOdometer(r.dueOdometer) : null;
            if (r.dueDate == null) {
                sb.append('\n').append(kmDate != null
                        ? c.getString(R.string.estimated_date, DateUtils.display(kmDate))
                        : c.getString(R.string.estimate_needs_readings));
            } else if (kmDate != null && kmDate.isBefore(DateUtils.parse(r.dueDate))) {
                sb.append('\n').append(c.getString(R.string.estimated_date, DateUtils.display(kmDate)));
            }
        }
        return sb.toString();
    }

    /**
     * Moves a repeating reminder to its next due date / mileage.
     * Documents repeat from their old due date (renewal), maintenance from the service date.
     * A reminder without a repeat interval is switched off.
     */
    public static void advance(Reminder r, LocalDate fromDate, long fromOdometer) {
        LocalDate base = fromDate;
        if (r.isDocument() && r.dueDate != null) {
            base = DateUtils.parse(r.dueDate);
        }
        r.dueDate = r.repeatDays > 0 ? base.plusDays(r.repeatDays).toString() : null;
        r.dueOdometer = (r.repeatKm > 0 && fromOdometer > 0) ? fromOdometer + r.repeatKm : 0;
        r.active = r.dueDate != null || r.dueOdometer > 0;
        r.notified = false;
    }

    /**
     * Called after a maintenance record is saved (on a background thread): moves the
     * matching reminder forward, or creates one from the service type's default life span.
     */
    public static void onServiceLogged(Context c, long vehicleId, String serviceType, LocalDate date,
                                       long odometer, boolean createIfMissing) {
        DatabaseHelper db = DatabaseHelper.getInstance(c);
        List<Reminder> existing = db.getMaintenanceReminders(vehicleId, serviceType);
        if (!existing.isEmpty()) {
            updateServiceReminders(db, existing, date, odometer);
        } else if (createIfMissing) {
            createServiceReminder(db, vehicleId, serviceType, date, odometer);
        }
        ReminderScheduler.scheduleAll(c);
    }

    private static void updateServiceReminders(DatabaseHelper db, List<Reminder> reminders,
                                               LocalDate date, long odometer) {
        for (Reminder reminder : reminders) {
            if (reminder.repeatDays == 0 && reminder.repeatKm == 0) {
                reminder.active = false; // Keep the original due values for a completed one-time reminder.
            } else {
                advance(reminder, date, odometer);
            }
            db.updateReminder(reminder);
        }
    }

    private static void createServiceReminder(DatabaseHelper db, long vehicleId, String serviceType,
                                              LocalDate date, long odometer) {
        ServiceTypes.Type type = ServiceTypes.find(serviceType);
        if (type == null || !type.hasDefaultInterval()) return;

        Reminder reminder = new Reminder();
        reminder.vehicleId = vehicleId;
        reminder.type = Reminder.TYPE_MAINTENANCE;
        reminder.title = serviceType;
        reminder.repeatDays = type.defaultDays;
        reminder.repeatKm = type.defaultKm;
        advance(reminder, date, odometer);
        if (reminder.active) db.insertReminder(reminder);
    }

    private static LocalDate earliest(LocalDate a, LocalDate b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.isBefore(b) ? a : b;
    }
}
