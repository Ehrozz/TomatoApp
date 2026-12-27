package com.android.tomatoapp.detection.fruit;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import com.android.tomatoapp.detection.DetectionThresholds;
import com.android.tomatoapp.detection.ScanRun;
import com.android.tomatoapp.detection.yolo.YoloRunner;

import java.util.ArrayList;
import java.util.List;

/**
 * Runs the ripeness and fruit-condition YOLO models on one upright photo and combines them
 * with {@link FruitAnalyzer}. Call {@link #analyze} off the main thread.
 */
public final class FruitScanRunner {

    private static final String TAG = "FruitScanRunner";

    private final YoloRunner ripeness = new YoloRunner("ripeness",
            "fruitripeness_model.tflite", "fruitripeness_labels.txt", DetectionThresholds.RIPENESS);
    private final YoloRunner condition = new YoloRunner("condition",
            "fruitcondition_model.tflite", "fruitcondition_labels.txt", DetectionThresholds.CONDITION);

    public synchronized ScanRun analyze(Context context, Bitmap upright) {
        if (upright == null) {
            return ScanRun.error("Failed to decode image. Please ensure the image is valid.");
        }
        try {
            YoloRunner.Result ripe = ripeness.detect(context, upright);
            YoloRunner.Result cond = condition.detect(context, upright);
            List<YoloRunner.Result> results = new ArrayList<>();
            results.add(ripe);
            results.add(cond);
            FruitAnalyzer.Analysis analysis = FruitAnalyzer.analyze(ripe.detections, cond.detections);
            return ScanRun.of(analysis.report, results);
        } catch (Exception e) {
            Log.e(TAG, "Fruit detection failed", e);
            return ScanRun.error(ScanRun.errorMessage("fruit", e));
        }
    }

    public synchronized void close() {
        ripeness.close();
        condition.close();
    }
}
