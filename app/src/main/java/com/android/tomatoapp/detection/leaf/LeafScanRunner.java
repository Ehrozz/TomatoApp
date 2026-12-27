package com.android.tomatoapp.detection.leaf;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import com.android.tomatoapp.detection.DetectionThresholds;
import com.android.tomatoapp.detection.ScanRun;
import com.android.tomatoapp.detection.yolo.YoloRunner;

import java.util.Collections;

/**
 * Runs the leaf-disease YOLO model on one upright photo. One model replaces the old
 * gate + disease pair. Call {@link #analyze} off the main thread.
 */
public final class LeafScanRunner {

    private static final String TAG = "LeafScanRunner";

    private final YoloRunner leaf = new YoloRunner("leaf",
            "leafdisease_model.tflite", "leafdisease_labels.txt", DetectionThresholds.LEAF);

    public synchronized ScanRun analyze(Context context, Bitmap upright) {
        if (upright == null) {
            return ScanRun.error("Failed to decode image. Please ensure the image is valid.");
        }
        try {
            YoloRunner.Result result = leaf.detect(context, upright);
            return ScanRun.of(LeafAnalyzer.analyze(result.detections),
                    Collections.singletonList(result));
        } catch (Exception e) {
            Log.e(TAG, "Leaf detection failed", e);
            return ScanRun.error(ScanRun.errorMessage("leaf", e));
        }
    }

    public synchronized void close() {
        leaf.close();
    }
}
