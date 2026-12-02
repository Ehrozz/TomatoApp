package com.android.tomatoapp.core.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.core.app.TaskStackBuilder;

import com.android.tomatoapp.auth.ui.Login;

/**
 * Shared navigation helpers so hub screens, auth, and notifications
 * use consistent back-stack behavior.
 */
public final class NavigationHelper {

    private NavigationHelper() {
    }

    /** Open Main as the sole task root (after login/register). */
    public static void openMainClearingTask(@NonNull Activity from) {
        Intent intent = new Intent(from, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        from.startActivity(intent);
        from.finish();
    }

    /** Open Login as the sole task root (logout / session expired). */
    public static void openLoginClearingTask(@NonNull Activity from) {
        Intent intent = new Intent(from, Login.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        from.startActivity(intent);
        from.finish();
    }

    /**
     * Open a bottom-nav hub with Main always underneath.
     * Back from the hub returns to Home, never to a previous module.
     */
    public static void openHub(@NonNull Activity from, @NonNull Class<? extends Activity> hubClass) {
        openHub(from, hubClass, null);
    }

    /**
     * Open a bottom-nav hub with optional extras, always stacked on Main.
     */
    public static void openHub(@NonNull Activity from,
                               @NonNull Class<? extends Activity> hubClass,
                               Intent extrasSource) {
        if (hubClass.equals(from.getClass()) && extrasSource == null) {
            return;
        }

        if (MainActivity.class.equals(hubClass)) {
            openMainClearTop(from);
            return;
        }

        Intent main = new Intent(from, MainActivity.class);
        main.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP
                | Intent.FLAG_ACTIVITY_NO_ANIMATION);

        Intent hub = new Intent(from, hubClass);
        if (extrasSource != null && extrasSource.getExtras() != null) {
            hub.putExtras(extrasSource.getExtras());
        }

        // Rebuild as Main -> Hub so back always lands on Home.
        from.startActivities(new Intent[]{main, hub});
        if (!(from instanceof MainActivity)) {
            from.finish();
        }
    }

    /** Return to Main, clearing anything above it. */
    public static void openMainClearTop(@NonNull Activity from) {
        Intent intent = new Intent(from, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        from.startActivity(intent);
        if (!(from instanceof MainActivity)) {
            from.finish();
        }
    }

    /**
     * Pending-intent stack for notification taps: Main under the target
     * so back never exits the app into a blank task.
     */
    public static TaskStackBuilder stackWithMain(@NonNull Context context, @NonNull Intent targetIntent) {
        TaskStackBuilder stack = TaskStackBuilder.create(context);
        if (targetIntent.getComponent() == null
                || !MainActivity.class.getName().equals(targetIntent.getComponent().getClassName())) {
            Intent main = new Intent(context, MainActivity.class);
            main.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            stack.addNextIntent(main);
        }
        stack.addNextIntent(targetIntent);
        return stack;
    }
}
