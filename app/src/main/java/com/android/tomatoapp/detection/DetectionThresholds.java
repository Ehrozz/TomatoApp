package com.android.tomatoapp.detection;

/**
 * Score cutoffs for the four YOLO26n detectors. A detection below its cutoff is ignored.
 * The numbers are detection scores from the model, not calibrated probabilities.
 */
public final class DetectionThresholds {

    public static final float RIPENESS = 0.50f;
    public static final float CONDITION = 0.50f;
    public static final float LEAF = 0.40f;
    public static final float PEST = 0.50f;

    /**
     * Daily Task creation asks "are you sure" only when the headline detection score is
     * below this many percent.
     */
    public static final float TASK_SURE_BELOW_PERCENT = 70f;

    /** Scores at or above this many percent are shown as "High" on the results screen. */
    public static final float HIGH_SCORE_PERCENT = TASK_SURE_BELOW_PERCENT;

    /** Scores at or above this many percent (and below high) are shown as "Medium". */
    public static final float MEDIUM_SCORE_PERCENT = 50f;

    private DetectionThresholds() { }
}
