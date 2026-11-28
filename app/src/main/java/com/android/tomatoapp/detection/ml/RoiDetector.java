package com.android.tomatoapp.detection.ml;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Looper;
import android.util.Log;

import com.android.tomatoapp.detection.DetectionConfig;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentationResult;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenter;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions;

import java.nio.FloatBuffer;
import java.util.concurrent.TimeUnit;

/**
 * Finds the subject ROI on the detection thread. Any failure returns null so the caller
 * can use the largest centered square. Nothing is shown to the user.
 */
public final class RoiDetector {

    private static final String TAG = "RoiDetector";
    private static final float CONFIDENCE = 0.5f;
    private static final double MIN_REGION_FRACTION = 0.02;
    private static final double MIN_BOX_FRACTION = 0.10;
    private static final double MAX_BOX_FRACTION = 0.95;

    private SubjectSegmenter segmenter;

    /**
     * Call this from {@code detectionExecutor}, never the main thread.
     * The returned mask is the downscaled confidence mask. Its rect is in full-resolution pixels.
     */
    public Roi detect(Bitmap decoded) {
        if (decoded == null) return null;
        if (Looper.getMainLooper() != null && Looper.getMainLooper().isCurrentThread()) {
            Log.d(TAG, "ROI segmentation skipped on the main thread");
            return null;
        }
        Bitmap scaled = decoded;
        boolean owned = false;
        try {
            int fullW = decoded.getWidth();
            int fullH = decoded.getHeight();
            if (fullW < 1 || fullH < 1) return null;
            int maxSide = Math.max(fullW, fullH);
            if (maxSide > DetectionConfig.ROI_SEGMENTATION_MAX_SIDE) {
                float scale = DetectionConfig.ROI_SEGMENTATION_MAX_SIDE / (float) maxSide;
                int nw = Math.max(1, Math.round(fullW * scale));
                int nh = Math.max(1, Math.round(fullH * scale));
                scaled = Bitmap.createScaledBitmap(decoded, nw, nh, true);
                owned = scaled != decoded;
            }
            SubjectSegmenter client = client();
            if (client == null) return null;
            InputImage image = InputImage.fromBitmap(scaled, 0);
            SubjectSegmentationResult result = Tasks.await(
                    client.process(image),
                    DetectionConfig.ROI_SEGMENTATION_TIMEOUT_MS,
                    TimeUnit.MILLISECONDS);
            if (result == null) return null;
            FloatBuffer buffer = result.getForegroundConfidenceMask();
            if (buffer == null) return null;
            int maskW = scaled.getWidth();
            int maskH = scaled.getHeight();
            float[] mask = new float[maskW * maskH];
            buffer.rewind();
            if (buffer.remaining() < mask.length) return null;
            buffer.get(mask, 0, mask.length);
            return fromConfidenceMask(mask, maskW, maskH, fullW, fullH);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            Log.d(TAG, "ROI segmentation interrupted");
            return null;
        } catch (Exception e) {
            Log.d(TAG, "ROI segmentation unavailable, using centered square");
            return null;
        } finally {
            if (owned && scaled != null && !scaled.isRecycled()) scaled.recycle();
        }
    }

    public void close() {
        SubjectSegmenter local;
        synchronized (this) {
            local = segmenter;
            segmenter = null;
        }
        if (local == null) return;
        try {
            local.close();
        } catch (Exception ignored) {
            // Closing a missing module must not fail the screen.
        }
    }

    private SubjectSegmenter client() {
        synchronized (this) {
            if (segmenter != null) return segmenter;
            try {
                SubjectSegmenterOptions options = new SubjectSegmenterOptions.Builder()
                        .enableForegroundConfidenceMask()
                        .build();
                segmenter = SubjectSegmentation.getClient(options);
                return segmenter;
            } catch (Exception e) {
                Log.d(TAG, "ROI segmenter unavailable, using centered square");
                return null;
            }
        }
    }

