package com.android.tomatoapp.financial.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * One harvest pick for a work program. Farmers harvest repeatedly while plants have fruit.
 * Mirrors Firebase workPrograms/{programId}/harvestLogs/{logId}.
 */
@Entity(tableName = "harvest_logs")
public class HarvestLogEntity {

    @PrimaryKey
    @NonNull
    public String id; // userId|programId|logId

    public String userId;
    public String programId;
    /** Stable Firebase child key under harvestLogs. */
    public String logId;
    /** Calendar date of this pick (yyyy-MM-dd). */
    public String harvestDate;
    public double quantityKg;
    public double pricePerKg;
    /** quantityKg * pricePerKg at save time. */
    public double income;
    public String notes;
    public long timestamp;
    public long lastUpdated;

    public HarvestLogEntity() {
        this.id = "";
    }

    public HarvestLogEntity(@NonNull String id,
                            String userId,
                            String programId,
                            String logId,
                            String harvestDate,
                            double quantityKg,
                            double pricePerKg,
                            double income,
                            String notes,
                            long timestamp,
                            long lastUpdated) {
        this.id = id;
        this.userId = userId;
        this.programId = programId;
        this.logId = logId;
        this.harvestDate = harvestDate;
        this.quantityKg = quantityKg;
        this.pricePerKg = pricePerKg;
        this.income = income;
        this.notes = notes;
        this.timestamp = timestamp;
        this.lastUpdated = lastUpdated;
    }

    public static String buildId(String userId, String programId, String logId) {
        return userId + "|" + programId + "|" + logId;
    }

    public static String syncEntityId(String programId, String logId) {
        return programId + "|" + logId;
    }
}
