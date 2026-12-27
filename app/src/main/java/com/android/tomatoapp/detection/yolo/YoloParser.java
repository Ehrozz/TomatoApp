package com.android.tomatoapp.detection.yolo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Turns the raw {@code [1, N, 6]} output (x1, y1, x2, y2, score, class) into detections.
 * The models already ran their own post-processing, so there is no NMS and no softmax here.
 * No Android imports.
 */
public final class YoloParser {

    private YoloParser() { }

    /**
     * @param rows       N rows of {x1, y1, x2, y2, score, class}
     * @param labels     label file lines, in file order
     * @param threshold  detections below this score are dropped
     * @param letterbox  geometry used for the input, to map boxes back to the upright photo
     * @param coordScale multiplies model coordinates to get letterbox pixels (1 when the model
     *                   writes pixels)
     * @return detections sorted by score, highest first
     */
    public static List<YoloDetection> parse(float[][] rows, String[] labels, float threshold,
                                            Letterbox letterbox, float coordScale) {
        List<YoloDetection> out = new ArrayList<>();
        if (rows == null) return out;
        for (float[] row : rows) {
            if (row == null || row.length < 6) continue;
            float score = row[4];
            if (Float.isNaN(score) || score < threshold) continue;
            int classIndex = Math.round(row[5]);
            if (classIndex < 0 || classIndex >= labels.length) continue;
            float x1 = row[0] * coordScale;
            float y1 = row[1] * coordScale;
            float x2 = row[2] * coordScale;
            float y2 = row[3] * coordScale;
            float[] box = letterbox.toNormalizedBox(x1, y1, x2, y2);
            if (box == null) continue;
            out.add(new YoloDetection(classIndex, labels[classIndex], score,
                    box[0], box[1], box[2], box[3], x1, y1, x2, y2));
        }
        Collections.sort(out, new Comparator<YoloDetection>() {
            @Override
            public int compare(YoloDetection a, YoloDetection b) {
                return Float.compare(b.score, a.score);
            }
        });
        return out;
    }
}