    /**
     * Union of connected regions whose confidence is above 0.5, ignoring regions under 2% of the mask.
     * Returns null when that box is under 10% or over 95% of the full image.
     * A slight dilation is applied after the area check. {@code ROI_PADDING} is applied later by
     * {@link ImagePrep#squareCrop}, so it is not baked into this rect.
     */
    static Roi fromConfidenceMask(float[] mask, int maskW, int maskH, int fullW, int fullH) {
        if (mask == null || maskW < 1 || maskH < 1 || fullW < 1 || fullH < 1) return null;
        int n = maskW * maskH;
        if (mask.length < n) return null;

        boolean[] seen = new boolean[n];
        int[] stack = new int[n];
        int unionL = maskW;
        int unionT = maskH;
        int unionR = 0;
        int unionB = 0;
        boolean any = false;
        double minRegion = MIN_REGION_FRACTION * n;

        for (int start = 0; start < n; start++) {
            if (seen[start] || mask[start] <= CONFIDENCE) continue;
            int sp = 0;
            seen[start] = true;
            stack[sp++] = start;
            int area = 0;
            int left = maskW;
            int top = maskH;
            int right = 0;
            int bottom = 0;
            while (sp > 0) {
                int p = stack[--sp];
                area++;
                int x = p % maskW;
                int y = p / maskW;
                if (x < left) left = x;
                if (y < top) top = y;
                if (x + 1 > right) right = x + 1;
                if (y + 1 > bottom) bottom = y + 1;
                sp = push(mask, seen, stack, sp, maskW, maskH, x - 1, y);
                sp = push(mask, seen, stack, sp, maskW, maskH, x + 1, y);
                sp = push(mask, seen, stack, sp, maskW, maskH, x, y - 1);
                sp = push(mask, seen, stack, sp, maskW, maskH, x, y + 1);
            }
            if (area < minRegion) continue;
            any = true;
            if (left < unionL) unionL = left;
            if (top < unionT) unionT = top;
            if (right > unionR) unionR = right;
            if (bottom > unionB) unionB = bottom;
        }
        if (!any) return null;

        float scaleX = fullW / (float) maskW;
        float scaleY = fullH / (float) maskH;
        int left = clamp(Math.round(unionL * scaleX), 0, fullW);
        int top = clamp(Math.round(unionT * scaleY), 0, fullH);
        int right = clamp(Math.round(unionR * scaleX), 0, fullW);
        int bottom = clamp(Math.round(unionB * scaleY), 0, fullH);
        if (right <= left || bottom <= top) return null;

        double fraction = ((long) (right - left) * (long) (bottom - top)) / (double) ((long) fullW * fullH);
        if (fraction < MIN_BOX_FRACTION || fraction > MAX_BOX_FRACTION) return null;

        int grow = Math.max(1, Math.round(0.02f * Math.max(right - left, bottom - top)));
        left = Math.max(0, left - grow);
        top = Math.max(0, top - grow);
        right = Math.min(fullW, right + grow);
        bottom = Math.min(fullH, bottom + grow);
        if (right <= left || bottom <= top) return null;
        return new Roi(new Rect(left, top, right, bottom), mask, maskW, maskH);
    }

    private static int push(float[] mask, boolean[] seen, int[] stack, int sp,
                            int maskW, int maskH, int x, int y) {
        if (x < 0 || y < 0 || x >= maskW || y >= maskH) return sp;
        int q = y * maskW + x;
        if (seen[q] || mask[q] <= CONFIDENCE) return sp;
        seen[q] = true;
        stack[sp] = q;
        return sp + 1;
    }

    private static int clamp(int value, int min, int max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }

    /** ROI in full-resolution pixels, plus the soft confidence mask at segmentation resolution. */
    public static final class Roi {
        public final Rect rect;
        public final float[] mask;
        public final int maskWidth;
        public final int maskHeight;

        Roi(Rect rect, float[] mask, int maskWidth, int maskHeight) {
            this.rect = rect;
            this.mask = mask;
            this.maskWidth = maskWidth;
            this.maskHeight = maskHeight;
        }
    }
}
