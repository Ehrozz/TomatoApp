package com.android.tomatoapp.detection.ui;

/**
 * Places detection captions so they stay inside the photo and do not cover each other.
 * No Android imports, so the rules can be checked in plain JVM unit tests.
 *
 * <p>The preferred spot is just above the box, or on the top edge of the box when there is no
 * room above. If that spot is taken, the caption tries just below the box, then moves down and
 * then up in caption-sized steps. The left edge stays lined up with the box whenever it fits.
 */
public final class LabelPlacement {

    private LabelPlacement() { }

    /**
     * @return one {@code {left, top, right, bottom}} per box, in the same order
     */
    public static float[][] place(
            float photoLeft, float photoTop, float photoRight, float photoBottom,
            float[] boxLeft, float[] boxTop, float[] boxRight, float[] boxBottom,
            float[] labelWidth, float[] labelHeight, float gap) {
        int count = labelWidth.length;
        float[][] placed = new float[count][];
        for (int i = 0; i < count; i++) {
            placed[i] = choose(photoLeft, photoTop, photoRight, photoBottom,
                    boxLeft[i], boxTop[i], boxRight[i], boxBottom[i],
                    labelWidth[i], labelHeight[i], gap, placed, i);
        }
        return placed;
    }

    private static float[] choose(
            float photoLeft, float photoTop, float photoRight, float photoBottom,
            float boxLeft, float boxTop, float boxRight, float boxBottom,
            float width, float height, float gap, float[][] placed, int placedCount) {
        float left = alignLeft(boxLeft, width, photoLeft, photoRight);
        float step = height + Math.max(0f, gap);

        float preferredTop = boxTop - height;
        if (preferredTop < photoTop) preferredTop = boxTop;

        float[] spot = trySpot(left, preferredTop, width, height,
                photoLeft, photoTop, photoRight, photoBottom, gap, placed, placedCount);
        if (spot != null) return spot;

        // Just under the box, so the caption stays next to the detection it names.
        spot = trySpot(left, boxBottom, width, height,
                photoLeft, photoTop, photoRight, photoBottom, gap, placed, placedCount);
        if (spot != null) return spot;

        // Inside the bottom edge, for a box that reaches the bottom of the photo.
        spot = trySpot(left, boxBottom - height, width, height,
                photoLeft, photoTop, photoRight, photoBottom, gap, placed, placedCount);
        if (spot != null) return spot;

        for (float top = preferredTop + step; top + height <= photoBottom + 0.5f; top += step) {
            spot = trySpot(left, top, width, height,
                    photoLeft, photoTop, photoRight, photoBottom, gap, placed, placedCount);
            if (spot != null) return spot;
        }
        for (float top = preferredTop - step; top >= photoTop - 0.5f; top -= step) {
            spot = trySpot(left, top, width, height,
                    photoLeft, photoTop, photoRight, photoBottom, gap, placed, placedCount);
            if (spot != null) return spot;
        }

        // Nowhere is clear. Keep the caption inside the photo at its usual spot.
        float top = clamp(preferredTop, photoTop, Math.max(photoTop, photoBottom - height));
        return rect(left, top, width, height);
    }

    private static float[] trySpot(
            float left, float top, float width, float height,
            float photoLeft, float photoTop, float photoRight, float photoBottom,
            float gap, float[][] placed, int placedCount) {
        if (top < photoTop - 0.5f || top + height > photoBottom + 0.5f) return null;
        if (left < photoLeft - 0.5f) return null;
        // A caption wider than the photo is allowed to run past the right edge and be clipped.
        if (width < photoRight - photoLeft && left + width > photoRight + 0.5f) return null;
        float[] candidate = rect(left, top, width, height);
        for (int i = 0; i < placedCount; i++) {
            if (overlaps(candidate, placed[i], gap)) return null;
        }
        return candidate;
    }

    private static float alignLeft(float boxLeft, float width, float photoLeft, float photoRight) {
        float left = boxLeft;
        if (left + width > photoRight) left = photoRight - width;
        if (left < photoLeft) left = photoLeft;
        return left;
    }

    private static boolean overlaps(float[] a, float[] b, float gap) {
        float pad = Math.max(0f, gap);
        return a[0] < b[2] + pad && a[2] + pad > b[0]
                && a[1] < b[3] + pad && a[3] + pad > b[1];
    }

    private static float[] rect(float left, float top, float width, float height) {
        return new float[] {left, top, left + width, top + height};
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
