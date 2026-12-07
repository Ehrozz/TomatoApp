package com.android.tomatoapp.detection.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Follow-up farm action created from a linked disease/pest scan.
 * Shown inside Daily Tasks and synced to Firebase for research panels.
 */
@Entity(tableName = "detection_actions")
public class DetectionActionEntity {

    @PrimaryKey
    @NonNull
    public String id;

    public String userId;
    public String programId;
    public String detectionId;
    public String diseaseLabel;
    public String title;
    public String details;
    /** yyyy-MM-dd when this action should appear in Daily Tasks. */
    public String dueDate;
    /** pending | completed | skipped */
    public String status;
    /** treatment | recheck | cultural */
    public String actionKind;
    public int sortOrder;
    public long createdAt;
    public long lastUpdated;

    public DetectionActionEntity() {
        this.id = "";
    }

    public DetectionActionEntity(@NonNull String id,
                                 String userId,
                                 String programId,
                                 String detectionId,
                                 String diseaseLabel,
                                 String title,
                                 String details,
                                 String dueDate,
                                 String status,
                                 String actionKind,
                                 int sortOrder,
                                 long createdAt,
                                 long lastUpdated) {
        this.id = id;
        this.userId = userId;
        this.programId = programId;
        this.detectionId = detectionId;
        this.diseaseLabel = diseaseLabel;
        this.title = title;
        this.details = details;
        this.dueDate = dueDate;
        this.status = status;
        this.actionKind = actionKind;
        this.sortOrder = sortOrder;
        this.createdAt = createdAt;
        this.lastUpdated = lastUpdated;
    }
}
