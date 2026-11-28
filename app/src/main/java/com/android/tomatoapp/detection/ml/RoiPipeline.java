package com.android.tomatoapp.detection.ml;

import android.graphics.Bitmap;
import android.graphics.Rect;

import com.android.tomatoapp.detection.DetectionConfig;

/**
 * One entry point for fruit and leaf scans. Crop and blur exist only in memory.
 * The photo on disk is never rewritten.
 */
public final class RoiPipeline {

    /** Supplies an ROI. Production uses {@link RoiDetector}. Tests can return null. */
    interface RoiSource {
        RoiDetector.Roi detect(Bitmap decoded);
    }

    private final RoiSource source;
    private final Runnable closer;

    public RoiPipeline() {
        RoiDetector detector = new RoiDetector();
        this.source = detector::detect;
        this.closer = detector::close;
    }

    RoiPipeline(RoiSource source) {
        this.source = source;
        this.closer = () -> { };
    }

    public void close() {
        closer.run();
    }

    /**
     * Detects the ROI, square-crops, measures luminance on the plain crop, then blurs when enabled.
     * The returned bitmap is square and is the bitmap the model should see.
     */
    public RoiInput prepare(Bitmap decoded) {
        if (decoded == null) throw new IllegalArgumentException("decoded == null");
        RoiDetector.Roi roi = null;
        try {
            roi = source.detect(decoded);
        } catch (Throwable ignored) {
            roi = null;
        }
        boolean cropUsed = DetectionConfig.ROI_CROP_ENABLED && roi != null && roi.rect != null;
        Rect subject = cropUsed ? roi.rect : null;
        float padding = cropUsed ? DetectionConfig.ROI_PADDING : 0f;
        Bitmap plain = ImagePrep.squareCrop(decoded, subject, padding);
        float luminance = meanLuminance(plain);
        int side = plain.getWidth();
        boolean moveCloser = cropUsed && side < 224;
        Bitmap output = plain;
        boolean blurred = false;
        if (DetectionConfig.ROI_BLUR_ENABLED && roi != null && roi.mask != null) {
            try {
                float[] aligned = alignMask(decoded, plain, roi, subject, padding);
                Bitmap mixed = applyRoiBlur(plain, aligned, plain.getWidth(), plain.getHeight());
                if (mixed != null && mixed != plain) {
                    output = mixed;
                    blurred = true;
                    if (plain != decoded && !plain.isRecycled()) plain.recycle();
                }
            } catch (Throwable ignored) {
                output = plain;
                blurred = false;
            }
        }
        Rect rect = roi == null || roi.rect == null ? null : new Rect(roi.rect);
        return new RoiInput(output, luminance, rect, cropUsed, blurred, moveCloser);
    }

    /**
     * Blurs the crop background. Pixels whose dilated mask is at least 0.5 are copied unchanged.
     * Returns {@code crop} itself when the subject covers under 10% or over 95% of the crop.
     */
    static Bitmap applyRoiBlur(Bitmap crop, float[] mask, int maskW, int maskH) {
        int w = crop.getWidth();
        int h = crop.getHeight();
        if (mask == null || maskW != w || maskH != h || mask.length < w * h) {
            throw new IllegalArgumentException("ROI mask size");
        }
        int n = w * h;
        int subject = 0;
        for (int i = 0; i < n; i++) {
            if (mask[i] >= 0.5f) subject++;
        }
        float coverage = subject / (float) n;
        if (coverage < 0.10f || coverage > 0.95f) return crop;

        int dilateRadius = Math.round(DetectionConfig.ROI_MASK_DILATE_FRACTION * w);
        float[] dilated = dilate(mask, w, h, dilateRadius);
        int featherRadius = Math.round(DetectionConfig.ROI_MASK_FEATHER_FRACTION * w);
        float[] feather = boxBlur(dilated, w, h, featherRadius);

        int blurRadius = Math.round(DetectionConfig.ROI_BLUR_RADIUS_FRACTION * w);
        int[] pixels = new int[n];
        crop.getPixels(pixels, 0, w, 0, 0, w, h);
        int[] blurred = boxBlurPixels(pixels, w, h, blurRadius);
        int[] out = new int[n];
        for (int i = 0; i < n; i++) {
            if (dilated[i] >= 0.5f) {
                out[i] = pixels[i];
                continue;
            }
            float weight = feather[i];
            if (weight < 0f) weight = 0f;
            if (weight > 1f) weight = 1f;
            out[i] = blend(pixels[i], blurred[i], weight);
        }
        Bitmap result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        result.setPixels(out, 0, w, 0, 0, w, h);
        return result;
    }

