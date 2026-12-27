package com.android.tomatoapp.core.database;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.android.tomatoapp.detection.data.DetectionActionDao;
import com.android.tomatoapp.detection.data.DetectionActionEntity;
import com.android.tomatoapp.detection.data.DetectionHistoryDao;
import com.android.tomatoapp.detection.data.DetectionHistoryEntity;
import com.android.tomatoapp.common.models.UserLocationDao;
import com.android.tomatoapp.common.models.UserLocationEntity;
import com.android.tomatoapp.financial.data.CalculationDao;
import com.android.tomatoapp.financial.data.CalculationEntity;
import com.android.tomatoapp.financial.data.DailyExpenseDao;
import com.android.tomatoapp.financial.data.DailyExpenseEntity;
import com.android.tomatoapp.financial.data.HarvestLogDao;
import com.android.tomatoapp.financial.data.HarvestLogEntity;
import com.android.tomatoapp.monitoring.data.PlantMonitoringDao;
import com.android.tomatoapp.monitoring.data.PlantMonitoringEntity;
import com.android.tomatoapp.settings.data.SettingsDao;
import com.android.tomatoapp.settings.data.SettingsEntity;
import com.android.tomatoapp.task.data.TaskDao;
import com.android.tomatoapp.task.data.TaskEntity;
import com.android.tomatoapp.weather.data.WeatherData;
import com.android.tomatoapp.weather.data.WeatherDataDao;
import com.android.tomatoapp.workprogram.data.WorkProgramDao;
import com.android.tomatoapp.workprogram.data.WorkProgramEntity;
import com.android.tomatoapp.core.sync.SyncActionDao;
import com.android.tomatoapp.core.sync.SyncActionEntity;

