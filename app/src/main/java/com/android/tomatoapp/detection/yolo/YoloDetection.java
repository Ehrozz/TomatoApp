package com.android.tomatoapp.detection.yolo;

/**
 * One detection from a YOLO model. The box is normalized to the upright photo (0..1),
 * so it stays valid at any display size. The score is a detection score, not a calibrated probability.
 */
public final class YoloDetection {

    public final int classIndex;
    /** Label text exactly as it is in the label file. */
    public final String label;
    public final float score;
    public final float left;
    public final float top;
    public final float right;
    public final float bottom;
    /** Box as the model wrote it, in letterbox pixels. Kept for logging and comparison with Python. */
    public final float rawX1;
    public final float rawY1;
    public final float rawX2;
    public final float rawY2;

    public YoloDetection(int classIndex, String label, float score,
                         float left, float top, float right, float bottom,
                         float rawX1, float rawY1, float rawX2, float rawY2) {
        this.classIndex = classIndex;
        this.label = label;
        this.score = score;
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
        this.rawX1 = rawX1;
        this.rawY1 = rawY1;
        this.rawX2 = rawX2;
        this.rawY2 = rawY2;
    }

    /** Detection without raw values, for tests and for results built from saved boxes. */
    public YoloDetection(int classIndex, String label, float score,
                         float left, float top, float right, float bottom) {
        this(classIndex, label, score, left, top, right, bottom, 0f, 0f, 0f, 0f);
    }

    public float centerX() {
        return (left + right) / 2f;
    }

    public float centerY() {
        return (top + bottom) / 2f;
    }

    public float area() {
        return Math.max(0f, right - left) * Math.max(0f, bottom - top);
    }

    /** True when the center of {@code other} is inside this box. */
    public boolean containsCenterOf(YoloDetection other) {
        float cx = other.centerX();
        float cy = other.centerY();
        return cx >= left && cx <= right && cy >= top && cy <= bottom;
    }

    /** Area of the overlap with {@code other}, in normalized units. */
    public float intersectionArea(YoloDetection other) {
        float w = Math.min(right, other.right) - Math.max(left, other.left);
        float h = Math.min(bottom, other.bottom) - Math.max(top, other.top);
        return w > 0f && h > 0f ? w * h : 0f;
    }

    /** Share of {@code other}'s area that lies inside this box, 0..1. */
    public float coverageOf(YoloDetection other) {
        float otherArea = other.area();
        return otherArea <= 0f ? 0f : intersectionArea(other) / otherArea;
    }
}
