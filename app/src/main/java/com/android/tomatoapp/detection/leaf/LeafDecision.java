package com.android.tomatoapp.detection.leaf;

import com.android.tomatoapp.detection.DetectionThresholds;

import java.util.Locale;

/**
 * Two-stage leaf gate. Gate classes are disease / healthy / non_tomato; disease
 * classes are the four Tomato___* names from the disease model.
 * Acceptance (each stage, separately): top &gt;= 0.80 accepted; top &lt; 0.80 with
 * lead &gt;= 0.15 accepted with a low-confidence warning; top &lt; 0.80 with lead
 * &lt; 0.15 is "Result Unclear". Healthy from the gate is stricter: only top &gt;= 0.80
 * is accepted. There is no ripeness line on a leaf result.
 * User-facing title is always a single unified label (never the gate class "disease").
 */
public final class LeafDecision {

    public static final float MIN_CONFIDENCE = DetectionThresholds.CONFIDENCE_THRESHOLD;
    public static final float WORDING_MARGIN = DetectionThresholds.WORDING_MARGIN;

    private LeafDecision() { }

    /**
     * Combined gate + disease decision. Pass null disease arrays when the gate
     * stopped the scan before the disease model ran.
     */
    public static Result decide(String[] gateLabels, float[] gateProbs,
                                String[] diseaseLabels, float[] diseaseProbs) {
        if (gateLabels == null || gateProbs == null
                || gateLabels.length == 0 || gateLabels.length != gateProbs.length) {
            return Result.failed("Gate model output size does not match gate labels.");
        }
        int[] gateRank = topTwo(gateProbs);
        int first = gateRank[0];
        int second = gateRank[1];
        String rawTop = gateLabels[first] == null ? "" : gateLabels[first];
        String rawSecond = gateLabels[second] == null ? "" : gateLabels[second];
        String topLabel = LeafLabels.pretty(rawTop);
        String secondLabel = LeafLabels.pretty(rawSecond);
        float top = gateProbs[first];
        float next = gateProbs[second];

        if (isNotTomato(rawTop)) {
            return Result.rejected("NOT_TOMATO", "Not a Tomato Leaf",
                    "Not a tomato leaf. Frame one leaf.",
                    topLabel, secondLabel, top, next);
        }

        if (isHealthy(rawTop)) {
            if (top >= MIN_CONFIDENCE) {
                return acceptHealthy(top, next, secondLabel);
            }
            String reason = String.format(Locale.US, "Unsure: %s (%.0f%%) or %s (%.0f%%).",
                    topLabel, top * 100f, secondLabel, next * 100f);
            return Result.rejected("AMBIGUOUS", "Result Unclear", reason,
                    topLabel, secondLabel, top, next);
        }

        if (!isDisease(rawTop)) {
            return Result.failed("Unrecognized leaf label: " + topLabel);
        }

        float gateLead = top - next;
        if (top < MIN_CONFIDENCE && gateLead < WORDING_MARGIN) {
            // Retake dialog keeps this wording; title stays empty (never "Disease").
            String reason = String.format(Locale.US, "Unsure: %s (%.0f%%) or %s (%.0f%%).",
                    topLabel, top * 100f, secondLabel, next * 100f);
            return Result.rejected("AMBIGUOUS", "Result Unclear", reason,
                    topLabel, secondLabel, top, next);
        }

        if (diseaseLabels == null || diseaseProbs == null) {
            return Result.failed("Disease model did not run after gate disease.");
        }
        if (diseaseLabels.length == 0 || diseaseLabels.length != diseaseProbs.length) {
            return Result.failed("Disease model output size does not match disease labels.");
        }

        int[] diseaseRank = topTwo(diseaseProbs);
        int dFirst = diseaseRank[0];
        int dSecond = diseaseRank[1];
        String rawDiseaseTop = diseaseLabels[dFirst] == null ? "" : diseaseLabels[dFirst];
        String rawDiseaseSecond = diseaseLabels[dSecond] == null ? "" : diseaseLabels[dSecond];
        String diseaseTopLabel = LeafLabels.pretty(rawDiseaseTop);
        String diseaseSecondLabel = LeafLabels.pretty(rawDiseaseSecond);
        float diseaseTop = diseaseProbs[dFirst];
        float diseaseNext = diseaseProbs[dSecond];
        float diseaseLead = diseaseTop - diseaseNext;

        if (diseaseTop < MIN_CONFIDENCE && diseaseLead < WORDING_MARGIN) {
            return Result.rejected("DISEASE_TYPE_UNCLEAR", "Disease Detected, Type Unclear",
                    "Disease detected, type unclear. Retake closer to the affected area.",
                    diseaseTopLabel, diseaseSecondLabel, diseaseTop, diseaseNext);
        }

        String lookupKey = LeafLabels.lookupKey(rawDiseaseTop);
        if (lookupKey == null) {
            return Result.failed("Unrecognized leaf label: " + diseaseTopLabel);
        }
        String notificationTitle = "Possible " + shortName(lookupKey) + " (infectious)";
        String notificationMessage = shortName(lookupKey) + " was detected on a leaf.";
        String warning = "";
        if (diseaseTop < MIN_CONFIDENCE) {
            warning = String.format(Locale.US,
                    "%s (%.0f%%) did not reach 80%%. The model is not confident enough.",
                    diseaseTopLabel, diseaseTop * 100f);
            notificationMessage = notificationMessage + " " + warning;
        }
        // Unified title = disease pretty name; accuracy = disease-stage top probability.
        return Result.accepted(diseaseTopLabel, lookupKey, "DISEASE", notificationTitle,
                notificationMessage, diseaseTopLabel, diseaseSecondLabel, diseaseTop, diseaseNext,
                warning);
    }

    /** True when the gate top class is disease and the gate stage is not "Result Unclear". */
    public static boolean shouldRunDiseaseModel(String[] gateLabels, float[] gateProbs) {
        if (gateLabels == null || gateProbs == null
                || gateLabels.length < 2 || gateLabels.length != gateProbs.length) {
            return false;
        }
        int[] rank = topTwo(gateProbs);
        String rawTop = gateLabels[rank[0]] == null ? "" : gateLabels[rank[0]];
        if (!isDisease(rawTop)) return false;
        float top = gateProbs[rank[0]];
        float next = gateProbs[rank[1]];
        return !(top < MIN_CONFIDENCE && (top - next) < WORDING_MARGIN);
    }

    /** Accepted healthy: fixed title, gate probability, empty warning. */
    private static Result acceptHealthy(float top, float next, String secondLabel) {
        String title = "Healthy Tomato Leaf";
        String lookupKey = LeafLabels.lookupKey("healthy");
        if (lookupKey == null) {
            return Result.failed("Unrecognized leaf label: " + title);
        }
        return Result.accepted(title, lookupKey, "HEALTHY",
                "Healthy Tomato Leaf",
                "This tomato leaf looks healthy.",
                title, secondLabel, top, next, "");
    }

    private static int[] topTwo(float[] probabilities) {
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
        return new int[]{first, second};
    }

    static boolean isHealthy(String raw) {
        return raw != null && "healthy".equalsIgnoreCase(raw.trim());
    }

    static boolean isDisease(String raw) {
        return raw != null && "disease".equalsIgnoreCase(raw.trim());
    }

    /** True for nottomato, non-tomato, non_tomato, and non tomato. */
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
