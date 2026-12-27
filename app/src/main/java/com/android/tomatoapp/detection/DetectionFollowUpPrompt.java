package com.android.tomatoapp.detection;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.android.tomatoapp.core.database.AppDatabase;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.android.tomatoapp.detection.data.DetectionActionEntity;
import com.android.tomatoapp.detection.data.DetectionActionGenerator;
import com.android.tomatoapp.detection.data.DetectionHistoryManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Shared Yes / low-detection-score Sure flow before saving scan-generated Daily Tasks.
 * On accept, marks the scan immediately so Plant Monitoring hides "Add scan tasks"
 * even if the user leaves before the async save finishes; clears the mark if save fails.
 */
public final class DetectionFollowUpPrompt {

    private static final String PREFS_ACCEPTED = "detection_followup_accepted";

    public interface DecisionListener {
        void onDecisionMade();
    }

    private DetectionFollowUpPrompt() {}

    public static Map<String, String> resultsMap(@Nullable String title,
                                                 @Nullable String cure,
                                                 @Nullable String prevention,
                                                 @Nullable String recommendation1,
                                                 @Nullable String recommendation2,
                                                 @Nullable String recommendation3) {
        Map<String, String> results = new HashMap<>();
        results.put("title", title != null ? title : "");
        results.put("cure", cure != null ? cure : "");
        results.put("prevention", prevention != null ? prevention : "");
        if (!TextUtils.isEmpty(recommendation1)) results.put("recommendation1", recommendation1);
        if (!TextUtils.isEmpty(recommendation2)) results.put("recommendation2", recommendation2);
        if (!TextUtils.isEmpty(recommendation3)) results.put("recommendation3", recommendation3);
        return results;
    }

    public static String resolveScanDate(@NonNull Activity activity, @Nullable String imageUri) {
        String scanDate = DetectionHistoryManager.getScanDate(activity, imageUri);
        if (TextUtils.isEmpty(scanDate)) {
            scanDate = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        }
        return scanDate;
    }

