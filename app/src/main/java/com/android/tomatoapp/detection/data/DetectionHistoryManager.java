package com.android.tomatoapp.detection.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.android.tomatoapp.core.database.AppDatabase;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Disease-scan history scoped per Firebase user.
 * Rows stay on device across logout so the same account sees them again;
 * other accounts do not see them.
 */
public class DetectionHistoryManager {
    private static final String TAG = "DetectionHistoryManager";

    /** Legacy unscoped prefs — migrated once into the first logged-in user's Room rows. */
    private static final String PREF_NAME_LEGACY = "detection_history";
    private static final String KEY_HISTORY = "history";
    private static final String PREF_META = "detection_history_meta";
    private static final String KEY_LEGACY_MIGRATED = "legacy_migrated_to_uid";

    private static final String PREF_SCAN_DATES_LEGACY = "detection_scan_dates";

    private DetectionHistoryManager() {}

    private static String userHistoryPrefsName(String userId) {
        return "detection_history_" + userId;
    }

    private static String userScanDatesPrefsName(String userId) {
        return "detection_scan_dates_" + userId;
    }

    public static void setScanDate(Context c, String imageUri, String date) {
        if (imageUri == null || date == null) return;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            c.getSharedPreferences(userScanDatesPrefsName(user.getUid()), Context.MODE_PRIVATE)
                    .edit().putString(imageUri, date).apply();
        }
        // Keep legacy write so older code paths still resolve until fully migrated.
        c.getSharedPreferences(PREF_SCAN_DATES_LEGACY, Context.MODE_PRIVATE)
                .edit().putString(imageUri, date).apply();
    }

    public static String getScanDate(Context c, String imageUri) {
        if (imageUri == null) return null;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            String scoped = c.getSharedPreferences(userScanDatesPrefsName(user.getUid()), Context.MODE_PRIVATE)
                    .getString(imageUri, null);
            if (scoped != null) return scoped;
        }
        return c.getSharedPreferences(PREF_SCAN_DATES_LEGACY, Context.MODE_PRIVATE)
                .getString(imageUri, null);
    }

    public static void addHistory(Context context,
                                  String imageUri,
                                  String title,
                                  String accuracy,
                                  String description,
                                  String symptoms,
                                  String cause,
                                  String cure,
                                  String prevention,
                                  String pestTitle,
                                  String pestDescription,
                                  String pestImageUri,
                                  String cultivar,
                                  int phase,
                                  String programId) {
        addHistory(context, imageUri, title, accuracy, description, symptoms, cause, cure,
                prevention, pestTitle, pestDescription, pestImageUri, cultivar, phase,
                programId, "", "");
    }

    public static void addHistory(Context context,
                                  String imageUri,
                                  String title,
                                  String accuracy,
                                  String description,
                                  String symptoms,
                                  String cause,
                                  String cure,
                                  String prevention,
                                  String pestTitle,
                                  String pestDescription,
                                  String pestImageUri,
                                  String cultivar,
                                  int phase,
                                  String programId,
                                  String topPredictions,
                                  String confidenceWarning) {
        addHistory(context, imageUri, title, accuracy, description, symptoms, cause, cure,
                prevention, pestTitle, pestDescription, pestImageUri, cultivar, phase,
                programId, topPredictions, confidenceWarning, "");
    }

    /** Same as above, plus the detection boxes (see ScanBox.encode) saved with the scan. */
    public static void addHistory(Context context,
                                  String imageUri,
                                  String title,
                                  String accuracy,
                                  String description,
                                  String symptoms,
                                  String cause,
                                  String cure,
                                  String prevention,
                                  String pestTitle,
                                  String pestDescription,
                                  String pestImageUri,
                                  String cultivar,
                                  int phase,
                                  String programId,
                                  String topPredictions,
                                  String confidenceWarning,
                                  String boxes) {

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Log.w(TAG, "addHistory skipped: no signed-in user");
            return;
        }
        String userId = currentUser.getUid();
        long timestamp = System.currentTimeMillis();

        try {
            JSONObject entry = new JSONObject();
            entry.put("imageUri", imageUri);
            entry.put("disease", title);
            entry.put("accuracy", accuracy);
            entry.put("description", description);
            entry.put("symptoms", symptoms);
            entry.put("cause", cause);
            entry.put("cure", cure);
            entry.put("prevention", prevention);
            entry.put("pestTitle", pestTitle);
            entry.put("pestDescription", pestDescription);
            entry.put("pestImageUri", pestImageUri);
            entry.put("timestamp", timestamp);
            entry.put("cultivar", cultivar);
            entry.put("phase", phase);
            entry.put("programId", programId != null ? programId : "");
            entry.put("topPredictions", topPredictions != null ? topPredictions : "");
            entry.put("confidenceWarning", confidenceWarning != null ? confidenceWarning : "");
            entry.put("boxes", boxes != null ? boxes : "");

            appendToUserPrefs(context, userId, entry);
        } catch (JSONException e) {
            Log.e(TAG, "Error building detection history entry", e);
        }

        LocalDataManager.getInstance(context).saveDetectionHistory(
                userId,
                programId,
                imageUri,
                title,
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
                boxes != null ? boxes : "",
                topPredictions != null ? topPredictions : ""
        );
    }

    public static ArrayList<JSONObject> getHistory(Context context) {
        ArrayList<JSONObject> historyList = new ArrayList<>();
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            return historyList;
        }
        String userId = currentUser.getUid();

        migrateLegacyPrefsIfNeeded(context, userId);
        ensureUserPrefsInRoom(context, userId);

        List<DetectionHistoryEntity> entities = loadEntitiesForUser(context, userId);
        for (DetectionHistoryEntity entity : entities) {
            try {
                historyList.add(entityToJson(entity));
            } catch (JSONException e) {
                Log.e(TAG, "Error converting detection history entity", e);
            }
        }

        // Room insert is async; if empty, fall back to this user's prefs only (never global).
        if (historyList.isEmpty()) {
            historyList.addAll(readUserPrefs(context, userId));
        }
        return historyList;
    }

    /**
     * Prefs for the current user only. Used by LocalDataManager migration/sync.
     * Does not return legacy unscoped prefs (those are migrated separately).
     */
    public static ArrayList<JSONObject> getPrefsHistory(Context context) {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            return new ArrayList<>();
        }
        return readUserPrefs(context, currentUser.getUid());
    }

    /** Clears only the signed-in user's local history (prefs + Room). Does not run on logout. */
    public static void clearHistory(Context context) {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) return;
        String userId = currentUser.getUid();
        context.getSharedPreferences(userHistoryPrefsName(userId), Context.MODE_PRIVATE)
                .edit().remove(KEY_HISTORY).apply();
        try {
            runDb(context, db -> db.detectionHistoryDao().deleteAllByUser(userId));
        } catch (Exception e) {
            Log.e(TAG, "Error clearing detection history for user", e);
        }
    }

    public static void removeDetection(Context context, JSONObject entryToRemove) {
        String imageUri = entryToRemove.optString("imageUri", "");
        String disease = entryToRemove.optString("disease", "");
        long timestamp = entryToRemove.optLong("timestamp", 0);

        try {
            runDb(context, db ->
                    db.detectionHistoryDao().deleteByImageAndTimestamp(imageUri, timestamp));
        } catch (Exception e) {
            Log.e(TAG, "Error removing detection from local database", e);
        }

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null) {
            removeFromUserPrefs(context, currentUser.getUid(), imageUri, disease, timestamp);
        }
    }

    /**
     * Rewrites title/text fields for the history entry that matches imageUri.
     * Prefs are rewritten in place (appendToUserPrefs dedupes, so do not append).
     * Room: find by imageUri, deleteByImageAndTimestamp, then insert with the same id/timestamp.
     */
    public static void updateEntryText(Context context,
                                       String imageUri,
                                       String newTitle,
                                       String description,
                                       String symptoms,
                                       String cause,
                                       String cure,
                                       String prevention) {
        if (context == null || imageUri == null || imageUri.isEmpty()) return;
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Log.w(TAG, "updateEntryText skipped: no signed-in user");
            return;
        }
        String userId = currentUser.getUid();

        rewriteUserPrefsText(context, userId, imageUri, newTitle, description,
                symptoms, cause, cure, prevention);

        try {
            runDb(context, db -> {
                List<DetectionHistoryEntity> all = db.detectionHistoryDao().getAllByUser(userId);
                DetectionHistoryEntity match = null;
                if (all != null) {
                    for (DetectionHistoryEntity entity : all) {
                        if (entity != null && imageUri.equals(entity.imageUri)) {
                            if (match == null || entity.timestamp > match.timestamp) {
                                match = entity;
                            }
                        }
                    }
                }
                if (match == null) return;
                String id = match.id;
                long timestamp = match.timestamp;
                db.detectionHistoryDao().deleteByImageAndTimestamp(imageUri, timestamp);
                DetectionHistoryEntity updated = new DetectionHistoryEntity(
                        id,
                        match.userId,
                        match.programId,
                        match.imageUri,
                        newTitle != null ? newTitle : match.disease,
                        match.accuracy,
                        description != null ? description : match.description,
                        symptoms != null ? symptoms : match.symptoms,
                        cause != null ? cause : match.cause,
                        cure != null ? cure : match.cure,
                        prevention != null ? prevention : match.prevention,
                        match.pestTitle,
                        match.pestDescription,
                        match.pestImageUri,
                        timestamp,
                        match.cultivar,
                        match.phase,
                        System.currentTimeMillis()
                );
                // The lady beetle answer only changes the text; the boxes stay with the scan.
                updated.boxes = match.boxes;
                updated.topPredictions = match.topPredictions;
                db.detectionHistoryDao().insert(updated);
            });
        } catch (Exception e) {
            Log.e(TAG, "Error updating detection history entry text", e);
        }
    }

    private static void rewriteUserPrefsText(Context context,
                                             String userId,
                                             String imageUri,
                                             String newTitle,
                                             String description,
                                             String symptoms,
                                             String cause,
                                             String cure,
                                             String prevention) {
        SharedPreferences prefs = context.getSharedPreferences(
                userHistoryPrefsName(userId), Context.MODE_PRIVATE);
        try {
            JSONArray historyArray = new JSONArray(prefs.getString(KEY_HISTORY, "[]"));
            JSONArray rewritten = new JSONArray();
            boolean updated = false;
            for (int i = 0; i < historyArray.length(); i++) {
                JSONObject entry = historyArray.getJSONObject(i);
                if (!updated && imageUri.equals(entry.optString("imageUri", ""))) {
                    if (newTitle != null) entry.put("disease", newTitle);
                    if (description != null) entry.put("description", description);
                    if (symptoms != null) entry.put("symptoms", symptoms);
                    if (cause != null) entry.put("cause", cause);
                    if (cure != null) entry.put("cure", cure);
                    if (prevention != null) entry.put("prevention", prevention);
                    updated = true;
                }
                rewritten.put(entry);
            }
            if (updated) {
                prefs.edit().putString(KEY_HISTORY, rewritten.toString()).apply();
            }
        } catch (JSONException e) {
            Log.e(TAG, "Error rewriting user detection history prefs", e);
        }
    }

    /**
     * One-time: assign legacy unscoped SharedPreferences history to this user, then clear it
     * so another account on the same device does not inherit those scans.
     */
    public static void migrateLegacyPrefsIfNeeded(Context context, String userId) {
        if (context == null || userId == null || userId.isEmpty()) return;

        SharedPreferences meta = context.getSharedPreferences(PREF_META, Context.MODE_PRIVATE);
        if (meta.contains(KEY_LEGACY_MIGRATED)) {
            return;
        }

        SharedPreferences legacy = context.getSharedPreferences(PREF_NAME_LEGACY, Context.MODE_PRIVATE);
        String historyJson = legacy.getString(KEY_HISTORY, "[]");
        ArrayList<JSONObject> legacyEntries = parseHistoryJson(historyJson);

        for (JSONObject entry : legacyEntries) {
            insertEntityFromJson(context, userId, entry);
            appendToUserPrefs(context, userId, entry);
        }

        legacy.edit().remove(KEY_HISTORY).apply();
        meta.edit().putString(KEY_LEGACY_MIGRATED, userId).apply();
        Log.d(TAG, "Migrated " + legacyEntries.size()
                + " legacy detection history entries to user " + userId);
    }

    private static void ensureUserPrefsInRoom(Context context, String userId) {
        for (JSONObject entry : readUserPrefs(context, userId)) {
            insertEntityFromJson(context, userId, entry);
        }
    }

    private static void insertEntityFromJson(Context context, String userId, JSONObject entry) {
        try {
            String imageUri = entry.optString("imageUri", "");
            long timestamp = entry.optLong("timestamp", System.currentTimeMillis());
            String id = imageUri + "_" + timestamp;
            DetectionHistoryEntity entity = new DetectionHistoryEntity(
                    id,
                    userId,
                    entry.optString("programId", ""),
                    imageUri,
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
                    timestamp,
                    entry.optString("cultivar", ""),
                    entry.optInt("phase", 0),
                    System.currentTimeMillis()
            );
            entity.boxes = entry.optString("boxes", "");
            entity.topPredictions = entry.optString("topPredictions", "");
            runDb(context, db -> db.detectionHistoryDao().insert(entity));
        } catch (Exception e) {
            Log.e(TAG, "Error inserting detection history from JSON", e);
        }
    }

    private static List<DetectionHistoryEntity> loadEntitiesForUser(Context context, String userId) {
        AtomicReference<List<DetectionHistoryEntity>> ref = new AtomicReference<>(new ArrayList<>());
        try {
            runDb(context, db -> ref.set(db.detectionHistoryDao().getAllByUser(userId)));
        } catch (Exception e) {
            Log.e(TAG, "Error loading detection history from Room", e);
            List<DetectionHistoryEntity> fallback =
                    LocalDataManager.getInstance(context).getDetectionHistoryFromLocal(userId);
            if (fallback != null) {
                ref.set(fallback);
            }
        }
        List<DetectionHistoryEntity> list = ref.get();
        return list != null ? list : new ArrayList<>();
    }

    private interface DbAction {
        void run(AppDatabase db) throws Exception;
    }

    private static void runDb(Context context, DbAction action) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Exception> error = new AtomicReference<>();
        new Thread(() -> {
            try {
                action.run(AppDatabase.getInstance(context));
            } catch (Exception e) {
                error.set(e);
            } finally {
                latch.countDown();
            }
        }, "detection-history-db").start();
        if (!latch.await(5, TimeUnit.SECONDS)) {
            throw new Exception("Timed out waiting for detection history DB");
        }
        if (error.get() != null) {
            throw error.get();
        }
    }

    private static void appendToUserPrefs(Context context, String userId, JSONObject entry) {
        SharedPreferences prefs = context.getSharedPreferences(
                userHistoryPrefsName(userId), Context.MODE_PRIVATE);
        try {
            JSONArray historyArray = new JSONArray(prefs.getString(KEY_HISTORY, "[]"));
            // Avoid duplicate same imageUri+timestamp
            String imageUri = entry.optString("imageUri", "");
            long timestamp = entry.optLong("timestamp", 0);
            for (int i = 0; i < historyArray.length(); i++) {
                JSONObject existing = historyArray.getJSONObject(i);
                if (imageUri.equals(existing.optString("imageUri", ""))
                        && timestamp == existing.optLong("timestamp", 0)) {
                    return;
                }
            }
            historyArray.put(entry);
            prefs.edit().putString(KEY_HISTORY, historyArray.toString()).apply();
        } catch (JSONException e) {
            Log.e(TAG, "Error appending user detection history prefs", e);
        }
    }

    private static void removeFromUserPrefs(Context context,
                                            String userId,
                                            String targetImageUri,
                                            String targetDisease,
                                            long targetTimestamp) {
        SharedPreferences prefs = context.getSharedPreferences(
                userHistoryPrefsName(userId), Context.MODE_PRIVATE);
        try {
            JSONArray historyArray = new JSONArray(prefs.getString(KEY_HISTORY, "[]"));
            JSONArray newArray = new JSONArray();
            for (int i = 0; i < historyArray.length(); i++) {
                JSONObject entry = historyArray.getJSONObject(i);
                if (!(entry.optString("imageUri", "").equals(targetImageUri)
                        && entry.optString("disease", "").equals(targetDisease)
                        && entry.optLong("timestamp", 0) == targetTimestamp)) {
                    newArray.put(entry);
                }
            }
            prefs.edit().putString(KEY_HISTORY, newArray.toString()).apply();
        } catch (JSONException e) {
            Log.e(TAG, "Error removing detection from user prefs", e);
        }
    }

    private static ArrayList<JSONObject> readUserPrefs(Context context, String userId) {
        SharedPreferences prefs = context.getSharedPreferences(
                userHistoryPrefsName(userId), Context.MODE_PRIVATE);
        return parseHistoryJson(prefs.getString(KEY_HISTORY, "[]"));
    }

    private static ArrayList<JSONObject> parseHistoryJson(String historyJson) {
        ArrayList<JSONObject> historyList = new ArrayList<>();
        try {
            JSONArray historyArray = new JSONArray(historyJson != null ? historyJson : "[]");
            for (int i = 0; i < historyArray.length(); i++) {
                historyList.add(historyArray.getJSONObject(i));
            }
        } catch (JSONException e) {
            Log.e(TAG, "Error parsing detection history JSON", e);
        }
        return historyList;
    }

    private static JSONObject entityToJson(DetectionHistoryEntity entity) throws JSONException {
        JSONObject entry = new JSONObject();
        entry.put("imageUri", entity.imageUri);
        entry.put("disease", entity.disease);
        entry.put("accuracy", entity.accuracy);
        entry.put("description", entity.description);
        entry.put("symptoms", entity.symptoms);
        entry.put("cause", entity.cause);
        entry.put("cure", entity.cure);
        entry.put("prevention", entity.prevention);
        entry.put("pestTitle", entity.pestTitle);
        entry.put("pestDescription", entity.pestDescription);
        entry.put("pestImageUri", entity.pestImageUri);
        entry.put("timestamp", entity.timestamp);
        entry.put("cultivar", entity.cultivar);
        entry.put("phase", entity.phase);
        entry.put("programId", entity.programId != null ? entity.programId : "");
        // Null for scans saved before boxes existed; readers treat that as "no boxes".
        entry.put("boxes", entity.boxes != null ? entity.boxes : "");
        entry.put("topPredictions", entity.topPredictions != null ? entity.topPredictions : "");
        return entry;
    }
}
