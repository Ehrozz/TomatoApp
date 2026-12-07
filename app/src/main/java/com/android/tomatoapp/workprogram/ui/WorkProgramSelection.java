package com.android.tomatoapp.workprogram.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.appcompat.app.AlertDialog;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import android.util.Log;

import com.android.tomatoapp.R;
import com.android.tomatoapp.common.utils.CultivarImageHelper;
import com.android.tomatoapp.common.utils.PhaseHelper;
import com.android.tomatoapp.common.utils.AppClock;
import com.android.tomatoapp.common.utils.PlacementDebugDump;
import com.android.tomatoapp.task.data.TaskModel;
import com.android.tomatoapp.task.data.TomatoWorkProgramScheduler;
import com.android.tomatoapp.task.data.ScheduledTask;
import com.android.tomatoapp.task.data.TaskTemplate;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.android.tomatoapp.core.ui.BaseBottomNavActivity;
import com.android.tomatoapp.financial.ui.DailyExpensesActivity;
import com.android.tomatoapp.settings.data.SettingsPreferences;
import com.android.tomatoapp.workprogram.data.WorkProgramEntity;
import com.android.tomatoapp.workprogram.data.WorkProgramNodeMap;
import com.android.tomatoapp.workprogram.data.IntakeAnswers;

public class WorkProgramSelection extends BaseBottomNavActivity {

    private RecyclerView recyclerView;
    private ExtendedFloatingActionButton btnAdd;
    private CultivarAdapter adapter;
    private List<Cultivar> cultivarList = new ArrayList<>();
    private TextView programCountText;
    private View emptyState;
    private ImageView headerMenuButton;

