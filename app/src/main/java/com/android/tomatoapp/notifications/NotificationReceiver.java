package com.android.tomatoapp.notifications;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;

import com.android.tomatoapp.common.managers.AppNotificationManager;
import com.android.tomatoapp.common.utils.AppClock;
import com.android.tomatoapp.core.ui.MainActivity;
import com.android.tomatoapp.monitoring.ui.PlantMonitoringActivity;
import com.android.tomatoapp.settings.data.SettingsPreferences;
import com.android.tomatoapp.task.ui.DailyTask;
import com.android.tomatoapp.workprogram.data.WorkProgramEntity;
import com.android.tomatoapp.workprogram.ui.WorkProgramSelection;

import org.json.JSONObject;

import java.util.Calendar;

/**
 * Receives scheduled alarms and displays notifications.
 */
public class NotificationReceiver extends BroadcastReceiver {

    public static final String TYPE_TASK = "task";
    public static final String TYPE_MONITORING = "monitoring";
    public static final String TYPE_GENERAL = "general";

    @Override
    public void onReceive(Context context, Intent intent) {
        String type = intent.getStringExtra(NotificationScheduler.EXTRA_TYPE);
        if (!isTypeEnabled(context, type)) {
            return; // disabled: do not re-arm, chain ends
        }

        // Arm tomorrow's alarm first so the chain never breaks.
        NotificationScheduler.rescheduleNext(context, intent);

        String channelId = intent.getStringExtra(NotificationScheduler.EXTRA_CHANNEL_ID);
        String title = intent.getStringExtra(NotificationScheduler.EXTRA_TITLE);
        String message = intent.getStringExtra(NotificationScheduler.EXTRA_MESSAGE);
        boolean randomMessage = intent.getBooleanExtra(NotificationScheduler.EXTRA_RANDOM_MESSAGE, false);
        int notificationId = intent.getIntExtra(NotificationScheduler.EXTRA_NOTIFICATION_ID, (int) System.currentTimeMillis());

        if (randomMessage && TYPE_GENERAL.equals(type)) {
            message = GeneralUpdateScheduler.pickRandomTip(context);
        }

        ResolvedTarget resolved = resolveTarget(context, type, intent);

        // In-app list always gets the entry with real navigation extras.
        createInAppNotification(context, type, title, message, resolved);

        // Tray notification is skipped during quiet hours or without permission
        if (isQuietNow(context) || !NotificationHelper.canPostNotifications(context)) {
            return;
        }

        PendingIntent contentIntent = com.android.tomatoapp.core.ui.NavigationHelper
                .stackWithMain(context, resolved.intent)
                .getPendingIntent(
                        notificationId,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );
        NotificationHelper.showNotification(
                context, channelId, notificationId, title, message, contentIntent);
    }

    private void createInAppNotification(Context context,
                                         String type,
                                         String title,
                                         String message,
                                         ResolvedTarget resolved) {
        String mappedType = mapInAppType(type, resolved);
        AppNotificationManager.AppNotification notification =
                new AppNotificationManager.AppNotification(
                        title != null ? title : "TomatoApp",
                        message != null ? message : "",
                        mappedType,
                        resolved.targetClassName,
                        resolved.extraJson
                );
        AppNotificationManager.addNotification(context, notification);
    }

    private String mapInAppType(String alarmType, ResolvedTarget resolved) {
        if (TYPE_TASK.equals(alarmType)) {
            return NotificationNavigation.TYPE_WORK_PROGRAM;
        }
        if (TYPE_MONITORING.equals(alarmType)) {
            return NotificationNavigation.TYPE_MONITORING;
        }
        if (resolved.targetClassName != null
                && resolved.targetClassName.endsWith("DailyTask")) {
            return NotificationNavigation.TYPE_WORK_PROGRAM;
        }
        if (resolved.targetClassName != null
                && resolved.targetClassName.endsWith("PlantMonitoringActivity")) {
            return NotificationNavigation.TYPE_MONITORING;
        }
        return NotificationNavigation.TYPE_GENERAL;
    }

