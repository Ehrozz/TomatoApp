package com.android.tomatoapp.monitoring.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.android.tomatoapp.notifications.MonitoringReminderScheduler;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.io.File;
import java.io.InputStream;
import java.util.Map;
import java.util.UUID;

import com.android.tomatoapp.R;
import com.android.tomatoapp.common.utils.AppClock;
import com.android.tomatoapp.common.utils.ReferenceImageProvider;
import com.android.tomatoapp.core.database.AppDatabase;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.android.tomatoapp.core.ui.BaseBottomNavActivity;
import com.android.tomatoapp.detection.DetectionFollowUpPrompt;
import com.android.tomatoapp.detection.ScanTypeAvailability;
import com.android.tomatoapp.detection.data.DetectionHistoryManager;
import com.android.tomatoapp.detection.ui.CameraInterface;
import com.android.tomatoapp.detection.ui.DetectionTypeDialog;
import com.android.tomatoapp.detection.ui.SimpleCaptureActivity;
import com.android.tomatoapp.monitoring.data.PlantMonitoringEntity;
import com.android.tomatoapp.monitoring.data.PlantMonitoringRepository;
import com.android.tomatoapp.workprogram.data.WorkProgramEntity;

import org.json.JSONObject;

public class PlantMonitoringActivity extends BaseBottomNavActivity {

    public static final String EXTRA_PROGRAM_ID = "programId";
    public static final String EXTRA_CULTIVAR = "cultivar";
    public static final String EXTRA_PHASE = "phase";
    public static final String EXTRA_SELECTED_DATE = "selectedDate";

    private ImageView referenceImage;
    private TextView referencePhaseLabel;
    private TextView referenceDescription;
    private MaterialButton btnScan;
    private MaterialButton btnAddScanTasks;
    private MaterialButton btnDeleteImage;
    private TextInputEditText inputNotes;
    private ImageView capturedImageView; // Keep as reference to referenceImage for logic consistency
    private MaterialCardView capturedImageCard; // Not used but kept for field compatibility if needed
    private ImageView cameraHintIcon;
    private TextView phaseBadge;

    private PlantMonitoringRepository repository;
    private ReferenceImageProvider.ReferenceImage referenceInfo;

