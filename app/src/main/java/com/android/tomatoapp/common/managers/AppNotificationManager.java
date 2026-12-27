package com.android.tomatoapp.common.managers;

import android.content.Context;
import android.content.SharedPreferences;

import com.android.tomatoapp.notifications.NotificationPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class AppNotificationManager {
    private static final String PREF_NAME = "notifications";
    private static final String KEY_NOTIFICATIONS = "notifications";
    private static final int MAX_NOTIFICATIONS = 100;
    
    public static class AppNotification {
        public String id;
        public String title;
        public String message;
        public long timestamp;
        public String type; // "detection", "work_program", "expense", etc.
        public String targetActivity; // Activity class name to navigate to
        public String extraData; // JSON string with extra data for navigation
        
        public AppNotification() {
            this.id = java.util.UUID.randomUUID().toString();
            this.timestamp = System.currentTimeMillis();
        }
        
        public AppNotification(String title, String message, String type, String targetActivity, String extraData) {
            this();
            this.title = title;
            this.message = message;
            this.type = type;
            this.targetActivity = targetActivity;
            this.extraData = extraData;
        }
        
        public JSONObject toJson() throws JSONException {
            JSONObject json = new JSONObject();
            json.put("id", id);
            json.put("title", title);
            json.put("message", message);
            json.put("timestamp", timestamp);
            json.put("type", type);
            json.put("targetActivity", targetActivity);
            json.put("extraData", extraData != null ? extraData : "");
            return json;
        }
        
        public static AppNotification fromJson(JSONObject json) throws JSONException {
            AppNotification notification = new AppNotification();
            notification.id = json.optString("id", String.valueOf(System.currentTimeMillis()));
            notification.title = json.optString("title", "");
            notification.message = json.optString("message", "");
            notification.timestamp = json.optLong("timestamp", System.currentTimeMillis());
            notification.type = json.optString("type", "");
            notification.targetActivity = json.optString("targetActivity", "");
            notification.extraData = json.optString("extraData", "");
            return notification;
        }
    }
    
    /**
     * Add a new notification with simple, user-friendly messages
     */
    public static void addNotification(Context context, AppNotification notification) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String notificationsJson = prefs.getString(KEY_NOTIFICATIONS, "[]");
        
        try {
            JSONArray notificationsArray = new JSONArray(notificationsJson);
            notificationsArray.put(notification.toJson());

            // Keep only the latest 100 notifications
            while (notificationsArray.length() > MAX_NOTIFICATIONS) {
                notificationsArray.remove(0);
            }

            prefs.edit().putString(KEY_NOTIFICATIONS, notificationsArray.toString()).apply();
        } catch (JSONException e) {
            e.printStackTrace();
        }
    }
    
    /**
     * Helper method to create simple notification messages
     */
    public static void addSimpleNotification(Context context, String title, String message, String targetActivity, String extraData) {
        AppNotification notification = new AppNotification(title, message, "general", targetActivity, extraData);
        addNotification(context, notification);
    }
    
    /**
     * Create notification for disease detection
     */
    public static void addDetectionNotification(Context context, String diseaseName, String programId) {
        addDetectionNotification(context, diseaseName, programId, null, null, 0, null);
    }

    public static void addDetectionNotification(Context context,
                                                String diseaseName,
                                                String programId,
                                                String imageUri,
                                                String cultivar,
                                                int phase,
                                                java.util.Map<String, String> detectionResults) {
        if (!NotificationPreferences.areMonitoringNotificationsEnabled(context)) return;

        boolean healthy = diseaseName != null
                && diseaseName.toLowerCase(java.util.Locale.US).contains("healthy");
        String title = healthy ? "Scan result" : "Disease Detected";
        String crop = cultivar != null && !cultivar.isEmpty() ? cultivar : "your plants";
        String message = healthy
                ? "Scan found " + diseaseName + " on " + crop + ". Tap to view details."
                : "Found " + diseaseName + " on " + crop + ". Tap to view details.";
        // The scan writes its own wording (pest, disorder, unconfirmed...). "Disease Detected" is
        // only the fallback, so a pest or an unconfirmed fruit is not called a disease.
        String customTitle = detectionResults != null ? detectionResults.get("notificationTitle") : null;
        String customMessage = detectionResults != null ? detectionResults.get("notificationMessage") : null;
        if (customTitle != null && !customTitle.trim().isEmpty()) title = customTitle.trim();
        if (customMessage != null && !customMessage.trim().isEmpty()) {
            message = customMessage.trim() + " Tap to view details.";
        }
        String extraData = com.android.tomatoapp.notifications.NotificationNavigation
                .detectionExtraData(imageUri, programId, diseaseName, cultivar, phase, detectionResults)
                .toString();
        AppNotification notification = new AppNotification(
                title,
                message,
                com.android.tomatoapp.notifications.NotificationNavigation.TYPE_DETECTION,
                com.android.tomatoapp.detection.ui.DetectionResults.class.getName(),
                extraData);
        addNotification(context, notification);
    }
    
    /**
     * Create notification for work program tasks
     */
    public static void addTaskNotification(Context context, String cultivar, String date, String programId) {
        if (!NotificationPreferences.areTaskNotificationsEnabled(context)) return;

        com.android.tomatoapp.workprogram.data.WorkProgramEntity program = null;
        try {
            if (programId != null && !programId.isEmpty()) {
                program = com.android.tomatoapp.core.network.LocalDataManager
                        .getInstance(context).getWorkProgramById(programId);
            }
            if (program == null) {
                program = com.android.tomatoapp.notifications.NotificationNavigation
                        .resolvePreferredProgram(context);
            }
        } catch (Exception ignored) {
        }

        String crop = cultivar != null && !cultivar.isEmpty()
                ? cultivar
                : (program != null ? program.cultivarName : "your crop");
        String title = "Daily Tasks Ready";
        String message = "Tasks for " + crop + " on " + formatDate(date) + ". Tap to view.";
        String extraData = com.android.tomatoapp.notifications.NotificationNavigation
                .programExtraData(program, date)
                .toString();
        if (program == null && programId != null) {
            try {
                org.json.JSONObject json = new org.json.JSONObject(extraData);
                json.put("programId", programId);
                if (cultivar != null) json.put("cultivar", cultivar);
                if (date != null) json.put("date", date);
                extraData = json.toString();
            } catch (Exception ignored) {
            }
        }
        AppNotification notification = new AppNotification(
                title,
                message,
                com.android.tomatoapp.notifications.NotificationNavigation.TYPE_WORK_PROGRAM,
                com.android.tomatoapp.task.ui.DailyTask.class.getName(),
                extraData);
        addNotification(context, notification);
    }
    
    /**
     * Create notification for expense reminders
     */
    public static void addExpenseNotification(Context context, String programId, String cultivar) {
        if (!NotificationPreferences.areTaskNotificationsEnabled(context)) return;

        com.android.tomatoapp.workprogram.data.WorkProgramEntity program = null;
        try {
            if (programId != null && !programId.isEmpty()) {
                program = com.android.tomatoapp.core.network.LocalDataManager
                        .getInstance(context).getWorkProgramById(programId);
            }
            if (program == null) {
                program = com.android.tomatoapp.notifications.NotificationNavigation
                        .resolvePreferredProgram(context);
            }
        } catch (Exception ignored) {
        }

        String crop = cultivar != null && !cultivar.isEmpty()
                ? cultivar
                : (program != null ? program.cultivarName : "your crop");
        String title = "Expense Reminder";
        String message = "Don't forget to log expenses for " + crop + ". Tap to add.";
        String extraData = com.android.tomatoapp.notifications.NotificationNavigation
                .programExtraData(program, com.android.tomatoapp.common.utils.AppClock.today(context).toString())
                .toString();
        AppNotification notification = new AppNotification(
                title,
                message,
                com.android.tomatoapp.notifications.NotificationNavigation.TYPE_EXPENSE,
                com.android.tomatoapp.financial.ui.DailyExpensesActivity.class.getName(),
                extraData);
        addNotification(context, notification);
    }
    
    /**
     * Format date for display (simple format)
     */
    private static String formatDate(String dateStr) {
        if (dateStr == null || dateStr.isEmpty()) {
            return "today";
        }
        try {
            // If date is in yyyy-MM-dd format, convert to readable format
            if (dateStr.length() >= 10) {
                String[] parts = dateStr.substring(0, 10).split("-");
                if (parts.length == 3) {
                    int month = Integer.parseInt(parts[1]);
                    int day = Integer.parseInt(parts[2]);
                    String[] monthNames = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", 
                                           "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
                    if (month >= 1 && month <= 12) {
                        return monthNames[month - 1] + " " + day;
                    }
                }
            }
            return dateStr;
        } catch (Exception e) {
            return dateStr;
        }
    }
    
    /**
     * Get all notifications
     */
    public static List<AppNotification> getNotifications(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String notificationsJson = prefs.getString(KEY_NOTIFICATIONS, "[]");
        List<AppNotification> notifications = new ArrayList<>();
        
        try {
            JSONArray notificationsArray = new JSONArray(notificationsJson);
            for (int i = 0; i < notificationsArray.length(); i++) {
                JSONObject json = notificationsArray.getJSONObject(i);
                notifications.add(AppNotification.fromJson(json));
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }
        
        return notifications;
    }
    
    /**
     * Remove a notification by ID
     */
    public static void removeNotification(Context context, String notificationId) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String notificationsJson = prefs.getString(KEY_NOTIFICATIONS, "[]");
        
        try {
            JSONArray notificationsArray = new JSONArray(notificationsJson);
            JSONArray newArray = new JSONArray();
            
            for (int i = 0; i < notificationsArray.length(); i++) {
                JSONObject json = notificationsArray.getJSONObject(i);
                if (!json.optString("id", "").equals(notificationId)) {
                    newArray.put(json);
                }
            }
            
            prefs.edit().putString(KEY_NOTIFICATIONS, newArray.toString()).apply();
        } catch (JSONException e) {
            e.printStackTrace();
        }
    }
    
    /**
     * Clear all notifications
     */
    public static void clearAllNotifications(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_NOTIFICATIONS, "[]").apply();
    }
    
    /**
     * Get notification count
     */
    public static int getNotificationCount(Context context) {
        return getNotifications(context).size();
    }
    
    /**
     * Check if there are unread notifications
     */
    public static boolean hasNotifications(Context context) {
        return getNotificationCount(context) > 0;
    }
}