    private static float[] alignMask(Bitmap decoded, Bitmap crop, RoiDetector.Roi roi,
                                     Rect subject, float padding) {
        int imgW = decoded.getWidth();
        int imgH = decoded.getHeight();
        int outW = crop.getWidth();
        int outH = crop.getHeight();
        float[] aligned = new float[outW * outH];
        int centerX;
        int centerY;
        int side;
        if (subject == null) {
            side = Math.min(imgW, imgH);
            centerX = imgW / 2;
            centerY = imgH / 2;
        } else {
            int longer = Math.max(Math.abs(subject.width()), Math.abs(subject.height()));
            side = Math.round(longer * (1f + padding));
            if (side < 1) side = 1;
            centerX = subject.centerX();
            centerY = subject.centerY();
        }
        if (side > Math.min(imgW, imgH)) {
            int canvas = Math.max(1, side);
            float scale = Math.min(canvas / (float) imgW, canvas / (float) imgH);
            int drawW = Math.max(1, Math.round(imgW * scale));
            int drawH = Math.max(1, Math.round(imgH * scale));
            int offsetX = (canvas - drawW) / 2;
            int offsetY = (canvas - drawH) / 2;
            for (int y = 0; y < outH; y++) {
                for (int x = 0; x < outW; x++) {
                    if (x < offsetX || y < offsetY || x >= offsetX + drawW || y >= offsetY + drawH) {
                        continue;
                    }
                    float srcX = (x + 0.5f - offsetX) / scale;
                    float srcY = (y + 0.5f - offsetY) / scale;
                    aligned[y * outW + x] = sample(roi, imgW, imgH, srcX, srcY);
                }
            }
            return aligned;
        }
        int left = centerX - side / 2;
        int top = centerY - side / 2;
        if (left < 0) left = 0;
        if (top < 0) top = 0;
        if (left + side > imgW) left = imgW - side;
        if (top + side > imgH) top = imgH - side;
        for (int y = 0; y < outH; y++) {
            for (int x = 0; x < outW; x++) {
                aligned[y * outW + x] = sample(roi, imgW, imgH, left + x + 0.5f, top + y + 0.5f);
            }
        }
        return aligned;
    }

    private static float sample(RoiDetector.Roi roi, int imgW, int imgH, float srcX, float srcY) {
        float mx = srcX * roi.maskWidth / (float) imgW - 0.5f;
        float my = srcY * roi.maskHeight / (float) imgH - 0.5f;
        return bilinear(roi.mask, roi.maskWidth, roi.maskHeight, mx, my);
    }

    private static float bilinear(float[] mask, int mw, int mh, float x, float y) {
        if (mask == null || mw < 1 || mh < 1) return 0f;
        if (x < 0f) x = 0f;
        if (y < 0f) y = 0f;
        if (x > mw - 1) x = mw - 1;
        if (y > mh - 1) y = mh - 1;
        int x0 = (int) x;
        int y0 = (int) y;
        int x1 = Math.min(x0 + 1, mw - 1);
        int y1 = Math.min(y0 + 1, mh - 1);
        float tx = x - x0;
        float ty = y - y0;
        float v00 = mask[y0 * mw + x0];
        float v10 = mask[y0 * mw + x1];
        float v01 = mask[y1 * mw + x0];
        float v11 = mask[y1 * mw + x1];
        float top = v00 + (v10 - v00) * tx;
        float bottom = v01 + (v11 - v01) * tx;
        return top + (bottom - top) * ty;
    }

    static float meanLuminance(Bitmap bitmap) {
        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        int n = w * h;
        if (n == 0) return 0f;
        int[] pixels = new int[n];
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
        long total = 0;
        for (int pixel : pixels) {
            total += (299 * ((pixel >> 16) & 0xFF)
                    + 587 * ((pixel >> 8) & 0xFF)
                    + 114 * (pixel & 0xFF)) / 1000;
        }
        return (float) total / n;
    }

