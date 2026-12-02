package com.android.tomatoapp.detection.leaf;

import com.android.tomatoapp.detection.DetectionThresholds;

import java.util.Locale;

/**
 * Leaf-model gate. Six classes. A clear top class is shown even below 0.80, with a short warning.
 * A close pair below 0.80 stays "Result Unclear".
 * "nottomato" and "non-tomato" both mean the photo is not a tomato leaf.
 * There is no ripeness line on a leaf result.
 */
public final class LeafDecision {

    public static final float MIN_CONFIDENCE = DetectionThresholds.CONFIDENCE_THRESHOLD;
    public static final float WORDING_MARGIN = DetectionThresholds.WORDING_MARGIN;
    public static final int CLASS_COUNT = 6;

    private LeafDecision() { }

    public static Result decide(String[] labels, float[] probabilities) {
        if (labels == null || probabilities == null
                || labels.length != CLASS_COUNT || probabilities.length != CLASS_COUNT) {
            return Result.failed("Leaf model output size does not match 6 labels.");
        }
        int first = 0;
        int second = 1;
        for (int i = 1; i < probabilities.length; i++) {
            if (probabilities[i] > probabilities[first]) {
                second = first;
                first = i;
            } else if (i != first && probabilities[i] > probabilities[second]) {
                second = i;
            }
        }
        String rawTop = labels[first] == null ? "" : labels[first];
        String rawSecond = labels[second] == null ? "" : labels[second];
        String topLabel = LeafLabels.pretty(rawTop);
        String secondLabel = LeafLabels.pretty(rawSecond);
        float top = probabilities[first];
        float next = probabilities[second];
        if (isNotTomato(rawTop)) {
            return Result.rejected("NOT_TOMATO", "Not a Tomato Leaf",
                    "Not a tomato leaf. Frame one leaf.",
                    topLabel, secondLabel, top, next);
        }
        float lead = top - next;
        if (top < MIN_CONFIDENCE && lead < WORDING_MARGIN) {
            String reason = String.format(Locale.US, "Unsure: %s (%.0f%%) or %s (%.0f%%).",
                    topLabel, top * 100f, secondLabel, next * 100f);
            return Result.rejected("AMBIGUOUS", "Result Unclear", reason,
                    topLabel, secondLabel, top, next);
        }
        String lookupKey = LeafLabels.lookupKey(rawTop);
        if (lookupKey == null) {
            return Result.failed("Unrecognized leaf label: " + topLabel);
        }
        boolean healthy = "Healthy Tomato Leaf".equals(lookupKey);
        String type = healthy ? "HEALTHY" : "DISEASE";
        String notificationTitle = healthy
                ? "Healthy Tomato Leaf"
                : "Possible " + shortName(lookupKey) + " (infectious)";
        String notificationMessage = healthy
                ? "This tomato leaf looks healthy."
                : shortName(lookupKey) + " was detected on a leaf.";
        String warning = "";
        if (top < MIN_CONFIDENCE) {
            warning = String.format(Locale.US,
                    "%s (%.0f%%) did not reach 80%%. The model is not confident enough.",
                    topLabel, top * 100f);
            notificationMessage = notificationMessage + " " + warning;
        }
        return Result.accepted(topLabel, lookupKey, type, notificationTitle, notificationMessage,
                topLabel, secondLabel, top, next, warning);
    }

    /** True for nottomato, non-tomato, and non tomato. */
    static boolean isNotTomato(String raw) {
        if (raw == null) return false;
        String compact = raw.toLowerCase(Locale.ROOT)
                .replace("_", "")
                .replace("-", "")
                .replace(" ", "");
        return "nottomato".equals(compact) || "nontomato".equals(compact);
    }

    private static String shortName(String diseaseKey) {
        int paren = diseaseKey.indexOf(" (");
        return paren > 0 ? diseaseKey.substring(0, paren) : diseaseKey;
    }

    public static final class Result {
        public final boolean accepted;
        public final String status;
        public final String statusTitle;
        public final String rejectionReason;
        public final String title;
        public final String lookupKey;
        public final String conditionType;
        public final String notificationTitle;
        public final String notificationMessage;
        public final String topLabel;
        public final String secondLabel;
        public final float topProbability;
        public final float secondProbability;

        private Result(boolean accepted, String status, String statusTitle, String rejectionReason,
                       String title, String lookupKey, String conditionType, String notificationTitle,
                       String notificationMessage, String topLabel, String secondLabel,
                       float topProbability, float secondProbability) {
            this.accepted = accepted;
            this.status = status;
            this.statusTitle = statusTitle;
            this.rejectionReason = rejectionReason;
            this.title = title;
            this.lookupKey = lookupKey;
            this.conditionType = conditionType;
            this.notificationTitle = notificationTitle;
            this.notificationMessage = notificationMessage;
            this.topLabel = topLabel;
            this.secondLabel = secondLabel;
            this.topProbability = topProbability;
            this.secondProbability = secondProbability;
        }

        static Result accepted(String title, String lookupKey, String conditionType,
                               String notificationTitle, String notificationMessage,
                               String topLabel, String secondLabel, float top, float next,
                               String warning) {
            boolean low = warning != null && !warning.isEmpty();
            return new Result(true,
                    low ? "LOW_CONFIDENCE" : "ACCEPTED",
                    low ? "Not Confident Enough" : "Result Confirmed",
                    low ? warning : "",
                    title, lookupKey, conditionType, notificationTitle, notificationMessage,
                    topLabel, secondLabel, top, next);
        }

        static Result rejected(String status, String statusTitle, String reason,
                               String topLabel, String secondLabel, float top, float next) {
            return new Result(false, status, statusTitle, reason,
                    "", "", "", "", "", topLabel, secondLabel, top, next);
        }

        static Result failed(String reason) {
            return new Result(false, "FAILED", "Scan Failed", reason,
                    "", "", "", "", "", "", "", 0f, 0f);
        }
    }
}
