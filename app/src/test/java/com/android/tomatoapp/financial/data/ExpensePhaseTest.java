package com.android.tomatoapp.financial.data;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ExpensePhaseTest {

    private static final String PLANTING = "2026-10-01";
    private static final String TRANSPLANT = "2026-11-01";
    private static final String PHASE3 = "2026-11-20";
    private static final String PHASE4 = "2026-12-05";
    private static final String PHASE5 = "2026-12-15";
    private static final String STOP = "2026-12-31";

    @Test
    public void catchUpUsesTheLoggedPhase() {
        assertEquals(4, ExpensePhase.phaseFor(
                PLANTING, TRANSPLANT, STOP, PHASE3, PHASE4, PHASE5, "2026-10-02", 4, true));
        assertEquals(1, ExpensePhase.phaseFor(
                PLANTING, null, null, null, null, null, "2026-10-02", 0, true));
        assertEquals(5, ExpensePhase.phaseFor(
                PLANTING, null, null, null, null, null, "2026-10-02", 9, true));
    }

    @Test
    public void dateBeforePlantingIsPhaseOne() {
        assertEquals(1, ExpensePhase.phaseFor(
                PLANTING, TRANSPLANT, STOP, PHASE3, PHASE4, PHASE5, "2026-09-15", 3, false));
    }

    @Test
    public void dateAfterStopUsesThePhaseOnTheStopDate() {
        assertEquals(3, ExpensePhase.phaseFor(
                PLANTING, TRANSPLANT, "2026-12-01", PHASE3, "2026-12-10", PHASE5,
                "2026-12-15", 1, false));
    }

    @Test
    public void dateBetweenMilestonesUsesThatPhase() {
        assertEquals(1, ExpensePhase.phaseFor(
                PLANTING, TRANSPLANT, STOP, PHASE3, PHASE4, PHASE5, "2026-10-20", 5, false));
        assertEquals(2, ExpensePhase.phaseFor(
                PLANTING, TRANSPLANT, STOP, PHASE3, PHASE4, PHASE5, "2026-11-10", 1, false));
        assertEquals(3, ExpensePhase.phaseFor(
                PLANTING, TRANSPLANT, STOP, PHASE3, PHASE4, PHASE5, "2026-11-25", 1, false));
        assertEquals(4, ExpensePhase.phaseFor(
                PLANTING, TRANSPLANT, STOP, PHASE3, PHASE4, PHASE5, "2026-12-08", 1, false));
        assertEquals(5, ExpensePhase.phaseFor(
                PLANTING, TRANSPLANT, STOP, PHASE3, PHASE4, PHASE5, "2026-12-20", 1, false));
    }

    @Test
    public void dateKeySuffixDoesNotChangeTheDay() {
        assertEquals(2, ExpensePhase.phaseFor(
                PLANTING, TRANSPLANT, STOP, PHASE3, PHASE4, PHASE5,
                "2026-11-01_catchup_p2", 5, false));
    }

    @Test
    public void nullDatesArePhaseOne() {
        assertEquals(1, ExpensePhase.phaseFor(null, null, null, null, null, null, null, 4, false));
    }

    @Test
    public void badDateIsPhaseOne() {
        assertEquals(1, ExpensePhase.phaseFor(
                PLANTING, TRANSPLANT, STOP, PHASE3, PHASE4, PHASE5, "not-a-date", 3, false));
        assertEquals(1, ExpensePhase.phaseFor(
                PLANTING, null, null, null, null, null, "2026-13-40", 3, false));
    }
}
