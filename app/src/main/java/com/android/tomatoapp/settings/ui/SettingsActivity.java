package com.android.tomatoapp.settings.ui;

import android.app.TimePickerDialog;
import android.os.Bundle;
import com.google.firebase.auth.FirebaseAuth;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import com.android.tomatoapp.R;
import com.android.tomatoapp.common.managers.TutorialManager;
import com.android.tomatoapp.common.ui.dialogs.TermsDialog;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.android.tomatoapp.core.ui.BaseBottomNavActivity;
import com.android.tomatoapp.notifications.GeneralUpdateScheduler;
import com.android.tomatoapp.notifications.NotificationHelper;
import com.android.tomatoapp.notifications.NotificationPermissionHelper;
import com.android.tomatoapp.notifications.NotificationPreferences;
import com.android.tomatoapp.notifications.MorningRemindersScheduler;
import com.android.tomatoapp.settings.data.SettingsPreferences;
import com.android.tomatoapp.notifications.NotificationScheduleManager;
import com.android.tomatoapp.notifications.TaskNotificationScheduler;

/**
 * Activity for managing app settings and preferences.
 */
public class SettingsActivity extends BaseBottomNavActivity {

    private TextInputEditText editTextTheme;
    private TextInputEditText editTextWeatherUnit;
    private TextInputEditText editTextDateFormat;
    
    private TextInputLayout layoutTheme;
    private TextInputLayout layoutWeatherUnit;
    private TextInputLayout layoutDateFormat;
    
    private MaterialSwitch switchTaskNotifications;
    private MaterialSwitch switchMonitoringNotifications;
    private MaterialSwitch switchGeneralNotifications;
    private MaterialSwitch switchQuietHours;
    
    private TextInputEditText editTextNotificationSound;
    private TextInputEditText editTextNotificationTime;
    private TextInputEditText editTextQuietHoursStart;
    private TextInputEditText editTextQuietHoursEnd;
    
    private TextInputLayout layoutNotificationSound;
    private TextInputLayout layoutNotificationTime;
    private TextInputLayout layoutQuietHoursStart;
    private TextInputLayout layoutQuietHoursEnd;
    
