package com.android.tomatoapp.core.network;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;

import com.android.tomatoapp.common.models.UserLocationEntity;
import com.android.tomatoapp.common.utils.AppClock;
import com.android.tomatoapp.core.database.AppDatabase;
import com.android.tomatoapp.core.sync.OfflineSyncRules;
import com.android.tomatoapp.core.sync.SyncActionEntity;
import com.android.tomatoapp.detection.data.DetectionActionEntity;
import com.android.tomatoapp.detection.data.DetectionActionGenerator;
import com.android.tomatoapp.detection.data.DetectionHistoryEntity;
import com.android.tomatoapp.detection.data.DetectionHistoryManager;
import com.android.tomatoapp.financial.data.CalculationEntity;
import com.android.tomatoapp.financial.data.CalculationModel;
import com.android.tomatoapp.financial.data.DailyExpenseEntity;
import com.android.tomatoapp.financial.data.DailyExpenseMath;
import com.android.tomatoapp.financial.data.HarvestLogEntity;
import com.android.tomatoapp.notifications.NotificationPreferences;
import com.android.tomatoapp.season.data.SeasonHelper;
import com.android.tomatoapp.settings.data.SettingsEntity;
import com.android.tomatoapp.settings.data.SettingsPreferences;
import com.android.tomatoapp.task.data.TaskEntity;
import com.android.tomatoapp.workprogram.data.WorkProgramDataHelper;
import com.android.tomatoapp.workprogram.data.WorkProgramEntity;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.android.gms.tasks.Tasks;

public class LocalDataManager {
    private static final String TAG = "LocalDataManager";
    private static LocalDataManager instance;
    private final AppDatabase database;
    private final ExecutorService executorService;
    /** One queue action at a time, separate from the shared pool so a slow await cannot stall Room. */
    private final ExecutorService syncExecutor;
    private final Context context;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean syncQueueRunning = new AtomicBoolean(false);
    private final AtomicBoolean syncQueueRerun = new AtomicBoolean(false);
    /** Programs deleted locally. A legacy queued CREATE must not write them back. */
    private final Set<String> deletedProgramIds = ConcurrentHashMap.newKeySet();

    private static final String WEATHER_PREFS = "offline_weather";
    private static final String WEATHER_PENDING_KEY = "pending_programs";
    private static final long SYNC_AWAIT_SECONDS = 15L;

    public interface LocalWriteCallback {
        void onSuccess();
        void onFailure(Exception error);
    }

    private LocalDataManager(Context context) {
        this.context = context.getApplicationContext();
        database = AppDatabase.getInstance(this.context);
        executorService = Executors.newFixedThreadPool(2);
        syncExecutor = Executors.newSingleThreadExecutor();
    }

    public static synchronized LocalDataManager getInstance(Context context) {
        if (instance == null) {
            instance = new LocalDataManager(context.getApplicationContext());
        }
        return instance;
    }

    // Sync Work Programs from Firebase to Local (with conflict resolution)
    public void syncWorkProgramsFromFirebase(String userId) {
        syncWorkProgramsFromFirebase(userId, null);
    }

    public void syncWorkProgramsFromFirebase(String userId, Runnable onFinished) {
        executorService.execute(() -> {
            try {
                DatabaseReference dbRef = FirebaseDatabase.getInstance()
                        .getReference("users")
                        .child(userId)
                        .child("workPrograms");

                dbRef.addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        executorService.execute(() -> {
                            try {
                                List<WorkProgramEntity> localPrograms = database.workProgramDao().getAllForUser(userId);
                                java.util.Map<String, WorkProgramEntity> localMap = new java.util.HashMap<>();
                                for (WorkProgramEntity lp : localPrograms) {
                                    localMap.put(lp.id, lp);
                                }

                                int updatedCount = 0;
                                for (DataSnapshot child : snapshot.getChildren()) {
                                    String programId = child.getKey();
                                    if (programId == null) continue;
                                    if (database.syncActionDao().countForEntity(programId, "work_program") > 0) {
                                        continue;
                                    }

                                    WorkProgramEntity remoteEntity = parseWorkProgramFromSnapshot(child, programId, userId);
                                    if (remoteEntity != null) {
                                        // Undo mistaken top-level estimatedYieldPerHa rename; keep actualYield.
                                        restoreActualYieldFirebaseKey(dbRef.child(programId), child);
                                        WorkProgramEntity local = localMap.get(programId);
                                        // Conflict Resolution: Latest update wins
                                        if (local == null || remoteEntity.lastUpdated > local.lastUpdated) {
                                            if (local != null) {
                                                if (remoteEntity.actualYield == 0) remoteEntity.actualYield = local.actualYield;
                                                if (remoteEntity.totalYield == 0) remoteEntity.totalYield = local.totalYield;
                                                if (remoteEntity.estimatedYieldKg == 0) remoteEntity.estimatedYieldKg = local.estimatedYieldKg;
                                                if (remoteEntity.estimatedYieldPerHa == 0) remoteEntity.estimatedYieldPerHa = local.estimatedYieldPerHa;
                                                if (remoteEntity.costPerKg == 0) remoteEntity.costPerKg = local.costPerKg;
                                                if (remoteEntity.estimatedHarvestDate == null || remoteEntity.estimatedHarvestDate.isEmpty()) {
                                                    remoteEntity.estimatedHarvestDate = local.estimatedHarvestDate;
                                                }
                                                if (remoteEntity.extraJson == null || remoteEntity.extraJson.isEmpty()) {
                                                    remoteEntity.extraJson = local.extraJson;
                                                }
                                                if ((remoteEntity.placementDate == null || remoteEntity.placementDate.isEmpty())
                                                        && local.placementDate != null) {
                                                    remoteEntity.placementDate = local.placementDate;
                                                }
                                                if (remoteEntity.intakeStartPhase <= 1 && local.intakeStartPhase > 1) {
                                                    remoteEntity.intakeStartPhase = local.intakeStartPhase;
                                                }
                                            }
                                            database.workProgramDao().upsert(remoteEntity);
                                            updatedCount++;
                                        }
                                    }
                                }
                                Log.d(TAG, "Synced " + updatedCount + " work programs from Firebase (Conflict Resolution Applied)");
                            } catch (Exception e) {
                                Log.e(TAG, "Error syncing work programs", e);
                            } finally {
                                if (onFinished != null) mainHandler.post(onFinished);
                            }
                        });
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.e(TAG, "Error reading work programs", error.toException());
                        if (onFinished != null) mainHandler.post(onFinished);
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Error syncing work programs", e);
            }
        });
    }

    /**
     * Drains location, task-meta, and legacy work-program rows.
     * New program creates and deletes are not queued; they use one direct Firebase write.
     * A 15s timeout does not cancel a write Firebase has already stored on disk.
     */
    public void processSyncQueue(Context context, String userId) {
        if (userId == null) return;
        if (!syncQueueRunning.compareAndSet(false, true)) {
            syncQueueRerun.set(true);
            Log.d(TAG, "Sync queue already running; one more pass scheduled");
            return;
        }
        Context appContext = context != null ? context.getApplicationContext() : this.context;
        syncExecutor.execute(() -> {
            try {
                do {
                    syncQueueRerun.set(false);
                    runSyncQueueOnce(appContext, userId);
                } while (syncQueueRerun.get());
            } catch (Exception e) {
                Log.e(TAG, "Error processing sync queue", e);
            } finally {
                syncQueueRunning.set(false);
                if (syncQueueRerun.compareAndSet(true, false)) {
                    processSyncQueue(appContext, userId);
                }
            }
        });
    }

    private void runSyncQueueOnce(Context context, String userId) {
        if (!isOnline(context)) {
            Log.d(TAG, "Sync queue skipped because the network is not validated");
            return;
        }
        List<SyncActionEntity> pendingActions = database.syncActionDao().getAllPending(userId);
        Log.d(TAG, "Processing " + pendingActions.size() + " pending actions in creation order");
        if (pendingActions.isEmpty()) return;

        DatabaseReference rootRef = FirebaseDatabase.getInstance().getReference("users").child(userId);
        for (SyncActionEntity action : pendingActions) {
            boolean succeeded = applyQueuedAction(rootRef, action);
            List<String> finished = OfflineSyncRules.completedBeforeFailure(Collections.singletonList(
                    new OfflineSyncRules.ActionOutcome(String.valueOf(action.queueId), succeeded)));
            if (finished.isEmpty()) {
                Log.e(TAG, "Sync queue stopped at " + action.action + " " + action.entityType
                        + " " + action.entityId + "; action stays queued");
                return;
            }
        }
    }

    private boolean applyQueuedAction(DatabaseReference rootRef, SyncActionEntity action) {
        Log.d(TAG, "Queue action " + action.queueId + " " + action.action + " "
                + action.entityType + " " + action.entityId);
        if ("work_program".equals(action.entityType) && deletedProgramIds.contains(action.entityId)) {
            database.syncActionDao().delete(action);
            Log.d(TAG, "Dropped queued action for deleted program " + action.entityId);
            return true;
        }
        DatabaseReference targetRef = null;
        if ("work_program".equals(action.entityType)) {
            targetRef = rootRef.child("workPrograms").child(action.entityId);
        } else if ("location".equals(action.entityType)) {
            targetRef = rootRef.child("locations").child(action.entityId);
        } else if ("task_meta".equals(action.entityType)) {
            targetRef = taskMetaRef(rootRef, action.entityId);
        } else if ("daily_expense".equals(action.entityType)) {
            targetRef = dailyExpenseRef(rootRef, action.entityId);
        } else if ("harvest_log".equals(action.entityType)) {
            targetRef = harvestLogRef(rootRef, action.entityId);
        } else if ("detection_action".equals(action.entityType)) {
            targetRef = detectionActionRef(rootRef, action.entityId);
        }
        if (targetRef == null) {
            Log.e(TAG, "Skipping queued action with no target: " + action.entityType);
            return true;
        }
        try {
            if ("DELETE".equals(action.action)) {
                // Timeout leaves the write in Firebase's own disk queue.
                Tasks.await(targetRef.removeValue(), SYNC_AWAIT_SECONDS, TimeUnit.SECONDS);
            } else if ("work_program".equals(action.entityType)) {
                WorkProgramEntity entity = database.workProgramDao().getById(action.entityId);
                if (entity == null) {
                    database.syncActionDao().delete(action);
                    Log.d(TAG, "Dropped queued work program; local row is gone " + action.entityId);
                    return true;
                }
                java.util.Map<String, Object> data;
                if ("UPDATE".equals(action.action) && action.dataJson != null) {
                    data = jsonObjectToMap(action.dataJson);
                } else {
                    data = serializeWorkProgram(entity);
                }
                data.remove("extraJson");
                mergeExtraJsonIntoNode(data, entity.extraJson);
                Tasks.await(targetRef.updateChildren(data), SYNC_AWAIT_SECONDS, TimeUnit.SECONDS);
            } else if ("location".equals(action.entityType)) {
                UserLocationEntity entity = database.userLocationDao().getById(action.entityId);
                if (entity == null) {
                    database.syncActionDao().delete(action);
                    Log.d(TAG, "Dropped queued location; local row is gone " + action.entityId);
                    return true;
                }
                Tasks.await(targetRef.setValue(serializeUserLocation(entity)), SYNC_AWAIT_SECONDS, TimeUnit.SECONDS);
            } else if ("task_meta".equals(action.entityType)) {
                java.util.Map<String, Object> data = action.dataJson != null
                        ? jsonObjectToMap(action.dataJson)
                        : null;
                if (data == null || data.isEmpty()) {
                    data = taskMetaPayloadFromRoom(action.userId, action.entityId);
                }
                if (data == null || data.isEmpty()) {
                    Log.d(TAG, "Task meta " + action.entityId + " has no payload yet; left queued");
                    return true;
                }
                Tasks.await(targetRef.updateChildren(data), SYNC_AWAIT_SECONDS, TimeUnit.SECONDS);
            } else if ("daily_expense".equals(action.entityType)) {
                int expenseSep = action.entityId == null ? -1 : action.entityId.indexOf('|');
                String expenseProgramId = expenseSep > 0
                        ? action.entityId.substring(0, expenseSep) : null;
                if (expenseProgramId != null && deletedProgramIds.contains(expenseProgramId)) {
                    database.syncActionDao().delete(action);
                    Log.d(TAG, "Dropped queued daily expense for deleted program " + expenseProgramId);
                    return true;
                }
                Object payload = dailyExpensePayload(action);
                if (payload == null) {
                    database.syncActionDao().delete(action);
                    Log.d(TAG, "Dropped queued daily expense; local row is gone " + action.entityId);
                    return true;
                }
                Tasks.await(targetRef.setValue(payload), SYNC_AWAIT_SECONDS, TimeUnit.SECONDS);
                if (expenseProgramId != null) {
                    double total = sumLocalDailyExpenses(action.userId, expenseProgramId);
                    Tasks.await(rootRef.child("workPrograms").child(expenseProgramId)
                                    .child("loggedExpensesTotal").setValue(total),
                            SYNC_AWAIT_SECONDS, TimeUnit.SECONDS);
                }
            } else if ("harvest_log".equals(action.entityType)) {
                int harvestSep = action.entityId == null ? -1 : action.entityId.indexOf('|');
                String harvestProgramId = harvestSep > 0
                        ? action.entityId.substring(0, harvestSep) : null;
                if (harvestProgramId != null && deletedProgramIds.contains(harvestProgramId)) {
                    database.syncActionDao().delete(action);
                    Log.d(TAG, "Dropped queued harvest log for deleted program " + harvestProgramId);
                    return true;
                }
                Object harvestPayload = harvestLogPayload(action);
                if (harvestPayload == null) {
                    database.syncActionDao().delete(action);
                    Log.d(TAG, "Dropped queued harvest log; local row is gone " + action.entityId);
                    return true;
                }
                Tasks.await(targetRef.setValue(harvestPayload), SYNC_AWAIT_SECONDS, TimeUnit.SECONDS);
                if (harvestProgramId != null) {
                    applyHarvestTotalsToFirebase(rootRef, action.userId, harvestProgramId);
                }
            } else if ("detection_action".equals(action.entityType)) {
                DetectionActionEntity entity = database.detectionActionDao().getById(action.entityId);
                if (entity == null) {
                    database.syncActionDao().delete(action);
                    Log.d(TAG, "Dropped queued detection action; local row is gone " + action.entityId);
                    return true;
                }
                if (entity.programId != null && deletedProgramIds.contains(entity.programId)) {
                    database.syncActionDao().delete(action);
                    return true;
                }
                Tasks.await(targetRef.setValue(serializeDetectionAction(entity)),
                        SYNC_AWAIT_SECONDS, TimeUnit.SECONDS);
            }
            database.syncActionDao().delete(action);
            Log.d(TAG, "Queue action finished " + action.queueId);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Sync queue action failed: " + action.action + " " + action.entityId, e);
            return false;
        }
    }

