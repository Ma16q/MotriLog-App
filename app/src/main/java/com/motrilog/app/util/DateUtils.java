package com.motrilog.app.util;

import android.app.DatePickerDialog;
import android.content.Context;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.function.Consumer;

/** Dates are stored in SQLite as ISO text (yyyy-MM-dd) and shown in the user's locale. */
public final class DateUtils {

    private DateUtils() {
    }

    public static LocalDate today() {
        return LocalDate.now();
    }

    public static LocalDate parse(String iso) {
        if (iso == null || iso.isEmpty()) return null;
        try {
            return LocalDate.parse(iso);
        } catch (Exception e) {
            return null;
        }
    }

    public static String display(LocalDate date) {
        return date == null ? "" : date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM));
    }

    public static String display(String iso) {
        return display(parse(iso));
    }

    /** Shows a DatePickerDialog and returns the chosen date. */
    public static void pickDate(Context context, LocalDate initial, Consumer<LocalDate> onPicked) {
        LocalDate d = initial != null ? initial : today();
        new DatePickerDialog(context,
                (view, year, month, day) -> onPicked.accept(LocalDate.of(year, month + 1, day)),
                d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth()).show();
    }
}
