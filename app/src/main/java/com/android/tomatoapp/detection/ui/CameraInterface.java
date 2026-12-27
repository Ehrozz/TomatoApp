package com.android.tomatoapp.detection.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.MediaScannerConnection;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.Menu;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.Surface;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.MeteringPoint;
import androidx.camera.core.MeteringPointFactory;
import androidx.camera.core.Preview;
import androidx.camera.core.UseCaseGroup;
import androidx.camera.core.ViewPort;
import androidx.camera.core.ZoomState;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.android.tomatoapp.detection.ScanReport;
import com.android.tomatoapp.detection.ScanRun;
import com.android.tomatoapp.detection.fruit.FruitScanRunner;
import com.android.tomatoapp.detection.leaf.LeafScanRunner;
import com.android.tomatoapp.detection.pest.PestScanRunner;
import com.android.tomatoapp.detection.utils.DetectionTestLog;
import com.android.tomatoapp.detection.yolo.UprightImageLoader;
import com.android.tomatoapp.detection.yolo.YoloRunner;

import com.android.tomatoapp.R;
import com.android.tomatoapp.common.models.DiseaseData;
import com.android.tomatoapp.common.models.DiseaseInfo;
import com.android.tomatoapp.detection.data.DetectionHistoryManager;
import com.android.tomatoapp.monitoring.data.PlantMonitoringEntity;
import com.android.tomatoapp.monitoring.data.PlantMonitoringRepository;
import com.android.tomatoapp.notifications.NotificationUseCases;
import com.android.tomatoapp.task.data.TaskSchedule;
import com.android.tomatoapp.workprogram.data.WorkProgramDataHelper;
import com.android.tomatoapp.workprogram.data.WorkProgramEntity;
import com.android.tomatoapp.workprogram.data.WorkProgramRepository;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.FirebaseDatabase;


import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.android.tomatoapp.core.ui.BaseBottomNavActivity;

public class CameraInterface extends BaseBottomNavActivity {

    private static final String TAG = "CameraInterface";
    /** Mean luminance (0..255) outside this range is "too dark / overexposed". */
    private static final float MIN_LUMINANCE = 40f;
    private static final float MAX_LUMINANCE = 220f;
    private static final boolean TEST_LOGGING = true;
    private static final String DETECTION_DISCLAIMER =
            "AI-assisted screening only. Results are estimates and should be verified by observing the plant or consulting an agricultural specialist.";
    public static final String EXTRA_LINKED_PROGRAM_ID = "extra_linked_program_id";
    public static final String EXTRA_LINKED_CULTIVAR = "extra_linked_cultivar";
    public static final String EXTRA_LINKED_PHASE = "extra_linked_phase";
    public static final String EXTRA_DETECTION_TYPE = "extra_detection_type";
    public static final String EXTRA_LINKED_DATE = "extra_linked_date";
    /** When true, device-back pops to Plant Monitoring instead of treating Scan as a hub. */
    public static final String EXTRA_FROM_PLANT_MONITORING = "extra_from_plant_monitoring";

    private PreviewView previewView;
    private ImageCapture imageCapture;
    private Camera camera;
    private ScaleGestureDetector scaleGestureDetector;
    private boolean pinchZoomed;
    private ProcessCameraProvider cameraProvider;
    private static final int CAMERA_PERMISSION_CODE = 100;
    private final ExecutorService detectionExecutor = Executors.newSingleThreadExecutor();
    private final FruitScanRunner fruitScanRunner = new FruitScanRunner();
    private final LeafScanRunner leafScanRunner = new LeafScanRunner();
    private final PestScanRunner pestScanRunner = new PestScanRunner();
    private View captureButton;
    private View modelSelectorBtn; // Can be Button or Chip
    private Spinner cultivarSpinner;
    private Spinner phaseSpinner;
    private ArrayAdapter<String> cultivarAdapter;
    private ArrayAdapter<String> phaseAdapter;
    private final ArrayList<String> cultivarOptions = new ArrayList<>();
    private final ArrayList<String> phaseOptions = new ArrayList<>();
    private final ArrayList<WorkProgramEntity> programOptions = new ArrayList<>();
    private String selectedCultivarLabel;
    private int selectedPhase = 1;
    private WorkProgramRepository workProgramRepository;
    private PlantMonitoringRepository plantMonitoringRepository;
    private String linkedProgramId;
    private String launchProgramId;
    private String linkedCultivarName;
    private int linkedPhase = -1;
    private String linkedDate;

    // New UI elements wired from redesigned layout
    private View connectivityBadge;
    private View connectivityDot;
    private TextView connectivityLabel;
    private TextView taskContextLabel;
    private View scanTypeBadge;
    private TextView scanTypeLabel;
    private static final SimpleDateFormat START_DATE_FORMAT =
            new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
    
    // Model types
    private enum ModelType {
        FRUITS,
        LEAVES,
        PEST
    }
    private ModelType currentModelType = ModelType.FRUITS;

