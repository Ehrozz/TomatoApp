package com.android.tomatoapp.detection.ml;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;

/**
 * In-memory square prep for model input. Photos on disk are never rewritten.
 * A non-square photo is cropped or letterboxed. It is never stretched.
 */
public final class ImagePrep {

    /** Neutral gray bars when the subject does not fill the square. */
    public static final int FILL_COLOR = 0xFF808080;

    private ImagePrep() { }

    /**
     * @param subjectOrNull null selects the largest centered square
     * @param paddingFraction extra margin around the subject, as a fraction of its longer side
     */
    public static Bitmap squareCrop(Bitmap src, Rect subjectOrNull, float paddingFraction) {
        if (src == null) throw new IllegalArgumentException("src == null");
        int imgW = src.getWidth();
        int imgH = src.getHeight();
        if (imgW < 1 || imgH < 1) throw new IllegalArgumentException("empty bitmap");

        int centerX;
        int centerY;
        int side;
        if (subjectOrNull == null) {
            side = Math.min(imgW, imgH);
            centerX = imgW / 2;
            centerY = imgH / 2;
        } else {
            int longer = Math.max(Math.abs(subjectOrNull.width()), Math.abs(subjectOrNull.height()));
            side = Math.round(longer * (1f + paddingFraction));
            if (side < 1) side = 1;
            centerX = subjectOrNull.centerX();
            centerY = subjectOrNull.centerY();
        }

        if (side > Math.min(imgW, imgH)) {
            return letterbox(src, side);
        }

        int left = centerX - side / 2;
        int top = centerY - side / 2;
        if (left < 0) left = 0;
        if (top < 0) top = 0;
        if (left + side > imgW) left = imgW - side;
        if (top + side > imgH) top = imgH - side;
        if (left == 0 && top == 0 && side == imgW && side == imgH) {
            return src;
        }
        return Bitmap.createBitmap(src, left, top, side, side);
    }

    /** Scales a square bitmap to the model size. A non-square target is letterboxed, not stretched. */
    public static Bitmap toModelSize(Bitmap square, int width, int height) {
        if (square == null) throw new IllegalArgumentException("square == null");
        if (square.getWidth() != square.getHeight()) {
            throw new IllegalArgumentException("toModelSize requires a square source");
        }
        if (width < 1 || height < 1) throw new IllegalArgumentException("model size");
        if (square.getWidth() == width && square.getHeight() == height) return square;
        if (width == height) {
            return Bitmap.createScaledBitmap(square, width, height, true);
        }
        Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(FILL_COLOR);
        float scale = Math.min(width / (float) square.getWidth(), height / (float) square.getHeight());
        int drawW = Math.max(1, Math.round(square.getWidth() * scale));
        int drawH = Math.max(1, Math.round(square.getHeight() * scale));
        Bitmap scaled = Bitmap.createScaledBitmap(square, drawW, drawH, true);
        canvas.drawBitmap(scaled, (width - drawW) / 2f, (height - drawH) / 2f, null);
        if (scaled != square) scaled.recycle();
        return out;
    }

    /** Fits the whole image inside a square of {@code canvasSide}. Uniform scale only. */
    private static Bitmap letterbox(Bitmap src, int canvasSide) {
        int side = Math.max(1, canvasSide);
        Bitmap out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(FILL_COLOR);
        float scale = Math.min(side / (float) src.getWidth(), side / (float) src.getHeight());
        int drawW = Math.max(1, Math.round(src.getWidth() * scale));
        int drawH = Math.max(1, Math.round(src.getHeight() * scale));
        Bitmap scaled = src;
        boolean owned = false;
        if (drawW != src.getWidth() || drawH != src.getHeight()) {
            scaled = Bitmap.createScaledBitmap(src, drawW, drawH, true);
            owned = scaled != src;
        }
        canvas.drawBitmap(scaled, (side - drawW) / 2f, (side - drawH) / 2f, null);
        if (owned) scaled.recycle();
        return out;
    }
}
