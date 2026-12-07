package com.android.tomatoapp.financial.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface HarvestLogDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(HarvestLogEntity entity);

    @Query("SELECT * FROM harvest_logs WHERE id = :id")
    HarvestLogEntity getById(String id);

    @Query("SELECT * FROM harvest_logs WHERE userId = :userId AND programId = :programId AND logId = :logId")
    HarvestLogEntity getByKey(String userId, String programId, String logId);

    @Query("SELECT * FROM harvest_logs WHERE userId = :userId AND programId = :programId ORDER BY harvestDate ASC, timestamp ASC")
    List<HarvestLogEntity> getByProgram(String userId, String programId);

    @Query("SELECT * FROM harvest_logs WHERE userId = :userId")
    List<HarvestLogEntity> getAllByUser(String userId);

    @Query("SELECT COALESCE(SUM(quantityKg), 0) FROM harvest_logs WHERE userId = :userId AND programId = :programId")
    double sumQuantityKg(String userId, String programId);

    @Query("SELECT COALESCE(SUM(income), 0) FROM harvest_logs WHERE userId = :userId AND programId = :programId")
    double sumIncome(String userId, String programId);

    @Query("DELETE FROM harvest_logs WHERE id = :id")
    void deleteById(String id);

    @Query("DELETE FROM harvest_logs WHERE userId = :userId AND programId = :programId")
    void deleteByProgram(String userId, String programId);

    @Query("DELETE FROM harvest_logs WHERE userId = :userId")
    void deleteAllByUser(String userId);
}
