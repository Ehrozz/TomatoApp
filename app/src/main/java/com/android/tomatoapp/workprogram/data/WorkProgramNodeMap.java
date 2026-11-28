package com.android.tomatoapp.workprogram.data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds the Firebase work-program node once. extraJson is local-only and is never a key here.
 */
public final class WorkProgramNodeMap {

    private WorkProgramNodeMap() {}

    public static final class Input {
        public String cultivarName;
        public String startingDate;
        public double areaSize;
        public double projectedIncome;
        public double projectedExpenses;
        public double adjustedIncome;
        public double adjustedExpenses;
        public int intakeStartPhase = 1;
        public Map<String, Object> intake;
        public String seedsConfirmedDate;
        public String sowingDate;
        public String transplantDate;
        public String stopDate;
        public String phase3Date;
        public String phase4Date;
        public String phase5Date;
        public String plantingStartDate;
        public String placementDate;
        public String placementSource;
        public Long plantCount;
        public long placementCreatedAt;
        public Map<String, Object> detectionHistories;
        /** True when the farmer answered the ongoing-planting intake. */
        public boolean includePlacement;
    }

    public static Map<String, Object> build(Input in) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("cultivarName", in.cultivarName);
        data.put("startingDate", in.startingDate);
        data.put("areaSize", in.areaSize);
        data.put("projectedIncome", in.projectedIncome);
        data.put("projectedExpenses", in.projectedExpenses);
        data.put("adjustedIncome", in.adjustedIncome);
        data.put("adjustedExpenses", in.adjustedExpenses);
        data.put("intakeStartPhase", in.intakeStartPhase);
        data.put("detectionHistories",
                in.detectionHistories != null ? in.detectionHistories : new LinkedHashMap<String, Object>());
        if (in.plantingStartDate != null && !in.plantingStartDate.isEmpty()) {
            data.put("plantingStartDate", in.plantingStartDate);
        }
        if (in.intake != null) {
            data.put("intake", in.intake);
        }
        putIfPresent(data, "seedsConfirmedDate", in.seedsConfirmedDate);
        putIfPresent(data, "sowingDate", in.sowingDate);
        putIfPresent(data, "transplantDate", in.transplantDate);
        putIfPresent(data, "stopDate", in.stopDate);
        putIfPresent(data, "phase3Date", in.phase3Date);
        putIfPresent(data, "phase4Date", in.phase4Date);
        putIfPresent(data, "phase5Date", in.phase5Date);
        if (in.includePlacement) {
            data.put("placementDate", in.placementDate);
            data.put("placementStartPhase", in.intakeStartPhase);
            Map<String, Object> placement = new LinkedHashMap<>();
            if (in.intake != null) {
                placement.put("answers", in.intake);
            }
            placement.put("startPhase", in.intakeStartPhase);
            placement.put("createdAt", in.placementCreatedAt);
            placement.put("placementDate", in.placementDate);
            data.put("placement", placement);
            data.put("placementSource",
                    in.placementSource == null || in.placementSource.isEmpty()
                            ? "onboarding" : in.placementSource);
        }
        if (in.plantCount != null) {
            data.put("plantCount", in.plantCount);
        }
        return data;
    }

    private static void putIfPresent(Map<String, Object> data, String key, String value) {
        if (value != null && !value.isEmpty()) {
            data.put(key, value);
        }
    }
}
