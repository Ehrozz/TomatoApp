package com.android.tomatoapp;

import com.android.tomatoapp.task.data.ScheduledTask;
import com.android.tomatoapp.task.data.TomatoWorkProgramScheduler;

import org.junit.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TomatoWorkProgramSchedulerTest {
    private static final LocalDate START = LocalDate.of(2026, 1, 1);

    @Test
    public void largeFarmPlowingSpansMultipleDaysAndHarrowingUsesLastDay() {
        TomatoWorkProgramScheduler.Input input = new TomatoWorkProgramScheduler.Input(
                START, 1.0, "Determinate", START, null, null, null, 0.25);
        List<ScheduledTask> tasks = TomatoWorkProgramScheduler.generate(input, START.plusDays(30));

        ScheduledTask plow = find(tasks, "plow");
        ScheduledTask harrow = find(tasks, "harrow");
        assertEquals(4, plow.endDate.getDayOfYear() - plow.startDate.getDayOfYear() + 1);
        assertEquals(plow.endDate, harrow.startDate);
        assertTrue(plow.endDate.isAfter(plow.startDate));
    }

    @Test
    public void wateringDoesNotExistBeforeSowing() {
        TomatoWorkProgramScheduler.Input input = new TomatoWorkProgramScheduler.Input(
                START, 1.0, "Determinate", START.plusDays(14), START.plusDays(14),
                null, null);
        List<ScheduledTask> tasks = TomatoWorkProgramScheduler.generate(input, START.plusDays(13));
        for (ScheduledTask task : tasks) {
            assertFalse(task.title.startsWith("Water seedlings"));
        }
    }

    @Test
    public void phaseOneLandPreparationStartsWithoutSeedConfirmation() {
        TomatoWorkProgramScheduler.Input input = new TomatoWorkProgramScheduler.Input(
                START, 1.0, "Determinate", null, null, null, null);
        List<ScheduledTask> tasks = TomatoWorkProgramScheduler.generate(input, START);

        assertTrue(tasks.stream().anyMatch(task -> task.id.startsWith("plow-")));
        assertTrue(tasks.stream().anyMatch(task -> "milestone-seeds".equals(task.id)
                && "Confirm seeds".equals(task.title)));
    }

    @Test
    public void pendingSeedMilestoneRemainsUntilSeedsAreConfirmed() {
        TomatoWorkProgramScheduler.Input pending = new TomatoWorkProgramScheduler.Input(
                START, 1.0, "Determinate", null, null, null, null);
        assertTrue(TomatoWorkProgramScheduler.generate(inputFor(pending, START.plusDays(2)),
                        START.plusDays(2))
                .stream().anyMatch(task -> "milestone-seeds".equals(task.id)));

        TomatoWorkProgramScheduler.Input confirmed = new TomatoWorkProgramScheduler.Input(
                START, 1.0, "Determinate", START.plusDays(3), null, null, null);
        assertTrue(TomatoWorkProgramScheduler.generate(inputFor(confirmed, START.plusDays(2)),
                        START.plusDays(2))
                .stream().noneMatch(task -> "milestone-seeds".equals(task.id)));
    }

    @Test
    public void sowingDoesNotStartBeforeSeedsAreConfirmed() {
        TomatoWorkProgramScheduler.Input input = new TomatoWorkProgramScheduler.Input(
                START, 1.0, "Determinate", null, START.plusDays(2), null, null);
        List<ScheduledTask> tasks = TomatoWorkProgramScheduler.generate(input, START.plusDays(2));

        assertTrue(tasks.stream().noneMatch(task -> task.id.startsWith("sow-")));
        assertTrue(tasks.stream().anyMatch(task -> "milestone-seeds".equals(task.id)));
    }

    @Test
    public void delayedSowingKeepsPhaseOneUntilRecordedTransplant() {
        LocalDate sowing = START.plusDays(14);
        TomatoWorkProgramScheduler.Input input = new TomatoWorkProgramScheduler.Input(
                START, 1.0, "Determinate", sowing, sowing, null, null);
        List<ScheduledTask> tasks = TomatoWorkProgramScheduler.generate(input, sowing.plusDays(20));

        ScheduledTask hardening = find(tasks, "harden");
        assertEquals(sowing.plusDays(18), hardening.startDate);
        for (ScheduledTask task : tasks) {
            assertTrue(task.phase == 1);
        }
        assertEquals(sowing, find(tasks, "sow").startDate);
    }

    @Test
    public void afterSowingKeepsFieldPrepAlongsideNursery() {
        LocalDate sowing = START.plusDays(7);
        TomatoWorkProgramScheduler.Input input = new TomatoWorkProgramScheduler.Input(
                START, 1.0, "Determinate", sowing, sowing, null, null);
        List<ScheduledTask> tasks = TomatoWorkProgramScheduler.generate(input, sowing.plusDays(25));

        assertTrue(tasks.stream().anyMatch(task -> task.id.startsWith("plow-")));
        assertTrue(tasks.stream().anyMatch(task -> task.id.startsWith("harrow-")));
        assertTrue(tasks.stream().anyMatch(task -> task.id.startsWith("beds-")));
        assertTrue(tasks.stream().anyMatch(task -> task.id.startsWith("land-water-")));
        assertTrue(tasks.stream().anyMatch(task -> task.id.startsWith("sow-")));
        assertTrue(tasks.stream().anyMatch(task -> task.id.startsWith("seedling-water-")));

        ScheduledTask beds = find(tasks, "beds");
        // Furrows aim ~2 days before typical DAS-25 transplant when transplant is unset.
        assertEquals(sowing.plusDays(23), beds.startDate);
    }

    @Test
    public void furrowsTargetTwoDaysBeforeRecordedTransplant() {
        LocalDate sowing = START.plusDays(5);
        LocalDate transplant = sowing.plusDays(28);
        TomatoWorkProgramScheduler.Input input = new TomatoWorkProgramScheduler.Input(
                START, 0.1, "Determinate", sowing, sowing, transplant, null);
        List<ScheduledTask> tasks = TomatoWorkProgramScheduler.generate(input, transplant);
        assertEquals(transplant.minusDays(2), find(tasks, "beds").startDate);
    }

    @Test
    public void determinateVarietyHasNoTrellising() {
        LocalDate transplant = START.plusDays(30);
        TomatoWorkProgramScheduler.Input input = new TomatoWorkProgramScheduler.Input(
                START, 1.0, "Determinate", START, START, transplant, null);
        for (ScheduledTask task : TomatoWorkProgramScheduler.generate(input, transplant.plusDays(40))) {
            assertFalse(task.title.toLowerCase().contains("trellis"));
        }
    }

    @Test
    public void noTransplantDateProducesOnlyPhaseOneTasks() {
            LocalDate sowing = START.plusDays(2);
            TomatoWorkProgramScheduler.Input input = new TomatoWorkProgramScheduler.Input(
                    START, 1.0, "Determinate", START, sowing, null, null);
            for (ScheduledTask task : TomatoWorkProgramScheduler.generate(input, START.plusDays(60))) {
                assertEquals(1, task.phase);
            }
    }

    @Test
    public void trellisAndThirdSideDressingUseCorrectDatWindows() {
            LocalDate transplant = START;
            TomatoWorkProgramScheduler.Input input = new TomatoWorkProgramScheduler.Input(
                    START, 1.0, "sEmI-dEtErMiNaTe", START, START, transplant, null);
            List<ScheduledTask> tasks = TomatoWorkProgramScheduler.generate(input, transplant.plusDays(70));

            ScheduledTask install = find(tasks, "trellis-install");
            ScheduledTask third = find(tasks, "side-dress-3");
            assertEquals(transplant.plusDays(7), install.startDate);
            assertEquals(transplant.plusDays(13), install.endDate);
            assertTrue(tasks.stream().noneMatch(task -> task.id.startsWith("trellis-adjust")));
            assertEquals(transplant.plusDays(35), third.startDate);
            assertEquals(transplant.plusDays(42), third.endDate);
            assertEquals(2, third.phase);
    }

    @Test
    public void stopDatePreventsTasksAfterStopDate() {
            LocalDate transplant = START;
            LocalDate stop = transplant.plusDays(90);
            TomatoWorkProgramScheduler.Input input = new TomatoWorkProgramScheduler.Input(
                    START, 1.0, "Determinate", START, START, transplant, stop);
            assertTrue(TomatoWorkProgramScheduler.getTasksForDate(input, stop.plusDays(1)).isEmpty());
    }

    @Test
    public void phaseFiveMaintenanceContinuesUntilStopDate() {
        LocalDate transplant = START.plusDays(30);
        LocalDate stop = transplant.plusDays(100);
        LocalDate p3 = transplant.plusDays(14);
        LocalDate p4 = transplant.plusDays(28);
        LocalDate p5 = transplant.plusDays(42);
        TomatoWorkProgramScheduler.Input input = new TomatoWorkProgramScheduler.Input(
                START, 1.0, "Indeterminate", START, START, transplant, stop,
                null, TomatoWorkProgramScheduler.DEFAULT_HECTARES_PER_PLOWING_DAY, 0, p3, p4, p5);
        List<ScheduledTask> tasks = TomatoWorkProgramScheduler.generate(input);
        ScheduledTask lastWater = null;
        for (ScheduledTask task : tasks) {
            if (task.id.startsWith("water-5-")) lastWater = task;
        }

        assertTrue(lastWater != null);
        assertTrue(!lastWater.startDate.isAfter(stop));
        assertEquals(1, lastWater.frequencyDays);
    }

    @Test
    public void missedDayDelayCannotMoveScheduledDates() {
        TomatoWorkProgramScheduler.Input delayed = new TomatoWorkProgramScheduler.Input(
                START, 1.0, "Determinate", START, START, START.plusDays(10), null,
                START.plusDays(20), 0.25, 5);
        assertEquals(START, find(TomatoWorkProgramScheduler.generate(delayed, START.plusDays(20)),
                "sow").startDate);
        assertEquals(2, com.android.tomatoapp.task.data.TaskSchedule.getPhaseNumber(
                START, START.plusDays(10), null, START.plusDays(10)));
    }

    @Test
    public void sowingTargetIsDayEightAndConfirmedSeedsDoNotRepeat() {
        TomatoWorkProgramScheduler.Input input = new TomatoWorkProgramScheduler.Input(
                START, 1.0, "Determinate", START, null, null, null,
                START.plusDays(7), 0.10);
        assertTrue(TomatoWorkProgramScheduler.getTasksForDate(input, START.plusDays(6))
                .stream().noneMatch(task -> "milestone-sowing".equals(task.id)));
        assertTrue(TomatoWorkProgramScheduler.getTasksForDate(input, START.plusDays(7))
                .stream().anyMatch(task -> "milestone-sowing".equals(task.id)));
    }

    @Test
    public void phaseFunctionUsesTransplantDateAndDatWindows() {
        assertEquals(1, com.android.tomatoapp.task.data.TaskSchedule.getPhaseNumber(
                START, null, null, START.plusDays(100)));
        LocalDate transplant = START.plusDays(10);
        assertEquals(2, com.android.tomatoapp.task.data.TaskSchedule.getPhaseNumber(
                START, transplant, null, transplant.plusDays(27)));
        assertEquals(2, com.android.tomatoapp.task.data.TaskSchedule.getPhaseNumber(
                START, transplant, null, transplant.plusDays(80)));
        LocalDate p3 = transplant.plusDays(20);
        LocalDate p4 = transplant.plusDays(40);
        LocalDate p5 = transplant.plusDays(60);
        assertEquals(3, com.android.tomatoapp.task.data.TaskSchedule.getPhaseNumber(
                START, transplant, null, p3, p3, p4, p5));
        assertEquals(4, com.android.tomatoapp.task.data.TaskSchedule.getPhaseNumber(
                START, transplant, null, p4, p3, p4, p5));
        assertEquals(5, com.android.tomatoapp.task.data.TaskSchedule.getPhaseNumber(
                START, transplant, null, p5, p3, p4, p5));
    }

    @Test
    public void scansInPhasesTwoAndThreeAreMondayAndThursday() {
        LocalDate transplant = LocalDate.of(2026, 11, 2);
        LocalDate phase3 = LocalDate.of(2026, 11, 16);
        TomatoWorkProgramScheduler.Input input = new TomatoWorkProgramScheduler.Input(
                transplant.minusDays(20), 1.0, "Determinate", transplant.minusDays(20),
                transplant.minusDays(18), transplant, null,
                null, 0.10, 0, phase3, null, null);
        List<ScheduledTask> tasks = TomatoWorkProgramScheduler.generate(input, phase3.plusDays(14));
        boolean sawMonday = false;
        boolean sawThursday = false;
        for (ScheduledTask task : tasks) {
            if (task.id.startsWith("monitor-2-") || task.id.startsWith("monitor-3-")) {
                java.time.DayOfWeek day = task.startDate.getDayOfWeek();
                assertTrue(day == java.time.DayOfWeek.MONDAY || day == java.time.DayOfWeek.THURSDAY);
                if (day == java.time.DayOfWeek.MONDAY) sawMonday = true;
                if (day == java.time.DayOfWeek.THURSDAY) sawThursday = true;
                assertEquals("twice a week (Mon and Thu)", task.details);
            }
            if (task.id.startsWith("monitor-4-")) {
                throw new AssertionError("phase 4 scan without a phase 4 date");
            }
        }
        assertTrue(sawMonday);
        assertTrue(sawThursday);
    }

    private static ScheduledTask find(List<ScheduledTask> tasks, String prefix) {
        for (ScheduledTask task : tasks) {
            if (task.id.startsWith(prefix + "-")) return task;
        }
        throw new AssertionError("Missing task: " + prefix);
    }

    private static TomatoWorkProgramScheduler.Input inputFor(
            TomatoWorkProgramScheduler.Input input, LocalDate today) {
        return new TomatoWorkProgramScheduler.Input(
                input.plantingStartDate, input.farmAreaHectares, input.variety,
                input.seedsConfirmedDate, input.sowingDate, input.transplantDate,
                input.stopDate, today, input.hectaresPerPlowingDay);
    }
}