    private String programId;
    private String cultivarName;
    private int phase = 1;
    private String selectedDate;
    private Uri capturedImageUri;
    private String latestScanImageUri;
    private String latestScanTitle;
    private String latestScanCure;
    private String latestScanPrevention;
    private String latestScanAccuracy;
    private static final int REQUEST_CAPTURE_IMAGE = 1001;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_plant_monitoring);

        setupBottomNavigation();

        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        repository = new PlantMonitoringRepository(this);
        bindViews();
        extractExtras();
        setupReferenceCard();
        setupActions();
    }

    private void bindViews() {
        referenceImage = findViewById(R.id.referenceImage);
        referencePhaseLabel = findViewById(R.id.referencePhaseLabel);
        referenceDescription = findViewById(R.id.referenceDescription);
        btnScan = findViewById(R.id.btnScanDiseases);
        btnAddScanTasks = findViewById(R.id.btnAddScanTasks);
        btnDeleteImage = findViewById(R.id.btnDeleteImage);
        inputNotes = findViewById(R.id.inputNotes);
        // Map capturedImageView to referenceImage since we've merged them
        capturedImageView = findViewById(R.id.referenceImage);
        cameraHintIcon = findViewById(R.id.cameraHintIcon);
        btnDeleteImage = findViewById(R.id.btnDeleteImage);
        phaseBadge = findViewById(R.id.phaseBadge);
    }

    private void extractExtras() {
        Intent intent = getIntent();
        if (intent != null) {
            programId = intent.getStringExtra(EXTRA_PROGRAM_ID);
            cultivarName = intent.getStringExtra(EXTRA_CULTIVAR);
            phase = intent.getIntExtra(EXTRA_PHASE, 1);
            selectedDate = intent.getStringExtra(EXTRA_SELECTED_DATE);
        }
    }

    private void setupReferenceCard() {
        referenceInfo = ReferenceImageProvider.getReference(this, cultivarName, phase);
        referenceImage.setImageDrawable(ContextCompat.getDrawable(this, referenceInfo.imageRes));
        
        // Remove "Phase X: " or "Phase X · " prefix from the title to avoid redundancy with the badge
        String title = referenceInfo.phaseLabel;
        if (title != null && title.toLowerCase().contains("phase")) {
            title = title.replaceAll("(?i)Phase\\s*\\d+\\s*[:·\\-]\\s*", "");
        }
        referencePhaseLabel.setText(title);
        referenceDescription.setText(referenceInfo.description);
        if (phaseBadge != null) {
            phaseBadge.setText("PHASE " + phase);
        }
    }

    private void setupActions() {
        if (btnScan != null) {
            btnScan.setOnClickListener(v -> launchDiseaseScanner());
        }
        if (btnAddScanTasks != null) {
            btnAddScanTasks.setOnClickListener(v -> offerAddLatestScanTasks());
        }
        if (btnDeleteImage != null) {
            btnDeleteImage.setOnClickListener(v -> deleteCapturedImage());
        }
    }

    private void saveEntry() {
        String notes = getTextValue(inputNotes);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || programId == null) {
            Toast.makeText(this, "No active user/program.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (notes.isEmpty()) {
            inputNotes.setError(getString(R.string.monitor_missing_description));
            return;
        }
        
        // Check if offline and warn user
        if (!LocalDataManager.isOnline(this)) {
            Toast.makeText(this, "Saving offline. Data will sync when online.", Toast.LENGTH_SHORT).show();
        }
        
        String entryId = UUID.randomUUID().toString();
        PlantMonitoringEntity entity = new PlantMonitoringEntity(
                entryId,
                user.getUid(),
                programId,
                phase,
                System.currentTimeMillis(),
                referenceInfo.description,
                referenceInfo.issueHint,
                referenceInfo.warningHint,
                notes,
                null,
                capturedImageUri != null ? capturedImageUri.toString() : null
        );

        try {
            repository.saveEntry(entity);
            MonitoringReminderScheduler.scheduleFollowUp(
                    this,
                    programId,
                    cultivarName != null ? cultivarName : "Work program",
                    phase
            );
            Toast.makeText(this, R.string.monitor_saved_success, Toast.LENGTH_SHORT).show();
            setResult(RESULT_OK);
            finish();
        } catch (Exception e) {
            Toast.makeText(this, "Error saving monitoring entry: " + e.getMessage(), Toast.LENGTH_LONG).show();
            e.printStackTrace();
        }
    }

    private void launchDiseaseScanner() {
        if (programId == null || programId.isEmpty()) {
            Toast.makeText(this, R.string.monitor_scan_requires_program, Toast.LENGTH_SHORT).show();
            return;
        }

        final String linkedProgramId = programId;
        final int linkedPhase = phase;
        new Thread(() -> {
            String sowingDate = null;
            try {
                WorkProgramEntity program = AppDatabase.getInstance(this)
                        .workProgramDao()
                        .getById(linkedProgramId);
                if (program != null) {
                    sowingDate = program.sowingDate;
                }
            } catch (Exception ignored) {
                // Fall through — pest-only gate if program cannot be read.
            }
            ScanTypeAvailability availability =
                    ScanTypeAvailability.forWorkProgram(sowingDate, linkedPhase);
            runOnUiThread(() -> showGatedDetectionTypeDialog(availability));
        }).start();
    }

    private void showGatedDetectionTypeDialog(ScanTypeAvailability availability) {
        DetectionTypeDialog dialog = new DetectionTypeDialog(this, availability, type -> {
            Intent intent = new Intent(this, CameraInterface.class);
            intent.putExtra(CameraInterface.EXTRA_DETECTION_TYPE, type.name());
            intent.putExtra(CameraInterface.EXTRA_LINKED_PROGRAM_ID, programId);
            intent.putExtra(CameraInterface.EXTRA_FROM_PLANT_MONITORING, true);
            if (cultivarName != null) {
                intent.putExtra(CameraInterface.EXTRA_LINKED_CULTIVAR, cultivarName);
            }
            intent.putExtra(CameraInterface.EXTRA_LINKED_PHASE, phase);
            if (selectedDate != null) intent.putExtra(CameraInterface.EXTRA_LINKED_DATE, selectedDate);
            startActivity(intent);
        });
        dialog.show();
    }

    private String getTextValue(@Nullable TextInputEditText editText) {
        if (editText == null) return "";
        CharSequence text = editText.getText();
        return text != null ? text.toString().trim() : "";
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CAPTURE_IMAGE && resultCode == RESULT_OK && data != null) {
            String imageUriString = data.getStringExtra(SimpleCaptureActivity.EXTRA_CAPTURED_IMAGE_URI);
            if (imageUriString != null) {
                capturedImageUri = Uri.parse(imageUriString);
                displayCapturedImage(capturedImageUri);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshLatestScanForProgram();
    }

    /**
     * Loads today's (or selected-date) latest linked scan for image + "add tasks" eligibility.
     */
    private void refreshLatestScanForProgram() {
        if (programId == null || programId.isEmpty()) {
            clearLatestScanState();
            updateAddScanTasksButton(false);
            return;
        }
        new Thread(() -> {
            JSONObject latest = null;
            long latestTs = -1L;
            try {
                String wantedDate = selectedDate != null
                        ? selectedDate
                        : AppClock.today(this).toString();
                for (JSONObject entry : DetectionHistoryManager.getHistory(this)) {
                    if (!programId.equals(entry.optString("programId", ""))) continue;
                    String imageUri = entry.optString("imageUri", "");
                    if (!wantedDate.equals(DetectionHistoryManager.getScanDate(this, imageUri))) {
                        continue;
                    }
                    long ts = entry.optLong("timestamp", 0L);
                    if (ts > latestTs) {
                        latestTs = ts;
                        latest = entry;
                    }
                }
            } catch (Exception ignored) {
                latest = null;
            }

            final JSONObject scan = latest;
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            boolean canAdd = false;
            String imageUri = scan != null ? scan.optString("imageUri", "") : "";
            String title = scan != null ? scan.optString("disease", scan.optString("title", "")) : "";
            String cure = scan != null ? scan.optString("cure", "") : "";
            String prevention = scan != null ? scan.optString("prevention", "") : "";
            String accuracy = scan != null ? scan.optString("accuracy", "") : "";

            if (user != null && !TextUtils.isEmpty(imageUri)) {
                Map<String, String> results = DetectionFollowUpPrompt.resultsMap(
                        title, cure, prevention, null, null, null);
                String scanDate = DetectionFollowUpPrompt.resolveScanDate(this, imageUri);
                canAdd = DetectionFollowUpPrompt.canGenerateActions(
                        user.getUid(), programId, imageUri, results, scanDate)
                        && !DetectionFollowUpPrompt.shouldHideAddButton(
                        this, user.getUid(), programId, imageUri);
            }

            final boolean showAdd = canAdd;
            final String fUri = imageUri;
            final String fTitle = title;
            final String fCure = cure;
            final String fPrevention = prevention;
            final String fAccuracy = accuracy;
            runOnUiThread(() -> {
                if (!TextUtils.isEmpty(fUri)) {
                    latestScanImageUri = fUri;
                    latestScanTitle = fTitle;
                    latestScanCure = fCure;
                    latestScanPrevention = fPrevention;
                    latestScanAccuracy = fAccuracy;
                    if (capturedImageUri == null) {
                        capturedImageUri = Uri.parse(fUri);
                        displayCapturedImage(capturedImageUri);
                    }
                } else {
                    clearLatestScanState();
                }
                updateAddScanTasksButton(showAdd);
            });
        }).start();
    }

    private void clearLatestScanState() {
        latestScanImageUri = null;
        latestScanTitle = null;
        latestScanCure = null;
        latestScanPrevention = null;
        latestScanAccuracy = null;
    }

    private void updateAddScanTasksButton(boolean visible) {
        if (btnAddScanTasks == null) return;
        btnAddScanTasks.setVisibility(visible ? View.VISIBLE : View.GONE);
        btnAddScanTasks.setEnabled(visible);
    }

    private void offerAddLatestScanTasks() {
        if (TextUtils.isEmpty(programId) || TextUtils.isEmpty(latestScanImageUri)) {
            Toast.makeText(this, "Scan a plant first, then you can add tasks.", Toast.LENGTH_SHORT).show();
            return;
        }
        Map<String, String> results = DetectionFollowUpPrompt.resultsMap(
                latestScanTitle, latestScanCure, latestScanPrevention, null, null, null);
        DetectionFollowUpPrompt.offer(
                this,
                programId,
                latestScanImageUri,
                results,
                latestScanAccuracy,
                null,
                false,
                () -> refreshLatestScanForProgram());
    }
    
    private void displayCapturedImage(Uri imageUri) {
        if (capturedImageView == null) return;
        
        try {
            InputStream inputStream = getContentResolver().openInputStream(imageUri);
            if (inputStream != null) {
                Bitmap bitmap = BitmapFactory.decodeStream(inputStream);
                inputStream.close();
                capturedImageView.setImageBitmap(bitmap);
                
                // Dynamic UI updates for "Result" mode
                if (cameraHintIcon != null) cameraHintIcon.setVisibility(View.GONE);
                if (btnDeleteImage != null) btnDeleteImage.setVisibility(View.VISIBLE);
                
                if (referencePhaseLabel != null) {
                    referencePhaseLabel.setText("Monitoring Photo");
                }
                if (referenceDescription != null) {
                    referenceDescription.setText("Captured at " + new java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(new java.util.Date()));
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Error loading image: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            e.printStackTrace();
        }
    }
    
    private void deleteCapturedImage() {
        if (capturedImageUri != null) {
            try {
                String uriString = capturedImageUri.toString();
                if (uriString.startsWith("file://")) {
                    File file = new File(uriString.replace("file://", ""));
                    if (file.exists()) file.delete();
                } else {
                    getContentResolver().delete(capturedImageUri, null, null);
                }
            } catch (Exception ignored) {}
        }
        
        // Restore initial state
        capturedImageUri = null;
        clearLatestScanState();
        updateAddScanTasksButton(false);
        if (cameraHintIcon != null) cameraHintIcon.setVisibility(View.VISIBLE);
        if (btnDeleteImage != null) btnDeleteImage.setVisibility(View.GONE);
        setupReferenceCard(); // Restore original phase hints
        refreshLatestScanForProgram();
    }

}
