package com.android.tomatoapp.detection.pest;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import com.android.tomatoapp.detection.DetectionThresholds;
import com.android.tomatoapp.detection.ScanRun;
import com.android.tomatoapp.detection.yolo.YoloRunner;

import java.util.Collections;

/** Runs the pest YOLO model on one upright photo. Call {@link #analyze} off the main thread. */
public final class PestScanRunner {

    private static final String TAG = "PestScanRunner";

    private final YoloRunner pest = new YoloRunner("pest",
            "pestdetection_model.tflite", "pestdetection_labels.txt", DetectionThresholds.PEST);

    public synchronized ScanRun analyze(Context context, Bitmap upright) {
        if (upright == null) {
            return ScanRun.error("Failed to decode image. Please ensure the image is valid.");
        }
        try {
            YoloRunner.Result result = pest.detect(context, upright);
            return ScanRun.of(PestAnalyzer.analyze(result.detections),
                    Collections.singletonList(result));
        } catch (Exception e) {
            Log.e(TAG, "Pest detection failed", e);
            return ScanRun.error(ScanRun.errorMessage("pest", e));
        }
    }

    public synchronized void close() {
        pest.close();
    }
}
