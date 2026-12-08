package com.motrilog.app.reminder;

import android.content.Context;

import com.motrilog.app.R;
import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.model.Reminder;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.Format;
import com.motrilog.app.util.ServiceTypes;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** Due-date calculations for date-based and mileage-based reminders. */
public final class ReminderLogic {

    /** Documents (inspection, registration, insurance) are notified this many days early. */
    public static final int DOCUMENT_LEAD_DAYS = 7;
    /** A reminder is "due soon" when it is due within this many days. */
    public static final int SOON_DAYS = 14;

    public static final int STATUS_UNKNOWN = 0;
    public static final int STATUS_OK = 1;
    public static final int STATUS_SOON = 2;
    public static final int STATUS_OVERDUE = 3;

    private ReminderLogic() {
    }

    /**
     * The date the reminder is due. For a mileage reminder the date is estimated:
     * today + (due odometer - current odometer) / average km per day.
     * When both a date and a mileage are set, the earlier one wins.
     * Returns null if it cannot be calculated yet.
     */
    public static LocalDate dueDate(Reminder r, double avgKmPerDay) {
        LocalDate byDate = DateUtils.parse(r.dueDate);
        LocalDate byKm = null;
        if (r.dueOdometer > 0) {
            long remaining = r.dueOdometer - r.vehicleOdometer;
            if (remaining <= 0) {
                byKm = DateUtils.today();
            } else if (avgKmPerDay > 0) {
                byKm = DateUtils.today().plusDays((long) Math.ceil(remaining / avgKmPerDay));
            }
        }
        if (byDate == null) return byKm;
        if (byKm == null) return byDate;
        return byDate.isBefore(byKm) ? byDate : byKm;
    }

    /** The day the notification should appear. */
    public static LocalDate notifyDate(Reminder r, LocalDate due) {
        return r.isDocument() ? due.minusDays(DOCUMENT_LEAD_DAYS) : due;
    }

    public static int status(Reminder r, LocalDate due) {
        if (due == null) return STATUS_UNKNOWN;
        if (r.dueOdometer > 0 && r.vehicleOdometer >= r.dueOdometer) return STATUS_OVERDUE;
        long days = ChronoUnit.DAYS.between(DateUtils.today(), due);
        if (days < 0) return STATUS_OVERDUE;
        if (days <= SOON_DAYS) return STATUS_SOON;
        return STATUS_OK;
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

    /** Human readable due text, e.g. "Due at 85,000 km (about 3 Mar 2027)". */
    public static String describeDue(Context c, Reminder r, double avgKmPerDay) {
        LocalDate due = dueDate(r, avgKmPerDay);
        StringBuilder sb = new StringBuilder();
        if (r.dueDate != null) {
            sb.append(c.getString(R.string.due_on, DateUtils.display(r.dueDate)));
        }
        if (r.dueOdometer > 0) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(c.getString(R.string.due_at_km, Format.km(c, r.dueOdometer)));
            if (r.dueDate == null) {
                if (due != null) {
                    sb.append(' ').append(c.getString(R.string.estimated_date, DateUtils.display(due)));
                } else {
                    sb.append(' ').append(c.getString(R.string.estimate_needs_readings));
                }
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
     * Called after a maintenance record is saved: moves the matching reminder forward,
     * or creates one from the service type's default life span.
     */
    public static void onServiceLogged(Context c, long vehicleId, String serviceType, LocalDate date,
                                       long odometer, boolean createIfMissing) {
        DatabaseHelper db = DatabaseHelper.getInstance(c);
        List<Reminder> existing = db.getMaintenanceReminders(vehicleId, serviceType);
        if (!existing.isEmpty()) {
            for (Reminder r : existing) {
                if (r.repeatDays == 0 && r.repeatKm == 0) {
                    r.active = false; // one-time reminder: done
                } else {
                    advance(r, date, odometer);
                }
                db.updateReminder(r);
            }
        } else if (createIfMissing) {
            ServiceTypes.Type t = ServiceTypes.find(serviceType);
            if (t != null && t.hasDefaultInterval()) {
                Reminder r = new Reminder();
                r.vehicleId = vehicleId;
                r.type = Reminder.TYPE_MAINTENANCE;
                r.title = serviceType;
                r.repeatDays = t.defaultDays;
                r.repeatKm = t.defaultKm;
                advance(r, date, odometer);
                if (r.active) db.insertReminder(r);
            }
        }
        ReminderScheduler.scheduleAll(c);
    }
}
