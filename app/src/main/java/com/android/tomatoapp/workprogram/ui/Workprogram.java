package com.android.tomatoapp.workprogram.ui;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.location.Location;
import android.os.Bundle;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import com.google.android.material.button.MaterialButton;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.navigation.NavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.prolificinteractive.materialcalendarview.CalendarDay;
import com.prolificinteractive.materialcalendarview.DayViewDecorator;
import com.prolificinteractive.materialcalendarview.DayViewFacade;
import com.prolificinteractive.materialcalendarview.MaterialCalendarView;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

import com.android.tomatoapp.R;
import com.android.tomatoapp.common.managers.CompletedDecorator;
import com.android.tomatoapp.common.managers.MissedDecorator;
import com.android.tomatoapp.common.managers.SkippedDecorator;
import com.android.tomatoapp.common.utils.CultivarImageHelper;
import com.android.tomatoapp.common.utils.PhaseHelper;
import com.android.tomatoapp.common.utils.AppClock;
import com.android.tomatoapp.common.utils.PlacementDebugDump;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.android.tomatoapp.core.ui.BaseBottomNavActivity;
import com.android.tomatoapp.core.ui.NavigationHelper;
import com.android.tomatoapp.financial.ui.CurrentExpensesActivity;
import com.android.tomatoapp.financial.ui.DailyExpensesActivity;
import com.android.tomatoapp.task.data.TaskEntity;
import com.android.tomatoapp.task.data.TaskModel;
import com.android.tomatoapp.task.data.TomatoWorkProgramScheduler;
import com.android.tomatoapp.task.ui.DailyTask;
import com.android.tomatoapp.workprogram.data.IntakeAnswers;
import com.android.tomatoapp.workprogram.data.WorkProgramDataHelper;
import com.android.tomatoapp.workprogram.data.WorkProgramEntity;
import com.android.tomatoapp.workprogram.data.WorkProgramNodeMap;
import com.android.tomatoapp.workprogram.data.ProgressCalculator;
import com.android.tomatoapp.workprogram.data.ProgramHistory;
import com.android.tomatoapp.financial.data.DailyExpenseMath;

public class Workprogram extends BaseBottomNavActivity {

    private static final String TAG = "Workprogram";
    private static final int DAILY_TASK_REQUEST = 4101;
    private static final boolean UNLOCK_ALL_DATES = false; // real-time: future dates stay locked

    private View cultivarCard;
    private Spinner cultivarSpinner;
    private EditText landAreaInput;
    private DatePicker startDatePicker;
    private Button btnSubmitForm;
    private MaterialCalendarView calendarView;
    
    // New UI elements
    private com.google.android.material.card.MaterialCardView headerCard;
    private ImageView cultivarImage;
    private TextView cultivarNameText;
    private TextView startDateText;
    private View calendarHeader;       
    private ImageView headerCultivarImage;
    private TextView headerCultivarName;
    private TextView headerStartDate;
    private TextView taskWarningBanner;
    private TextView progressCareGaps;
    private final int[] carePhaseDays = new int[6];
    private final int[] carePhaseNotDone = new int[6];
    private final java.util.HashMap<String, Integer> careNotDonePhase = new java.util.HashMap<>();     
    private MaterialButton btnCurrentExpenses;
    private MaterialButton btnMilestones;
    private TextView summaryDaysActive;
    private TextView summaryExpenses;
    private TextView summaryTasksDue;
    private TextView seasonTagText;
    private TextView cultivarEmoji;

    // Progress card views
    private com.google.android.material.card.MaterialCardView progressCard;
    private android.widget.ProgressBar progressBarOverall;
    private android.widget.ProgressBar progressPhase1, progressPhase2, progressPhase3, progressPhase4, progressPhase5;
    private TextView progressPercent, progressDayLabel;
    private TextView progressPhase1Pct, progressPhase2Pct, progressPhase3Pct, progressPhase4Pct, progressPhase5Pct;
    private TextView progressStatCompleted, progressStatMissed, progressStatSkipped;
    private android.widget.LinearLayout progressDetailsSection;
    private android.widget.ImageView progressToggleBtn;
    private boolean progressExpanded = false;

    private String selectedCultivar = "";
    private String selectedDate = "";
    private String landArea = "";
    private String programStartDate = "";
    private String programId = "";
    private int intakeStartPhase = 1;
    private String seedsConfirmedDate;
    private String sowingDate;
    private String transplantDate;
    private String stopDate;
    private String phase3Date, phase4Date, phase5Date;
    private String placementDate;
    private double farmAreaHectares = 1.0;
    private boolean calendarPositioned = false;
    private boolean programCreateInProgress = false;

    private DatabaseReference dbRef;
    private DatabaseReference logsRef;
    private ValueEventListener logsListener;
    private String userId;

    private final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
    
    // Weather data collection
    private static final String WEATHER_PREF = "WeatherPref";
    private static final String KEY_LAT = "lat";
    private static final String KEY_LON = "lon";

    private HashSet<CalendarDay> completedDates = new HashSet<>();
    private HashSet<CalendarDay> missedDates = new HashSet<>();
    private HashSet<CalendarDay> skippedDates = new HashSet<>();
    private HashSet<CalendarDay> accessibleDates = new HashSet<>(); // Dates that can be clicked


