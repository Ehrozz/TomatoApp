package com.android.tomatoapp.core.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.activity.OnBackPressedCallback;
import android.content.res.ColorStateList;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.android.tomatoapp.R;
import com.android.tomatoapp.analytics.ui.AnalyticsActivity;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.android.tomatoapp.settings.ui.SettingsActivity;
import com.android.tomatoapp.workprogram.ui.WorkProgramSelection;
import com.android.tomatoapp.workprogram.ui.Workprogram;
import com.android.tomatoapp.task.ui.DailyTask;
import com.android.tomatoapp.monitoring.ui.PlantMonitoringActivity;
import com.android.tomatoapp.detection.ui.CameraInterface;
import com.android.tomatoapp.detection.ui.DetectionTypeDialog;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

/**
 * Base activity that provides Bottom Navigation functionality.
 * Activities should extend this class and call setupBottomNavigation() in onCreate().
 */
public abstract class BaseBottomNavActivity extends AppCompatActivity {

    protected BottomNavigationView bottomNavigationView;
    private boolean wasOffline = false;
    /** True while syncing the selected tab in code — must not run navigation callbacks. */
    private boolean suppressBottomNavCallback = false;

    @Override
    public void setContentView(int layoutResID) {
        setContentView(getLayoutInflater().inflate(layoutResID, null, false));
    }

    @Override
    public void setContentView(View view) {
        if (view.findViewById(R.id.bottom_navigation) != null) {
            super.setContentView(view);
        } else {
            LinearLayout screen = new LinearLayout(this);
            screen.setOrientation(LinearLayout.VERTICAL);

            view.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    0,
                    1f
            ));
            screen.addView(view);

            BottomNavigationView navigation = new BottomNavigationView(this);
            navigation.setId(R.id.bottom_navigation);
            navigation.inflateMenu(R.menu.menu_bottom_nav);
            navigation.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            ));
            screen.addView(navigation);
            super.setContentView(screen);
        }

        setupBottomNavigation();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Check initial connectivity state
        wasOffline = !LocalDataManager.isOnline(this);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (BaseBottomNavActivity.this instanceof MainActivity) {
                    // Home root: leave the app (standard system behavior).
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                    return;
                }
                if (isBottomNavHub()) {
                    // Bottom-nav modules always return to Home.
                    NavigationHelper.openMainClearTop(BaseBottomNavActivity.this);
                    return;
                }
                if (isTaskRoot()) {
                    // Opened alone (e.g. notification / deep link): land on Main.
                    NavigationHelper.openMainClearTop(BaseBottomNavActivity.this);
                    return;
                }
                // Nested screens (tasks, details, etc.) pop to their parent.
                setEnabled(false);
                getOnBackPressedDispatcher().onBackPressed();
            }
        });
    }

    /** True for screens that are direct bottom-navigation destinations. */
    private boolean isBottomNavHub() {
        // Plant Monitoring opens Camera nested in the work-program stack; back must pop,
        // not jump Home. Bottom-nav Scan and IPM disease scan still treat Camera as a hub.
        if (this instanceof CameraInterface
                && getIntent().getBooleanExtra(CameraInterface.EXTRA_FROM_PLANT_MONITORING, false)) {
            return false;
        }
        return this instanceof AnalyticsActivity
                || this instanceof WorkProgramSelection
                || this instanceof SettingsActivity
                || this instanceof CameraInterface;
    }

    @Override
    protected void onResume() {
        super.onResume();

        // Check if we just came back online
        boolean isOnline = LocalDataManager.isOnline(this);
        if (wasOffline && isOnline) {
            // We just came back online, sync local data to Firebase
            FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
            if (currentUser != null) {
                LocalDataManager.getInstance(this).processSyncQueue(this, currentUser.getUid());
            }
        }
        wasOffline = !isOnline;

        // Ensure the correct item is selected in bottom nav
        updateBottomNavSelection();
    }

    protected void setupBottomNavigation() {
        bottomNavigationView = findViewById(R.id.bottom_navigation);
        if (bottomNavigationView == null) return;

        // Force a consistent appearance across light/dark mode and device skins.
        bottomNavigationView.setBackgroundColor(ContextCompat.getColor(this, R.color.surface));
        bottomNavigationView.setItemBackgroundResource(android.R.color.transparent);

        ColorStateList navTint = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.text));
        bottomNavigationView.setItemIconTintList(navTint);
        bottomNavigationView.setItemTextColor(navTint);

        // Ensure all labels and icons are visible at all times
        bottomNavigationView.setLabelVisibilityMode(com.google.android.material.navigation.NavigationBarView.LABEL_VISIBILITY_LABELED);

        bottomNavigationView.setOnItemSelectedListener(item -> {
            if (suppressBottomNavCallback) {
                return true;
            }
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                if (!(this instanceof MainActivity)) {
                    NavigationHelper.openHub(this, MainActivity.class);
                }
                return true;
            } else if (itemId == R.id.nav_scan) {
                if (!(this instanceof CameraInterface)) {
                    openScanWithOptionalTutorial();
                }
                return true;
            } else if (itemId == R.id.nav_analytics) {
                if (!(this instanceof AnalyticsActivity)) {
                    NavigationHelper.openHub(this, AnalyticsActivity.class);
                }
                return true;
            } else if (itemId == R.id.nav_workprogram) {
                // Calendar / nested WP screens → selection hub; already on selection → no-op.
                if (!(this instanceof WorkProgramSelection)) {
                    NavigationHelper.openHub(this, WorkProgramSelection.class);
                }
                return true;
            } else if (itemId == R.id.nav_settings) {
                if (!(this instanceof SettingsActivity)) {
                    NavigationHelper.openHub(this, SettingsActivity.class);
                }
                return true;
            }
            return false;
        });
    }

    /** Opens the detection-type dialog; Scan tips appear after the dialog is shown. */
    protected void openScanWithOptionalTutorial() {
        showDetectionTypeDialog();
    }

    private void showDetectionTypeDialog() {
        DetectionTypeDialog dialog = new DetectionTypeDialog(this, detectionType -> {
            Intent extras = new Intent();
            extras.putExtra(CameraInterface.EXTRA_DETECTION_TYPE, detectionType.name());
            NavigationHelper.openHub(this, CameraInterface.class, extras);
        });
        dialog.show();
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }

    private android.widget.Toast singleToast;
    protected void showSingleToast(CharSequence msg, int length) {
        if (singleToast != null) singleToast.cancel();
        singleToast = android.widget.Toast.makeText(this, msg, length);
        singleToast.show();
    }

    private void updateBottomNavSelection() {
        if (bottomNavigationView == null) return;

        int selectedId;
        if (this instanceof MainActivity) {
            selectedId = R.id.nav_home;
        } else if (this instanceof CameraInterface) {
            selectedId = R.id.nav_scan;
        } else if (this instanceof AnalyticsActivity) {
            selectedId = R.id.nav_analytics;
        } else if (this instanceof WorkProgramSelection
                || this instanceof Workprogram
                || this instanceof DailyTask
                || this instanceof PlantMonitoringActivity) {
            selectedId = R.id.nav_workprogram;
        } else if (this instanceof SettingsActivity) {
            selectedId = R.id.nav_settings;
        } else {
            return;
        }

        // setSelectedItemId fires the listener; suppress so resume highlighting
        // does not reopen WorkProgramSelection (or other hubs) over nested screens.
        suppressBottomNavCallback = true;
        try {
            bottomNavigationView.setSelectedItemId(selectedId);
        } finally {
            suppressBottomNavCallback = false;
        }
    }
}
