package com.android.tomatoapp.detection.utils;

import android.content.Context;

import com.android.tomatoapp.detection.yolo.YoloDetection;
import com.android.tomatoapp.detection.yolo.YoloRunner;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Test logs for comparing the phone with Python results on the same image.
 * Files are in {@code Android/data/<app>/files/test_logs/}:
 * <ul>
 *   <li>{@code scan_log.csv}: one row per scan, accepted or not.</li>
 *   <li>{@code detections_log.csv}: one row per detection at or above the model's threshold.
 *       {@code raw_*} are the model's letterbox pixels, {@code norm_*} are 0..1 on the upright
 *       photo, {@code px_*} are pixels on the decoded upright photo.</li>
 * </ul>
 * The header is written only when a file is created. Commas and line breaks inside a cell are
 * replaced so every row stays on one line.
 */
public final class DetectionTestLog {

    private static final String SCAN_FILE = "scan_log.csv";
    private static final String DETECTION_FILE = "detections_log.csv";

    private static final String SCAN_HEADER = "timestamp,scan_type,image,image_w,image_h,luminance,"
            + "status,accepted,title,score,model_ms,message";
    private static final String DETECTION_HEADER = "timestamp,scan_type,image,model,threshold,"
            + "image_w,image_h,scale,pad_left,pad_top,rank,class_index,label,score,"
            + "raw_x1,raw_y1,raw_x2,raw_y2,norm_left,norm_top,norm_right,norm_bottom,"
            + "px_left,px_top,px_right,px_bottom";

    private DetectionTestLog() { }

    /**
     * @param results the result map built for the scan, may be empty
     * @param runs    raw results of each model that ran, empty when the scan stopped early
     */
    public static synchronized void append(Context context, String scanType, String image,
                                           int imageWidth, int imageHeight, float luminance,
                                           Map<String, String> results,
                                           List<YoloRunner.Result> runs) {
        File dir = context.getExternalFilesDir("test_logs");
        if (dir == null) return;
        String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());

        StringBuilder modelMs = new StringBuilder();
        for (YoloRunner.Result run : runs) {
            if (modelMs.length() > 0) modelMs.append('|');
            modelMs.append(run.model).append(':').append(run.millis);
        }
        writeRow(new File(dir, SCAN_FILE), SCAN_HEADER, new String[] {
                time, scanType, image,
                String.valueOf(imageWidth), String.valueOf(imageHeight),
                String.format(Locale.US, "%.1f", luminance),
                results.get("status"), results.get("accepted"), results.get("title"),
                results.get("accuracy"), modelMs.toString(), results.get("rejectionReason")
        });

        File detections = new File(dir, DETECTION_FILE);
        for (YoloRunner.Result run : runs) {
            int rank = 0;
            for (YoloDetection d : run.detections) {
                rank++;
                writeRow(detections, DETECTION_HEADER, new String[] {
                        time, scanType, image, run.model, String.valueOf(run.threshold),
                        String.valueOf(run.imageWidth), String.valueOf(run.imageHeight),
                        String.valueOf(run.letterbox.scale),
                        String.valueOf(run.letterbox.padLeft), String.valueOf(run.letterbox.padTop),
                        String.valueOf(rank), String.valueOf(d.classIndex), d.label,
                        String.format(Locale.US, "%.4f", d.score),
                        f(d.rawX1), f(d.rawY1), f(d.rawX2), f(d.rawY2),
                        f4(d.left), f4(d.top), f4(d.right), f4(d.bottom),
                        f(d.left * run.imageWidth), f(d.top * run.imageHeight),
                        f(d.right * run.imageWidth), f(d.bottom * run.imageHeight)
                });
            }
        }
    }

    private static String f(float value) {
        return String.format(Locale.US, "%.1f", value);
    }

    private static String f4(float value) {
        return String.format(Locale.US, "%.4f", value);
    }

    private static void writeRow(File file, String header, String[] cols) {
        boolean isNew = !file.exists();
        try (FileWriter writer = new FileWriter(file, true)) {
            if (isNew) writer.write(header + "\n");
            StringBuilder row = new StringBuilder();
            for (int i = 0; i < cols.length; i++) {
                if (i > 0) row.append(',');
                String cell = cols[i];
                row.append(cell == null ? "" : cell.replace(',', ';').replace('\n', ' ').replace('\r', ' '));
            }
            writer.write(row.append('\n').toString());
        } catch (IOException ignored) {
            // Logging must never break a scan.
        }
    }
}
