package com.android.tomatoapp.financial.data;

import com.android.tomatoapp.task.data.TaskSchedule;

import java.time.LocalDate;

public final class ExpensePhase {

    private ExpensePhase() { }

    public static int phaseFor(String startingDate, String transplantDate, String stopDate,
                               String phase3Date, String phase4Date, String phase5Date,
                               String dateKey, int loggedPhase, boolean catchUp) {
        if (catchUp) return clamp(loggedPhase);
        LocalDate date = parseDay(dateKey);
        if (date == null) return 1;
        LocalDate planting = parseDay(startingDate);
        LocalDate transplant = parseDay(transplantDate);
        LocalDate stop = parseDay(stopDate);
        LocalDate phase3 = parseDay(phase3Date);
        LocalDate phase4 = parseDay(phase4Date);
        LocalDate phase5 = parseDay(phase5Date);
        int phase = TaskSchedule.getPhaseNumber(planting, transplant, stop, date, phase3, phase4, phase5);
        if (phase >= 1 && phase <= 5) return phase;
        if (planting != null && date.isBefore(planting)) return 1;
        if (stop != null && date.isAfter(stop)) {
            int atStop = TaskSchedule.getPhaseNumber(planting, transplant, stop, stop, phase3, phase4, phase5);
            if (atStop >= 1 && atStop <= 5) return atStop;
        }
        return 1;
    }

    private static int clamp(int phase) {
        if (phase < 1) return 1;
        if (phase > 5) return 5;
        return phase;
    }

    /** First 10 characters when they are a calendar day, otherwise null. */
    private static LocalDate parseDay(String value) {
        if (value == null) return null;
        String text = value.trim();
        if (text.length() < 10) return null;
        try {
            return LocalDate.parse(text.substring(0, 10));
        } catch (Exception e) {
            return null;
        }
    }
}
