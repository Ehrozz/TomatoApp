package com.android.tomatoapp.detection;

/**
 * Shared cutoffs for the leaf model and both fruit models.
 * Acceptance uses {@link #CONFIDENCE_THRESHOLD} only.
 * {@link #WORDING_MARGIN} is not used for acceptance. It only chooses the sentence
 * when a top score is below 80%: a lead under 0.15 is "Unsure between", otherwise "Possibly".
 */
public final class DetectionThresholds {

    public static final float CONFIDENCE_THRESHOLD = 0.80f;
    /** Wording only. A lead this small is "Unsure between"; it never rejects a scan. */
    public static final float WORDING_MARGIN = 0.15f;
    /** Both models, or their average not-tomato score, at or above this value means the photo is not a tomato. */
    public static final float NOT_TOMATO_AVERAGE = 0.50f;

    private DetectionThresholds() { }
}