    private final String[][] cultivarsData = WorkProgramDataHelper.cultivarsData;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_workprogram);

        // Real-time mode clears a leftover demo clock. Demo mode keeps AppClock overrides
        // so completing a future day advances "today" for sequential testing.
        if (!UNLOCK_ALL_DATES) {
            AppClock.clearOverride(this);
        }

        // Bottom Navigation setup
        setupBottomNavigation();

        // Back returns to WorkProgramSelection when it is underneath; otherwise
        // BaseBottomNavActivity routes nested screens to their parent / Home.

        // Views - only bind views that actually exist in the redesigned layout
        cultivarCard   = findViewById(R.id.floatingFormCard); // dummy <View>
        calendarView   = findViewById(R.id.CalendarView);

        // New UI elements (real views in redesigned layout)
        headerCard         = findViewById(R.id.headerCard);
        cultivarImage      = findViewById(R.id.cultivarImage);
        cultivarNameText   = findViewById(R.id.cultivarNameText);
        startDateText      = findViewById(R.id.startDateText);
        calendarHeader     = findViewById(R.id.calendarHeader);      // dummy <TextView>
        headerCultivarImage = findViewById(R.id.headerCultivarImage); // dummy <ImageView>
        headerCultivarName  = findViewById(R.id.headerCultivarName);  // dummy <TextView>
        headerStartDate     = findViewById(R.id.headerStartDate);     // dummy <TextView>
        taskWarningBanner   = findViewById(R.id.taskWarningBanner);
        progressCareGaps    = findViewById(R.id.progressCareGaps);
        btnCurrentExpenses  = findViewById(R.id.btnCurrentExpenses);
        btnMilestones = findViewById(R.id.btnMilestones);
        summaryDaysActive   = findViewById(R.id.summaryDaysActive);
        summaryExpenses     = findViewById(R.id.summaryExpenses);
        summaryTasksDue      = findViewById(R.id.summaryTasksDue);
        seasonTagText       = findViewById(R.id.seasonTagText);
        cultivarEmoji       = findViewById(R.id.cultivarEmoji);

        // Progress card
        progressCard         = findViewById(R.id.progressCard);
        progressBarOverall   = findViewById(R.id.progressBarOverall);
        progressPhase1       = findViewById(R.id.progressPhase1);
        progressPhase2       = findViewById(R.id.progressPhase2);
        progressPhase3       = findViewById(R.id.progressPhase3);
        progressPhase4       = findViewById(R.id.progressPhase4);
        progressPhase5       = findViewById(R.id.progressPhase5);
        progressPercent      = findViewById(R.id.progressPercent);
        progressDayLabel     = findViewById(R.id.progressDayLabel);
        progressPhase1Pct    = findViewById(R.id.progressPhase1Pct);
        progressPhase2Pct    = findViewById(R.id.progressPhase2Pct);
        progressPhase3Pct    = findViewById(R.id.progressPhase3Pct);
        progressPhase4Pct    = findViewById(R.id.progressPhase4Pct);
        progressPhase5Pct    = findViewById(R.id.progressPhase5Pct);
        progressStatCompleted = findViewById(R.id.progressStatCompleted);
        progressStatMissed    = findViewById(R.id.progressStatMissed);
        progressStatSkipped   = findViewById(R.id.progressStatSkipped);
        progressDetailsSection = findViewById(R.id.progressDetailsSection);
        progressToggleBtn      = findViewById(R.id.progressToggleBtn);

        // Form fields (bound to dummies if not in form path)
        cultivarSpinner = findViewById(R.id.cultivarSpinner);
        landAreaInput   = findViewById(R.id.landAreaInput);
        startDatePicker = findViewById(R.id.startDatePicker);
        btnSubmitForm   = findViewById(R.id.btnSubmitForm);

        // Check if user is logged in
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(this, "Please log in to continue", Toast.LENGTH_SHORT).show();
            NavigationHelper.openLoginClearingTask(this);
            return;
        }

        userId = currentUser.getUid();
        dbRef = FirebaseDatabase.getInstance().getReference("users")
                .child(userId)
                .child("workPrograms");

        Intent intent = getIntent();
        String cultivar = intent.getStringExtra("cultivar");
        String startDate = intent.getStringExtra("startDate");
        String passedProgramId = intent.getStringExtra("programId");

        if (passedProgramId != null) {
            // Existing program - show header card with cultivar info
            if (cultivarCard != null) cultivarCard.setVisibility(View.GONE);
            if (headerCard != null) headerCard.setVisibility(View.VISIBLE);
            if (calendarHeader != null) calendarHeader.setVisibility(View.GONE);
            
            programId = passedProgramId;
            loadProgramMilestones();
            
            // Show progress card
            if (progressCard != null) progressCard.setVisibility(View.VISIBLE);

            // Set up collapse toggle
            if (progressToggleBtn != null) {
                progressToggleBtn.setOnClickListener(v -> {
                    progressExpanded = !progressExpanded;
                    if (progressDetailsSection != null) {
                        progressDetailsSection.setVisibility(progressExpanded ? View.VISIBLE : View.GONE);
                    }
                    progressToggleBtn.setImageResource(progressExpanded
                            ? android.R.drawable.arrow_up_float
                            : android.R.drawable.arrow_down_float);
                });
            }

            // Show Current Expenses button
            if (btnCurrentExpenses != null) {
                btnCurrentExpenses.setVisibility(View.VISIBLE);
                btnCurrentExpenses.setOnClickListener(v -> openCurrentExpenses());
            }
            if (btnMilestones != null) {
                btnMilestones.setOnClickListener(v -> openMilestones());
            }
            
            // Update header card with cultivar info
            if (cultivar != null && startDate != null) {
                selectedCultivar = cultivar;
                programStartDate = startDate;
                updateCultivarInfo(cultivar, startDate);
            }

            calendarView.removeDecorators();
            setCalendarClickListener();

        } else {
            // New program form
            if (cultivarCard != null) cultivarCard.setVisibility(View.VISIBLE);
            if (headerCard != null) headerCard.setVisibility(View.GONE);
            if (calendarHeader != null) calendarHeader.setVisibility(View.GONE);

            String[] cultivarNames = new String[cultivarsData.length];
            for (int i = 0; i < cultivarsData.length; i++) {
                cultivarNames[i] = cultivarsData[i][0]; // cultivar name is column 0
            }
            ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                    android.R.layout.simple_spinner_item, cultivarNames);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            if (cultivarSpinner != null) {
                cultivarSpinner.setAdapter(adapter);
            }

            // Initialize selectedDate
            if (startDatePicker != null) {
                selectedDate = String.format(Locale.getDefault(), "%04d-%02d-%02d",
                        startDatePicker.getYear(),
                        startDatePicker.getMonth() + 1,
                        startDatePicker.getDayOfMonth());
            }

            // Update selectedDate when DatePicker changes
            if (startDatePicker != null) {
                startDatePicker.init(startDatePicker.getYear(), startDatePicker.getMonth(), startDatePicker.getDayOfMonth(),
                        (view, year, month, dayOfMonth) -> selectedDate = String.format(Locale.getDefault(),
                                "%04d-%02d-%02d", year, month + 1, dayOfMonth));
            }

            if (btnSubmitForm != null) btnSubmitForm.setOnClickListener(v -> {
                if (programCreateInProgress) return;
                if (cultivarSpinner == null || landAreaInput == null || selectedDate == null) {
                    Toast.makeText(this, "Setup error: form inputs not available", Toast.LENGTH_SHORT).show();
                    return;
                }

                Object selected = cultivarSpinner.getSelectedItem();
                selectedCultivar = selected != null ? selected.toString() : "";
                landArea = landAreaInput.getText() != null ? landAreaInput.getText().toString().trim() : "";

                if (selectedCultivar.isEmpty() || selectedDate.isEmpty() || landArea.isEmpty()) {
                    Toast.makeText(this, "Please fill land area, cultivar, and start date", Toast.LENGTH_SHORT).show();
                    return;
                }
                
                // Validate land area is a valid number (integer or decimal)
                double areaSizeValue;
                try {
                    areaSizeValue = Double.parseDouble(landArea);
                    if (areaSizeValue <= 0) {
                        Toast.makeText(this, "Land area must be greater than 0", Toast.LENGTH_SHORT).show();
                        return;
                    }
                } catch (NumberFormatException e) {
                    Toast.makeText(this, "Land area must be a valid number", Toast.LENGTH_SHORT).show();
                    return;
                }

                if (btnSubmitForm != null) btnSubmitForm.setEnabled(false);
                saveNewWorkProgramWithIntake(selectedCultivar, areaSizeValue, selectedDate, null, null);
            });
        }
    }

    private void saveNewWorkProgramWithIntake(String cultivar, double areaSizeValue, String startDate,
                                              IntakeAnswers answers,
                                              IntakeAnswers.Evaluation evaluation) {
        if (programCreateInProgress) return;
        programCreateInProgress = true;
        if (btnSubmitForm != null) btnSubmitForm.setEnabled(false);

        String id = dbRef.push().getKey();
        if (id == null) {
            programCreateInProgress = false;
            if (btnSubmitForm != null) btnSubmitForm.setEnabled(true);
            Toast.makeText(this, "Error generating ID", Toast.LENGTH_SHORT).show();
            return;
        }
        programId = id;

        int startPhase = evaluation != null ? evaluation.startPhase : 1;
        intakeStartPhase = startPhase;
        String plantingStartDate = answers == null
                ? (startDate == null || startDate.isEmpty() ? AppClock.today(this).toString() : startDate)
                : earliestDate(AppClock.today(this).toString(), answers.seedsConfirmedDate, answers.sowingDate);
        String today = AppClock.today(this).toString();
        java.util.Map<String, Object> intake = answers == null ? null : answers.toMap(startPhase);
        long createdAt = System.currentTimeMillis();

        WorkProgramNodeMap.Input input = new WorkProgramNodeMap.Input();
        input.cultivarName = cultivar;
        input.startingDate = plantingStartDate;
        input.areaSize = areaSizeValue;
        input.intakeStartPhase = startPhase;
        input.intake = intake;
        input.plantingStartDate = plantingStartDate;
        input.includePlacement = answers != null;
        input.placementDate = today;
        input.placementSource = "onboarding";
        input.placementCreatedAt = createdAt;
        input.detectionHistories = new java.util.HashMap<>();
        if (answers != null) {
            input.seedsConfirmedDate = answers.seedsConfirmedDate;
            input.sowingDate = answers.sowingDate;
            input.transplantDate = answers.transplantDate;
            input.stopDate = answers.stopDate;
        }
        java.util.Map<String, Object> programData = WorkProgramNodeMap.build(input);
        farmAreaHectares = areaSizeValue;

        String phasesJson = WorkProgramDataHelper.calculatePhasesJson(cultivar, plantingStartDate);
        WorkProgramEntity localEntity = new WorkProgramEntity(
                id, userId, cultivar, areaSizeValue, plantingStartDate, phasesJson, null,
                0.0, 0.0, 0.0, 0.0,
                0.0, 0.0, 0.0, 0.0, 0.0,
                0, 0, 0, 0, 0.0
        );
        localEntity.intakeStartPhase = startPhase;
        if (answers != null) {
            localEntity.seedsConfirmedDate = answers.seedsConfirmedDate;
            localEntity.sowingDate = answers.sowingDate;
            localEntity.transplantDate = answers.transplantDate;
            localEntity.stopDate = answers.stopDate;
            localEntity.placementDate = today;
        }
        java.util.Map<String, Object> placement = null;
        Object placementValue = programData.get("placement");
        if (placementValue instanceof java.util.Map) {
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> cast = (java.util.Map<String, Object>) placementValue;
            placement = cast;
        }
        localEntity.extraJson = LocalDataManager.buildExtraJson(
                intake, placement, answers == null ? null : "onboarding", plantingStartDate);

        LocalDataManager.getInstance(this).createProgram(localEntity, programData,
                new LocalDataManager.LocalWriteCallback() {
                    @Override
                    public void onSuccess() {
                        PlacementDebugDump.log(id, plantingStartDate, null, null, null, null,
                                startPhase, cultivar, areaSizeValue, AppClock.today(Workprogram.this));
                        if (LocalDataManager.isOnline(Workprogram.this)) {
                            Toast.makeText(Workprogram.this,
                                    "Work Program saved! Starts at Phase " + startPhase, Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(Workprogram.this,
                                    "Saved. Will sync when online", Toast.LENGTH_LONG).show();
                        }
                        LocalDataManager.getInstance(Workprogram.this)
                                .collectWeatherOrDefer(Workprogram.this, id, plantingStartDate);
                        if (cultivarCard != null) cultivarCard.setVisibility(View.GONE);
                        Intent openProgram = new Intent(Workprogram.this, Workprogram.class);
                        openProgram.putExtra("programId", id);
                        openProgram.putExtra("cultivar", cultivar);
                        openProgram.putExtra("startDate", plantingStartDate);
                        startActivity(openProgram);
                        finish();
                    }

                    @Override
                    public void onFailure(Exception error) {
                        programCreateInProgress = false;
                        if (btnSubmitForm != null) btnSubmitForm.setEnabled(true);
                        Toast.makeText(Workprogram.this,
                                "Could not save the work program on this device.", Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void showCatchUpExpensesDialog(String programId, String cultivar, String startDate,
                                           IntakeAnswers.Evaluation evaluation) {
        if (evaluation == null || evaluation.catchUpPhases == null || evaluation.catchUpPhases.isEmpty()) {
            return;
        }

        List<String> labels = new ArrayList<>();
        for (Integer phase : evaluation.catchUpPhases) {
            labels.add(PhaseHelper.getPhaseNameWithDescription(phase));
        }
        boolean[] checked = new boolean[labels.size()];
        for (int i = 0; i < checked.length; i++) checked[i] = true;

        new AlertDialog.Builder(this)
                .setTitle("Log expenses already spent")
                .setMessage("Earlier phases were marked completed via setup intake. Log money already spent on the program start date. This uses the same daily expense table.")
                .setMultiChoiceItems(labels.toArray(new String[0]), checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Log selected", (d, which) -> {
                    ArrayList<Integer> selectedPhases = new ArrayList<>();
                    for (int i = 0; i < checked.length; i++) {
                        if (checked[i]) {
                            selectedPhases.add(evaluation.catchUpPhases.get(i));
                        }
                    }
                    if (selectedPhases.isEmpty()) return;
                    Intent intent = new Intent(this, DailyExpensesActivity.class);
                    intent.putExtra("programId", programId);
                    intent.putExtra("cultivar", cultivar);
                    intent.putExtra("date", startDate);
                    intent.putExtra("programStartDate", startDate);
                    intent.putExtra("catchUpPhase", selectedPhases.get(0));
                    intent.putIntegerArrayListExtra("catchUpQueue", selectedPhases);
                    startActivity(intent);
                    Toast.makeText(this, "Log costs for past work. You can add more dates from Daily Task later.", Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("Later", null)
                .show();
    }

    private void showCatchUpPromptFromIntent() {
        Intent intent = getIntent();
        ArrayList<Integer> phases = intent.getIntegerArrayListExtra("catchUpQueue");
        if (phases == null || phases.isEmpty()) return;
        intent.removeExtra("catchUpQueue");
        String expenseDate = intent.getStringExtra("catchUpExpenseDate");
        showCatchUpExpensesDialog(programId, selectedCultivar, programStartDate, phases, expenseDate);
    }

    private void showCatchUpExpensesDialog(String id, String cultivar, String startDate,
                                           ArrayList<Integer> phases, String expenseDate) {
        List<String> labels = new ArrayList<>();
        for (Integer phase : phases) {
            labels.add(PhaseHelper.getPhaseNameWithDescription(phase));
        }
        boolean[] checked = new boolean[labels.size()];
        java.util.Arrays.fill(checked, true);

        new AlertDialog.Builder(this)
                .setTitle("Log expenses already spent")
                .setMessage("Earlier phases were marked completed. Log any costs already incurred; you can also do this later from Current Expenses.")
                .setMultiChoiceItems(labels.toArray(new String[0]), checked,
                        (dialog, which, selected) -> checked[which] = selected)
                .setPositiveButton("Log selected", (dialog, which) -> {
                    ArrayList<Integer> selectedPhases = new ArrayList<>();
                    for (int i = 0; i < checked.length; i++) {
                        if (checked[i]) selectedPhases.add(phases.get(i));
                    }
                    if (selectedPhases.isEmpty()) return;
                    Intent expenseIntent = new Intent(this, DailyExpensesActivity.class);
                    expenseIntent.putExtra("programId", id);
                    expenseIntent.putExtra("cultivar", cultivar);
                    expenseIntent.putExtra("date", expenseDate == null ? startDate : expenseDate);
                    expenseIntent.putExtra("programStartDate", startDate);
                    expenseIntent.putExtra("catchUpPhase", selectedPhases.get(0));
                    expenseIntent.putIntegerArrayListExtra("catchUpQueue", selectedPhases);
                    startActivity(expenseIntent);
                })
                .setNegativeButton("Later", null)
                .show();
    }

    private void addPhaseDecorators() {
        if (programStartDate == null || programStartDate.isEmpty()) return;
        try {
            java.time.LocalDate start = java.time.LocalDate.parse(programStartDate);
            java.time.LocalDate transplant = parseLocalDate(transplantDate);
            java.time.LocalDate stop = stopDate == null ? null : java.time.LocalDate.parse(stopDate);
            java.time.LocalDate p3 = parseLocalDate(phase3Date);
            java.time.LocalDate p4 = parseLocalDate(phase4Date);
            java.time.LocalDate p5 = parseLocalDate(phase5Date);
            java.time.LocalDate sowing = parseLocalDate(sowingDate);
            com.android.tomatoapp.task.data.PhaseTimeline timeline =
                    new com.android.tomatoapp.task.data.PhaseTimeline(
                            start, sowing, transplant, p3, p4, p5, stop);
            java.time.LocalDate today = appTodayLocal();
            // "Not yet" on a phase question extends open-phase paint through the next day.
            java.time.LocalDate holdThrough = com.android.tomatoapp.task.ui.DailyTask
                    .readPhaseHoldThrough(this, programId);
            if (holdThrough != null && holdThrough.isAfter(today)) {
                today = holdThrough;
            }

            HashSet<CalendarDay> phase1 = new HashSet<>();
            HashSet<CalendarDay> phase2 = new HashSet<>();
            HashSet<CalendarDay> phase3 = new HashSet<>();
            HashSet<CalendarDay> phase4 = new HashSet<>();
            HashSet<CalendarDay> phase5 = new HashSet<>();

            int maxPhase = 0;
            for (int phase = 1; phase <= 5; phase++) {
                if (timeline.startOf(phase) != null) maxPhase = phase;
            }
            for (int phase = 1; phase <= maxPhase; phase++) {
                java.time.LocalDate from = timeline.startOf(phase);
                java.time.LocalDate to = timeline.displayEnd(phase, today);
                if (from == null || to == null) continue;
                HashSet<CalendarDay> bucket;
                switch (phase) {
                    case 1: bucket = phase1; break;
                    case 2: bucket = phase2; break;
                    case 3: bucket = phase3; break;
                    case 4: bucket = phase4; break;
                    default: bucket = phase5; break;
                }
                for (java.time.LocalDate current = from; !current.isAfter(to); current = current.plusDays(1)) {
                    bucket.add(CalendarDay.from(current.getYear(),
                            current.getMonthValue() - 1, current.getDayOfMonth()));
                }
            }

            Drawable d1 = ContextCompat.getDrawable(this, R.drawable.bg_calendar_day_landprep);
            Drawable d2 = ContextCompat.getDrawable(this, R.drawable.bg_calendar_day_vegetative);
            Drawable d3 = ContextCompat.getDrawable(this, R.drawable.bg_calendar_day_flowering);
            Drawable d4 = ContextCompat.getDrawable(this, R.drawable.bg_calendar_day_maturity);
            Drawable d5 = ContextCompat.getDrawable(this, R.drawable.bg_calendar_day_harvest);

            calendarView.addDecorator(new PhaseRangeDecorator(phase1, d1));
            calendarView.addDecorator(new PhaseRangeDecorator(phase2, d2));
            calendarView.addDecorator(new PhaseRangeDecorator(phase3, d3));
            calendarView.addDecorator(new PhaseRangeDecorator(phase4, d4));
            calendarView.addDecorator(new PhaseRangeDecorator(phase5, d5));
            addMilestoneDecorators();

            // Highlight today without replacing its phase background.
            calendarView.addDecorator(new TodayDecorator(this));
            calendarView.invalidateDecorators();

        } catch (java.time.format.DateTimeParseException e) {
            Log.e(TAG, "Error parsing phases for calendar display", e);
        }
    }

    public static class PhaseRangeDecorator implements DayViewDecorator {
        private final HashSet<CalendarDay> dates;
        private final Drawable drawable;
        public PhaseRangeDecorator(HashSet<CalendarDay> dates, Drawable drawable) {
            this.dates = dates; this.drawable = drawable;
        }
        @Override public boolean shouldDecorate(CalendarDay day) { return dates.contains(day); }
        @Override public void decorate(DayViewFacade view) { 
            view.setBackgroundDrawable(drawable); 
            view.addSpan(new android.text.style.ForegroundColorSpan(android.graphics.Color.BLACK));
        }
    }

    public static class TodayDecorator implements DayViewDecorator {
        private final CalendarDay today;

        public TodayDecorator(android.content.Context context) {
            java.time.LocalDate date = AppClock.today(context);
            this.today = CalendarDay.from(date.getYear(), date.getMonthValue() - 1, date.getDayOfMonth());
        }

        @Override
        public boolean shouldDecorate(CalendarDay day) {
            return day.equals(today);
        }

        @Override
        public void decorate(DayViewFacade view) {
            view.addSpan(new android.text.style.ForegroundColorSpan(android.graphics.Color.WHITE));
            view.addSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD));
        }
    }

    private void addMilestoneDecorators() {
        HashSet<CalendarDay> seeds = milestoneDates(seedsConfirmedDate);
        HashSet<CalendarDay> sowing = milestoneDates(sowingDate);
        HashSet<CalendarDay> transplant = milestoneDates(transplantDate);
        HashSet<CalendarDay> stop = milestoneDates(stopDate);
        calendarView.addDecorator(new MilestoneDecorator(seeds, android.graphics.Color.rgb(33, 150, 243)));
        calendarView.addDecorator(new MilestoneDecorator(sowing, android.graphics.Color.rgb(76, 175, 80)));
        calendarView.addDecorator(new MilestoneDecorator(transplant, android.graphics.Color.rgb(255, 152, 0)));
        calendarView.addDecorator(new MilestoneDecorator(stop, android.graphics.Color.rgb(156, 39, 176)));
    }

    private HashSet<CalendarDay> milestoneDates(String value) {
        HashSet<CalendarDay> dates = new HashSet<>();
        if (value == null || value.isEmpty()) return dates;
        try {
            java.time.LocalDate date = java.time.LocalDate.parse(value);
            dates.add(CalendarDay.from(date.getYear(), date.getMonthValue() - 1, date.getDayOfMonth()));
        } catch (java.time.format.DateTimeParseException error) {
            Log.w(TAG, "Ignoring invalid milestone date: " + value, error);
        }
        return dates;
    }

    private static class MilestoneDecorator implements DayViewDecorator {
        private final HashSet<CalendarDay> dates;
        private final int color;

        MilestoneDecorator(HashSet<CalendarDay> dates, int color) {
            this.dates = dates;
            this.color = color;
        }

        @Override
        public boolean shouldDecorate(CalendarDay day) {
            return dates.contains(day);
        }

        @Override
        public void decorate(DayViewFacade view) {
            view.addSpan(new android.text.style.ForegroundColorSpan(color));
            view.addSpan(new android.text.style.UnderlineSpan());
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (programId != null && !programId.isEmpty()) {
            loadProgramMilestones();
        }
    }

    private void loadSummaryStats() {
        if (programId == null || programStartDate == null) return;

        // 1. Days Active
        int daysActive = calculateDayNumber(programStartDate, appTodayDate());
        int displayDaysActive = Math.max(Math.max(1, daysActive), completedDates.size());
        if (summaryDaysActive != null) {
            summaryDaysActive.setText(String.valueOf(displayDaysActive));
        }

        // 2. Expenses and Tasks Due
        // Avoid UI "flash" from any XML placeholder values
        if (summaryExpenses != null) summaryExpenses.setText("₱0");
        if (summaryTasksDue != null) summaryTasksDue.setText("0");

        WorkProgramDataHelper.fetchCompletionStats(this, userId, programId, selectedCultivar, programStartDate, stats -> {
            runOnUiThread(() -> {
                // Expenses: sum logged daily expenses from Firebase
                loadLoggedDailyExpensesTotal();
            });
        });
    }

    private void loadLoggedDailyExpensesTotal() {
        if (summaryExpenses == null) return;
        if (userId == null || programId == null) {
            summaryExpenses.setText("₱0");
            return;
        }

        new Thread(() -> {
            double localTotal = LocalDataManager.getInstance(this)
                    .sumLocalDailyExpenses(userId, programId);
            runOnUiThread(() -> summaryExpenses.setText(formatPeso(localTotal)));

            if (!LocalDataManager.isOnline(this)) return;

            DatabaseReference dailyExpensesRef = FirebaseDatabase.getInstance()
                    .getReference("users")
                    .child(userId)
                    .child("workPrograms")
                    .child(programId)
                    .child("dailyExpenses");

            dailyExpensesRef.addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    double total = 0.0;
                    for (DataSnapshot dateNode : snapshot.getChildren()) {
                        total += sumDailyExpenseNode(dateNode);
                    }
                    final double finalTotal = total;
                    runOnUiThread(() -> summaryExpenses.setText(formatPeso(finalTotal)));
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    // Keep the local total already shown.
                }
            });
        }).start();
    }

    private double sumDailyExpenseNode(DataSnapshot dateNode) {
        double total = 0.0;

        return DailyExpenseMath.sumDateNode(dateNode);
    }

    private double getDouble(Object value) {
        if (value instanceof Double) return (Double) value;
        if (value instanceof Long) return ((Long) value).doubleValue();
        if (value instanceof Integer) return ((Integer) value).doubleValue();
        if (value instanceof String) {
            try {
                return Double.parseDouble((String) value);
            } catch (NumberFormatException ignored) {
                return 0.0;
            }
        }
        return 0.0;
    }

    private String formatPeso(double value) {
        if (value >= 1000) {
            return String.format(Locale.getDefault(), "₱%.1fk", value / 1000.0);
        }
        return String.format(Locale.getDefault(), "₱%.0f", value);
    }

    // Decorator to disable non-accessible dates
    public static class DisabledDateDecorator implements DayViewDecorator {
        private final HashSet<CalendarDay> accessibleDates;
        private final android.content.Context context;
        
        public DisabledDateDecorator(HashSet<CalendarDay> accessibleDates, android.content.Context context) {
            this.accessibleDates = accessibleDates;
            this.context = context;
        }
        
        @Override
        public boolean shouldDecorate(CalendarDay day) {
            // Decorate dates that are NOT accessible (disable them)
            return !accessibleDates.contains(day);
        }
        
        @Override
        public void decorate(DayViewFacade view) {
            // Make non-accessible dates appear disabled and non-selectable
            view.setDaysDisabled(true);
            // Gray out the text to show it's disabled
            view.addSpan(new android.text.style.ForegroundColorSpan(
                    ContextCompat.getColor(context, R.color.muted)));
        }
    }

    private int getMaturityDays(String cultivar) {
        for (String[] c : cultivarsData) {
            if (c[0].equals(cultivar)) {
                try {
                    return Integer.parseInt(c[3]); // use max maturity days
                } catch (NumberFormatException e) {
                    Log.e(TAG, "Error parsing maturity days for cultivar " + cultivar, e);
                    return 0;
                }

            }
        }
        return 0;
    }

    private String getGrowthHabit(String cultivar) {
        if (cultivar == null) return null;
        for (String[] data : cultivarsData) {
            if (cultivar.equals(data[0])) return data[1];
        }
        return null;
    }

    /**
     * Returns the biological program day from the recorded planting date.
     * Missed or skipped work is shown separately and never shifts phases.
     */
    private int calculateAdjustedDayNumber(Date current) {
        int calendarDay = calculateDayNumber(programStartDate, current);
        if (calendarDay <= 0) {
            return calendarDay;
        }

        return calendarDay;
    }

    private int calculateAdjustedDayNumber(String date) {
        if (date == null || date.isEmpty()) {
            return -1;
        }
        try {
            Date parsedDate = sdf.parse(date);
            return calculateAdjustedDayNumber(parsedDate);
        } catch (ParseException e) {
            Log.e(TAG, "Error calculating adjusted program day for " + date, e);
            return -1;
        }
    }

    private void updateTaskWarningBanner() {
        if (taskWarningBanner == null) return;
        String transplantNote = transplantTomorrowNote();
        int missedCount = missedDates.size();
        int skippedCount = skippedDates.size();
        if (missedCount == 0 && skippedCount == 0 && transplantNote == null) {
            taskWarningBanner.setVisibility(View.GONE);
            return;
        }
        String text = transplantNote == null ? "" : transplantNote;
        if (missedCount > 0 || skippedCount > 0) {
            String counts = missedCount + " missed, " + skippedCount + " skipped";
            String hint = buildPhaseCatchUpHint();
            if (hint != null && !hint.isEmpty()) {
                counts = counts + "\n" + hint;
            }
            text = text.isEmpty() ? counts : text + "\n" + counts;
        }
        taskWarningBanner.setText(text);
        taskWarningBanner.setVisibility(View.VISIBLE);
        taskWarningBanner.setOnClickListener(v -> {
            CalendarDay target = findEarliestDate(missedDates);
            if (target == null) target = findEarliestDate(skippedDates);
            if (target != null && calendarView != null) {
                calendarView.setCurrentDate(target);
            }
        });
    }

    /** Shown when transplanting was confirmed for the day after AppClock today. */
    private String transplantTomorrowNote() {
        java.time.LocalDate transplant = parseLocalDate(transplantDate);
        if (transplant == null || !transplant.equals(appTodayLocal().plusDays(1))) return null;
        return "Seedlings are ready. Tomorrow's tasks include transplanting (" + transplant + ").";
    }

    private String buildPhaseCatchUpHint() {
        CalendarDay target = findEarliestDate(missedDates);
        if (target == null) {
            target = findEarliestDate(skippedDates);
        }
        if (target == null || programStartDate == null || programStartDate.isEmpty()) {
            return "";
        }

        Date targetDate = target.getDate();
        java.time.LocalDate viewed = java.time.LocalDate.of(
                target.getYear(), target.getMonth() + 1, target.getDay());
        int phase = new com.android.tomatoapp.task.data.PhaseTimeline(
                parseLocalDate(programStartDate), parseLocalDate(sowingDate),
                parseLocalDate(transplantDate), parseLocalDate(phase3Date),
                parseLocalDate(phase4Date), parseLocalDate(phase5Date),
                parseLocalDate(stopDate)).phaseOf(viewed);
        String phaseLabel = getPhaseLabel(phase);
        if (phaseLabel.isEmpty()) {
            return "";
        }

        return "Catch up on " + phaseLabel + " tasks to keep projections accurate.";
    }

    private CalendarDay findEarliestDate(HashSet<CalendarDay> dates) {
        CalendarDay earliest = null;
        for (CalendarDay day : dates) {
            if (earliest == null || day.getDate().before(earliest.getDate())) {
                earliest = day;
            }
        }
        return earliest;
    }

    private int calculateDayNumber(String startDate, Date current) {
        try {
            Date start = sdf.parse(startDate);
            if (start == null || current == null) return -1;
            long diff = current.getTime() - start.getTime();
            return (int) (diff / (1000 * 60 * 60 * 24)) + 1;
        } catch (ParseException e) {
            return -1;
        }
    }

    private String getPhaseLabel(int phase) {
        switch (phase) {
            case 1:
                return "Phase 1 (Land & Soil Prep)";
            case 2:
                return "Phase 2 (Vegetative)";
            case 3:
                return "Phase 3 (Flowering)";
            case 4:
                return "Phase 4 (Maturity)";
            case 5:
                return "Phase 5 (Post-Harvest)";
            default:
                return "";
        }
    }


    private void setCalendarClickListener() {
        calendarView.setOnDateChangedListener((widget, date, selected) -> {
            // Don't process if date is not selected (deselection)
            if (!selected) {
                return;
            }
            
            String clickedDate = String.format(Locale.getDefault(), "%04d-%02d-%02d",
                    date.getYear(), date.getMonth() + 1, date.getDay());
            if (isBeforeStartDate(clickedDate, programStartDate)) {
                Toast.makeText(this, "No tasks available before start date!", Toast.LENGTH_SHORT).show();
                // Deselect the date
                widget.setDateSelected(date, false);
                return;
            }

            CalendarDay selectedDay = CalendarDay.from(date.getYear(), date.getMonth(), date.getDay());
            java.time.LocalDate stop = parseLocalDate(stopDate);
            java.time.LocalDate clicked = null;
            try {
                clicked = java.time.LocalDate.parse(clickedDate);
            } catch (RuntimeException ignored) { }
            // After harvest is complete, later calendar days are closed — open production summary instead.
            if (stop != null && clicked != null && clicked.isAfter(stop)) {
                widget.setDateSelected(date, false);
                openProductionSummary();
                return;
            }
            boolean preview;
            if (UNLOCK_ALL_DATES) {
                preview = false;
            } else {
                preview = !accessibleDates.contains(selectedDay);
                if (missedDates.contains(selectedDay) || skippedDates.contains(selectedDay)) {
                    preview = false;
                }
                try { // a date after today can never be worked on early
                    if (clicked != null && clicked.isAfter(appTodayLocal())) preview = true;
                } catch (RuntimeException ignored) { }
            }
            openDailyTask(clickedDate, preview);
                    });
    }

    /** Opens Finance Calculator for the completed program’s production summary. */
    private void openProductionSummary() {
        if (programId == null) {
            Toast.makeText(this, "Harvesting is complete. Open Finance to view the production summary.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(this, "Harvesting complete — opening production summary.", Toast.LENGTH_SHORT).show();
        Intent intent = new Intent(this, com.android.tomatoapp.financial.ui.Calculator.class);
        intent.putExtra("program_id", programId);
        intent.putExtra("cultivar_name", selectedCultivar);
        intent.putExtra("date_saved", programStartDate);
        intent.putExtra("hectare_prefilled", getSelectedAreaHectares());
        startActivity(intent);
    }

    private void openDailyTask(String clickedDate, boolean preview) {
        // 🔹 Get cultivar details (growth habit & maturity days)
        String growthHabit = "";
        int maturityDays = 0;
        for (String[] c : cultivarsData) {
            if (c[0].equals(selectedCultivar)) {
                growthHabit = c[1];
                try {
                    maturityDays = Integer.parseInt(c[2]);
                } catch (NumberFormatException e) {
                    maturityDays = 90; // fallback default
                }
                break;
            }
        }

        // 🔹 Pass all required info to DailyTask
        Intent taskIntent = new Intent(Workprogram.this, DailyTask.class);
        taskIntent.putExtra("cultivar", selectedCultivar);
        taskIntent.putExtra("date", clickedDate);
        taskIntent.putExtra("programId", programId);
        taskIntent.putExtra("programStartDate", programStartDate);
        taskIntent.putExtra("growthHabit", growthHabit);
        taskIntent.putExtra("maturityDays", maturityDays);
        taskIntent.putExtra("farmAreaHectares", getSelectedAreaHectares());
        taskIntent.putExtra("seedsConfirmedDate", seedsConfirmedDate);
        taskIntent.putExtra("sowingDate", sowingDate);
        taskIntent.putExtra("transplantDate", transplantDate);
        taskIntent.putExtra("stopDate", stopDate);
        taskIntent.putExtra("phase3Date", phase3Date);
        taskIntent.putExtra("phase4Date", phase4Date);
        taskIntent.putExtra("phase5Date", phase5Date);
        taskIntent.putExtra("placementDate", placementDate);
        taskIntent.putExtra("intakeStartPhase", intakeStartPhase);
        taskIntent.putExtra("previewMode", preview);
        startActivityForResult(taskIntent, DAILY_TASK_REQUEST);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == DAILY_TASK_REQUEST && resultCode == RESULT_OK) {
            if (data != null && data.getBooleanExtra("milestoneChanged", false)) {
                loadProgramMilestones();
            }
            if (data != null && (data.getBooleanExtra("statusChanged", false)
                    || data.hasExtra("date"))) {
                // Immediately reflect the completed date on the calendar (optimistic update)
                String completedDate = data.getStringExtra("date");
                if (completedDate != null) {
                    applyCompletedDateImmediately(completedDate);
                }
                // Then sync with Firebase to catch any server-side differences
                reloadTaskStatuses();
            }
        }
    }

    /**
     * Immediately marks a date as completed in the local sets and redraws
     * calendar decorators so the indicator shows without waiting for Firebase.
     */
    private void applyCompletedDateImmediately(String dateStr) {
        CalendarDay cd = parseCalendarDay(dateStr);
        if (cd == null) return;
        completedDates.add(cd);
        missedDates.remove(cd);
        skippedDates.remove(cd);
        // Unlock the next day
        try {
            SimpleDateFormat localSdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            Date d = localSdf.parse(dateStr);
            if (d != null) {
                Calendar nextCal = Calendar.getInstance();
                nextCal.setTime(d);
                nextCal.add(Calendar.DAY_OF_YEAR, 1);
                String nextDateStr = localSdf.format(nextCal.getTime());
                CalendarDay nextCd = parseCalendarDay(nextDateStr);
                if (nextCd != null) {
                    accessibleDates.add(nextCd);
                }
            }
        } catch (ParseException e) {
            Log.w(TAG, "Could not pre-unlock next day", e);
        }
        // Redraw decorators immediately
        calendarView.removeDecorators();
        addPhaseDecorators();
        calendarView.addDecorator(new CompletedDecorator(new HashSet<>(completedDates), Workprogram.this));
        calendarView.addDecorator(new MissedDecorator(new HashSet<>(missedDates), Workprogram.this));
        calendarView.addDecorator(new SkippedDecorator(new HashSet<>(skippedDates), Workprogram.this));
        // Also refresh progress card immediately
        updateProgressCard();
    }

    private void positionCalendarOnce() {
        if (calendarPositioned || calendarView == null || programStartDate == null) return;
        try {
            java.time.LocalDate start = java.time.LocalDate.parse(programStartDate);
            java.time.LocalDate target = start;
            boolean ongoing = placementDate != null || intakeStartPhase > 1;
            if (ongoing) {
                java.time.LocalDate today = appTodayLocal();
                java.time.LocalDate stop = parseLocalDate(stopDate);
                if (!today.isBefore(start) && (stop == null || !today.isAfter(stop))) {
                    target = today;
                }
            }
            calendarView.setCurrentDate(CalendarDay.from(
                    target.getYear(), target.getMonthValue() - 1, target.getDayOfMonth()));
            calendarPositioned = true;
        } catch (RuntimeException ignored) { }
    }

    private void reloadTaskStatuses() {
        if (logsRef == null) {
            loadTaskStatusesFromLocal();
            return;
        }
        logsRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                processTaskStatuses(snapshot);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.w(TAG, "Could not refresh calendar task indicators", error.toException());
                loadTaskStatusesFromLocal();
            }
        });
    }

    private double getSelectedAreaHectares() {
        if (farmAreaHectares > 0) return farmAreaHectares;
        try {
            return Double.parseDouble(landArea);
        } catch (NumberFormatException e) {
            return 1.0;
        }
    }

    private void loadProgramMilestones() {
        if (programId == null || programId.isEmpty()) return;
        // Listeners attach even when the program snapshot has not arrived yet.
        if (userId != null) {
            logsRef = FirebaseDatabase.getInstance()
                    .getReference("users").child(userId)
                    .child("routineLogs").child(programId).child("tasks");
            attachLogsListener();
        }
        applyRoomProgram();
        dbRef.child(programId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                try {
                    Object areaValue = snapshot.child("areaSize").getValue();
                    if (areaValue instanceof Number && ((Number) areaValue).doubleValue() > 0) {
                        farmAreaHectares = ((Number) areaValue).doubleValue();
                    } else if (areaValue instanceof String) {
                        try {
                            double parsedArea = Double.parseDouble((String) areaValue);
                            if (parsedArea > 0) farmAreaHectares = parsedArea;
                        } catch (NumberFormatException ignored) {
                            Log.w(TAG, "Ignoring invalid saved farm area for program " + programId);
                        }
                    }
                    selectedCultivar = readOptionalString(snapshot, "cultivarName");
                    programStartDate = readNonEmptyString(snapshot, "startingDate");
                    if (programStartDate == null) {
                        programStartDate = readNonEmptyString(snapshot, "plantingStartDate");
                    }
                    DataSnapshot intake = snapshot.child("intake");
                    DataSnapshot placement = snapshot.child("placement");
                    DataSnapshot placementAnswers = placement.child("answers");
                    seedsConfirmedDate = firstNonEmpty(
                            readNonEmptyString(snapshot, "seedsConfirmedDate"),
                            readNonEmptyString(intake, "seedsConfirmedDate"),
                            readNonEmptyString(placementAnswers, "seedsConfirmedDate"));
                    sowingDate = firstNonEmpty(
                            readNonEmptyString(snapshot, "sowingDate"),
                            readNonEmptyString(intake, "sowingDate"),
                            readNonEmptyString(placementAnswers, "sowingDate"));
                    transplantDate = firstNonEmpty(
                            readNonEmptyString(snapshot, "transplantDate"),
                            readNonEmptyString(intake, "transplantDate"),
                            readNonEmptyString(placementAnswers, "transplantDate"));
                    stopDate = firstNonEmpty(
                            readNonEmptyString(snapshot, "stopDate"),
                            readNonEmptyString(intake, "stopDate"),
                            readNonEmptyString(placementAnswers, "stopDate"));
                    phase3Date = firstNonEmpty(readNonEmptyString(snapshot, "phase3Date"), phase3Date);
                    phase4Date = firstNonEmpty(readNonEmptyString(snapshot, "phase4Date"), phase4Date);
                    phase5Date = firstNonEmpty(readNonEmptyString(snapshot, "phase5Date"), phase5Date);
                    placementDate = readNonEmptyString(placement, "placementDate");
                    if (placementDate == null) {
                        placementDate = readNonEmptyString(snapshot, "placementDate");
                    }
                    if (placementDate == null) {
                        Object createdAt = snapshot.child("placement").child("createdAt").getValue();
                        if (createdAt instanceof Number) {
                            placementDate = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
                                    .format(new Date(((Number) createdAt).longValue()));
                        }
                    }
                    Object intakePhaseValue = snapshot.child("intakeStartPhase").getValue();
                    if (!(intakePhaseValue instanceof Number)) {
                        intakePhaseValue = placement.child("startPhase").getValue();
                    }
                    if (!(intakePhaseValue instanceof Number)) {
                        intakePhaseValue = snapshot.child("placementStartPhase").getValue();
                    }
                    if (!(intakePhaseValue instanceof Number)) {
                        intakePhaseValue = intake.child("startPhase").getValue();
                    }
                    if (intakePhaseValue instanceof Number) {
                        intakeStartPhase = Math.max(1, Math.min(5, ((Number) intakePhaseValue).intValue()));
                    }
                    PlacementDebugDump.log(programId, programStartDate, seedsConfirmedDate,
                            sowingDate, transplantDate, stopDate, intakeStartPhase,
                            snapshot.child("placement").getValue(), selectedCultivar,
                            farmAreaHectares, appTodayLocal());
                    if (headerCard != null && selectedCultivar != null && programStartDate != null) {
                        updateCultivarInfo(selectedCultivar, programStartDate);
                        loadSummaryStats();
                        reloadTaskStatuses();
                    }
                    applyPhaseBackfill();
                    calendarView.removeDecorators();
                    addPhaseDecorators();
                    positionCalendarOnce();
                    setCalendarClickListener();
                    loadSummaryStats();
                    showCatchUpPromptFromIntent();
                } catch (RuntimeException error) {
                    Log.e(TAG, "Could not read saved milestone data", error);
                    Toast.makeText(Workprogram.this,
                            "Work program opened, but milestone data could not be loaded.",
                            Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(Workprogram.this,
                        "Could not load milestone status: " + error.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Nullable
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

    private Date appTodayDate() {
        try {
            return sdf.parse(appTodayLocal().toString());
        } catch (ParseException error) {
            return new Date(0);
        }
    }

    private void openCurrentExpenses() {
        if (programId == null || selectedCultivar == null || programStartDate == null) {
            Toast.makeText(this, "Missing required information", Toast.LENGTH_SHORT).show();
            return;
        }

        Intent intent = new Intent(Workprogram.this, CurrentExpensesActivity.class);
        intent.putExtra("programId", programId);
        intent.putExtra("cultivar", selectedCultivar);
        intent.putExtra("startDate", programStartDate);
        startActivity(intent);
    }

    private void openMilestones() {
        Intent intent = new Intent(this, MilestonesActivity.class);
        intent.putExtra("programId", programId);
        startActivityForResult(intent, DAILY_TASK_REQUEST);
    }

    private void attachLogsListener() {
        if (logsRef == null) return;
        if (logsListener != null) {
            logsRef.removeEventListener(logsListener);
        }
        loadTaskStatusesFromLocal();
        logsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                processTaskStatuses(snapshot);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                loadTaskStatusesFromLocal();
            }
        };
        logsRef.addValueEventListener(logsListener);
    }

    /** Paint cultivar, area, phase and dates from Room before any server read returns. */
    private void applyRoomProgram() {
        final String id = programId;
        new Thread(() -> {
            WorkProgramEntity entity = LocalDataManager.getInstance(this).getWorkProgramById(id);
            if (entity == null) return;
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (entity.areaSize > 0) farmAreaHectares = entity.areaSize;
                if (entity.cultivarName != null && !entity.cultivarName.isEmpty()) {
                    selectedCultivar = entity.cultivarName;
                }
                if (entity.startingDate != null && !entity.startingDate.isEmpty()) {
                    programStartDate = entity.startingDate;
                }
                seedsConfirmedDate = firstNonEmpty(entity.seedsConfirmedDate, seedsConfirmedDate);
                sowingDate = firstNonEmpty(entity.sowingDate, sowingDate);
                transplantDate = firstNonEmpty(entity.transplantDate, transplantDate);
                stopDate = firstNonEmpty(entity.stopDate, stopDate);
                phase3Date = firstNonEmpty(entity.phase3Date, phase3Date);
                phase4Date = firstNonEmpty(entity.phase4Date, phase4Date);
                phase5Date = firstNonEmpty(entity.phase5Date, phase5Date);
                placementDate = firstNonEmpty(entity.placementDate, placementDate);
                if (entity.intakeStartPhase > 0) {
                    intakeStartPhase = Math.max(1, Math.min(5, entity.intakeStartPhase));
                }
                if (headerCard != null && selectedCultivar != null && programStartDate != null
                        && !programStartDate.isEmpty()) {
                    updateCultivarInfo(selectedCultivar, programStartDate);
                }
                if (calendarView == null) return;
                applyPhaseBackfill();
                calendarView.removeDecorators();
                addPhaseDecorators();
                positionCalendarOnce();
                setCalendarClickListener();
                loadSummaryStats();
                showCatchUpPromptFromIntent();
            });
        }).start();
    }

    private void processTaskStatuses(DataSnapshot snapshot) {
        completedDates.clear();
        missedDates.clear();
        skippedDates.clear();
        accessibleDates.clear();
        java.util.Arrays.fill(carePhaseDays, 0);
        java.util.Arrays.fill(carePhaseNotDone, 0);
        careNotDonePhase.clear();
        Date today = appTodayDate();

        // Store all task statuses
        java.util.HashMap<String, String> taskStatuses = new java.util.HashMap<>();
        for (DataSnapshot child : snapshot.getChildren()) {
            String dateKey = child.getKey();
            String status = child.getValue(String.class);
            if (status != null) {
                taskStatuses.put(dateKey, status);
            }
        }
        
        processTaskStatusesMap(taskStatuses, today);
    }

    private void loadTaskStatusesFromLocal() {
        if (programId == null || userId == null) return;
        
        new Thread(() -> {
            List<TaskEntity> tasks = LocalDataManager.getInstance(Workprogram.this).getTasksFromLocal(userId, programId);
            runOnUiThread(() -> {
                java.util.HashMap<String, String> taskStatuses = new java.util.HashMap<>();
                for (TaskEntity task : tasks) {
                    taskStatuses.put(task.dateKey, task.status);
                }
                
                completedDates.clear();
                missedDates.clear();
                skippedDates.clear();
                accessibleDates.clear();
                Date today = appTodayDate();
                processTaskStatusesMap(taskStatuses, today);
                
                if (!LocalDataManager.isOnline(Workprogram.this)) {
                    Toast.makeText(Workprogram.this, "Showing offline task data", Toast.LENGTH_SHORT).show();
                }
            });
        }).start();
    }

    private void processTaskStatusesMap(java.util.HashMap<String, String> taskStatuses, Date today) {
        try {
            Date start = sdf.parse(programStartDate);
            if (start == null) return;
            
            Calendar checkCal = Calendar.getInstance();
            checkCal.setTime(start);
            Calendar futureCal = Calendar.getInstance();
            futureCal.setTime(today);
            futureCal.add(Calendar.DAY_OF_YEAR, 365);
            Date endDate = futureCal.getTime();
            String previousDateKey = null;
            
            java.time.LocalDate stopLimit = parseLocalDate(stopDate);
            while (!checkCal.getTime().after(endDate)) {
                String dateKey = sdf.format(checkCal.getTime());
                CalendarDay cd = parseCalendarDay(dateKey);
                if (cd == null) {
                    checkCal.add(Calendar.DAY_OF_YEAR, 1);
                    continue;
                }

                String status = taskStatuses.get(dateKey);
                java.time.LocalDate phaseDate = java.time.LocalDate.parse(dateKey);
                // No work days after harvest stop — phase 5 ends on stopDate.
                if (stopLimit != null && phaseDate.isAfter(stopLimit)) {
                    checkCal.add(Calendar.DAY_OF_YEAR, 1);
                    continue;
                }
                java.time.LocalDate placement = parseLocalDate(placementDate);
                boolean ongoing = placement != null;
                boolean future = phaseDate.isAfter(appTodayLocal());
                int phase = 0;
                try {
                    phase = new com.android.tomatoapp.task.data.PhaseTimeline(
                            java.time.LocalDate.parse(programStartDate),
                            parseLocalDate(sowingDate),
                            parseLocalDate(transplantDate),
                            parseLocalDate(phase3Date), parseLocalDate(phase4Date),
                            parseLocalDate(phase5Date),
                            stopDate == null ? null : java.time.LocalDate.parse(stopDate))
                            .phaseOf(phaseDate);
                } catch (RuntimeException error) {
                    Log.w(TAG, "Could not determine phase for " + dateKey, error);
                }
                boolean beforePlacement = ProgramHistory.shouldTreatAsCompleted(
                        phaseDate, placement);
                boolean earlierThanSelectedPhase = ongoing
                        && phase > 0 && phase < intakeStartPhase;
                if (future && !"completed".equals(status)) {
                    status = null;
                    taskStatuses.remove(dateKey);
                    completedDates.remove(cd);
                    missedDates.remove(cd);
                    skippedDates.remove(cd);
                }
                if (!future && (beforePlacement || earlierThanSelectedPhase)) {
                    status = "completed";
                    taskStatuses.put(dateKey, status);
                    completedDates.add(cd);
                    missedDates.remove(cd);
                    skippedDates.remove(cd);
                }
                boolean historicalOrFuture = future || beforePlacement || earlierThanSelectedPhase;
                if (historicalOrFuture && !"completed".equals(status)) {
                    status = null;
                    taskStatuses.remove(dateKey);
                }
                String previousStatus = previousDateKey == null ? null : taskStatuses.get(previousDateKey);
                boolean nextDayAfterCompleted = future
                        && ("completed".equals(previousStatus) || "skipped".equals(previousStatus));
                boolean activePhaseThroughToday = ongoing && phase >= intakeStartPhase
                        && !checkCal.getTime().after(today);
                boolean isFirstDay = previousDateKey == null;
                if (isFirstDay || (nextDayAfterCompleted || !future) && ((ongoing && ProgramHistory.isAccessible(
                        phaseDate, placement,
                        appTodayLocal(), true))
                        || previousDateKey == null
                        || "completed".equals(previousStatus)
                        || "skipped".equals(previousStatus)
                        || "completed".equals(status)
                        || activePhaseThroughToday)) {
                    accessibleDates.add(cd);
                }
                boolean countableTasks = false;
                if (!historicalOrFuture && phase >= 1 && phase <= 5) {
                    countableTasks = getScheduledActionTaskCount(checkCal.getTime()) > 0;
                }
                if ("completed".equals(status)) {
                    completedDates.add(cd);
                } else if (!future && "skipped".equals(status)) {
                    skippedDates.add(cd);
                } else if (!historicalOrFuture && !"completed".equals(status)
                        && !"skipped".equals(status)
                        && ProgramHistory.isEligibleForMissed(
                        phaseDate, placement, appTodayLocal(), phase, intakeStartPhase,
                        countableTasks)) {
                    missedDates.add(cd);
                }
                if (countableTasks && ProgramHistory.isEligibleForMissed(
                        phaseDate, placement, appTodayLocal(), phase, intakeStartPhase,
                        true)) {
                    carePhaseDays[phase]++;
                    if (!"completed".equals(status)) {
                        carePhaseNotDone[phase]++;
                        careNotDonePhase.put(dateKey, phase);
                    }
                }
                previousDateKey = dateKey;
                checkCal.add(Calendar.DAY_OF_YEAR, 1);
            }
        } catch (ParseException e) {
            Log.e(TAG, "Error calculating accessible dates", e);
        }

        // Calculate tasks due for today
        int tasksDue = 0;
        String todayKey = sdf.format(today);
        String todayStatus = taskStatuses.get(todayKey);
        
        // If today is pending or not yet logged, show tasks count for today
        if (todayStatus == null || "pending".equals(todayStatus)) {
            int maturityDays = getMaturityDays(selectedCultivar);
            int dayNumber = calculateAdjustedDayNumber(today);
            if (dayNumber > 0 && dayNumber <= maturityDays) {
                // Fetch task count for the current day from the schedule
                tasksDue = getScheduledActionTaskCount(today);
            }

        }
        
        final int finalTasksDue = tasksDue;
        runOnUiThread(() -> {
            if (summaryTasksDue != null) {
                summaryTasksDue.setText(String.valueOf(finalTasksDue));
            }
        });

        updateTaskWarningBanner();
        calendarView.removeDecorators();
        addPhaseDecorators();
        calendarView.addDecorator(new CompletedDecorator(new HashSet<>(completedDates), Workprogram.this));
        calendarView.addDecorator(new MissedDecorator(new HashSet<>(missedDates), Workprogram.this));
        calendarView.addDecorator(new SkippedDecorator(new HashSet<>(skippedDates), Workprogram.this));
        updateProgressCard();
    }

    private void updateProgressCard() {
        if (progressCard == null || programStartDate == null || programStartDate.isEmpty()) return;
        try {
            java.time.LocalDate start = java.time.LocalDate.parse(programStartDate);
            java.time.LocalDate today = appTodayLocal();
            java.time.LocalDate transplant = parseLocalDate(transplantDate);
            java.time.LocalDate stop = parseLocalDate(stopDate);
            java.time.LocalDate seeds = parseLocalDate(seedsConfirmedDate);
            java.time.LocalDate sowing = parseLocalDate(sowingDate);
            java.util.Set<java.time.LocalDate> completed = new java.util.HashSet<>();
            for (CalendarDay day : completedDates) {
                completed.add(java.time.LocalDate.of(day.getYear(), day.getMonth() + 1, day.getDay()));
            }
            java.time.LocalDate p3 = parseLocalDate(phase3Date);
            java.time.LocalDate p4 = parseLocalDate(phase4Date);
            java.time.LocalDate p5 = parseLocalDate(phase5Date);
            ProgressCalculator.Result result = ProgressCalculator.calculate(
                    start, seeds, sowing, transplant, stop, parseLocalDate(placementDate),
                    intakeStartPhase, getGrowthHabit(selectedCultivar), getSelectedAreaHectares(),
                    today, completed, p3, p4, p5);
            int overallPct = result.overall;
            int[] phasePct = result.stages;
            int missed = missedDates.size();
            int skipped = skippedDates.size();
            int totalDays = Math.max(1, calculateDayNumber(programStartDate,
                    java.util.Date.from(today.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant())));
            int daysElapsed = Math.max(totalDays, completedDates.size());

            if (progressBarOverall != null) progressBarOverall.setProgress(overallPct);
            if (progressPercent != null) progressPercent.setText(overallPct + "%");
            if (progressDayLabel != null) {
                progressDayLabel.setText(String.format(Locale.getDefault(),
                        "Day %d  ·  %d%% complete", daysElapsed, overallPct));
            }

            setPhaseBar(progressPhase1, progressPhase1Pct, phasePct[0]);
            setPhaseBar(progressPhase2, progressPhase2Pct, phasePct[1]);
            setPhaseBar(progressPhase3, progressPhase3Pct, phasePct[2]);
            setPhaseBar(progressPhase4, progressPhase4Pct, phasePct[3]);
            setPhaseBar(progressPhase5, progressPhase5Pct, phasePct[4]);

            if (progressStatCompleted != null) progressStatCompleted.setText(String.valueOf(result.completed));
            if (progressStatMissed != null) progressStatMissed.setText(String.valueOf(missed));
            if (progressStatSkipped != null) progressStatSkipped.setText(String.valueOf(skipped));
            loadCareGapReasons();

            if (programId != null && !programId.isEmpty() && userId != null) {
                int currentPhase = new com.android.tomatoapp.task.data.PhaseTimeline(
                        start, sowing, transplant, p3, p4, p5, stop).phaseOf(today);
                currentPhase = Math.max(1, Math.min(5, currentPhase));
                double[] phaseRates = new double[phasePct.length];
                for (int i = 0; i < phasePct.length; i++) phaseRates[i] = phasePct[i];
                LocalDataManager.getInstance(this).saveProgress(
                        userId, programId, overallPct, phaseRates, currentPhase);
            }
        } catch (RuntimeException error) {
            Log.w(TAG, "Could not compute progress", error);
        }
    }

    /**
     * Writes only phase dates that are still null. Reads Room so a stale server
     * snapshot cannot replace a date the farmer already saved on this device.
     */
    private void applyPhaseBackfill() {
        if (programId == null || programId.isEmpty() || userId == null) return;
        final String id = programId;
        final String uid = userId;
        final int startPhase = intakeStartPhase;
        final java.time.LocalDate today = appTodayLocal();
        new Thread(() -> {
            com.android.tomatoapp.workprogram.data.WorkProgramEntity entity =
                    LocalDataManager.getInstance(Workprogram.this).getWorkProgramById(id);
            if (entity == null) return;
            java.util.Map<String, java.time.LocalDate> fills =
                    com.android.tomatoapp.task.data.PhaseBackfill.fill(
                            parseLocalDate(entity.transplantDate),
                            parseLocalDate(entity.phase3Date),
                            parseLocalDate(entity.phase4Date),
                            parseLocalDate(entity.phase5Date),
                            parseLocalDate(entity.placementDate),
                            entity.intakeStartPhase > 0 ? entity.intakeStartPhase : startPhase,
                            today);
            if (fills.isEmpty()) return;
            java.util.Map<String, Object> fields = new java.util.LinkedHashMap<>();
            for (java.util.Map.Entry<String, java.time.LocalDate> entry : fills.entrySet()) {
                fields.put(entry.getKey(), entry.getValue().toString());
                Log.d(TAG, "Backfill " + id + " set " + entry.getKey() + "=" + entry.getValue()
                        + " (null phase date only)");
            }
            LocalDataManager.getInstance(Workprogram.this).updateProgramFields(uid, id, fields);
            runOnUiThread(() -> {
                if (isFinishing() || !id.equals(programId)) return;
                if ((phase3Date == null || phase3Date.isEmpty()) && fills.containsKey("phase3Date")) {
                    phase3Date = fills.get("phase3Date").toString();
                }
                if ((phase4Date == null || phase4Date.isEmpty()) && fills.containsKey("phase4Date")) {
                    phase4Date = fills.get("phase4Date").toString();
                }
                if ((phase5Date == null || phase5Date.isEmpty()) && fills.containsKey("phase5Date")) {
                    phase5Date = fills.get("phase5Date").toString();
                }
                if (calendarView != null) {
                    calendarView.removeDecorators();
                    addPhaseDecorators();
                }
                reloadTaskStatuses();
            });
        }).start();
    }

    private java.time.LocalDate parseLocalDate(String value) {
        return value == null || value.isEmpty() ? null : java.time.LocalDate.parse(value);
    }

    private static String earliestDate(String fallback, String... dates) {
        String earliest = fallback;
        for (String value : dates) {
            if (value != null && !value.isEmpty()
                    && (earliest == null || value.compareTo(earliest) < 0)) {
                earliest = value;
            }
        }
        return earliest;
    }

    private java.time.LocalDate appTodayLocal() {
        return AppClock.today(this);
    }

    private void loadCareGapReasons() {
        if (progressCareGaps == null) return;
        final int[] days = java.util.Arrays.copyOf(carePhaseDays, carePhaseDays.length);
        final int[] notDone = java.util.Arrays.copyOf(carePhaseNotDone, carePhaseNotDone.length);
        final java.util.Map<String, Integer> dates = new java.util.HashMap<>(careNotDonePhase);
        final String uid = userId;
        final String pid = programId;
        new Thread(() -> {
            int[] rain = new int[6];
            int[] disease = new int[6];
            if (uid != null && pid != null) {
                for (TaskEntity task : LocalDataManager.getInstance(Workprogram.this)
                        .getTasksFromLocal(uid, pid)) {
                    Integer phase = task.dateKey == null ? null : dates.get(task.dateKey);
                    if (phase == null || phase < 1 || phase > 5) continue;
                    if ("Rain / bad weather".equals(task.skipReason)) rain[phase]++;
                    else if ("Saw signs of disease or pests".equals(task.skipReason)) disease[phase]++;
                }
            }
            String text = formatCareGaps(days, notDone, rain, disease);
            runOnUiThread(() -> {
                if (progressCareGaps == null || isFinishing() || isDestroyed()) return;
                if (text.isEmpty()) {
                    progressCareGaps.setVisibility(View.GONE);
                } else {
                    progressCareGaps.setText(text);
                    progressCareGaps.setVisibility(View.VISIBLE);
                }
            });
        }).start();
    }

    private String formatCareGaps(int[] days, int[] notDone, int[] rain, int[] disease) {
        StringBuilder text = new StringBuilder();
        for (int phase = 1; phase <= 5; phase++) {
            if (notDone[phase] <= 0) continue;
            if (text.length() > 0) text.append('\n');
            text.append("Phase ").append(phase).append(": ")
                    .append(notDone[phase]).append(" of ").append(days[phase])
                    .append(" days not done");
            String reasons = formatCareReasons(rain[phase], disease[phase]);
            if (!reasons.isEmpty()) text.append(' ').append(reasons);
        }
        return text.toString();
    }

    private String formatCareReasons(int rain, int disease) {
        if (rain <= 0 && disease <= 0) return "";
        StringBuilder text = new StringBuilder("(");
        if (rain > 0) text.append(rain).append(" rain");
        if (disease > 0) {
            if (rain > 0) text.append(", ");
            text.append(disease).append(" disease signs");
        }
        text.append(')');
        return text.toString();
    }

    private void setPhaseBar(android.widget.ProgressBar bar, TextView label, int pct) {
        if (bar   != null) bar.setProgress(pct);
        if (label != null) label.setText(pct + "%");
    }

    private int getScheduledActionTaskCount(Date day) {
        try {
            return getScheduledActionTaskCount(java.time.LocalDate.parse(sdf.format(day)));
        } catch (RuntimeException error) {
            Log.w(TAG, "Could not calculate scheduled task count", error);
            return 0;
        }
    }

    private int getScheduledActionTaskCount(java.time.LocalDate current) {
        try {
            java.time.LocalDate planting = java.time.LocalDate.parse(programStartDate);
            java.time.LocalDate seeds = seedsConfirmedDate == null ? null : java.time.LocalDate.parse(seedsConfirmedDate);
            java.time.LocalDate sowing = sowingDate == null ? null : java.time.LocalDate.parse(sowingDate);
            java.time.LocalDate transplant = transplantDate == null ? null : java.time.LocalDate.parse(transplantDate);
            java.time.LocalDate stop = stopDate == null ? null : java.time.LocalDate.parse(stopDate);
            TomatoWorkProgramScheduler.Input input = new TomatoWorkProgramScheduler.Input(
                    planting, getSelectedAreaHectares(), getGrowthHabit(selectedCultivar), seeds, sowing, transplant,
                    stop, current, TomatoWorkProgramScheduler.DEFAULT_HECTARES_PER_PLOWING_DAY, 0,
                    parseLocalDate(phase3Date), parseLocalDate(phase4Date), parseLocalDate(phase5Date));
            int count = 0;
            for (TaskModel task : TomatoWorkProgramScheduler.getTasksForDate(input, current)) {
                if ("MAIN".equals(task.type) || "MAINTENANCE".equals(task.type)) count++;
            }
            return count;
        } catch (RuntimeException error) {
            Log.w(TAG, "Could not calculate scheduled task count", error);
            return 0;
        }
    }



    private boolean isBeforeStartDate(String clickedDate, String startDate) {
        try {
            Date d1 = sdf.parse(clickedDate);
            Date d2 = sdf.parse(startDate);
            return d1 != null && d2 != null && d1.before(d2);
        } catch (ParseException e) { Log.e(TAG, "Error comparing dates", e); return false; }
    }

    private CalendarDay parseCalendarDay(String dateStr) {
        try {
            Date d = sdf.parse(dateStr);
            if (d != null) {
                Calendar cal = Calendar.getInstance();
                cal.setTime(d);
                return CalendarDay.from(cal);
            }
        } catch (ParseException e) { Log.e(TAG, "Error parsing calendar day from " + dateStr, e); }
        return null;
    }

    @Override public boolean onCreateOptionsMenu(Menu menu) {
        return true; // no back button menu
    }


    /**
     * Updates the cultivar information in the header card
     */
    private void updateCultivarInfo(String cultivar, String startDate) {
        if (cultivarNameText != null) cultivarNameText.setText(cultivar);
        
        if (startDateText != null) {
            try {
                Date date = sdf.parse(startDate);
                if (date != null) {
                    SimpleDateFormat displayFormat = new SimpleDateFormat("MMMM d, yyyy", Locale.getDefault());
                    startDateText.setText("Started: " + displayFormat.format(date));
                    
                    // Update Season tag: Wet (June-Nov) or Dry (Dec-May)
                    if (seasonTagText != null) {
                        Calendar cal = Calendar.getInstance();
                        cal.setTime(date);
                        int month = cal.get(Calendar.MONTH); // 0-based
                        String season = (month >= 5 && month <= 10) ? "Wet Season" : "Dry Season";
                        seasonTagText.setText(season);
                    }
                }
            } catch (ParseException e) {
                startDateText.setText("Started: " + startDate);
            }
        }
        
        // Handle image vs emoji
        if (cultivarImage != null && cultivarEmoji != null) {
            // Use the correct method name from the project (getCultivarImageResource)
            int imageRes = CultivarImageHelper.getCultivarImageResource(cultivar);
            if (imageRes != 0) {
                cultivarImage.setImageResource(imageRes);
                cultivarImage.setVisibility(View.VISIBLE);
                cultivarEmoji.setVisibility(View.GONE);
            } else {
                cultivarImage.setVisibility(View.GONE);
                cultivarEmoji.setVisibility(View.VISIBLE);
                cultivarEmoji.setText("🍅");
            }
        }
    }

    public static class WorkProgramModel {
        public String cultivar;
        public String startDate;
        public String landArea;
        public WorkProgramModel() {}
        public WorkProgramModel(String cultivar, String startDate, String landArea) {
            this.cultivar = cultivar;
            this.startDate = startDate;
            this.landArea = landArea;
        }
    }
}
