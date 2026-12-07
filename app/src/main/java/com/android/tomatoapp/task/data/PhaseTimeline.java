package com.android.tomatoapp.task.data;

import java.time.LocalDate;

/**
 * Farmer-confirmed phase clock. A phase exists only when its start date is stored.
 * An open phase (no recorded next start) continues until that date is saved.
 * No Android types: unit tests construct this directly.
 */
public final class PhaseTimeline {
    public enum Question { Q1, Q2, Q3, Q4 }

    public final LocalDate planting;
    public final LocalDate sowing;
    public final LocalDate transplant;
    public final LocalDate phase3;
    public final LocalDate phase4;
    public final LocalDate phase5;
    public final LocalDate stop;

    public PhaseTimeline(LocalDate planting, LocalDate sowing, LocalDate transplant,
                         LocalDate phase3, LocalDate phase4, LocalDate phase5,
                         LocalDate stop) {
        this.planting = planting;
        this.sowing = sowing;
        this.transplant = transplant;
        this.phase3 = phase3;
        this.phase4 = phase4;
        this.phase5 = phase5;
        this.stop = stop;
    }

    /** Phase whose start is on or before date and before the next known start. 0 outside the program. */
    public int phaseOf(LocalDate date) {
        if (planting == null || date == null || date.isBefore(planting)) return 0;
        if (stop != null && date.isAfter(stop)) return 0;
        if (phase5 != null && !date.isBefore(phase5)) return 5;
        if (phase4 != null && !date.isBefore(phase4)) return 4;
        if (phase3 != null && !date.isBefore(phase3)) return 3;
        if (transplant != null && !date.isBefore(transplant)) return 2;
        return 1;
    }

    public LocalDate startOf(int phase) {
        switch (phase) {
            case 1: return planting;
            case 2: return transplant;
            case 3: return phase3;
            case 4: return phase4;
            case 5: return phase5;
            default: return null;
        }
    }

    /** Started, and the following phase (or stop, for phase 5) is not recorded yet. */
    public boolean isOpen(int phase) {
        if (startOf(phase) == null) return false;
        if (phase >= 5) return stop == null;
        return startOf(phase + 1) == null;
    }

    /**
     * Last day to color. The day before the next recorded start, otherwise
     * the later of today and the phase's minimum end, never past stop.
     */
    public LocalDate displayEnd(int phase, LocalDate today) {
        LocalDate start = startOf(phase);
        if (start == null) return null;
        LocalDate end;
        LocalDate next = phase < 5 ? startOf(phase + 1) : null;
        if (next != null) {
            end = next.minusDays(1);
        } else if (phase == 5 && stop != null) {
            end = stop;
        } else {
            end = openEnd(phase, today);
        }
        if (stop != null && end != null && end.isAfter(stop)) end = stop;
        if (end == null || end.isBefore(start)) return null;
        return end;
    }

    /** Earliest unanswered phase question for this viewed day, or null. */
    public Question questionDue(LocalDate viewed) {
        if (viewed == null) return null;
        if (sowing != null && transplant == null && !viewed.isBefore(sowing.plusDays(14))) {
            return Question.Q1;
        }
        if (transplant != null && phase3 == null && !viewed.isBefore(transplant.plusDays(7))) {
            return Question.Q2;
        }
        if (phase3 != null && phase4 == null && !viewed.isBefore(phase3.plusDays(7))) {
            return Question.Q3;
        }
        if (phase4 != null && phase5 == null && !viewed.isBefore(phase4.plusDays(7))) {
            return Question.Q4;
        }
        return null;
    }

    public static String questionText(Question question) {
        if (question == null) return "";
        switch (question) {
            case Q1: return "Do seedlings have 3-5 true leaves?";
            case Q2: return "Are the plants starting to flower?";
            case Q3: return "Do many of the tomato plants have flowers?";
            case Q4: return "Are fruits ripening and ready for harvest picks?";
            default: return "";
        }
    }

    /** Q1 starts transplanting the next day. Later yes answers start that phase today. */
    public static LocalDate confirmedStart(Question question, LocalDate viewed) {
        if (question == null || viewed == null) return null;
        return question == Question.Q1 ? viewed.plusDays(1) : viewed;
    }

    private LocalDate openEnd(int phase, LocalDate today) {
        LocalDate minimum = minEnd(phase);
        if (phase == 5) {
            // Paint harvest / post-harvest into the future until stopDate is recorded.
            LocalDate horizon = minimum;
            if (today != null && (horizon == null || today.isAfter(horizon))) {
                return today;
            }
            return horizon;
        }
        if (today == null) return minimum;
        if (minimum == null) return today;
        return today.isAfter(minimum) ? today : minimum;
    }

    private LocalDate minEnd(int phase) {
        switch (phase) {
            case 1:
                LocalDate base = sowing != null ? sowing : planting;
                return base == null ? null : base.plusDays(14);
            case 2:
                return transplant == null ? null : transplant.plusDays(13);
            case 3:
                return phase3 == null ? null : phase3.plusDays(13);
            case 4:
                return phase4 == null ? null : phase4.plusDays(29);
            case 5:
                // Typical pick window; calendar keeps filling until farmer confirms harvest complete.
                return phase5 == null ? null : phase5.plusDays(90);
            default:
                return null;
        }
    }
}