    private static final int REQUEST_PREPARE_IMAGE = 201;
    /** App copy of the picture the user picked from the gallery (see copyGalleryImageToAppStorage). */
    private File lastGalleryCopy;
    /** File behind the photo that is open in the crop screen. */
    private File pendingPhotoFile;
    private boolean pendingIsGalleryCopy;

    private void setupPhaseSpinner() {
        phaseOptions.clear();
        for (int i = 1; i <= 5; i++) {
            phaseOptions.add(getString(R.string.detection_phase_placeholder, i));
        }
        phaseAdapter = createBlackTextAdapter(phaseOptions);
        phaseAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        phaseSpinner.setAdapter(phaseAdapter);
        phaseSpinner.setSelection(Math.max(0, selectedPhase - 1));
        phaseSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedPhase = position + 1;
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) { }
        });
    }

    private void setupCultivarSpinner() {
        cultivarOptions.clear();
        cultivarOptions.add(getString(R.string.detection_cultivar_unspecified));
        cultivarAdapter = createBlackTextAdapter(cultivarOptions);
        cultivarAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        cultivarSpinner.setAdapter(cultivarAdapter);
        cultivarSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == 0) {
                    selectedCultivarLabel = !TextUtils.isEmpty(linkedCultivarName)
                            ? linkedCultivarName
                            : getString(R.string.detection_cultivar_unspecified);
                    // Keep the program that launched this scan (Daily Tasks / Plant Monitoring).
                    linkedProgramId = launchProgramId;
                    return;
                }
                int index = position - 1;
                if (index >= 0 && index < programOptions.size()) {
                    WorkProgramEntity entity = programOptions.get(index);
                    linkedProgramId = entity.id;
                    // Keep launchProgramId aligned so "unspecified" does not drop the link.
                    if (TextUtils.isEmpty(launchProgramId)) {
                        launchProgramId = entity.id;
                    }
                    selectedCultivarLabel = entity.cultivarName != null
                            ? entity.cultivarName
                            : getString(R.string.detection_cultivar_unspecified);
                    int suggestion = suggestPhase(entity);
                    if (suggestion >= 1 && suggestion <= 5) {
                        selectedPhase = suggestion;
                        phaseSpinner.setSelection(suggestion - 1);
                    }
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) { }
        });
    }

    private void loadCultivarOptions() {
        if (workProgramRepository == null) return;
        workProgramRepository.loadAllForCurrentUser(items -> runOnUiThread(() -> {
            programOptions.clear();
            if (items != null) {
                programOptions.addAll(items);
            }
            cultivarOptions.clear();
            cultivarOptions.add(getString(R.string.detection_cultivar_unspecified));
            for (WorkProgramEntity entity : programOptions) {
                cultivarOptions.add(buildCultivarLabel(entity));
            }
            cultivarAdapter.notifyDataSetChanged();
            applyLinkedProgramSelection();
        }));
    }

    private ArrayAdapter<String> createBlackTextAdapter(ArrayList<String> options) {
        return new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, options) {
            @Override
            public View getView(int position, View convertView, android.view.ViewGroup parent) {
                View view = super.getView(position, convertView, parent);
                TextView textView = view.findViewById(android.R.id.text1);
                if (textView != null) {
                    textView.setTextColor(android.graphics.Color.BLACK);
                }
                view.setBackgroundColor(android.graphics.Color.WHITE);
                return view;
            }

            @Override
            public View getDropDownView(int position, View convertView, android.view.ViewGroup parent) {
                View view = super.getDropDownView(position, convertView, parent);
                TextView textView = view.findViewById(android.R.id.text1);
                if (textView != null) {
                    textView.setTextColor(android.graphics.Color.BLACK);
                }
                view.setBackgroundColor(android.graphics.Color.WHITE);
                return view;
            }
        };
    }

    private String buildCultivarLabel(WorkProgramEntity entity) {
        String cultivar = entity.cultivarName != null ? entity.cultivarName : getString(R.string.detection_cultivar_unspecified);
        String start = entity.startingDate != null ? entity.startingDate : "N/A";
        return cultivar + " (" + start + ")";
    }

    private int suggestPhase(WorkProgramEntity entity) {
        int maturityDays = WorkProgramDataHelper.getMaturityDays(entity.cultivarName);
        if (maturityDays <= 0) maturityDays = 90;
        int dayNumber = calculateDayNumber(entity.startingDate);
        return TaskSchedule.getPhaseNumber(maturityDays, dayNumber);
    }

    private int calculateDayNumber(String startDate) {
        if (startDate == null) return 1;
        try {
            Date start = START_DATE_FORMAT.parse(startDate);
            if (start == null) return 1;
            long diff = System.currentTimeMillis() - start.getTime();
            return Math.max(1, (int) (diff / (1000 * 60 * 60 * 24)) + 1);
        } catch (ParseException e) {
            return 1;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_camera_interface);

        setupBottomNavigation();
        com.android.tomatoapp.notifications.NotificationChannels.ensureCreated(this);
        com.android.tomatoapp.notifications.NotificationPermissionHelper.ensurePermission(this);

        // Hide action bar for full-screen camera experience
        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        plantMonitoringRepository = new PlantMonitoringRepository(this);
        previewView = findViewById(R.id.previewView);
        cultivarSpinner = findViewById(R.id.spinnerCultivar);
        phaseSpinner = findViewById(R.id.spinnerPhase);
        selectedCultivarLabel = getString(R.string.detection_cultivar_unspecified);
        Intent launchIntent = getIntent();
        if (launchIntent != null) {
            linkedProgramId = launchIntent.getStringExtra(EXTRA_LINKED_PROGRAM_ID);
            launchProgramId = linkedProgramId;
            linkedCultivarName = launchIntent.getStringExtra(EXTRA_LINKED_CULTIVAR);
            linkedPhase = launchIntent.getIntExtra(EXTRA_LINKED_PHASE, -1);
            linkedDate = launchIntent.getStringExtra(EXTRA_LINKED_DATE);
            
            // Read detection type from Intent
            String detectionTypeStr = launchIntent.getStringExtra(EXTRA_DETECTION_TYPE);
            if (detectionTypeStr != null) {
                try {
                    DetectionTypeDialog.DetectionType detectionType = DetectionTypeDialog.DetectionType.valueOf(detectionTypeStr);
                    switch (detectionType) {
                        case FRUIT:
                            currentModelType = ModelType.FRUITS;
                            break;
                        case LEAVES:
                            currentModelType = ModelType.LEAVES;
                            break;
                        case PEST:
                            currentModelType = ModelType.PEST;
                            break;
                    }
                } catch (IllegalArgumentException e) {
                    // Invalid detection type, use default
                    currentModelType = ModelType.FRUITS;
                }
            }
            
            if (!TextUtils.isEmpty(linkedCultivarName)) {
                selectedCultivarLabel = linkedCultivarName;
            }
            if (linkedPhase > 0) {
                selectedPhase = linkedPhase;
            }
        }
        workProgramRepository = new WorkProgramRepository(this);
        setupPhaseSpinner();
        setupCultivarSpinner();
        loadCultivarOptions();
        // Already chose a program before camera — don't ask again via spinner.
        if (!TextUtils.isEmpty(linkedProgramId) && cultivarSpinner != null) {
            cultivarSpinner.setEnabled(false);
            cultivarSpinner.setClickable(false);
            if (linkedPhase > 0 && phaseSpinner != null) {
                phaseSpinner.setEnabled(false);
                phaseSpinner.setClickable(false);
            }
        }
        
        // Capture button (now MaterialCardView)
        captureButton = findViewById(R.id.captureBtn);
        captureButton.setOnClickListener(v -> capturePhoto());
        
        // Gallery button (hidden by default, can be accessed via menu)
        com.google.android.material.floatingactionbutton.FloatingActionButton openGalleryBtn = findViewById(R.id.openGalleryButton);
        openGalleryBtn.setOnClickListener(v -> openGallery());
        
        // Model selector button (now MaterialCardView) - hide it since selection happens before
        modelSelectorBtn = findViewById(R.id.modelSelectorBtn);
        if (modelSelectorBtn != null) {
            modelSelectorBtn.setVisibility(View.GONE);
        }
        
        // Back button
        ImageButton backButton = findViewById(R.id.backButton);
        backButton.setOnClickListener(v -> finish());
        
        // Menu button
        ImageButton menuButton = findViewById(R.id.menuButton);
        menuButton.setOnClickListener(v -> {
            // Show menu options (gallery, settings, etc.)
            openGalleryBtn.setVisibility(openGalleryBtn.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        });
        
        // Header title
        TextView headerTitle = findViewById(R.id.headerTitle);
        headerTitle.setText(R.string.scan_section);

        // ── Connectivity badge ──────────────────────────────────────────────
        connectivityBadge = findViewById(R.id.connectivityBadge);
        connectivityDot   = findViewById(R.id.connectivityDot);
        connectivityLabel = findViewById(R.id.connectivityLabel);
        updateConnectivityBadge();

        // ── Task context label & scan-type chip ────────────────────────────
        taskContextLabel = findViewById(R.id.taskContextLabel);
        scanTypeBadge    = findViewById(R.id.scanTypeBadge);
        scanTypeLabel    = findViewById(R.id.scanTypeLabel);
        if (taskContextLabel != null && linkedCultivarName != null && !linkedCultivarName.isEmpty()) {
            taskContextLabel.setText(linkedCultivarName);
        }
        updateScanTypeLabel();

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.CAMERA},
                    CAMERA_PERMISSION_CODE
            );
        }
    }

    private void showDetectionTypeDialog() {
        DetectionTypeDialog dialog = new DetectionTypeDialog(this, type -> {
            switch (type) {
                case LEAVES:
                    currentModelType = ModelType.LEAVES;
                    break;
                case PEST:
                    currentModelType = ModelType.PEST;
                    break;
                case FRUIT:
                default:
                    currentModelType = ModelType.FRUITS;
                    break;
            }

            updateScanTypeLabel();
        });
        dialog.show();
    }

    private void updateScanTypeLabel() {
        if (scanTypeLabel == null) return;
        switch (currentModelType) {
            case LEAVES:
                scanTypeLabel.setText("Leaves");
                break;
            case PEST:
                scanTypeLabel.setText("Pest");
                break;
            default:
                scanTypeLabel.setText("Fruits");
                break;
        }
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture =
                ProcessCameraProvider.getInstance(this);

        cameraProviderFuture.addListener(() -> {
            try {
                cameraProvider = cameraProviderFuture.get();
                previewView.post(this::bindWhenLaidOut);
            } catch (ExecutionException | InterruptedException e) {
                Log.e(TAG, "Error starting camera", e);
                Toast.makeText(this, "Failed to start camera: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindWhenLaidOut() {
        if (isDestroyed()) return;
        if (previewView.getWidth() > 0 && previewView.getHeight() > 0) {
            bindCameraUseCases();
            return;
        }
        previewView.getViewTreeObserver().addOnGlobalLayoutListener(
                new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                    @Override
                    public void onGlobalLayout() {
                        if (previewView.getWidth() <= 0 || previewView.getHeight() <= 0) return;
                        previewView.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                        bindCameraUseCases();
                    }
                });
    }

    /**
     * Binds preview and capture through one ViewPort so the saved photo matches the preview framing.
     * Pinch changes zoom. A tap focuses and does not capture.
     */
    private void bindCameraUseCases() {
        if (cameraProvider == null || isDestroyed()) return;
        try {
            previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);

            Preview preview = new Preview.Builder().build();
            preview.setSurfaceProvider(previewView.getSurfaceProvider());

            int rotation = previewView.getDisplay() != null
                    ? previewView.getDisplay().getRotation()
                    : Surface.ROTATION_0;
            imageCapture = new ImageCapture.Builder()
                    .setTargetRotation(rotation)
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build();

            CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;
            UseCaseGroup.Builder group = new UseCaseGroup.Builder()
                    .addUseCase(preview)
                    .addUseCase(imageCapture);
            ViewPort viewPort = previewView.getViewPort();
            if (viewPort != null) {
                group.setViewPort(viewPort);
            }

            cameraProvider.unbindAll();
            camera = cameraProvider.bindToLifecycle(this, cameraSelector, group.build());
            installCameraControls();
        } catch (Exception e) {
            Log.e(TAG, "Error starting camera", e);
            Toast.makeText(this, "Failed to start camera: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void installCameraControls() {
        if (scaleGestureDetector == null) {
            scaleGestureDetector = new ScaleGestureDetector(this,
                    new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                        @Override
                        public boolean onScale(ScaleGestureDetector detector) {
                            pinchZoomed = true;
                            applyZoom(detector.getScaleFactor());
                            return true;
                        }
                    });
            previewView.setOnTouchListener((view, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    pinchZoomed = false;
                }
                scaleGestureDetector.onTouchEvent(event);
                if (event.getActionMasked() == MotionEvent.ACTION_UP && !pinchZoomed) {
                    focusAt(event.getX(), event.getY());
                }
                return true;
            });
        }
    }

    private void applyZoom(float scaleFactor) {
        if (camera == null) return;
        ZoomState zoom = camera.getCameraInfo().getZoomState().getValue();
        if (zoom == null) return;
        float ratio = zoom.getZoomRatio() * scaleFactor;
        if (ratio < zoom.getMinZoomRatio()) ratio = zoom.getMinZoomRatio();
        if (ratio > zoom.getMaxZoomRatio()) ratio = zoom.getMaxZoomRatio();
        camera.getCameraControl().setZoomRatio(ratio);
    }

    /** Tap-to-focus. This does not take a picture. */
    private void focusAt(float x, float y) {
        if (camera == null) return;
        try {
            MeteringPointFactory factory = previewView.getMeteringPointFactory();
            MeteringPoint point = factory.createPoint(x, y);
            FocusMeteringAction action = new FocusMeteringAction.Builder(point).build();
            camera.getCameraControl().startFocusAndMetering(action);
        } catch (Exception e) {
            Log.d(TAG, "Tap to focus failed", e);
        }
    }

    private String scanDate() {
        return !TextUtils.isEmpty(linkedDate) ? linkedDate
                : com.android.tomatoapp.common.utils.AppClock.today(this).toString();
    }

    private long scanTimestamp() {
        try {
            return java.time.LocalDate.parse(scanDate()).atTime(java.time.LocalTime.now())
                    .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        } catch (Exception e) { return System.currentTimeMillis(); }
    }

    private void capturePhoto() {
        if (imageCapture == null) return;
        captureButton.setEnabled(false);

        File photoFile = new File(
                getExternalFilesDir(null),
                new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
                        .format(System.currentTimeMillis()) + ".jpg"
        );

        ImageCapture.OutputFileOptions outputOptions =
                new ImageCapture.OutputFileOptions.Builder(photoFile).build();

        imageCapture.takePicture(
                outputOptions,
                ContextCompat.getMainExecutor(this),
                new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(@NonNull ImageCapture.OutputFileResults outputFileResults) {
                        Uri photoUri = FileProvider.getUriForFile(
                                CameraInterface.this,
                                getPackageName() + ".provider",
                                photoFile
                        );

                        MediaScannerConnection.scanFile(
                                CameraInterface.this,
                                new String[]{photoFile.getAbsolutePath()},
                                null,
                                null
                        );

                        prepareThenScan(photoUri, photoFile, false);
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException exception) {
                        Log.e(TAG, "Error capturing image", exception);
                        Toast.makeText(CameraInterface.this,
                                "Failed to save photo: " + exception.getMessage(),
                                Toast.LENGTH_SHORT).show();
                        captureButton.setEnabled(true);
                    }
                }
        );
    }

    private void openGallery() {
        Intent intent = new Intent(Intent.ACTION_PICK,
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        intent.setType("image/*");
        startActivityForResult(intent, 200);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 200 && resultCode == RESULT_OK && data != null) {
            Uri selectedImageUri = data.getData();
            
            // Check if image was selected
            if (selectedImageUri == null) {
                Toast.makeText(this, "Failed to load image. Please try again.", Toast.LENGTH_SHORT).show();
                return;
            }
            
            // Copy gallery image to app storage (same as camera photos) for consistent access
            Uri savedImageUri = copyGalleryImageToAppStorage(selectedImageUri);
            if (savedImageUri == null) {
                Toast.makeText(this, "Failed to save image. Please try again.", Toast.LENGTH_SHORT).show();
                return;
            }
            
            captureButton.setEnabled(false);
            prepareThenScan(savedImageUri, lastGalleryCopy, true);
        } else if (requestCode == REQUEST_PREPARE_IMAGE) {
            onImagePrepared(resultCode, data);
        }
    }

    /**
     * Opens the crop screen for a captured or picked photo. The scan starts from its result,
     * so what is cropped here is exactly what is detected, saved and shown with its boxes.
     *
     * @param photoFile the app-owned file behind {@code photoUri}
     * @param galleryCopy true when the file is only an app copy of a picture that stays in the gallery
     */
    private void prepareThenScan(Uri photoUri, File photoFile, boolean galleryCopy) {
        pendingPhotoFile = photoFile;
        pendingIsGalleryCopy = galleryCopy;
        captureButton.setEnabled(false);
        Intent intent = new Intent(this, PrepareImageActivity.class);
        intent.putExtra(PrepareImageActivity.EXTRA_IMAGE_URI, photoUri.toString());
        intent.putExtra(PrepareImageActivity.EXTRA_SCAN_TYPE, currentModelType.name());
        startActivityForResult(intent, REQUEST_PREPARE_IMAGE);
    }

    private void onImagePrepared(int resultCode, Intent data) {
        File pending = pendingPhotoFile;
        boolean galleryCopy = pendingIsGalleryCopy;
        pendingPhotoFile = null;
        pendingIsGalleryCopy = false;

        String uriText = resultCode == RESULT_OK && data != null
                ? data.getStringExtra(PrepareImageActivity.EXTRA_RESULT_URI) : null;
        if (TextUtils.isEmpty(uriText)) {
            // Closed without scanning: the photo was never used, so it is not kept.
            if (pending != null && pending.exists() && !pending.delete()) {
                Log.w(TAG, "Could not delete unused photo " + pending);
            }
            captureButton.setEnabled(true);
            return;
        }

        boolean cropped = data.getBooleanExtra(PrepareImageActivity.EXTRA_RESULT_CROPPED, false);
        // A gallery pick stays in the gallery, so its app copy is not needed once the crop exists.
        // A camera photo is the user's own shot and is kept.
        if (cropped && galleryCopy && pending != null && pending.exists() && !pending.delete()) {
            Log.w(TAG, "Could not delete gallery copy " + pending);
        }
        captureButton.setEnabled(false);
        startScan(Uri.parse(uriText));
    }
    
    /**
     * Copy gallery image to app's external files directory and return FileProvider URI
     * This ensures the image is accessible like camera photos
     */
    private Uri copyGalleryImageToAppStorage(Uri galleryUri) {
        try {
            // Create destination file in app's external files directory
            File destinationFile = new File(
                    getExternalFilesDir(null),
                    "gallery_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
                            .format(System.currentTimeMillis()) + ".jpg"
            );
            
            // Copy image from gallery to app storage
            try (InputStream inputStream = getContentResolver().openInputStream(galleryUri);
                 FileOutputStream outputStream = new FileOutputStream(destinationFile)) {
                
                if (inputStream == null) {
                    return null;
                }
                
                byte[] buffer = new byte[4096];
                int bytesRead;
                while ((bytesRead = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, bytesRead);
                }
            }
            
            // Create FileProvider URI (same format as camera photos)
            Uri fileProviderUri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".provider",
                    destinationFile
            );
            lastGalleryCopy = destinationFile;
            return fileProviderUri;
        } catch (Exception e) {
            Log.e(TAG, "Error saving image", e);
            return null;
        }
    }

    /**
     * Runs one scan on the detection thread: decode the upright photo, check the exposure, run
     * the YOLO model(s) for this scan type, then build the result map the rest of the app reads.
     * The file at imageUri is never modified.
     */
    private HashMap<String, String> runDetection(Uri imageUri, ModelType scanType) {
        HashMap<String, String> results = new HashMap<>();
        Bitmap bitmap = null;
        float luminance = 0f;
        int width = 0;
        int height = 0;
        ScanRun run = null;
        try {
            bitmap = UprightImageLoader.decode(this, imageUri, YoloRunner.INPUT_SIZE);
            if (bitmap == null) {
                putFailure(results, "Image Error",
                        "Failed to decode image. Please ensure the image is valid.");
                return results;
            }
            width = bitmap.getWidth();
            height = bitmap.getHeight();
            luminance = UprightImageLoader.meanLuminance(bitmap);

            if (luminance < MIN_LUMINANCE || luminance > MAX_LUMINANCE) {
                ScanReport.rejected(ScanReport.STATUS_POOR_IMAGE, "Poor Image Quality",
                        "Image is too dark / overexposed. Retake in even daylight.").putInto(results);
                return results;
            }

            run = analyze(scanType, bitmap);
            if (run.report == null) {
                putFailure(results, "Model Error",
                        run.error == null ? "Detection failed." : run.error);
                return results;
            }
            ScanReport report = run.report;
            report.putInto(results);
            if (report.accepted) {
                addReferenceInfo(results, report, scanType);
            }
        } catch (Exception e) {
            Log.e(TAG, "Detection failed", e);
            putFailure(results, "Scan Failed", "The image could not be analyzed reliably.");
        } finally {
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
            if (TEST_LOGGING) {
                DetectionTestLog.append(this, scanType.name(), imageUri.getLastPathSegment(),
                        width, height, luminance, results,
                        run == null ? java.util.Collections.<YoloRunner.Result>emptyList() : run.results);
            }
        }
        return results;
    }

    private ScanRun analyze(ModelType scanType, Bitmap upright) {
        switch (scanType) {
            case LEAVES:
                return leafScanRunner.analyze(this, upright);
            case PEST:
                return pestScanRunner.analyze(this, upright);
            case FRUITS:
            default:
                return fruitScanRunner.analyze(this, upright);
        }
    }

    private static void putFailure(HashMap<String, String> results, String title, String reason) {
        results.put("title", title);
        results.put("accuracy", "0%");
        results.put("accepted", "false");
        results.put("status", ScanReport.STATUS_FAILED);
        results.put("statusTitle", "Scan Failed");
        results.put("outcome", ScanReport.STATUS_FAILED);
        results.put("rejectionReason", reason);
        results.put("description", reason);
    }

    /** Adds the DiseaseData reference text and the disclaimer to an accepted result. */
    private void addReferenceInfo(HashMap<String, String> results, ScanReport report,
                                  ModelType scanType) {
        DiseaseInfo info = DiseaseData.getDiseaseInfo(report.lookupKey);
        StringBuilder description = new StringBuilder(report.description);
        if (info != null) {
            description.append(scanType == ModelType.PEST ? "\n\n--- Reference Information ---\n" : "\n\n")
                    .append(info.getDescription());
            results.put("symptoms", info.getSymptoms());
            results.put("cause", info.getCause());
            results.put("cure", info.getCure());
            results.put("prevention", info.getPrevention());
            results.put("pestTitle", info.getPest());
            results.put("pestDescription", info.getPestDescription());
        } else {
            results.put("symptoms", "");
            results.put("cause", "Cause information is not available for " + report.title + ".");
            results.put("cure", "Treatment information is not available. "
                    + "Please consult an agricultural expert.");
            results.put("prevention", "");
            results.put("pestTitle", "");
            results.put("pestDescription", "");
        }
        description.append("\n\n").append(DETECTION_DISCLAIMER);
        results.put("description", description.toString());
    }

    /** Runs a scan on the detection thread and hands the result back to the UI thread. */
    private void startScan(Uri imageUri) {
        final ModelType scanType = currentModelType;
        detectionExecutor.execute(() -> {
            HashMap<String, String> detectionResults = runDetection(imageUri, scanType);
            runOnUiThread(() -> handleDetectionResult(detectionResults, imageUri));
        });
    }

    private boolean isAcceptedDetection(HashMap<String, String> detectionResults) {
        return detectionResults != null
                && "true".equalsIgnoreCase(detectionResults.get("accepted"));
    }

    private void handleDetectionResult(HashMap<String, String> detectionResults, Uri imageUri) {
        captureButton.setEnabled(true);
        if (detectionResults == null || detectionResults.isEmpty()) {
            Toast.makeText(this, "Detection failed. Please try again.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!isAcceptedDetection(detectionResults)) {
            showRetakeMessage(detectionResults);
            return;
        }

        String imageUriString = imageUri.toString();
        DetectionHistoryManager.addHistory(
                this,
                imageUriString,
                detectionResults.get("title"),
                detectionResults.get("accuracy"),
                detectionResults.get("description"),
                detectionResults.get("symptoms"),
                detectionResults.get("cause"),
                detectionResults.get("cure"),
                detectionResults.getOrDefault("prevention", ""),
                detectionResults.get("pestTitle"),
                detectionResults.get("pestDescription"),
                detectionResults.getOrDefault("pestImageUri", ""),
                selectedCultivarLabel,
                selectedPhase,
                linkedProgramId,
                detectionResults.getOrDefault("topPredictions", ""),
                detectionResults.getOrDefault("confidenceWarning", ""),
                detectionResults.getOrDefault("boxes", "")
        );
        DetectionHistoryManager.setScanDate(this, imageUriString, scanDate());
        persistDetectionForProgram(detectionResults, imageUri);
        if (detectionResults != null && !TextUtils.isEmpty(linkedProgramId)) {
            detectionResults.put("programId", linkedProgramId);
        }
        NotificationUseCases.notifyDiseaseDetection(
                this,
                imageUriString,
                detectionResults,
                selectedCultivarLabel != null ? selectedCultivarLabel : "Tomato",
                selectedPhase,
                linkedProgramId
        );

        Intent intent = new Intent(this, DetectionResults.class);
        intent.putExtra("imageUri", imageUriString);
        for (String key : detectionResults.keySet()) {
            intent.putExtra(key, detectionResults.get(key));
        }
        intent.putExtra("detectionCultivar", selectedCultivarLabel);
        intent.putExtra("detectionPhase", selectedPhase);
        // DetectionResults asks before adding scan tasks to the work program.
        intent.putExtra(DetectionResults.EXTRA_OFFER_FOLLOW_UP_TASKS, true);
        // Keep Camera under Results so back returns here for another scan.
        startActivity(intent);
    }

    private void showRetakeMessage(HashMap<String, String> detectionResults) {
        String message = detectionResults != null
                ? detectionResults.get("rejectionReason")
                : null;
        if (TextUtils.isEmpty(message)) {
            message = "The image could not be analyzed reliably.";
        }
        String title = detectionResults != null ? detectionResults.get("statusTitle") : null;
        if (TextUtils.isEmpty(title)) title = "Retake Photo";
        if (currentModelType != ModelType.LEAVES) {
            String retake = currentModelType == ModelType.FRUITS ? "one tomato fruit" : "the pest up close";
            message += "\n\nPlease retake a clear photo of " + retake + ".";
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("Try Again", null)
                .create();
        dialog.setOnShowListener(dialogInterface -> {
            TextView messageView = dialog.findViewById(android.R.id.message);
            if (messageView != null) {
                messageView.setTextSize(18);
                messageView.setLineSpacing(0f, 1.15f);
                messageView.setPadding(8, 8, 8, 8);
            }
            TextView titleView = dialog.findViewById(
                    getResources().getIdentifier("alertTitle", "id", getPackageName()));
            if (titleView != null) {
                titleView.setTextSize(21);
            }
            if (dialog.getWindow() != null) {
                int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.90f);
                dialog.getWindow().setLayout(width, android.view.WindowManager.LayoutParams.WRAP_CONTENT);
            }
        });
        dialog.show();
    }

    private void applyLinkedProgramSelection() {
        if (linkedProgramId == null || cultivarSpinner == null || programOptions.isEmpty()) {
            return;
        }
        for (int i = 0; i < programOptions.size(); i++) {
            WorkProgramEntity entity = programOptions.get(i);
            if (linkedProgramId.equals(entity.id)) {
                int spinnerIndex = i + 1; // account for "unspecified" entry
                if (spinnerIndex < cultivarSpinner.getCount()) {
                    cultivarSpinner.setSelection(spinnerIndex);
                }
                return;
            }
        }
    }

    private void persistDetectionForProgram(HashMap<String, String> detectionResults, Uri imageUri) {
        if (linkedProgramId == null) {
            return;
        }
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            return;
        }
        if (plantMonitoringRepository == null) {
            plantMonitoringRepository = new PlantMonitoringRepository(this);
        }
        String entryId = UUID.randomUUID().toString();
        int phaseForEntry = linkedPhase > 0 ? linkedPhase : selectedPhase;
        String shortDescription = detectionResults.get("title");
        if (TextUtils.isEmpty(shortDescription)) {
            shortDescription = getString(R.string.scan_section);
        }
        String issues = detectionResults.get("symptoms");
        if (TextUtils.isEmpty(issues)) {
            issues = detectionResults.get("cause");
        }
        String warnings = detectionResults.get("confidenceWarning");
        if (TextUtils.isEmpty(warnings)) {
            warnings = detectionResults.get("prevention");
        }
        String description = detectionResults.get("description");
        String accuracy = detectionResults.get("accuracy");
        StringBuilder notesBuilder = new StringBuilder();
        if (!TextUtils.isEmpty(accuracy)) {
            notesBuilder.append("Accuracy: ").append(accuracy);
        }
        if (!TextUtils.isEmpty(description)) {
            if (notesBuilder.length() > 0) {
                notesBuilder.append("\n");
            }
            notesBuilder.append(description);
        }
        if (notesBuilder.length() == 0) {
            notesBuilder.append(getString(R.string.monitor_detection_auto_note));
        }

        String imageUriString = imageUri != null ? imageUri.toString() : null;
        PlantMonitoringEntity entity = new PlantMonitoringEntity(
                entryId,
                currentUser.getUid(),
                linkedProgramId,
                phaseForEntry,
                scanTimestamp(),
                shortDescription,
                issues,
                warnings,
                notesBuilder.toString(),
                entryId,
                imageUriString
        );
        plantMonitoringRepository.saveEntry(entity);
        persistDetectionLog(currentUser.getUid(), linkedProgramId, entryId,
                shortDescription, accuracy, imageUriString);
        runOnUiThread(() ->
                Toast.makeText(this, R.string.monitor_detection_saved_to_program, Toast.LENGTH_SHORT).show()
        );
    }

    private void persistDetectionLog(String userId,
                                     String programId,
                                     String detectionId,
                                     String label,
                                     String accuracy,
                                     String imageUriString) {
        if (TextUtils.isEmpty(userId) || TextUtils.isEmpty(programId) || TextUtils.isEmpty(detectionId)) {
            return;
        }
        Map<String, Object> payload = new HashMap<>();
        payload.put("timestamp", scanTimestamp());
        payload.put("label", label != null ? label : getString(R.string.scan_section));
        payload.put("confidence", parseConfidencePercent(accuracy));
        if (!TextUtils.isEmpty(imageUriString)) {
            payload.put("imageUri", imageUriString);
        }
        FirebaseDatabase.getInstance()
                .getReference("users")
                .child(userId)
                .child("detectionLogs")
                .child(programId)
                .child(detectionId)
                .setValue(payload);
    }

    private static double parseConfidencePercent(String accuracy) {
        if (accuracy == null || accuracy.isEmpty()) {
            return 0d;
        }
        try {
            String cleaned = accuracy.replace("%", "").trim();
            return Double.parseDouble(cleaned);
        } catch (NumberFormatException ignored) {
            return 0d;
        }
    }

    /**
     * Updates the connectivity badge pill (Online / Offline) in the header.
     */
    private void updateConnectivityBadge() {
        if (connectivityLabel == null || connectivityDot == null) return;
        boolean online = false;
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    android.net.Network net = cm.getActiveNetwork();
                    NetworkCapabilities caps = net != null ? cm.getNetworkCapabilities(net) : null;
                    online = caps != null
                            && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                            || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                            || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
                } else {
                    android.net.NetworkInfo info = cm.getActiveNetworkInfo();
                    online = info != null && info.isConnected();
                }
            }
        } catch (Exception ignored) { }

        if (online) {
            connectivityLabel.setText("Online");
            // Green background tint already set in XML; just ensure dot is green
            if (connectivityDot != null)
                connectivityDot.setBackgroundResource(R.drawable.circle_green);
            if (connectivityBadge != null)
                ((com.google.android.material.card.MaterialCardView) connectivityBadge)
                        .setCardBackgroundColor(0xCC2D7A3A); // dark-green semi-transparent
        } else {
            connectivityLabel.setText("Offline");
            if (connectivityDot != null)
                connectivityDot.setBackgroundResource(R.drawable.circle_orange);
            if (connectivityBadge != null)
                ((com.google.android.material.card.MaterialCardView) connectivityBadge)
                        .setCardBackgroundColor(0xCC6B7280); // muted grey semi-transparent
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERMISSION_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startCamera();
            } else {
                Toast.makeText(this, "Camera permission denied. Please open Phone Settings and allow camera permission to continue.", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // CameraX automatically handles camera lifecycle when bound with bindToLifecycle()
        // No need to manually restart camera here
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Camera will be automatically paused by lifecycle binding
    }

    @Override
    protected void onDestroy() {
        // The runners' close() waits for a scan that is still running, so do it off the main thread.
        detectionExecutor.shutdownNow();
        new Thread(() -> {
            fruitScanRunner.close();
            leafScanRunner.close();
            pestScanRunner.close();
        }, "yolo-close").start();
        super.onDestroy();
        // Unbind camera use cases
        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }
    }
}
