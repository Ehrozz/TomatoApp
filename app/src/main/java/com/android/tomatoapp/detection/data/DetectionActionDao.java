package com.android.tomatoapp.detection.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface DetectionActionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(DetectionActionEntity entity);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertAll(List<DetectionActionEntity> entities);

    @Query("SELECT * FROM detection_actions WHERE id = :id")
    DetectionActionEntity getById(String id);

    @Query("SELECT * FROM detection_actions WHERE userId = :userId AND programId = :programId AND dueDate = :dueDate ORDER BY sortOrder ASC, createdAt ASC")
    List<DetectionActionEntity> getByProgramAndDate(String userId, String programId, String dueDate);

    @Query("SELECT * FROM detection_actions WHERE userId = :userId AND programId = :programId ORDER BY dueDate ASC, sortOrder ASC")
    List<DetectionActionEntity> getByProgram(String userId, String programId);

    @Query("SELECT COUNT(*) FROM detection_actions WHERE userId = :userId AND programId = :programId AND dueDate IS NOT NULL AND dueDate != '' AND status = 'pending'")
    int countPendingForProgram(String userId, String programId);

    @Query("SELECT COUNT(*) FROM detection_actions WHERE userId = :userId AND programId = :programId AND dueDate = :dueDate AND status = 'pending'")
    int countPendingForDate(String userId, String programId, String dueDate);

    /** Only actions that already have a calendar due date (excludes awaiting rechecks). */
    @Query("SELECT COUNT(*) FROM detection_actions WHERE userId = :userId AND programId = :programId AND dueDate IS NOT NULL AND dueDate != ''")
    int countAllForProgram(String userId, String programId);

    @Query("SELECT COUNT(*) FROM detection_actions WHERE userId = :userId AND programId = :programId AND dueDate IS NOT NULL AND dueDate != '' AND status = 'completed'")
    int countCompletedForProgram(String userId, String programId);

    @Query("UPDATE detection_actions SET status = :status, lastUpdated = :updatedAt WHERE id = :id")
    void updateStatus(String id, String status, long updatedAt);

    @Query("DELETE FROM detection_actions WHERE userId = :userId AND programId = :programId")
    void deleteByProgram(String userId, String programId);

    @Query("DELETE FROM detection_actions WHERE userId = :userId")
    void deleteAllByUser(String userId);

    @Query("SELECT COUNT(*) FROM detection_actions WHERE userId = :userId AND programId = :programId AND detectionId = :detectionId AND title = :title AND status = 'pending'")
    int countOpenDuplicate(String userId, String programId, String detectionId, String title);

    @Query("SELECT * FROM detection_actions WHERE userId = :userId AND programId = :programId AND detectionId = :detectionId ORDER BY sortOrder ASC, createdAt ASC")
    List<DetectionActionEntity> getByDetection(String userId, String programId, String detectionId);

    @Query("SELECT COUNT(*) FROM detection_actions WHERE userId = :userId AND programId = :programId AND detectionId = :detectionId AND actionKind != 'recheck' AND status != 'completed' AND status != 'skipped'")
    int countOpenTreatmentActions(String userId, String programId, String detectionId);

    @Query("SELECT * FROM detection_actions WHERE userId = :userId AND programId = :programId AND detectionId = :detectionId AND actionKind = 'recheck' LIMIT 1")
    DetectionActionEntity getRecheckForDetection(String userId, String programId, String detectionId);

    /** Open follow-ups for a detection (pending treatment/care or awaiting recheck). */
    @Query("SELECT * FROM detection_actions WHERE userId = :userId AND programId = :programId AND detectionId = :detectionId AND (status = 'pending' OR status = 'awaiting_treatment') ORDER BY sortOrder ASC, createdAt ASC")
    List<DetectionActionEntity> getOpenByDetection(String userId, String programId, String detectionId);

    @Query("DELETE FROM detection_actions WHERE id = :id")
    void deleteById(String id);
}