@Database(entities = {
        WorkProgramEntity.class,
        PlantMonitoringEntity.class,
        UserLocationEntity.class,
        WeatherData.class,
        CalculationEntity.class,
        DetectionHistoryEntity.class,
        TaskEntity.class,
        SettingsEntity.class,
        SyncActionEntity.class,
        DailyExpenseEntity.class,
        DetectionActionEntity.class,
        HarvestLogEntity.class
}, version = 16, exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {

    private static volatile AppDatabase INSTANCE;

    public static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE work_programs ADD COLUMN plantCount INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN seedsConfirmedDate TEXT");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN sowingDate TEXT");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN transplantDate TEXT");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN stopDate TEXT");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN phase3Date TEXT");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN phase4Date TEXT");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN phase5Date TEXT");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN loggedExpensesTotal REAL NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN awf REAL NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN afp REAL NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN marketValue REAL NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN financeLossPct REAL NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN phaseBudget1 REAL NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN phaseBudget2 REAL NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN phaseBudget3 REAL NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN phaseBudget4 REAL NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN phaseBudget5 REAL NOT NULL DEFAULT 0");
        }
    };

    public static final Migration MIGRATION_7_8 = new Migration(7, 8) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE tasks ADD COLUMN skipReason TEXT");
            database.execSQL("ALTER TABLE tasks ADD COLUMN skipNote TEXT");
            database.execSQL("ALTER TABLE tasks ADD COLUMN weatherNote TEXT");
            database.execSQL("ALTER TABLE tasks ADD COLUMN late INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE tasks ADD COLUMN scanLinked INTEGER NOT NULL DEFAULT 0");
        }
    };

    public static final Migration MIGRATION_8_9 = new Migration(8, 9) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE work_programs ADD COLUMN estimatedYieldKg REAL NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN estimatedYieldPerHa REAL NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN costPerKg REAL NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN estimatedHarvestDate TEXT");
        }
    };

    /** Offline read fallback. Existing rows stay valid: phase 1, null dates, null extra JSON. */
    public static final Migration MIGRATION_9_10 = new Migration(9, 10) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE work_programs ADD COLUMN intakeStartPhase INTEGER NOT NULL DEFAULT 1");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN placementDate TEXT");
            database.execSQL("ALTER TABLE work_programs ADD COLUMN extraJson TEXT");
        }
    };

    /** Offline cache for workPrograms/{id}/dailyExpenses/{dateKey}. */
    public static final Migration MIGRATION_10_11 = new Migration(10, 11) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL(
                    "CREATE TABLE IF NOT EXISTS daily_expenses ("
                            + "id TEXT NOT NULL, "
                            + "userId TEXT, "
                            + "programId TEXT, "
                            + "dateKey TEXT, "
                            + "expensesJson TEXT, "
                            + "timestamp INTEGER NOT NULL, "
                            + "lastUpdated INTEGER NOT NULL, "
                            + "PRIMARY KEY(id))"
            );
        }
    };

    /** Follow-up tasks generated from linked disease/pest scans. */
    public static final Migration MIGRATION_11_12 = new Migration(11, 12) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL(
                    "CREATE TABLE IF NOT EXISTS detection_actions ("
                            + "id TEXT NOT NULL, "
                            + "userId TEXT, "
                            + "programId TEXT, "
                            + "detectionId TEXT, "
                            + "diseaseLabel TEXT, "
                            + "title TEXT, "
                            + "details TEXT, "
                            + "dueDate TEXT, "
                            + "status TEXT, "
                            + "actionKind TEXT, "
                            + "sortOrder INTEGER NOT NULL, "
                            + "createdAt INTEGER NOT NULL, "
                            + "lastUpdated INTEGER NOT NULL, "
                            + "PRIMARY KEY(id))"
            );
        }
    };

    /** Repeated harvest picks mapped into finance / yield totals. */
    public static final Migration MIGRATION_12_13 = new Migration(12, 13) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL(
                    "CREATE TABLE IF NOT EXISTS harvest_logs ("
                            + "id TEXT NOT NULL, "
                            + "userId TEXT, "
                            + "programId TEXT, "
                            + "logId TEXT, "
                            + "harvestDate TEXT, "
                            + "quantityKg REAL NOT NULL, "
                            + "pricePerKg REAL NOT NULL, "
                            + "income REAL NOT NULL, "
                            + "notes TEXT, "
                            + "timestamp INTEGER NOT NULL, "
                            + "lastUpdated INTEGER NOT NULL, "
                            + "PRIMARY KEY(id))"
            );
        }
    };

    /** Temporary column from a reverted rename; keep for upgrade path. */
    public static final Migration MIGRATION_13_14 = new Migration(13, 14) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL(
                    "ALTER TABLE work_programs ADD COLUMN actualYieldPerHa REAL NOT NULL DEFAULT 0");
            database.execSQL(
                    "UPDATE work_programs SET actualYieldPerHa = actualYield WHERE actualYieldPerHa = 0");
        }
    };

    /** Revert to actualYield as the canonical harvest kg/ha field. */
    public static final Migration MIGRATION_14_15 = new Migration(14, 15) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            boolean hasActualYield = false;
            boolean hasActualYieldPerHa = false;
            try (android.database.Cursor c = database.query("PRAGMA table_info(work_programs)")) {
                int nameIdx = c.getColumnIndex("name");
                while (c.moveToNext()) {
                    String name = nameIdx >= 0 ? c.getString(nameIdx) : null;
                    if ("actualYield".equals(name)) hasActualYield = true;
                    if ("actualYieldPerHa".equals(name)) hasActualYieldPerHa = true;
                }
            }
            if (!hasActualYield) {
                database.execSQL(
                        "ALTER TABLE work_programs ADD COLUMN actualYield REAL NOT NULL DEFAULT 0");
            }
            if (hasActualYieldPerHa) {
                database.execSQL(
                        "UPDATE work_programs SET actualYield = actualYieldPerHa"
                                + " WHERE (actualYield = 0 OR actualYield IS NULL) AND actualYieldPerHa > 0");
            }
        }
    };

    /**
     * Detection boxes and the "other detections" list are saved with each scan, so a reopened
     * scan shows them again. Old rows get NULL, which the results screen treats as "no boxes".
     */
    public static final Migration MIGRATION_15_16 = new Migration(15, 16) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE detection_history ADD COLUMN boxes TEXT");
            database.execSQL("ALTER TABLE detection_history ADD COLUMN topPredictions TEXT");
        }
    };

    public abstract WorkProgramDao workProgramDao();
    public abstract PlantMonitoringDao plantMonitoringDao();
    public abstract WeatherDataDao weatherDataDao();
    public abstract CalculationDao calculationDao();
    public abstract DetectionHistoryDao detectionHistoryDao();
    public abstract DetectionActionDao detectionActionDao();
    public abstract TaskDao taskDao();
    public abstract SettingsDao settingsDao();
    public abstract SyncActionDao syncActionDao();
    public abstract UserLocationDao userLocationDao();
    public abstract DailyExpenseDao dailyExpenseDao();
    public abstract HarvestLogDao harvestLogDao();

    public static AppDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    AppDatabase.class,
                                    "tomatoapp_db"
                            )
                            .addMigrations(MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10,
                                    MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14,
                                    MIGRATION_14_15, MIGRATION_15_16)
                            // LocalDataManager exposes synchronous reads used from UI threads
                            // (DailyTask, expenses, detection follow-ups).
                            .allowMainThreadQueries()
                            .fallbackToDestructiveMigrationFrom(1, 2, 3, 4, 5)
                            .build();
                }
            }
        }
        return INSTANCE;
    }
}
