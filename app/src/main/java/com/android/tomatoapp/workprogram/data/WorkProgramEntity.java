package com.android.tomatoapp.workprogram.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import com.android.tomatoapp.season.data.SeasonHelper;

/**
 * Local representation of a work program for analytics.
 * Mirrors the Firebase structure and adds local-only fields if needed.
 */
@Entity(tableName = "work_programs")
public class WorkProgramEntity {

    @PrimaryKey
    @NonNull
    public String id; // Firebase programId

    public String userId;
    public String cultivarName;
    public double areaSize;
    public String startingDate;

    // Serialized JSON for phases and detection histories to keep it simple
    public String phasesJson;
    public String detectionHistoriesJson;

    public double projectedIncome;
    public double projectedExpenses;
    public double adjustedIncome;
    public double adjustedExpenses;

    /** Actual daily-log total for this program. Not stored in Room; filled from Firebase. */
    @Ignore
    public double loggedExpenses;
    public double phase1Completion;
    public double phase2Completion;
    public double phase3Completion;
    public double phase4Completion;
    public double phase5Completion;

    // Task tracking metrics
    public int totalTasks;
    public int completedTasks;
    public int missedTasks;
    public int skippedTasks;
    public double completionRate;

    // Research fields: Season classification
    public String season; // "on-season" or "off-season"
    public int seasonMonth; // 1-12
    public boolean isOffSeason;

    // Research fields: Yield tracking
    /** Realized harvest intensity (kg/ha) from harvest logs. Firebase key: actualYield. */
    public double actualYield;
    /**
     * Leftover Room column from a reverted rename. Prefer {@link #actualYield}.
     * Kept so schema validation still matches upgraded databases.
     */
    public double actualYieldPerHa;
    public double totalYield; // total kg harvested
    public String harvestDate; // Date when harvest was completed
    public long lastUpdated; // Timestamp for conflict resolution
    public int plantCount;
    public String seedsConfirmedDate;
    public String sowingDate;
    public String transplantDate;
    public String stopDate;
    public String phase3Date;
    public String phase4Date;
    public String phase5Date;
    public double loggedExpensesTotal;
    public double awf;
    public double afp;
    public double marketValue;
    public double financeLossPct;
    public double phaseBudget1;
    public double phaseBudget2;
    public double phaseBudget3;
    public double phaseBudget4;
    public double phaseBudget5;
    public double estimatedYieldKg;
    public double estimatedYieldPerHa;
    public double costPerKg;
    public String estimatedHarvestDate;

    /** Phase the farmer started in. 1 for a program that begins at land preparation. */
    public int intakeStartPhase = 1;
    /** Calendar day the ongoing planting was placed. Null for a program started at phase 1. */
    public String placementDate;
    /**
     * Local-only JSON: intake, placement, placementSource, plantingStartDate.
     * Never written to Firebase. MainActivity deserializes this class, so this must stay a String.
     */
    public String extraJson;

    /**
     * Default constructor required for Room.
     */
    public WorkProgramEntity() {
        this.id = "";
    }

    /**
     * Constructor without research fields (for backward compatibility).
     * Research fields will be auto-initialized.
     * @Ignore annotation tells Room to use the no-arg constructor instead.
     */
    @Ignore
    public WorkProgramEntity(@NonNull String id,
                             String userId,
                             String cultivarName,
                             double areaSize,
                             String startingDate,
                             String phasesJson,
                             String detectionHistoriesJson,
                             double projectedIncome,
                             double projectedExpenses,
                             double adjustedIncome,
                             double adjustedExpenses,
                             double phase1Completion,
                             double phase2Completion,
                             double phase3Completion,
                             double phase4Completion,
                             double phase5Completion,
                             int totalTasks,
                             int completedTasks,
                             int missedTasks,
                             int skippedTasks,
                             double completionRate) {
        this.id = id;
        this.userId = userId;
        this.cultivarName = cultivarName;
        this.areaSize = areaSize;
        this.startingDate = startingDate;
        this.phasesJson = phasesJson;
        this.detectionHistoriesJson = detectionHistoriesJson;
        this.projectedIncome = projectedIncome;
        this.projectedExpenses = projectedExpenses;
        this.adjustedIncome = adjustedIncome;
        this.adjustedExpenses = adjustedExpenses;
        this.phase1Completion = phase1Completion;
        this.phase2Completion = phase2Completion;
        this.phase3Completion = phase3Completion;
        this.phase4Completion = phase4Completion;
        this.phase5Completion = phase5Completion;
        this.totalTasks = totalTasks;
        this.completedTasks = completedTasks;
        this.missedTasks = missedTasks;
        this.skippedTasks = skippedTasks;
        this.completionRate = completionRate;
        
        // Auto-detect season from planting date
        if (startingDate != null && !startingDate.isEmpty()) {
            this.isOffSeason = SeasonHelper.isOffSeason(startingDate);
            this.season = SeasonHelper.getSeason(startingDate);
            this.seasonMonth = SeasonHelper.getSeasonMonth(startingDate);
        } else {
            this.isOffSeason = false;
            this.season = "unknown";
            this.seasonMonth = 0;
        }
        
        // Initialize yield fields
        this.actualYield = 0.0;
        this.totalYield = 0.0;
        this.harvestDate = null;
        this.lastUpdated = System.currentTimeMillis();
    }
    
    /**
     * Constructor with all fields including research fields.
     * @Ignore annotation tells Room to use the no-arg constructor instead.
     */
    @Ignore
    public WorkProgramEntity(@NonNull String id,
                             String userId,
                             String cultivarName,
                             double areaSize,
                             String startingDate,
                             String phasesJson,
                             String detectionHistoriesJson,
                             double projectedIncome,
                             double projectedExpenses,
                             double adjustedIncome,
                             double adjustedExpenses,
                             double phase1Completion,
                             double phase2Completion,
                             double phase3Completion,
                             double phase4Completion,
                             double phase5Completion,
                             int totalTasks,
                             int completedTasks,
                             int missedTasks,
                             int skippedTasks,
                             double completionRate,
                             String season,
                             int seasonMonth,
                             boolean isOffSeason,
                             double actualYield,
                             double totalYield,
                             String harvestDate) {
        this.id = id;
        this.userId = userId;
        this.cultivarName = cultivarName;
        this.areaSize = areaSize;
        this.startingDate = startingDate;
        this.phasesJson = phasesJson;
        this.detectionHistoriesJson = detectionHistoriesJson;
        this.projectedIncome = projectedIncome;
        this.projectedExpenses = projectedExpenses;
        this.adjustedIncome = adjustedIncome;
        this.adjustedExpenses = adjustedExpenses;
        this.phase1Completion = phase1Completion;
        this.phase2Completion = phase2Completion;
        this.phase3Completion = phase3Completion;
        this.phase4Completion = phase4Completion;
        this.phase5Completion = phase5Completion;
        this.totalTasks = totalTasks;
        this.completedTasks = completedTasks;
        this.missedTasks = missedTasks;
        this.skippedTasks = skippedTasks;
        this.completionRate = completionRate;
        this.season = season;
        this.seasonMonth = seasonMonth;
        this.isOffSeason = isOffSeason;
        this.actualYield = actualYield;
        this.totalYield = totalYield;
        this.harvestDate = harvestDate;
        this.lastUpdated = System.currentTimeMillis();
    }
}