    private com.google.android.material.button.MaterialButton btnShowTutorial;
    private com.google.android.material.button.MaterialButton btnTermsAndConditions;
    private com.google.android.material.button.MaterialButton btnLogout;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        
        setupBottomNavigation();
        
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Settings");
        }
        
        initializeViews();
        loadSettings();
        setupClickListeners();
    }
    
    private void initializeViews() {
        editTextTheme = findViewById(R.id.editTextTheme);
        editTextWeatherUnit = findViewById(R.id.editTextWeatherUnit);
        editTextDateFormat = findViewById(R.id.editTextDateFormat);
        
        layoutTheme = findViewById(R.id.layoutTheme);
        layoutWeatherUnit = findViewById(R.id.layoutWeatherUnit);
        layoutDateFormat = findViewById(R.id.layoutDateFormat);
        
        switchTaskNotifications = findViewById(R.id.switchTaskNotifications);
        switchMonitoringNotifications = findViewById(R.id.switchMonitoringNotifications);
        switchGeneralNotifications = findViewById(R.id.switchGeneralNotifications);
        switchQuietHours = findViewById(R.id.switchQuietHours);
        
        editTextNotificationSound = findViewById(R.id.editTextNotificationSound);
        editTextNotificationTime = findViewById(R.id.editTextNotificationTime);
        editTextQuietHoursStart = findViewById(R.id.editTextQuietHoursStart);
        editTextQuietHoursEnd = findViewById(R.id.editTextQuietHoursEnd);
        
        layoutNotificationSound = findViewById(R.id.layoutNotificationSound);
        layoutNotificationTime = findViewById(R.id.layoutNotificationTime);
        layoutQuietHoursStart = findViewById(R.id.layoutQuietHoursStart);
        layoutQuietHoursEnd = findViewById(R.id.layoutQuietHoursEnd);
        
        btnShowTutorial = findViewById(R.id.btnShowTutorial);
        btnTermsAndConditions = findViewById(R.id.btnTermsAndConditions);
        btnLogout = findViewById(R.id.btnLogout);
    }
    
    private void loadSettings() {
        // Load Theme
        String theme = SettingsPreferences.getTheme(this);
        String themeDisplay = theme.equals(SettingsPreferences.THEME_LIGHT) ? "Light" :
                            theme.equals(SettingsPreferences.THEME_DARK) ? "Dark" : "System";
        editTextTheme.setText(themeDisplay);
        
        // Load Weather Unit
        String weatherUnit = SettingsPreferences.getWeatherUnit(this);
        editTextWeatherUnit.setText(weatherUnit.equals(SettingsPreferences.WEATHER_UNIT_CELSIUS) ? "Celsius" : "Fahrenheit");
        
        // Load Date Format
        String dateFormat = SettingsPreferences.getDateFormat(this);
        editTextDateFormat.setText(dateFormat);
        
        // Load Notification Settings
        setupNotificationPreferences();
        
        // Load Advanced Settings
        loadAdvancedSettings();
    }
    
    private void loadAdvancedSettings() {
        // Load Notification Sound
        String sound = SettingsPreferences.getNotificationSound(this);
        editTextNotificationSound.setText(sound);
        
        // Load Notification Time
        int hour = SettingsPreferences.getNotificationHour(this);
        int minute = SettingsPreferences.getNotificationMinute(this);
        String timeStr = String.format("%02d:%02d", hour, minute);
        editTextNotificationTime.setText(timeStr);
        
        // Load Quiet Hours
        boolean quietHoursEnabled = SettingsPreferences.isQuietHoursEnabled(this);
        switchQuietHours.setChecked(quietHoursEnabled);
        updateQuietHoursVisibility(quietHoursEnabled);
        
        if (quietHoursEnabled) {
            int startHour = SettingsPreferences.getQuietHoursStartHour(this);
            int startMinute = SettingsPreferences.getQuietHoursStartMinute(this);
            int endHour = SettingsPreferences.getQuietHoursEndHour(this);
            int endMinute = SettingsPreferences.getQuietHoursEndMinute(this);
            
            editTextQuietHoursStart.setText(String.format("%02d:%02d", startHour, startMinute));
            editTextQuietHoursEnd.setText(String.format("%02d:%02d", endHour, endMinute));
        }
    }
    
    private void updateQuietHoursVisibility(boolean enabled) {
        int visibility = enabled ? View.VISIBLE : View.GONE;
        layoutQuietHoursStart.setVisibility(visibility);
        layoutQuietHoursEnd.setVisibility(visibility);
    }
    
    private void setupNotificationPreferences() {
        if (switchTaskNotifications != null) {
            switchTaskNotifications.setChecked(NotificationPreferences.areTaskNotificationsEnabled(this));
            switchTaskNotifications.setOnCheckedChangeListener((buttonView, isChecked) -> {
                NotificationPreferences.setTaskNotificationsEnabled(this, isChecked);
                backupSettings();
                if (isChecked) {
                    NotificationPermissionHelper.ensurePermission(this);
                    TaskNotificationScheduler.ensureTaskNotificationsScheduled(this);
                } else {
                    TaskNotificationScheduler.cancelTaskNotifications(this);
                }
            });
        }
        if (switchMonitoringNotifications != null) {
            switchMonitoringNotifications.setChecked(NotificationPreferences.areMonitoringNotificationsEnabled(this));
            switchMonitoringNotifications.setOnCheckedChangeListener((buttonView, isChecked) -> {
                NotificationPreferences.setMonitoringNotificationsEnabled(this, isChecked);
                backupSettings();
                if (isChecked) {
                    NotificationPermissionHelper.ensurePermission(this);
                }
            });
        }
        if (switchGeneralNotifications != null) {
            switchGeneralNotifications.setChecked(NotificationPreferences.areGeneralNotificationsEnabled(this));
            switchGeneralNotifications.setOnCheckedChangeListener((buttonView, isChecked) -> {
                NotificationPreferences.setGeneralNotificationsEnabled(this, isChecked);
                backupSettings();
                if (isChecked) {
                    NotificationPermissionHelper.ensurePermission(this);
                    GeneralUpdateScheduler.ensureDailyTipScheduled(this);
                    MorningRemindersScheduler.ensureMorningRemindersScheduled(this);
                } else {
                    GeneralUpdateScheduler.cancelDailyTip(this);
                    MorningRemindersScheduler.cancelMorningReminders(this);
                }
            });
        }
    }
    
    private void setupClickListeners() {
        // Theme selector
        editTextTheme.setOnClickListener(v -> showThemeDialog());
        
        // Weather Unit selector
        editTextWeatherUnit.setOnClickListener(v -> showWeatherUnitDialog());
        
        // Date Format selector
        editTextDateFormat.setOnClickListener(v -> showDateFormatDialog());
        
        // Notification Sound selector
        editTextNotificationSound.setOnClickListener(v -> showNotificationSoundDialog());
        
        // Notification Time selector
        editTextNotificationTime.setOnClickListener(v -> showNotificationTimeDialog());
        
        // Quiet Hours switch
        switchQuietHours.setOnCheckedChangeListener((buttonView, isChecked) -> {
            SettingsPreferences.setQuietHoursEnabled(this, isChecked);
            backupSettings();
            updateQuietHoursVisibility(isChecked);
        });
        
        // Quiet Hours time selectors
        editTextQuietHoursStart.setOnClickListener(v -> showQuietHoursStartDialog());
        editTextQuietHoursEnd.setOnClickListener(v -> showQuietHoursEndDialog());
        
        // Show Tutorial button
        if (btnShowTutorial != null) {
            btnShowTutorial.setOnClickListener(v -> {
                com.google.firebase.auth.FirebaseUser currentUser = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
                if (currentUser != null) {
                    // Reset tutorial to allow replay
                    TutorialManager.resetTutorial(this, currentUser.getUid());
                    TutorialManager.startTutorial(this, currentUser.getUid());
                } else {
                    android.widget.Toast.makeText(this, "Please log in to view tutorial", android.widget.Toast.LENGTH_SHORT).show();
                }
            });
        }
        
        if (btnTermsAndConditions != null) {
            btnTermsAndConditions.setOnClickListener(v ->
                    TermsDialog.showReadOnly(this));
        }

        btnLogout.setOnClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setTitle("Logout")
                    .setMessage("Are you sure you want to logout?")
                    .setPositiveButton("Logout", (dialog, which) -> {
                        FirebaseAuth.getInstance().signOut();
                        com.android.tomatoapp.core.ui.NavigationHelper.openLoginClearingTask(this);
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });
    }

    private void showThemeDialog() {
        String[] themes = {"Light", "Dark", "System"};
        String currentTheme = SettingsPreferences.getTheme(this);
        int selectedIndex = 0;
        if (currentTheme.equals(SettingsPreferences.THEME_DARK)) selectedIndex = 1;
        else if (currentTheme.equals(SettingsPreferences.THEME_SYSTEM)) selectedIndex = 2;
        
        new AlertDialog.Builder(this)
                .setTitle("Select Theme")
                .setSingleChoiceItems(themes, selectedIndex, (dialog, which) -> {
                    String selected;
                    if (which == 0) selected = SettingsPreferences.THEME_LIGHT;
                    else if (which == 1) selected = SettingsPreferences.THEME_DARK;
                    else selected = SettingsPreferences.THEME_SYSTEM;
                    
                    SettingsPreferences.setTheme(this, selected);
                    editTextTheme.setText(themes[which]);
                    backupSettings();
                    SettingsPreferences.applyNightMode(this);
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
    
    private void showWeatherUnitDialog() {
        String[] units = {"Celsius", "Fahrenheit"};
        String currentUnit = SettingsPreferences.getWeatherUnit(this);
        int selectedIndex = currentUnit.equals(SettingsPreferences.WEATHER_UNIT_CELSIUS) ? 0 : 1;
        
        new AlertDialog.Builder(this)
                .setTitle("Select Weather Unit")
                .setSingleChoiceItems(units, selectedIndex, (dialog, which) -> {
                    String selected = which == 0 ? SettingsPreferences.WEATHER_UNIT_CELSIUS : SettingsPreferences.WEATHER_UNIT_FAHRENHEIT;
                    SettingsPreferences.setWeatherUnit(this, selected);
                    editTextWeatherUnit.setText(units[which]);
                    backupSettings();
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
    
    private void showDateFormatDialog() {
        String[] formats = {
            SettingsPreferences.DATE_FORMAT_DDMMYYYY,
            SettingsPreferences.DATE_FORMAT_MMDDYYYY,
            SettingsPreferences.DATE_FORMAT_YYYYMMDD
        };
        String currentFormat = SettingsPreferences.getDateFormat(this);
        int selectedIndex = 0;
        for (int i = 0; i < formats.length; i++) {
            if (formats[i].equals(currentFormat)) {
                selectedIndex = i;
                break;
            }
        }
        
        new AlertDialog.Builder(this)
                .setTitle("Select Date Format")
                .setSingleChoiceItems(formats, selectedIndex, (dialog, which) -> {
                    SettingsPreferences.setDateFormat(this, formats[which]);
                    editTextDateFormat.setText(formats[which]);
                    backupSettings();
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
    
    private void showNotificationSoundDialog() {
        String[] sounds = {"Default", "Chime", "Bell", "Alert"};
        String currentSound = SettingsPreferences.getNotificationSound(this);
        int selectedIndex = 0;
        for (int i = 0; i < sounds.length; i++) {
            if (sounds[i].equalsIgnoreCase(currentSound)) {
                selectedIndex = i;
                break;
            }
        }
        
        new AlertDialog.Builder(this)
                .setTitle("Select Notification Sound")
                .setSingleChoiceItems(sounds, selectedIndex, (dialog, which) -> {
                    String selected = sounds[which].toLowerCase();
                    SettingsPreferences.setNotificationSound(this, selected);
                    editTextNotificationSound.setText(sounds[which]);
                    backupSettings();
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
    
    private void showNotificationTimeDialog() {
        int hour = SettingsPreferences.getNotificationHour(this);
        int minute = SettingsPreferences.getNotificationMinute(this);
        
        TimePickerDialog timePicker = new TimePickerDialog(this,
                (view, selectedHour, selectedMinute) -> {
                    SettingsPreferences.setNotificationHour(this, selectedHour);
                    SettingsPreferences.setNotificationMinute(this, selectedMinute);
                    editTextNotificationTime.setText(String.format("%02d:%02d", selectedHour, selectedMinute));
                    backupSettings();
                    GeneralUpdateScheduler.ensureDailyTipScheduled(this);
                },
                hour, minute, true);
        timePicker.setTitle("Select Notification Time");
        timePicker.show();
    }
    
    private void showQuietHoursStartDialog() {
        int hour = SettingsPreferences.getQuietHoursStartHour(this);
        int minute = SettingsPreferences.getQuietHoursStartMinute(this);
        
        TimePickerDialog timePicker = new TimePickerDialog(this,
                (view, selectedHour, selectedMinute) -> {
                    SettingsPreferences.setQuietHoursStartHour(this, selectedHour);
                    SettingsPreferences.setQuietHoursStartMinute(this, selectedMinute);
                    editTextQuietHoursStart.setText(String.format("%02d:%02d", selectedHour, selectedMinute));
                    backupSettings();
                },
                hour, minute, true);
        timePicker.setTitle("Select Quiet Hours Start");
        timePicker.show();
    }
    
    private void showQuietHoursEndDialog() {
        int hour = SettingsPreferences.getQuietHoursEndHour(this);
        int minute = SettingsPreferences.getQuietHoursEndMinute(this);
        
        TimePickerDialog timePicker = new TimePickerDialog(this,
                (view, selectedHour, selectedMinute) -> {
                    SettingsPreferences.setQuietHoursEndHour(this, selectedHour);
                    SettingsPreferences.setQuietHoursEndMinute(this, selectedMinute);
                    editTextQuietHoursEnd.setText(String.format("%02d:%02d", selectedHour, selectedMinute));
                    backupSettings();
                },
                hour, minute, true);
        timePicker.setTitle("Select Quiet Hours End");
        timePicker.show();
    }

    private void backupSettings() {
        com.google.firebase.auth.FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null) {
            LocalDataManager.getInstance(this).syncSettingsToLocal(this, currentUser.getUid());
        }
    }
    
    @Override
    public void onRequestPermissionsResult(int requestCode,
                    @androidx.annotation.NonNull String[] permissions,
                    @androidx.annotation.NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == NotificationHelper.REQUEST_POST_NOTIFICATIONS) {
            if (!NotificationHelper.hasPermission(this)) {
                Toast.makeText(this, R.string.notification_permission_message, Toast.LENGTH_LONG).show();
                if (switchTaskNotifications != null) {
                    switchTaskNotifications.setChecked(false);
                }
                if (switchMonitoringNotifications != null) {
                    switchMonitoringNotifications.setChecked(false);
                }
                if (switchGeneralNotifications != null) {
                    switchGeneralNotifications.setChecked(false);
                }
            } else {
                NotificationScheduleManager.rescheduleAll(this);
            }
        }
    }
}