    private java.util.Map<String, Object> serializeWorkProgram(WorkProgramEntity entity) {
        java.util.Map<String, Object> data = new java.util.HashMap<>();
        data.put("cultivarName", entity.cultivarName);
        data.put("startingDate", entity.startingDate);
        data.put("areaSize", entity.areaSize);
        data.put("projectedIncome", entity.projectedIncome);
        data.put("projectedExpenses", entity.projectedExpenses);
        data.put("adjustedIncome", entity.adjustedIncome);
        data.put("adjustedExpenses", entity.adjustedExpenses);
        data.put("lastUpdated", entity.lastUpdated);
        data.put("season", entity.season);
        data.put("seasonMonth", entity.seasonMonth);
        data.put("isOffSeason", entity.isOffSeason);
        // Realized harvest kg/ha uses actualYield. farmMetrics/estimatedYieldPerHa is calculator-only.
        if (entity.actualYield != 0) {
            data.put("actualYield", entity.actualYield);
        }
        // Clear mistaken rename leftovers at top level (does not touch farmMetrics/).
        data.put("actualYieldPerHa", null);
        data.put("estimatedYieldPerHa", null);
        data.put("totalYield", entity.totalYield);
        data.put("completionRate", entity.completionRate);
        data.put("phase1Completion", entity.phase1Completion);
        data.put("phase2Completion", entity.phase2Completion);
        data.put("phase3Completion", entity.phase3Completion);
        data.put("phase4Completion", entity.phase4Completion);
        data.put("phase5Completion", entity.phase5Completion);
        if (entity.harvestDate != null) data.put("harvestDate", entity.harvestDate);
        if (entity.plantCount != 0) data.put("plantCount", entity.plantCount);
        if (entity.seedsConfirmedDate != null && !entity.seedsConfirmedDate.isEmpty()) data.put("seedsConfirmedDate", entity.seedsConfirmedDate);
        if (entity.sowingDate != null && !entity.sowingDate.isEmpty()) data.put("sowingDate", entity.sowingDate);
        if (entity.transplantDate != null && !entity.transplantDate.isEmpty()) data.put("transplantDate", entity.transplantDate);
        if (entity.stopDate != null && !entity.stopDate.isEmpty()) data.put("stopDate", entity.stopDate);
        if (entity.phase3Date != null && !entity.phase3Date.isEmpty()) data.put("phase3Date", entity.phase3Date);
        if (entity.phase4Date != null && !entity.phase4Date.isEmpty()) data.put("phase4Date", entity.phase4Date);
        if (entity.phase5Date != null && !entity.phase5Date.isEmpty()) data.put("phase5Date", entity.phase5Date);
        if (entity.loggedExpensesTotal != 0) data.put("loggedExpensesTotal", entity.loggedExpensesTotal);
        if (entity.awf != 0) data.put("farmMetrics/awf", entity.awf);
        if (entity.afp != 0) data.put("farmMetrics/afp", entity.afp);
        if (entity.marketValue != 0) data.put("farmMetrics/marketValue", entity.marketValue);
        if (entity.financeLossPct != 0) data.put("financeLossPct", entity.financeLossPct);
        if (entity.phaseBudget1 != 0) data.put("phaseBudget1", entity.phaseBudget1);
        if (entity.phaseBudget2 != 0) data.put("phaseBudget2", entity.phaseBudget2);
        if (entity.phaseBudget3 != 0) data.put("phaseBudget3", entity.phaseBudget3);
        if (entity.phaseBudget4 != 0) data.put("phaseBudget4", entity.phaseBudget4);
        if (entity.phaseBudget5 != 0) data.put("phaseBudget5", entity.phaseBudget5);
        if (entity.estimatedYieldKg != 0) data.put("farmMetrics/estimatedYieldKg", entity.estimatedYieldKg);
        if (entity.estimatedYieldPerHa != 0) data.put("farmMetrics/estimatedYieldPerHa", entity.estimatedYieldPerHa);
        if (entity.costPerKg != 0) data.put("farmMetrics/costPerKg", entity.costPerKg);
        if (entity.estimatedHarvestDate != null && !entity.estimatedHarvestDate.isEmpty()) {
            data.put("farmMetrics/estimatedHarvestDate", entity.estimatedHarvestDate);
        }
        // Only send phase/placement once this row was written by the offline-aware parser or create path.
        // Migrated rows default intakeStartPhase to 1 and must not clobber a real server phase.
        if (entity.extraJson != null && !entity.extraJson.isEmpty()) {
            if (entity.intakeStartPhase > 0) data.put("intakeStartPhase", entity.intakeStartPhase);
            if (entity.placementDate != null && !entity.placementDate.isEmpty()) {
                data.put("placementDate", entity.placementDate);
            }
        }
        data.remove("extraJson");
        return data;
    }


    /** Pull all daily expense nodes for the user's work programs into Room. */
    public void syncDailyExpensesFromFirebase(String userId) {
        executorService.execute(() -> {
            try {
                DatabaseReference programsRef = FirebaseDatabase.getInstance()
                        .getReference("users")
                        .child(userId)
                        .child("workPrograms");
                DataSnapshot programsSnap = Tasks.await(programsRef.get(), SYNC_AWAIT_SECONDS, TimeUnit.SECONDS);
                if (programsSnap == null || !programsSnap.exists()) return;
                for (DataSnapshot programSnap : programsSnap.getChildren()) {
                    String programId = programSnap.getKey();
                    if (programId == null) continue;
                    DataSnapshot dailyRoot = programSnap.child("dailyExpenses");
                    if (!dailyRoot.exists()) continue;
                    for (DataSnapshot dateSnap : dailyRoot.getChildren()) {
                        String dateKey = dateSnap.getKey();
                        if (dateKey == null) continue;
                        String syncId = DailyExpenseEntity.syncEntityId(programId, dateKey);
                        if (database.syncActionDao().countForEntity(syncId, "daily_expense") > 0) {
                            continue; // keep local pending write
                        }
                        upsertDailyExpenseFromSnapshot(userId, programId, dateKey, dateSnap);
                    }
                    WorkProgramEntity program = database.workProgramDao().getById(programId);
                    if (program != null) {
                        program.loggedExpensesTotal = sumLocalDailyExpenses(userId, programId);
                        database.workProgramDao().upsert(program);
                    }
                }
                Log.d(TAG, "Synced daily expenses for user " + userId);
            } catch (Exception e) {
                Log.e(TAG, "Error syncing daily expenses", e);
            }
        });
    }

    public void saveDailyExpense(String userId, String programId, String dateKey,
                                 java.util.Map<String, Object> expenses) {
        saveDailyExpense(userId, programId, dateKey, expenses, null);
    }

    public void saveDailyExpense(String userId, String programId, String dateKey,
                                 java.util.Map<String, Object> expenses, LocalWriteCallback callback) {
        executorService.execute(() -> {
            try {
                if (userId == null || programId == null || dateKey == null || expenses == null) {
                    throw new IllegalArgumentException("Daily expense fields are required");
                }
                long now = System.currentTimeMillis();
                if (!expenses.containsKey("timestamp")) {
                    expenses.put("timestamp", now);
                }
                String json = toJsonValue(expenses).toString();
                DailyExpenseEntity entity = new DailyExpenseEntity(
                        DailyExpenseEntity.buildId(userId, programId, dateKey),
                        userId,
                        programId,
                        dateKey,
                        json,
                        DailyExpenseMath.asDouble(expenses.get("timestamp")) > 0
                                ? (long) DailyExpenseMath.asDouble(expenses.get("timestamp"))
                                : now,
                        now
                );
                database.dailyExpenseDao().upsert(entity);

                String syncId = DailyExpenseEntity.syncEntityId(programId, dateKey);
                database.syncActionDao().deleteForEntity(syncId, "daily_expense");
                database.syncActionDao().insert(new SyncActionEntity(
                        userId, "daily_expense", syncId, "UPDATE", json));

                double programTotal = sumLocalDailyExpenses(userId, programId);
                WorkProgramEntity program = database.workProgramDao().getById(programId);
                if (program != null) {
                    program.loggedExpensesTotal = programTotal;
                    program.lastUpdated = now;
                    database.workProgramDao().upsert(program);
                }

                Log.d(TAG, "Saved daily expense " + syncId + " locally and queued UPDATE");
                if (isOnline(context)) processSyncQueue(context, userId);
                if (callback != null) mainHandler.post(callback::onSuccess);
            } catch (Exception e) {
                Log.e(TAG, "Error saving daily expense locally", e);
                if (callback != null) mainHandler.post(() -> callback.onFailure(e));
            }
        });
    }

    public DailyExpenseEntity getDailyExpenseFromLocal(String userId, String programId, String dateKey) {
        try {
            return database.dailyExpenseDao().getByKey(userId, programId, dateKey);
        } catch (Exception e) {
            Log.e(TAG, "Error reading daily expense from local", e);
            return null;
        }
    }

    public List<DailyExpenseEntity> getDailyExpensesFromLocal(String userId, String programId) {
        try {
            return database.dailyExpenseDao().getByProgram(userId, programId);
        } catch (Exception e) {
            Log.e(TAG, "Error reading daily expenses from local", e);
            return new ArrayList<>();
        }
    }

    public double sumLocalDailyExpenses(String userId, String programId) {
        double total = 0.0;
        for (DailyExpenseEntity entity : getDailyExpensesFromLocal(userId, programId)) {
            total += DailyExpenseMath.sumExpensesJson(entity.expensesJson);
        }
        return total;
    }

    public boolean hasPendingDailyExpenseSync(String programId, String dateKey) {
        try {
            return database.syncActionDao()
                    .countForEntity(DailyExpenseEntity.syncEntityId(programId, dateKey), "daily_expense") > 0;
        } catch (Exception e) {
            return false;
        }
    }

    /** Pull harvest log nodes for the user's work programs into Room. */
    public void syncHarvestLogsFromFirebase(String userId) {
        executorService.execute(() -> {
            try {
                DatabaseReference programsRef = FirebaseDatabase.getInstance()
                        .getReference("users")
                        .child(userId)
                        .child("workPrograms");
                DataSnapshot programsSnap = Tasks.await(programsRef.get(), SYNC_AWAIT_SECONDS, TimeUnit.SECONDS);
                if (programsSnap == null || !programsSnap.exists()) return;
                for (DataSnapshot programSnap : programsSnap.getChildren()) {
                    String programId = programSnap.getKey();
                    if (programId == null) continue;
                    DataSnapshot harvestRoot = programSnap.child("harvestLogs");
                    if (!harvestRoot.exists()) continue;
                    for (DataSnapshot logSnap : harvestRoot.getChildren()) {
                        String logId = logSnap.getKey();
                        if (logId == null) continue;
                        String syncId = HarvestLogEntity.syncEntityId(programId, logId);
                        if (database.syncActionDao().countForEntity(syncId, "harvest_log") > 0) {
                            continue;
                        }
                        upsertHarvestLogFromSnapshot(userId, programId, logId, logSnap);
                    }
                    refreshProgramYieldFromHarvests(userId, programId);
                }
                Log.d(TAG, "Synced harvest logs for user " + userId);
            } catch (Exception e) {
                Log.e(TAG, "Error syncing harvest logs", e);
            }
        });
    }

    public void saveHarvestLog(String userId, String programId, String harvestDate,
                               double quantityKg, double pricePerKg, String notes,
                               LocalWriteCallback callback) {
        executorService.execute(() -> {
            try {
                if (userId == null || programId == null || harvestDate == null || quantityKg <= 0) {
                    throw new IllegalArgumentException("Harvest fields are required");
                }
                long now = System.currentTimeMillis();
                String logId = "h" + now;
                double income = quantityKg * Math.max(0, pricePerKg);
                HarvestLogEntity entity = new HarvestLogEntity(
                        HarvestLogEntity.buildId(userId, programId, logId),
                        userId,
                        programId,
                        logId,
                        harvestDate,
                        quantityKg,
                        Math.max(0, pricePerKg),
                        income,
                        notes,
                        now,
                        now
                );
                database.harvestLogDao().upsert(entity);

                JSONObject payload = new JSONObject();
                payload.put("harvestDate", harvestDate);
                payload.put("quantityKg", quantityKg);
                payload.put("pricePerKg", Math.max(0, pricePerKg));
                payload.put("income", income);
                payload.put("notes", notes != null ? notes : "");
                payload.put("timestamp", now);

                String syncId = HarvestLogEntity.syncEntityId(programId, logId);
                database.syncActionDao().deleteForEntity(syncId, "harvest_log");
                database.syncActionDao().insert(new SyncActionEntity(
                        userId, "harvest_log", syncId, "UPDATE", payload.toString()));

                refreshProgramYieldFromHarvests(userId, programId);

                Log.d(TAG, "Saved harvest log " + syncId + " locally and queued UPDATE");
                if (isOnline(context)) processSyncQueue(context, userId);
                if (callback != null) mainHandler.post(callback::onSuccess);
            } catch (Exception e) {
                Log.e(TAG, "Error saving harvest log locally", e);
                if (callback != null) mainHandler.post(() -> callback.onFailure(e));
            }
        });
    }

