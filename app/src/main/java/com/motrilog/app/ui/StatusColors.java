package com.motrilog.app.ui;

import com.motrilog.app.R;
import com.motrilog.app.reminder.ReminderLogic;

/** Colour and label for each reminder status. */
final class StatusColors {

    private StatusColors() {
    }

    static int color(int status) {
        switch (status) {
            case ReminderLogic.STATUS_OVERDUE:
                return R.color.status_overdue;
            case ReminderLogic.STATUS_SOON:
                return R.color.status_soon;
            case ReminderLogic.STATUS_OK:
                return R.color.status_ok;
            default:
                return R.color.status_off;
        }
    }

    /** Brighter colour for bars, strips and dots. */
    static int fill(int status) {
        switch (status) {
            case ReminderLogic.STATUS_OVERDUE:
                return R.color.status_overdue_fill;
            case ReminderLogic.STATUS_SOON:
                return R.color.status_soon_fill;
            case ReminderLogic.STATUS_OK:
                return R.color.status_ok_fill;
            default:
                return R.color.status_off_fill;
        }
    }

    static int label(int status) {
        switch (status) {
            case ReminderLogic.STATUS_OVERDUE:
                return R.string.status_overdue;
            case ReminderLogic.STATUS_SOON:
                return R.string.status_soon;
            case ReminderLogic.STATUS_OK:
                return R.string.status_ok;
            default:
                return R.string.status_unknown;
        }
    }
}
