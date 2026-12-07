package com.android.tomatoapp.workprogram.data;

import android.content.Context;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.android.tomatoapp.core.database.AppDatabase;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.android.tomatoapp.core.sync.OfflineSyncRules;
import com.android.tomatoapp.financial.data.DailyExpenseMath;

/**
 * Repository that keeps WorkProgram data in local Room and Firebase Realtime Database.
 */
public class WorkProgramRepository {

    private final Context context;
    private final AppDatabase db;
    private final WorkProgramDao workProgramDao;
    private final DatabaseReference workProgramsRef;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final String userId;

    public interface LoadCallback {
        void onLoaded(List<WorkProgramEntity> items);
    }

    public WorkProgramRepository(Context context) {
        this.context = context.getApplicationContext();
        db = AppDatabase.getInstance(this.context);
        workProgramDao = db.workProgramDao();

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            userId = user.getUid();
            workProgramsRef = FirebaseDatabase.getInstance()
                    .getReference("users")
                    .child(userId)
                    .child("workPrograms");
        } else {
            userId = null;
            workProgramsRef = null;
        }
    }

    /**
     * Push a single work program entity to local DB and Firebase.
     */
    public void upsert(final WorkProgramEntity entity) {
        if (entity == null) return;

        ioExecutor.execute(() -> workProgramDao.upsert(entity));

        if (workProgramsRef != null && userId != null) {
            workProgramsRef.child(entity.id).child("cultivarName").setValue(entity.cultivarName);
            workProgramsRef.child(entity.id).child("startingDate").setValue(entity.startingDate);
            workProgramsRef.child(entity.id).child("areaSize").setValue(entity.areaSize);
            workProgramsRef.child(entity.id).child("projectedIncome").setValue(entity.projectedIncome);
            workProgramsRef.child(entity.id).child("projectedExpenses").setValue(entity.projectedExpenses);
            // Research fields
            workProgramsRef.child(entity.id).child("season").setValue(entity.season);
            workProgramsRef.child(entity.id).child("seasonMonth").setValue(entity.seasonMonth);
            workProgramsRef.child(entity.id).child("isOffSeason").setValue(entity.isOffSeason);
            workProgramsRef.child(entity.id).child("actualYield").setValue(entity.actualYield);
            workProgramsRef.child(entity.id).child("actualYieldPerHa").removeValue();
            workProgramsRef.child(entity.id).child("estimatedYieldPerHa").removeValue();
            workProgramsRef.child(entity.id).child("totalYield").setValue(entity.totalYield);
            workProgramsRef.child(entity.id).child("harvestDate").setValue(entity.harvestDate);
            // phases and detection histories can be synced later when structured
        }
    }

    /**
     * Load all work programs for current user, refreshing from Firebase into Room first.
     * Local Room rows are delivered immediately so newly created programs appear even
     * before Firebase and completion-stat fetches finish.
     */
    public void loadAllForCurrentUser(LoadCallback callback) {
        deliverLocalPrograms(callback);

        if (workProgramsRef == null || userId == null) {
            return;
        }

        workProgramsRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<WorkProgramEntity> buffer = new ArrayList<>();

                for (DataSnapshot child : snapshot.getChildren()) {
                    try {
                    String id = child.getKey();
                    if (id == null) continue;

                    String cultivarName = child.child("cultivarName").getValue(String.class);
                    if (cultivarName == null) {
                        cultivarName = child.child("cultivar").getValue(String.class);
                    }
                    String startingDate = child.child("startingDate").getValue(String.class);
                    if (startingDate == null) {
                        startingDate = child.child("startDate").getValue(String.class);
                    }
                    if ((cultivarName == null || cultivarName.isEmpty())
                            && (startingDate == null || startingDate.isEmpty())) {
                        final String emptyId = id;
                        final DatabaseReference emptyRef = child.getRef();
                        ioExecutor.execute(() -> {
                            WorkProgramEntity local = workProgramDao.getById(emptyId);
                            // A local row, or an offline cache, must not delete the server node.
                            if (local == null && LocalDataManager.isOnline(context)) {
                                emptyRef.removeValue();
                            }
                        });
                        continue;
                    }
                    if (cultivarName == null || cultivarName.isEmpty()
                            || startingDate == null || startingDate.isEmpty()) {
                        continue;
                    }

                    WorkProgramEntity entity = LocalDataManager.getInstance(context)
                            .parseWorkProgramFromSnapshot(child, id, userId);
                    if (entity == null) continue;
                    entity.loggedExpenses = DailyExpenseMath.sumAllDates(child.child("dailyExpenses"));
                    if (entity.loggedExpenses <= 0) {
                        entity.loggedExpenses = DailyExpenseMath.asDouble(child.child("loggedExpensesTotal").getValue());
                    }
                    if (entity.loggedExpenses > 0) {
                        entity.adjustedExpenses = entity.loggedExpenses;
                    }
                    buffer.add(entity);
                    } catch (Exception ignored) {
                        // Skip a malformed child so the rest of the programs still load.
                    }
                }

                persistBuffer(callback, buffer);

                if (buffer.isEmpty()) {
                    return;
                }

                AtomicInteger remaining = new AtomicInteger(buffer.size());
                for (WorkProgramEntity entity : buffer) {
                    WorkProgramDataHelper.fetchCompletionStats(
                            context,
                            userId,
                            entity.id,
                            entity.cultivarName,
                            entity.startingDate,
                            stats -> {
                                if (stats != null) {
                                    entity.totalTasks = stats.totalTasks;
                                    entity.completedTasks = stats.completedTasks;
                                    entity.missedTasks = stats.missedTasks;
                                    entity.skippedTasks = stats.skippedTasks;
                                    entity.completionRate = stats.completionRate;
                                    entity.adjustedIncome = entity.projectedIncome;
                                    entity.adjustedExpenses = entity.loggedExpenses > 0
                                            ? entity.loggedExpenses
                                            : entity.projectedExpenses;
                                    double[] phaseRates = WorkProgramDataHelper.getPhaseCompletionRates(stats);
                                    if (phaseRates.length >= 5) {
                                        entity.phase1Completion = phaseRates[0];
                                        entity.phase2Completion = phaseRates[1];
                                        entity.phase3Completion = phaseRates[2];
                                        entity.phase4Completion = phaseRates[3];
                                        entity.phase5Completion = phaseRates[4];
                                    }
                                }

                                if (remaining.decrementAndGet() == 0) {
                                    persistBuffer(callback, buffer);
                                }
                            }
                    );
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                deliverLocalPrograms(callback);
            }
        });
    }

    private void deliverLocalPrograms(LoadCallback callback) {
        ioExecutor.execute(() -> {
            List<WorkProgramEntity> local = workProgramDao.getAllForUser(userId);
            List<WorkProgramEntity> filtered = new ArrayList<>();
            if (local != null) {
                for (WorkProgramEntity entity : local) {
                    if (entity != null && entity.cultivarName != null && !entity.cultivarName.isEmpty()) {
                        filtered.add(entity);
                    }
                }
            }
            if (callback != null) callback.onLoaded(sortedCopy(filtered));
        });
    }

    private void persistBuffer(LoadCallback callback, List<WorkProgramEntity> buffer) {
        ioExecutor.execute(() -> {
            Map<String, WorkProgramEntity> remoteById = new HashMap<>();
            Set<String> pendingIds = new HashSet<>();
            if (buffer != null) {
                for (WorkProgramEntity e : buffer) {
                    if (e == null) continue;
                    if (e.id != null && db.syncActionDao().countForEntity(e.id, "work_program") > 0) {
                        pendingIds.add(e.id);
                        remoteById.put(e.id, e);
                        continue;
                    }
                    if (e.id != null) {
                        WorkProgramEntity existing = workProgramDao.getById(e.id);
                        if (existing != null) {
                            if (e.actualYield == 0) e.actualYield = existing.actualYield;
                            if (e.totalYield == 0) e.totalYield = existing.totalYield;
                            if (e.estimatedYieldKg == 0) e.estimatedYieldKg = existing.estimatedYieldKg;
                            if (e.estimatedYieldPerHa == 0) e.estimatedYieldPerHa = existing.estimatedYieldPerHa;
                            if (e.costPerKg == 0) e.costPerKg = existing.costPerKg;
                            if (e.estimatedHarvestDate == null || e.estimatedHarvestDate.isEmpty()) {
                                e.estimatedHarvestDate = existing.estimatedHarvestDate;
                            }
                        }
                    }
                    workProgramDao.upsert(e);
                    if (e.id != null) {
                        remoteById.put(e.id, e);
                    }
                }
            }
            List<WorkProgramEntity> local = workProgramDao.getAllForUser(userId);
            List<WorkProgramEntity> merged = new ArrayList<>();
            if (local != null) {
                for (WorkProgramEntity e : local) {
                    if (e != null && e.id != null && !remoteById.containsKey(e.id)) {
                        boolean pending = db.syncActionDao().countForEntity(e.id, "work_program") > 0;
                        long age = System.currentTimeMillis() - e.lastUpdated;
                        if (OfflineSyncRules.mayDeleteMissingLocalRow(
                                LocalDataManager.isOnline(context), age, pending)) {
                            workProgramDao.deleteById(e.id);
                            continue;
                        }
                    }
                    WorkProgramEntity remote = e != null && e.id != null ? remoteById.get(e.id) : null;
                    if (e != null && e.id != null && pendingIds.contains(e.id)) {
                        if (remote != null) e.loggedExpenses = remote.loggedExpenses;
                        merged.add(e);
                        continue;
                    }
                    if (remote != null) {
                        e.loggedExpenses = remote.loggedExpenses;
                        e.completionRate = remote.completionRate;
                        e.adjustedIncome = remote.adjustedIncome;
                        e.adjustedExpenses = remote.loggedExpenses > 0
                                ? remote.loggedExpenses
                                : remote.adjustedExpenses;
                        e.totalTasks = remote.totalTasks;
                        e.completedTasks = remote.completedTasks;
                    }
                    merged.add(e);
                }
            }
            if (callback != null) callback.onLoaded(sortedCopy(merged));
        });
    }

    private List<WorkProgramEntity> sortedCopy(List<WorkProgramEntity> source) {
        List<WorkProgramEntity> copy = source != null ? new ArrayList<>(source) : new ArrayList<>();
        Collections.sort(copy, (a, b) -> {
            int dateCmp = compareNullableDates(b != null ? b.startingDate : null,
                    a != null ? a.startingDate : null);
            if (dateCmp != 0) return dateCmp;
            long aUpdated = a != null ? a.lastUpdated : 0;
            long bUpdated = b != null ? b.lastUpdated : 0;
            return Long.compare(bUpdated, aUpdated);
        });
        return copy;
    }

    private static int compareNullableDates(String left, String right) {
        if (left == null && right == null) return 0;
        if (left == null) return -1;
        if (right == null) return 1;
        return left.compareTo(right);
    }

    private static double toDouble(Object value, double fallback) {
        if (value instanceof Number) return ((Number) value).doubleValue();
        if (value instanceof String) {
            try {
                return Double.parseDouble((String) value);
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    private static int toInt(Object value, int fallback) {
        if (value instanceof Number) return ((Number) value).intValue();
        if (value instanceof String) {
            try {
                return Integer.parseInt((String) value);
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    private static boolean toBoolean(Object value, boolean fallback) {
        if (value instanceof Boolean) return (Boolean) value;
        if (value instanceof Number) return ((Number) value).intValue() != 0;
        if (value instanceof String) {
            return "true".equalsIgnoreCase((String) value) || "1".equals(value);
        }
        return fallback;
    }
}

