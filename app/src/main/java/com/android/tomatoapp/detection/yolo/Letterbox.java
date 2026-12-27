package com.android.tomatoapp.detection.yolo;

/**
 * Letterbox geometry for a square model input. No Android imports, so it can be unit tested on the JVM.
 *
 * <p>The whole upright photo is scaled by one factor (aspect ratio kept, no stretching, no crop),
 * centered, and the rest is padded with gray {@link #PAD_VALUE}. Rounding follows the Ultralytics
 * letterbox so a Python run on the same photo sees the same pixels:
 * {@code new = round(side * r)}, {@code pad = round((size - new) / 2 - 0.1)}.
 */
public final class Letterbox {

    /** Gray used for the padding on all three channels. */
    public static final int PAD_VALUE = 114;

    public final int sourceWidth;
    public final int sourceHeight;
    public final int size;
    /** Model pixels per source pixel. */
    public final float scale;
    public final int scaledWidth;
    public final int scaledHeight;
    /** Padding on the left and top edge, in model pixels. */
    public final int padLeft;
    public final int padTop;

    private Letterbox(int sourceWidth, int sourceHeight, int size, float scale,
                      int scaledWidth, int scaledHeight, int padLeft, int padTop) {
        this.sourceWidth = sourceWidth;
        this.sourceHeight = sourceHeight;
        this.size = size;
        this.scale = scale;
        this.scaledWidth = scaledWidth;
        this.scaledHeight = scaledHeight;
        this.padLeft = padLeft;
        this.padTop = padTop;
    }

    public static Letterbox of(int sourceWidth, int sourceHeight, int size) {
        if (sourceWidth <= 0 || sourceHeight <= 0 || size <= 0) {
            throw new IllegalArgumentException("Bad letterbox size " + sourceWidth + "x" + sourceHeight
                    + " -> " + size);
        }
        float scale = Math.min((float) size / sourceWidth, (float) size / sourceHeight);
        int scaledWidth = Math.max(1, Math.min(size, Math.round(sourceWidth * scale)));
        int scaledHeight = Math.max(1, Math.min(size, Math.round(sourceHeight * scale)));
        float dw = (size - scaledWidth) / 2f;
        float dh = (size - scaledHeight) / 2f;
        int padLeft = Math.max(0, Math.round(dw - 0.1f));
        int padTop = Math.max(0, Math.round(dh - 0.1f));
        return new Letterbox(sourceWidth, sourceHeight, size, scale, scaledWidth, scaledHeight,
                padLeft, padTop);
    }

    /** Maps a letterbox x (model pixels) to a source x in pixels, not clipped. */
    public float toSourceX(float x) {
        return (x - padLeft) / scale;
    }

    /** Maps a letterbox y (model pixels) to a source y in pixels, not clipped. */
    public float toSourceY(float y) {
        return (y - padTop) / scale;
    }

    /**
     * Reverses padding and scale for one box, clips it to the photo and returns it normalized
     * to the upright photo as {left, top, right, bottom}, each in 0..1.
     * Returns null when nothing is left after clipping (the box was only in the padding).
     */
    public float[] toNormalizedBox(float x1, float y1, float x2, float y2) {
        float left = clip(toSourceX(Math.min(x1, x2)), sourceWidth);
        float right = clip(toSourceX(Math.max(x1, x2)), sourceWidth);
        float top = clip(toSourceY(Math.min(y1, y2)), sourceHeight);
        float bottom = clip(toSourceY(Math.max(y1, y2)), sourceHeight);
        if (!(right > left) || !(bottom > top)) return null;
        return new float[] {left / sourceWidth, top / sourceHeight,
                right / sourceWidth, bottom / sourceHeight};
    }

    private static float clip(float value, float max) {
        if (Float.isNaN(value)) return 0f;
        return Math.max(0f, Math.min(max, value));
    }
}
