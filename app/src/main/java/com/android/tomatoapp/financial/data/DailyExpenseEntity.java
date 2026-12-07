package com.android.tomatoapp.financial.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Local cache of one day's expense log for a work program.
 * expensesJson mirrors the Firebase dailyExpenses/{dateKey} node.
 */
@Entity(tableName = "daily_expenses")
public class DailyExpenseEntity {

    @PrimaryKey
    @NonNull
    public String id; // userId|programId|dateKey

    public String userId;
    public String programId;
    /** Firebase child key under dailyExpenses (calendar date or catch-up key). */
    public String dateKey;
    public String expensesJson;
    public long timestamp;
    public long lastUpdated;

    public DailyExpenseEntity() {
        this.id = "";
    }

    public DailyExpenseEntity(@NonNull String id,
                              String userId,
                              String programId,
                              String dateKey,
                              String expensesJson,
                              long timestamp,
                              long lastUpdated) {
        this.id = id;
        this.userId = userId;
        this.programId = programId;
        this.dateKey = dateKey;
        this.expensesJson = expensesJson;
        this.timestamp = timestamp;
        this.lastUpdated = lastUpdated;
    }

    public static String buildId(String userId, String programId, String dateKey) {
        return userId + "|" + programId + "|" + dateKey;
    }

    public static String syncEntityId(String programId, String dateKey) {
        return programId + "|" + dateKey;
    }
}
