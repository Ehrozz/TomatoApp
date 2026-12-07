package com.android.tomatoapp.detection.utils;

import android.content.Context;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

/** One CSV row per scan (accepted or rejected): Android/data/<app>/files/test_logs/detection_log.csv */
public final class DetectionTestLog {
    private static final String HEADER = "timestamp,model,image,status,accepted,top1,top1_prob,"
            + "top2,top2_prob,lead,min_conf,min_lead,app_message,"
            + "roi_rect,roi_crop_used,roi_blurred,move_closer";

    private DetectionTestLog() { }

    public static synchronized void append(Context context, String model, String image,
                                           Map<String, String> r) {
        File dir = context.getExternalFilesDir("test_logs");
        if (dir == null) return;
        File file = new File(dir, "detection_log.csv");
        boolean isNew = !file.exists();
        try (FileWriter writer = new FileWriter(file, true)) {
            if (isNew) writer.write(HEADER + "\n");
            String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
            String[] cols = {
                    time, model, image, r.get("status"), r.get("accepted"),
                    r.get("top1Name"), r.get("top1Prob"), r.get("top2Name"), r.get("top2Prob"),
                    r.get("lead"), r.get("minConfidence"), r.get("minLead"), r.get("rejectionReason"),
                    r.get("roiRect"), r.get("roiCropUsed"), r.get("roiBlurred"), r.get("moveCloser")
            };
            StringBuilder row = new StringBuilder();
            for (int i = 0; i < cols.length; i++) {
                if (i > 0) row.append(',');
                row.append(cols[i] == null ? "" : cols[i].replace(',', ';').replace('\n', ' '));
            }
            writer.write(row.append("\n").toString());
        } catch (IOException ignored) { }
    }

    /**
     * Fruit-scan log, in its own file. The header is written only when the file is created.
     * Columns: both models' top-1, top-2, full probabilities, normalization, fusion outcome,
     * warnings, then the ROI columns.
     */
    public static synchronized void appendFruitV2(Context context, String image, Map<String, String> r) {
        File dir = context.getExternalFilesDir("test_logs");
        if (dir == null || r == null) return;
        File file = new File(dir, "detection_log_fruit_v2.csv");
        boolean isNew = !file.exists();
        String header = "timestamp,image,ripeness_norm,condition_norm,ripeness_top1,ripeness_top1_prob,"
                + "ripeness_top2,ripeness_top2_prob,ripeness_probs,condition_top1,condition_top1_prob,"
                + "condition_top2,condition_top2_prob,condition_probs,outcome,accepted,warnings,"
                + "condition_verdict,ripeness_confidence,needed_percent,condition_confidence,"
                + "roi_rect,roi_crop_used,roi_blurred,move_closer";
        try (FileWriter writer = new FileWriter(file, true)) {
            if (isNew) writer.write(header + "\n");
            String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
            String[] cols = {
                    time, image,
                    r.get("ripenessNorm"), r.get("conditionNorm"),
                    r.get("ripenessTop1"), r.get("ripenessTop1Prob"),
                    r.get("ripenessTop2"), r.get("ripenessTop2Prob"), r.get("ripenessProbs"),
                    r.get("conditionTop1"), r.get("conditionTop1Prob"),
                    r.get("conditionTop2"), r.get("conditionTop2Prob"), r.get("conditionProbs"),
                    r.get("outcome"), r.get("accepted"), r.get("warnings"),
                    r.get("conditionVerdict"), r.get("ripenessConfidence"), r.get("neededPercent"),
                    r.get("conditionConfidence"),
                    r.get("roiRect"), r.get("roiCropUsed"), r.get("roiBlurred"), r.get("moveCloser")
            };
            StringBuilder row = new StringBuilder();
            for (int i = 0; i < cols.length; i++) {
                if (i > 0) row.append(',');
                row.append(cols[i] == null ? "" : cols[i].replace(',', ';').replace('\n', ' '));
            }
            writer.write(row.append("\n").toString());
        } catch (IOException ignored) { }
    }

    /**
     * Leaf-scan log (gate + disease), in its own file. The header is written only when the file is created.
     * Rejected rows are included. Old columns stay first; gate/disease columns are appended.
     * Commas and newlines inside a cell are replaced the same way as the other logs.
     */
    public static synchronized void appendLeaf(Context context, String image, Map<String, String> r) {
        File dir = context.getExternalFilesDir("test_logs");
        if (dir == null || r == null) return;
        File file = new File(dir, "detection_log_leaf_v2.csv");
        boolean isNew = !file.exists();
        String header = "timestamp,image,leaf_norm,status,accepted,top1,top1_prob,top2,top2_prob,"
                + "lead,probs,app_message,roi_rect,roi_crop_used,roi_blurred,move_closer,luminance,"
                + "gate_top1,gate_top1_prob,gate_probs,disease_model_ran,disease_top1,disease_top1_prob,disease_probs";
        try (FileWriter writer = new FileWriter(file, true)) {
            if (isNew) writer.write(header + "\n");
            String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
            String[] cols = {
                    time, image,
                    r.get("leafNorm"), r.get("status"), r.get("accepted"),
                    r.get("top1Name"), r.get("top1Prob"), r.get("top2Name"), r.get("top2Prob"),
                    r.get("lead"), r.get("leafProbs"), r.get("rejectionReason"),
                    r.get("roiRect"), r.get("roiCropUsed"), r.get("roiBlurred"), r.get("moveCloser"),
                    r.get("luminance"),
                    r.get("gateTop1"), r.get("gateTop1Prob"), r.get("gateProbs"),
                    r.get("diseaseModelRan"), r.get("diseaseTop1"), r.get("diseaseTop1Prob"),
                    r.get("diseaseProbs")
            };
            StringBuilder row = new StringBuilder();
            for (int i = 0; i < cols.length; i++) {
                if (i > 0) row.append(',');
                row.append(cols[i] == null ? "" : cols[i].replace(',', ';').replace('\n', ' '));
            }
            writer.write(row.append("\n").toString());
        } catch (IOException ignored) { }
    }
}