    public List<HarvestLogEntity> getHarvestLogsFromLocal(String userId, String programId) {
        try {
            return database.harvestLogDao().getByProgram(userId, programId);
        } catch (Exception e) {
            Log.e(TAG, "Error reading harvest logs from local", e);
            return new ArrayList<>();
        }
    }

    public double sumLocalHarvestKg(String userId, String programId) {
        try {
            return database.harvestLogDao().sumQuantityKg(userId, programId);
        } catch (Exception e) {
            return 0;
        }
    }

    public double sumLocalHarvestIncome(String userId, String programId) {
        try {
            return database.harvestLogDao().sumIncome(userId, programId);
        } catch (Exception e) {
            return 0;
        }
    }

    private void refreshProgramYieldFromHarvests(String userId, String programId) {
        WorkProgramEntity program = database.workProgramDao().getById(programId);
        if (program == null) return;
        double totalKg = database.harvestLogDao().sumQuantityKg(userId, programId);
        program.totalYield = totalKg;
        program.actualYield = program.areaSize > 0 ? totalKg / program.areaSize : totalKg;
        List<HarvestLogEntity> logs = database.harvestLogDao().getByProgram(userId, programId);
        if (!logs.isEmpty()) {
            // Keep earliest pick as harvestDate until the program is formally stopped.
            String earliest = null;
            for (HarvestLogEntity log : logs) {
                if (log.harvestDate == null) continue;
                if (earliest == null || log.harvestDate.compareTo(earliest) < 0) {
                    earliest = log.harvestDate;
                }
            }
            if (earliest != null && (program.harvestDate == null || program.harvestDate.isEmpty())) {
                program.harvestDate = earliest;
            }
        }
        program.lastUpdated = System.currentTimeMillis();
        database.workProgramDao().upsert(program);
    }

    private void applyHarvestTotalsToFirebase(DatabaseReference userRef, String userId, String programId)
            throws Exception {
        double totalKg = sumLocalHarvestKg(userId, programId);
        WorkProgramEntity program = database.workProgramDao().getById(programId);
        double perHa = program != null && program.areaSize > 0 ? totalKg / program.areaSize : totalKg;
        DatabaseReference programRef = userRef.child("workPrograms").child(programId);
        Tasks.await(programRef.child("totalYield").setValue(totalKg),
                SYNC_AWAIT_SECONDS, TimeUnit.SECONDS);
        Tasks.await(programRef.child("actualYield").setValue(perHa),
                SYNC_AWAIT_SECONDS, TimeUnit.SECONDS);
        Tasks.await(programRef.child("actualYieldPerHa").removeValue(),
                SYNC_AWAIT_SECONDS, TimeUnit.SECONDS);
        Tasks.await(programRef.child("estimatedYieldPerHa").removeValue(),
                SYNC_AWAIT_SECONDS, TimeUnit.SECONDS);
        if (program != null && program.harvestDate != null && !program.harvestDate.isEmpty()) {
            Tasks.await(programRef.child("harvestDate").setValue(program.harvestDate),
                    SYNC_AWAIT_SECONDS, TimeUnit.SECONDS);
        }
    }

    private void upsertHarvestLogFromSnapshot(String userId, String programId, String logId,
                                              DataSnapshot logSnap) {
        try {
            double quantityKg = snapshotDouble(logSnap, "quantityKg");
            double pricePerKg = snapshotDouble(logSnap, "pricePerKg");
            double income = snapshotDouble(logSnap, "income");
            if (income <= 0 && quantityKg > 0) income = quantityKg * pricePerKg;
            String harvestDate = snapshotString(logSnap, "harvestDate");
            if (harvestDate == null || harvestDate.isEmpty()) harvestDate = logId;
            long timestamp = snapshotLong(logSnap, "timestamp");
            if (timestamp <= 0) timestamp = System.currentTimeMillis();
            HarvestLogEntity entity = new HarvestLogEntity(
                    HarvestLogEntity.buildId(userId, programId, logId),
                    userId,
                    programId,
                    logId,
                    harvestDate,
                    quantityKg,
                    pricePerKg,
                    income,
                    snapshotString(logSnap, "notes"),
                    timestamp,
                    System.currentTimeMillis()
            );
            database.harvestLogDao().upsert(entity);
        } catch (Exception e) {
            Log.e(TAG, "Error upserting harvest log from snapshot", e);
        }
    }

    public void saveDetectionActions(List<DetectionActionEntity> actions) {
        if (actions == null || actions.isEmpty()) return;
        executorService.execute(() -> saveDetectionActionsNow(actions));
    }

    /**
     * Persists scan follow-up tasks immediately so DailyTask can read them when the
     * user returns from Detection Results without racing the background queue.
     */
    public int saveDetectionActionsSync(List<DetectionActionEntity> actions) {
        if (actions == null || actions.isEmpty()) return 0;
        return saveDetectionActionsNow(actions);
    }

    /**
     * Removes open follow-up tasks for a detection (pending / awaiting_treatment).
     * Completed rows stay. Deletes syncAction rows and Firebase nodes at
     * users/{uid}/detectionActions/{programId}/{actionId} via removeValue
     * (queued DELETE cannot resolve the path once the Room row is gone).
     */
    public void deleteOpenActionsForDetection(String userId, String programId, String detectionId) {
        if (TextUtils.isEmpty(userId) || TextUtils.isEmpty(programId) || TextUtils.isEmpty(detectionId)) {
            return;
        }
        executorService.execute(() -> {
            try {
                String detectionKey = DetectionActionGenerator.toDetectionKey(detectionId);
                List<DetectionActionEntity> open = database.detectionActionDao()
                        .getOpenByDetection(userId, programId, detectionKey);
                if (open == null || open.isEmpty()) {
                    // Also try the raw id in case an older path stored it unsanitized.
                    open = database.detectionActionDao()
                            .getOpenByDetection(userId, programId, detectionId);
                }
                if (open == null || open.isEmpty()) return;

                DatabaseReference root = FirebaseDatabase.getInstance()
                        .getReference("users")
                        .child(userId)
                        .child("detectionActions")
                        .child(programId);

                for (DetectionActionEntity action : open) {
                    if (action == null || action.id == null) continue;
                    try {
                        root.child(action.id).removeValue();
                    } catch (Exception e) {
                        Log.w(TAG, "Firebase remove failed for detection action " + action.id, e);
                    }
                    database.syncActionDao().deleteForEntity(action.id, "detection_action");
                    database.detectionActionDao().deleteById(action.id);
                }
                Log.d(TAG, "Deleted " + open.size()
                        + " open detection actions for detection " + detectionKey);
            } catch (Exception e) {
                Log.e(TAG, "Error deleting open detection actions", e);
            }
        });
    }

    private int saveDetectionActionsNow(List<DetectionActionEntity> actions) {
        int saved = 0;
        try {
            String userId = null;
            for (DetectionActionEntity action : actions) {
                if (action == null || action.id == null || action.id.isEmpty()) continue;
                if (database.detectionActionDao().countOpenDuplicate(
                        action.userId, action.programId, action.detectionId, action.title) > 0) {
                    Log.d(TAG, "Skip duplicate detection action: " + action.title);
                    continue;
                }
                action.lastUpdated = System.currentTimeMillis();
                database.detectionActionDao().upsert(action);
                database.syncActionDao().deleteForEntity(action.id, "detection_action");
                database.syncActionDao().insert(new SyncActionEntity(
                        action.userId, "detection_action", action.id, "UPDATE", null));
                userId = action.userId;
                saved++;
            }
            Log.d(TAG, "Saved " + saved + "/" + actions.size() + " detection actions locally");
            if (userId != null && isOnline(context)) {
                final String syncUserId = userId;
                executorService.execute(() -> processSyncQueue(context, syncUserId));
            }
        } catch (Exception e) {
            Log.e(TAG, "Error saving detection actions", e);
        }
        return saved;
    }

    public List<DetectionActionEntity> getDetectionActionsForDate(String userId, String programId, String dueDate) {
        try {
            return database.detectionActionDao().getByProgramAndDate(userId, programId, dueDate);
        } catch (Exception e) {
            Log.e(TAG, "Error reading detection actions", e);
            return new ArrayList<>();
        }
    }

    public int countPendingDetectionActions(String userId, String programId, String dueDate) {
        try {
            return database.detectionActionDao().countPendingForDate(userId, programId, dueDate);
        } catch (Exception e) {
            return 0;
        }
    }

    public int countPendingDetectionActionsForProgram(String userId, String programId) {
        try {
            return database.detectionActionDao().countPendingForProgram(userId, programId);
        } catch (Exception e) {
            return 0;
        }
    }

    public int countDetectionActionsForProgram(String userId, String programId) {
        try {
            return database.detectionActionDao().countAllForProgram(userId, programId);
        } catch (Exception e) {
            return 0;
        }
    }

    public int countCompletedDetectionActionsForProgram(String userId, String programId) {
        try {
            return database.detectionActionDao().countCompletedForProgram(userId, programId);
        } catch (Exception e) {
            return 0;
        }
    }

    public void updateDetectionActionStatus(String userId, String actionId, String status) {
        executorService.execute(() -> {
            try {
                DetectionActionEntity entity = database.detectionActionDao().getById(actionId);
                if (entity == null) return;
                entity.status = status;
                entity.lastUpdated = System.currentTimeMillis();
                database.detectionActionDao().upsert(entity);
                queueDetectionAction(userId, actionId);

                // Recheck appears 3–7 days after treatment/cultural actions are finished.
                if (!"recheck".equals(entity.actionKind)) {
                    maybeScheduleRecheckAfterTreatment(userId, entity);
                }

                if (isOnline(context)) processSyncQueue(context, userId);
            } catch (Exception e) {
                Log.e(TAG, "Error updating detection action status", e);
            }
        });
    }

    /**
     * When every treatment/cultural action for a detection is done, set the linked
     * recheck task dueDate to today + disease interval (3–7 days). If treatment is
     * unchecked again, clear the recheck until treatments are finished once more.
     */
    private void maybeScheduleRecheckAfterTreatment(String userId, DetectionActionEntity changed) {
        if (changed == null || changed.programId == null || changed.detectionId == null) return;
        try {
            DetectionActionEntity recheck = database.detectionActionDao()
                    .getRecheckForDetection(userId, changed.programId, changed.detectionId);
            if (recheck == null) return;

            int openTreatments = database.detectionActionDao().countOpenTreatmentActions(
                    userId, changed.programId, changed.detectionId);
            int interval = DetectionActionGenerator.intervalForDiseaseLabel(changed.diseaseLabel);
            if (openTreatments > 0) {
                // Treatment unfinished / unchecked — hide recheck again.
                if (!TextUtils.isEmpty(recheck.dueDate) || !"awaiting_treatment".equals(recheck.status)) {
                    if (!"completed".equals(recheck.status) && !"skipped".equals(recheck.status)) {
                        recheck.dueDate = "";
                        recheck.status = "awaiting_treatment";
                        recheck.details = DetectionActionGenerator.rebuildRecheckDetails(
                                recheck.diseaseLabel, null, null, interval);
                        // Keep original scan date hint if present in previous details is fine;
                        // rebuild without scan date still readable.
                        recheck.lastUpdated = System.currentTimeMillis();
                        database.detectionActionDao().upsert(recheck);
                        queueDetectionAction(userId, recheck.id);
                        Log.d(TAG, "Recheck unscheduled; open treatments=" + openTreatments);
                    }
                }
                return;
            }

            // Use app "today" (supports demo AppClock) as the treatment-completion day.
            String completeDay = AppClock.today(context).toString();
            String due = DetectionActionGenerator.datePlusDays(completeDay, interval);
            if (due == null) return;

            recheck.dueDate = due;
            recheck.status = "pending";
            recheck.details = DetectionActionGenerator.rebuildRecheckDetails(
                    recheck.diseaseLabel,
                    changed.dueDate,
                    due,
                    interval);
            recheck.lastUpdated = System.currentTimeMillis();
            database.detectionActionDao().upsert(recheck);
            queueDetectionAction(userId, recheck.id);
            Log.d(TAG, "Scheduled recheck for " + changed.detectionId + " on " + due
                    + " (" + interval + " days after " + completeDay + ")");
        } catch (Exception e) {
            Log.e(TAG, "Error scheduling recheck after treatment", e);
        }
    }

    private void queueDetectionAction(String userId, String actionId) {
        database.syncActionDao().deleteForEntity(actionId, "detection_action");
        database.syncActionDao().insert(new SyncActionEntity(
                userId, "detection_action", actionId, "UPDATE", null));
    }

