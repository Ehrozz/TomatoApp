package com.android.tomatoapp;

import com.android.tomatoapp.task.data.PhaseBackfill;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class PhaseBackfillTest {
    private static final LocalDate TRANSPLANT = LocalDate.of(2026, 1, 1);
    private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);

    @Test
    public void fillsOnlyNullDatesAndStopsAtTheFirstFutureCandidate() {
        Map<String, LocalDate> early = PhaseBackfill.fill(
                TRANSPLANT, null, null, null, null, 1, LocalDate.of(2026, 1, 20));
        assertTrue(early.isEmpty());

        Map<String, LocalDate> phase3Only = PhaseBackfill.fill(
                TRANSPLANT, null, null, null, null, 1, LocalDate.of(2026, 2, 15));
        assertEquals(TRANSPLANT.plusDays(28), phase3Only.get("phase3Date"));
        assertFalse(phase3Only.containsKey("phase4Date"));
        assertFalse(phase3Only.containsKey("phase5Date"));

        LocalDate kept = LocalDate.of(2026, 1, 20);
        Map<String, LocalDate> keepsExisting = PhaseBackfill.fill(
                TRANSPLANT, kept, null, null, null, 1, TODAY);
        assertFalse(keepsExisting.containsKey("phase3Date"));
        assertEquals(TRANSPLANT.plusDays(56), keepsExisting.get("phase4Date"));
        assertEquals(TRANSPLANT.plusDays(84), keepsExisting.get("phase5Date"));
    }

    @Test
    public void noTransplantStaysUnfilled() {
        assertTrue(PhaseBackfill.fill(null, null, null, null, TODAY, 4, TODAY).isEmpty());
    }

    @Test
    public void intakeEstimateMatchesTheOngoingFormula() {
        LocalDate placement = LocalDate.of(2026, 11, 20);
        LocalDate transplant = LocalDate.of(2026, 11, 1);
        PhaseBackfill.Estimate phase2 = PhaseBackfill.intakeEstimate(transplant, placement, 2);
        assertNull(phase2.phase3);

        PhaseBackfill.Estimate phase5 = PhaseBackfill.intakeEstimate(transplant, placement, 5);
        assertEquals(transplant.plusDays(14), phase5.phase3);
        assertEquals(placement, phase5.phase4);
        assertEquals(placement, phase5.phase5);
    }
}
