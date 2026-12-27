package com.android.tomatoapp.detection;

import com.android.tomatoapp.detection.yolo.YoloRunner;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What one scan produced: the finished report plus the raw model results kept for the log.
 * Either {@link #report} or {@link #error} is set.
 */
public final class ScanRun {

    /** Null when the scan could not run (see {@link #error}). */
    public final ScanReport report;
    /** Message for the user when a model failed to load or run, otherwise null. */
    public final String error;
    /** One entry per model that ran. */
    public final List<YoloRunner.Result> results;

    private ScanRun(ScanReport report, String error, List<YoloRunner.Result> results) {
        this.report = report;
        this.error = error;
        this.results = results;
    }

    public static ScanRun of(ScanReport report, List<YoloRunner.Result> results) {
        return new ScanRun(report, null, new ArrayList<>(results));
    }

    public static ScanRun error(String message) {
        return new ScanRun(null, message, Collections.<YoloRunner.Result>emptyList());
    }

    /** Wording for a model that is missing or cannot run, shared by all scan types. */
    public static String errorMessage(String what, Exception e) {
        String message = e.getMessage() == null ? "Failed to run " + what + " detection." : e.getMessage();
        if (message.contains("not found in assets") || message.contains("model input")
                || message.contains("model output")) {
            return message;
        }
        return "Failed to run " + what + " detection: " + message;
    }
}
