package com.android.tomatoapp.detection.pest;

import com.android.tomatoapp.detection.ScanBox;
import com.android.tomatoapp.detection.ScanReport;
import com.android.tomatoapp.detection.yolo.YoloDetection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Turns pest detections into one result. The headline is the highest-scoring detection.
 * Counts are shown as "at least N", because the model has no NMS: overlapping boxes can repeat
 * one insect, and small insects can be missed. No Android imports.
 */
public final class PestAnalyzer {

    private static final int MAX_OTHER_LINES = 12;

    private PestAnalyzer() { }

    /** "at least 3". */
    public static String atLeast(int count) {
        return "at least " + count;
    }

    /** Detections must already be above the pest threshold. */
    public static ScanReport analyze(List<YoloDetection> detections) {
        YoloDetection head = null;
        for (YoloDetection d : detections) {
            if (head == null || d.score > head.score) head = d;
        }
        if (head == null) {
            return ScanReport.noDetection("No pest was detected. Retake the photo: "
                    + "get close to the insect, keep it in focus and use even daylight.");
        }

        // Count per species, in first-seen order (the list is sorted by score).
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (YoloDetection d : detections) {
            String title = PestLabels.title(d.label);
            Integer n = counts.get(title);
            counts.put(title, n == null ? 1 : n + 1);
        }

        String title = PestLabels.title(head.label);
        boolean lady = PestLabels.isLadyBeetle(head.label);
        int headCount = counts.get(title);

        ScanReport.Builder b = new ScanReport.Builder();
        b.title = title;
        b.lookupKey = title;
        b.headline = title;
        b.conditionType = "PEST";
        b.score = head.score;
        b.conditionConfidence = ScanReport.percent(head.score);

        StringBuilder text = new StringBuilder();
        if (lady) {
            // Never auto-label beneficial vs pest; the user answers the question on the results screen.
            text.append("The model sees a lady beetle (detection score ")
                    .append(ScanReport.percent(head.score)).append("). ")
                    .append("Species is unconfirmed — many lady beetles are beneficial predators, ")
                    .append("while Epilachna ('peste ng talong') chew leaves. ")
                    .append("Check the leaves before spraying.");
            b.notificationTitle = "Lady beetle found";
            b.notificationMessage = "Species unconfirmed. Check the leaves before spraying.";
        } else {
            text.append(title);
        }
        text.append("\nCount: ").append(atLeast(headCount));

        StringBuilder also = new StringBuilder();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (entry.getKey().equals(title)) continue;
            if (also.length() > 0) also.append("; ");
            also.append(entry.getKey()).append(", ").append(atLeast(entry.getValue()));
        }
        if (also.length() > 0) text.append("\nAlso detected: ").append(also);
        b.description = text.toString();

        StringBuilder top = new StringBuilder();
        int shown = 0;
        int others = 0;
        for (YoloDetection d : detections) {
            if (d == head) continue;
            others++;
            if (shown >= MAX_OTHER_LINES) continue;
            if (shown > 0) top.append('\n');
            top.append(PestLabels.title(d.label)).append(" (")
                    .append(ScanReport.percent(d.score)).append(")");
            shown++;
        }
        if (others > shown) top.append(String.format(Locale.US, "\n+%d more", others - shown));
        b.topPredictions = top.toString();

        List<ScanBox> boxes = new ArrayList<>();
        for (YoloDetection d : detections) {
            int tone = PestLabels.isLadyBeetle(d.label) ? ScanBox.TONE_INFO : ScanBox.TONE_WARN;
            boxes.add(new ScanBox(PestLabels.shortName(d.label), d.score, tone,
                    d.left, d.top, d.right, d.bottom));
        }
        b.boxes = boxes;
        return b.build();
    }
}
