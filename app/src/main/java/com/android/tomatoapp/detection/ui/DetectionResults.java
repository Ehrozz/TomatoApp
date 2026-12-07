package com.android.tomatoapp.detection.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.android.tomatoapp.R;
import com.android.tomatoapp.common.models.DiseaseData;
import com.android.tomatoapp.common.models.DiseaseInfo;
import com.android.tomatoapp.core.database.AppDatabase;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.android.tomatoapp.core.ui.BaseBottomNavActivity;
import com.android.tomatoapp.detection.DetectionFollowUpPrompt;
import com.android.tomatoapp.detection.data.DetectionHistoryManager;
import com.android.tomatoapp.detection.utils.ScanResultReader;
import com.android.tomatoapp.detection.utils.ScanSummary;
import com.android.tomatoapp.monitoring.data.PlantMonitoringEntity;
import com.android.tomatoapp.monitoring.data.PlantMonitoringRepository;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.FirebaseDatabase;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DetectionResults extends BaseBottomNavActivity {
    private static final String TAG = "DetectionResults";
    /** When true (fresh scan from Camera), offer adding follow-up tasks to the linked work program. */
    public static final String EXTRA_OFFER_FOLLOW_UP_TASKS = "offerFollowUpTasks";
    private static final String STATE_FOLLOW_UP_DECISION = "followUpDecisionMade";

    private TextView identifyViewText, scoreText, finding1, finding2, finding3;
    private MaterialCardView scoreTag;
    private TextView detectionContextInfo;
    private TextView detectionDescription, detectionSymptoms, detectionCure, detectionAccuracy;
    private TextView confidenceWarningText;
    private TextView badgeNumber;
    private TextView recommendation1, recommendation2, recommendation3;
    private ImageView detectionImage;

    private String currentTitle;
    private String currentDescription;
    private String currentSymptoms;
    private String currentCause;
    private String currentCure;
    private String currentPrevention;
    private String imageUriStr;
    private String programId;
    private String accuracyExtra;
    private String recommendation1Extra;
    private String recommendation2Extra;
    private String recommendation3Extra;
    private boolean offerFollowUpTasks;
    private boolean followUpDecisionMade;
    private MaterialButton btnLadyYes;
    private MaterialButton btnLadyNo;
    private MaterialButton btnLadyNotSure;
    private TextView ladyCheckGuide;
    private boolean ladyAnswerBusy;

    // Expandable state tracking
    private boolean symptomsExpanded = false;
    private boolean treatmentExpanded = false;
    private boolean preventionExpanded = false;
    private int maxSymptomLines = 3;
    private int maxTreatmentLines = 3;
    private int maxPreventionLines = 2;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_detection_results);

        // Initialize new UI elements
        identifyViewText = findViewById(R.id.identifyViewText);
        detectionContextInfo = findViewById(R.id.detectionContextInfo);
        scoreText = findViewById(R.id.scoreText);
        scoreTag = findViewById(R.id.scoreTag);
        finding1 = findViewById(R.id.finding1);
        finding2 = findViewById(R.id.finding2);
        finding3 = findViewById(R.id.finding3);
        badgeNumber = findViewById(R.id.badgeNumber);
        detectionImage = findViewById(R.id.detectionImage);
        detectionDescription = findViewById(R.id.detectionDescription);
        detectionSymptoms = findViewById(R.id.detectionSymptoms);
        detectionCure = findViewById(R.id.detectionCure);
        detectionAccuracy = findViewById(R.id.detectionAccuracy);
        confidenceWarningText = findViewById(R.id.confidenceWarningText);
        recommendation1 = findViewById(R.id.recommendation1);
        recommendation2 = findViewById(R.id.recommendation2);
        recommendation3 = findViewById(R.id.recommendation3);

        if (savedInstanceState != null) {
            followUpDecisionMade = savedInstanceState.getBoolean(STATE_FOLLOW_UP_DECISION, false);
        }

        Intent intent = getIntent();
        if (intent != null) {
            offerFollowUpTasks = intent.getBooleanExtra(EXTRA_OFFER_FOLLOW_UP_TASKS, false);
            // Set image with proper error handling
            imageUriStr = intent.getStringExtra("imageUri");
            if (imageUriStr != null && !imageUriStr.isEmpty()) {
                loadImageFromUri(imageUriStr);
            } else {
                // Set default image if no URI provided
                detectionImage.setImageResource(R.mipmap.ic_logo);
            }

            programId = intent.getStringExtra("programId");
            if (programId == null) programId = "";

            // Set badge number - show total detections in history
            new Thread(() -> {
                ArrayList<org.json.JSONObject> history = DetectionHistoryManager.getHistory(this);
                int totalDetections = history.size();
                runOnUiThread(() -> {
                    if (totalDetections > 0) {
                        badgeNumber.setText(String.valueOf(totalDetections));
                    } else {
                        badgeNumber.setText("1");
                    }
                });
            }).start();

            // Set identify view text (could include timestamp or ID)
            String identifyText = intent.getStringExtra("identifyView");
            if (identifyText != null && !identifyText.isEmpty()) {
                identifyViewText.setText(identifyText);
            } else {
                // Generate a simple ID based on timestamp
                long timestamp = System.currentTimeMillis();
                identifyViewText.setText(String.format(Locale.getDefault(), "Identify View, %d", (timestamp % 10000)));
            }

            String detectionCultivar = intent.getStringExtra("detectionCultivar");
            int detectionPhase = intent.getIntExtra("detectionPhase", 0);
            String ripeness = intent.getStringExtra("ripeness");
            String ripenessStage = intent.getStringExtra("ripenessStage");
            String ripenessConfidence = intent.getStringExtra("ripenessConfidence");
            if (detectionContextInfo != null) {
                StringBuilder ctx = new StringBuilder();
                if (detectionCultivar != null && detectionPhase > 0) {
                    ctx.append(getString(R.string.detection_context_format, detectionCultivar, detectionPhase));
                } else if (detectionCultivar != null) {
                    ctx.append(detectionCultivar);
                }

                // Append ripeness/stage if provided (fruit scans)
                if (ripeness != null && !ripeness.isEmpty()) {
                    if (ctx.length() > 0) ctx.append(" • ");
                    ctx.append("Ripeness: ").append(ripeness);
                    if (ripenessStage != null && !ripenessStage.isEmpty()
                            && !"Unknown".equalsIgnoreCase(ripenessStage)) {
                        ctx.append(" (").append(ripenessStage).append(")");
                    }
                    if (ripenessConfidence != null && !ripenessConfidence.isEmpty()) {
                        ctx.append(" • ").append(ripenessConfidence);
                    }
                }

                if (ctx.length() > 0) {
                    detectionContextInfo.setText(ctx.toString());
                    detectionContextInfo.setVisibility(View.VISIBLE);
                } else {
                    detectionContextInfo.setVisibility(View.GONE);
                }
            }

            // Set score/ID tag — show accuracy directly (e.g. "91%")
            String accuracy = intent.getStringExtra("accuracy");
            accuracyExtra = accuracy;
            String topPredictions = intent.getStringExtra("topPredictions");
            if (accuracy != null && !accuracy.isEmpty()) {
                scoreText.setText(accuracy);
            } else {
                scoreText.setText("—");
            }

            // Populate findings from detection results.
            // History only sends the stored fields, so fruit type and ripeness are read back
            // from the title and the "Ripeness:" line when the extras are missing.
            String description = intent.getStringExtra("description");
            String symptoms = intent.getStringExtra("symptoms");
            String cause = intent.getStringExtra("cause");
            String cure = intent.getStringExtra("cure");
            String prevention = intent.getStringExtra("prevention");
            String title = intent.getStringExtra("title");
            recommendation1Extra = intent.getStringExtra("recommendation1");
            recommendation2Extra = intent.getStringExtra("recommendation2");
            recommendation3Extra = intent.getStringExtra("recommendation3");
            currentTitle = title;
            currentDescription = description;
            currentSymptoms = symptoms;
            currentCause = cause;
            currentCure = cure;
            currentPrevention = prevention;

            ScanSummary summary = ScanSummary.of(title, description, accuracy);
            boolean fruitScan = "Fruit".equals(summary.scanType);
            boolean leafScan = "Leaf".equals(summary.scanType);
            boolean ladyBeetle = ScanResultReader.isLadyBeetle(summary.normalizedTitle);
            ScanResultReader.Kind kind = summary.kind;
            colorScoreTag(kind);
            if (leafScan && detectionContextInfo != null) {
                CharSequence current = detectionContextInfo.getText();
                String leafNote = "Tomato leaf";
                if (current == null || current.length() == 0) {
                    detectionContextInfo.setText(leafNote);
                } else if (!current.toString().contains(leafNote)) {
                    detectionContextInfo.setText(current + " • " + leafNote);
                }
                detectionContextInfo.setVisibility(View.VISIBLE);
            }

            String headline = ScanResultReader.headlineFrom(
                    intent.getStringExtra("headline"), description,
                    summary.normalizedTitle.isEmpty() ? title : summary.normalizedTitle);
            if (leafScan && "Healthy Tomato".equals(headline)) {
                headline = "Healthy Tomato Leaf";
            } else if (leafScan && "Not a Tomato".equalsIgnoreCase(headline)) {
                headline = "Not a Tomato Leaf";
            }
            if (headline != null && !headline.isEmpty()) {
                finding1.setText(headline);
            } else {
                finding1.setText("Detection result will appear here.");
            }

            if (fruitScan) {
                String conditionLine = ScanResultReader.conditionLine(description);
                String ripenessLine = ScanResultReader.ripenessLine(description);
                if (ripenessLine.isEmpty()) {
                    String ripeness2 = intent.getStringExtra("ripeness");
                    String ripenessPercent = intent.getStringExtra("ripenessConfidence");
                    if (ripeness2 != null && !ripeness2.isEmpty()) {
                        ripenessLine = "Ripeness: " + ripeness2;
                        if (ripenessPercent != null && !ripenessPercent.isEmpty()) {
                            ripenessLine += " (" + ripenessPercent + ")";
                        }
                    }
                }
                StringBuilder lines = new StringBuilder();
                if (!conditionLine.isEmpty()) {
                    lines.append(conditionLine);
                }
                if (!ripenessLine.isEmpty()) {
                    if (lines.length() > 0) lines.append('\n');
                    lines.append(ripenessLine);
                }
                if (lines.length() == 0) {
                    lines.append("Ripeness: Not detected");
                }
                finding2.setText(lines.toString());
                setFinding3(ScanResultReader.findingTypeLine(title, description));
            } else if (leafScan) {
                finding2.setText("Part: Tomato leaf");
                setFinding3(ScanResultReader.findingTypeLine(
                        summary.normalizedTitle, description));
            } else if (ladyBeetle) {
                String accLabel = accuracy != null && !accuracy.isEmpty() ? accuracy : "—";
                finding2.setText("Model confidence it is a lady beetle: " + accLabel);
                setFinding3("");
                setupLadyBeetleCheckCard(ScanResultReader.ladyState(summary.normalizedTitle));
            } else {
                String ripeness2 = intent.getStringExtra("ripeness");
                if (ripeness2 != null && !ripeness2.isEmpty()) {
                    finding2.setText("Fruit ripeness: " + ripeness2);
                } else if (cause != null && !cause.isEmpty()) {
                    finding2.setText(cause);
                } else {
                    finding2.setText("Ripeness: Not detected");
                }
                int dPhase = intent.getIntExtra("detectionPhase", 0);
                if (kind == ScanResultReader.Kind.HEALTHY) {
                    setFinding3("");
                } else if (dPhase > 0) {
                    setFinding3("Growth stage: Phase " + dPhase);
                } else if (prevention != null && !prevention.isEmpty()) {
                    setFinding3(prevention);
                } else {
                    setFinding3("Growth stage: Not specified");
                }
            }

            // Set detailed information
            if (description != null) {
                detectionDescription.setText(description);
            }
            if (symptoms != null) {
                detectionSymptoms.setText(symptoms);
            }
            if (cure != null) {
                detectionCure.setText(cure);
            }

            // Populate actionable recommendations. Explicit keys win; older scans fall back to the cure text.
            String explicitRecommendation = intent.getStringExtra("recommendation1");
            if (recommendation1 != null && explicitRecommendation != null && !explicitRecommendation.isEmpty()) {
                recommendation1.setText(explicitRecommendation);
                if (recommendation2 != null) {
                    String second = intent.getStringExtra("recommendation2");
                    recommendation2.setText(second == null ? "" : second);
                }
                if (recommendation3 != null) {
                    String third = intent.getStringExtra("recommendation3");
                    recommendation3.setText(third == null ? "" : third);
                }
            } else if (recommendation1 != null) {
                if (cure != null && !cure.isEmpty()) {
                    // Split cure into up to 3 sentences/steps
                    String[] steps = cure.split("\\.");
                    if (steps.length >= 1 && !steps[0].trim().isEmpty())
                        recommendation1.setText(steps[0].trim() + ".");
                    if (steps.length >= 2 && !steps[1].trim().isEmpty() && recommendation2 != null)
                        recommendation2.setText(steps[1].trim() + ".");
                    if (prevention != null && !prevention.isEmpty() && recommendation3 != null)
                        recommendation3.setText(prevention);
                    else if (steps.length >= 3 && !steps[2].trim().isEmpty() && recommendation3 != null)
                        recommendation3.setText(steps[2].trim() + ".");
                } else {
                    recommendation1.setText("Consult an agricultural expert for treatment.");
                    if (recommendation2 != null) recommendation2.setText("Monitor affected plants closely.");
                    if (recommendation3 != null) {
                        recommendation3.setText(kind == ScanResultReader.Kind.DISEASE
                                ? "Isolate infected plants to prevent spread."
                                : "Verify the fruit before you use or discard it.");
                    }
                }
            }

            // Confidence warning stays on the Findings card (near the verdict).
            String confidenceWarning = intent.getStringExtra("confidenceWarning");
            if (confidenceWarningText != null) {
                if (confidenceWarning != null && !confidenceWarning.isEmpty()) {
                    String warning = confidenceWarning.trim();
                    if (!warning.startsWith("⚠")) {
                        warning = "⚠️ " + warning;
                    }
                    confidenceWarningText.setText(warning);
                    confidenceWarningText.setVisibility(View.VISIBLE);
                } else {
                    confidenceWarningText.setText("");
                    confidenceWarningText.setVisibility(View.GONE);
                }
            }

            // Confidence score card: level, accuracy, top predictions only.
            String acc = intent.getStringExtra("accuracy");
            StringBuilder accuracyText = new StringBuilder();
            if (acc != null && !acc.isEmpty()) {
                try {
                    float accuracyValue = Float.parseFloat(acc.replace("%", "").trim());
                    String confidenceLevel;
                    if (accuracyValue >= 80) {
                        confidenceLevel = "🟢 High Confidence";
                    } else if (accuracyValue >= 50) {
                        confidenceLevel = "🟡 Medium Confidence";
                    } else {
                        confidenceLevel = "🔴 Low Confidence";
                    }
                    accuracyText.append(confidenceLevel).append("\n");
                } catch (NumberFormatException e) {
                    // Ignore parsing errors
                }
            }
            if (ladyBeetle) {
                accuracyText.append("\nModel confidence it is a lady beetle: ")
                        .append(acc != null ? acc : "N/A");
            } else {
                accuracyText.append("\nDetection Accuracy: ").append(acc != null ? acc : "N/A");
            }
            if (topPredictions != null && !topPredictions.isEmpty()) {
                accuracyText.append("\n\n📊 Top Predictions:\n").append(topPredictions);
            }
            detectionAccuracy.setText(accuracyText.toString());
        }

        setupBottomNavigation();

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Scan Results");
        }
        
        // Make symptoms and treatment clickable/expandable
        setupClickableInfoSections();

        if (offerFollowUpTasks && !followUpDecisionMade) {
            maybeOfferAddTasksToWorkProgram();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_FOLLOW_UP_DECISION, followUpDecisionMade);
    }

    /**
     * After a fresh linked scan: ask before creating Daily Task follow-ups.
     * Below 80% confidence, Yes requires a second confirmation.
     */
    private void maybeOfferAddTasksToWorkProgram() {
        if (TextUtils.isEmpty(programId) || TextUtils.isEmpty(imageUriStr)) {
            return;
        }
        Map<String, String> results = DetectionFollowUpPrompt.resultsMap(
                currentTitle, currentCure, currentPrevention,
                recommendation1Extra, recommendation2Extra, recommendation3Extra);
        DetectionFollowUpPrompt.offer(
                this,
                programId,
                imageUriStr,
                results,
                accuracyExtra,
                null,
                true,
                () -> followUpDecisionMade = true);
    }

    private void setupLadyBeetleCheckCard(String currentState) {
        if (finding1 == null) return;
        View findingsInner = (View) finding1.getParent();
        while (findingsInner != null && !(findingsInner.getParent() instanceof ViewGroup
                && ((ViewGroup) findingsInner.getParent()).getChildCount() > 1
                && findingsInner instanceof MaterialCardView)) {
            if (!(findingsInner.getParent() instanceof View)) break;
            findingsInner = (View) findingsInner.getParent();
        }
        View findingsCard = findingsInner;
        if (!(findingsCard instanceof MaterialCardView)
                || !(findingsCard.getParent() instanceof ViewGroup)) {
            // Climb to the findings MaterialCardView from finding1.
            View climb = finding1;
            while (climb.getParent() instanceof View) {
                climb = (View) climb.getParent();
                if (climb instanceof MaterialCardView
                        && climb.getParent() instanceof LinearLayout) {
                    findingsCard = climb;
                    break;
                }
            }
        }
        if (!(findingsCard instanceof MaterialCardView)
                || !(findingsCard.getParent() instanceof ViewGroup)) {
            Log.w(TAG, "Could not place lady beetle check card");
            return;
        }
        ViewGroup content = (ViewGroup) findingsCard.getParent();
        int insertAt = content.indexOfChild(findingsCard) + 1;

        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (20 * density);
        int marginH = (int) (16 * density);
        int marginTop = (int) (12 * density);

        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.setMargins(marginH, marginTop, marginH, 0);
        card.setLayoutParams(cardLp);
        card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.surface));
        card.setRadius(20 * density);
        card.setCardElevation(4 * density);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(pad, pad, pad, pad);

        TextView header = new TextView(this);
        header.setText("CHECK THE LEAVES");
        header.setTextColor(ContextCompat.getColor(this, R.color.muted));
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        header.setTypeface(header.getTypeface(), Typeface.BOLD);
        header.setLetterSpacing(0.12f);
        column.addView(header);

        ladyCheckGuide = new TextView(this);
        ladyCheckGuide.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        ladyCheckGuide.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        ladyCheckGuide.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams guideLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        guideLp.topMargin = (int) (10 * density);
        ladyCheckGuide.setLayoutParams(guideLp);
        column.addView(ladyCheckGuide);
        updateLadyCheckGuide(currentState);

        TextView question = new TextView(this);
        question.setText("Is there chewing damage on the leaves near this insect?");
        question.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        question.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        question.setTypeface(question.getTypeface(), Typeface.BOLD);
        LinearLayout.LayoutParams qLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qLp.topMargin = (int) (14 * density);
        question.setLayoutParams(qLp);
        column.addView(question);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams btnRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnRowLp.topMargin = (int) (12 * density);
        buttons.setLayoutParams(btnRowLp);

        btnLadyYes = makeLadyAnswerButton("Yes", ScanResultReader.LADY_PEST);
        btnLadyNo = makeLadyAnswerButton("No", ScanResultReader.LADY_BENEFICIAL);
        btnLadyNotSure = makeLadyAnswerButton("Not sure", ScanResultReader.LADY_UNCONFIRMED);

        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        int gap = (int) (6 * density);
        btnLp.setMargins(gap, 0, gap, 0);
        buttons.addView(btnLadyYes, new LinearLayout.LayoutParams(btnLp));
        buttons.addView(btnLadyNo, new LinearLayout.LayoutParams(btnLp));
        buttons.addView(btnLadyNotSure, new LinearLayout.LayoutParams(btnLp));
        column.addView(buttons);

        card.addView(column);
        content.addView(card, insertAt);
        preselectLadyAnswer(currentState);
    }

    private MaterialButton makeLadyAnswerButton(String label, String targetState) {
        MaterialButton button = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(v -> onLadyBeetleAnswer(targetState));
        return button;
    }

    private void updateLadyCheckGuide(String state) {
        if (ladyCheckGuide == null) return;
        if (ScanResultReader.LADY_PEST.equals(state)) {
            ladyCheckGuide.setText(
                    "Likely PEST (Epilachna):\n"
                            + "• Dull, hairy, yellow-orange beetle with many spots\n"
                            + "• Leaves skeletonized, lacy or full of holes\n"
                            + "• Spiny yellow larvae clustered under leaves");
        } else if (ScanResultReader.LADY_BENEFICIAL.equals(state)) {
            ladyCheckGuide.setText(
                    "Likely BENEFICIAL:\n"
                            + "• Smooth, shiny, round spotted beetle\n"
                            + "• Found near aphid colonies\n"
                            + "• Leaves look undamaged\n"
                            + "• Larvae look like tiny alligators");
        } else {
            ladyCheckGuide.setText(
                    "Likely BENEFICIAL:\n"
                            + "• Smooth, shiny, round spotted beetle; near aphids; undamaged leaves; alligator-like larvae.\n\n"
                            + "Likely PEST (Epilachna):\n"
                            + "• Dull, hairy, yellow-orange beetle with many spots; skeletonized/lacy leaves; spiny yellow larvae under leaves.");
        }
    }

    private void preselectLadyAnswer(String state) {
        if (btnLadyYes == null || btnLadyNo == null || btnLadyNotSure == null) return;
        int selected = ContextCompat.getColor(this, R.color.fresh_green);
        int outline = ContextCompat.getColor(this, R.color.muted);
        if (ScanResultReader.LADY_PEST.equals(state)) {
            selected = ContextCompat.getColor(this, R.color.warm_orange);
            styleLadyButton(btnLadyYes, true, selected);
            styleLadyButton(btnLadyNo, false, outline);
            styleLadyButton(btnLadyNotSure, false, outline);
        } else if (ScanResultReader.LADY_BENEFICIAL.equals(state)) {
            styleLadyButton(btnLadyYes, false, outline);
            styleLadyButton(btnLadyNo, true, selected);
            styleLadyButton(btnLadyNotSure, false, outline);
        } else {
            styleLadyButton(btnLadyYes, false, outline);
            styleLadyButton(btnLadyNo, false, outline);
            styleLadyButton(btnLadyNotSure, true, selected);
        }
    }

    private void styleLadyButton(MaterialButton button, boolean selected, int color) {
        if (button == null) return;
        button.setStrokeColor(android.content.res.ColorStateList.valueOf(color));
        if (selected) {
            button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color));
            button.setTextColor(ContextCompat.getColor(this, R.color.white));
        } else {
            button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.surface)));
            button.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        }
    }

    private void onLadyBeetleAnswer(String newTitle) {
        if (ladyAnswerBusy) return;
        if (!ScanResultReader.isLadyBeetle(currentTitle) && !ScanResultReader.isLadyBeetle(newTitle)) {
            return;
        }
        String previousState = ScanResultReader.ladyState(currentTitle);
        if (newTitle.equals(previousState) || newTitle.equals(currentTitle)) {
            preselectLadyAnswer(newTitle);
            return;
        }
        ladyAnswerBusy = true;
        preselectLadyAnswer(newTitle);

        final String imageUri = imageUriStr;
        final String linkedProgramId = programId;
        new Thread(() -> {
            DiseaseInfo info = DiseaseData.getDiseaseInfo(newTitle);
            String description = info != null ? info.getDescription() : currentDescription;
            String symptoms = info != null ? info.getSymptoms() : currentSymptoms;
            String cause = info != null ? info.getCause() : currentCause;
            String cure = info != null ? info.getCure() : currentCure;
            String prevention = info != null ? info.getPrevention() : currentPrevention;

            DetectionHistoryManager.updateEntryText(
                    this, imageUri, newTitle, description, symptoms, cause, cure, prevention);

            updateLinkedPlantMonitoring(imageUri, linkedProgramId, newTitle, description);

            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            String userId = user != null ? user.getUid() : null;
            boolean enteringPest = ScanResultReader.LADY_PEST.equals(newTitle);
            boolean leavingPest = ScanResultReader.LADY_PEST.equals(previousState)
                    && !enteringPest;

            if (userId != null && !TextUtils.isEmpty(linkedProgramId) && imageUri != null
                    && leavingPest) {
                LocalDataManager.getInstance(this)
                        .deleteOpenActionsForDetection(userId, linkedProgramId, imageUri);
            }

            final String fDescription = description;
            final String fSymptoms = symptoms;
            final String fCause = cause;
            final String fCure = cure;
            final String fPrevention = prevention;
            final boolean offerPestTasks = enteringPest
                    && !TextUtils.isEmpty(linkedProgramId)
                    && imageUri != null;
            runOnUiThread(() -> {
                currentTitle = newTitle;
                currentDescription = fDescription;
                currentSymptoms = fSymptoms;
                currentCause = fCause;
                currentCure = fCure;
                currentPrevention = fPrevention;
                applyLadyBeetleUi(newTitle, fDescription, fSymptoms, fCure, fPrevention);
                ladyAnswerBusy = false;
                if (offerPestTasks) {
                    offerLadyPestFollowUpTasks(fCure, fPrevention);
                }
            });
        }, "lady-beetle-answer").start();
    }

    /** Ask before adding lady-beetle pest follow-ups (same Yes / low-confidence Sure flow). */
    private void offerLadyPestFollowUpTasks(String cure, String prevention) {
        if (TextUtils.isEmpty(programId) || TextUtils.isEmpty(imageUriStr)) return;
        Map<String, String> results = DetectionFollowUpPrompt.resultsMap(
                ScanResultReader.LADY_PEST, cure, prevention, null, null, null);
        DetectionFollowUpPrompt.offer(
                this,
                programId,
                imageUriStr,
                results,
                accuracyExtra,
                "Add follow-up tasks for lady beetle (likely pest) to Daily Tasks?",
                true,
                null);
    }

    private void applyLadyBeetleUi(String title,
                                   String description,
                                   String symptoms,
                                   String cure,
                                   String prevention) {
        if (finding1 != null) finding1.setText(title);
        if (detectionDescription != null && description != null) {
            detectionDescription.setText(description);
        }
        if (detectionSymptoms != null && symptoms != null) {
            detectionSymptoms.setText(symptoms);
        }
        if (detectionCure != null && cure != null) {
            detectionCure.setText(cure);
        }
        applyRecommendationsFromCure(cure, prevention);
        updateLadyCheckGuide(ScanResultReader.ladyState(title));
        colorScoreTag(ScanResultReader.kindFromTitle(title));
        String accLabel = accuracyExtra != null && !accuracyExtra.isEmpty() ? accuracyExtra : "—";
        if (finding2 != null) {
            finding2.setText("Model confidence it is a lady beetle: " + accLabel);
        }
        setFinding3("");
    }

    private void applyRecommendationsFromCure(String cure, String prevention) {
        if (recommendation1 == null) return;
        if (cure != null && !cure.isEmpty()) {
            String[] lines = cure.split("[\\n\\r]+");
            List<String> steps = new ArrayList<>();
            for (String raw : lines) {
                String line = raw.trim();
                if (line.isEmpty()) continue;
                if (line.matches("^\\d+[).\\-:].*")) {
                    line = line.replaceFirst("^\\d+[).\\-:]+\\s*", "").trim();
                }
                if (line.length() >= 8) steps.add(line);
                if (steps.size() >= 3) break;
            }
            if (steps.isEmpty()) {
                String[] sentences = cure.split("\\.");
                for (String sentence : sentences) {
                    if (sentence.trim().isEmpty()) continue;
                    steps.add(sentence.trim() + ".");
                    if (steps.size() >= 3) break;
                }
            }
            recommendation1.setText(steps.size() > 0 ? steps.get(0) : cure);
            if (recommendation2 != null) {
                recommendation2.setText(steps.size() > 1 ? steps.get(1) : "");
            }
            if (recommendation3 != null) {
                if (prevention != null && !prevention.isEmpty()) {
                    recommendation3.setText(prevention);
                } else {
                    recommendation3.setText(steps.size() > 2 ? steps.get(2) : "");
                }
            }
        } else if (prevention != null) {
            recommendation1.setText(prevention);
            if (recommendation2 != null) recommendation2.setText("");
            if (recommendation3 != null) recommendation3.setText("");
        }
    }

    private void updateLinkedPlantMonitoring(String imageUri,
                                             String linkedProgramId,
                                             String newTitle,
                                             String notesDescription) {
        if (TextUtils.isEmpty(imageUri) || TextUtils.isEmpty(linkedProgramId)) return;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        try {
            List<PlantMonitoringEntity> entries = AppDatabase.getInstance(this)
                    .plantMonitoringDao()
                    .getByProgram(user.getUid(), linkedProgramId);
            PlantMonitoringEntity match = null;
            if (entries != null) {
                for (PlantMonitoringEntity entry : entries) {
                    if (entry != null && imageUri.equals(entry.photoPath)) {
                        match = entry;
                        break;
                    }
                }
            }
            if (match == null) return;
            match.shortDescription = newTitle;
            if (notesDescription != null) {
                match.notes = notesDescription;
            }
            new PlantMonitoringRepository(this).saveEntry(match);
            FirebaseDatabase.getInstance()
                    .getReference("users")
                    .child(user.getUid())
                    .child("detectionLogs")
                    .child(linkedProgramId)
                    .child(match.id)
                    .child("label")
                    .setValue(newTitle);
        } catch (Exception e) {
            Log.e(TAG, "Error updating plant monitoring for lady beetle answer", e);
        }
    }
    
    private void colorScoreTag(ScanResultReader.Kind kind) {
        if (scoreTag == null) return;
        int colorRes;
        switch (kind) {
            case DISEASE:
                colorRes = R.color.tomato_red;
                break;
            case DISORDER:
            case PEST:
                colorRes = R.color.warm_orange;
                break;
            case HEALTHY:
            case BENEFICIAL:
                colorRes = R.color.fresh_green;
                break;
            default:
                colorRes = R.color.muted;
                break;
        }
        scoreTag.setCardBackgroundColor(getResources().getColor(colorRes, getTheme()));
    }

    /** Hides contagious/severity row when empty (healthy fruit/leaf). */
    private void setFinding3(String text) {
        if (finding3 == null) return;
        View row = finding3.getParent() instanceof View ? (View) finding3.getParent() : null;
        if (text == null || text.trim().isEmpty()) {
            finding3.setText("");
            if (row != null) row.setVisibility(View.GONE);
        } else {
            finding3.setText(text);
            if (row != null) row.setVisibility(View.VISIBLE);
        }
    }

    private void setupClickableInfoSections() {
        // Make symptoms clickable
        if (detectionSymptoms != null) {
            detectionSymptoms.setOnClickListener(v -> toggleSymptomsExpand());
            // Add visual feedback that it's clickable
            detectionSymptoms.setTextIsSelectable(false);
        }
        
        // Make treatment clickable
        if (detectionCure != null) {
            detectionCure.setOnClickListener(v -> toggleTreatmentExpand());
            // Add visual feedback that it's clickable
            detectionCure.setTextIsSelectable(false);
        }

        // Make prevention clickable (displayed as recommendation 3)
        if (recommendation3 != null) {
            recommendation3.setOnClickListener(v -> togglePreventionExpand());
            recommendation3.setMaxLines(maxPreventionLines);
            recommendation3.setEllipsize(android.text.TextUtils.TruncateAt.END);
            recommendation3.setTextIsSelectable(false);
        }
    }
    
    private void toggleSymptomsExpand() {
        if (detectionSymptoms == null) return;
        
        symptomsExpanded = !symptomsExpanded;
        if (symptomsExpanded) {
            // Expand: show all lines
            detectionSymptoms.setMaxLines(Integer.MAX_VALUE);
        } else {
            // Collapse: show 3 lines
            detectionSymptoms.setMaxLines(maxSymptomLines);
        }
    }
    
    private void toggleTreatmentExpand() {
        if (detectionCure == null) return;
        
        treatmentExpanded = !treatmentExpanded;
        if (treatmentExpanded) {
            // Expand: show all lines
            detectionCure.setMaxLines(Integer.MAX_VALUE);
        } else {
            // Collapse: show 3 lines
            detectionCure.setMaxLines(maxTreatmentLines);
        }
    }

    private void togglePreventionExpand() {
        if (recommendation3 == null) return;

        preventionExpanded = !preventionExpanded;
        if (preventionExpanded) {
            recommendation3.setMaxLines(Integer.MAX_VALUE);
        } else {
            recommendation3.setMaxLines(maxPreventionLines);
        }
    }

    /**
     * Load image from URI with proper error handling for FileProvider and file:// URIs
     */
    private void loadImageFromUri(String imageUriStr) {
        try {
            // Handle plain file paths (no scheme)
            if (imageUriStr != null && !imageUriStr.contains("://")) {
                File file = new File(imageUriStr);
                if (file.exists()) {
                    try {
                        // Try to convert to FileProvider URI if it's in app's external files
                        File externalFilesDir = getExternalFilesDir(null);
                        if (externalFilesDir != null && imageUriStr.contains(externalFilesDir.getAbsolutePath())) {
                            Uri fileProviderUri = FileProvider.getUriForFile(
                                this,
                                getPackageName() + ".provider",
                                file
                            );
                            detectionImage.setImageURI(fileProviderUri);
                            return;
                        } else {
                            // Direct file path
                            Bitmap bitmap = BitmapFactory.decodeFile(imageUriStr);
                            if (bitmap != null) {
                                detectionImage.setImageBitmap(bitmap);
                                return;
                            }
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "Error loading image from file path", e);
                    }
                }
            }
            
            Uri imageUri = Uri.parse(imageUriStr);
            
            // Handle FileProvider URIs (content://)
            if ("content".equals(imageUri.getScheme())) {
                try {
                    InputStream inputStream = getContentResolver().openInputStream(imageUri);
                    if (inputStream != null) {
                        Bitmap bitmap = BitmapFactory.decodeStream(inputStream);
                        if (bitmap != null) {
                            detectionImage.setImageBitmap(bitmap);
                            inputStream.close();
                            return;
                        }
                        inputStream.close();
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error loading image from content URI", e);
                }
            }
            
            // Handle file:// URIs
            if ("file".equals(imageUri.getScheme())) {
                try {
                    String filePath = imageUri.getPath();
                    if (filePath != null) {
                        File file = new File(filePath);
                        if (file.exists()) {
                            // Try to convert to FileProvider URI if it's in app's external files
                            File externalFilesDir = getExternalFilesDir(null);
                            if (externalFilesDir != null && filePath.contains(externalFilesDir.getAbsolutePath())) {
                                Uri fileProviderUri = FileProvider.getUriForFile(
                                    this,
                                    getPackageName() + ".provider",
                                    file
                                );
                                detectionImage.setImageURI(fileProviderUri);
                                return;
                            } else {
                                // Direct file path
                                Bitmap bitmap = BitmapFactory.decodeFile(filePath);
                                if (bitmap != null) {
                                    detectionImage.setImageBitmap(bitmap);
                                    return;
                                }
                            }
                        }
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error loading image from file URI", e);
                }
            }
            
            // Try direct URI loading as fallback
            detectionImage.setImageURI(imageUri);
        } catch (Exception e) {
            Log.e(TAG, "Error loading image", e);
            // Set default image on error
            detectionImage.setImageResource(R.mipmap.ic_logo);
        }
    }

}
