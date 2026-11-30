package com.android.tomatoapp.detection.leaf;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import com.android.tomatoapp.detection.fruit.PixelNorm;
import com.android.tomatoapp.detection.ml.ImagePrep;
import com.android.tomatoapp.detection.ml.TfliteImageModel;

import org.tensorflow.lite.Interpreter;

/**
 * One leaf interpreter. The photo is cropped to a square without stretching, then scaled to the model input.
 * LEAF_NORM stays RAW_255. That norm is confirmed from the training script, so the three-mode sweep stays off.
 */
public final class LeafScanRunner {

    private static final String TAG = "LeafScanRunner";
    public static final boolean TEMPORARY_NORM_SWEEP = false;
    public static final PixelNorm LEAF_NORM = PixelNorm.RAW_255;

    private static final String MODEL = "leaf_model.tflite";
    private static final String LABELS = "leaf_labels.txt";

    private Interpreter interpreter;
    private String[] labels = new String[0];
    private boolean loaded;

    public synchronized Scan analyze(Context context, Bitmap bitmap) {
        if (bitmap == null) {
            return Scan.error("Failed to decode image. Please ensure the image is valid.");
        }
        Bitmap square = null;
        TfliteImageModel.Prepared prepared = null;
        try {
            ensureLoaded(context);
            square = ImagePrep.squareCrop(bitmap, null, 0f);
            prepared = TfliteImageModel.prepare(interpreter, square);
            float[] probs = TfliteImageModel.inferAveraged(interpreter, prepared, LEAF_NORM);
            if (probs.length != LeafDecision.CLASS_COUNT || labels.length != LeafDecision.CLASS_COUNT) {
                return Scan.error("Leaf model output size does not match 6 labels.");
            }
            String[] shown = displayLabels(labels);
            if (TEMPORARY_NORM_SWEEP) {
                TfliteImageModel.logNormSweep(TAG, "leaf", interpreter, prepared, shown);
            }
            LeafDecision.Result decision = LeafDecision.decide(labels, probs);
            return new Scan(decision, null, LEAF_NORM.name(),
                    TfliteImageModel.topLine(shown, probs, 0),
                    TfliteImageModel.topProb(probs, 0),
                    TfliteImageModel.topLine(shown, probs, 1),
                    TfliteImageModel.topProb(probs, 1),
                    TfliteImageModel.distribution(shown, probs),
                    TfliteImageModel.formatTop3("Leaf", shown, probs));
        } catch (Exception e) {
            String message = e.getMessage() == null ? "Failed to run leaf detection." : e.getMessage();
            Log.e(TAG, message, e);
            if (message.contains("not found in assets") || message.contains("output size")) {
                return Scan.error(message);
            }
            return Scan.error("Failed to run leaf detection: " + message);
        } finally {
            if (prepared != null) prepared.recycle();
            if (square != null && square != bitmap && !square.isRecycled()) square.recycle();
        }
    }

    public synchronized void close() {
        if (interpreter != null) {
            interpreter.close();
            interpreter = null;
        }
        loaded = false;
    }

    private void ensureLoaded(Context context) throws Exception {
        if (loaded) return;
        labels = TfliteImageModel.loadLabels(context, LABELS, "Leaf label file " + LABELS);
        interpreter = TfliteImageModel.openInterpreter(
                TfliteImageModel.loadModel(context, MODEL, "Leaf model file " + MODEL));
        int classes = TfliteImageModel.outputClasses(interpreter);
        if (classes != LeafDecision.CLASS_COUNT || labels.length != LeafDecision.CLASS_COUNT) {
            interpreter.close();
            interpreter = null;
            String message = "Leaf model output size " + classes
                    + " does not match 6 labels (" + labels.length + " loaded).";
            Log.e(TAG, message);
            throw new IllegalStateException(message);
        }
        loaded = true;
    }

    /** Pretty names in label order. Raw labels stay on the model and the size check. */
    private static String[] displayLabels(String[] raw) {
        String[] shown = new String[raw.length];
        for (int i = 0; i < raw.length; i++) {
            shown[i] = LeafLabels.pretty(raw[i]);
        }
        return shown;
    }

    public static final class Scan {
        public final LeafDecision.Result decision;
        public final String error;
        public final String norm;
        public final String top1;
        public final String top1Prob;
        public final String top2;
        public final String top2Prob;
        public final String probs;
        public final String topPredictions;

        Scan(LeafDecision.Result decision, String error, String norm,
             String top1, String top1Prob, String top2, String top2Prob,
             String probs, String topPredictions) {
            this.decision = decision;
            this.error = error;
            this.norm = norm;
            this.top1 = top1;
            this.top1Prob = top1Prob;
            this.top2 = top2;
            this.top2Prob = top2Prob;
            this.probs = probs;
            this.topPredictions = topPredictions;
        }

        static Scan error(String message) {
            return new Scan(null, message, "", "", "", "", "", "", "");
        }
    }
}
