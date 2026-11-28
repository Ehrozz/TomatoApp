package com.android.tomatoapp;

import com.android.tomatoapp.task.data.PhaseTimeline;

import org.junit.Test;

import java.time.LocalDate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class PhaseTimelineTest {
    @Test
    public void nullLaterPhasesStayOpen() {
        LocalDate planting = LocalDate.of(2026, 10, 1);
        PhaseTimeline timeline = new PhaseTimeline(planting, null, null, null, null, null, null);

        assertEquals(0, timeline.phaseOf(planting.minusDays(1)));
        assertEquals(1, timeline.phaseOf(planting));
        assertEquals(1, timeline.phaseOf(planting.plusDays(40)));
        assertTrue(timeline.isOpen(1));
        assertFalse(timeline.isOpen(2));
        assertNull(timeline.startOf(2));
    }

    @Test
    public void openPhaseExtendsWithToday() {
        LocalDate transplant = LocalDate.of(2026, 11, 1);
        PhaseTimeline timeline = new PhaseTimeline(
                LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 4),
                transplant, null, null, null, null);

        assertEquals(transplant.plusDays(13), timeline.displayEnd(2, transplant));
        assertEquals(transplant.plusDays(40), timeline.displayEnd(2, transplant.plusDays(40)));
        assertEquals(2, timeline.phaseOf(transplant.plusDays(40)));
        assertTrue(timeline.isOpen(2));
    }

    @Test
    public void questionWindowsIncludeTheBoundaryDay() {
        LocalDate sowing = LocalDate.of(2026, 10, 4);
        LocalDate transplant = LocalDate.of(2026, 11, 1);
        PhaseTimeline beforeLeaf = new PhaseTimeline(
                LocalDate.of(2026, 10, 1), sowing, null, null, null, null, null);
        assertNull(beforeLeaf.questionDue(sowing.plusDays(13)));
        assertEquals(PhaseTimeline.Question.Q1, beforeLeaf.questionDue(sowing.plusDays(14)));
        assertEquals(PhaseTimeline.Question.Q1, beforeLeaf.questionDue(sowing.plusDays(30)));

        PhaseTimeline beforeFlower = new PhaseTimeline(
                LocalDate.of(2026, 10, 1), sowing, transplant, null, null, null, null);
        assertNull(beforeFlower.questionDue(transplant.plusDays(6)));
        assertEquals(PhaseTimeline.Question.Q2, beforeFlower.questionDue(transplant.plusDays(7)));

        LocalDate phase3 = transplant.plusDays(10);
        PhaseTimeline beforeMany = new PhaseTimeline(
                LocalDate.of(2026, 10, 1), sowing, transplant, phase3, null, null, null);
        assertNull(beforeMany.questionDue(phase3.plusDays(6)));
        assertEquals(PhaseTimeline.Question.Q3, beforeMany.questionDue(phase3.plusDays(7)));

        LocalDate phase4 = phase3.plusDays(10);
        PhaseTimeline beforeFruit = new PhaseTimeline(
                LocalDate.of(2026, 10, 1), sowing, transplant, phase3, phase4, null, null);
        assertNull(beforeFruit.questionDue(phase4.plusDays(6)));
        assertEquals(PhaseTimeline.Question.Q4, beforeFruit.questionDue(phase4.plusDays(7)));
    }

    @Test
    public void answeringQ1StartsTransplantTheNextDay() {
        LocalDate viewed = LocalDate.of(2026, 10, 18);
        assertEquals(viewed.plusDays(1),
                PhaseTimeline.confirmedStart(PhaseTimeline.Question.Q1, viewed));
        assertEquals(viewed, PhaseTimeline.confirmedStart(PhaseTimeline.Question.Q2, viewed));
    }

    @Test
    public void octoberOngoingExampleColorsPhaseOneUntilTheDayBeforeTransplant() {
        LocalDate planting = LocalDate.of(2026, 10, 1);
        LocalDate sowing = LocalDate.of(2026, 10, 4);
        LocalDate transplant = LocalDate.of(2026, 11, 1);
        PhaseTimeline timeline = new PhaseTimeline(
                planting, sowing, transplant, null, null, null, null);

        assertEquals(1, timeline.phaseOf(LocalDate.of(2026, 10, 1)));
        assertEquals(1, timeline.phaseOf(LocalDate.of(2026, 10, 31)));
        assertEquals(LocalDate.of(2026, 10, 31), timeline.displayEnd(1, LocalDate.of(2026, 11, 28)));
        assertEquals(2, timeline.phaseOf(transplant));
        assertNull(timeline.startOf(3));
        assertNull(timeline.displayEnd(3, LocalDate.of(2026, 11, 28)));
        assertEquals(PhaseTimeline.Question.Q2, timeline.questionDue(LocalDate.of(2026, 11, 8)));
        assertNull(timeline.questionDue(LocalDate.of(2026, 11, 7)));
    }
}
