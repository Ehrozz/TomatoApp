package com.android.tomatoapp.detection;

/**
 * Shared cutoffs for the leaf models and both fruit models.
 * Leaf acceptance (gate disease stage and disease stage, each separately):
 * top &gt;= {@link #CONFIDENCE_THRESHOLD} is accepted;
 * top &lt; {@link #CONFIDENCE_THRESHOLD} with lead &gt;= {@link #WORDING_MARGIN} is
 * accepted with a low-confidence warning;
 * top &lt; {@link #CONFIDENCE_THRESHOLD} with lead &lt; {@link #WORDING_MARGIN} is
 * "Result Unclear". Gate healthy requires top &gt;= {@link #CONFIDENCE_THRESHOLD} only.
 */
public final class DetectionThresholds {

    public static final float CONFIDENCE_THRESHOLD = 0.80f;
    /** Lead cut used with {@link #CONFIDENCE_THRESHOLD} for the leaf unclear / warning rule. */
    public static final float WORDING_MARGIN = 0.15f;
    /** Both models, or their average not-tomato score, at or above this value means the photo is not a tomato. */
    public static final float NOT_TOMATO_AVERAGE = 0.50f;

    private DetectionThresholds() { }
}
