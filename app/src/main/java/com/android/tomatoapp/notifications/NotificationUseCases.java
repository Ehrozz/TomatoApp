package com.android.tomatoapp.notifications;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.text.TextUtils;
import android.util.Log;

import com.android.tomatoapp.common.managers.AppNotificationManager;

import java.util.Map;

/**
 * High-level helpers for specific notification scenarios.
 */
public final class NotificationUseCases {

    private static final String TAG = "NotificationUseCases";

    private NotificationUseCases() {
    }

    public static void notifyDiseaseDetection(Context context,
                                              String imageUri,
                                              Map<String, String> detectionResults,
                                              String cultivar,
                                              int phase) {
        notifyDiseaseDetection(context, imageUri, detectionResults, cultivar, phase, null);
    }

    public static void notifyDiseaseDetection(Context context,
                                              String imageUri,
                                              Map<String, String> detectionResults,
                                              String cultivar,
                                              int phase,
                                              String programId) {
        if (context == null) return;
        if (!NotificationPreferences.areMonitoringNotificationsEnabled(context)) {
            Log.d(TAG, "Skip disease notify: monitoring notifications disabled");
            return;
        }

        String diseaseName = detectionResults != null
                ? detectionResults.getOrDefault("title", "Detection")
                : "Detection";
        String resolvedProgramId = programId;
        if (TextUtils.isEmpty(resolvedProgramId) && detectionResults != null) {
            resolvedProgramId = detectionResults.get("programId");
        }
        if (TextUtils.isEmpty(resolvedProgramId)) {
            resolvedProgramId = "";
        }

        // In-app list must still update even when tray permission is missing.
        AppNotificationManager.addDetectionNotification(
                context,
                diseaseName,
                resolvedProgramId,
                imageUri,
                cultivar,
                phase,
                detectionResults
        );

        if (context instanceof Activity
                && !NotificationPermissionHelper.hasPermission(context)) {
            NotificationPermissionHelper.ensurePermission((Activity) context);
        }

        if (!NotificationHelper.canPostNotifications(context)) {
            Log.w(TAG, "Skip tray disease notify: notifications not allowed");
            return;
        }

        Intent target = NotificationNavigation.forDetection(
                context, imageUri, detectionResults, cultivar, phase);

        PendingIntent pi = com.android.tomatoapp.core.ui.NavigationHelper.stackWithMain(context, target)
                .getPendingIntent(
                        (int) (System.currentTimeMillis() & 0x7FFFFFFF),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );

        String customTitle = detectionResults != null ? detectionResults.get("notificationTitle") : null;
        String customMessage = detectionResults != null ? detectionResults.get("notificationMessage") : null;
        boolean healthy = diseaseName != null
                && diseaseName.toLowerCase(java.util.Locale.US).contains("healthy");
        String title = customTitle != null && !customTitle.isEmpty()
                ? customTitle
                : (healthy ? diseaseName : "Possible " + diseaseName);
        String crop = TextUtils.isEmpty(cultivar) ? "Tomato" : cultivar;
        String message = customMessage != null && !customMessage.isEmpty()
                ? customMessage
                : (phase > 0
                ? "Detected on " + crop + " (Phase " + phase + "). Tap for details."
                : "Detected on " + crop + ". Tap for details.");

        NotificationHelper.showNotification(
                context,
                NotificationChannels.CHANNEL_MONITORING,
                (int) (System.currentTimeMillis() & 0xFFFFFF),
                title,
                message,
                pi
        );
    }
}