    /** True when this detection already has any stored follow-up actions. */
    public static boolean alreadyHasActions(@NonNull Context context,
                                            @NonNull String userId,
                                            @NonNull String programId,
                                            @NonNull String imageUri) {
        try {
            String key = DetectionActionGenerator.toDetectionKey(imageUri);
            List<DetectionActionEntity> existing = AppDatabase.getInstance(context)
                    .detectionActionDao()
                    .getByDetection(userId, programId, key);
            if (existing != null && !existing.isEmpty()) return true;
            // Older saves may have used the raw imageUri as detectionId.
            existing = AppDatabase.getInstance(context)
                    .detectionActionDao()
                    .getByDetection(userId, programId, imageUri);
            return existing != null && !existing.isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * User already confirmed add (or save is in flight / succeeded). Used to hide the
     * Plant Monitoring button without waiting for Room writes.
     */
    public static boolean wasAccepted(@NonNull Context context,
                                      @NonNull String userId,
                                      @NonNull String programId,
                                      @NonNull String imageUri) {
        if (TextUtils.isEmpty(userId) || TextUtils.isEmpty(programId) || TextUtils.isEmpty(imageUri)) {
            return false;
        }
        return prefs(context).getBoolean(acceptedKey(userId, programId, imageUri), false);
    }

    /** Hide add-tasks UI when DB rows exist or the user already said Yes. */
    public static boolean shouldHideAddButton(@NonNull Context context,
                                              @NonNull String userId,
                                              @NonNull String programId,
                                              @NonNull String imageUri) {
        return alreadyHasActions(context, userId, programId, imageUri)
                || wasAccepted(context, userId, programId, imageUri);
    }

    public static void markAccepted(@NonNull Context context,
                                    @NonNull String userId,
                                    @NonNull String programId,
                                    @NonNull String imageUri) {
        if (TextUtils.isEmpty(userId) || TextUtils.isEmpty(programId) || TextUtils.isEmpty(imageUri)) {
            return;
        }
        prefs(context).edit().putBoolean(acceptedKey(userId, programId, imageUri), true).apply();
    }

    public static void clearAccepted(@NonNull Context context,
                                     @NonNull String userId,
                                     @NonNull String programId,
                                     @NonNull String imageUri) {
        if (TextUtils.isEmpty(userId) || TextUtils.isEmpty(programId) || TextUtils.isEmpty(imageUri)) {
            return;
        }
        prefs(context).edit().remove(acceptedKey(userId, programId, imageUri)).apply();
    }

    /**
     * Preview whether {@link DetectionActionGenerator} would produce tasks for this result.
     */
    public static boolean canGenerateActions(@NonNull String userId,
                                             @NonNull String programId,
                                             @NonNull String imageUri,
                                             @NonNull Map<String, String> results,
                                             @NonNull String scanDate) {
        return !DetectionActionGenerator.buildFromDetectionResults(
                userId, programId, imageUri, results, scanDate).isEmpty();
    }

    /**
     * Shows add-to-work-program confirmation; a detection score below
     * {@link DetectionActionGenerator#MIN_TASK_CONFIDENCE_PERCENT}% asks again before saving.
     *
     * @param silentIfEmpty when true, do nothing if no tasks would be generated
     *                      (fresh Detection Results). When false, toast why it cannot add.
     */
    public static void offer(@NonNull Activity activity,
                             @NonNull String programId,
                             @NonNull String imageUri,
                             @NonNull Map<String, String> results,
                             @Nullable String accuracy,
                             @Nullable String customMessage,
                             boolean silentIfEmpty,
                             @Nullable DecisionListener listener) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || TextUtils.isEmpty(programId) || TextUtils.isEmpty(imageUri)) {
            if (!silentIfEmpty) {
                Toast.makeText(activity, "Sign in and link a work program to add tasks.",
                        Toast.LENGTH_SHORT).show();
            }
            return;
        }

        String scanDate = resolveScanDate(activity, imageUri);
        List<DetectionActionEntity> preview = DetectionActionGenerator.buildFromDetectionResults(
                user.getUid(), programId, imageUri, results, scanDate);
        if (preview.isEmpty()) {
            if (!silentIfEmpty) {
                Toast.makeText(activity, "No follow-up tasks to add for this scan result.",
                        Toast.LENGTH_SHORT).show();
            }
            notifyDecision(listener);
            return;
        }

        if (shouldHideAddButton(activity, user.getUid(), programId, imageUri)) {
            if (!silentIfEmpty) {
                Toast.makeText(activity, "Follow-up tasks for this scan are already in Daily Tasks.",
                        Toast.LENGTH_SHORT).show();
            }
            notifyDecision(listener);
            return;
        }

        String title = results.get("title");
        String message = !TextUtils.isEmpty(customMessage)
                ? customMessage
                : "Add follow-up treatment/care tasks for \""
                + (!TextUtils.isEmpty(title) ? title : "this scan")
                + "\" to Daily Tasks?";

        new AlertDialog.Builder(activity)
                .setTitle("Add to work program?")
                .setMessage(message)
                .setPositiveButton("Yes", (d, which) ->
                        confirmLowConfidenceThenSave(activity, user.getUid(), programId, imageUri,
                                results, accuracy, scanDate, listener))
                .setNegativeButton("No", (d, which) -> notifyDecision(listener))
                .setOnCancelListener(d -> notifyDecision(listener))
                .show();
    }