    public void syncDetectionActionsFromFirebase(String userId) {
        executorService.execute(() -> {
            try {
                DatabaseReference ref = FirebaseDatabase.getInstance()
                        .getReference("users")
                        .child(userId)
                        .child("detectionActions");
                DataSnapshot root = Tasks.await(ref.get(), SYNC_AWAIT_SECONDS, TimeUnit.SECONDS);
                if (root == null || !root.exists()) return;
                for (DataSnapshot programSnap : root.getChildren()) {
                    String programId = programSnap.getKey();
                    if (programId == null) continue;
                    for (DataSnapshot actionSnap : programSnap.getChildren()) {
                        String actionId = actionSnap.getKey();
                        if (actionId == null) continue;
                        if (database.syncActionDao().countForEntity(actionId, "detection_action") > 0) {
                            continue;
                        }
                        DetectionActionEntity entity = new DetectionActionEntity();
                        entity.id = actionId;
                        entity.userId = userId;
                        entity.programId = programId;
                        entity.detectionId = snapshotString(actionSnap, "detectionId");
                        entity.diseaseLabel = snapshotString(actionSnap, "diseaseLabel");
                        entity.title = snapshotString(actionSnap, "title");
                        entity.details = snapshotString(actionSnap, "details");
                        entity.dueDate = snapshotString(actionSnap, "dueDate");
                        entity.status = snapshotString(actionSnap, "status");
                        if (entity.status == null) entity.status = "pending";
                        entity.actionKind = snapshotString(actionSnap, "actionKind");
                        entity.sortOrder = snapshotInt(actionSnap, "sortOrder");
                        entity.createdAt = snapshotLong(actionSnap, "createdAt");
                        entity.lastUpdated = snapshotLong(actionSnap, "lastUpdated");
                        if (entity.lastUpdated <= 0) entity.lastUpdated = System.currentTimeMillis();
                        database.detectionActionDao().upsert(entity);
                    }
                }
                Log.d(TAG, "Synced detection actions for user " + userId);
            } catch (Exception e) {
                Log.e(TAG, "Error syncing detection actions", e);
            }
        });
    }

    private DatabaseReference detectionActionRef(DatabaseReference userRef, String actionId) {
        if (userRef == null || actionId == null) return null;
        DetectionActionEntity entity = database.detectionActionDao().getById(actionId);
        if (entity == null || entity.programId == null) return null;
        return userRef.child("detectionActions").child(entity.programId).child(actionId);
    }

    private java.util.Map<String, Object> serializeDetectionAction(DetectionActionEntity entity) {
        java.util.Map<String, Object> data = new java.util.HashMap<>();
        data.put("id", entity.id);
        data.put("programId", entity.programId);
        data.put("detectionId", entity.detectionId);
        data.put("diseaseLabel", entity.diseaseLabel);
        data.put("title", entity.title);
        data.put("details", entity.details);
        data.put("dueDate", entity.dueDate);
        data.put("status", entity.status);
        data.put("actionKind", entity.actionKind);
        data.put("sortOrder", entity.sortOrder);
        data.put("createdAt", entity.createdAt);
        data.put("lastUpdated", entity.lastUpdated);
        return data;
    }

    // Sync Calculations from Firebase
    public void syncCalculationsFromFirebase(String userId) {
        executorService.execute(() -> {
            try {
                DatabaseReference dbRef = FirebaseDatabase.getInstance()
                        .getReference("users")
                        .child(userId)
                        .child("calculations");

                dbRef.addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        executorService.execute(() -> {
                            try {
                                List<CalculationEntity> entities = new ArrayList<>();
                                for (DataSnapshot child : snapshot.getChildren()) {
                                    String calculationId = child.getKey();
                                    if (calculationId == null) continue;

                                    CalculationModel model = child.getValue(CalculationModel.class);
                                    if (model != null) {
                                        CalculationEntity entity = new CalculationEntity(
                                                calculationId,
                                                userId,
                                                null, // programId
                                                model.grossIncome,
                                                model.totalExpenses,
                                                model.netIncome,
                                                model.hectare,
                                                model.dateCreated,
                                                null, // dateSaved
                                                null, // cultivarName
                                                System.currentTimeMillis()
                                        );
                                        entities.add(entity);
                                    }
                                }

                                // Save to local database
                                for (CalculationEntity entity : entities) {
                                    database.calculationDao().insert(entity);
                                }
                                Log.d(TAG, "Synced " + entities.size() + " calculations");
                            } catch (Exception e) {
                                Log.e(TAG, "Error syncing calculations", e);
                            }
                        });
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.e(TAG, "Error reading calculations", error.toException());
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Error syncing calculations", e);
            }
        });
    }

    // Sync Detection History: claim legacy prefs once for this user, then load that user's prefs into Room.
    public void syncDetectionHistoryFromFirebase(Context context, String userId) {
        executorService.execute(() -> {
            try {
                DetectionHistoryManager.migrateLegacyPrefsIfNeeded(context, userId);

                ArrayList<JSONObject> historyList = DetectionHistoryManager.getPrefsHistory(context);
                for (JSONObject entry : historyList) {
                    try {
                        String id = entry.optString("imageUri", "") + "_" + entry.optLong("timestamp", 0);
                        DetectionHistoryEntity entity = new DetectionHistoryEntity(
                                id,
                                userId,
                                entry.optString("programId", ""),
                                entry.optString("imageUri", ""),
                                entry.optString("disease", ""),
                                entry.optString("accuracy", ""),
                                entry.optString("description", ""),
                                entry.optString("symptoms", ""),
                                entry.optString("cause", ""),
                                entry.optString("cure", ""),
                                entry.optString("prevention", ""),
                                entry.optString("pestTitle", ""),
                                entry.optString("pestDescription", ""),
                                entry.optString("pestImageUri", ""),
                                entry.optLong("timestamp", System.currentTimeMillis()),
                                entry.optString("cultivar", ""),
                                entry.optInt("phase", 0),
                                System.currentTimeMillis()
                        );
                        entity.boxes = entry.optString("boxes", "");
                        entity.topPredictions = entry.optString("topPredictions", "");
                        database.detectionHistoryDao().insert(entity);
                    } catch (Exception e) {
                        Log.e(TAG, "Error migrating detection history entry", e);
                    }
                }
                Log.d(TAG, "Synced " + historyList.size()
                        + " detection history prefs entries for user " + userId);
            } catch (Exception e) {
                Log.e(TAG, "Error syncing detection history", e);
            }
        });
    }

    // Sync Tasks from Firebase
    @SuppressWarnings("unused")
    public void syncTasksFromFirebase(String userId, String programId) {
        executorService.execute(() -> {
            try {
                DatabaseReference userRef = FirebaseDatabase.getInstance()
                        .getReference("users")
                        .child(userId);
                DataSnapshot logsSnapshot = Tasks.await(
                        userRef.child("workPrograms").child(programId).child("logs").get());
                DataSnapshot metaSnapshot = Tasks.await(
                        userRef.child("routineLogs").child(programId).child("taskMeta").get());

                java.util.Set<String> dateKeys = new java.util.LinkedHashSet<>();
                for (DataSnapshot child : logsSnapshot.getChildren()) {
                    if (child.getKey() != null) dateKeys.add(child.getKey());
                }
                for (DataSnapshot child : metaSnapshot.getChildren()) {
                    if (child.getKey() != null) dateKeys.add(child.getKey());
                }

                int updatedCount = 0;
                for (String dateKey : dateKeys) {
                    if (database.syncActionDao().countForEntity(programId + "|" + dateKey, "task_meta") > 0) {
                        continue;
                    }
                    String status = null;
                    DataSnapshot logChild = logsSnapshot.child(dateKey);
                    if (logChild.exists()) {
                        status = logChild.getValue(String.class);
                    }
                    DataSnapshot metaChild = metaSnapshot.child(dateKey);
                    if (mergeRemoteTask(userId, programId, dateKey, status, metaChild)) {
                        updatedCount++;
                    }
                }
                Log.d(TAG, "Synced " + updatedCount + " tasks for program " + programId);
            } catch (Exception e) {
                Log.e(TAG, "Error syncing tasks", e);
            }
        });
    }

    private boolean mergeRemoteTask(String userId, String programId, String dateKey,
                                    String remoteStatus, DataSnapshot meta) {
        boolean hasMeta = meta != null && meta.exists();
        if (remoteStatus == null && !hasMeta) return false;

        TaskEntity existing = database.taskDao().getByDate(userId, programId, dateKey);
        if (existing == null) {
            TaskEntity entity = new TaskEntity(
                    programId + "_" + dateKey,
                    userId,
                    programId,
                    dateKey,
                    "",
                    "",
                    "",
                    0,
                    "",
                    remoteStatus != null ? remoteStatus : "pending",
                    System.currentTimeMillis()
            );
            if (hasMeta) {
                entity.skipReason = snapshotString(meta, "reason");
                entity.skipNote = snapshotString(meta, "note");
                entity.weatherNote = snapshotString(meta, "weatherNote");
                entity.late = snapshotBoolean(meta, "late");
                entity.scanLinked = snapshotBoolean(meta, "scanLinked");
            }
            database.taskDao().insert(entity);
            return true;
        }

        if (remoteStatus != null) {
            database.taskDao().updateStatus(existing.id, remoteStatus);
        }
        if (hasMeta) {
            database.taskDao().updateMeta(
                    existing.id,
                    snapshotString(meta, "reason"),
                    snapshotString(meta, "note"),
                    snapshotString(meta, "weatherNote"),
                    snapshotBoolean(meta, "late"),
                    snapshotBoolean(meta, "scanLinked"));
        }
        return true;
    }

    // Sync Settings to Local Database
    public void syncSettingsToLocal(Context context, String userId) {
        executorService.execute(() -> {
            try {
                SettingsEntity entity = new SettingsEntity(
                        userId,
                        null,
                        SettingsPreferences.getTheme(context),
                        null,
                        SettingsPreferences.getWeatherUnit(context),
                        null,
                        SettingsPreferences.getDateFormat(context),
                        NotificationPreferences.areTaskNotificationsEnabled(context),
                        NotificationPreferences.areMonitoringNotificationsEnabled(context),
                        NotificationPreferences.areGeneralNotificationsEnabled(context),
                        SettingsPreferences.getNotificationSound(context),
                        String.format(Locale.getDefault(), "%02d:%02d", SettingsPreferences.getNotificationHour(context), SettingsPreferences.getNotificationMinute(context)),
                        SettingsPreferences.isQuietHoursEnabled(context),
                        String.format(Locale.getDefault(), "%02d:%02d", SettingsPreferences.getQuietHoursStartHour(context), SettingsPreferences.getQuietHoursStartMinute(context)),
                        String.format(Locale.getDefault(), "%02d:%02d", SettingsPreferences.getQuietHoursEndHour(context), SettingsPreferences.getQuietHoursEndMinute(context)),
                        System.currentTimeMillis()
                );
                database.settingsDao().insert(entity);
                Log.d(TAG, "Synced settings for user " + userId);
            } catch (Exception e) {
                Log.e(TAG, "Error syncing settings", e);
            }
        });
    }

    // Save Calculation to Local Database
    @SuppressWarnings("unused")
    public void saveCalculation(String calculationId, String userId, String programId,
                                double grossIncome, double totalExpenses, double netIncome,
                                double hectare, String dateCreated, String dateSaved,
                                String cultivarName) {
        executorService.execute(() -> {
            try {
                CalculationEntity entity = new CalculationEntity(
                        calculationId,
                        userId,
                        programId,
                        grossIncome,
                        totalExpenses,
                        netIncome,
                        hectare,
                        dateCreated,
                        dateSaved,
                        cultivarName,
                        System.currentTimeMillis()
                );
                database.calculationDao().insert(entity);
                Log.d(TAG, "Saved calculation to local database");
            } catch (Exception e) {
                Log.e(TAG, "Error saving calculation", e);
            }
        });
    }

    // Save Detection History Entry
    public void saveDetectionHistory(String userId, String programId, String imageUri,
                                     String disease, String accuracy, String description,
                                     String symptoms, String cause, String cure,
                                     String prevention, String pestTitle, String pestDescription,
                                     String pestImageUri, long timestamp, String cultivar, int phase) {
        saveDetectionHistory(userId, programId, imageUri, disease, accuracy, description,
                symptoms, cause, cure, prevention, pestTitle, pestDescription, pestImageUri,
                timestamp, cultivar, phase, "", "");
    }

    /** Same as above, plus the detection boxes and the "other detections" text for the scan. */
    public void saveDetectionHistory(String userId, String programId, String imageUri,
                                     String disease, String accuracy, String description,
                                     String symptoms, String cause, String cure,
                                     String prevention, String pestTitle, String pestDescription,
                                     String pestImageUri, long timestamp, String cultivar, int phase,
                                     String boxes, String topPredictions) {
        executorService.execute(() -> {
            try {
                String id = imageUri + "_" + timestamp;
                DetectionHistoryEntity entity = new DetectionHistoryEntity(
                        id,
                        userId,
                        programId,
                        imageUri,
                        disease,
                        accuracy,
                        description,
                        symptoms,
                        cause,
                        cure,
                        prevention,
                        pestTitle,
                        pestDescription,
                        pestImageUri,
                        timestamp,
                        cultivar,
                        phase,
                        System.currentTimeMillis()
                );
                entity.boxes = boxes != null ? boxes : "";
                entity.topPredictions = topPredictions != null ? topPredictions : "";
                database.detectionHistoryDao().insert(entity);
                Log.d(TAG, "Saved detection history to local database");
            } catch (Exception e) {
                Log.e(TAG, "Error saving detection history", e);
            }
        });
    }

