package com.android.tomatoapp.detection.yolo;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/**
 * Decodes a photo the way the detectors and the results screen both need it: upright
 * (EXIF orientation applied) and with the longer side at least {@code minLongSide} pixels.
 * Using one loader for both keeps the boxes aligned with the picture that is shown.
 */
public final class UprightImageLoader {

    private UprightImageLoader() { }

    /** Accepts a content:// or file:// URI string, or a plain file path. */
    public static Bitmap decode(Context context, String uriOrPath, int minLongSide) throws IOException {
        if (uriOrPath == null || uriOrPath.isEmpty()) return null;
        Uri uri = uriOrPath.contains("://") ? Uri.parse(uriOrPath) : Uri.fromFile(new File(uriOrPath));
        return decode(context, uri, minLongSide);
    }

    /**
     * Width and height of the photo as it looks upright (EXIF orientation applied), read without
     * decoding the pixels. Returns null when the file cannot be read or is not an image.
     */
    public static int[] readUprightSize(Context context, Uri uri) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
            if (stream == null) return null;
            BitmapFactory.decodeStream(stream, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

        int orientation = ExifInterface.ORIENTATION_NORMAL;
        try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
            if (stream != null) {
                orientation = new ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            }
        } catch (IOException ignored) {
            // No readable EXIF: treat the pixels as upright.
        }
        boolean swap = orientation == ExifInterface.ORIENTATION_ROTATE_90
                || orientation == ExifInterface.ORIENTATION_ROTATE_270
                || orientation == ExifInterface.ORIENTATION_TRANSPOSE
                || orientation == ExifInterface.ORIENTATION_TRANSVERSE;
        return swap ? new int[] {bounds.outHeight, bounds.outWidth}
                : new int[] {bounds.outWidth, bounds.outHeight};
    }

    /** Returns null when the file cannot be read or is not an image. */
    public static Bitmap decode(Context context, Uri uri, int minLongSide) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
            if (stream == null) return null;
            BitmapFactory.decodeStream(stream, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, minLongSide);
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bitmap;
        try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
            if (stream == null) return null;
            bitmap = BitmapFactory.decodeStream(stream, null, options);
        }
        if (bitmap == null) return null;

        int orientation = ExifInterface.ORIENTATION_NORMAL;
        try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
            if (stream != null) {
                orientation = new ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            }
        } catch (IOException ignored) {
            // No readable EXIF: treat the pixels as upright.
        }
        return applyOrientation(bitmap, orientation);
    }

    /**
     * Largest power-of-two sample size that still leaves the longer side at or above
     * {@code minLongSide}. A photo already smaller than that is not scaled.
     */
    public static int sampleSize(int width, int height, int minLongSide) {
        int longSide = Math.max(width, height);
        int sample = 1;
        while (longSide / (sample * 2) >= minLongSide) sample *= 2;
        return sample;
    }

    public static Bitmap applyOrientation(Bitmap bitmap, int orientation) {
        Matrix matrix = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.postRotate(90);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.postRotate(180);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.postRotate(270);
                break;
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.setScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.setScale(1, -1);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                matrix.setRotate(90);
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.setRotate(270);
                matrix.postScale(-1, 1);
                break;
            default:
                return bitmap;
        }
        Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(),
                matrix, true);
        if (rotated != bitmap) bitmap.recycle();
        return rotated;
    }

    /**
     * Mean luminance (0..255) of a sparse pixel grid. Used for the dark / overexposed check.
     */
    public static float meanLuminance(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int stepX = Math.max(1, width / 64);
        int stepY = Math.max(1, height / 64);
        long total = 0;
        int count = 0;
        for (int y = 0; y < height; y += stepY) {
            for (int x = 0; x < width; x += stepX) {
                int pixel = bitmap.getPixel(x, y);
                total += (299 * ((pixel >> 16) & 0xFF)
                        + 587 * ((pixel >> 8) & 0xFF)
                        + 114 * (pixel & 0xFF)) / 1000;
                count++;
            }
        }
        return count == 0 ? 0f : (float) total / count;
    }
}
