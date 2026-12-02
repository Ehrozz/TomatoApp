package com.android.tomatoapp.common.managers;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import com.android.tomatoapp.common.ui.tutorial.HomeSpotlightTutorial;
import com.android.tomatoapp.core.ui.MainActivity;


/**
 * Manages Home spotlight tour and first-visit module tips.
 */
public class TutorialManager {

    public enum Module {
        WORK_PROGRAMS("work_programs"),
        DAILY_TASKS("daily_tasks"),
        SCAN("scan"),
        FINANCE("finance"),
        ANALYTICS("analytics");

        public final String key;

        Module(String key) {
            this.key = key;
        }
    }
    
    private static final String PREFS_NAME = "TutorialPrefs";
    private static final String KEY_TUTORIAL_COMPLETED = "tutorial_completed";
    private static final String KEY_TUTORIAL_VERSION = "tutorial_version";
    private static final String KEY_MODULE_TIP = "module_tip_";
    /** Home Medium spotlight tour version. */
    private static final int CURRENT_TUTORIAL_VERSION = 2;
    
    public static boolean shouldShowTutorial(Context context, String userId) {
        if (userId == null || userId.isEmpty()) {
            return false;
        }
        
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String completedKey = KEY_TUTORIAL_COMPLETED + "_" + userId;
        String versionKey = KEY_TUTORIAL_VERSION + "_" + userId;
        
        boolean completed = prefs.getBoolean(completedKey, false);
        int version = prefs.getInt(versionKey, 0);
        
        if (version < CURRENT_TUTORIAL_VERSION) {
            return true;
        }
        
        return !completed;
    }
    
    public static boolean isTutorialCompleted(Context context, String userId) {
        if (userId == null || userId.isEmpty()) {
            return false;
        }
        
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String completedKey = KEY_TUTORIAL_COMPLETED + "_" + userId;
        String versionKey = KEY_TUTORIAL_VERSION + "_" + userId;
        
        boolean completed = prefs.getBoolean(completedKey, false);
        int version = prefs.getInt(versionKey, 0);
        
        return completed && version >= CURRENT_TUTORIAL_VERSION;
    }

    public static boolean shouldShowModuleTip(Context context, String userId, @NonNull Module module) {
        if (context == null || userId == null || userId.isEmpty()) {
            return false;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return !prefs.getBoolean(moduleTipKey(userId, module), false);
    }

    public static void markModuleTipSeen(Context context, String userId, @NonNull Module module) {
        if (context == null || userId == null || userId.isEmpty()) {
            return;
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(moduleTipKey(userId, module), true)
                .apply();
    }

    public static void resetModuleTips(Context context, String userId) {
        if (context == null || userId == null || userId.isEmpty()) {
            return;
        }
        SharedPreferences.Editor editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit();
        for (Module module : Module.values()) {
            editor.remove(moduleTipKey(userId, module));
        }
        editor.apply();
    }
    
    /**
     * Start the Home spotlight tutorial.
     * If not already on Main, navigates there first.
     */
    public static void startTutorial(Context context, String userId) {
        if (context == null || userId == null || userId.isEmpty()) {
            return;
        }

        if (context instanceof MainActivity) {
            new HomeSpotlightTutorial((MainActivity) context, userId).start();
            return;
        }

        Intent intent = new Intent(context, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra(HomeSpotlightTutorial.EXTRA_START_TUTORIAL, true);
        context.startActivity(intent);
    }
    
    public static void markTutorialCompleted(Context context, String userId) {
        if (userId == null || userId.isEmpty()) {
            return;
        }
        
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        
        String completedKey = KEY_TUTORIAL_COMPLETED + "_" + userId;
        String versionKey = KEY_TUTORIAL_VERSION + "_" + userId;
        
        editor.putBoolean(completedKey, true);
        editor.putInt(versionKey, CURRENT_TUTORIAL_VERSION);
        editor.apply();
    }
    
    /** Resets Home tour and all module first-visit tips. */
    public static void resetTutorial(Context context, String userId) {
        if (userId == null || userId.isEmpty()) {
            return;
        }
        
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        
        editor.remove(KEY_TUTORIAL_COMPLETED + "_" + userId);
        editor.remove(KEY_TUTORIAL_VERSION + "_" + userId);
        for (Module module : Module.values()) {
            editor.remove(moduleTipKey(userId, module));
        }
        editor.apply();
    }

    private static String moduleTipKey(String userId, Module module) {
        return KEY_MODULE_TIP + module.key + "_" + userId;
    }
}
