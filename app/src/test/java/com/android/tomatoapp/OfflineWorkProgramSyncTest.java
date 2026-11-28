package com.android.tomatoapp;

import com.android.tomatoapp.core.sync.OfflineSyncRules;
import com.android.tomatoapp.workprogram.data.WorkProgramNodeMap;

import org.junit.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OfflineWorkProgramSyncTest {

    @Test
    public void fullNodeContainsEveryProgramKeyAndNotExtraJson() {
        WorkProgramNodeMap.Input input = new WorkProgramNodeMap.Input();
        input.cultivarName = "Diamante";
        input.startingDate = "2026-01-02";
        input.areaSize = 1.5;
        input.projectedIncome = 0;
        input.projectedExpenses = 0;
        input.adjustedIncome = 0;
        input.adjustedExpenses = 0;
        input.intakeStartPhase = 2;
        input.plantingStartDate = "2026-01-01";
        input.placementDate = "2026-01-02";
        input.placementSource = "onboarding";
        input.placementCreatedAt = 1000L;
        input.plantCount = 40L;
        input.includePlacement = true;
        input.seedsConfirmedDate = "2026-01-01";
        input.sowingDate = "2026-01-01";
        input.transplantDate = "2026-01-02";
        input.stopDate = "";
        Map<String, Object> intake = new LinkedHashMap<>();
        intake.put("startPhase", 2);
        intake.put("sowingDate", "2026-01-01");
        input.intake = intake;

        Map<String, Object> node = WorkProgramNodeMap.build(input);

        for (String key : Arrays.asList(
                "cultivarName", "startingDate", "areaSize",
                "projectedIncome", "projectedExpenses", "adjustedIncome", "adjustedExpenses",
                "intakeStartPhase", "intake", "placement", "placementDate",
                "plantingStartDate", "placementSource", "placementStartPhase",
                "plantCount", "seedsConfirmedDate", "sowingDate", "transplantDate",
                "detectionHistories")) {
            assertTrue("missing " + key, node.containsKey(key));
        }
        assertFalse(node.containsKey("extraJson"));
        assertFalse(node.containsKey("stopDate"));

        @SuppressWarnings("unchecked")
        Map<String, Object> placement = (Map<String, Object>) node.get("placement");
        assertTrue(placement.containsKey("answers"));
        assertTrue(placement.containsKey("startPhase"));
        assertTrue(placement.containsKey("createdAt"));
        assertTrue(placement.containsKey("placementDate"));
        assertEquals(intake, placement.get("answers"));
    }

    @Test
    public void missingRemoteRowIsDeletedOnlyWhenOnlineOldAndIdle() {
        long day = OfflineSyncRules.MISSING_ROW_MIN_AGE_MS;
        assertFalse(OfflineSyncRules.mayDeleteMissingLocalRow(false, day + 1, false));
        assertFalse(OfflineSyncRules.mayDeleteMissingLocalRow(true, day, false));
        assertFalse(OfflineSyncRules.mayDeleteMissingLocalRow(true, day + 1, true));
        assertTrue(OfflineSyncRules.mayDeleteMissingLocalRow(true, day + 1, false));
    }

    @Test
    public void queueKeepsOrderAndStopsOnFirstFailure() {
        List<OfflineSyncRules.ActionOutcome> ordered = Arrays.asList(
                new OfflineSyncRules.ActionOutcome("first", true),
                new OfflineSyncRules.ActionOutcome("second", true),
                new OfflineSyncRules.ActionOutcome("third", false),
                new OfflineSyncRules.ActionOutcome("fourth", true));
        assertEquals(Arrays.asList("first", "second"),
                OfflineSyncRules.completedBeforeFailure(ordered));
    }
}
