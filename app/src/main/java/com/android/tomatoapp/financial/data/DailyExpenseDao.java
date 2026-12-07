package com.android.tomatoapp.financial.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface DailyExpenseDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(DailyExpenseEntity entity);

    @Query("SELECT * FROM daily_expenses WHERE id = :id")
    DailyExpenseEntity getById(String id);

    @Query("SELECT * FROM daily_expenses WHERE userId = :userId AND programId = :programId AND dateKey = :dateKey")
    DailyExpenseEntity getByKey(String userId, String programId, String dateKey);

    @Query("SELECT * FROM daily_expenses WHERE userId = :userId AND programId = :programId ORDER BY dateKey ASC")
    List<DailyExpenseEntity> getByProgram(String userId, String programId);

    @Query("SELECT * FROM daily_expenses WHERE userId = :userId")
    List<DailyExpenseEntity> getAllByUser(String userId);

    @Query("DELETE FROM daily_expenses WHERE id = :id")
    void deleteById(String id);

    @Query("DELETE FROM daily_expenses WHERE userId = :userId AND programId = :programId")
    void deleteByProgram(String userId, String programId);

    @Query("DELETE FROM daily_expenses WHERE userId = :userId")
    void deleteAllByUser(String userId);
}
