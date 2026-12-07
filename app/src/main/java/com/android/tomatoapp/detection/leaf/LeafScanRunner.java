package com.android.tomatoapp.detection.leaf;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import com.android.tomatoapp.detection.fruit.PixelNorm;
import com.android.tomatoapp.detection.ml.ImagePrep;
import com.android.tomatoapp.detection.ml.TfliteImageModel;

import org.tensorflow.lite.Interpreter;

import java.util.Locale;

/**
 * Two leaf interpreters (gate then disease). The photo is cropped to a square without
 * stretching, prepared once at 224x224, then reused for both models. LEAF_NORM stays
 * RAW_255. That norm is confirmed from the training script, so the three-mode sweep stays off.
 * User-facing topPredictions is disease-only when that stage accepted; otherwise empty.
 */
public final class LeafScanRunner {

    private static final String TAG = "LeafScanRunner";
    public static final boolean TEMPORARY_NORM_SWEEP = false;
    public static final PixelNorm LEAF_NORM = PixelNorm.RAW_255;

    private static final String GATE_MODEL = "leafv1_model.tflite";
    private static final String GATE_LABELS = "leafv1_labels.txt";
    private static final String DISEASE_MODEL = "leafv2_model.tflite";
    private static final String DISEASE_LABELS = "leafv2_labels.txt";

    private Interpreter gateInterpreter;
    private Interpreter diseaseInterpreter;
    private String[] gateLabels = new String[0];
    private String[] diseaseLabels = new String[0];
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
            prepared = TfliteImageModel.prepare(gateInterpreter, square);

            float[] gateProbs = TfliteImageModel.inferAveraged(gateInterpreter, prepared, LEAF_NORM);
            if (gateProbs.length != gateLabels.length) {
                return Scan.error("Gate model output size does not match gate labels.");
            }

            boolean diseaseRan = false;
            float[] diseaseProbs = null;
            if (LeafDecision.shouldRunDiseaseModel(gateLabels, gateProbs)) {
                diseaseProbs = TfliteImageModel.inferAveraged(diseaseInterpreter, prepared, LEAF_NORM);
                if (diseaseProbs.length != diseaseLabels.length) {
                    return Scan.error("Disease model output size does not match disease labels.");
                }
                diseaseRan = true;
            }

            if (TEMPORARY_NORM_SWEEP) {
                TfliteImageModel.logNormSweep(TAG, "leaf-gate", gateInterpreter, prepared,
                        displayLabels(gateLabels));
                if (diseaseRan) {
                    TfliteImageModel.logNormSweep(TAG, "leaf-disease", diseaseInterpreter, prepared,
                            displayLabels(diseaseLabels));
                }
            }

            LeafDecision.Result decision = LeafDecision.decide(
                    gateLabels, gateProbs,
                    diseaseRan ? diseaseLabels : null,
                    diseaseRan ? diseaseProbs : null);

            String gateDist = TfliteImageModel.distribution(gateLabels, gateProbs);
            String diseaseDist = diseaseRan
                    ? TfliteImageModel.distribution(diseaseLabels, diseaseProbs)
                    : "";
            String leafProbs = diseaseRan
                    ? "gate:" + gateDist + "|disease:" + diseaseDist
                    : "gate:" + gateDist;

            // User-facing list: disease top 3 only when that stage accepted. Never gate classes.
            String topPredictions = "";
            if (diseaseRan && decision.accepted) {
                topPredictions = TfliteImageModel.formatTop3(
                        "Leaf", displayLabels(diseaseLabels), diseaseProbs);
            }