    private ResolvedTarget resolveTarget(Context context, String type, Intent alarmIntent) {
        String targetName = alarmIntent.getStringExtra(NotificationScheduler.EXTRA_TARGET_ACTIVITY);
        Bundle extras = alarmIntent.getBundleExtra(NotificationScheduler.EXTRA_TARGET_EXTRAS);
        WorkProgramEntity program = NotificationNavigation.resolvePreferredProgram(context);
        String today = AppClock.today(context).toString();

        if (TYPE_TASK.equals(type)) {
            Intent intent = NotificationNavigation.forDailyTasks(context, program);
            JSONObject json = NotificationNavigation.programExtraData(program, today);
            String className = intent.getComponent() != null
                    ? intent.getComponent().getClassName()
                    : DailyTask.class.getName();
            if (program == null) {
                className = WorkProgramSelection.class.getName();
            }
            return new ResolvedTarget(intent, className, json.toString());
        }

        if (TYPE_MONITORING.equals(type)) {
            String programId = extras != null
                    ? extras.getString(PlantMonitoringActivity.EXTRA_PROGRAM_ID) : null;
            String cultivar = extras != null
                    ? extras.getString(PlantMonitoringActivity.EXTRA_CULTIVAR) : null;
            int phase = extras != null
                    ? extras.getInt(PlantMonitoringActivity.EXTRA_PHASE, 1) : 1;
            Intent intent = NotificationNavigation.forMonitoring(context, programId, cultivar, phase);
            JSONObject json = new JSONObject();
            try {
                if (programId != null) json.put("programId", programId);
                else if (program != null) json.put("programId", program.id);
                if (cultivar != null) json.put("cultivar", cultivar);
                else if (program != null) json.put("cultivar", program.cultivarName);
                json.put("phase", String.valueOf(phase));
                json.put("detectionPhase", String.valueOf(phase));
            } catch (Exception ignored) {
            }
            String className = intent.getComponent() != null
                    ? intent.getComponent().getClassName()
                    : PlantMonitoringActivity.class.getName();
            return new ResolvedTarget(intent, className, json.toString());
        }

        // Morning / general reminders: open today's tasks when a program exists.
        if (TYPE_GENERAL.equals(type) && program != null
                && looksLikeTaskReminder(alarmIntent.getStringExtra(NotificationScheduler.EXTRA_TITLE),
                alarmIntent.getStringExtra(NotificationScheduler.EXTRA_MESSAGE))) {
            Intent intent = NotificationNavigation.forDailyTasks(context, program);
            return new ResolvedTarget(
                    intent,
                    DailyTask.class.getName(),
                    NotificationNavigation.programExtraData(program, today).toString());
        }

        Intent targetIntent;
        if (!TextUtils.isEmpty(targetName)) {
            try {
                targetIntent = new Intent(context, Class.forName(targetName));
            } catch (ClassNotFoundException e) {
                targetIntent = new Intent(context, MainActivity.class);
                targetName = MainActivity.class.getName();
            }
        } else {
            targetIntent = new Intent(context, MainActivity.class);
            targetName = MainActivity.class.getName();
        }
        if (extras != null) {
            targetIntent.putExtras(extras);
        }
        JSONObject json = new JSONObject();
        if (extras != null) {
            for (String key : extras.keySet()) {
                try {
                    json.put(key, String.valueOf(extras.get(key)));
                } catch (Exception ignored) {
                }
            }
        }
        return new ResolvedTarget(targetIntent,
                targetName != null ? targetName : MainActivity.class.getName(),
                json.toString());
    }

    private boolean looksLikeTaskReminder(String title, String message) {
        String blob = ((title != null ? title : "") + " " + (message != null ? message : ""))
                .toLowerCase(java.util.Locale.US);
        return blob.contains("task")
                || blob.contains("farming")
                || blob.contains("check-in")
                || blob.contains("log");
    }

    private boolean isQuietNow(Context context) {
        if (!SettingsPreferences.isQuietHoursEnabled(context)) return false;
        Calendar now = Calendar.getInstance();
        int cur = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int start = SettingsPreferences.getQuietHoursStartHour(context) * 60
                + SettingsPreferences.getQuietHoursStartMinute(context);
        int end = SettingsPreferences.getQuietHoursEndHour(context) * 60
                + SettingsPreferences.getQuietHoursEndMinute(context);
        if (start == end) return false;
        return start < end ? (cur >= start && cur < end) : (cur >= start || cur < end);
    }

    private boolean isTypeEnabled(Context context, String type) {
        if (TYPE_TASK.equals(type)) {
            return NotificationPreferences.areTaskNotificationsEnabled(context);
        } else if (TYPE_MONITORING.equals(type)) {
            return NotificationPreferences.areMonitoringNotificationsEnabled(context);
        } else if (TYPE_GENERAL.equals(type)) {
            return NotificationPreferences.areGeneralNotificationsEnabled(context);
        }
        return true;
    }

    private static final class ResolvedTarget {
        final Intent intent;
        final String targetClassName;
        final String extraJson;

        ResolvedTarget(Intent intent, String targetClassName, String extraJson) {
            this.intent = intent;
            this.targetClassName = targetClassName;
            this.extraJson = extraJson != null ? extraJson : "{}";
        }
    }
}
