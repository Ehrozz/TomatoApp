package com.android.tomatoapp.task.ui;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.graphics.Paint;
import android.text.util.Linkify;
import android.text.method.LinkMovementMethod;
import android.util.Log;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.navigation.NavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.database.ValueEventListener;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import com.android.tomatoapp.R;
import com.android.tomatoapp.common.utils.CultivarImageHelper;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.android.tomatoapp.workprogram.data.WorkProgramEntity;
import com.android.tomatoapp.workprogram.data.WorkProgramEntity;
import com.android.tomatoapp.core.ui.BaseBottomNavActivity;
import com.android.tomatoapp.detection.data.DetectionActionEntity;
import com.android.tomatoapp.detection.data.DetectionHistoryManager;
import com.android.tomatoapp.financial.ui.DailyExpensesActivity;
import com.android.tomatoapp.monitoring.ui.PlantMonitoringActivity;
import com.android.tomatoapp.settings.data.SettingsPreferences;
import com.android.tomatoapp.task.data.ScheduledTask;
import com.android.tomatoapp.task.data.TaskEntity;
import com.android.tomatoapp.task.data.TaskModel;
import com.android.tomatoapp.task.data.TaskSchedule;
import com.android.tomatoapp.task.data.TaskTemplate;
import com.android.tomatoapp.task.data.TomatoWorkProgramScheduler;
import com.android.tomatoapp.common.utils.AppClock;
import com.android.tomatoapp.workprogram.data.ProgramHistory;

public class DailyTask extends BaseBottomNavActivity {

    private static final boolean UNLOCK_ALL_DATES = false; // real-time: no demo unlock / AppClock advance

    private TextView cultivarNameHeader, dateHeader, taskSectionTitle, taskCountText;
    private ImageView cultivarImageHeader;
    private MaterialButton btnComplete;
    private MaterialButton btnSkip;
    private MaterialButton btnMonitor;
    private MaterialButton btnDailyExpenses;
    private MaterialButton btnRecordHarvest;
    private String harvestDate;
    /** Ensures the harvest-pick dialog is auto-shown at most once per Daily Task open. */
    private boolean harvestPickPromptShown;
    private RecyclerView taskRecyclerView;
    private View taskListCard;
    private View contentColumn;
    private View actionsScroll;
    private TaskAdapter taskAdapter;
    private List<TaskModel> taskList = new ArrayList<>();
    private final java.util.Map<String, DetectionActionEntity> detectionActionsById = new java.util.HashMap<>();
    private boolean[] checkedTasks; // Track which tasks are checked
    private TextView programInsights;

    private boolean isNewProgram = false;
    private String cultivar, date, programId, startDate;
    private String growthHabit;
    private int dayNumber;
    private int maturityDays;
    private String seedsConfirmedDate;
    /** Blocks seed prompt until Daily Tasks module tip finishes (or is skipped as already seen). */
    private boolean suppressSeedPromptUntilTutorialDone;
    private String sowingDate;
    private String transplantDate;
    private boolean programHasPlantCount;
    private String stopDate;
    private String phase3Date, phase4Date, phase5Date;
    private String placementDate;
    private int intakeStartPhase = 1;
    private DatabaseReference taskRef;
    private boolean dayCompleted;
    private boolean previewMode;
    private TextView missedDayBanner;
    private TextView phaseNoticeBanner;
    private String dayStatus;
    private volatile Double fetchedPrecip;
    private boolean scanLinked;
    private final List<OverdueTask> overdueTasks = new ArrayList<>();
    /** Prevents stacked seed/phase prompt dialogs from multiple load paths. */
    private boolean statusPromptsConsumed;
    private boolean statusPromptShowing;
    private AlertDialog activeStatusDialog;
    private static final String PREFS_PHASE_HOLD = "phase_hold";

    private static final String[] SKIP_REASONS = {
            "Rain / bad weather",
            "Saw signs of disease or pests",
            "No labor",
            "No materials or money",
            "Other"
    };