            String top1;
            String top1Prob;
            String top2;
            String top2Prob;
            if (diseaseRan) {
                String[] diseaseShown = displayLabels(diseaseLabels);
                top1 = TfliteImageModel.topLine(diseaseShown, diseaseProbs, 0);
                top1Prob = TfliteImageModel.topProb(diseaseProbs, 0);
                top2 = TfliteImageModel.topLine(diseaseShown, diseaseProbs, 1);
                top2Prob = TfliteImageModel.topProb(diseaseProbs, 1);
            } else {
                // Healthy / gate-stop: keep Scan top lines aligned with the unified decision.
                top1 = decision.topLabel;
                top1Prob = String.format(Locale.US, "%.4f", decision.topProbability);
                top2 = decision.secondLabel;
                top2Prob = String.format(Locale.US, "%.4f", decision.secondProbability);
            }

            return new Scan(decision, null, LEAF_NORM.name(),
                    top1, top1Prob, top2, top2Prob,
                    leafProbs,
                    topPredictions,
                    TfliteImageModel.topLine(gateLabels, gateProbs, 0),
                    TfliteImageModel.topProb(gateProbs, 0),
                    gateDist,
                    diseaseRan,
                    diseaseRan ? TfliteImageModel.topLine(diseaseLabels, diseaseProbs, 0) : "",
                    diseaseRan ? TfliteImageModel.topProb(diseaseProbs, 0) : "",
                    diseaseDist);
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
        if (gateInterpreter != null) {
            gateInterpreter.close();
            gateInterpreter = null;
        }
        if (diseaseInterpreter != null) {
            diseaseInterpreter.close();
            diseaseInterpreter = null;
        }
        loaded = false;
    }

    private void ensureLoaded(Context context) throws Exception {
        if (loaded) return;
        gateLabels = TfliteImageModel.loadLabels(context, GATE_LABELS,
                "Gate label file " + GATE_LABELS);
        gateInterpreter = TfliteImageModel.openInterpreter(
                TfliteImageModel.loadModel(context, GATE_MODEL, "Gate model file " + GATE_MODEL));
        try {
            TfliteImageModel.checkOutput(gateInterpreter, gateLabels, "Gate model");
        } catch (IllegalStateException e) {
            gateInterpreter.close();
            gateInterpreter = null;
            throw e;
        }

        diseaseLabels = TfliteImageModel.loadLabels(context, DISEASE_LABELS,
                "Disease label file " + DISEASE_LABELS);
        diseaseInterpreter = TfliteImageModel.openInterpreter(
                TfliteImageModel.loadModel(context, DISEASE_MODEL, "Disease model file " + DISEASE_MODEL));
        try {
            TfliteImageModel.checkOutput(diseaseInterpreter, diseaseLabels, "Disease model");
        } catch (IllegalStateException e) {
            diseaseInterpreter.close();
            diseaseInterpreter = null;
            if (gateInterpreter != null) {
                gateInterpreter.close();
                gateInterpreter = null;
            }
            throw e;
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
        public final String gateTop1;
        public final String gateTop1Prob;
        public final String gateProbs;
        public final boolean diseaseModelRan;
        public final String diseaseTop1;
        public final String diseaseTop1Prob;
        public final String diseaseProbs;

        Scan(LeafDecision.Result decision, String error, String norm,
             String top1, String top1Prob, String top2, String top2Prob,
             String probs, String topPredictions,
             String gateTop1, String gateTop1Prob, String gateProbs,
             boolean diseaseModelRan,
             String diseaseTop1, String diseaseTop1Prob, String diseaseProbs) {
            this.decision = decision;
            this.error = error;
            this.norm = norm;
            this.top1 = top1;
            this.top1Prob = top1Prob;
            this.top2 = top2;
            this.top2Prob = top2Prob;
            this.probs = probs;
            this.topPredictions = topPredictions;
            this.gateTop1 = gateTop1;
            this.gateTop1Prob = gateTop1Prob;
            this.gateProbs = gateProbs;
            this.diseaseModelRan = diseaseModelRan;
            this.diseaseTop1 = diseaseTop1;
            this.diseaseTop1Prob = diseaseTop1Prob;
            this.diseaseProbs = diseaseProbs;
        }

        static Scan error(String message) {
            return new Scan(null, message, "", "", "", "", "", "", "",
                    "", "", "", false, "", "", "");
        }
    }
}
