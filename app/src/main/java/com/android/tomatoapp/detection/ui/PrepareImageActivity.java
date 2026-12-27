package com.android.tomatoapp.detection.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.android.tomatoapp.R;
import com.android.tomatoapp.detection.yolo.UprightImageLoader;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lets the user frame the photo before it is scanned: crop, pick a ratio, rotate or reset.
 *
 * <p>"Confirm and scan" writes the cropped area as a new upright JPEG and returns it, so the
 * detector, the saved history entry and the results screen all use the same picture and the
 * boxes line up. "Use original image" returns the photo untouched (no re-encode). Closing the
 * screen returns RESULT_CANCELED so the caller can go back to the camera or gallery.
 */
public class PrepareImageActivity extends AppCompatActivity {

    private static final String TAG = "PrepareImage";

    public static final String EXTRA_IMAGE_URI = "prepare_image_uri";
    /** "FRUITS", "LEAVES" or "PEST": picks the tip text. */
    public static final String EXTRA_SCAN_TYPE = "prepare_scan_type";
    /** Result: the URI to scan (the cropped file, or the original). */
    public static final String EXTRA_RESULT_URI = "prepare_result_uri";
    /** Result: true when a new cropped file was written. */
    public static final String EXTRA_RESULT_CROPPED = "prepare_result_cropped";

    /** Longest side the full-resolution crop is cut from. Plenty for a 640 px model input. */
    private static final int FULL_MIN_LONG_SIDE = 2560;
    private static final int PREVIEW_MIN_LONG_SIDE = 1280;
    private static final int JPEG_QUALITY = 95;
    /** A frame within this share of every edge counts as "the whole photo". */
    private static final float FULL_TOLERANCE = 0.004f;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    private CropOverlayView cropView;
    private TextView txtCropInfo;
    private ProgressBar progress;
    private MaterialButton btnConfirm;
    private MaterialButton btnUseOriginal;
    private TextView chipFree;
    private TextView chipSquare;
    private TextView chipFourThree;

