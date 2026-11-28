package com.android.tomatoapp.common.utils;

import android.content.Context;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public final class AppClock {
    private static final String PREFS = "app_clock";
    private static final String DATE_KEY = "selected_date";
    private static final String OVERRIDE_KEY = "clock_override";
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    private AppClock() {}

    /** Device date by default. The saved date is used only while an override is active. */
    public static LocalDate today(Context context) {
        android.content.SharedPreferences prefs =
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (prefs.getBoolean(OVERRIDE_KEY, false)) {
            String value = prefs.getString(DATE_KEY, null);
            if (value != null) {
                try {
                    return LocalDate.parse(value, FORMATTER);
                } catch (RuntimeException ignored) {
                    // Invalid saved date: fall back to the device date.
                }
            }
        }
        return LocalDate.now();
    }

    /** Sets an override date (used by the test unlock in DailyTask). */
    public static void setToday(Context context, LocalDate date) {
        if (date != null) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(DATE_KEY, date.format(FORMATTER))
                    .putBoolean(OVERRIDE_KEY, true)
                    .apply();
        }
    }

    public static void clearOverride(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(OVERRIDE_KEY, false).apply();
    }

    public static boolean isOverridden(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(OVERRIDE_KEY, false);
    }
}