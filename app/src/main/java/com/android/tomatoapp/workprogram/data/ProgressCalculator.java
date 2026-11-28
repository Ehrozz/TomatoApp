package com.android.tomatoapp.workprogram.data;

import com.android.tomatoapp.task.data.ScheduledTask;
import com.android.tomatoapp.task.data.TaskTemplate;
import com.android.tomatoapp.task.data.TomatoWorkProgramScheduler;

import android.util.Log;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ProgressCalculator {
    public static final class Result {
        public final int overall;
        public final int[] stages;
        public final int completed;
        public final int total;

        private Result(int overall, int[] stages, int completed, int total) {
            this.overall = overall;
            this.stages = stages;
            this.completed = completed;
            this.total = total;
        }
    }

    private ProgressCalculator() {}

    public static Result calculate(LocalDate planting, LocalDate seeds, LocalDate sowing,
                                   LocalDate transplant, LocalDate stop, LocalDate placement,
                                   int startPhase, String variety, double area,
                                   LocalDate today, Set<LocalDate> completedDays) {
        return calculate(planting, seeds, sowing, transplant, stop, placement, startPhase,
                variety, area, today, completedDays, null, null, null);
    }

    public static Result calculate(LocalDate planting, LocalDate seeds, LocalDate sowing,
                                   LocalDate transplant, LocalDate stop, LocalDate placement,
                                   int startPhase, String variety, double area,
                                   LocalDate today, Set<LocalDate> completedDays,
                                   LocalDate p3, LocalDate p4, LocalDate p5) {
        if (planting == null || today == null) return new Result(0, new int[5], 0, 0);
        // Unstarted phases stay empty. Open phases stop at displayEnd, not planting+365.
        com.android.tomatoapp.task.data.PhaseTimeline timeline =
                new com.android.tomatoapp.task.data.PhaseTimeline(
                        planting, sowing, transplant, p3, p4, p5, stop);
        LocalDate horizon = today;
        for (int phase = 1; phase <= 5; phase++) {
            LocalDate end = timeline.displayEnd(phase, today);
            if (end != null && end.isAfter(horizon)) horizon = end;
        }
        if (stop != null && horizon.isAfter(stop)) horizon = stop;
        TomatoWorkProgramScheduler.Input input = new TomatoWorkProgramScheduler.Input(
                planting, Math.max(0.01, area), variety, seeds, sowing,
                transplant, stop, today,
                TomatoWorkProgramScheduler.DEFAULT_HECTARES_PER_PLOWING_DAY, 0, p3, p4, p5);
        List<ScheduledTask> tasks = TomatoWorkProgramScheduler.generate(input, horizon);
                Set<LocalDate> completed = completedDays == null
                        ? new HashSet<>() : completedDays;
                List<Set<LocalDate>> phaseDates = new java.util.ArrayList<>();
                for (int i = 0; i < 5; i++) phaseDates.add(new HashSet<>());
                for (int phase = 1; phase <= 5; phase++) {
                    LocalDate start = timeline.startOf(phase);
                    LocalDate end = timeline.displayEnd(phase, today);
                    if (start == null || end == null) continue;
                    for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
                        boolean working = false;
                        for (ScheduledTask task : tasks) {
                            if ((task.type == TaskTemplate.Type.MAIN
                                    || task.type == TaskTemplate.Type.MAINTENANCE)
                                    && task.occursOn(date)) {
                                working = true;
                                break;
                            }
                        }
                        if (working) phaseDates.get(phase - 1).add(date);
                    }
                }
                int completedTotal = 0;
                int total = 0;
                double[] percentages = new double[5];
                int[] stages = new int[5];
                boolean[] confirmed = { transplant != null, p3 != null, p4 != null, p5 != null, stop != null };
                for (int i = 0; i < phaseDates.size(); i++) {
                    int totalDays = phaseDates.get(i).size();
                    int doneDays = 0;
                    int phase = i + 1;
                    if (phase < startPhase
                            || (transplant != null && phase == 5 && stop != null && !stop.isAfter(today))) {
                        doneDays = totalDays;
                    } else {
                        for (LocalDate date : phaseDates.get(i)) {
                            if (completed.contains(date)) doneDays++;
                        }
                    }
                    if (phase > startPhase && !confirmed[i - 1]) doneDays = 0;
                    total += totalDays;
                    completedTotal += doneDays;
                    percentages[i] = totalDays == 0 ? 0 : doneDays * 100.0 / totalDays;
                    if (!confirmed[i] && phase >= startPhase) percentages[i] = Math.min(percentages[i], 99);
                    stages[i] = (int) Math.round(percentages[i]);
                }
                double average = 0;
                for (double percentage : percentages) average += percentage;
                int overall = (int) Math.round(average / percentages.length);
                try {
                    Log.d("Progress", "pcts=" + Arrays.toString(percentages) + " completedDays="
                            + completed.size() + " startPhase=" + startPhase + " transplant=" + transplant);
                } catch (RuntimeException ignored) {
                    // Unit tests run without an Android log implementation.
                }
                return new Result(overall, stages, completedTotal, total);
    }

}