    private Uri imageUri;
    /** Upright size of the full photo, before any rotation. */
    private int fullWidth;
    private int fullHeight;
    private boolean busy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_prepare_image);

        String uriText = getIntent().getStringExtra(EXTRA_IMAGE_URI);
        if (uriText == null || uriText.isEmpty()) {
            finishCanceled();
            return;
        }
        imageUri = Uri.parse(uriText);

        cropView = findViewById(R.id.cropView);
        txtCropInfo = findViewById(R.id.txtCropInfo);
        progress = findViewById(R.id.prepareProgress);
        btnConfirm = findViewById(R.id.btnConfirmScan);
        btnUseOriginal = findViewById(R.id.btnUseOriginal);
        chipFree = findViewById(R.id.chipFree);
        chipSquare = findViewById(R.id.chipSquare);
        chipFourThree = findViewById(R.id.chipFourThree);

        ((TextView) findViewById(R.id.txtPrepareTip))
                .setText(tipFor(getIntent().getStringExtra(EXTRA_SCAN_TYPE)));

        findViewById(R.id.btnPrepareClose).setOnClickListener(v -> finishCanceled());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!busy) finishCanceled();
            }
        });

        chipFree.setOnClickListener(v -> selectRatio(0));
        chipSquare.setOnClickListener(v -> selectRatio(1));
        chipFourThree.setOnClickListener(v -> selectRatio(2));
        findViewById(R.id.btnRotate).setOnClickListener(v -> {
            if (!busy) cropView.rotateClockwise();
        });
        findViewById(R.id.btnReset).setOnClickListener(v -> {
            if (busy) return;
            cropView.reset();
            updateChips();
        });
        btnConfirm.setOnClickListener(v -> confirmCrop());
        btnUseOriginal.setOnClickListener(v -> finishWith(imageUri, false));

        cropView.setListener(this::updateCropInfo);
        updateChips();
        loadPreview();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        worker.shutdownNow();
    }

    private static String tipFor(String scanType) {
        if ("PEST".equals(scanType)) {
            return "Crop close around the insects so small pests stay clear.";
        }
        if ("LEAVES".equals(scanType)) {
            return "Keep one or two whole leaves inside the frame, not just a single spot.";
        }
        return "Keep whole tomatoes inside the frame. Don't crop into a single fruit.";
    }

    // ------------------------------------------------------------------ loading

    private void loadPreview() {
        setBusy(true);
        worker.execute(() -> {
            Bitmap preview = null;
            int[] size = null;
            try {
                size = UprightImageLoader.readUprightSize(this, imageUri);
                preview = UprightImageLoader.decode(this, imageUri, PREVIEW_MIN_LONG_SIDE);
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                Log.e(TAG, "Could not load the photo", e);
            }
            final Bitmap result = preview;
            final int[] fullSize = size;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (result == null || fullSize == null) {
                    Toast.makeText(this, "Could not open the photo. Please try again.",
                            Toast.LENGTH_SHORT).show();
                    finishCanceled();
                    return;
                }
                fullWidth = fullSize[0];
                fullHeight = fullSize[1];
                cropView.setImage(result);
                setBusy(false);
                updateCropInfo();
            });
        });
    }

    // ------------------------------------------------------------------ ratio chips and info

    private void selectRatio(int mode) {
        if (busy || !cropView.hasImage()) return;
        cropView.setAspectMode(mode);
        updateChips();
    }

    private void updateChips() {
        int mode = cropView.getAspectMode();
        chipFree.setSelected(mode == 0);
        chipSquare.setSelected(mode == 1);
        chipFourThree.setSelected(mode == 2);
    }

    /** Full-resolution size of the photo after the rotation chosen so far. */
    private int[] rotatedFullSize() {
        boolean swapped = cropView.getRotation90() % 180 != 0;
        return swapped ? new int[] {fullHeight, fullWidth} : new int[] {fullWidth, fullHeight};
    }

    private void updateCropInfo() {
        if (!cropView.hasImage() || fullWidth <= 0) return;
        int[] full = rotatedFullSize();
        int[] px = CropMath.sizePx(cropView.getNormalizedCrop(), full[0], full[1]);
        boolean good = CropMath.hasGoodDetail(px[0], px[1]);
        txtCropInfo.setVisibility(View.VISIBLE);
        txtCropInfo.setTextColor(ContextCompat.getColor(this,
                good ? R.color.prepare_good : R.color.prepare_warn));
        txtCropInfo.setText(good
                ? "Good detail · " + px[0] + " × " + px[1] + " px"
                : "Small area (" + px[0] + " × " + px[1] + " px). Move closer and retake if you can.");
    }

    private void setBusy(boolean value) {
        busy = value;
        progress.setVisibility(value ? View.VISIBLE : View.GONE);
        btnConfirm.setEnabled(!value);
        btnUseOriginal.setEnabled(!value);
    }

    // ------------------------------------------------------------------ result

    private void confirmCrop() {
        if (busy || !cropView.hasImage()) return;
        final float[] normalized = cropView.getNormalizedCrop();
        final int rotation = cropView.getRotation90();

        // Nothing changed: hand back the original file and skip the re-encode.
        if (rotation == 0 && CropMath.isFullImage(normalized, FULL_TOLERANCE)) {
            finishWith(imageUri, false);
            return;
        }

        setBusy(true);
        worker.execute(() -> {
            Uri written = null;
            try {
                written = writeCrop(normalized, rotation);
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                Log.e(TAG, "Could not write the cropped photo", e);
            }
            final Uri result = written;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (result == null) {
                    setBusy(false);
                    Toast.makeText(this, "Could not crop the photo. Try again, or use the original.",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                finishWith(result, true);
            });
        });
    }

    /** Cuts the chosen area from the full-resolution upright photo and saves it as a JPEG. */
    private Uri writeCrop(float[] normalized, int rotation) throws IOException {
        Bitmap full;
        try {
            full = UprightImageLoader.decode(this, imageUri, FULL_MIN_LONG_SIDE);
        } catch (OutOfMemoryError e) {
            full = UprightImageLoader.decode(this, imageUri, PREVIEW_MIN_LONG_SIDE);
        }
        if (full == null) throw new IOException("Could not decode the photo");

        Bitmap turned = full;
        if (rotation != 0) {
            Matrix matrix = new Matrix();
            matrix.postRotate(rotation);
            turned = Bitmap.createBitmap(full, 0, 0, full.getWidth(), full.getHeight(), matrix, true);
            if (turned != full) full.recycle();
        }

        int[] box = CropMath.boxPx(normalized, turned.getWidth(), turned.getHeight());
        Bitmap cropped = Bitmap.createBitmap(turned, box[0], box[1], box[2], box[3]);
        if (cropped != turned) turned.recycle();

        File file = new File(getExternalFilesDir(null),
                "crop_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
                        .format(System.currentTimeMillis()) + ".jpg");
        try (FileOutputStream out = new FileOutputStream(file)) {
            if (!cropped.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                throw new IOException("JPEG compression failed");
            }
        } finally {
            cropped.recycle();
        }
        return FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
    }

    private void finishWith(Uri uri, boolean cropped) {
        Intent data = new Intent();
        data.putExtra(EXTRA_RESULT_URI, uri.toString());
        data.putExtra(EXTRA_RESULT_CROPPED, cropped);
        setResult(RESULT_OK, data);
        finish();
    }

    private void finishCanceled() {
        setResult(RESULT_CANCELED);
        finish();
    }
}