    private final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_daily_task);

        // Initialize views
        cultivarNameHeader = findViewById(R.id.cultivarNameHeader);
        programInsights = findViewById(R.id.programInsights);
        dateHeader = findViewById(R.id.dateHeader);
        cultivarImageHeader = findViewById(R.id.cultivarImageHeader);
        taskSectionTitle = findViewById(R.id.taskSectionTitle);
        //taskCountText = findViewById(R.id.taskCountText);
        btnComplete = findViewById(R.id.btnComplete);
        btnSkip = findViewById(R.id.btnSkipTasks);
        btnMonitor = findViewById(R.id.btnMonitorPlant);
        btnDailyExpenses = findViewById(R.id.btnDailyExpenses);
        btnRecordHarvest = findViewById(R.id.btnRecordHarvest);
        taskRecyclerView = findViewById(R.id.taskRecyclerView);
        taskListCard = findViewById(R.id.taskListCard);
        contentColumn = findViewById(R.id.contentColumn);
        actionsScroll = findViewById(R.id.actionsScroll);
        missedDayBanner = findViewById(R.id.missedDayBanner);
        phaseNoticeBanner = findViewById(R.id.phaseNoticeBanner);

        // Get intent data
        cultivar = getIntent().getStringExtra("cultivar");
        date = getIntent().getStringExtra("date");
        programId = getIntent().getStringExtra("programId");
        startDate = getIntent().getStringExtra("programStartDate");
        growthHabit = getIntent().getStringExtra("growthHabit");
        maturityDays = getIntent().getIntExtra("maturityDays", 0);
        seedsConfirmedDate = getIntent().getStringExtra("seedsConfirmedDate");
        sowingDate = getIntent().getStringExtra("sowingDate");
        transplantDate = getIntent().getStringExtra("transplantDate");
        stopDate = getIntent().getStringExtra("stopDate");
        phase3Date = getIntent().getStringExtra("phase3Date");
        phase4Date = getIntent().getStringExtra("phase4Date");
        phase5Date = getIntent().getStringExtra("phase5Date");
        placementDate = getIntent().getStringExtra("placementDate");
        intakeStartPhase = getIntent().getIntExtra("intakeStartPhase", 1);
        int adjustedDayNumber = getIntent().getIntExtra("adjustedDayNumber", 0);
        previewMode = getIntent().getBooleanExtra("previewMode", false) && !UNLOCK_ALL_DATES;

        // A new program has no persisted state yet. Existing programs must wait
        // for Firebase state instead of using today's date as their schedule anchor.
        if ((programId == null || programId.isEmpty())
                && (startDate == null || startDate.isEmpty())) {
            startDate = AppClock.today(this).toString();
        }

        // Detect whether existing or new workprogram
        if (programId == null || programId.isEmpty()) {
            isNewProgram = true;
        }

        // Ignore a saved transplant date that is impossible (before start / sowing)
        discardInvalidTransplantDate();

        // Update header
        if (cultivar != null) {
            cultivarNameHeader.setText(cultivar);
            cultivarImageHeader.setImageResource(CultivarImageHelper.getCultivarImageResource(cultivar));
            // Make image circular
            cultivarImageHeader.post(() -> {
                cultivarImageHeader.setClipToOutline(true);
                cultivarImageHeader.setOutlineProvider(new android.view.ViewOutlineProvider() {
                    @Override
                    public void getOutline(android.view.View view, android.graphics.Outline outline) {
                        outline.setOval(0, 0, view.getWidth(), view.getHeight());
                    }
                });
            });
        }
        if (date != null) {
            // Format date according to user preference
            try {
                Date dateObj = sdf.parse(date);
                SimpleDateFormat displayFormat = SettingsPreferences.getDateFormatInstance(this);
                String formattedDate = displayFormat.format(dateObj);
                dateHeader.setText("Date: " + formattedDate);
            } catch (ParseException e) {
                dateHeader.setText("Date: " + date);
            }

        }

        if (isNewProgram) {
            dayNumber = adjustedDayNumber > 0
                    ? adjustedDayNumber
                    : calculateDayNumber(startDate, date);
            if (dayNumber > 0 && maturityDays > 0) {
                taskList = getScheduledTasksForDate();
            }
        }

        // Initialize checked tasks array
        checkedTasks = new boolean[taskList.size()];

        // Setup RecyclerView — card height fits content; scrolls when capped.
        taskRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        taskRecyclerView.setHasFixedSize(false);
        taskRecyclerView.setItemAnimator(null);
        taskRecyclerView.setNestedScrollingEnabled(true);
        taskAdapter = new TaskAdapter(taskList);
        taskRecyclerView.setAdapter(taskAdapter);
        fitTaskListCard();

        // Update task count
        updateTaskCount();
        updateEmptyTaskState();
        applyIntakeSkipNotice();

        // Check if user is logged in
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(this, "Please log in to continue", Toast.LENGTH_SHORT).show();
            com.android.tomatoapp.core.ui.NavigationHelper.openLoginClearingTask(this);
            return;
        }
        
        String userId = currentUser.getUid();
        if (!isNewProgram) {
            taskRef = FirebaseDatabase.getInstance()
                    .getReference("users")
                    .child(userId)
                    .child("routineLogs")
                    .child(programId)
                    .child("tasks");
        } else {
            taskRef = null;
        }

        String finalStartDate = startDate;
        
        btnComplete.setOnClickListener(v -> requestMarkAllTasksComplete());
        if (btnSkip != null) {
            btnSkip.setOnClickListener(v -> markTasksSkipped());
        }
        if (btnMonitor != null) {
            btnMonitor.setOnClickListener(v -> openMonitoring());
            btnMonitor.setEnabled(!isNewProgram);
        }
        if (btnDailyExpenses != null) {
            btnDailyExpenses.setOnClickListener(v -> openDailyExpenses());
            btnDailyExpenses.setEnabled(!isNewProgram);
        }
        if (btnRecordHarvest != null) {
            btnRecordHarvest.setOnClickListener(v -> showRecordHarvestDialog());
            updateHarvestButtonVisibility();
        }

        applyPreviewLock();
        showProgramInsights();
        setupBottomNavigation();
        loadProgramState(currentUser);
        suppressSeedPromptUntilTutorialDone =
                com.android.tomatoapp.common.managers.TutorialManager.shouldShowModuleTip(
                        this,
                        currentUser.getUid(),
                        com.android.tomatoapp.common.managers.TutorialManager.Module.DAILY_TASKS);
        com.android.tomatoapp.common.ui.tutorial.ModuleSpotlightTutorial.maybeStart(
                this,
                com.android.tomatoapp.common.managers.TutorialManager.Module.DAILY_TASKS,
                () -> {
                    suppressSeedPromptUntilTutorialDone = false;
                    if (!isFinishing()) tryAskStatusPrompts();
                });
    }

    @Override
    protected void onResume() {
        super.onResume();

        com.google.firebase.auth.FirebaseUser u =
                com.google.firebase.auth.FirebaseAuth
                        .getInstance()
                        .getCurrentUser();

        if (u != null) {
            com.android.tomatoapp.core.network.LocalDataManager ldm =
                    com.android.tomatoapp.core.network.LocalDataManager.getInstance(this);
            ldm.processSyncQueue(this, u.getUid());
            ldm.syncHarvestLogsFromFirebase(u.getUid());
            refreshScanLinked();
            updateHarvestButtonVisibility();
        }
        // Pull in any scan follow-ups created while Camera / Plant Monitoring was open.
        maybeReloadDetectionActions();
    }

    private void maybeReloadDetectionActions() {
        if (isNewProgram || programId == null || date == null || taskRecyclerView == null) return;
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) return;
        List<DetectionActionEntity> latest = LocalDataManager.getInstance(this)
                .getDetectionActionsForDate(currentUser.getUid(), programId, date);
        int latestCount = latest != null ? latest.size() : 0;
        if (latestCount != detectionActionsById.size()) {
            refreshTaskList();
        }
    }

    //Allow preview tasks
    private void applyPreviewLock() {
        if (!previewMode) return;
        if (taskSectionTitle != null) taskSectionTitle.setText(
                "Preview only. Complete the previous day's tasks to unlock this date.");
        View[] actions = {btnComplete, btnSkip, btnMonitor, btnDailyExpenses, btnRecordHarvest};
        for (View b : actions) if (b != null) b.setVisibility(View.GONE);
    }

    private void showProgramInsights() {
        if (isNewProgram || programId == null || programId.isEmpty() || dateHeader == null || programInsights == null) return;
        final android.content.Context app = getApplicationContext();
        final String pid = programId;
        final String viewed = date;
        new Thread(() -> {
            java.util.List<String> lines = new ArrayList<>();
            try {
                com.android.tomatoapp.weather.data.WeatherData w =
                        com.android.tomatoapp.core.database.AppDatabase.getInstance(app)
                                .weatherDataDao().getByProgramId(pid);
                if (w != null && w.daysTracked > 0) {
                    lines.add(String.format(Locale.US, "Weather (%d days): avg %.1f°C, rain %.1f mm",
                            w.daysTracked, w.avgTemperature, w.totalPrecipitation));
                }
            } catch (Exception ignored) { }
            try {
                SimpleDateFormat day = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                int total = 0, onDay = 0;
                for (org.json.JSONObject e : com.android.tomatoapp.detection.data
                        .DetectionHistoryManager.getHistory(app)) {
                    if (!pid.equals(e.optString("programId", ""))) continue;
                    total++;
                    if (viewed != null && viewed.equals(day.format(new Date(e.optLong("timestamp", 0))))) onDay++;
                }
                if (total > 0) lines.add(String.format(Locale.US,
                        "Disease scans: %d total (%d on this date)", total, onDay));
            } catch (Exception ignored) { }
            try {
                FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
                if (u != null) {
                    LocalDataManager ldm = LocalDataManager.getInstance(app);
                    double kg = ldm.sumLocalHarvestKg(u.getUid(), pid);
                    double income = ldm.sumLocalHarvestIncome(u.getUid(), pid);
                    int picks = ldm.getHarvestLogsFromLocal(u.getUid(), pid).size();
                    if (picks > 0) {
                        lines.add(String.format(Locale.US,
                                "Harvest: %d picks, %.1f kg, ₱%.0f income",
                                picks, kg, income));
                    }
                }
            } catch (Exception ignored) { }
            if (lines.isEmpty()) return;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                programInsights.setText(android.text.TextUtils.join("\n", lines));
                programInsights.setVisibility(View.VISIBLE);
            });
        }).start();
    }

    /**
     * A transplant date can never be on/before the program start date, or before the
     * sowing date. Such a value leaves Phase 1 with zero days (Land Prep 0%, phase
     * colours shifted). Ongoing/intake programs are exempt: their history is derived.
     */
    private void discardInvalidTransplantDate() {
        if (transplantDate == null || placementDate != null || intakeStartPhase > 1) return;
        try {
            java.time.LocalDate transplant = java.time.LocalDate.parse(transplantDate);
            boolean invalid = false;
            if (startDate != null && !startDate.isEmpty()
                    && !transplant.isAfter(java.time.LocalDate.parse(startDate))) {
                invalid = true;
            }
            if (sowingDate != null && !sowingDate.isEmpty()
                    && transplant.isBefore(java.time.LocalDate.parse(sowingDate))) {
                invalid = true;
            }
            if (invalid) transplantDate = null;
        } catch (RuntimeException ignored) {
            // Leave the value alone if it cannot be parsed.
        }
    }

    private void loadProgramState(FirebaseUser currentUser) {
        if (isNewProgram || programId == null) {
            loadPersistedDailyState(currentUser);
            return;
        }
        FirebaseDatabase.getInstance().getReference("users")
                .child(currentUser.getUid()).child("workPrograms").child(programId)
                .get()
                .addOnSuccessListener(snapshot -> {
                    cultivar = firstNonEmpty(
                            readNonEmptyString(snapshot, "cultivarName"), cultivar);
                    startDate = firstNonEmpty(
                            readNonEmptyString(snapshot, "startingDate"),
                            readNonEmptyString(snapshot, "plantingStartDate"),
                            startDate);
                    DataSnapshot intake = snapshot.child("intake");
                    DataSnapshot placement = snapshot.child("placement");
                    DataSnapshot placementAnswers = placement.child("answers");
                    seedsConfirmedDate = firstNonEmpty(
                            readNonEmptyString(snapshot, "seedsConfirmedDate"),
                            readNonEmptyString(intake, "seedsConfirmedDate"),
                            readNonEmptyString(placementAnswers, "seedsConfirmedDate"),
                            seedsConfirmedDate);
                    sowingDate = firstNonEmpty(
                            readNonEmptyString(snapshot, "sowingDate"),
                            readNonEmptyString(intake, "sowingDate"),
                            readNonEmptyString(placementAnswers, "sowingDate"),
                            sowingDate);
                    transplantDate = firstNonEmpty(
                            readNonEmptyString(snapshot, "transplantDate"),
                            readNonEmptyString(intake, "transplantDate"),
                            readNonEmptyString(placementAnswers, "transplantDate"),
                            transplantDate);
                    programHasPlantCount = hasPositivePlantCount(snapshot.child("plantCount").getValue())
                            || hasPositivePlantCount(intake.child("plantCount").getValue());
                    stopDate = firstNonEmpty(
                            readNonEmptyString(snapshot, "stopDate"),
                            readNonEmptyString(intake, "stopDate"),
                            readNonEmptyString(placementAnswers, "stopDate"),
                            stopDate);
                    phase3Date = firstNonEmpty(readNonEmptyString(snapshot, "phase3Date"), phase3Date);
                    phase4Date = firstNonEmpty(readNonEmptyString(snapshot, "phase4Date"), phase4Date);
                    phase5Date = firstNonEmpty(readNonEmptyString(snapshot, "phase5Date"), phase5Date);
                    harvestDate = firstNonEmpty(readNonEmptyString(snapshot, "harvestDate"), harvestDate);
                    placementDate = readNonEmptyString(placement, "placementDate");
                    placementDate = firstNonEmpty(
                            placementDate, readNonEmptyString(snapshot, "placementDate"));
                    if (placementDate == null) {
                        Object createdAt = snapshot.child("placement").child("createdAt").getValue();
                        if (createdAt instanceof Number) {
                            placementDate = new java.text.SimpleDateFormat("yyyy-MM-dd",
                                    java.util.Locale.US)
                                    .format(new java.util.Date(((Number) createdAt).longValue()));
                        }
                    }
                    Object phase = snapshot.child("intakeStartPhase").getValue();
                    if (!(phase instanceof Number)) {
                        phase = placement.child("startPhase").getValue();
                    }
                    if (!(phase instanceof Number)) {
                        phase = snapshot.child("placementStartPhase").getValue();
                    }
                    if (!(phase instanceof Number)) {
                        phase = intake.child("startPhase").getValue();
                    }
                    if (phase instanceof Number) intakeStartPhase = ((Number) phase).intValue();
                    discardInvalidTransplantDate();
                    growthHabit = findGrowthHabit(cultivar);
                    maturityDays = findMaturityDays(cultivar);
                    updateHarvestButtonVisibility();
                    maybePromptHarvestPickForViewedDay();
                    loadPersistedDailyState(currentUser);
                })
                .addOnFailureListener(error -> {
                    Log.w("DailyTask", "Program get() failed, using Room", error);
                    applyRoomProgram(currentUser);
                });
    }

    private void applyRoomProgram(FirebaseUser currentUser) {
        final String id = programId;
        new Thread(() -> {
            WorkProgramEntity entity = id == null ? null
                    : LocalDataManager.getInstance(this).getWorkProgramById(id);
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (entity != null) {
                    cultivar = firstNonEmpty(entity.cultivarName, cultivar);
                    startDate = firstNonEmpty(entity.startingDate, startDate);
                    seedsConfirmedDate = firstNonEmpty(entity.seedsConfirmedDate, seedsConfirmedDate);
                    sowingDate = firstNonEmpty(entity.sowingDate, sowingDate);
                    transplantDate = firstNonEmpty(entity.transplantDate, transplantDate);
                    stopDate = firstNonEmpty(entity.stopDate, stopDate);
                    phase3Date = firstNonEmpty(entity.phase3Date, phase3Date);
                    phase4Date = firstNonEmpty(entity.phase4Date, phase4Date);
                    phase5Date = firstNonEmpty(entity.phase5Date, phase5Date);
                    harvestDate = firstNonEmpty(entity.harvestDate, harvestDate);
                    placementDate = firstNonEmpty(entity.placementDate, placementDate);
                    if (entity.plantCount > 0) programHasPlantCount = true;
                    if (entity.intakeStartPhase > 0) intakeStartPhase = entity.intakeStartPhase;
                    discardInvalidTransplantDate();
                    growthHabit = findGrowthHabit(cultivar);
                    maturityDays = findMaturityDays(cultivar);
                }
                updateHarvestButtonVisibility();
                maybePromptHarvestPickForViewedDay();
                loadPersistedDailyState(currentUser);
            });
        }).start();
    }

    private String readOptionalString(DataSnapshot snapshot, String key) {
        Object value = snapshot.child(key).getValue();
        return value == null ? null : String.valueOf(value);
    }

    private String readNonEmptyString(DataSnapshot snapshot, String key) {
        String value = readOptionalString(snapshot, key);
        return value == null || value.trim().isEmpty() ? null : value;
    }

    private String firstNonEmpty(String... values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) return value;
        }
        return null;
    }

    private String findGrowthHabit(String name) {
        if (name == null) return "";
        for (String[] cultivarData : com.android.tomatoapp.workprogram.data.WorkProgramDataHelper.cultivarsData) {
            if (name.equals(cultivarData[0])) return cultivarData[1];
        }
        return "";
    }

    private int findMaturityDays(String name) {
        if (name == null) return 0;
        for (String[] cultivarData : com.android.tomatoapp.workprogram.data.WorkProgramDataHelper.cultivarsData) {
            if (name.equals(cultivarData[0])) {
                try {
                    return Integer.parseInt(cultivarData[3]);
                } catch (NumberFormatException ignored) {
                    return 0;
                }
            }
        }
        return 0;
    }

    private void updateTaskCount() {
        int count = getActionTaskCount();
        int checkedCount = getCheckedCount();
        // Avoid full notifyDataSetChanged here — it collapses expand state and can
        // overlap/hide sibling rows while a checkbox callback is still running.
        if (taskAdapter != null) taskAdapter.refreshSectionCounts();

        // Rule B: counters include scan follow-ups. Soft-warn still allows completing
        // the day with open scan actions via Complete All.
        if (btnComplete != null) {
            if (dayCompleted) {
                btnComplete.setText("Completed!");
                btnComplete.setEnabled(false);
            } else if (count > 0 && checkedCount >= count) {
                btnComplete.setText("Completed!");
                btnComplete.setEnabled(false);
            } else {
                btnComplete.setText(count > 0
                        ? "Complete (" + checkedCount + "/" + count + ")"
                        : "Complete");
                btnComplete.setEnabled(count > 0);
            }
        }
    }

    private int getCheckedCount() {
        int count = 0;
        if (checkedTasks != null) {
            for (int index = 0; index < checkedTasks.length && index < taskList.size(); index++) {
                if (checkedTasks[index] && isCountedTask(taskList.get(index))) count++;
            }
        }
        return count;
    }

    private int getActionTaskCount() {
        int count = 0;
        if (taskList == null) return 0;
        for (TaskModel task : taskList) {
            if (isCountedTask(task)) count++;
        }
        return count;
    }

    /** Rule B: all MAIN / SCAN / MAINTENANCE tasks must be checked. */
    private boolean areAllTasksChecked() {
        if (checkedTasks == null || checkedTasks.length == 0 || getActionTaskCount() == 0) return false;
        for (int i = 0; i < checkedTasks.length && i < taskList.size(); i++) {
            if (!isCountedTask(taskList.get(i))) continue;
            if (!checkedTasks[i]) return false;
        }
        return true;
    }

    private boolean isCountedTask(TaskModel task) {
        if (task == null || task.type == null) return false;
        return "MAIN".equals(task.type)
                || "MAINTENANCE".equals(task.type)
                || "SCAN".equals(task.type);
    }

    private void requestMarkAllTasksComplete() {
        if (previewMode) return;
        int openScanActions = countUncheckedDetectionActions();
        if (openScanActions > 0) {
            new AlertDialog.Builder(this)
                    .setTitle("Open scan follow-ups")
                    .setMessage("You still have " + openScanActions
                            + " treatment action(s) from a disease scan. You can complete the day now and finish those later, or review them first.")
                    .setPositiveButton("Continue anyway", (d, w) -> markAllTasksComplete())
                    .setNegativeButton("Review actions", null)
                    .show();
            return;
        }
        markAllTasksComplete();
    }

    private int countUncheckedDetectionActions() {
        int count = 0;
        if (checkedTasks == null) return 0;
        for (int i = 0; i < taskList.size() && i < checkedTasks.length; i++) {
            TaskModel task = taskList.get(i);
            if (!isDetectionActionTask(task)) continue;
            if (!checkedTasks[i]) count++;
        }
        return count;
    }

    private boolean isDetectionActionTask(TaskModel task) {
        return task != null && task.id != null && detectionActionsById.containsKey(task.id);
    }

    private void markAllTasksComplete() {
        if (previewMode) return;
        if (isNewProgram) {
            Intent resultIntent = new Intent();
            resultIntent.putExtra("date", date);
            setResult(RESULT_OK, resultIntent);
            Toast.makeText(this, "Task marked complete (new program).", Toast.LENGTH_SHORT).show();
            finish();
        } else if (taskRef != null) {
            persistCheckedDetectionActionStatuses();
            // Room first. The Firebase write is queued by persistence and must not block the screen.
            rememberTaskStatus("completed");
            taskRef.child(date).setValue("completed")
                    .addOnSuccessListener(unused -> Log.d("DailyTask", "Task completed ack " + date))
                    .addOnFailureListener(error -> Log.e("DailyTask", "Task completed write failed " + date, error));
            Toast.makeText(this, "Marked as complete!", Toast.LENGTH_SHORT).show();
            saveLateMeta();

            Intent resultIntent = new Intent();
            resultIntent.putExtra("date", date);
            resultIntent.putExtra("programId", programId);
            resultIntent.putExtra("programStartDate", startDate);
            setResult(RESULT_OK, resultIntent);

            syncClockToViewedDate();
            finish();
        }
    }

    private void persistCheckedDetectionActionStatuses() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null || checkedTasks == null) return;
        LocalDataManager manager = LocalDataManager.getInstance(this);
        for (int i = 0; i < taskList.size() && i < checkedTasks.length; i++) {
            TaskModel task = taskList.get(i);
            if (!isDetectionActionTask(task)) continue;
            manager.updateDetectionActionStatus(
                    currentUser.getUid(),
                    task.id,
                    checkedTasks[i] ? "completed" : "pending");
        }
    }

    private void rememberTaskStatus(String status) {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null || programId == null || date == null || taskList.isEmpty()) return;
        TaskModel firstTask = taskList.get(0);
        LocalDataManager.getInstance(this).saveTaskStatus(
                currentUser.getUid(),
                programId,
                date,
                firstTask.taskName,
                firstTask.category,
                firstTask.iconType,
                firstTask.dayNumber,
                firstTask.phase,
                status
        );
        Log.d("DailyTask", "Stored task status locally " + date + " " + status);
    }

    private void markTasksSkipped() {
        if (previewMode) return;
        if (isNewProgram) {
            Toast.makeText(this, "Skipping is available after saving the work program.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (taskRef == null) {
            return;
        }
        if (hasUnrecordedMilestone()) {
            Toast.makeText(this, "Record the milestone first", Toast.LENGTH_SHORT).show();
            return;
        }
        showSkipDialog();
    }

    private boolean hasUnrecordedMilestone() {
        for (TaskModel task : taskList) {
            if ("MILESTONE".equals(task.type) && !isMilestoneHistory(task)) return true;
        }
        return false;
    }

    private void showSkipDialog() {
        fetchedPrecip = null;
        android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, 0);

        final android.widget.RadioGroup reasons = new android.widget.RadioGroup(this);
        reasons.setOrientation(android.widget.RadioGroup.VERTICAL);
        for (String reason : SKIP_REASONS) {
            android.widget.RadioButton button = new android.widget.RadioButton(this);
            button.setId(View.generateViewId());
            button.setText(reason);
            button.setTextColor(ContextCompat.getColor(this, R.color.text));
            reasons.addView(button);
        }
        layout.addView(reasons);

        final TextView rainHint = new TextView(this);
        rainHint.setTextColor(ContextCompat.getColor(this, R.color.text));
        rainHint.setVisibility(View.GONE);
        rainHint.setPadding(0, pad / 2, 0, 0);
        layout.addView(rainHint);

        final EditText noteInput = new EditText(this);
        noteInput.setHint("Note (optional)");
        noteInput.setTextColor(ContextCompat.getColor(this, R.color.text));
        noteInput.setVisibility(View.GONE);
        layout.addView(noteInput);
        reasons.setOnCheckedChangeListener((group, checkedId) -> {
            int index = group.indexOfChild(group.findViewById(checkedId));
            noteInput.setVisibility(index == SKIP_REASONS.length - 1 ? View.VISIBLE : View.GONE);
        });

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Skip tasks")
                .setView(layout)
                .setPositiveButton("Save", null)
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(shown -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                int checkedId = reasons.getCheckedRadioButtonId();
                if (checkedId == -1) {
                    Toast.makeText(this, "Select a reason", Toast.LENGTH_SHORT).show();
                    return;
                }
                int index = reasons.indexOfChild(reasons.findViewById(checkedId));
                String reason = SKIP_REASONS[Math.max(0, Math.min(index, SKIP_REASONS.length - 1))];
                String note = index == SKIP_REASONS.length - 1
                        ? noteInput.getText().toString().trim() : "";
                dialog.dismiss();
                commitSkip(reason, note);
            });
            fetchSkipWeather(reasons, rainHint, dialog);
        });
        dialog.show();
    }

    private void fetchSkipWeather(android.widget.RadioGroup reasons, TextView rainHint, AlertDialog dialog) {
        if (!LocalDataManager.isOnline(this) || date == null) return;
        final String viewed = date;
        new Thread(() -> {
            Double mm = fetchPrecipitationMm(viewed);
            if (mm == null) return;
            fetchedPrecip = mm;
            if (mm < 1.0) return;
            final String hint = "Rain recorded: " + formatMm(mm) + " mm";
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || !dialog.isShowing()) return;
                if (reasons.getCheckedRadioButtonId() == -1 && reasons.getChildCount() > 0) {
                    reasons.check(reasons.getChildAt(0).getId());
                }
                rainHint.setText(hint);
                rainHint.setVisibility(View.VISIBLE);
            });
        }).start();
    }

    private Double fetchPrecipitationMm(String day) {
        android.content.SharedPreferences wp = getSharedPreferences("WeatherPref", MODE_PRIVATE);
        double lat = Double.longBitsToDouble(wp.getLong("lat", Double.doubleToRawLongBits(13.8855)));
        double lon = Double.longBitsToDouble(wp.getLong("lon", Double.doubleToRawLongBits(122.2909)));
        boolean past;
        try {
            past = java.time.LocalDate.parse(day).isBefore(AppClock.today(this));
        } catch (RuntimeException error) {
            return null;
        }
        String base = past
                ? "https://archive-api.open-meteo.com/v1/archive"
                : "https://api.open-meteo.com/v1/forecast";
        String url = String.format(Locale.US,
                "%s?latitude=%f&longitude=%f&daily=precipitation_sum&timezone=auto&start_date=%s&end_date=%s",
                base, lat, lon, day, day);
        java.net.HttpURLConnection conn = null;
        try {
            conn = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestMethod("GET");
            if (conn.getResponseCode() != 200) return null;
            java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(conn.getInputStream(), java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder body = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
            reader.close();
            org.json.JSONArray sums = new org.json.JSONObject(body.toString())
                    .getJSONObject("daily").getJSONArray("precipitation_sum");
            if (sums.length() == 0 || sums.isNull(0)) return null;
            return sums.getDouble(0);
        } catch (Exception error) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String formatMm(double mm) {
        if (Math.abs(mm - Math.rint(mm)) < 0.05) return String.valueOf((int) Math.rint(mm));
        return String.format(Locale.US, "%.1f", mm);
    }

    private void commitSkip(String reason, String note) {
        if (taskRef == null || date == null) return;
        rememberTaskStatus("skipped");
        saveSkipMeta(reason, note);
        taskRef.child(date).setValue("skipped")
                .addOnSuccessListener(unused -> Log.d("DailyTask", "Task skipped ack " + date))
                .addOnFailureListener(error -> Log.e("DailyTask", "Task skipped write failed " + date, error));
        Toast.makeText(this, "Tasks marked as skipped.", Toast.LENGTH_SHORT).show();
        if ("Saw signs of disease or pests".equals(reason)) {
            new AlertDialog.Builder(this)
                    .setMessage("Scan a plant now?")
                    .setPositiveButton("Yes", (dialog, which) -> {
                        openMonitoring();
                        finish();
                    })
                    .setNegativeButton("Later", (dialog, which) -> finish())
                    .setCancelable(false)
                    .show();
        } else {
            finish();
        }
    }

    private void saveSkipMeta(String reason, String note) {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null || programId == null || date == null) return;
        final String uid = currentUser.getUid();
        final Double precip = fetchedPrecip;
        final String weatherNote = precip == null ? null : "rain " + formatMm(precip) + " mm";
        final boolean linked = scanLinked;
        new Thread(() -> {
            TaskEntity existing = findLocalTask(uid);
            LocalDataManager.getInstance(DailyTask.this).saveTaskMeta(
                    uid,
                    programId,
                    date,
                    reason,
                    note,
                    false,
                    weatherNote != null ? weatherNote : (existing == null ? null : existing.weatherNote),
                    linked || (existing != null && existing.scanLinked));
        }).start();
    }

    private void saveLateMeta() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null || programId == null || date == null) return;
        try {
            if (!java.time.LocalDate.parse(date).isBefore(AppClock.today(this))) return;
        } catch (RuntimeException error) {
            return;
        }
        final String uid = currentUser.getUid();
        final boolean linked = scanLinked;
        new Thread(() -> {
            TaskEntity existing = findLocalTask(uid);
            LocalDataManager.getInstance(DailyTask.this).saveTaskMeta(
                    uid,
                    programId,
                    date,
                    existing == null ? null : existing.skipReason,
                    existing == null ? null : existing.skipNote,
                    true,
                    existing == null ? null : existing.weatherNote,
                    linked || (existing != null && existing.scanLinked));
        }).start();
    }

    private TaskEntity findLocalTask(String uid) {
        if (uid == null || programId == null || date == null) return null;
        for (TaskEntity task : LocalDataManager.getInstance(this).getTasksFromLocal(uid, programId)) {
            if (date.equals(task.dateKey)) return task;
        }
        return null;
    }

    private void refreshScanLinked() {
        if (previewMode || isNewProgram || programId == null || date == null) return;
        final String pid = programId;
        final String viewed = date;
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            boolean linked = false;
            try {
                SimpleDateFormat day = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                for (org.json.JSONObject entry : DetectionHistoryManager.getHistory(app)) {
                    if (!pid.equals(entry.optString("programId", ""))) continue;
                    if (viewed.equals(day.format(new Date(entry.optLong("timestamp", 0))))) {
                        linked = true;
                        break;
                    }
                }
            } catch (Exception ignored) { }
            if (!linked) return;
            scanLinked = true;
            FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
            if (currentUser == null) return;
            TaskEntity existing = findLocalTask(currentUser.getUid());
            LocalDataManager.getInstance(DailyTask.this).saveTaskMeta(
                    currentUser.getUid(),
                    pid,
                    viewed,
                    existing == null ? null : existing.skipReason,
                    existing == null ? null : existing.skipNote,
                    existing != null && existing.late,
                    existing == null ? null : existing.weatherNote,
                    true);
        }).start();
    }

    private void saveMilestone(String field, String value) {
        if (previewMode) return;
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null || programId == null || programId.isEmpty()) return;

        java.util.Map<String, Object> update = new java.util.HashMap<>();
        update.put(field, value);

        LocalDataManager.getInstance(this)
        .updateProgramFields(currentUser.getUid(), programId, update)
        .addOnSuccessListener(unused -> {
            if ("seedsConfirmedDate".equals(field)) seedsConfirmedDate = value;
            if ("sowingDate".equals(field)) sowingDate = value;
            if ("transplantDate".equals(field)) transplantDate = value;
            if ("stopDate".equals(field)) stopDate = value;
            if ("harvestDate".equals(field)) harvestDate = value;
            if ("stopDate".equals(field)) {
                autoCompleteScheduledTasksForHarvestEnd();
            }
            if (taskRef != null && date != null) {
                rememberTaskStatus("completed");
                taskRef.child(date).setValue("completed")
                        .addOnSuccessListener(ignored ->
                                Log.d("DailyTask", "Milestone day ack " + date))
                        .addOnFailureListener(error ->
                                Log.e("DailyTask", "Milestone day write failed " + date, error));
            }
            if ("stopDate".equals(field)) {
                showHarvestEndReportThenFinish();
            } else {
                finishMilestoneSave();
            }
        }).addOnFailureListener(error -> Toast.makeText(this,
                "Could not record milestone: " + error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void syncClockToViewedDate() {
        if (!UNLOCK_ALL_DATES || date == null) return;
        try {
            java.time.LocalDate viewed = java.time.LocalDate.parse(date);
            if (viewed.isAfter(AppClock.today(this))) AppClock.setToday(this, viewed);
        } catch (RuntimeException ignored) { }
    }

    private void finishMilestoneSave() {
        syncClockToViewedDate();
        refreshTaskList();
        Intent result = new Intent();
        result.putExtra("milestoneChanged", true);
        result.putExtra("statusChanged", true);
        result.putExtra("date", date);
        setResult(RESULT_OK, result);
        Toast.makeText(this, "Milestone recorded. The next date is unlocked.",
                Toast.LENGTH_SHORT).show();
    }

    private List<TaskModel> getScheduledTasksForDate() {
        if (startDate == null || date == null || cultivar == null) {
            return new ArrayList<>();
        }
        try {
            java.time.LocalDate current = java.time.LocalDate.parse(date);
            // Ongoing planting uses the same scheduler as a normal program. Earlier
            // work is represented by onboarding completion state, not a second mode.
            return TomatoWorkProgramScheduler.getTasksForDate(schedulerInput(current), current);
        } catch (java.time.format.DateTimeParseException | IllegalArgumentException e) {
            Toast.makeText(this, "Unable to load scheduled tasks for this date.", Toast.LENGTH_SHORT).show();
            return new ArrayList<>();
        }
    }

    private boolean isSeedPromptDate() {
        if (seedsConfirmedDate != null || date == null || startDate == null) return false;
        try {
            java.time.LocalDate viewed = java.time.LocalDate.parse(date);
            java.time.LocalDate start = java.time.LocalDate.parse(startDate);
            if (viewed.isBefore(start) || (!UNLOCK_ALL_DATES && viewed.isAfter(AppClock.today(this)))) return false;
            long day = java.time.temporal.ChronoUnit.DAYS.between(start, viewed);
            return day >= 0 && day % 3 == 0;
        } catch (RuntimeException error) {
            return false;
        }
    }

    /** Single entry for seed/phase prompts so load + tutorial cannot stack dialogs. */
    private void tryAskStatusPrompts() {
        if (statusPromptsConsumed || statusPromptShowing || suppressSeedPromptUntilTutorialDone) return;
        if (isFinishing() || isDestroyed() || previewMode) return;
        statusPromptsConsumed = true;
        if (!maybeAskAboutSeeds()) {
            maybeAskPhaseSurvey();
        }
    }

    private boolean maybeAskAboutSeeds() {
        if (suppressSeedPromptUntilTutorialDone) return false;
        if (statusPromptShowing) return true;
        if (previewMode || !isSeedPromptDate() || isNewProgram || programId == null) return false;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Do you already have seeds?")
                .setMessage("Need help finding seeds? Ask your local agri-supply or municipal agriculture office.")
                .setPositiveButton("Yes", (d, which) -> saveMilestone("seedsConfirmedDate", date))
                .setNegativeButton("No, not yet", null)
                .setOnDismissListener(d -> {
                    statusPromptShowing = false;
                    if (activeStatusDialog == d) activeStatusDialog = null;
                })
                .create();
        statusPromptShowing = true;
        activeStatusDialog = dialog;
        dialog.show();
        return true;
    }

    private void maybeAskPhaseSurvey() {
        if (suppressSeedPromptUntilTutorialDone) return;
        if (statusPromptShowing) return;
        if (previewMode) return;
        if (isNewProgram || isFinishing() || isDestroyed()) return;
        if (programId == null || programId.isEmpty() || date == null) return;
        final java.time.LocalDate viewed;
        try {
            viewed = java.time.LocalDate.parse(date);
        } catch (RuntimeException error) {
            return;
        }
        com.android.tomatoapp.task.data.PhaseTimeline timeline = currentTimeline();
        com.android.tomatoapp.task.data.PhaseTimeline.Question question = timeline.questionDue(viewed);
        updatePhaseNoticeBanner();
        if (question == null || isPhaseSurveySnoozed(question)) return;
        final com.android.tomatoapp.task.data.PhaseTimeline.Question due = question;
        showSurveyDialog("Field status check",
                com.android.tomatoapp.task.data.PhaseTimeline.questionText(due),
                null, false, null, null,
                ignored -> onPhaseYes(due, viewed),
                () -> snoozePhaseSurvey(due));
    }

    private void updatePhaseNoticeBanner() {
        if (phaseNoticeBanner == null || date == null) return;
        java.time.LocalDate viewed = parseDateOrNull(date);
        if (viewed == null) {
            phaseNoticeBanner.setVisibility(View.GONE);
            fitTaskListCard();
            return;
        }
        java.time.LocalDate transplant = parseDateOrNull(transplantDate);
        String text = null;
        if (transplant != null && transplant.equals(viewed.plusDays(1))) {
            text = "Seedlings are ready. Tomorrow's tasks include transplanting (" + transplant + ").";
        } else {
            com.android.tomatoapp.task.data.PhaseTimeline.Question question =
                    currentTimeline().questionDue(viewed);
            if (question != null) {
                text = com.android.tomatoapp.task.data.PhaseTimeline.questionText(question);
            }
        }
        if (text == null) {
            phaseNoticeBanner.setVisibility(View.GONE);
            fitTaskListCard();
            return;
        }
        phaseNoticeBanner.setText(text);
        phaseNoticeBanner.setVisibility(View.VISIBLE);
        fitTaskListCard();
    }

    private void onPhaseYes(com.android.tomatoapp.task.data.PhaseTimeline.Question question,
                            java.time.LocalDate viewed) {
        if (question == com.android.tomatoapp.task.data.PhaseTimeline.Question.Q1) {
            java.time.LocalDate next = com.android.tomatoapp.task.data.PhaseTimeline
                    .confirmedStart(question, viewed);
            if (!transplantDayAllowed(next)) return;
            saveMilestone("transplantDate", next.toString());
            new AlertDialog.Builder(this)
                    .setMessage("Seedlings are ready. Tomorrow's tasks include transplanting (" + next + ").")
                    .setPositiveButton("OK", (dialog, which) -> askPlantCount())
                    .setCancelable(false)
                    .show();
            return;
        }
        String field = question == com.android.tomatoapp.task.data.PhaseTimeline.Question.Q2
                ? "phase3Date"
                : question == com.android.tomatoapp.task.data.PhaseTimeline.Question.Q3
                ? "phase4Date" : "phase5Date";
        java.time.LocalDate previous = question == com.android.tomatoapp.task.data.PhaseTimeline.Question.Q2
                ? parseDateOrNull(transplantDate)
                : question == com.android.tomatoapp.task.data.PhaseTimeline.Question.Q3
                ? parseDateOrNull(phase3Date) : parseDateOrNull(phase4Date);
        if (previous != null && viewed.isBefore(previous)) {
            Toast.makeText(this, "That date is before the previous phase.", Toast.LENGTH_LONG).show();
            return;
        }
        java.util.Map<String, Object> update = new java.util.HashMap<>();
        update.put(field, viewed.toString());
        savePhaseDate(update);
        if (question == com.android.tomatoapp.task.data.PhaseTimeline.Question.Q4) {
            askFirstHarvestDate();
        }
    }

    private boolean transplantDayAllowed(java.time.LocalDate next) {
        java.time.LocalDate start = parseDateOrNull(startDate);
        java.time.LocalDate sow = parseDateOrNull(sowingDate);
        if (start != null && next != null && !next.isAfter(start)) {
            Toast.makeText(this, "Transplant can only be recorded after the program start.",
                    Toast.LENGTH_SHORT).show();
            return false;
        }
        if (sow != null && next != null && next.isBefore(sow)) {
            Toast.makeText(this, "Transplant can only be recorded after the sowing date.",
                    Toast.LENGTH_SHORT).show();
            return false;
        }
        return next != null;
    }

    private void askFirstHarvestDate() {
        if (previewMode || isFinishing() || isDestroyed()) return;
        new AlertDialog.Builder(this)
                .setTitle("Harvest period started (phase 5)")
                .setMessage("Tomatoes are picked over many days while plants still have fruit. "
                        + "When is the first harvest date? You can record each pick afterward.")
                .setPositiveButton("Choose date", (dialog, which) -> {
                    java.time.LocalDate initial = parseDateOrNull(date);
                    if (initial == null) initial = AppClock.today(this);
                    DatePickerDialog picker = new DatePickerDialog(this, (view, year, month, day) -> {
                        java.time.LocalDate chosen = java.time.LocalDate.of(year, month + 1, day);
                        String harvest = chosen.toString();
                        harvestDate = harvest;
                        java.util.Map<String, Object> update = new java.util.HashMap<>();
                        update.put("harvestDate", harvest);
                        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
                        if (currentUser == null || programId == null) return;
                        LocalDataManager.getInstance(this)
                                .updateProgramFields(currentUser.getUid(), programId, update)
                                .addOnSuccessListener(unused -> {
                                    updateHarvestButtonVisibility();
                                    java.time.LocalDate today = AppClock.today(this);
                                    java.time.LocalDate viewed = parseDateOrNull(date);
                                    // Only prompt for a pick when the chosen date is today or the day being viewed.
                                    boolean recordNow = (today != null && !chosen.isAfter(today))
                                            || (viewed != null && chosen.equals(viewed));
                                    if (recordNow) {
                                        showRecordHarvestDialog();
                                    } else {
                                        Toast.makeText(this,
                                                "First harvest set for " + harvest
                                                        + ". Open that day on the calendar to record picks.",
                                                Toast.LENGTH_LONG).show();
                                    }
                                });
                    }, initial.getYear(), initial.getMonthValue() - 1, initial.getDayOfMonth());
                    picker.show();
                })
                .setNegativeButton("Later", (d, w) -> updateHarvestButtonVisibility())
                .show();
    }

    private boolean isPhaseSurveySnoozed(com.android.tomatoapp.task.data.PhaseTimeline.Question question) {
        if (date == null || question == null || programId == null) return false;
        String stored = getSharedPreferences("phase_survey", MODE_PRIVATE)
                .getString(programId + "_" + question.name(), null);
        return date.equals(stored);
    }

    private void snoozePhaseSurvey(com.android.tomatoapp.task.data.PhaseTimeline.Question question) {
        if (date == null || question == null || programId == null) return;
        getSharedPreferences("phase_survey", MODE_PRIVATE)
                .edit()
                .putString(programId + "_" + question.name(), date)
                .apply();
        // Extend open-phase calendar fill through the next day so "not yet" still
        // paints the following date until the farmer confirms the transition.
        java.time.LocalDate viewed = parseDateOrNull(date);
        if (viewed != null) {
            extendPhaseHoldThrough(viewed.plusDays(1));
        }
    }

    /** Soft calendar extension for an open phase after "No / not yet". */
    private void extendPhaseHoldThrough(java.time.LocalDate holdThrough) {
        if (programId == null || holdThrough == null) return;
        android.content.SharedPreferences prefs =
                getSharedPreferences(PREFS_PHASE_HOLD, MODE_PRIVATE);
        String existing = prefs.getString(programId, null);
        java.time.LocalDate keep = holdThrough;
        java.time.LocalDate prev = parseDateOrNull(existing);
        if (prev != null && prev.isAfter(keep)) keep = prev;
        prefs.edit().putString(programId, keep.toString()).apply();
        Intent result = new Intent();
        result.putExtra("milestoneChanged", true);
        setResult(RESULT_OK, result);
        Toast.makeText(this,
                "Phase stays open through " + keep + ". Ask again on the next check day.",
                Toast.LENGTH_SHORT).show();
    }

    public static java.time.LocalDate readPhaseHoldThrough(android.content.Context context,
                                                           String programId) {
        if (context == null || programId == null) return null;
        String raw = context.getSharedPreferences(PREFS_PHASE_HOLD, MODE_PRIVATE)
                .getString(programId, null);
        if (raw == null || raw.isEmpty()) return null;
        try {
            return java.time.LocalDate.parse(raw);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void savePhaseDate(java.util.Map<String, Object> update) {
        if (previewMode) return;
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null || programId == null || programId.isEmpty()
                || update == null || update.isEmpty()) {
            return;
        }

        LocalDataManager.getInstance(this)
        .updateProgramFields(currentUser.getUid(), programId, update)
        .addOnSuccessListener(unused -> {
            if (update.containsKey("phase3Date")) phase3Date = String.valueOf(update.get("phase3Date"));
            if (update.containsKey("phase4Date")) phase4Date = String.valueOf(update.get("phase4Date"));
            if (update.containsKey("phase5Date")) phase5Date = String.valueOf(update.get("phase5Date"));
            // Confirmed transition replaces any soft "not yet" hold on the calendar.
            getSharedPreferences(PREFS_PHASE_HOLD, MODE_PRIVATE).edit().remove(programId).apply();
            Intent result = new Intent();
            result.putExtra("milestoneChanged", true);
            setResult(RESULT_OK, result);
            if (isFinishing() || isDestroyed()) return;
            refreshTaskList();
            // Allow a follow-up prompt only after an explicit Yes (new phase may unlock).
            statusPromptsConsumed = false;
            tryAskStatusPrompts();
        }).addOnFailureListener(error -> Toast.makeText(this,
                "Could not record phase date: " + error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private interface SurveyAnswer {
        void onAnswered(String chosenDate);
    }

    private void showSurveyDialog(String title, String question, String hint, boolean pickDate,
            java.time.LocalDate minDate, java.time.LocalDate maxDate,
            SurveyAnswer onYes, Runnable onNotYet) {
        if (isFinishing() || isDestroyed()) return;
        if (statusPromptShowing) return;
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_phase_survey, null);
        TextView titleView = view.findViewById(R.id.surveyTitle);
        TextView questionView = view.findViewById(R.id.surveyQuestion);
        TextView hintView = view.findViewById(R.id.surveyHint);
        TextView dateView = view.findViewById(R.id.surveyDate);
        MaterialButton btnNotYet = view.findViewById(R.id.btnSurveyNotYet);
        MaterialButton btnYes = view.findViewById(R.id.btnSurveyYes);
        titleView.setText(title);
        questionView.setText(question);
        if (hint != null && !hint.isEmpty()) {
            hintView.setText(hint);
            hintView.setVisibility(View.VISIBLE);
        }
        final String[] chosen = {maxDate == null ? null : maxDate.toString()};
        if (pickDate && maxDate != null) {
            dateView.setVisibility(View.VISIBLE);
            dateView.setText("Transplant date\n" + chosen[0]);
            dateView.setOnClickListener(v -> {
                DatePickerDialog picker = new DatePickerDialog(this, (pickerView, year, month, day) -> {
                    chosen[0] = java.time.LocalDate.of(year, month + 1, day).toString();
                    dateView.setText("Transplant date\n" + chosen[0]);
                }, maxDate.getYear(), maxDate.getMonthValue() - 1, maxDate.getDayOfMonth());
                Calendar max = Calendar.getInstance();
                max.set(maxDate.getYear(), maxDate.getMonthValue() - 1, maxDate.getDayOfMonth(), 23, 59, 59);
                max.set(Calendar.MILLISECOND, 999);
                try {
                    picker.getDatePicker().setMaxDate(max.getTimeInMillis());
                    if (minDate != null && !minDate.isAfter(maxDate)) {
                        Calendar min = Calendar.getInstance();
                        min.set(minDate.getYear(), minDate.getMonthValue() - 1, minDate.getDayOfMonth(), 0, 0, 0);
                        min.set(Calendar.MILLISECOND, 0);
                        picker.getDatePicker().setMinDate(min.getTimeInMillis());
                    }
                } catch (RuntimeException ignored) {
                    // Keep the picker usable if a bound is rejected.
                }
                picker.show();
            });
        }
        AlertDialog dialog = new AlertDialog.Builder(this, R.style.CustomAlertDialog)
                .setView(view)
                .setCancelable(true)
                .setOnDismissListener(d -> {
                    statusPromptShowing = false;
                    if (activeStatusDialog == d) activeStatusDialog = null;
                })
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        btnNotYet.setOnClickListener(v -> {
            dialog.dismiss();
            if (onNotYet != null) onNotYet.run();
        });
        btnYes.setOnClickListener(v -> {
            dialog.dismiss();
            if (onYes != null) onYes.onAnswered(chosen[0]);
        });
        statusPromptShowing = true;
        activeStatusDialog = dialog;
        dialog.show();
    }

    private void showTransplantLeafDialog() {
        java.time.LocalDate viewed = parseDateOrNull(date);
        if (viewed == null) {
            Toast.makeText(this, "No date selected.", Toast.LENGTH_SHORT).show();
            return;
        }
        java.time.LocalDate next = viewed.plusDays(1);
        if (!transplantDayAllowed(next)) return;
        com.android.tomatoapp.task.data.PhaseTimeline.Question question =
                com.android.tomatoapp.task.data.PhaseTimeline.Question.Q1;
        showSurveyDialog("Work Program Milestone",
                com.android.tomatoapp.task.data.PhaseTimeline.questionText(question),
                null, false, null, null,
                ignored -> onPhaseYes(question, viewed),
                () -> snoozePhaseSurvey(question));
    }

    private void askPlantCount() {
        if (previewMode) return;
        if (programHasPlantCount) return;
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null || programId == null || programId.isEmpty()) return;

        EditText input = new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setTextColor(ContextCompat.getColor(this, R.color.text));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("How many plants did you transplant?")
                .setMessage("An estimate is fine. You can change it later in Milestones.")
                .setView(input)
                .setPositiveButton("Save", null)
                .setNegativeButton("Later", null)
                .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            long count;
            try {
                count = Long.parseLong(input.getText().toString().trim());
                if (count <= 0) throw new NumberFormatException();
            } catch (NumberFormatException error) {
                Toast.makeText(this, "Enter a whole number greater than 0.", Toast.LENGTH_SHORT).show();
                return;
            }
            java.util.Map<String, Object> update = new java.util.HashMap<>();
            update.put("plantCount", count);
            LocalDataManager.getInstance(this)
                    .updateProgramFields(currentUser.getUid(), programId, update)
                    .addOnSuccessListener(unused -> {
                        programHasPlantCount = true;
                        dialog.dismiss();
                    })
                    .addOnFailureListener(error -> Toast.makeText(this,
                            "Could not save plant count: " + error.getMessage(),
                            Toast.LENGTH_LONG).show());
        });
    }

    private boolean hasPositivePlantCount(Object value) {
        if (value instanceof Number) return ((Number) value).longValue() > 0;
        if (value == null) return false;
        try {
            return Long.parseLong(String.valueOf(value).trim()) > 0;
        } catch (NumberFormatException error) {
            return false;
        }
    }

    private void loadPersistedDailyState(FirebaseUser currentUser) {
        if (isNewProgram || currentUser == null || programId == null) {
            tryAskStatusPrompts();
            return;
        }
        if (taskRef == null || date == null || date.isEmpty()) {
            Toast.makeText(this, "Could not restore saved task state.", Toast.LENGTH_LONG).show();
            return;
        }

        taskRef.child(date).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot taskSnapshot) {
                String remote = taskSnapshot.getValue(String.class);
                if (remote != null && !remote.isEmpty()) {
                    showDayStatus(remote);
                } else {
                    showDayStatusFromRoom(currentUser);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.w("DailyTask", "Task status listener cancelled", error.toException());
                showDayStatusFromRoom(currentUser);
            }
        });
    }

    private void showDayStatusFromRoom(FirebaseUser currentUser) {
        final String uid = currentUser == null ? null : currentUser.getUid();
        new Thread(() -> {
            TaskEntity local = uid == null ? null : findLocalTask(uid);
            final String status = local == null ? null : local.status;
            runOnUiThread(() -> {
                if (!isFinishing()) showDayStatus(status);
            });
        }).start();
    }

    private void showDayStatus(String status) {
        dayStatus = status;
        dayCompleted = isOnboardingCompletedDate() || "completed".equals(dayStatus);
        dayNumber = calculateDayNumber(startDate, date);
        if (dayNumber > 0 && maturityDays > 0) {
            refreshTaskList();
        } else {
            updateTaskCount();
            updateEmptyTaskState();
        }
        tryAskStatusPrompts();
    }

    private boolean isOnboardingCompletedDate() {
        if (startDate == null || date == null) return false;
        try {
            java.time.LocalDate viewedDate = java.time.LocalDate.parse(date);
            java.time.LocalDate placement = placementDate == null
                    ? null : java.time.LocalDate.parse(placementDate);
            if (com.android.tomatoapp.workprogram.data.ProgramHistory
                    .shouldTreatAsCompleted(viewedDate, placement)) {
                return true;
            }
            if (intakeStartPhase <= 1) return false;
            int phase = phaseNumber(viewedDate);
            return phase > 0 && phase <= intakeStartPhase
                    && (placement == null || viewedDate.isBefore(placement));
        } catch (RuntimeException error) {
            return false;
        }
    }

    private void refreshTaskList() {
        taskList = getScheduledTasksForDate();
        appendDetectionActionTasks(taskList);
        boolean wasCompleted = dayCompleted;
        checkedTasks = new boolean[taskList.size()];
        for (int i = 0; i < taskList.size(); i++) {
            TaskModel task = taskList.get(i);
            DetectionActionEntity action = detectionActionsById.get(task.id);
            if (action != null && ("completed".equals(action.status) || "skipped".equals(action.status))) {
                checkedTasks[i] = true;
            } else if (wasCompleted && isCountedTask(task) && action == null) {
                checkedTasks[i] = true;
            }
        }
        taskAdapter = new TaskAdapter(taskList);
        taskRecyclerView.setItemAnimator(null);
        taskRecyclerView.setAdapter(taskAdapter);
        updateTaskCount();
        updateEmptyTaskState();
        applyIntakeSkipNotice();
        updatePhaseNoticeBanner();
        loadOverdueTasks();
        fitTaskListCard();
    }

    /**
     * Shrink the task list card to its content when short; cap height and enable
     * internal scrolling when content would push actions off-screen.
     */
    private void fitTaskListCard() {
        if (taskListCard == null || taskRecyclerView == null || contentColumn == null) return;
        taskRecyclerView.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            int columnH = contentColumn.getHeight();
            if (columnH <= 0) {
                contentColumn.post(this::fitTaskListCard);
                return;
            }
            int titleH = taskSectionTitle != null ? taskSectionTitle.getHeight() : 0;
            int titleMargins = 0;
            if (taskSectionTitle != null
                    && taskSectionTitle.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams tm =
                        (ViewGroup.MarginLayoutParams) taskSectionTitle.getLayoutParams();
                titleMargins = tm.topMargin + tm.bottomMargin;
            }
            int actionsH = actionsScroll != null ? actionsScroll.getHeight() : 0;
            int cardBottomMargin = 0;
            if (taskListCard.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                cardBottomMargin =
                        ((ViewGroup.MarginLayoutParams) taskListCard.getLayoutParams()).bottomMargin;
            }
            // Leave room for title + actions; spacer absorbs the rest outside the card.
            int maxCardH = columnH - titleH - titleMargins - actionsH - cardBottomMargin;
            int minCardH = (int) (120 * getResources().getDisplayMetrics().density);
            if (maxCardH < minCardH) maxCardH = minCardH;

            int width = taskRecyclerView.getWidth();
            if (width <= 0) {
                width = contentColumn.getWidth()
                        - contentColumn.getPaddingLeft() - contentColumn.getPaddingRight()
                        - (int) (32 * getResources().getDisplayMetrics().density);
            }
            int contentH = measureTaskRecyclerContentHeight(width);
            int bannerH = 0;
            if (missedDayBanner != null && missedDayBanner.getVisibility() == View.VISIBLE) {
                bannerH += missedDayBanner.getHeight();
                if (missedDayBanner.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                    bannerH += ((ViewGroup.MarginLayoutParams) missedDayBanner.getLayoutParams())
                            .bottomMargin;
                }
            }
            if (phaseNoticeBanner != null && phaseNoticeBanner.getVisibility() == View.VISIBLE) {
                bannerH += phaseNoticeBanner.getHeight();
                if (phaseNoticeBanner.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                    bannerH += ((ViewGroup.MarginLayoutParams) phaseNoticeBanner.getLayoutParams())
                            .bottomMargin;
                }
            }
            int innerPad = (int) (20 * getResources().getDisplayMetrics().density);
            int needed = contentH + bannerH + innerPad;

            ViewGroup.LayoutParams cardLp = taskListCard.getLayoutParams();
            ViewGroup.LayoutParams rvLp = taskRecyclerView.getLayoutParams();
            if (cardLp == null || rvLp == null) return;

            if (needed <= maxCardH) {
                cardLp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                rvLp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                taskRecyclerView.setNestedScrollingEnabled(false);
            } else {
                cardLp.height = maxCardH;
                rvLp.height = Math.max(minCardH, maxCardH - bannerH - innerPad);
                taskRecyclerView.setNestedScrollingEnabled(true);
            }
            taskListCard.setLayoutParams(cardLp);
            taskRecyclerView.setLayoutParams(rvLp);
        });
    }

    private int measureTaskRecyclerContentHeight(int width) {
        if (taskAdapter == null || width <= 0) return 0;
        int widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
        int heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        int total = 0;
        int count = taskAdapter.getItemCount();
        for (int i = 0; i < count; i++) {
            int viewType = taskAdapter.getItemViewType(i);
            RecyclerView.ViewHolder holder = taskAdapter.createViewHolder(taskRecyclerView, viewType);
            taskAdapter.onBindViewHolder(holder, i);
            ViewGroup.LayoutParams lp = holder.itemView.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                int childWidth = Math.max(0, width - mlp.leftMargin - mlp.rightMargin);
                int childWidthSpec = View.MeasureSpec.makeMeasureSpec(childWidth, View.MeasureSpec.EXACTLY);
                holder.itemView.measure(childWidthSpec, heightSpec);
                total += holder.itemView.getMeasuredHeight() + mlp.topMargin + mlp.bottomMargin;
            } else {
                holder.itemView.measure(widthSpec, heightSpec);
                total += holder.itemView.getMeasuredHeight();
            }
        }
        total += taskRecyclerView.getPaddingTop() + taskRecyclerView.getPaddingBottom();
        return total;
    }

    private void appendDetectionActionTasks(List<TaskModel> tasks) {
        detectionActionsById.clear();
        if (isNewProgram || programId == null || date == null) return;
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) return;
        List<DetectionActionEntity> actions = LocalDataManager.getInstance(this)
                .getDetectionActionsForDate(currentUser.getUid(), programId, date);
        for (DetectionActionEntity action : actions) {
            if (action == null || action.id == null) continue;
            detectionActionsById.put(action.id, action);
            String phaseLabel = "From disease scan";
            if (action.diseaseLabel != null && !action.diseaseLabel.isEmpty()) {
                phaseLabel = "Scan: " + action.diseaseLabel;
            }
            // SCAN type keeps scheduled MAIN tasks visible in their own section.
            tasks.add(new TaskModel(
                    action.id,
                    action.title != null ? action.title : "Scan follow-up",
                    "Disease scan",
                    "pest",
                    dayNumber,
                    phaseLabel,
                    action.dueDate,
                    action.dueDate,
                    "SCAN",
                    action.details
            ));
        }
    }

    private void updateEmptyTaskState() {
        boolean empty = taskList.isEmpty() || getActionTaskCount() == 0;
        if (taskSectionTitle != null) {
            taskSectionTitle.setText(empty
                    ? "No tasks unlocked for this date. Record the next milestone when it is due."
                    : "Today's Growth Plan");
        }
        if (btnComplete != null) btnComplete.setEnabled(!empty && getActionTaskCount() > 0);
        if (btnSkip != null) btnSkip.setEnabled(!empty && getActionTaskCount() > 0);

        applyPreviewLock();
        updateMissedBanner();
    }

    private void updateMissedBanner() {
        if (missedDayBanner == null) return;
        boolean show = !previewMode && isViewedDateMissed();
        missedDayBanner.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            missedDayBanner.setText("This day was missed. Complete it late or skip it with a reason.");
        }
        fitTaskListCard();
    }

    private boolean isViewedDateMissed() {
        if (previewMode || date == null || dayCompleted) return false;
        if ("completed".equals(dayStatus) || "skipped".equals(dayStatus)) return false;
        try {
            java.time.LocalDate viewed = java.time.LocalDate.parse(date);
            java.time.LocalDate today = AppClock.today(this);
            int phase = phaseNumber(viewed);
            return ProgramHistory.isEligibleForMissed(
                    viewed, parseDateOrNull(placementDate), today, phase, intakeStartPhase,
                    getActionTaskCount() > 0);
        } catch (RuntimeException error) {
            return false;
        }
    }

    private int phaseNumber(java.time.LocalDate day) {
        if (day == null || startDate == null) return 0;
        try {
            return currentTimeline().phaseOf(day);
        } catch (RuntimeException error) {
            return 0;
        }
    }

    private com.android.tomatoapp.task.data.PhaseTimeline currentTimeline() {
        return new com.android.tomatoapp.task.data.PhaseTimeline(
                parseDateOrNull(startDate), parseDateOrNull(sowingDate),
                parseDateOrNull(transplantDate), parseDateOrNull(phase3Date),
                parseDateOrNull(phase4Date), parseDateOrNull(phase5Date),
                parseDateOrNull(stopDate));
    }

    private void loadOverdueTasks() {
        overdueTasks.clear();
        if (taskAdapter != null) taskAdapter.setOverdue(overdueTasks);
        if (previewMode || isNewProgram || programId == null || date == null || startDate == null) return;
        java.time.LocalDate today = AppClock.today(this);
        java.time.LocalDate viewed;
        try {
            viewed = java.time.LocalDate.parse(date);
        } catch (RuntimeException error) {
            return;
        }
        if (!viewed.equals(today)) return;
        final String uid = FirebaseAuth.getInstance().getCurrentUser() == null
                ? null : FirebaseAuth.getInstance().getCurrentUser().getUid();
        final String pid = programId;
        final DatabaseReference tasks = taskRef;
        new Thread(() -> {
            java.util.Map<String, String> statuses = new java.util.HashMap<>();
            if (uid != null) {
                for (TaskEntity task : LocalDataManager.getInstance(DailyTask.this).getTasksFromLocal(uid, pid)) {
                    if (task.dateKey != null && task.status != null) {
                        statuses.put(task.dateKey, task.status);
                    }
                }
            }
            if (LocalDataManager.isOnline(DailyTask.this) && tasks != null) {
                try {
                    DataSnapshot snapshot = com.google.android.gms.tasks.Tasks.await(tasks.get());
                    java.util.Map<String, String> remote = new java.util.HashMap<>();
                    for (DataSnapshot child : snapshot.getChildren()) {
                        String key = child.getKey();
                        String status = child.getValue(String.class);
                        if (key != null && status != null) remote.put(key, status);
                    }
                    for (java.util.Map.Entry<String, String> entry : remote.entrySet()) {
                        statuses.put(entry.getKey(), entry.getValue());
                    }
                } catch (Exception ignored) { }
            }
            List<OverdueTask> late = collectOverdue(today, statuses);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                overdueTasks.clear();
                overdueTasks.addAll(late);
                if (taskAdapter != null) taskAdapter.setOverdue(overdueTasks);
            });
        }).start();
    }

    private List<OverdueTask> collectOverdue(java.time.LocalDate today,
                                             java.util.Map<String, String> statuses) {
        List<OverdueTask> late = new ArrayList<>();
        java.time.LocalDate start;
        try {
            start = java.time.LocalDate.parse(startDate);
        } catch (RuntimeException error) {
            return late;
        }
        java.time.LocalDate placement = parseDateOrNull(placementDate);
        java.util.LinkedHashMap<String, ScheduledTask> carry = new java.util.LinkedHashMap<>();
        for (java.time.LocalDate day = start; day.isBefore(today); day = day.plusDays(1)) {
            String status = statuses.get(day.toString());
            if ("completed".equals(status) || "skipped".equals(status)) {
                if (!"skipped".equals(status)) continue;
            }
            boolean skipped = "skipped".equals(status);
            boolean missed = !skipped && !"completed".equals(status)
                    && ProgramHistory.isEligibleForMissed(
                    day, placement, today, phaseNumber(day), intakeStartPhase,
                    scheduledCountable(day) > 0);
            if (!missed && !skipped) continue;
            for (ScheduledTask task : oneTimeMainTasks(day)) {
                if (task.id != null && !carry.containsKey(task.id)) carry.put(task.id, task);
            }
        }
        java.time.LocalDate transplant = parseDateOrNull(transplantDate);
        int todayPhase = phaseNumber(today);
        for (ScheduledTask task : carry.values()) {
            if (task.endDate == null || !today.isAfter(task.endDate)) continue;
            if (windowCompleted(task, statuses, placement)) continue;
            // A window cut short by the next phase still shows on that next phase.
            if (todayPhase <= 0 || (todayPhase != task.phase && todayPhase != task.phase + 1)) continue;
            String detail = "Late";
            if (transplant != null && task.startDate != null) {
                long from = java.time.temporal.ChronoUnit.DAYS.between(transplant, task.startDate);
                long to = java.time.temporal.ChronoUnit.DAYS.between(transplant, task.endDate);
                long now = java.time.temporal.ChronoUnit.DAYS.between(transplant, today);
                detail = detail + "\nWas due DAT " + from + "-" + to + ", today is DAT " + now;
            }
            late.add(new OverdueTask(task.title, detail));
        }
        return late;
    }

    private boolean windowCompleted(ScheduledTask task, java.util.Map<String, String> statuses,
                                    java.time.LocalDate placement) {
        if (task.startDate == null || task.endDate == null) return false;
        for (java.time.LocalDate day = task.startDate; !day.isAfter(task.endDate); day = day.plusDays(1)) {
            if (ProgramHistory.shouldTreatAsCompleted(day, placement)) return true;
            if ("completed".equals(statuses.get(day.toString()))) return true;
        }
        return false;
    }

    private int scheduledCountable(java.time.LocalDate day) {
        int count = 0;
        try {
            TomatoWorkProgramScheduler.Input input = schedulerInput(day);
            for (TaskModel task : TomatoWorkProgramScheduler.getTasksForDate(input, day)) {
                if ("MAIN".equals(task.type) || "MAINTENANCE".equals(task.type)
                        || "SCAN".equals(task.type)) count++;
            }
        } catch (RuntimeException ignored) { }
        return count;
    }

    private List<ScheduledTask> oneTimeMainTasks(java.time.LocalDate day) {
        List<ScheduledTask> found = new ArrayList<>();
        try {
            for (ScheduledTask task : TomatoWorkProgramScheduler.generate(schedulerInput(day), day)) {
                if (!task.occursOn(day)) continue;
                if (task.type != TaskTemplate.Type.MAIN) continue;
                if (task.frequencyDays != 0) continue;
                found.add(task);
            }
        } catch (RuntimeException ignored) { }
        return found;
    }

    private TomatoWorkProgramScheduler.Input schedulerInput(java.time.LocalDate current) {
        java.time.LocalDate planting = java.time.LocalDate.parse(startDate);
        java.time.LocalDate sowing = parseDateOrNull(sowingDate);
        java.time.LocalDate seeds = parseDateOrNull(seedsConfirmedDate);
        java.time.LocalDate stop = parseDateOrNull(stopDate);
        double area = getIntent().getDoubleExtra("farmAreaHectares", 1.0);
        return new TomatoWorkProgramScheduler.Input(
                planting, area, growthHabit, seeds, sowing, parseDateOrNull(transplantDate), stop, current,
                TomatoWorkProgramScheduler.DEFAULT_HECTARES_PER_PLOWING_DAY, 0,
                parseDateOrNull(phase3Date), parseDateOrNull(phase4Date), parseDateOrNull(phase5Date));
    }

    private void applyIntakeSkipNotice() {
        if (intakeStartPhase <= 1 || startDate == null || date == null) return;
        int phase;
        try {
            phase = TaskSchedule.getPhaseNumber(
                    java.time.LocalDate.parse(startDate),
                    transplantDate == null ? null : java.time.LocalDate.parse(transplantDate),
                    stopDate == null ? null : java.time.LocalDate.parse(stopDate),
                    java.time.LocalDate.parse(date),
                    phase3Date == null ? null : java.time.LocalDate.parse(phase3Date),
                    phase4Date == null ? null : java.time.LocalDate.parse(phase4Date),
                    phase5Date == null ? null : java.time.LocalDate.parse(phase5Date));
        } catch (RuntimeException error) {
            return;
        }
        if (phase >= intakeStartPhase) return;
        if (taskSectionTitle != null) {
            taskSectionTitle.setText("Tasks for earlier phases are already marked completed. You can still log expenses for work already done.");
        }
        if (btnComplete != null) btnComplete.setEnabled(false);
        if (btnSkip != null) btnSkip.setEnabled(false);
        if (btnDailyExpenses != null) btnDailyExpenses.setEnabled(!isNewProgram);
    }

    private void openMonitoring() {
        if (isNewProgram || programId == null) {
            Toast.makeText(this, "Save the work program to log monitoring entries.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (dayNumber <= 0 || maturityDays <= 0) {
            Toast.makeText(this, "Monitoring unavailable for this date.", Toast.LENGTH_SHORT).show();
            return;
        }
        int phaseNumber;
        try {
            phaseNumber = TaskSchedule.getPhaseNumber(java.time.LocalDate.parse(startDate),
                    transplantDate == null ? null : java.time.LocalDate.parse(transplantDate),
                    stopDate == null ? null : java.time.LocalDate.parse(stopDate),
                    java.time.LocalDate.parse(date),
                    phase3Date == null ? null : java.time.LocalDate.parse(phase3Date),
                    phase4Date == null ? null : java.time.LocalDate.parse(phase4Date),
                    phase5Date == null ? null : java.time.LocalDate.parse(phase5Date));
        } catch (RuntimeException error) {
            Toast.makeText(this, "Monitoring unavailable for this date.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (phaseNumber <= 0) return;
        Intent intent = new Intent(this, PlantMonitoringActivity.class);
        intent.putExtra(PlantMonitoringActivity.EXTRA_PROGRAM_ID, programId);
        intent.putExtra(PlantMonitoringActivity.EXTRA_CULTIVAR, cultivar);
        intent.putExtra(PlantMonitoringActivity.EXTRA_PHASE, phaseNumber);
        intent.putExtra(PlantMonitoringActivity.EXTRA_SELECTED_DATE, date);
        startActivity(intent);
    }

    private void openDailyExpenses() {
        if (isNewProgram || programId == null) {
            Toast.makeText(this, "Save the work program to log daily expenses.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (cultivar == null || date == null || startDate == null) {
            Toast.makeText(this, "Missing required information.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(this, DailyExpensesActivity.class);
        intent.putExtra("programId", programId);
        intent.putExtra("cultivar", cultivar);
        intent.putExtra("date", date);
        intent.putExtra("programStartDate", startDate);
        startActivity(intent);
    }

    /** Show Record Harvest once fruiting/harvest phase is open and the program is not stopped. */
    private void updateHarvestButtonVisibility() {
        if (btnRecordHarvest == null) return;
        boolean canHarvest = !previewMode && !isNewProgram && programId != null
                && stopDate == null
                && (phase5Date != null || harvestDate != null || phase4Date != null);
        btnRecordHarvest.setVisibility(canHarvest ? View.VISIBLE : View.GONE);
        btnRecordHarvest.setEnabled(canHarvest);
    }

    /**
     * When the farmer opens the calendar day that was saved as first harvest date,
     * show the record-pick dialog (instead of only when choosing the date).
     */
    private void maybePromptHarvestPickForViewedDay() {
        if (harvestPickPromptShown || previewMode || isFinishing() || isDestroyed()) return;
        if (isNewProgram || programId == null || date == null || harvestDate == null) return;
        if (stopDate != null) return;
        if (!date.equals(harvestDate)) return;
        harvestPickPromptShown = true;
        taskRecyclerView.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            showRecordHarvestDialog();
        });
    }

    private void showRecordHarvestDialog() {
        if (previewMode || isFinishing() || isDestroyed()) return;
        if (isNewProgram || programId == null) {
            Toast.makeText(this, "Save the work program first.", Toast.LENGTH_SHORT).show();
            return;
        }
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.setPadding(pad, pad / 2, pad, 0);

        final EditText kgInput = new EditText(this);
        kgInput.setHint("Quantity harvested (kg)");
        kgInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        layout.addView(kgInput);

        final EditText priceInput = new EditText(this);
        priceInput.setHint("Selling price per kg (₱)");
        priceInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        layout.addView(priceInput);

        final EditText notesInput = new EditText(this);
        notesInput.setHint("Notes (optional)");
        layout.addView(notesInput);

        TextView hint = new TextView(this);
        hint.setPadding(0, pad / 2, 0, 0);
        hint.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        hint.setText("Each pick is saved to Finance. Keep recording while plants still have fruit.");
        layout.addView(hint);

        final String pickDate = date != null ? date
                : (AppClock.today(this) != null ? AppClock.today(this).toString() : null);

        new AlertDialog.Builder(this)
                .setTitle("Record harvest pick")
                .setMessage("Date: " + (pickDate != null ? pickDate : "today"))
                .setView(layout)
                .setPositiveButton("Save", (d, which) -> {
                    double kg;
                    double price;
                    try {
                        kg = Double.parseDouble(kgInput.getText().toString().trim());
                        String priceText = priceInput.getText().toString().trim();
                        price = priceText.isEmpty() ? 0 : Double.parseDouble(priceText);
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, "Enter a valid kg amount.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (kg <= 0) {
                        Toast.makeText(this, "Quantity must be greater than 0.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (pickDate == null) {
                        Toast.makeText(this, "Missing harvest date.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (harvestDate == null) {
                        harvestDate = pickDate;
                        java.util.Map<String, Object> update = new java.util.HashMap<>();
                        update.put("harvestDate", pickDate);
                        LocalDataManager.getInstance(this)
                                .updateProgramFields(user.getUid(), programId, update);
                    }
                    String notes = notesInput.getText() != null
                            ? notesInput.getText().toString().trim() : "";
                    LocalDataManager.getInstance(this).saveHarvestLog(
                            user.getUid(), programId, pickDate, kg, price, notes,
                            new LocalDataManager.LocalWriteCallback() {
                                @Override
                                public void onSuccess() {
                                    if (isFinishing() || isDestroyed()) return;
                                    Toast.makeText(DailyTask.this,
                                            String.format(Locale.getDefault(),
                                                    "Saved %.1f kg (₱%,.0f)", kg, kg * price),
                                            Toast.LENGTH_SHORT).show();
                                    updateHarvestButtonVisibility();
                                    showProgramInsights();
                                }

                                @Override
                                public void onFailure(Exception error) {
                                    if (isFinishing() || isDestroyed()) return;
                                    Toast.makeText(DailyTask.this,
                                            "Could not save harvest: " + error.getMessage(),
                                            Toast.LENGTH_LONG).show();
                                }
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Checks remaining Daily Task items and detection actions for this harvest-end day. */
    private void autoCompleteScheduledTasksForHarvestEnd() {
        if (checkedTasks != null) {
            for (int i = 0; i < checkedTasks.length && i < taskList.size(); i++) {
                if (isCountedTask(taskList.get(i))) {
                    checkedTasks[i] = true;
                }
            }
        }
        persistCheckedDetectionActionStatuses();
        if (taskAdapter != null) {
            taskAdapter.notifyDataSetChanged();
        }
    }

    /** End-of-program yield/income report from recorded harvests and logged expenses. */
    private void showHarvestEndReportThenFinish() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || programId == null) {
            finishMilestoneSave();
            return;
        }
        final String uid = user.getUid();
        new Thread(() -> {
            LocalDataManager ldm = LocalDataManager.getInstance(this);
            double totalKg = ldm.sumLocalHarvestKg(uid, programId);
            double totalIncome = ldm.sumLocalHarvestIncome(uid, programId);
            double totalExpenses = ldm.sumLocalDailyExpenses(uid, programId);
            WorkProgramEntity program = ldm.getWorkProgramById(programId);
            double area = program != null ? program.areaSize : 0;
            int plants = program != null ? program.plantCount : 0;
            String start = program != null && program.startingDate != null
                    ? program.startingDate : (startDate != null ? startDate : "—");
            double perHa = area > 0 ? totalKg / area : totalKg;
            double net = totalIncome - totalExpenses;
            int picks = ldm.getHarvestLogsFromLocal(uid, programId).size();
            // Keep program yield/finance totals aligned for Finance, Analytics, and export.
            java.util.Map<String, Object> update = new java.util.HashMap<>();
            update.put("totalYield", totalKg);
            update.put("actualYield", perHa);
            update.put("actualYieldPerHa", null);
            update.put("estimatedYieldPerHa", null);
            update.put("adjustedIncome", totalIncome);
            update.put("adjustedExpenses", totalExpenses);
            update.put("loggedExpenses", totalExpenses);
            update.put("loggedExpensesTotal", totalExpenses);
            if (stopDate != null) update.put("harvestDate",
                    harvestDate != null ? harvestDate : stopDate);
            ldm.updateProgramFields(uid, programId, update);

            String message = String.format(Locale.getDefault(),
                    "Cultivar: %s\n"
                            + "Start date: %s\n"
                            + "Area: %s ha\n"
                            + "Plants planted: %s\n"
                            + "Harvest picks: %d\n"
                            + "Total harvest: %,.1f kg%s\n"
                            + "Gross harvest income: ₱%,.0f\n"
                            + "Logged expenses: ₱%,.0f\n"
                            + "Actual net income: ₱%,.0f\n\n"
                            + "Saved for Finance and Analytics exports.",
                    cultivar != null ? cultivar : "—",
                    start,
                    area > 0 ? String.format(Locale.getDefault(), "%,.3f", area) : "—",
                    plants > 0 ? String.format(Locale.getDefault(), "%,d", plants) : "—",
                    picks,
                    totalKg,
                    area > 0 ? String.format(Locale.getDefault(), " (%,.0f kg/ha)", perHa) : "",
                    totalIncome,
                    totalExpenses,
                    net);

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                updateHarvestButtonVisibility();
                new AlertDialog.Builder(this)
                        .setTitle("Production summary")
                        .setMessage(message)
                        .setPositiveButton("OK", (d, which) -> finishMilestoneSave())
                        .setCancelable(false)
                        .show();
            });
        }).start();
    }

    private java.time.LocalDate parseDateOrNull(String v) {
        try { return v == null || v.isEmpty() ? null : java.time.LocalDate.parse(v); }
        catch (RuntimeException e) { return null; }
    }

    private boolean isMilestoneHistory(TaskModel task) {
        if (task.details != null && (task.details.contains("confirmed on this date")
                || task.details.contains("recorded on this date")
                || task.details.contains("sown on this date"))) {
            return true;
        }
        return "stop-indicator".equals(task.id) && date != null && date.equals(stopDate);
    }

    private void confirmMilestone(TaskModel task) {
        if (previewMode) return;
        if (statusPromptShowing) return;
        if (date == null) {
            Toast.makeText(this, "No date selected.", Toast.LENGTH_SHORT).show();
            return;
        }
        if ("stop-indicator".equals(task.id)) {
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle("End harvesting?")
                    .setMessage("Have you finished harvesting all remaining fruit (or have the plants died)? "
                            + "This ends the work program and shows a yield and income report from your recorded harvests and expenses.")
                    .setPositiveButton("Yes, harvesting complete",
                            (d, which) -> saveMilestone("stopDate", date))
                    .setNeutralButton("Record another pick", (d, which) -> showRecordHarvestDialog())
                    .setNegativeButton("Not yet", null)
                    .setOnDismissListener(d -> {
                        statusPromptShowing = false;
                        if (activeStatusDialog == d) activeStatusDialog = null;
                    })
                    .create();
            statusPromptShowing = true;
            activeStatusDialog = dialog;
            dialog.show();
            return;
        }
        String field;
        if ("milestone-seeds".equals(task.id)) {
            field = "seedsConfirmedDate";
        } else if ("milestone-sowing".equals(task.id)) {
            field = "sowingDate";
        } else if ("milestone-transplant".equals(task.id)) {
            showTransplantLeafDialog();
            return;
        } else {
            Toast.makeText(this, "Unknown milestone.", Toast.LENGTH_SHORT).show();
            return;
        }
        saveMilestone(field, date);
    }


    private int calculateDayNumber(String startDate, String currentDate) {
        try {
            Date start = sdf.parse(startDate);
            Date current = sdf.parse(currentDate);
            if (start == null || current == null) return -1;

            long diff = current.getTime() - start.getTime();
            return (int) (diff / (1000 * 60 * 60 * 24)) + 1;
        } catch (ParseException e) {
            e.printStackTrace();
            return -1;
        }
    }

    // RecyclerView Adapter
    private class TaskAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final List<TaskModel> tasks;
        private final List<Object> rows = new ArrayList<>();
        private final List<OverdueTask> overdue = new ArrayList<>();
        private final java.util.Set<Integer> expandedTasks = new java.util.HashSet<>();
        /** Task-list index → section title shown on that first task card. */
        private final java.util.Map<Integer, String> inlineHeaders = new java.util.HashMap<>();
        /** Task-list index → "done/all completed" for that section. */
        private final java.util.Map<Integer, String> inlineCounts = new java.util.HashMap<>();

        TaskAdapter(List<TaskModel> tasks) {
            this.tasks = tasks;
            rebuildRows();
        }

        void setOverdue(List<OverdueTask> items) {
            overdue.clear();
            if (items != null) overdue.addAll(items);
            rebuildRows();
            notifyDataSetChanged();
            fitTaskListCard();
        }

        private void rebuildRows() {
            rows.clear();
            inlineHeaders.clear();
            inlineCounts.clear();
            if (!overdue.isEmpty()) {
                // Transparent label row (no white patch); overdue items stay below.
                rows.add("Overdue (" + overdue.size() + ")");
                rows.addAll(overdue);
            }
            // All regular sections use inline labels on the first task card.
            addInlineSection("Milestones", "MILESTONE");
            addInlineSection("Main tasks", "MAIN");
            if (!hasType("MAIN") && (hasType("SCAN") || hasType("MAINTENANCE"))) {
                rows.add(EMPTY_MAIN_MARKER);
            }
            addInlineSection("Scan follow-ups", "SCAN");
            addInlineSection("Notes", "NOTE");
            addInlineSection("Maintenance tasks", "MAINTENANCE");
        }

        private boolean hasType(String type) {
            for (TaskModel task : tasks) {
                if (task != null && type.equals(task.type)) return true;
            }
            return false;
        }

        private void addInlineSection(String title, String type) {
            List<Integer> indexes = indexesOfTypes(type);
            if (indexes.isEmpty()) return;
            int first = indexes.get(0);
            // Notes / milestones are not completable checklist items — label only, no counters.
            if ("NOTE".equals(type) || "MILESTONE".equals(type)) {
                inlineHeaders.put(first, title);
            } else {
                inlineHeaders.put(first, title + " (" + indexes.size() + ")");
                int done = 0;
                for (int index : indexes) {
                    if (checkedTasks != null && index < checkedTasks.length && checkedTasks[index]) {
                        done++;
                    }
                }
                inlineCounts.put(first, done + "/" + indexes.size() + " completed");
            }
            rows.addAll(indexes);
        }

        private List<Integer> indexesOfTypes(String... types) {
            List<Integer> indexes = new ArrayList<>();
            for (int i = 0; i < tasks.size(); i++) {
                for (String type : types) {
                    if (type.equals(tasks.get(i).type)) {
                        indexes.add(i);
                        break;
                    }
                }
            }
            return indexes;
        }

        private static final int VIEW_HEADER = 0;
        private static final int VIEW_TASK = 1;
        private static final int VIEW_EMPTY = 2;
        /** Sentinel row for empty Main section (must not match a real section title). */
        private static final String EMPTY_MAIN_MARKER = "__empty_main__";

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            if (viewType == VIEW_HEADER) {
                return new HeaderViewHolder(inflater.inflate(R.layout.item_task_section_header, parent, false));
            }
            if (viewType == VIEW_EMPTY) {
                return new EmptyViewHolder(inflater.inflate(R.layout.item_task_section_header, parent, false));
            }
            return new TaskViewHolder(inflater.inflate(R.layout.item_task, parent, false));
        }

        @Override
        public int getItemViewType(int position) {
            Object row = rows.get(position);
            if (EMPTY_MAIN_MARKER.equals(row)) return VIEW_EMPTY;
            if (row instanceof String) return VIEW_HEADER;
            return VIEW_TASK;
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder rawHolder, int position) {
            Object row = rows.get(position);
            if (rawHolder instanceof HeaderViewHolder) {
                HeaderViewHolder holder = (HeaderViewHolder) rawHolder;
                String title = String.valueOf(row);
                holder.sectionTitle.setText(title);
                holder.sectionTitle.setTextColor(ContextCompat.getColor(
                        holder.itemView.getContext(), R.color.text));
                holder.sectionTitle.setAlpha(1f);
                holder.sectionTitle.setVisibility(View.VISIBLE);
                holder.itemView.setVisibility(View.VISIBLE);
                holder.itemView.setMinimumHeight(
                        (int) (40 * holder.itemView.getResources().getDisplayMetrics().density));
                boolean isAction = title.startsWith("Main tasks")
                        || title.startsWith("Scan follow-ups")
                        || title.startsWith("Maintenance tasks");
                holder.sectionCount.setVisibility(isAction ? View.VISIBLE : View.GONE);
                if (isAction) {
                    String sectionType = title.startsWith("Main tasks") ? "MAIN"
                            : title.startsWith("Scan follow-ups") ? "SCAN"
                            : "MAINTENANCE";
                    int done = 0;
                    int all = 0;
                    for (int i = 0; i < tasks.size() && i < checkedTasks.length; i++) {
                        if (sectionType.equals(tasks.get(i).type)) {
                            all++;
                            if (checkedTasks[i]) done++;
                        }
                    }
                    holder.sectionCount.setText(done + "/" + all + " completed");
                    holder.sectionCount.setTextColor(ContextCompat.getColor(
                            holder.itemView.getContext(), R.color.fresh_green));
                }
                return;
            }
            if (rawHolder instanceof EmptyViewHolder) {
                EmptyViewHolder holder = (EmptyViewHolder) rawHolder;
                holder.sectionTitle.setText("No main tasks scheduled today");
                holder.sectionTitle.setTextColor(ContextCompat.getColor(
                        holder.itemView.getContext(), R.color.muted));
                holder.sectionCount.setVisibility(View.GONE);
                return;
            }
            TaskViewHolder holder = (TaskViewHolder) rawHolder;
            if (row instanceof OverdueTask) {
                OverdueTask item = (OverdueTask) row;
                if (holder.inlineSectionHeader != null) {
                    holder.inlineSectionHeader.setVisibility(View.GONE);
                }
                holder.taskName.setText(item.name);
                holder.taskSubtext.setText(item.detail);
                holder.taskSubtext.setMovementMethod(null);
                holder.taskSubtext.setLinksClickable(false);
                holder.taskIcon.setBackground(ContextCompat.getDrawable(
                        holder.itemView.getContext(), R.drawable.circle_green));
                holder.milestoneAction.setVisibility(View.GONE);
                holder.taskCheckbox.setVisibility(View.GONE);
                holder.taskCheckbox.setOnCheckedChangeListener(null);
                holder.itemView.setOnClickListener(null);
                holder.taskName.setAlpha(1.0f);
                holder.taskSubtext.setAlpha(1.0f);
                return;
            }
            int taskIndex = (Integer) row;
            TaskModel task = tasks.get(taskIndex);
            if (holder.inlineSectionHeader != null) {
                String inlineTitle = inlineHeaders.get(taskIndex);
                if (inlineTitle != null) {
                    holder.inlineSectionHeader.setVisibility(View.VISIBLE);
                    holder.inlineSectionTitle.setText(inlineTitle);
                    holder.inlineSectionTitle.setTextColor(ContextCompat.getColor(
                            holder.itemView.getContext(), R.color.text));
                    String count = inlineCounts.get(taskIndex);
                    if (count != null && holder.inlineSectionCount != null) {
                        holder.inlineSectionCount.setVisibility(View.VISIBLE);
                        holder.inlineSectionCount.setText(count);
                    } else if (holder.inlineSectionCount != null) {
                        holder.inlineSectionCount.setVisibility(View.GONE);
                    }
                } else {
                    holder.inlineSectionHeader.setVisibility(View.GONE);
                }
            }
            holder.taskName.setText(task.taskName);

            final boolean expanded = expandedTasks.contains(taskIndex);
            final boolean hasGuide = com.android.tomatoapp.task.data.TaskKnowledgeBase.has(task.id);
            StringBuilder detail = new StringBuilder();
            if (expanded) {
                if (task.category != null && !task.category.isEmpty()) {
                    detail.append(task.category);
                }
                if (task.phase != null && !task.phase.isEmpty()) {
                    if (detail.length() > 0) detail.append(" • ");
                    detail.append(task.phase);
                }
                if (task.startDate != null && task.endDate != null
                        && !task.startDate.equals(task.endDate)) {
                    if (detail.length() > 0) detail.append(" • ");
                    detail.append(task.startDate).append(" to ").append(task.endDate);
                }
                if (task.details != null && !task.details.isEmpty()) {
                    if (detail.length() > 0) detail.append("\n\n");
                    detail.append(task.details);
                }
                if (hasGuide) {
                    String guide = com.android.tomatoapp.task.data.TaskKnowledgeBase.guide(task.id,
                            getIntent().getDoubleExtra("farmAreaHectares", 1.0), growthHabit,
                            parseDateOrNull(date), parseDateOrNull(transplantDate), parseDateOrNull(sowingDate));
                    if (guide != null && !guide.isEmpty()) {
                        if (detail.length() > 0) detail.append("\n\n");
                        detail.append(guide);
                    }
                }
            } else {
                detail.append("▸ Tap for details");
            }
            // Collapsed: keep short even cards. Expanded: show full guide text.
            holder.taskName.setMaxLines(expanded ? Integer.MAX_VALUE : 2);
            holder.taskName.setEllipsize(expanded ? null : android.text.TextUtils.TruncateAt.END);
            holder.taskSubtext.setMaxLines(expanded ? Integer.MAX_VALUE : 2);
            holder.taskSubtext.setEllipsize(expanded ? null : android.text.TextUtils.TruncateAt.END);
            holder.taskSubtext.setText(detail.toString());
            holder.taskSubtext.setVisibility(View.VISIBLE);
            if (expanded) {
                Linkify.addLinks(holder.taskSubtext, Linkify.WEB_URLS);
                holder.taskSubtext.setMovementMethod(LinkMovementMethod.getInstance());
                holder.taskSubtext.setLinksClickable(true);
            } else {
                holder.taskSubtext.setMovementMethod(null);
                holder.taskSubtext.setLinksClickable(false);
            }
            holder.itemView.setOnClickListener(v -> toggleExpanded(taskIndex));

            // Set icon based on task type
            int iconDrawable = getIconDrawable(task.iconType);
            holder.taskIcon.setBackground(ContextCompat.getDrawable(holder.itemView.getContext(), iconDrawable));

            boolean isNote = "NOTE".equals(task.type);
            boolean isMilestone = "MILESTONE".equals(task.type);
            boolean isScanAction = isDetectionActionTask(task);
            // Scan follow-ups stay editable after day complete so soft-warn "finish later" works.
            boolean checkboxLocked = previewMode || ((dayCompleted || isNote || isMilestone) && !isScanAction);
            holder.milestoneAction.setVisibility(isMilestone && !previewMode && !isMilestoneHistory(task)
                    ? View.VISIBLE : View.GONE);
            holder.milestoneAction.setOnClickListener(v -> confirmMilestone(task));
            holder.taskCheckbox.setEnabled(!checkboxLocked);
            holder.taskCheckbox.setVisibility(isNote || isMilestone ? View.GONE : View.VISIBLE);
            boolean checked = !isNote && !isMilestone
                    && checkedTasks != null
                    && taskIndex < checkedTasks.length
                    && checkedTasks[taskIndex];
            holder.taskCheckbox.setOnCheckedChangeListener(null);
            holder.taskCheckbox.setChecked(checked);

            final int bindIndex = taskIndex;
            holder.taskCheckbox.setOnCheckedChangeListener((buttonView, isChecked) -> {
                try {
                    if (isNote || isMilestone || previewMode) return;
                    if (dayCompleted && !isScanAction) return;
                    if (checkedTasks == null || bindIndex < 0 || bindIndex >= checkedTasks.length) return;
                    if (bindIndex >= taskList.size()) return;
                    checkedTasks[bindIndex] = isChecked;
                    applyCheckedStyle(holder.taskName, holder.taskSubtext, isChecked);
                    if (isScanAction) {
                        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
                        if (user != null) {
                            LocalDataManager.getInstance(DailyTask.this)
                                    .updateDetectionActionStatus(
                                            user.getUid(),
                                            task.id,
                                            isChecked ? "completed" : "pending");
                            taskRecyclerView.postDelayed(
                                    DailyTask.this::maybeReloadDetectionActions, 250);
                        }
                    }
                    updateTaskCount();
                    int countRow = rowIndexForTask(bindIndex);
                    if (countRow >= 0) notifyItemChanged(countRow);

                    // Post auto-complete so we are not finishing mid-callback (crash risk).
                    if (!dayCompleted && areAllTasksChecked() && !isNewProgram && taskRef != null) {
                        taskRecyclerView.post(() -> {
                            if (!isFinishing() && !isDestroyed() && areAllTasksChecked()) {
                                requestMarkAllTasksComplete();
                            }
                        });
                    }
                } catch (RuntimeException error) {
                    Log.e("DailyTask", "Checkbox update failed", error);
                }
            });

            applyCheckedStyle(holder.taskName, holder.taskSubtext, checked);
            holder.itemView.requestLayout();
        }

        private void toggleExpanded(int taskIndex) {
            if (!expandedTasks.remove(taskIndex)) expandedTasks.add(taskIndex);
            int row = rowIndexForTask(taskIndex);
            if (row >= 0) {
                notifyItemChanged(row);
                fitTaskListCard();
            }
        }

        private int rowIndexForTask(int taskIndex) {
            for (int i = 0; i < rows.size(); i++) {
                Object row = rows.get(i);
                if (row instanceof Integer && ((Integer) row).intValue() == taskIndex) return i;
            }
            return -1;
        }

        void refreshSectionCounts() {
            rebuildRows();
            notifyDataSetChanged();
            fitTaskListCard();
        }

        private void applyCheckedStyle(TextView name, TextView subtext, boolean checked) {
            if (name == null) return;
            if (checked) {
                name.setPaintFlags(name.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                name.setAlpha(0.55f);
                if (subtext != null) subtext.setAlpha(0.55f);
            } else {
                name.setPaintFlags(name.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
                name.setAlpha(1.0f);
                if (subtext != null) subtext.setAlpha(1.0f);
            }
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        private int getIconDrawable(String iconType) {
            switch (iconType) {
                case "land":
                    return R.drawable.task_icon_land;
                case "water":
                    return R.drawable.task_icon_water;
                case "fertilizer":
                    return R.drawable.task_icon_fertilizer;
                case "pest":
                    return R.drawable.task_icon_pest;
                case "harvest":
                    return R.drawable.task_icon_harvest;
                default:
                    return R.drawable.circle_green;
            }
        }

        class HeaderViewHolder extends RecyclerView.ViewHolder {
            final TextView sectionTitle;
            final TextView sectionCount;

            HeaderViewHolder(@NonNull View itemView) {
                super(itemView);
                sectionTitle = itemView.findViewById(R.id.sectionTitle);
                sectionCount = itemView.findViewById(R.id.taskCountText);
            }
        }

        class EmptyViewHolder extends RecyclerView.ViewHolder {
            final TextView sectionTitle;
            final TextView sectionCount;

            EmptyViewHolder(@NonNull View itemView) {
                super(itemView);
                sectionTitle = itemView.findViewById(R.id.sectionTitle);
                sectionCount = itemView.findViewById(R.id.taskCountText);
            }
        }

        class TaskViewHolder extends RecyclerView.ViewHolder {
            View taskIcon;
            View inlineSectionHeader;
            TextView taskName, taskSubtext;
            TextView inlineSectionTitle;
            TextView inlineSectionCount;
            MaterialCheckBox taskCheckbox;
            MaterialButton milestoneAction;

            TaskViewHolder(@NonNull View itemView) {
                super(itemView);
                taskIcon = itemView.findViewById(R.id.taskIcon);
                taskName = itemView.findViewById(R.id.taskName);
                taskSubtext = itemView.findViewById(R.id.taskSubtext);
                taskCheckbox = itemView.findViewById(R.id.taskCheckbox);
                milestoneAction = itemView.findViewById(R.id.milestoneAction);
                inlineSectionHeader = itemView.findViewById(R.id.inlineSectionHeader);
                inlineSectionTitle = itemView.findViewById(R.id.inlineSectionTitle);
                inlineSectionCount = itemView.findViewById(R.id.inlineSectionCount);
            }
        }

        int getActionableTaskCount() {
            // Prefer list-based count so section headers / overdue rows cannot skew totals.
            return DailyTask.this.getActionTaskCount();
        }
    }

    private static final class OverdueTask {
        final String name;
        final String detail;

        OverdueTask(String name, String detail) {
            this.name = name;
            this.detail = detail;
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        return true;
    }

}