    // Save Task Status
    public void saveTaskStatus(String userId, String programId, String dateKey,
                              String taskName, String category, String iconType,
                              int dayNumber, String phase, String status) {
        executorService.execute(() -> {
            try {
                String taskId = programId + "_" + dateKey;
                TaskEntity entity = new TaskEntity(
                        taskId,
                        userId,
                        programId,
                        dateKey,
                        taskName,
                        category,
                        iconType,
                        dayNumber,
                        phase,
                        status,
                        System.currentTimeMillis()
                );
                TaskEntity existing = database.taskDao().getByDate(userId, programId, dateKey);
                if (existing != null) {
                    entity.skipReason = existing.skipReason;
                    entity.skipNote = existing.skipNote;
                    entity.weatherNote = existing.weatherNote;
                    entity.late = existing.late;
                    entity.scanLinked = existing.scanLinked;
                }
                database.taskDao().insert(entity);
                Log.d(TAG, "Saved task status to local database");
            } catch (Exception e) {
                Log.e(TAG, "Error saving task status", e);
            }
        });
    }

    // Export All Data as JSON
    public String exportAllData(String userId) {
        try {
            JSONObject exportData = new JSONObject();
            exportData.put("userId", userId);
            exportData.put("exportDate", System.currentTimeMillis());

            // Export calculations
            List<CalculationEntity> calculations = database.calculationDao().getAllByUser(userId);
            JSONArray calculationsArray = new JSONArray();
            for (CalculationEntity calc : calculations) {
                JSONObject obj = new JSONObject();
                obj.put("id", calc.id);
                obj.put("programId", calc.programId);
                obj.put("grossIncome", calc.grossIncome);
                obj.put("totalExpenses", calc.totalExpenses);
                obj.put("netIncome", calc.netIncome);
                obj.put("hectare", calc.hectare);
                obj.put("dateCreated", calc.dateCreated);
                obj.put("dateSaved", calc.dateSaved);
                obj.put("cultivarName", calc.cultivarName);
                calculationsArray.put(obj);
            }
            exportData.put("calculations", calculationsArray);

            List<WorkProgramEntity> workPrograms = database.workProgramDao().getAllForUser(userId);
            JSONArray workProgramsArray = new JSONArray();
            if (workPrograms != null) {
                for (WorkProgramEntity program : workPrograms) {
                    JSONObject obj = new JSONObject();
                    obj.put("id", program.id);
                    obj.put("cultivarName", program.cultivarName);
                    obj.put("areaSize", program.areaSize);
                    obj.put("plantCount", program.plantCount);
                    obj.put("estimatedYieldKg", program.estimatedYieldKg);
                    obj.put("farmMetricsEstimatedYieldPerHa", program.estimatedYieldPerHa);
                    obj.put("actualYield", program.actualYield);
                    obj.put("estimatedHarvestDate", program.estimatedHarvestDate);
                    obj.put("costPerKg", program.costPerKg);
                    obj.put("projectedIncome", program.projectedIncome);
                    obj.put("projectedExpenses", program.projectedExpenses);
                    obj.put("totalYield", program.totalYield);
                    workProgramsArray.put(obj);
                }
            }
            exportData.put("workPrograms", workProgramsArray);

            // Export detection history
            List<DetectionHistoryEntity> detections = database.detectionHistoryDao().getAllByUser(userId);
            JSONArray detectionsArray = new JSONArray();
            for (DetectionHistoryEntity det : detections) {
                JSONObject obj = new JSONObject();
                obj.put("id", det.id);
                obj.put("imageUri", det.imageUri);
                obj.put("disease", det.disease);
                obj.put("accuracy", det.accuracy);
                obj.put("timestamp", det.timestamp);
                obj.put("cultivar", det.cultivar);
                obj.put("phase", det.phase);
                obj.put("programId", det.programId);
                detectionsArray.put(obj);
            }
            exportData.put("detectionHistory", detectionsArray);

            // Export settings
            SettingsEntity settings = database.settingsDao().getByUser(userId);
            if (settings != null) {
                JSONObject settingsObj = new JSONObject();
                settingsObj.put("language", settings.language);
                settingsObj.put("theme", settings.theme);
                settingsObj.put("defaultCultivar", settings.defaultCultivar);
                settingsObj.put("weatherUnit", settings.weatherUnit);
                settingsObj.put("measurementUnit", settings.measurementUnit);
                settingsObj.put("dateFormat", settings.dateFormat);
                settingsObj.put("taskNotifications", settings.taskNotifications);
                settingsObj.put("monitoringNotifications", settings.monitoringNotifications);
                settingsObj.put("generalNotifications", settings.generalNotifications);
                settingsObj.put("notificationSound", settings.notificationSound);
                settingsObj.put("notificationTime", settings.notificationTime);
                settingsObj.put("quietHoursEnabled", settings.quietHoursEnabled);
                settingsObj.put("quietHoursStart", settings.quietHoursStart);
                settingsObj.put("quietHoursEnd", settings.quietHoursEnd);
                exportData.put("settings", settingsObj);
            }

            return exportData.toString();
        } catch (JSONException e) {
            Log.e(TAG, "Error exporting data", e);
            return null;
        }
    }

    public boolean importAllData(Context context, String userId, String jsonData) {
        if (context == null || userId == null || userId.isEmpty() || jsonData == null || jsonData.isEmpty()) {
            return false;
        }

        try {
            JSONObject root = new JSONObject(jsonData);

            database.calculationDao().deleteAllByUser(userId);
            database.detectionHistoryDao().deleteAllByUser(userId);
            SettingsEntity currentSettings = database.settingsDao().getByUser(userId);
            if (currentSettings != null) {
                database.settingsDao().delete(currentSettings);
            }

            JSONArray calculations = root.optJSONArray("calculations");
            if (calculations != null) {
                for (int i = 0; i < calculations.length(); i++) {
                    JSONObject obj = calculations.getJSONObject(i);
                    CalculationEntity entity = new CalculationEntity(
                            obj.optString("id", ""),
                            userId,
                            obj.optString("programId", null),
                            obj.optDouble("grossIncome", 0),
                            obj.optDouble("totalExpenses", 0),
                            obj.optDouble("netIncome", 0),
                            obj.optDouble("hectare", 0),
                            obj.optString("dateCreated", null),
                            obj.optString("dateSaved", null),
                            obj.optString("cultivarName", null),
                            System.currentTimeMillis()
                    );
                    if (!entity.id.isEmpty()) {
                        database.calculationDao().insert(entity);
                    }
                }
            }

            JSONArray detections = root.optJSONArray("detectionHistory");
            if (detections != null) {
                for (int i = 0; i < detections.length(); i++) {
                    JSONObject obj = detections.getJSONObject(i);
                    DetectionHistoryEntity entity = new DetectionHistoryEntity(
                            obj.optString("id", ""),
                            userId,
                            obj.optString("programId", null),
                            obj.optString("imageUri", null),
                            obj.optString("disease", null),
                            obj.optString("accuracy", null),
                            obj.optString("description", null),
                            obj.optString("symptoms", null),
                            obj.optString("cause", null),
                            obj.optString("cure", null),
                            obj.optString("prevention", null),
                            obj.optString("pestTitle", null),
                            obj.optString("pestDescription", null),
                            obj.optString("pestImageUri", null),
                            obj.optLong("timestamp", System.currentTimeMillis()),
                            obj.optString("cultivar", null),
                            obj.optInt("phase", 0),
                            System.currentTimeMillis()
                    );
                    if (!entity.id.isEmpty()) {
                        database.detectionHistoryDao().insert(entity);
                    }
                }
            }

            JSONObject settingsObj = root.optJSONObject("settings");
            if (settingsObj != null) {
                SettingsEntity settings = new SettingsEntity(
                        userId,
                        settingsObj.optString("language", null),
                        settingsObj.optString("theme", null),
                        settingsObj.optString("defaultCultivar", null),
                        settingsObj.optString("weatherUnit", null),
                        settingsObj.optString("measurementUnit", null),
                        settingsObj.optString("dateFormat", null),
                        settingsObj.optBoolean("taskNotifications", true),
                        settingsObj.optBoolean("monitoringNotifications", true),
                        settingsObj.optBoolean("generalNotifications", true),
                        settingsObj.optString("notificationSound", null),
                        settingsObj.optString("notificationTime", null),
                        settingsObj.optBoolean("quietHoursEnabled", false),
                        settingsObj.optString("quietHoursStart", null),
                        settingsObj.optString("quietHoursEnd", null),
                        System.currentTimeMillis()
                );
                database.settingsDao().insert(settings);

                if (settings.theme != null) SettingsPreferences.setTheme(context, settings.theme);
                if (settings.weatherUnit != null) SettingsPreferences.setWeatherUnit(context, settings.weatherUnit);
                if (settings.dateFormat != null) SettingsPreferences.setDateFormat(context, settings.dateFormat);
                if (settings.notificationSound != null) SettingsPreferences.setNotificationSound(context, settings.notificationSound);
                if (settings.notificationTime != null && settings.notificationTime.contains(":")) {
                    String[] parts = settings.notificationTime.split(":");
                    if (parts.length == 2) {
                        try {
                            SettingsPreferences.setNotificationHour(context, Integer.parseInt(parts[0]));
                            SettingsPreferences.setNotificationMinute(context, Integer.parseInt(parts[1]));
                        } catch (NumberFormatException ignored) { }
                    }
                }
                SettingsPreferences.setQuietHoursEnabled(context, settings.quietHoursEnabled);
                if (settings.quietHoursStart != null && settings.quietHoursStart.contains(":")) {
                    String[] parts = settings.quietHoursStart.split(":");
                    if (parts.length == 2) {
                        try {
                            SettingsPreferences.setQuietHoursStartHour(context, Integer.parseInt(parts[0]));
                            SettingsPreferences.setQuietHoursStartMinute(context, Integer.parseInt(parts[1]));
                        } catch (NumberFormatException ignored) { }
                    }
                }
                if (settings.quietHoursEnd != null && settings.quietHoursEnd.contains(":")) {
                    String[] parts = settings.quietHoursEnd.split(":");
                    if (parts.length == 2) {
                        try {
                            SettingsPreferences.setQuietHoursEndHour(context, Integer.parseInt(parts[0]));
                            SettingsPreferences.setQuietHoursEndMinute(context, Integer.parseInt(parts[1]));
                        } catch (NumberFormatException ignored) { }
                    }
                }
            }

            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error importing data", e);
            return false;
        }
    }

    // Clear All Local Data
    public void clearAllLocalData(String userId) {
        executorService.execute(() -> {
            try {
                database.calculationDao().deleteAllByUser(userId);
                database.detectionHistoryDao().deleteAllByUser(userId);
                database.dailyExpenseDao().deleteAllByUser(userId);
                database.detectionActionDao().deleteAllByUser(userId);
                database.taskDao().deleteByProgram(userId, ""); // Note: This might need adjustment
                database.settingsDao().delete(database.settingsDao().getByUser(userId));
                Log.d(TAG, "Cleared all local data for user " + userId);
            } catch (Exception e) {
                Log.e(TAG, "Error clearing local data", e);
            }
        });
    }

    // Read Work Programs from Local Database
    public List<WorkProgramEntity> getWorkProgramsFromLocal(String userId) {
        try {
            return database.workProgramDao().getAllForUser(userId);
        } catch (Exception e) {
            Log.e(TAG, "Error reading work programs from local database", e);
            return new ArrayList<>();
        }
    }

    @SuppressWarnings("unused")
    public List<com.android.tomatoapp.common.models.UserLocationEntity> getUserLocationsFromLocal(String userId) {
        try {
            return database.userLocationDao().getAllForUser(userId);
        } catch (Exception e) {
            Log.e(TAG, "Error reading locations from local database", e);
            return new ArrayList<>();
        }
    }

    public void saveUserLocationToLocal(com.android.tomatoapp.common.models.UserLocationEntity entity, String actionType) {
        executorService.execute(() -> {
            try {
                entity.lastUpdated = System.currentTimeMillis();
                database.userLocationDao().upsert(entity);
                if (entity.isDefault) {
                    database.userLocationDao().clearOtherDefaults(entity.userId, entity.id);
                }
                
                // Add to sync queue
                SyncActionEntity syncAction = new SyncActionEntity(
                    entity.userId, "location", entity.id, actionType, null);
                database.syncActionDao().insert(syncAction);
                Log.d(TAG, "Saved location " + entity.id + " and queued " + actionType);
                if (isOnline(context)) processSyncQueue(context, entity.userId);
            } catch (Exception e) {
                Log.e(TAG, "Error saving location to local", e);
            }
        });
    }

    @SuppressWarnings("unused")
    public void deleteUserLocationLocally(String userId, String locationId) {
        executorService.execute(() -> {
            try {
                database.userLocationDao().deleteById(locationId);
                // Add to sync queue
                SyncActionEntity syncAction = new SyncActionEntity(
                    userId, "location", locationId, "DELETE", null);
                database.syncActionDao().insert(syncAction);
                Log.d(TAG, "Deleted location " + locationId + " locally and queued DELETE");
                if (isOnline(context)) processSyncQueue(context, userId);
            } catch (Exception e) {
                Log.e(TAG, "Error deleting location locally", e);
            }
        });
    }

    private java.util.Map<String, Object> serializeUserLocation(com.android.tomatoapp.common.models.UserLocationEntity entity) {
        java.util.Map<String, Object> data = new java.util.HashMap<>();
        data.put("id", entity.id);
        data.put("province", entity.province);
        data.put("city", entity.city);
        data.put("brgy", entity.brgy);
        data.put("lat", entity.lat);
        data.put("lon", entity.lon);
        data.put("isDefault", entity.isDefault);
        data.put("lastUpdated", entity.lastUpdated);
        return data;
    }

    // Read Detection History from Local Database
    public List<DetectionHistoryEntity> getDetectionHistoryFromLocal(String userId) {
        try {
            return database.detectionHistoryDao().getAllByUser(userId);
        } catch (Exception e) {
            Log.e(TAG, "Error reading detection history from local database", e);
            return new ArrayList<>();
        }
    }