    private DatabaseReference dbRef;
    private String userId;
    private String currentSortOrder = "date_desc"; // Default: newest first
    private ValueEventListener programsListener;
    private boolean offlineToastShown = false;
    private boolean programCreateInProgress = false;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_work_program_selection);

        recyclerView = findViewById(R.id.workProgramRecycler);
        recyclerView.setLayoutManager(new GridLayoutManager(this, 2));
        adapter = new CultivarAdapter(cultivarList);
        recyclerView.setAdapter(adapter);

        btnAdd = findViewById(R.id.fabAddProgram);
        programCountText = findViewById(R.id.programCountText);
        emptyState = findViewById(R.id.emptyState);
        headerMenuButton = findViewById(R.id.headerMenuButton);

        // Setup Bottom Navigation
        setupBottomNavigation();

        // Check if user is logged in
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(this, "Please log in to continue", Toast.LENGTH_SHORT).show();
            com.android.tomatoapp.core.ui.NavigationHelper.openLoginClearingTask(this);
            return;
        }
        
        userId = currentUser.getUid();
        com.android.tomatoapp.common.ui.tutorial.ModuleSpotlightTutorial.maybeStart(
                this, com.android.tomatoapp.common.managers.TutorialManager.Module.WORK_PROGRAMS);
        dbRef = FirebaseDatabase.getInstance().getReference("users").child(userId).child("workPrograms");
        dbRef.keepSynced(true);

        // Load data with offline fallback
        loadWorkPrograms();

        // Set up Firebase listener for real-time updates (when online)
        programsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                // The list is Room. This snapshot only pulls, including the disk cache while offline.
                LocalDataManager.getInstance(WorkProgramSelection.this)
                        .syncWorkProgramsFromFirebase(userId, () -> loadWorkProgramsFromLocal());
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e("WorkProgramSelection", "Program listener cancelled", error.toException());
                loadWorkProgramsFromLocal();
            }
        };
        dbRef.addValueEventListener(programsListener);


        btnAdd.setOnClickListener(v -> showAddProgramChoice());

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Work Program");
        }

        // Header menu button - Sort options
        headerMenuButton.setOnClickListener(v -> showSortMenu());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (dbRef != null && programsListener != null) dbRef.removeEventListener(programsListener);
    }

    private void showAddProgramChoice() {
        AppClock.clearOverride(this); 
        new AlertDialog.Builder(this)
                .setTitle("Add work program")
                .setItems(new String[]{"Start new program", "Add ongoing planting"}, (dialog, which) -> {
                    showAddProgramDialog(which == 1);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAddProgramDialog() {
        showAddProgramDialog(false);
    }

    private void showAddProgramDialog(boolean ongoing) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_work_program, null);
        
        
        android.widget.AutoCompleteTextView cultivarSpinner = dialogView.findViewById(R.id.cultivarSpinner);
        com.google.android.material.textfield.TextInputEditText landAreaInput = dialogView.findViewById(R.id.landAreaInput);
        com.google.android.material.textfield.TextInputEditText startDateInput = dialogView.findViewById(R.id.startDateInput);
        com.google.android.material.button.MaterialButton btnSubmit = dialogView.findViewById(R.id.btnSubmit);
        TextView addProgramTitle = dialogView.findViewById(R.id.addProgramTitle);
        View ongoingBanner = dialogView.findViewById(R.id.ongoingBanner);
        if (ongoing) {
            addProgramTitle.setText("Add ongoing planting");
            ongoingBanner.setVisibility(View.VISIBLE);
        }

        // Cultivar data from centralized WorkProgramDataHelper
        final String[][] cultivarsData = com.android.tomatoapp.workprogram.data.WorkProgramDataHelper.cultivarsData;

        String[] cultivarNames = com.android.tomatoapp.workprogram.data.WorkProgramDataHelper.SELECTABLE_CULTIVARS;

        // String[] cultivarNames = new String[cultivarsData.length];
        // for (int i = 0; i < cultivarsData.length; i++) {
        //     cultivarNames[i] = cultivarsData[i][0];
        // }

        android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<String>(this,
                android.R.layout.simple_dropdown_item_1line, cultivarNames) {
            @Override
            public View getView(int position, View convertView, android.view.ViewGroup parent) {
                View view = super.getView(position, convertView, parent);
                android.widget.TextView textView = view.findViewById(android.R.id.text1);
                if (textView != null) textView.setTextColor(ContextCompat.getColor(getContext(), R.color.text));
                view.setBackgroundColor(ContextCompat.getColor(getContext(), R.color.surface));
                return view;
            }

            @Override
            public View getDropDownView(int position, View convertView, android.view.ViewGroup parent) {
                View view = super.getDropDownView(position, convertView, parent);
                android.widget.TextView textView = view.findViewById(android.R.id.text1);
                if (textView != null) textView.setTextColor(ContextCompat.getColor(getContext(), R.color.text));
                view.setBackgroundColor(ContextCompat.getColor(getContext(), R.color.surface));
                return view;
            }
        };
        cultivarSpinner.setAdapter(adapter);
        cultivarSpinner.setText(cultivarNames[0], false);
     
        // Date Picker logic
        final java.time.LocalDate appToday = AppClock.today(this);
        final long todayStart = appToday.atStartOfDay(java.time.ZoneId.systemDefault())
                .toInstant().toEpochMilli();
        final long todayEnd = todayStart + 86_399_000L;

        final java.util.Calendar calendar = java.util.Calendar.getInstance();
        calendar.setTimeInMillis(todayStart);

        final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        startDateInput.setText(sdf.format(calendar.getTime()));

        startDateInput.setOnClickListener(v -> {
            android.app.DatePickerDialog picker = new android.app.DatePickerDialog(this,
                    (view, year, month, dayOfMonth) -> {
                        calendar.set(year, month, dayOfMonth);
                        startDateInput.setText(sdf.format(calendar.getTime()));
                    }, calendar.get(java.util.Calendar.YEAR),
                    calendar.get(java.util.Calendar.MONTH),
                    calendar.get(java.util.Calendar.DAY_OF_MONTH));

            if (ongoing) {
                picker.getDatePicker().setMaxDate(todayEnd); // Enh 5: today or past
            } else {
                picker.getDatePicker().setMinDate(todayStart); // Enh 4: today or future
            }

            picker.show();
        });

        AlertDialog dialog = new AlertDialog.Builder(this, R.style.CustomAlertDialog)
                .setView(dialogView)
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        btnSubmit.setOnClickListener(v -> {
            if (programCreateInProgress) return;
            String cultivar = cultivarSpinner.getText() != null ? cultivarSpinner.getText().toString() : "";
            String areaStr = landAreaInput.getText() != null ? landAreaInput.getText().toString().trim() : "";
            String date = startDateInput.getText() != null ? startDateInput.getText().toString() : "";

            if (cultivar.isEmpty() || areaStr.isEmpty() || date.isEmpty()) {
                Toast.makeText(this, "Please fill all fields", Toast.LENGTH_SHORT).show();
                return;
            }

            double area = parseLandAreaHectares(areaStr);
            if (area <= 0) {
                Toast.makeText(this, "Enter a valid land area in hectares (greater than 0)", Toast.LENGTH_SHORT).show();
                return;
            }

            if (!ongoing) {
                btnSubmit.setEnabled(false);
                saveNewWorkProgram(cultivar, area, date, dialog, null, null, btnSubmit);
                return;
            }
            new WorkProgramIntakeDialog(this, cultivar, new WorkProgramIntakeDialog.Callback() {
                @Override
                public void onCompleted(com.android.tomatoapp.workprogram.data.IntakeAnswers answers,
                                        com.android.tomatoapp.workprogram.data.IntakeAnswers.Evaluation evaluation) {
                    String dateError = answers.validateDates(evaluation.startPhase, AppClock.today(WorkProgramSelection.this));
                    if (dateError != null) {
                        Toast.makeText(WorkProgramSelection.this,
                                dateError,
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    new AlertDialog.Builder(WorkProgramSelection.this)
                            .setTitle("Ongoing planting summary")
                            .setMessage("We will place you in Phase " + evaluation.startPhase
                                    + ". Earlier tasks, milestones and progress will be marked done.")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Continue", (summary, which) -> {
                                btnSubmit.setEnabled(false);
                                saveNewWorkProgram(cultivar, area, date, dialog, answers, evaluation, btnSubmit);
                            })
                            .show();
                }

                @Override
                public void onCancelled() { }
            }).show();
        });

        dialog.show();
    }

    private boolean datesMatchPlacement(IntakeAnswers answers,
                                        IntakeAnswers.Evaluation evaluation,
                                        String cultivar) {
        if (answers == null || evaluation == null) return true;
        try {
            java.time.LocalDate appToday = AppClock.today(this);
            java.time.LocalDate planting = appToday;
            java.time.LocalDate seeds = parseDateOrNull(answers.seedsConfirmedDate);
            java.time.LocalDate sowing = parseDateOrNull(answers.sowingDate);
            java.time.LocalDate transplant = parseDateOrNull(answers.transplantDate);
            java.time.LocalDate stop = parseDateOrNull(answers.stopDate);
            if (seeds != null && sowing != null && seeds.isAfter(sowing)) return false;
            if (sowing != null && transplant != null && sowing.isAfter(transplant)) return false;
            if (transplant != null && transplant.isAfter(appToday)) return false;
            int phase = com.android.tomatoapp.task.data.TaskSchedule.getPhaseNumber(
                    planting, transplant, stop, appToday);
            return phase == evaluation.startPhase;
        } catch (RuntimeException error) {
            Log.w("WorkProgramSelection", "Could not validate placement dates", error);
            return false;
        }
    }

    private static java.time.LocalDate parseDateOrNull(String value) {
        return value == null || value.trim().isEmpty()
                ? null : java.time.LocalDate.parse(value);
    }

    private static double parseLandAreaHectares(String input) {
        if (input == null) return -1;
        String s = input.trim().replace(',', '.');
        if (s.isEmpty()) return -1;
        try {
            double v = Double.parseDouble(s);
            if (Double.isNaN(v) || Double.isInfinite(v) || v <= 0 || v > 1000) return -1;
            return v;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void saveNewWorkProgram(String cultivar, double area, String startDate,
                                    AlertDialog dialog,
                                    com.android.tomatoapp.workprogram.data.IntakeAnswers answers,
                                    com.android.tomatoapp.workprogram.data.IntakeAnswers.Evaluation evaluation,
                                    View createButton) {
        if (programCreateInProgress) return;
        if (dbRef == null || userId == null) {
            if (createButton != null) createButton.setEnabled(true);
            return;
        }
        programCreateInProgress = true;
        if (createButton != null) createButton.setEnabled(false);

        String id = dbRef.push().getKey();
        if (id == null) {
            programCreateInProgress = false;
            if (createButton != null) createButton.setEnabled(true);
            return;
        }

        String plantingStartDate = (startDate == null || startDate.isEmpty())
        ? AppClock.today(this).toString()
        : startDate;
        int startPhase = evaluation != null ? evaluation.startPhase : 1;
        String today = AppClock.today(this).toString();
        java.util.Map<String, Object> intake = answers == null ? null : answers.toMap(startPhase);
        Long plantCount = null;
        if (answers != null && answers.plantCount != null && !answers.plantCount.isEmpty()) {
            try {
                plantCount = Long.parseLong(answers.plantCount);
            } catch (NumberFormatException ignored) {
            }
        }
        long createdAt = System.currentTimeMillis();

        WorkProgramNodeMap.Input input = new WorkProgramNodeMap.Input();
        input.cultivarName = cultivar;
        input.startingDate = plantingStartDate;
        input.areaSize = area;
        input.intakeStartPhase = startPhase;
        input.intake = intake;
        input.plantingStartDate = plantingStartDate;
        input.includePlacement = answers != null;
        input.placementDate = today;
        input.placementSource = "onboarding";
        input.placementCreatedAt = createdAt;
        input.plantCount = plantCount;
        if (answers != null) {
            input.seedsConfirmedDate = answers.seedsConfirmedDate;
            input.sowingDate = answers.sowingDate;
            input.transplantDate = answers.transplantDate;
            input.stopDate = answers.stopDate;
            com.android.tomatoapp.task.data.PhaseBackfill.Estimate estimate =
                    com.android.tomatoapp.task.data.PhaseBackfill.intakeEstimate(
                            parseDateOrNull(answers.transplantDate),
                            parseDateOrNull(today), startPhase);
            if (estimate.phase3 != null && intake != null) {
                input.phase3Date = estimate.phase3.toString();
                intake.put("phase3DateEstimated", true);
            }
            if (estimate.phase4 != null && intake != null) {
                input.phase4Date = estimate.phase4.toString();
                intake.put("phase4DateEstimated", true);
            }
            if (estimate.phase5 != null && intake != null) {
                input.phase5Date = estimate.phase5.toString();
                intake.put("phase5DateEstimated", true);
            }
        }
        java.util.Map<String, Object> data = WorkProgramNodeMap.build(input);

        String phasesJson = com.android.tomatoapp.workprogram.data.WorkProgramDataHelper.calculatePhasesJson(cultivar, plantingStartDate);
        WorkProgramEntity entity = new WorkProgramEntity(
                id, userId, cultivar, area, plantingStartDate, phasesJson, null,
                0.0, 0.0, 0.0, 0.0,
                0.0, 0.0, 0.0, 0.0, 0.0,
                0, 0, 0, 0, 0.0
        );
        entity.intakeStartPhase = startPhase;
        if (answers != null) {
            entity.seedsConfirmedDate = answers.seedsConfirmedDate;
            entity.sowingDate = answers.sowingDate;
            entity.transplantDate = answers.transplantDate;
            entity.stopDate = answers.stopDate;
            entity.phase3Date = input.phase3Date;
            entity.phase4Date = input.phase4Date;
            entity.phase5Date = input.phase5Date;
            entity.placementDate = today;
            if (plantCount != null) entity.plantCount = plantCount.intValue();
        }
        java.util.Map<String, Object> placement = null;
        Object placementValue = data.get("placement");
        if (placementValue instanceof java.util.Map) {
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> cast = (java.util.Map<String, Object>) placementValue;
            placement = cast;
        }
        entity.extraJson = LocalDataManager.buildExtraJson(
                intake, placement, answers == null ? null : "onboarding", plantingStartDate);

        final String programId = id;
        LocalDataManager.getInstance(this).createProgram(entity, data, new LocalDataManager.LocalWriteCallback() {
            @Override
            public void onSuccess() {
                PlacementDebugDump.log(programId, plantingStartDate,
                        answers == null ? null : answers.seedsConfirmedDate,
                        answers == null ? null : answers.sowingDate,
                        answers == null ? null : answers.transplantDate,
                        answers == null ? null : answers.stopDate,
                        startPhase, intake, cultivar, area, AppClock.today(WorkProgramSelection.this));
                if (LocalDataManager.isOnline(WorkProgramSelection.this)) {
                    Toast.makeText(WorkProgramSelection.this,
                            "Program starts at Phase " + startPhase, Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(WorkProgramSelection.this,
                            "Saved. Will sync when online", Toast.LENGTH_SHORT).show();
                }
                LocalDataManager.getInstance(WorkProgramSelection.this)
                        .collectWeatherOrDefer(WorkProgramSelection.this, programId, plantingStartDate);
                dialog.dismiss();
                Intent openProgram = new Intent(WorkProgramSelection.this, Workprogram.class);
                openProgram.putExtra("programId", programId);
                openProgram.putExtra("cultivar", cultivar);
                openProgram.putExtra("startDate", plantingStartDate);
                if (evaluation != null && evaluation.catchUpPhases != null
                        && !evaluation.catchUpPhases.isEmpty()) {
                    openProgram.putIntegerArrayListExtra("catchUpQueue",
                            new ArrayList<>(evaluation.catchUpPhases));
                    openProgram.putExtra("catchUpExpenseDate",
                            catchUpExpenseDate(plantingStartDate, answers, evaluation));
                }
                startActivity(openProgram);
                programCreateInProgress = false;
            }

            @Override
            public void onFailure(Exception error) {
                programCreateInProgress = false;
                if (createButton != null) createButton.setEnabled(true);
                Toast.makeText(WorkProgramSelection.this,
                        "Could not save the work program on this device.", Toast.LENGTH_LONG).show();
            }
        });
    }

    private String catchUpExpenseDate(String startDate,
                                      com.android.tomatoapp.workprogram.data.IntakeAnswers answers,
                                      com.android.tomatoapp.workprogram.data.IntakeAnswers.Evaluation evaluation) {
        if (answers == null || evaluation == null || evaluation.catchUpPhases == null
                || evaluation.catchUpPhases.isEmpty()) return startDate;
        int first = evaluation.catchUpPhases.get(0);
        if (first == 1 && answers.sowingDate != null && !answers.sowingDate.isEmpty()) {
            return answers.sowingDate;
        }
        if (first >= 2 && answers.transplantDate != null && !answers.transplantDate.isEmpty()) {
            return answers.transplantDate;
        }
        return startDate;
    }

    private static String earliestDate(String fallback, String... dates) {
        String earliest = fallback;
        for (String value : dates) {
            if (value == null || value.trim().isEmpty()) continue;
            if (earliest == null || earliest.isEmpty() || value.compareTo(earliest) < 0) earliest = value;
        }
        return earliest;
    }

    private void showCatchUpExpensesDialog(String programId, String cultivar, String startDate,
                                           com.android.tomatoapp.workprogram.data.IntakeAnswers answers,
                                           com.android.tomatoapp.workprogram.data.IntakeAnswers.Evaluation evaluation) {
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
                    String expenseDate = startDate;
                    if (answers != null) {
                        Integer first = selectedPhases.get(0);
                        if (first == 1 && !answers.sowingDate.isEmpty()) expenseDate = answers.sowingDate;
                        if (first == 2 && !answers.transplantDate.isEmpty()) expenseDate = answers.transplantDate;
                        if (first >= 3 && !answers.transplantDate.isEmpty()) expenseDate = answers.transplantDate;
                    }
                    Intent intent = new Intent(this, DailyExpensesActivity.class);
                    intent.putExtra("programId", programId);
                    intent.putExtra("cultivar", cultivar);
                    intent.putExtra("date", expenseDate);
                    intent.putExtra("programStartDate", startDate);
                    intent.putExtra("catchUpPhase", selectedPhases.get(0));
                    intent.putIntegerArrayListExtra("catchUpQueue", selectedPhases);
                    startActivity(intent);
                    Toast.makeText(this, "Log costs for past work. You can add more dates from Daily Task later.", Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("Later", null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        
        if (userId != null) {
            LocalDataManager.getInstance(this).processSyncQueue(this, userId);
            if (LocalDataManager.isOnline(this)) {
                android.content.SharedPreferences sp = getSharedPreferences("weather_sync", MODE_PRIVATE);
                String todayKey = AppClock.today(this).toString();
                if (!todayKey.equals(sp.getString("last", null))) {
                    sp.edit().putString("last", todayKey).apply();
                    com.android.tomatoapp.weather.data.WeatherDataCollector.updateWeatherForAllActivePrograms(getApplicationContext());
                }
            }
        }
        // Room first. The pull inside loadWorkPrograms refreshes that list when a snapshot arrives.
        loadWorkPrograms();
    }

    private void loadWorkPrograms() {
        loadWorkProgramsFromLocal();
        if (userId != null) {
            LocalDataManager.getInstance(this)
                    .syncWorkProgramsFromFirebase(userId, this::loadWorkProgramsFromLocal);
        }
    }

    private void loadWorkProgramsFromLocal() {
        new Thread(() -> {
            List<WorkProgramEntity> entities = LocalDataManager.getInstance(this).getWorkProgramsFromLocal(userId);
            runOnUiThread(() -> {
                cultivarList.clear();
                for (WorkProgramEntity entity : entities) {
                    if (entity.cultivarName != null && entity.startingDate != null) {
                        int rate = (int) Math.round(entity.completionRate);
                        cultivarList.add(new Cultivar(entity.id, entity.cultivarName, entity.startingDate,
                                CultivarImageHelper.getCultivarImageResource(entity.cultivarName), rate));
                    }
                }
                updateUI();
                if (!LocalDataManager.isOnline(this) && !cultivarList.isEmpty() && !offlineToastShown) {
                    offlineToastShown = true;
                    Toast.makeText(this, "Showing offline data", Toast.LENGTH_SHORT).show();
                }
            });
        }).start();
    }

    private void updateUI() {
        // Update program count
        int count = cultivarList.size();
        if (programCountText != null) {
            if (count == 1) {
                programCountText.setText("1 program");
            } else {
                programCountText.setText(String.format(java.util.Locale.getDefault(), "%d programs", count));
            }
        }
        
        // Show/hide empty state
        if (emptyState != null && recyclerView != null) {
            if (count == 0) {
                emptyState.setVisibility(View.VISIBLE);
                recyclerView.setVisibility(View.GONE);
            } else {
                emptyState.setVisibility(View.GONE);
                recyclerView.setVisibility(View.VISIBLE);
            }
        }
        
        // Apply current sort order
        sortPrograms(currentSortOrder);
        adapter.notifyDataSetChanged();
    }

    private void showSortMenu() {
        String[] sortOptions = {
            "Newest First",
            "Oldest First",
            "Name (A-Z)",
            "Name (Z-A)"
        };

        new AlertDialog.Builder(this)
                .setTitle("Sort Work Programs")
                .setItems(sortOptions, (dialog, which) -> {
                    String[] orders = {"date_desc", "date_asc", "name_asc", "name_desc"};
                    sortPrograms(orders[which]);
                    Toast.makeText(this, "Sorted: " + sortOptions[which], Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void sortPrograms(String sortOrder) {
        currentSortOrder = sortOrder;
        final SimpleDateFormat dateSdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        final Date epoch = new Date(0); // fallback for null/unparseable dates

        switch (sortOrder) {
            case "date_desc": // Newest first
                cultivarList.sort((a, b) -> {
                    Date da = parseDate(dateSdf, a.date, epoch);
                    Date db = parseDate(dateSdf, b.date, epoch);
                    return db.compareTo(da);
                });
                break;
            case "date_asc": // Oldest first
                cultivarList.sort((a, b) -> {
                    Date da = parseDate(dateSdf, a.date, epoch);
                    Date db = parseDate(dateSdf, b.date, epoch);
                    return da.compareTo(db);
                });
                break;
            case "name_asc": // A-Z
                cultivarList.sort((a, b) -> {
                    String na = a.name != null ? a.name : "";
                    String nb = b.name != null ? b.name : "";
                    return na.compareToIgnoreCase(nb);
                });
                break;
            case "name_desc": // Z-A
                cultivarList.sort((a, b) -> {
                    String na = a.name != null ? a.name : "";
                    String nb = b.name != null ? b.name : "";
                    return nb.compareToIgnoreCase(na);
                });
                break;
        }

        adapter.notifyDataSetChanged();
    }

    private Date parseDate(SimpleDateFormat sdf, String dateStr, Date fallback) {
        if (dateStr == null || dateStr.isEmpty()) return fallback;
        try {
            Date d = sdf.parse(dateStr);
            return d != null ? d : fallback;
        } catch (java.text.ParseException e) {
            return fallback;
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        return true; // no back button menu
    }



    // ---- Cultivar Model ----
    static class Cultivar {
        String programId, name, date;
        int imageRes;
        int completionRate; // 0-100

        Cultivar(String programId, String name, String date, int imageRes) {
            this.programId = programId;
            this.name = name;
            this.date = date;
            this.imageRes = imageRes;
            this.completionRate = 0;
        }

        Cultivar(String programId, String name, String date, int imageRes, int completionRate) {
            this.programId = programId;
            this.name = name;
            this.date = date;
            this.imageRes = imageRes;
            this.completionRate = completionRate;
        }
    }

    // ---- RecyclerView Adapter ----
    class CultivarAdapter extends RecyclerView.Adapter<CultivarAdapter.CultivarViewHolder> {
        private final List<Cultivar> items;

        CultivarAdapter(List<Cultivar> items) {
            this.items = items;
        }

        @NonNull
        @Override
        public CultivarViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_cultivar, parent, false);
            return new CultivarViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull CultivarViewHolder holder, int position) {
            int adapterPosition = holder.getAdapterPosition();
            if (adapterPosition == RecyclerView.NO_POSITION) return;
            
            Cultivar item = items.get(adapterPosition);
            holder.name.setText(item.name);
            
            // Format date according to user preference
            try {
                SimpleDateFormat parseFormat = SettingsPreferences.getDateParseFormat();
                SimpleDateFormat displayFormat = SettingsPreferences.getDateFormatInstance(holder.itemView.getContext());
                java.util.Date dateObj = parseFormat.parse(item.date);
                if (dateObj != null) {
                    String formattedDate = displayFormat.format(dateObj);
                    holder.date.setText(String.format(java.util.Locale.getDefault(), "Started: %s", formattedDate));
                } else {
                    holder.date.setText(String.format(java.util.Locale.getDefault(), "Started: %s", item.date));
                }
            } catch (Exception e) {
                holder.date.setText(String.format(java.util.Locale.getDefault(), "Started: %s", item.date));
            }
            holder.image.setImageResource(item.imageRes);

            // Mini progress bar
            if (holder.cardProgressBar != null) {
                holder.cardProgressBar.setProgress(item.completionRate);
            }
            if (holder.cardProgressText != null) {
                holder.cardProgressText.setText(item.completionRate + "% complete");
            }
            
            // Make image circular
            holder.image.setClipToOutline(true);
            holder.image.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override
                public void getOutline(android.view.View view, android.graphics.Outline outline) {
                    outline.setOval(0, 0, view.getWidth(), view.getHeight());
                }
            });
            holder.image.setBackgroundResource(R.drawable.circular_image_border);

            // 🍅 Rotate through tomato-themed colors with better contrast
            int[] bgColors = {
                    R.color.tomato_red,
                    R.color.fresh_green,
                    R.color.warm_orange,
                    R.color.sidebar_dark_green,
                    R.color.ripe_orange
            };

            int colorIndex = adapterPosition % bgColors.length;
            int bgColor = ContextCompat.getColor(holder.itemView.getContext(), bgColors[colorIndex]);
            holder.card.setCardBackgroundColor(bgColor);

            // All backgrounds are vibrant, so use white text for better contrast
                holder.name.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), android.R.color.white));
                holder.date.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), android.R.color.white));
            
            // Update status indicator and text
            if (holder.statusIndicator != null) {
                // Green for active programs
                holder.statusIndicator.setBackground(ContextCompat.getDrawable(
                    holder.itemView.getContext(), R.drawable.circle_green));
            }
            if (holder.statusText != null) {
                holder.statusText.setText("Active");
                holder.statusText.setTextColor(ContextCompat.getColor(
                    holder.itemView.getContext(), android.R.color.white));
            }

            // Delete button click → show confirmation and delete
            if (holder.deleteButton != null) {
                holder.deleteButton.setOnClickListener(v -> {
                    // Show confirmation dialog
                    new AlertDialog.Builder(WorkProgramSelection.this)
                            .setTitle("Delete Work Program")
                            .setMessage(String.format(java.util.Locale.getDefault(), "Are you sure you want to delete '%s'?\n\nThis will also delete all associated tasks and cannot be undone.", item.name))
                            .setPositiveButton("Delete", (dialog, which) -> {
                                deleteWorkProgram(item.programId, holder.getAdapterPosition());
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                });
            }

            // Click → open Workprogram
            holder.card.setOnClickListener(v -> {
                Intent intent = new Intent(WorkProgramSelection.this, Workprogram.class);
                intent.putExtra("programId", item.programId);
                intent.putExtra("cultivar", item.name);
                intent.putExtra("startDate", item.date);
                startActivity(intent);
            });
        }
        
        private void deleteWorkProgram(String programId, int position) {
            WorkProgramSelection activity = WorkProgramSelection.this;
            if (activity.dbRef == null || programId == null || activity.userId == null) return;

            LocalDataManager.getInstance(activity).deleteWorkProgramLocally(activity.userId, programId);
            // Cascade immediately. Firebase persistence keeps these until the server acks.
            activity.dbRef.child(programId).removeValue()
                    .addOnSuccessListener(unused -> Log.d("WorkProgramSelection", "Deleted program node " + programId))
                    .addOnFailureListener(error -> Log.e("WorkProgramSelection", "Program delete failed " + programId, error));
            DatabaseReference userRef = FirebaseDatabase.getInstance().getReference("users").child(activity.userId);
            userRef.child("routineLogs").child(programId).removeValue();
            userRef.child("plantMonitoring").child(programId).removeValue();
            userRef.child("detectionLogs").child(programId).removeValue();
            userRef.child("detectionActions").child(programId).removeValue();
            Log.d("WorkProgramSelection", "Delete fired for " + programId);

            if (position >= 0 && position < items.size()) {
                items.remove(position);
            }
            activity.updateUI();
            Toast.makeText(activity, "Work program deleted", Toast.LENGTH_SHORT).show();
        }


        @Override
        public int getItemCount() {
            return items.size();
        }

        class CultivarViewHolder extends RecyclerView.ViewHolder {
            TextView name, date, statusText;
            ImageView image, deleteButton;
            CardView card;
            View statusIndicator;
            android.widget.ProgressBar cardProgressBar;
            TextView cardProgressText;

            CultivarViewHolder(@NonNull View itemView) {
                super(itemView);
                name = itemView.findViewById(R.id.cultivarName);
                date = itemView.findViewById(R.id.cultivarDate);
                image = itemView.findViewById(R.id.cultivarImage);
                card = itemView.findViewById(R.id.cultivarCard);
                statusText = itemView.findViewById(R.id.statusText);
                statusIndicator = itemView.findViewById(R.id.statusIndicator);
                deleteButton = itemView.findViewById(R.id.deleteButton);
                cardProgressBar  = itemView.findViewById(R.id.cardProgressBar);
                cardProgressText = itemView.findViewById(R.id.cardProgressText);
            }
        }
    }
}
