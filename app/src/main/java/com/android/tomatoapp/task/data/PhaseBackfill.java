package com.android.tomatoapp.task.data;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Fills missing phase starts for programs created before farmer-confirmed dates.
 * Never overwrites a stored date. The +28/56/84 chain stops at the first candidate
 * still after today. Ongoing programs at phase 3 or later then receive the same
 * estimates written at intake, clamped so a later phase cannot start first.
 */
public final class PhaseBackfill {
    public static final class Estimate {
        public final LocalDate phase3;
        public final LocalDate phase4;
        public final LocalDate phase5;

        public Estimate(LocalDate phase3, LocalDate phase4, LocalDate phase5) {
            this.phase3 = phase3;
            this.phase4 = phase4;
            this.phase5 = phase5;
        }
    }

    private PhaseBackfill() {}

    /** Dates to persist. Keys are phase3Date, phase4Date, phase5Date. Empty when nothing is null. */
    public static Map<String, LocalDate> fill(LocalDate transplant, LocalDate phase3, LocalDate phase4,
                                              LocalDate phase5, LocalDate placement, int startPhase,
                                              LocalDate today) {
        Map<String, LocalDate> writes = new LinkedHashMap<>();
        if (today == null) return writes;
        LocalDate p3 = phase3;
        LocalDate p4 = phase4;
        LocalDate p5 = phase5;
        if (transplant != null) {
            LocalDate[] candidates = {
                    transplant.plusDays(28), transplant.plusDays(56), transplant.plusDays(84)
            };
            LocalDate[] current = {p3, p4, p5};
            String[] fields = {"phase3Date", "phase4Date", "phase5Date"};
            for (int i = 0; i < candidates.length; i++) {
                if (candidates[i].isAfter(today)) break;
                if (current[i] == null) {
                    current[i] = candidates[i];
                    writes.put(fields[i], candidates[i]);
                }
            }
            p3 = current[0];
            p4 = current[1];
            p5 = current[2];
        }
        if (startPhase >= 3 && transplant != null && placement != null) {
            Estimate estimate = intakeEstimate(transplant, placement, startPhase);
            if (p3 == null && estimate.phase3 != null) {
                p3 = estimate.phase3;
                writes.put("phase3Date", p3);
            }
            if (p4 == null && startPhase >= 4 && p3 != null && estimate.phase4 != null
                    && !estimate.phase4.isBefore(p3)) {
                p4 = estimate.phase4;
                writes.put("phase4Date", p4);
            }
            if (p5 == null && startPhase >= 5 && estimate.phase5 != null && p4 != null
                    && !estimate.phase5.isBefore(p4)) {
                writes.put("phase5Date", estimate.phase5);
            }
        }
        return writes;
    }

    /**
     * Ongoing intake: phase 3 starts at transplant+14 or placement, whichever is earlier.
     * Phase 4 adds 14 days, phase 5 adds 30, each capped by the placement day.
     */
    public static Estimate intakeEstimate(LocalDate transplant, LocalDate placement, int startPhase) {
        if (transplant == null || placement == null || startPhase < 3) {
            return new Estimate(null, null, null);
        }
        LocalDate phase3 = min(transplant.plusDays(14), placement);
        LocalDate phase4 = startPhase >= 4 ? min(phase3.plusDays(14), placement) : null;
        LocalDate phase5 = startPhase >= 5 && phase4 != null ? min(phase4.plusDays(30), placement) : null;
        return new Estimate(phase3, phase4, phase5);
    }

    private static LocalDate min(LocalDate first, LocalDate second) {
        return first.isAfter(second) ? second : first;
    }
}