    // Read Tasks from Local Database
    public List<TaskEntity> getTasksFromLocal(String userId, String programId) {
        try {
            return database.taskDao().getByProgram(userId, programId);
        } catch (Exception e) {
            Log.e(TAG, "Error reading tasks from local database", e);
            return new ArrayList<>();
        }
    }

    public List<TaskEntity> getTaskMetaFromLocal(String userId, String programId) {
        return getTasksFromLocal(userId, programId);
    }

    public void saveTaskMeta(String userId, String programId, String dateKey,
                             String reason, String note, boolean late,
                             String weatherNote, boolean scanLinked) {
        executorService.execute(() -> {
            try {
                String taskId = programId + "_" + dateKey;
                String entityId = programId + "|" + dateKey;
                long updatedAt = System.currentTimeMillis();
                TaskEntity existing = database.taskDao().getByDate(userId, programId, dateKey);
                if (existing == null) {
                    TaskEntity entity = new TaskEntity(
                            taskId,
                            userId,
                            programId,
                            dateKey,
                            "",
                            "",
                            "",
                            0,
                            "",
                            "pending",
                            updatedAt
                    );
                    entity.skipReason = reason;
                    entity.skipNote = note;
                    entity.weatherNote = weatherNote;
                    entity.late = late;
                    entity.scanLinked = scanLinked;
                    database.taskDao().insert(entity);
                } else {
                    database.taskDao().updateMeta(
                            existing.id, reason, note, weatherNote, late, scanLinked);
                }

                java.util.Map<String, Object> data = taskMetaChildren(
                        reason, note, late, weatherNote, scanLinked, updatedAt);
                if (isOnline(context)) {
                    try {
                        Tasks.await(FirebaseDatabase.getInstance()
                                .getReference("users")
                                .child(userId)
                                .child("routineLogs")
                                .child(programId)
                                .child("taskMeta")
                                .child(dateKey)
                                .updateChildren(data));
                        database.syncActionDao().deleteForEntity(entityId, "task_meta");
                        return;
                    } catch (Exception e) {
                        Log.e(TAG, "Task meta upload failed, queued", e);
                    }
                }
                queueTaskMeta(userId, entityId, data);
                Log.d(TAG, "Queued task_meta " + entityId);
                if (isOnline(context)) processSyncQueue(context, userId);
            } catch (Exception e) {
                Log.e(TAG, "Error saving task meta", e);
            }
        });
    }

    // Check if device is online
    public static boolean isOnline(Context context) {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager)
                    context.getSystemService(Context.CONNECTIVITY_SERVICE);
            android.net.Network activeNetwork = cm.getActiveNetwork();
            if (activeNetwork == null) return false;

