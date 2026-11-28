package com.android.tomatoapp.detection.fruit;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import com.android.tomatoapp.detection.ml.TfliteImageModel;

import org.tensorflow.lite.Interpreter;

import java.io.IOException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Loads the ripeness and condition interpreters and runs them side by side.
 * Each interpreter stays on its own thread. Leaf and pest models are not loaded here.
 */
public final class FruitScanRunner {

    private static final String TAG = "FruitScanRunner";

    /**
     * Off for fruit: ripeness and condition stay on {@link PixelNorm#RAW_255}.
     * The sweep helper remains; leaf still runs its own sweep.
     */
    public static final boolean TEMPORARY_NORM_SWEEP = false;

    /** Default matches the previous fruit model: float pixels in 0–255. */
    public static final PixelNorm RIPENESS_NORM = PixelNorm.RAW_255;
    public static final PixelNorm CONDITION_NORM = PixelNorm.RAW_255;

    private static final String RIPENESS_MODEL = "ripeness_model.tflite";
    private static final String CONDITION_MODEL = "fruit_condition_model.tflite";
    private static final String RIPENESS_LABELS = "ripeness_labels.txt";
    private static final String CONDITION_LABELS = "fruit_condition_labels.txt";

    private final ExecutorService pool = Executors.newFixedThreadPool(2, runnable -> {
        Thread thread = new Thread(runnable, "fruit-model");
        thread.setDaemon(true);
        return thread;
    });

    private Interpreter ripenessInterpreter;
    private Interpreter conditionInterpreter;
    private String[] ripenessLabels = new String[0];
    private String[] conditionLabels = new String[0];
    private boolean loaded;

    public synchronized Scan analyze(Context context, Bitmap bitmap) {
        if (bitmap == null) {
            return Scan.error("Failed to decode image. Please ensure the image is valid.");
        }
        try {
            ensureLoaded(context);
        } catch (Exception e) {
            String message = e.getMessage() == null ? "Failed to load fruit models." : e.getMessage();
            Log.e(TAG, message, e);
            if (!message.contains("not found in assets") && !message.contains("output size")) {
                message = "Failed to load fruit models: " + message;
            }
            return Scan.error(message);
        }

        TfliteImageModel.Prepared ripeImage = TfliteImageModel.prepare(ripenessInterpreter, bitmap);
        TfliteImageModel.Prepared condImage = TfliteImageModel.prepare(conditionInterpreter, bitmap);
        try {
            Future<float[]> ripeFuture = pool.submit(() ->
                    TfliteImageModel.inferAveraged(ripenessInterpreter, ripeImage, RIPENESS_NORM));
            Future<float[]> condFuture = pool.submit(() ->
                    TfliteImageModel.inferAveraged(conditionInterpreter, condImage, CONDITION_NORM));
            float[] ripeProbs = ripeFuture.get();
            float[] condProbs = condFuture.get();

            if (ripeProbs.length != ripenessLabels.length || condProbs.length != conditionLabels.length) {
                String message = "Model output size does not match the loaded labels.";
                Log.e(TAG, message);
                return Scan.error(message);
            }

            // TEMPORARY: one image, three normalization modes, top-3 only. Does not change the result.
            String[] ripeShown = displayLabels(ripenessLabels);
            String[] condShown = displayLabels(conditionLabels);
            if (TEMPORARY_NORM_SWEEP) {
                TfliteImageModel.logNormSweep(TAG, "ripeness", ripenessInterpreter, ripeImage, ripeShown);
                TfliteImageModel.logNormSweep(TAG, "condition", conditionInterpreter, condImage, condShown);
            }

            FruitFusionEngine.Result fusion = FruitFusionEngine.fuse(
                    ripenessLabels, ripeProbs, conditionLabels, condProbs);
            return new Scan(fusion, null,
                    RIPENESS_NORM.name(), CONDITION_NORM.name(),
                    TfliteImageModel.topLine(ripeShown, ripeProbs, 0),
                    TfliteImageModel.topProb(ripeProbs, 0),
                    TfliteImageModel.topLine(ripeShown, ripeProbs, 1),
                    TfliteImageModel.topProb(ripeProbs, 1),
                    TfliteImageModel.distribution(ripeShown, ripeProbs),
                    TfliteImageModel.topLine(condShown, condProbs, 0),
                    TfliteImageModel.topProb(condProbs, 0),
                    TfliteImageModel.topLine(condShown, condProbs, 1),
                    TfliteImageModel.topProb(condProbs, 1),
                    TfliteImageModel.distribution(condShown, condProbs),
                    TfliteImageModel.formatTop3("Ripeness", ripeShown, ripeProbs)
                            + "\n\n" + TfliteImageModel.formatTop3("Condition", condShown, condProbs));
        } catch (ExecutionException e) {
            Log.e(TAG, "Fruit inference failed", e.getCause() == null ? e : e.getCause());
            String message = e.getCause() == null ? e.getMessage() : e.getCause().getMessage();
            return Scan.error("Failed to run fruit detection: " + message);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Scan.error("Fruit detection was interrupted.");
        } finally {
            ripeImage.recycle();
            condImage.recycle();
        }
    }

