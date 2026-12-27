package com.android.tomatoapp.detection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The finished result of one scan, before reference text from DiseaseData is added.
 * Built by the fruit, leaf and pest analyzers. No Android imports.
 *
 * <p>{@link #putInto} writes the same string keys the results screen, history and notifications
 * already read, so those paths keep working.
 */
public final class ScanReport {

    public static final String STATUS_ACCEPTED = "ACCEPTED";
    public static final String STATUS_NO_DETECTION = "NO_DETECTION";
    public static final String STATUS_POOR_IMAGE = "POOR_IMAGE";
    public static final String STATUS_FAILED = "FAILED";

    public final boolean accepted;
    public final String status;
    public final String statusTitle;
    public final String rejectionReason;
    public final String title;
    /** Key into DiseaseData. */
    public final String lookupKey;
    public final String headline;
    public final String conditionType;
    public final String severity;
    public final String usability;
    public final String warnings;
    public final String recommendation1;
    public final String recommendation2;
    public final String recommendation3;
    public final String notificationTitle;
    public final String notificationMessage;
    /** Ripeness stage of the tomato behind the headline, or empty. */
    public final String ripeness;
    public final String ripenessConfidence;
    public final String conditionConfidence;
    /** Detection score of the headline, 0..1. */
    public final float score;
    /** Description lines before the reference text. The caller appends the disclaimer. */
    public final String description;
    /** The other detections, one per line. */
    public final String topPredictions;
    public final List<ScanBox> boxes;

    private ScanReport(Builder b) {
        this.accepted = b.accepted;
        this.status = b.status;
        this.statusTitle = b.statusTitle;
        this.rejectionReason = b.rejectionReason;
        this.title = b.title;
        this.lookupKey = b.lookupKey;
        this.headline = b.headline;
        this.conditionType = b.conditionType;
        this.severity = b.severity;
        this.usability = b.usability;
        this.warnings = b.warnings;
        this.recommendation1 = b.recommendation1;
        this.recommendation2 = b.recommendation2;
        this.recommendation3 = b.recommendation3;
        this.notificationTitle = b.notificationTitle;
        this.notificationMessage = b.notificationMessage;
        this.ripeness = b.ripeness;
        this.ripenessConfidence = b.ripenessConfidence;
        this.conditionConfidence = b.conditionConfidence;
        this.score = b.score;
        this.description = b.description;
        this.topPredictions = b.topPredictions;
        this.boxes = b.boxes;
    }

    /** "87.3%" for the headline score. */
    public String accuracyText() {
        return percent(score);
    }

    public static String percent(float score) {
        return String.format(Locale.US, "%.1f%%", score * 100f);
    }

    public static ScanReport rejected(String status, String statusTitle, String reason) {
        Builder b = new Builder();
        b.accepted = false;
        b.status = status;
        b.statusTitle = statusTitle;
        b.rejectionReason = reason;
        return new ScanReport(b);
    }

    /** No detection reached the score cutoff. The user is asked to retake the photo. */
    public static ScanReport noDetection(String reason) {
        return rejected(STATUS_NO_DETECTION, "No Detection", reason);
    }

    /** Writes the fields the rest of the app reads from the result map. */
    public void putInto(Map<String, String> results) {
        results.put("accepted", String.valueOf(accepted));
        results.put("status", status);
        results.put("statusTitle", statusTitle);
        results.put("outcome", accepted ? "ACCEPTED" : status);
        results.put("rejectionReason", rejectionReason);
        results.put("topPredictions", topPredictions);
        if (!accepted) {
            results.put("accuracy", "0%");
            results.put("description", rejectionReason);
            return;
        }
        results.put("title", title);
        results.put("headline", headline);
        results.put("accuracy", accuracyText());
        results.put("conditionType", conditionType);
        results.put("severity", severity);
        results.put("usability", usability);
        results.put("confidenceWarning", warnings);
        results.put("recommendation1", recommendation1);
        results.put("recommendation2", recommendation2);
        results.put("recommendation3", recommendation3);
        results.put("notificationTitle", notificationTitle);
        results.put("notificationMessage", notificationMessage);
        results.put("ripeness", ripeness);
        results.put("ripenessConfidence", ripenessConfidence);
        results.put("conditionConfidence", conditionConfidence);
        results.put("boxes", ScanBox.encode(boxes));
    }

    /** Mutable holder the analyzers fill in. Unset text fields stay empty. */
    public static final class Builder {
        public boolean accepted = true;
        public String status = STATUS_ACCEPTED;
        public String statusTitle = "Result Confirmed";
        public String rejectionReason = "";
        public String title = "";
        public String lookupKey = "";
        public String headline = "";
        public String conditionType = "";
        public String severity = "";
        public String usability = "";
        public String warnings = "";
        public String recommendation1 = "";
        public String recommendation2 = "";
        public String recommendation3 = "";
        public String notificationTitle = "";
        public String notificationMessage = "";
        public String ripeness = "";
        public String ripenessConfidence = "";
        public String conditionConfidence = "";
        public float score;
        public String description = "";
        public String topPredictions = "";
        public List<ScanBox> boxes = new ArrayList<>();

        public ScanReport build() {
            return new ScanReport(this);
        }
    }
}
