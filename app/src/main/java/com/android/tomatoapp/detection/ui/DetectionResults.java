package com.android.tomatoapp.detection.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.core.content.FileProvider;

import com.android.tomatoapp.R;
import com.android.tomatoapp.core.ui.BaseBottomNavActivity;
import com.android.tomatoapp.detection.data.DetectionHistoryManager;
import com.android.tomatoapp.detection.utils.ScanResultReader;
import com.android.tomatoapp.detection.utils.ScanSummary;
import com.google.android.material.card.MaterialCardView;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Locale;

public class DetectionResults extends BaseBottomNavActivity {
    private static final String TAG = "DetectionResults";

    private TextView identifyViewText, scoreText, finding1, finding2, finding3;
    private MaterialCardView scoreTag;
    private TextView detectionContextInfo;
    private TextView detectionDescription, detectionSymptoms, detectionCure, detectionAccuracy;
    private TextView confidenceWarningText;
    private TextView badgeNumber;
    private TextView recommendation1, recommendation2, recommendation3;
    private ImageView detectionImage;
    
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

        Intent intent = getIntent();
        if (intent != null) {
            // Set image with proper error handling
            String imageUriStr = intent.getStringExtra("imageUri");
            if (imageUriStr != null && !imageUriStr.isEmpty()) {
                loadImageFromUri(imageUriStr);
            } else {
                // Set default image if no URI provided
                detectionImage.setImageResource(R.mipmap.ic_logo);
            }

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
            ScanSummary summary = ScanSummary.of(title, description, accuracy);
            boolean fruitScan = "Fruit".equals(summary.scanType);
            boolean leafScan = "Leaf".equals(summary.scanType);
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
            accuracyText.append("\nDetection Accuracy: ").append(acc != null ? acc : "N/A");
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
    }
    
    private void colorScoreTag(ScanResultReader.Kind kind) {
        if (scoreTag == null) return;
        int colorRes;
        switch (kind) {
            case DISEASE:
                colorRes = R.color.tomato_red;
                break;
            case DISORDER:
                colorRes = R.color.warm_orange;
                break;
            case HEALTHY:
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
