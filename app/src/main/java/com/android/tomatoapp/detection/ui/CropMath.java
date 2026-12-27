package com.android.tomatoapp.detection.ui;

/**
 * Geometry for the manual crop screen. No Android imports, so it runs in plain JVM unit tests.
 *
 * <p>Two coordinate systems are used. The crop view works in image pixels as float arrays
 * {@code {left, top, right, bottom}}. The saved crop is described the same way but normalized
 * (0..1) to the upright image, so it applies to the preview and to the full-resolution photo alike.
 */
public final class CropMath {

    /** Crops smaller than this (long side, in full-resolution pixels) trigger the "small area" hint. */
    public static final int GOOD_DETAIL_PX = 640;

    private CropMath() { }

    /**
     * Normalized crop rectangle after the image is rotated 90 degrees clockwise.
     * A pixel (x, y) of a W x H image lands at (H - y, x) in the H x W result.
     */
    public static float[] rotateClockwise(float[] n) {
        return new float[] {1f - n[3], n[0], 1f - n[1], n[2]};
    }

    /** True when the crop covers the whole image, within {@code tolerance} (normalized). */
    public static boolean isFullImage(float[] n, float tolerance) {
        return n[0] <= tolerance && n[1] <= tolerance
                && n[2] >= 1f - tolerance && n[3] >= 1f - tolerance;
    }

    /** Crop size in pixels of a W x H image. */
    public static int[] sizePx(float[] n, int width, int height) {
        int w = Math.max(1, Math.round((n[2] - n[0]) * width));
        int h = Math.max(1, Math.round((n[3] - n[1]) * height));
        return new int[] {w, h};
    }

    /** Crop box in pixels, clipped to the image and at least 1 px wide and high. */
    public static int[] boxPx(float[] n, int width, int height) {
        int left = clampInt(Math.round(n[0] * width), 0, width - 1);
        int top = clampInt(Math.round(n[1] * height), 0, height - 1);
        int right = clampInt(Math.round(n[2] * width), left + 1, width);
        int bottom = clampInt(Math.round(n[3] * height), top + 1, height);
        return new int[] {left, top, right - left, bottom - top};
    }

    /** True when the longer side of the crop has enough pixels for a sharp 640 px model input. */
    public static boolean hasGoodDetail(int cropWidth, int cropHeight) {
        return Math.max(cropWidth, cropHeight) >= GOOD_DETAIL_PX;
    }

    /**
     * Ratio (width / height) for a mode: 0 = free, 1 = square, 2 = 4:3. The 4:3 option follows
     * the photo, so a portrait photo gets 3:4. Returns 0 for free.
     */
    public static float aspectFor(int mode, float imageWidth, float imageHeight) {
        switch (mode) {
            case 1:
                return 1f;
            case 2:
                return imageHeight > imageWidth ? 3f / 4f : 4f / 3f;
            default:
                return 0f;
        }
    }

    /**
     * Largest rectangle with the given ratio that fits inside {@code rect}, centered on it.
     * {@code rect} is {left, top, right, bottom} in pixels; the result stays inside the image.
     */
    public static float[] fitAspect(float[] rect, float aspect, float imageWidth, float imageHeight) {
        if (aspect <= 0f) return rect.clone();
        float w = rect[2] - rect[0];
        float h = rect[3] - rect[1];
        if (w <= 0f || h <= 0f) return rect.clone();
        float cx = (rect[0] + rect[2]) / 2f;
        float cy = (rect[1] + rect[3]) / 2f;
        float newW;
        float newH;
        if (w / h > aspect) {
            newH = h;
            newW = h * aspect;
        } else {
            newW = w;
            newH = w / aspect;
        }
        float left = clamp(cx - newW / 2f, 0f, imageWidth - newW);
        float top = clamp(cy - newH / 2f, 0f, imageHeight - newH);
        return new float[] {left, top, left + newW, top + newH};
    }

    /**
     * Rectangle after dragging a corner while the ratio is locked. The opposite corner stays
     * fixed ({@code anchorX, anchorY}); the dragged corner follows the pointer as far as the
     * ratio, the image edges and the minimum size allow.
     *
     * @param minSide smallest allowed length of the shorter crop side, in pixels
     */
    public static float[] dragCornerWithAspect(float anchorX, float anchorY,
                                               float pointerX, float pointerY,
                                               float aspect, float imageWidth, float imageHeight,
                                               float minSide) {
        float dx = pointerX - anchorX;
        float dy = pointerY - anchorY;
        float signX = dx >= 0f ? 1f : -1f;
        float signY = dy >= 0f ? 1f : -1f;
        float w = Math.max(Math.abs(dx), Math.abs(dy) * aspect);

        float roomW = signX > 0f ? imageWidth - anchorX : anchorX;
        float roomH = signY > 0f ? imageHeight - anchorY : anchorY;
        w = Math.min(w, Math.min(roomW, roomH * aspect));
        float minW = Math.max(minSide, minSide * aspect);
        w = Math.max(w, Math.min(minW, Math.min(roomW, roomH * aspect)));
        float h = w / aspect;

        float x2 = anchorX + signX * w;
        float y2 = anchorY + signY * h;
        return new float[] {
                Math.min(anchorX, x2), Math.min(anchorY, y2),
                Math.max(anchorX, x2), Math.max(anchorY, y2)};
    }

    public static float clamp(float value, float min, float max) {
        if (max < min) return min;
        return Math.max(min, Math.min(max, value));
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