    private static void confirmLowConfidenceThenSave(@NonNull Activity activity,
                                                     @NonNull String userId,
                                                     @NonNull String programId,
                                                     @NonNull String imageUri,
                                                     @NonNull Map<String, String> results,
                                                     @Nullable String accuracy,
                                                     @NonNull String scanDate,
                                                     @Nullable DecisionListener listener) {
        if (DetectionActionGenerator.isHighConfidence(accuracy)) {
            beginAcceptedSave(activity, userId, programId, imageUri, results, scanDate, listener);
            return;
        }
        float pct = DetectionActionGenerator.parseConfidencePercent(accuracy);
        // One decimal, so a score like 69.6% is not shown as "70%" next to "below 70%".
        String pctLabel = String.format(Locale.US, "%.1f%%", pct);
        new AlertDialog.Builder(activity)
                .setTitle("Low detection score")
                .setMessage("The detection score is " + pctLabel
                        + " (below "
                        + String.format(Locale.US, "%.0f%%",
                        DetectionActionGenerator.MIN_TASK_CONFIDENCE_PERCENT)
                        + "). Are you sure you want to add these tasks to the work program?")
                .setPositiveButton("Add anyway", (d, which) ->
                        beginAcceptedSave(activity, userId, programId, imageUri, results,
                                scanDate, listener))
                .setNegativeButton("Cancel", (d, which) -> notifyDecision(listener))
                .setOnCancelListener(d -> notifyDecision(listener))
                .show();
    }

    /** Mark accepted first (hide add button), then save async; clear mark if save fails. */
    private static void beginAcceptedSave(@NonNull Activity activity,
                                          @NonNull String userId,
                                          @NonNull String programId,
                                          @NonNull String imageUri,
                                          @NonNull Map<String, String> results,
                                          @NonNull String scanDate,
                                          @Nullable DecisionListener listener) {
        markAccepted(activity, userId, programId, imageUri);
        notifyDecision(listener);
        saveAsync(activity, userId, programId, imageUri, results, scanDate);
    }

    private static void saveAsync(@NonNull Activity activity,
                                  @NonNull String userId,
                                  @NonNull String programId,
                                  @NonNull String imageUri,
                                  @NonNull Map<String, String> results,
                                  @NonNull String scanDate) {
        final Context appContext = activity.getApplicationContext();
        new Thread(() -> {
            List<DetectionActionEntity> actions =
                    DetectionActionGenerator.buildFromDetectionResults(
                            userId, programId, imageUri, results, scanDate);
            if (actions.isEmpty()) {
                clearAccepted(appContext, userId, programId, imageUri);
                activity.runOnUiThread(() -> Toast.makeText(activity,
                        "No follow-up tasks to add for this result.",
                        Toast.LENGTH_SHORT).show());
                return;
            }
            int saved;
            try {
                saved = LocalDataManager.getInstance(appContext).saveDetectionActionsSync(actions);
            } catch (Exception e) {
                clearAccepted(appContext, userId, programId, imageUri);
                activity.runOnUiThread(() -> Toast.makeText(activity,
                        "Could not add follow-up tasks. Please try again.",
                        Toast.LENGTH_LONG).show());
                return;
            }
            if (saved <= 0 && !alreadyHasActions(appContext, userId, programId, imageUri)) {
                clearAccepted(appContext, userId, programId, imageUri);
                activity.runOnUiThread(() -> Toast.makeText(activity,
                        "Could not add follow-up tasks. Please try again.",
                        Toast.LENGTH_LONG).show());
                return;
            }
            final int count = saved > 0 ? saved : actions.size();
            activity.runOnUiThread(() -> Toast.makeText(activity,
                    count + " treatment/follow-up task(s) added to Daily Tasks for " + scanDate,
                    Toast.LENGTH_LONG).show());
        }, "save-follow-up-tasks").start();
    }

    private static SharedPreferences prefs(@NonNull Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS_ACCEPTED, Context.MODE_PRIVATE);
    }

    private static String acceptedKey(@NonNull String userId,
                                      @NonNull String programId,
                                      @NonNull String imageUri) {
        return userId + "|" + programId + "|" + DetectionActionGenerator.toDetectionKey(imageUri);
    }

    private static void notifyDecision(@Nullable DecisionListener listener) {
        if (listener != null) listener.onDecisionMade();
    }
}