    private static float[] dilate(float[] src, int w, int h, int radius) {
        if (radius < 1) return src.clone();
        float[] tmp = new float[src.length];
        float[] out = new float[src.length];
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int x0 = Math.max(0, x - radius);
                int x1 = Math.min(w - 1, x + radius);
                float max = 0f;
                for (int k = x0; k <= x1; k++) {
                    if (src[row + k] > max) max = src[row + k];
                }
                tmp[row + x] = max;
            }
        }
        for (int y = 0; y < h; y++) {
            int y0 = Math.max(0, y - radius);
            int y1 = Math.min(h - 1, y + radius);
            for (int x = 0; x < w; x++) {
                float max = 0f;
                for (int k = y0; k <= y1; k++) {
                    float value = tmp[k * w + x];
                    if (value > max) max = value;
                }
                out[y * w + x] = max;
            }
        }
        return out;
    }

    /** One horizontal and one vertical pass. A zero radius returns a copy. */
    private static float[] boxBlur(float[] src, int w, int h, int radius) {
        if (radius < 1) return src.clone();
        float[] horizontal = new float[src.length];
        float[] out = new float[src.length];
        int window = radius * 2 + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            float sum = 0f;
            for (int k = -radius; k <= radius; k++) {
                sum += src[row + clampIndex(k, w)];
            }
            for (int x = 0; x < w; x++) {
                horizontal[row + x] = sum / window;
                sum -= src[row + clampIndex(x - radius, w)];
                sum += src[row + clampIndex(x + radius + 1, w)];
            }
        }
        for (int x = 0; x < w; x++) {
            float sum = 0f;
            for (int k = -radius; k <= radius; k++) {
                sum += horizontal[clampIndex(k, h) * w + x];
            }
            for (int y = 0; y < h; y++) {
                out[y * w + x] = sum / window;
                sum -= horizontal[clampIndex(y - radius, h) * w + x];
                sum += horizontal[clampIndex(y + radius + 1, h) * w + x];
            }
        }
        return out;
    }

    /** Three box passes, a pure-Java stand-in for a stack blur. RenderScript is not used. */
    private static int[] boxBlurPixels(int[] src, int w, int h, int radius) {
        int[] current = src.clone();
        if (radius < 1) return current;
        int[] tmp = new int[src.length];
        for (int pass = 0; pass < 3; pass++) {
            boxHorizontal(current, tmp, w, h, radius);
            boxVertical(tmp, current, w, h, radius);
        }
        return current;
    }

    private static void boxHorizontal(int[] src, int[] dst, int w, int h, int radius) {
        int window = radius * 2 + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            int sumR = 0;
            int sumG = 0;
            int sumB = 0;
            for (int k = -radius; k <= radius; k++) {
                int pixel = src[row + clampIndex(k, w)];
                sumR += (pixel >> 16) & 0xFF;
                sumG += (pixel >> 8) & 0xFF;
                sumB += pixel & 0xFF;
            }
            for (int x = 0; x < w; x++) {
                dst[row + x] = 0xFF000000
                        | ((sumR / window) << 16)
                        | ((sumG / window) << 8)
                        | (sumB / window);
                int remove = src[row + clampIndex(x - radius, w)];
                int add = src[row + clampIndex(x + radius + 1, w)];
                sumR += ((add >> 16) & 0xFF) - ((remove >> 16) & 0xFF);
                sumG += ((add >> 8) & 0xFF) - ((remove >> 8) & 0xFF);
                sumB += (add & 0xFF) - (remove & 0xFF);
            }
        }
    }

    private static void boxVertical(int[] src, int[] dst, int w, int h, int radius) {
        int window = radius * 2 + 1;
        for (int x = 0; x < w; x++) {
            int sumR = 0;
            int sumG = 0;
            int sumB = 0;
            for (int k = -radius; k <= radius; k++) {
                int pixel = src[clampIndex(k, h) * w + x];
                sumR += (pixel >> 16) & 0xFF;
                sumG += (pixel >> 8) & 0xFF;
                sumB += pixel & 0xFF;
            }
            for (int y = 0; y < h; y++) {
                dst[y * w + x] = 0xFF000000
                        | ((sumR / window) << 16)
                        | ((sumG / window) << 8)
                        | (sumB / window);
                int remove = src[clampIndex(y - radius, h) * w + x];
                int add = src[clampIndex(y + radius + 1, h) * w + x];
                sumR += ((add >> 16) & 0xFF) - ((remove >> 16) & 0xFF);
                sumG += ((add >> 8) & 0xFF) - ((remove >> 8) & 0xFF);
                sumB += (add & 0xFF) - (remove & 0xFF);
            }
        }
    }

    private static int blend(int original, int blurred, float mask) {
        float keep = 1f - mask;
        int r = Math.round(mask * ((original >> 16) & 0xFF) + keep * ((blurred >> 16) & 0xFF));
        int g = Math.round(mask * ((original >> 8) & 0xFF) + keep * ((blurred >> 8) & 0xFF));
        int b = Math.round(mask * (original & 0xFF) + keep * (blurred & 0xFF));
        return 0xFF000000 | (clamp8(r) << 16) | (clamp8(g) << 8) | clamp8(b);
    }

    private static int clamp8(int value) {
        if (value < 0) return 0;
        if (value > 255) return 255;
        return value;
    }

    private static int clampIndex(int index, int size) {
        if (index < 0) return 0;
        if (index >= size) return size - 1;
        return index;
    }

    public static final class RoiInput {
        public final Bitmap bitmap;
        public final float luminance;
        public final Rect roiRect;
        public final boolean cropUsed;
        public final boolean blurred;
        public final boolean moveCloser;

        RoiInput(Bitmap bitmap, float luminance, Rect roiRect,
                 boolean cropUsed, boolean blurred, boolean moveCloser) {
            this.bitmap = bitmap;
            this.luminance = luminance;
            this.roiRect = roiRect;
            this.cropUsed = cropUsed;
            this.blurred = blurred;
            this.moveCloser = moveCloser;
        }
    }
}