            android.net.NetworkCapabilities capabilities = cm.getNetworkCapabilities(activeNetwork);
            return capabilities != null
                    && capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception e) {
            return false;
        }
    }

    // Save Work Program to Local Database and Queue for Sync
    public void saveWorkProgramToLocal(WorkProgramEntity entity, String actionType) {
        executorService.execute(() -> {
            try {
                entity.lastUpdated = System.currentTimeMillis();
                database.workProgramDao().upsert(entity);

                // Program creates go through createProgram (one setValue). Do not enqueue a second writer.
                if ("CREATE".equals(actionType)) {
                    Log.d(TAG, "Saved work program " + entity.id + " locally; CREATE is not queued");
                    return;
                }

                java.util.List<SyncActionEntity> existing =
                        database.syncActionDao().getForEntity(entity.id, "work_program");
                if ("DELETE".equals(actionType)) {
                    database.syncActionDao().deleteForEntity(entity.id, "work_program");
                    database.syncActionDao().insert(new SyncActionEntity(
                            entity.userId, "work_program", entity.id, "DELETE", null));
                } else {
                    for (SyncActionEntity action : existing) {
                        if ("DELETE".equals(action.action) || "CREATE".equals(action.action)) {
                            return;
                        }
                    }
                    JSONObject merged = new JSONObject();
                    for (SyncActionEntity action : existing) {
                        if ("UPDATE".equals(action.action) && action.dataJson != null) {
                            JSONObject prior = new JSONObject(action.dataJson);
                            java.util.Iterator<String> keys = prior.keys();
                            while (keys.hasNext()) {
                                String key = keys.next();
                                merged.put(key, prior.get(key));
                            }
                        }
                    }
                    java.util.Map<String, Object> full = serializeWorkProgram(entity);
                    for (java.util.Map.Entry<String, Object> entry : full.entrySet()) {
                        merged.put(entry.getKey(), entry.getValue());
                    }
                    merged.put("lastUpdated", entity.lastUpdated);
                    database.syncActionDao().deleteForEntity(entity.id, "work_program");
                    database.syncActionDao().insert(new SyncActionEntity(
                            entity.userId, "work_program", entity.id, "UPDATE", merged.toString()));
                }
                
                Log.d(TAG, "Saved work program " + entity.id + " and queued " + actionType);
                if (isOnline(context)) processSyncQueue(context, entity.userId);
            } catch (Exception e) {
                Log.e(TAG, "Error saving work program to local", e);
            }
        });
    }

    public Task<Void> updateProgramFields(String userId, String programId, java.util.Map<String, Object> fields) {
        java.util.Map<String, Object> firebaseFields = new java.util.HashMap<>();
        firebaseFields.putAll(fields);
        long lastUpdated = System.currentTimeMillis();
        firebaseFields.put("lastUpdated", lastUpdated);
        TaskCompletionSource<Void> result = new TaskCompletionSource<>();

        executorService.execute(() -> {
            try {
                WorkProgramEntity entity = database.workProgramDao().getById(programId);
                if (entity != null) {
                    for (java.util.Map.Entry<String, Object> entry : fields.entrySet()) {
                        String key = entry.getKey();
                        Object value = entry.getValue();
                        switch (key) {
                        case "plantCount":
                            entity.plantCount = numberAsInt(value);
                            break;
                        case "intakeStartPhase":
                            entity.intakeStartPhase = Math.max(1, Math.min(5, numberAsInt(value)));
                            break;
                        case "placementDate": entity.placementDate = stringValue(value); break;
                        case "seedsConfirmedDate": entity.seedsConfirmedDate = stringValue(value); break;
                        case "sowingDate": entity.sowingDate = stringValue(value); break;
                        case "transplantDate": entity.transplantDate = stringValue(value); break;
                        case "stopDate": entity.stopDate = stringValue(value); break;
                        case "phase3Date": entity.phase3Date = stringValue(value); break;
                        case "phase4Date": entity.phase4Date = stringValue(value); break;
                        case "phase5Date": entity.phase5Date = stringValue(value); break;
                        case "loggedExpensesTotal": entity.loggedExpensesTotal = numberAsDouble(value); break;
                        case "farmMetrics/awf":
                        case "awf": entity.awf = numberAsDouble(value); break;
                        case "farmMetrics/afp":
                        case "afp": entity.afp = numberAsDouble(value); break;
                        case "farmMetrics/marketValue":
                        case "marketValue": entity.marketValue = numberAsDouble(value); break;
                        case "farmMetrics/estimatedYieldKg":
                        case "estimatedYieldKg": entity.estimatedYieldKg = numberAsDouble(value); break;
                        case "farmMetrics/estimatedYieldPerHa":
                            entity.estimatedYieldPerHa = numberAsDouble(value);
                            break;
                        // actualYield = realized harvest kg/ha.
                        case "actualYield":
                            entity.actualYield = numberAsDouble(value);
                            break;
                        // Rename leftovers: adopt positive values only; ignore null Firebase cleanup keys.
                        case "actualYieldPerHa":
                        case "estimatedYieldPerHa":
                            if (value != null) {
                                double leftover = numberAsDouble(value);
                                if (leftover > 0) entity.actualYield = leftover;
                            }
                            break;
                        case "farmMetrics/estimatedHarvestDate":
                        case "estimatedHarvestDate": entity.estimatedHarvestDate = stringValue(value); break;
                        case "farmMetrics/costPerKg":
                        case "costPerKg": entity.costPerKg = numberAsDouble(value); break;
                        case "financeLossPct": entity.financeLossPct = numberAsDouble(value); break;
                        case "phaseBudget1": entity.phaseBudget1 = numberAsDouble(value); break;
                        case "phaseBudget2": entity.phaseBudget2 = numberAsDouble(value); break;
                        case "phaseBudget3": entity.phaseBudget3 = numberAsDouble(value); break;
                        case "phaseBudget4": entity.phaseBudget4 = numberAsDouble(value); break;
                        case "phaseBudget5": entity.phaseBudget5 = numberAsDouble(value); break;
                        case "cultivarName": entity.cultivarName = stringValue(value); break;
                        case "startingDate": entity.startingDate = stringValue(value); break;
                        case "areaSize": entity.areaSize = numberAsDouble(value); break;
                        case "projectedIncome": entity.projectedIncome = numberAsDouble(value); break;
                        case "projectedExpenses": entity.projectedExpenses = numberAsDouble(value); break;
                        case "adjustedIncome": entity.adjustedIncome = numberAsDouble(value); break;
                        case "adjustedExpenses": entity.adjustedExpenses = numberAsDouble(value); break;
                        case "completionRate": entity.completionRate = numberAsDouble(value); break;
                        case "phase1Completion": entity.phase1Completion = numberAsDouble(value); break;
                        case "phase2Completion": entity.phase2Completion = numberAsDouble(value); break;
                        case "phase3Completion": entity.phase3Completion = numberAsDouble(value); break;
                        case "phase4Completion": entity.phase4Completion = numberAsDouble(value); break;
                        case "phase5Completion": entity.phase5Completion = numberAsDouble(value); break;
                        case "season": entity.season = stringValue(value); break;
                        case "seasonMonth": entity.seasonMonth = numberAsInt(value); break;
                        case "isOffSeason": entity.isOffSeason = booleanValue(value); break;
                        case "totalYield": entity.totalYield = numberAsDouble(value); break;
                        case "harvestDate": entity.harvestDate = stringValue(value); break;
                            default: break;
                        }
                    }
                    entity.lastUpdated = lastUpdated;
                    database.workProgramDao().upsert(entity);
                    Log.d(TAG, "updateProgramFields stored locally " + programId);
                } else {
                    Log.e(TAG, "updateProgramFields found no local row for " + programId);
                }

                // One direct write. The returned Task finishes with the Room update, not the server ack.
                firebaseFields.remove("extraJson");
                FirebaseDatabase.getInstance()
                        .getReference("users")
                        .child(userId)
                        .child("workPrograms")
                        .child(programId)
                        .updateChildren(firebaseFields)
                        .addOnSuccessListener(unused ->
                                Log.d(TAG, "updateProgramFields firebase ack " + programId))
                        .addOnFailureListener(error ->
                                Log.e(TAG, "updateProgramFields firebase failed " + programId, error));
                result.setResult(null);
            } catch (Exception e) {
                Log.e(TAG, "Error updating work program fields", e);
                result.setException(e);
            }
        });

        return result.getTask();
    }

    public void deleteWorkProgramLocally(String userId, String programId) {
        if (programId != null) deletedProgramIds.add(programId);
        executorService.execute(() -> {
            try {
                database.workProgramDao().deleteById(programId);
                database.taskDao().deleteByProgram(userId, programId);
                database.plantMonitoringDao().deleteByProgram(userId, programId);
                database.dailyExpenseDao().deleteByProgram(userId, programId);
                database.harvestLogDao().deleteByProgram(userId, programId);
                java.util.HashSet<String> detectionActionIds = new java.util.HashSet<>();
                for (DetectionActionEntity action
                        : database.detectionActionDao().getByProgram(userId, programId)) {
                    if (action != null && action.id != null) detectionActionIds.add(action.id);
                }
                database.detectionActionDao().deleteByProgram(userId, programId);
                // Drop leftover queue rows so a legacy CREATE cannot recreate the node.
                // The caller fires removeValue itself. Older queued DELETEs still drain
                // when this method was not the one that queued them.
                database.syncActionDao().deleteForEntity(programId, "work_program");
                List<SyncActionEntity> pending = database.syncActionDao().getAllPending(userId);
                for (SyncActionEntity pendingAction : pending) {
                    if (("daily_expense".equals(pendingAction.entityType)
                            || "harvest_log".equals(pendingAction.entityType))
                            && pendingAction.entityId != null
                            && pendingAction.entityId.startsWith(programId + "|")) {
                        database.syncActionDao().delete(pendingAction);
                    } else if ("detection_action".equals(pendingAction.entityType)
                            && pendingAction.entityId != null
                            && detectionActionIds.contains(pendingAction.entityId)) {
                        database.syncActionDao().delete(pendingAction);
                    }
                }
                Log.d(TAG, "Deleted work program " + programId + " from Room; no DELETE queued");
            } catch (Exception e) {
                Log.e(TAG, "Error deleting work program locally", e);
            }
        });
    }

    public void updateCompletionRate(String programId, double rate) {
        executorService.execute(() -> {
            try {
                database.workProgramDao().updateCompletionRate(programId, rate);
                Log.d(TAG, "Updated completion rate for " + programId + " to " + rate);
            } catch (Exception e) {
                Log.e(TAG, "Error updating completion rate locally", e);
            }
        });
    }

    private static double numberAsDouble(Object value) {
        if (value instanceof Number) return ((Number) value).doubleValue();
        if (value != null) {
            try { return Double.parseDouble(value.toString()); } catch (NumberFormatException ignored) {}
        }
        return 0;
    }

    private static int numberAsInt(Object value) {
        return (int) numberAsDouble(value);
    }

    private static String stringValue(Object value) {
        return value == null ? null : value.toString();
    }

    private static boolean booleanValue(Object value) {
        if (value instanceof Boolean) return (Boolean) value;
        if (value != null) return Boolean.parseBoolean(value.toString());
        return false;
    }

    private static double snapshotDouble(DataSnapshot snapshot, String key) {
        return numberAsDouble(snapshot.child(key).getValue());
    }

    private static int snapshotInt(DataSnapshot snapshot, String key) {
        return numberAsInt(snapshot.child(key).getValue());
    }

    private static long snapshotLong(DataSnapshot snapshot, String key) {
        Object value = snapshot.child(key).getValue();
        if (value instanceof Number) return ((Number) value).longValue();
        if (value != null) {
            try { return Long.parseLong(value.toString()); } catch (NumberFormatException ignored) {}
        }
        return 0;
    }

    private static String snapshotString(DataSnapshot snapshot, String key) {
        Object value = snapshot.child(key).getValue();
        return value == null ? null : value.toString();
    }

    private static boolean snapshotBoolean(DataSnapshot snapshot, String key) {
        return booleanValue(snapshot.child(key).getValue());
    }

    private DatabaseReference taskMetaRef(DatabaseReference userRef, String entityId) {
        if (userRef == null || entityId == null) return null;
        int sep = entityId.indexOf('|');
        if (sep <= 0 || sep >= entityId.length() - 1) return null;
        return userRef.child("routineLogs")
                .child(entityId.substring(0, sep))
                .child("taskMeta")
                .child(entityId.substring(sep + 1));
    }

    private DatabaseReference dailyExpenseRef(DatabaseReference userRef, String entityId) {
        if (userRef == null || entityId == null) return null;
        int sep = entityId.indexOf('|');
        if (sep <= 0 || sep >= entityId.length() - 1) return null;
        return userRef.child("workPrograms")
                .child(entityId.substring(0, sep))
                .child("dailyExpenses")
                .child(entityId.substring(sep + 1));
    }

    private DatabaseReference harvestLogRef(DatabaseReference userRef, String entityId) {
        if (userRef == null || entityId == null) return null;
        int sep = entityId.indexOf('|');
        if (sep <= 0 || sep >= entityId.length() - 1) return null;
        return userRef.child("workPrograms")
                .child(entityId.substring(0, sep))
                .child("harvestLogs")
                .child(entityId.substring(sep + 1));
    }

    private Object harvestLogPayload(SyncActionEntity action) throws JSONException {
        if (action.dataJson != null && !action.dataJson.isEmpty()) {
            return jsonToFirebase(new JSONObject(action.dataJson));
        }
        int sep = action.entityId == null ? -1 : action.entityId.indexOf('|');
        if (sep <= 0 || sep >= action.entityId.length() - 1) return null;
        String programId = action.entityId.substring(0, sep);
        String logId = action.entityId.substring(sep + 1);
        HarvestLogEntity entity = database.harvestLogDao()
                .getByKey(action.userId, programId, logId);
        if (entity == null) return null;
        JSONObject payload = new JSONObject();
        payload.put("harvestDate", entity.harvestDate);
        payload.put("quantityKg", entity.quantityKg);
        payload.put("pricePerKg", entity.pricePerKg);
        payload.put("income", entity.income);
        payload.put("notes", entity.notes != null ? entity.notes : "");
        payload.put("timestamp", entity.timestamp);
        return jsonToFirebase(payload);
    }

    private Object dailyExpensePayload(SyncActionEntity action) throws JSONException {
        if (action.dataJson != null && !action.dataJson.isEmpty()) {
            return jsonToFirebase(new JSONObject(action.dataJson));
        }
        int sep = action.entityId == null ? -1 : action.entityId.indexOf('|');
        if (sep <= 0 || sep >= action.entityId.length() - 1) return null;
        String programId = action.entityId.substring(0, sep);
        String dateKey = action.entityId.substring(sep + 1);
        DailyExpenseEntity entity = database.dailyExpenseDao()
                .getByKey(action.userId, programId, dateKey);
        if (entity == null || entity.expensesJson == null || entity.expensesJson.isEmpty()) {
            return null;
        }
        return jsonToFirebase(new JSONObject(entity.expensesJson));
    }

    private void upsertDailyExpenseFromSnapshot(String userId, String programId, String dateKey,
                                                DataSnapshot dateSnap) {
        try {
            String json = snapshotToExpensesJson(dateSnap);
            if (json == null) return;
            long timestamp = snapshotLong(dateSnap, "timestamp");
            if (timestamp <= 0) timestamp = System.currentTimeMillis();
            DailyExpenseEntity entity = new DailyExpenseEntity(
                    DailyExpenseEntity.buildId(userId, programId, dateKey),
                    userId,
                    programId,
                    dateKey,
                    json,
                    timestamp,
                    System.currentTimeMillis()
            );
            database.dailyExpenseDao().upsert(entity);
        } catch (Exception e) {
            Log.e(TAG, "Error caching daily expense " + programId + "/" + dateKey, e);
        }
    }

    /** Build expensesJson with real arrays so Room sums match Firebase date-node totals. */
    private static String snapshotToExpensesJson(DataSnapshot dateSnap) throws JSONException {
        if (dateSnap == null || !dateSnap.exists()) return null;
        JSONObject root = new JSONObject();
        copySnapshotScalar(root, dateSnap, "date");
        copySnapshotScalar(root, dateSnap, "timestamp");
        copySnapshotScalar(root, dateSnap, "source");
        copySnapshotScalar(root, dateSnap, "entryType");
        copySnapshotScalar(root, dateSnap, "phase");
        copySnapshotScalar(root, dateSnap, "category");
        root.put("labor", snapshotChildrenToArray(dateSnap.child("labor")));
        root.put("material", snapshotChildrenToArray(dateSnap.child("material")));
        root.put("equipment", snapshotChildrenToArray(dateSnap.child("equipment")));
        root.put("miscellaneous", snapshotChildrenToArray(dateSnap.child("miscellaneous")));
        return root.toString();
    }

    private static void copySnapshotScalar(JSONObject root, DataSnapshot snap, String key)
            throws JSONException {
        if (!snap.hasChild(key)) return;
        Object value = snap.child(key).getValue();
        if (value != null) root.put(key, value);
    }

    private static JSONArray snapshotChildrenToArray(DataSnapshot category) throws JSONException {
        JSONArray array = new JSONArray();
        if (category == null || !category.exists()) return array;
        for (DataSnapshot child : category.getChildren()) {
            Object value = child.getValue();
            if (value == null) continue;
            array.put(toJsonValue(value));
        }
        return array;
    }

    private java.util.Map<String, Object> taskMetaChildren(String reason, String note, boolean late,
                                                           String weatherNote, boolean scanLinked,
                                                           long updatedAt) {
        java.util.Map<String, Object> data = new java.util.HashMap<>();
        data.put("reason", reason == null ? "" : reason);
        data.put("note", note == null ? "" : note);
        data.put("late", late);
        data.put("weatherNote", weatherNote == null ? "" : weatherNote);
        data.put("scanLinked", scanLinked);
        data.put("updatedAt", updatedAt);
        return data;
    }

    private void queueTaskMeta(String userId, String entityId, java.util.Map<String, Object> data) throws JSONException {
        JSONObject payload = new JSONObject();
        for (java.util.Map.Entry<String, Object> entry : data.entrySet()) {
            payload.put(entry.getKey(), entry.getValue());
        }
        database.syncActionDao().deleteForEntity(entityId, "task_meta");
        database.syncActionDao().insert(new SyncActionEntity(
                userId, "task_meta", entityId, "UPDATE", payload.toString()));
    }

    private java.util.Map<String, Object> taskMetaPayloadFromRoom(String userId, String entityId) {
        if (entityId == null) return null;
        int sep = entityId.indexOf('|');
        if (sep <= 0 || sep >= entityId.length() - 1) return null;
        String programId = entityId.substring(0, sep);
        String dateKey = entityId.substring(sep + 1);
        TaskEntity entity = database.taskDao().getByDate(userId, programId, dateKey);
        if (entity == null) return null;
        return taskMetaChildren(
                entity.skipReason,
                entity.skipNote,
                entity.late,
                entity.weatherNote,
                entity.scanLinked,
                entity.lastSynced);
    }

    private java.util.Map<String, Object> jsonObjectToMap(String json) {
        java.util.Map<String, Object> result = new java.util.HashMap<>();
        try {
            JSONObject object = new JSONObject(json);
            java.util.Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                result.put(key, object.get(key));
            }
        } catch (JSONException e) {
            Log.e(TAG, "Error parsing queued work program fields", e);
        }
        return result;
    }

    public WorkProgramEntity getWorkProgramById(String programId) {
        try {
            return database.workProgramDao().getById(programId);
        } catch (Exception e) {
            Log.e(TAG, "Error reading work program " + programId, e);
            return null;
        }
    }

    /**
     * Inserts the Room row, then sends one setValue. The callback runs after the insert,
     * not after the server ack.
     */
    public void createProgram(WorkProgramEntity entity, java.util.Map<String, Object> node,
                              LocalWriteCallback callback) {
        executorService.execute(() -> {
            try {
                if (entity == null || entity.id == null || entity.id.isEmpty() || entity.userId == null) {
                    throw new IllegalArgumentException("Work program id and user are required");
                }
                if (node != null) node.remove("extraJson");
                entity.lastUpdated = System.currentTimeMillis();
                database.workProgramDao().upsert(entity);
                Log.d(TAG, "createProgram local id=" + entity.id);
                DatabaseReference ref = FirebaseDatabase.getInstance()
                        .getReference("users")
                        .child(entity.userId)
                        .child("workPrograms")
                        .child(entity.id);
                ref.setValue(node)
                        .addOnSuccessListener(unused ->
                                Log.d(TAG, "createProgram firebase ack " + entity.id))
                        .addOnFailureListener(error ->
                                Log.e(TAG, "createProgram firebase failed " + entity.id, error));
                Log.d(TAG, "createProgram setValue handed to Firebase " + entity.id);
                if (callback != null) mainHandler.post(callback::onSuccess);
            } catch (Exception e) {
                Log.e(TAG, "createProgram local failed", e);
                if (callback != null) mainHandler.post(() -> callback.onFailure(e));
            }
        });
    }

    /** Room always, Firebase only when the stored rates differ. No server read. */
    public void saveProgress(String userId, String programId, double completionRate,
                             double[] phaseCompletion, int currentPhase) {
        executorService.execute(() -> {
            try {
                WorkProgramEntity entity = database.workProgramDao().getById(programId);
                if (entity == null) {
                    Log.e(TAG, "saveProgress missing local row " + programId);
                    return;
                }
                boolean changed = entity.completionRate != completionRate;
                double[] current = new double[] {
                        entity.phase1Completion, entity.phase2Completion, entity.phase3Completion,
                        entity.phase4Completion, entity.phase5Completion
                };
                for (int i = 0; i < current.length && phaseCompletion != null && i < phaseCompletion.length; i++) {
                    if (current[i] != phaseCompletion[i]) changed = true;
                }
                entity.completionRate = completionRate;
                if (phaseCompletion != null && phaseCompletion.length >= 5) {
                    entity.phase1Completion = phaseCompletion[0];
                    entity.phase2Completion = phaseCompletion[1];
                    entity.phase3Completion = phaseCompletion[2];
                    entity.phase4Completion = phaseCompletion[3];
                    entity.phase5Completion = phaseCompletion[4];
                }
                entity.lastUpdated = System.currentTimeMillis();
                database.workProgramDao().upsert(entity);
                Log.d(TAG, "saveProgress local " + programId + " changed=" + changed);
                if (!changed) return;
                java.util.Map<String, Object> updates = new java.util.HashMap<>();
                updates.put("completionRate", completionRate);
                if (phaseCompletion != null) {
                    for (int i = 0; i < phaseCompletion.length && i < 5; i++) {
                        updates.put("phase" + (i + 1) + "Completion", phaseCompletion[i]);
                    }
                }
                updates.put("currentPhase", currentPhase);
                updates.put("lastUpdated", entity.lastUpdated);
                FirebaseDatabase.getInstance()
                        .getReference("users").child(userId).child("workPrograms").child(programId)
                        .updateChildren(updates)
                        .addOnSuccessListener(unused -> Log.d(TAG, "saveProgress firebase ack " + programId))
                        .addOnFailureListener(error -> Log.e(TAG, "saveProgress firebase failed " + programId, error));
            } catch (Exception e) {
                Log.e(TAG, "saveProgress failed " + programId, e);
            }
        });
    }

    public void saveLoggedExpensesTotal(String programId, double total) {
        executorService.execute(() -> {
            try {
                WorkProgramEntity entity = database.workProgramDao().getById(programId);
                if (entity == null) {
                    Log.e(TAG, "saveLoggedExpensesTotal missing local row " + programId);
                    return;
                }
                entity.loggedExpensesTotal = total;
                entity.lastUpdated = System.currentTimeMillis();
                database.workProgramDao().upsert(entity);
                Log.d(TAG, "saveLoggedExpensesTotal " + programId + " " + total);
            } catch (Exception e) {
                Log.e(TAG, "saveLoggedExpensesTotal failed " + programId, e);
            }
        });
    }

    public void collectWeatherOrDefer(Context caller, String programId, String plantingDate) {
        Context app = caller != null ? caller.getApplicationContext() : context;
        if (programId == null || plantingDate == null) return;
        if (isOnline(app)) {
            Log.d(TAG, "collectWeather now " + programId);
            com.android.tomatoapp.weather.data.WeatherDataCollector
                    .collectWeatherForProgram(app, programId, plantingDate);
            return;
        }
        android.content.SharedPreferences prefs = app.getSharedPreferences(WEATHER_PREFS, Context.MODE_PRIVATE);
        Set<String> pending = new HashSet<>(prefs.getStringSet(WEATHER_PENDING_KEY, Collections.emptySet()));
        pending.add(programId + "|" + plantingDate);
        prefs.edit().putStringSet(WEATHER_PENDING_KEY, pending).apply();
        Log.d(TAG, "collectWeather deferred " + programId);
    }

    public void flushPendingWeather(Context caller) {
        Context app = caller != null ? caller.getApplicationContext() : context;
        if (!isOnline(app)) return;
        android.content.SharedPreferences prefs = app.getSharedPreferences(WEATHER_PREFS, Context.MODE_PRIVATE);
        Set<String> pending = prefs.getStringSet(WEATHER_PENDING_KEY, Collections.emptySet());
        if (pending.isEmpty()) return;
        Set<String> copy = new HashSet<>(pending);
        prefs.edit().remove(WEATHER_PENDING_KEY).apply();
        for (String item : copy) {
            int sep = item.indexOf('|');
            if (sep <= 0 || sep >= item.length() - 1) continue;
            String programId = item.substring(0, sep);
            String plantingDate = item.substring(sep + 1);
            Log.d(TAG, "collectWeather flush " + programId);
            com.android.tomatoapp.weather.data.WeatherDataCollector
                    .collectWeatherForProgram(app, programId, plantingDate);
        }
    }

    public static String buildExtraJson(java.util.Map<String, Object> intake,
                                        java.util.Map<String, Object> placement,
                                        String placementSource,
                                        String plantingStartDate) {
        try {
            JSONObject root = new JSONObject();
            if (intake != null) root.put("intake", toJsonValue(intake));
            if (placement != null) root.put("placement", toJsonValue(placement));
            if (placementSource != null) root.put("placementSource", placementSource);
            if (plantingStartDate != null) root.put("plantingStartDate", plantingStartDate);
            return root.toString();
        } catch (JSONException e) {
            Log.e(TAG, "Could not build extraJson", e);
            return null;
        }
    }

    private static Object toJsonValue(Object value) throws JSONException {
        if (value instanceof java.util.Map) {
            JSONObject object = new JSONObject();
            for (java.util.Map.Entry<?, ?> entry : ((java.util.Map<?, ?>) value).entrySet()) {
                if (entry.getKey() != null) {
                    object.put(String.valueOf(entry.getKey()), toJsonValue(entry.getValue()));
                }
            }
            return object;
        }
        if (value instanceof List) {
            JSONArray array = new JSONArray();
            for (Object item : (List<?>) value) array.put(toJsonValue(item));
            return array;
        }
        if (value == null) return JSONObject.NULL;
        return value;
    }

    private void mergeExtraJsonIntoNode(java.util.Map<String, Object> data, String extraJson) {
        if (extraJson == null || extraJson.isEmpty() || data == null) return;
        try {
            JSONObject root = new JSONObject(extraJson);
            java.util.Iterator<String> keys = root.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if ("extraJson".equals(key)) continue;
                data.put(key, jsonToFirebase(root.get(key)));
            }
        } catch (JSONException e) {
            Log.e(TAG, "Could not merge extraJson into legacy program write", e);
        }
    }

    private Object jsonToFirebase(Object value) throws JSONException {
        if (value instanceof JSONObject) {
            java.util.Map<String, Object> map = new java.util.HashMap<>();
            JSONObject object = (JSONObject) value;
            java.util.Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                map.put(key, jsonToFirebase(object.get(key)));
            }
            return map;
        }
        if (value instanceof JSONArray) {
            List<Object> list = new ArrayList<>();
            JSONArray array = (JSONArray) value;
            for (int i = 0; i < array.length(); i++) list.add(jsonToFirebase(array.get(i)));
            return list;
        }
        if (JSONObject.NULL.equals(value)) return null;
        return value;
    }

    private void applyOfflineColumns(WorkProgramEntity entity, DataSnapshot snapshot) {
        DataSnapshot intake = snapshot.child("intake");
        DataSnapshot placement = snapshot.child("placement");
        DataSnapshot placementAnswers = placement.child("answers");
        entity.seedsConfirmedDate = firstFilled(
                entity.seedsConfirmedDate,
                snapshotString(intake, "seedsConfirmedDate"),
                snapshotString(placementAnswers, "seedsConfirmedDate"));
        entity.sowingDate = firstFilled(
                entity.sowingDate,
                snapshotString(intake, "sowingDate"),
                snapshotString(placementAnswers, "sowingDate"));
        entity.transplantDate = firstFilled(
                entity.transplantDate,
                snapshotString(intake, "transplantDate"),
                snapshotString(placementAnswers, "transplantDate"));
        entity.stopDate = firstFilled(
                entity.stopDate,
                snapshotString(intake, "stopDate"),
                snapshotString(placementAnswers, "stopDate"));

        String placementDate = snapshotString(placement, "placementDate");
        if (placementDate == null) placementDate = snapshotString(snapshot, "placementDate");
        if (placementDate == null) {
            Object createdAt = placement.child("createdAt").getValue();
            if (createdAt instanceof Number) {
                placementDate = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
                        .format(new java.util.Date(((Number) createdAt).longValue()));
            }
        }
        entity.placementDate = placementDate;

        Object phase = snapshot.child("intakeStartPhase").getValue();
        if (!(phase instanceof Number)) phase = placement.child("startPhase").getValue();
        if (!(phase instanceof Number)) phase = snapshot.child("placementStartPhase").getValue();
        if (!(phase instanceof Number)) phase = intake.child("startPhase").getValue();
        int startPhase = phase instanceof Number
                ? Math.max(1, Math.min(5, ((Number) phase).intValue()))
                : 1;
        entity.intakeStartPhase = startPhase;

        String plantingStart = snapshotString(snapshot, "plantingStartDate");
        String source = snapshotString(snapshot, "placementSource");
        java.util.Map<String, Object> intakeMap = snapshotMap(intake);
        java.util.Map<String, Object> placementMap = snapshotMap(placement);
        entity.extraJson = buildExtraJson(intakeMap, placementMap, source, plantingStart);
    }

    private static String firstFilled(String... values) {
        if (values == null) return null;
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) return value;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static java.util.Map<String, Object> snapshotMap(DataSnapshot snapshot) {
        Object value = snapshot.getValue();
        if (value instanceof java.util.Map) return (java.util.Map<String, Object>) value;
        return null;
    }

    // Helper method to parse WorkProgram from Firebase snapshot
    public WorkProgramEntity parseWorkProgramFromSnapshot(DataSnapshot snapshot, String programId, String userId) {
        try {
            String cultivarName = snapshotString(snapshot, "cultivarName");
            if (cultivarName == null) cultivarName = snapshotString(snapshot, "cultivar");
            String startingDate = snapshotString(snapshot, "startingDate");
            if (startingDate == null) startingDate = snapshotString(snapshot, "startDate");

            double areaSize = snapshotDouble(snapshot, "areaSize");
            if (areaSize == 0) areaSize = snapshotDouble(snapshot, "landArea");
            double projectedIncome = snapshotDouble(snapshot, "projectedIncome");
            double projectedExpenses = snapshotDouble(snapshot, "projectedExpenses");
            double adjustedIncome = snapshotDouble(snapshot, "adjustedIncome");
            double adjustedExpenses = snapshotDouble(snapshot, "adjustedExpenses");

            // Calculate phases JSON if we have cultivar and start date
            String phasesJson = null;
            if (cultivarName != null && startingDate != null) {
                phasesJson = WorkProgramDataHelper.calculatePhasesJson(cultivarName, startingDate);
            }

            // Parse research fields
            String season = snapshotString(snapshot, "season");
            int seasonMonth = snapshotInt(snapshot, "seasonMonth");
            boolean isOffSeason = snapshotBoolean(snapshot, "isOffSeason");
            // Canonical key is actualYield; fall back to mistaken rename leftovers if needed.
            double actualYield = snapshotDouble(snapshot, "actualYield");
            if (actualYield <= 0) {
                actualYield = snapshotDouble(snapshot, "actualYieldPerHa");
            }
            if (actualYield <= 0) {
                actualYield = snapshotDouble(snapshot, "estimatedYieldPerHa");
            }
            double totalYield = snapshotDouble(snapshot, "totalYield");
            String harvestDate = snapshotString(snapshot, "harvestDate");
            long lastUpdated = snapshotLong(snapshot, "lastUpdated");

            // Auto-detect season if not set
            if (season == null && startingDate != null) {
                season = SeasonHelper.getSeason(startingDate);
            }
            if (seasonMonth == 0 && startingDate != null) {
                seasonMonth = SeasonHelper.getSeasonMonth(startingDate);
            }
            if (!snapshot.hasChild("isOffSeason") && startingDate != null) {
                isOffSeason = SeasonHelper.isOffSeason(startingDate);
            }

            // Create entity with all fields
            WorkProgramEntity entity = new WorkProgramEntity(
                    programId,
                    userId,
                    cultivarName != null ? cultivarName : "",
                    areaSize,
                    startingDate != null ? startingDate : "",
                    phasesJson != null ? phasesJson : "",
                    null, // detectionHistoriesJson - loaded on-demand
                    projectedIncome,
                    projectedExpenses,
                    adjustedIncome,
                    adjustedExpenses,
                    0.0, 0.0, 0.0, 0.0, 0.0, // phase completions
                    0, 0, 0, 0, 0.0, // task metrics
                    season != null ? season : (startingDate != null ? SeasonHelper.getSeason(startingDate) : "unknown"),
                    seasonMonth,
                    isOffSeason,
                    actualYield,
                    totalYield,
                    harvestDate
            );
            entity.completionRate = snapshotDouble(snapshot, "completionRate");
            for (int i = 1; i <= 5; i++) {
                Object phaseCompletion = snapshot.child("phase" + i + "Completion").getValue();
                double value = phaseCompletion instanceof Number
                        ? ((Number) phaseCompletion).doubleValue() : 0;
                if (i == 1) entity.phase1Completion = value;
                else if (i == 2) entity.phase2Completion = value;
                else if (i == 3) entity.phase3Completion = value;
                else if (i == 4) entity.phase4Completion = value;
                else entity.phase5Completion = value;
            }
            entity.lastUpdated = lastUpdated;
            entity.plantCount = snapshotInt(snapshot, "plantCount");
            if (!snapshot.hasChild("plantCount")) {
                entity.plantCount = snapshotInt(snapshot.child("intake"), "plantCount");
            }
            entity.seedsConfirmedDate = snapshotString(snapshot, "seedsConfirmedDate");
            entity.sowingDate = snapshotString(snapshot, "sowingDate");
            entity.transplantDate = snapshotString(snapshot, "transplantDate");
            entity.stopDate = snapshotString(snapshot, "stopDate");
            entity.phase3Date = snapshotString(snapshot, "phase3Date");
            entity.phase4Date = snapshotString(snapshot, "phase4Date");
            entity.phase5Date = snapshotString(snapshot, "phase5Date");
            entity.loggedExpensesTotal = snapshotDouble(snapshot, "loggedExpensesTotal");
            entity.awf = snapshotDouble(snapshot.child("farmMetrics"), "awf");
            entity.afp = snapshotDouble(snapshot.child("farmMetrics"), "afp");
            entity.marketValue = snapshotDouble(snapshot.child("farmMetrics"), "marketValue");
            entity.estimatedYieldKg = snapshotDouble(snapshot.child("farmMetrics"), "estimatedYieldKg");
            entity.estimatedYieldPerHa = snapshotDouble(snapshot.child("farmMetrics"), "estimatedYieldPerHa");
            entity.estimatedHarvestDate = snapshotString(snapshot.child("farmMetrics"), "estimatedHarvestDate");
            entity.costPerKg = snapshotDouble(snapshot.child("farmMetrics"), "costPerKg");
            entity.financeLossPct = snapshotDouble(snapshot, "financeLossPct");
            entity.phaseBudget1 = snapshotDouble(snapshot, "phaseBudget1");
            entity.phaseBudget2 = snapshotDouble(snapshot, "phaseBudget2");
            entity.phaseBudget3 = snapshotDouble(snapshot, "phaseBudget3");
            entity.phaseBudget4 = snapshotDouble(snapshot, "phaseBudget4");
            entity.phaseBudget5 = snapshotDouble(snapshot, "phaseBudget5");
            applyOfflineColumns(entity, snapshot);
            return entity;
        } catch (Exception e) {
            Log.e(TAG, "Error parsing work program", e);
            return null;
        }
    }

    /**
     * Undo mistaken top-level rename leftovers back to actualYield.
     * Does not touch farmMetrics/estimatedYieldPerHa (calculator estimate).
     */
    private void restoreActualYieldFirebaseKey(DatabaseReference programRef, DataSnapshot snapshot) {
        if (programRef == null || snapshot == null) return;
        boolean hasRenameLeftover = snapshot.hasChild("estimatedYieldPerHa")
                || snapshot.hasChild("actualYieldPerHa");
        if (!hasRenameLeftover) return;
        double actual = snapshotDouble(snapshot, "actualYield");
        double fromEstimated = snapshotDouble(snapshot, "estimatedYieldPerHa");
        double fromPerHa = snapshotDouble(snapshot, "actualYieldPerHa");
        java.util.Map<String, Object> updates = new java.util.HashMap<>();
        if (actual <= 0) {
            if (fromEstimated > 0) {
                updates.put("actualYield", fromEstimated);
            } else if (fromPerHa > 0) {
                updates.put("actualYield", fromPerHa);
            }
        }
        updates.put("estimatedYieldPerHa", null);
        updates.put("actualYieldPerHa", null);
        programRef.updateChildren(updates)
                .addOnFailureListener(e -> Log.w(TAG, "restore actualYield Firebase key failed", e));
    }
}