    public synchronized void close() {
        if (ripenessInterpreter != null) {
            ripenessInterpreter.close();
            ripenessInterpreter = null;
        }
        if (conditionInterpreter != null) {
            conditionInterpreter.close();
            conditionInterpreter = null;
        }
        loaded = false;
        pool.shutdownNow();
    }

    /** Copy used for Top Predictions and the CSV log. Model loading still uses the raw labels. */
    private static String[] displayLabels(String[] raw) {
        String[] shown = new String[raw.length];
        for (int i = 0; i < raw.length; i++) {
            shown[i] = displayLabel(raw[i]);
        }
        return shown;
    }

    private static String displayLabel(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        if ("nottomato".equals(trimmed) || "non-tomato".equals(trimmed) || "non tomato".equals(trimmed)) {
            return "Not a Tomato";
        }
        return raw;
    }

    private void ensureLoaded(Context context) throws IOException {
        if (loaded) return;
        ripenessLabels = TfliteImageModel.loadLabels(context, RIPENESS_LABELS,
                "Ripeness label file " + RIPENESS_LABELS);
        conditionLabels = TfliteImageModel.loadLabels(context, CONDITION_LABELS,
                "Condition label file " + CONDITION_LABELS);
        ripenessInterpreter = TfliteImageModel.openInterpreter(
                TfliteImageModel.loadModel(context, RIPENESS_MODEL, "Ripeness model file " + RIPENESS_MODEL));
        conditionInterpreter = TfliteImageModel.openInterpreter(
                TfliteImageModel.loadModel(context, CONDITION_MODEL, "Condition model file " + CONDITION_MODEL));
        TfliteImageModel.checkOutput(ripenessInterpreter, ripenessLabels, RIPENESS_MODEL);
        TfliteImageModel.checkOutput(conditionInterpreter, conditionLabels, CONDITION_MODEL);
        loaded = true;
    }

    public static final class Scan {
        public final FruitFusionEngine.Result fusion;
        public final String error;
        public final String ripenessNorm;
        public final String conditionNorm;
        public final String ripenessTop1;
        public final String ripenessTop1Prob;
        public final String ripenessTop2;
        public final String ripenessTop2Prob;
        public final String ripenessProbs;
        public final String conditionTop1;
        public final String conditionTop1Prob;
        public final String conditionTop2;
        public final String conditionTop2Prob;
        public final String conditionProbs;
        public final String topPredictions;

        Scan(FruitFusionEngine.Result fusion, String error,
             String ripenessNorm, String conditionNorm,
             String ripenessTop1, String ripenessTop1Prob, String ripenessTop2, String ripenessTop2Prob,
             String ripenessProbs,
             String conditionTop1, String conditionTop1Prob, String conditionTop2, String conditionTop2Prob,
             String conditionProbs, String topPredictions) {
            this.fusion = fusion;
            this.error = error;
            this.ripenessNorm = ripenessNorm;
            this.conditionNorm = conditionNorm;
            this.ripenessTop1 = ripenessTop1;
            this.ripenessTop1Prob = ripenessTop1Prob;
            this.ripenessTop2 = ripenessTop2;
            this.ripenessTop2Prob = ripenessTop2Prob;
            this.ripenessProbs = ripenessProbs;
            this.conditionTop1 = conditionTop1;
            this.conditionTop1Prob = conditionTop1Prob;
            this.conditionTop2 = conditionTop2;
            this.conditionTop2Prob = conditionTop2Prob;
            this.conditionProbs = conditionProbs;
            this.topPredictions = topPredictions;
        }

        static Scan error(String message) {
            return new Scan(null, message, "", "", "", "", "", "", "", "", "", "", "", "", "");
        }
    }
}
