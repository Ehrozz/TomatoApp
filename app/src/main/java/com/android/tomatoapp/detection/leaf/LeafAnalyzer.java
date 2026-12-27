package com.android.tomatoapp.detection.leaf;

import com.android.tomatoapp.detection.ScanBox;
import com.android.tomatoapp.detection.ScanReport;
import com.android.tomatoapp.detection.yolo.YoloDetection;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns leaf detections into one result. No Android imports.
 *
 * <p>Any disease detection outranks healthy, and the headline is the highest-scoring disease.
 * Boxes cover whole leaves, so the text never says where individual spots are.
 */
public final class LeafAnalyzer {

    private static final int MAX_OTHER_LINES = 12;
    /** Below this the result carries a "low score" warning (leaf threshold is lower than this). */
    private static final float LOW_SCORE = 0.50f;

    private LeafAnalyzer() { }

    /** The detection that decides the headline, or null when the list is empty. */
    public static YoloDetection headlineOf(List<YoloDetection> detections) {
        YoloDetection bestDisease = null;
        YoloDetection bestHealthy = null;
        for (YoloDetection d : detections) {
            if (LeafLabels.isHealthy(d.label)) {
                if (bestHealthy == null || d.score > bestHealthy.score) bestHealthy = d;
            } else if (bestDisease == null || d.score > bestDisease.score) {
                bestDisease = d;
            }
        }
        return bestDisease != null ? bestDisease : bestHealthy;
    }

    /** Detections must already be above the leaf threshold. */
    public static ScanReport analyze(List<YoloDetection> detections) {
        YoloDetection head = headlineOf(detections);
        if (head == null) {
            return ScanReport.noDetection("No tomato leaf was detected. Retake the photo: "
                    + "fill the frame with one or two leaves, hold steady and use even daylight.");
        }
        boolean healthy = LeafLabels.isHealthy(head.label);
        String title = LeafLabels.pretty(head.label);
        String lookup = LeafLabels.lookupKey(head.label);

        int sameLabel = 0;
        for (YoloDetection d : detections) {
            if (d.label.equals(head.label)) sameLabel++;
        }

        ScanReport.Builder b = new ScanReport.Builder();
        b.title = title;
        b.lookupKey = lookup == null ? title : lookup;
        b.headline = title;
        b.conditionType = healthy ? "HEALTHY" : "DISEASE";
        b.score = head.score;
        b.conditionConfidence = ScanReport.percent(head.score);
        if (head.score < LOW_SCORE) {
            b.warnings = "Low detection score (" + ScanReport.percent(head.score)
                    + "). Check the leaf in person or retake the photo.";
        }
        if (healthy) {
            b.notificationTitle = "Healthy Tomato Leaf";
            b.notificationMessage = "This leaf looks healthy.";
        } else {
            b.notificationTitle = "Possible " + title + " (infectious)";
            b.notificationMessage = title + " was detected on a leaf.";
        }

        StringBuilder text = new StringBuilder(title);
        text.append("\nLeaf boxes with ").append(healthy ? "a healthy result" : title)
                .append(": ").append(sameLabel);
        List<String> others = new ArrayList<>();
        for (YoloDetection d : detections) {
            if (d == head) continue;
            others.add(LeafLabels.pretty(d.label) + " (" + ScanReport.percent(d.score) + ")");
        }
        text.append("\nBoxes outline whole leaves. They do not show where individual spots are.");
        if (!b.warnings.isEmpty()) text.append('\n').append(b.warnings);
        b.description = text.toString();

        StringBuilder top = new StringBuilder();
        int shown = Math.min(others.size(), MAX_OTHER_LINES);
        for (int i = 0; i < shown; i++) {
            if (i > 0) top.append('\n');
            top.append(others.get(i));
        }
        if (others.size() > shown) top.append("\n+").append(others.size() - shown).append(" more");
        b.topPredictions = top.toString();

        for (YoloDetection d : detections) {
            b.boxes.add(new ScanBox(d.label.trim(), d.score,
                    LeafLabels.isHealthy(d.label) ? ScanBox.TONE_OK : ScanBox.TONE_ALERT,
                    d.left, d.top, d.right, d.bottom));
        }
        return b.build();
    }
}
