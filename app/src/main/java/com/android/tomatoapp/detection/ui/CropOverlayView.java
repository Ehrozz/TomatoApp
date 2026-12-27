package com.android.tomatoapp.detection.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

/**
 * Shows a photo with a draggable crop frame: corner and edge handles, a dimmed outside, and a
 * 3x3 grid while dragging. The frame lives in image pixels of the (rotated) preview, so
 * {@link #getNormalizedCrop()} applies equally to the preview and the full-resolution photo.
 *
 * <p>With a locked ratio only the corners resize the frame. The photo is always shown whole,
 * fit to the view, so what the user sees is exactly what can be cropped.
 */
public class CropOverlayView extends View {

    public interface Listener {
        void onCropChanged();
    }

    private static final int HANDLE_NONE = 0;
    private static final int HANDLE_MOVE = 1;
    private static final int HANDLE_TL = 2;
    private static final int HANDLE_TR = 3;
    private static final int HANDLE_BL = 4;
    private static final int HANDLE_BR = 5;
    private static final int HANDLE_L = 6;
    private static final int HANDLE_T = 7;
    private static final int HANDLE_R = 8;
    private static final int HANDLE_B = 9;

    /** Smallest frame side as a share of the shorter image side. */
    private static final float MIN_SIDE_FRACTION = 0.06f;

    private final Paint imagePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint dimPaint = new Paint();
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private Bitmap source;
    private Bitmap display;
    private int rotation;
    private float imageWidth;
    private float imageHeight;
    /** Crop frame in image pixels: left, top, right, bottom. */
    private final float[] crop = new float[4];
    private int aspectMode;

    private float scale = 1f;
    private float offsetX;
    private float offsetY;
    private final float density;

    private int activeHandle = HANDLE_NONE;
    private float lastX;
    private float lastY;
    private boolean dragging;
    @Nullable
    private Listener listener;

    public CropOverlayView(Context context) {
        this(context, null);
    }

    public CropOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        dimPaint.setColor(Color.argb(150, 0, 0, 0));
        borderPaint.setColor(Color.WHITE);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1.5f * density);
        gridPaint.setColor(Color.argb(110, 255, 255, 255));
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f * density);
        cornerPaint.setColor(Color.WHITE);
        cornerPaint.setStyle(Paint.Style.STROKE);
        cornerPaint.setStrokeWidth(4f * density);
        cornerPaint.setStrokeCap(Paint.Cap.SQUARE);
        edgePaint.setColor(Color.WHITE);
        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(4f * density);
        edgePaint.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setListener(@Nullable Listener listener) {
        this.listener = listener;
    }

    /** Sets the (already upright) preview. The frame starts around the whole photo. */
    public void setImage(Bitmap preview) {
        source = preview;
        rotation = 0;
        aspectMode = 0;
        applyRotation();
        resetFrame();
        notifyChanged();
        invalidate();
    }

    public boolean hasImage() {
        return display != null;
    }

    /** Clockwise rotation applied so far: 0, 90, 180 or 270. */
    public int getRotation90() {
        return rotation;
    }

    public int getAspectMode() {
        return aspectMode;
    }

    /** Frame as {left, top, right, bottom}, each 0..1 of the rotated, upright photo. */
    public float[] getNormalizedCrop() {
        return new float[] {
                crop[0] / imageWidth, crop[1] / imageHeight,
                crop[2] / imageWidth, crop[3] / imageHeight};
    }

    /** Size of the rotated photo in preview pixels. */
    public int[] getRotatedPreviewSize() {
        return new int[] {Math.round(imageWidth), Math.round(imageHeight)};
    }

    /** 0 = free, 1 = square, 2 = 4:3 (3:4 for a portrait photo). */
    public void setAspectMode(int mode) {
        if (display == null) return;
        aspectMode = mode;
        float aspect = CropMath.aspectFor(mode, imageWidth, imageHeight);
        if (aspect > 0f) {
            float[] fitted = CropMath.fitAspect(crop, aspect, imageWidth, imageHeight);
            System.arraycopy(fitted, 0, crop, 0, 4);
        }
        notifyChanged();
        invalidate();
    }

    public void rotateClockwise() {
        if (display == null) return;
        float[] normalized = CropMath.rotateClockwise(getNormalizedCrop());
        rotation = (rotation + 90) % 360;
        applyRotation();
        crop[0] = normalized[0] * imageWidth;
        crop[1] = normalized[1] * imageHeight;
        crop[2] = normalized[2] * imageWidth;
        crop[3] = normalized[3] * imageHeight;
        float aspect = CropMath.aspectFor(aspectMode, imageWidth, imageHeight);
        if (aspect > 0f) {
            float[] fitted = CropMath.fitAspect(crop, aspect, imageWidth, imageHeight);
            System.arraycopy(fitted, 0, crop, 0, 4);
        }
        notifyChanged();
        invalidate();
    }

    /** Back to the untouched photo: no rotation, free ratio, frame around everything. */
    public void reset() {
        if (source == null) return;
        rotation = 0;
        aspectMode = 0;
        applyRotation();
        resetFrame();
        notifyChanged();
        invalidate();
    }

    private void applyRotation() {
        if (source == null) return;
        Bitmap previous = display;
        if (rotation == 0) {
            display = source;
        } else {
            Matrix matrix = new Matrix();
            matrix.postRotate(rotation);
            display = Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(),
                    matrix, true);
        }
        if (previous != null && previous != source && previous != display) previous.recycle();
        imageWidth = display.getWidth();
        imageHeight = display.getHeight();
    }

    private void resetFrame() {
        crop[0] = 0f;
        crop[1] = 0f;
        crop[2] = imageWidth;
        crop[3] = imageHeight;
    }

    private void notifyChanged() {
        if (listener != null) listener.onCropChanged();
    }

    // ------------------------------------------------------------------ layout and drawing

    private void computeFit() {
        float pad = 12f * density;
        float availW = Math.max(1f, getWidth() - 2 * pad);
        float availH = Math.max(1f, getHeight() - 2 * pad);
        scale = Math.min(availW / imageWidth, availH / imageHeight);
        offsetX = (getWidth() - imageWidth * scale) / 2f;
        offsetY = (getHeight() - imageHeight * scale) / 2f;
    }

    private float toViewX(float x) {
        return offsetX + x * scale;
    }

    private float toViewY(float y) {
        return offsetY + y * scale;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (display == null) return;
        computeFit();

        RectF image = new RectF(toViewX(0), toViewY(0), toViewX(imageWidth), toViewY(imageHeight));
        canvas.drawBitmap(display, null, image, imagePaint);

        float l = toViewX(crop[0]);
        float t = toViewY(crop[1]);
        float r = toViewX(crop[2]);
        float b = toViewY(crop[3]);

        // Dim everything outside the frame, inside the photo.
        canvas.drawRect(image.left, image.top, image.right, t, dimPaint);
        canvas.drawRect(image.left, b, image.right, image.bottom, dimPaint);
        canvas.drawRect(image.left, t, l, b, dimPaint);
        canvas.drawRect(r, t, image.right, b, dimPaint);

        canvas.drawRect(l, t, r, b, borderPaint);
        if (dragging) {
            float w3 = (r - l) / 3f;
            float h3 = (b - t) / 3f;
            for (int i = 1; i <= 2; i++) {
                canvas.drawLine(l + w3 * i, t, l + w3 * i, b, gridPaint);
                canvas.drawLine(l, t + h3 * i, r, t + h3 * i, gridPaint);
            }
        }

        float arm = Math.min(22f * density, Math.min(r - l, b - t) / 3f);
        // Corner brackets.
        canvas.drawLine(l, t, l + arm, t, cornerPaint);
        canvas.drawLine(l, t, l, t + arm, cornerPaint);
        canvas.drawLine(r, t, r - arm, t, cornerPaint);
        canvas.drawLine(r, t, r, t + arm, cornerPaint);
        canvas.drawLine(l, b, l + arm, b, cornerPaint);
        canvas.drawLine(l, b, l, b - arm, cornerPaint);
        canvas.drawLine(r, b, r - arm, b, cornerPaint);
        canvas.drawLine(r, b, r, b - arm, cornerPaint);

        if (aspectMode == 0) {
            float half = Math.min(14f * density, Math.min(r - l, b - t) / 6f);
            float cx = (l + r) / 2f;
            float cy = (t + b) / 2f;
            canvas.drawLine(cx - half, t, cx + half, t, edgePaint);
            canvas.drawLine(cx - half, b, cx + half, b, edgePaint);
            canvas.drawLine(l, cy - half, l, cy + half, edgePaint);
            canvas.drawLine(r, cy - half, r, cy + half, edgePaint);
        }
    }

    // ------------------------------------------------------------------ touch

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (display == null) return false;
        float x = event.getX();
        float y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                computeFit();
                activeHandle = hitTest(x, y);
                if (activeHandle == HANDLE_NONE) return false;
                lastX = x;
                lastY = y;
                dragging = true;
                getParent().requestDisallowInterceptTouchEvent(true);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (activeHandle == HANDLE_NONE) return false;
                drag(x, y);
                lastX = x;
                lastY = y;
                notifyChanged();
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                activeHandle = HANDLE_NONE;
                invalidate();
                return true;
            default:
                return true;
        }
    }

    private int hitTest(float x, float y) {
        float l = toViewX(crop[0]);
        float t = toViewY(crop[1]);
        float r = toViewX(crop[2]);
        float b = toViewY(crop[3]);
        float slop = 30f * density;

        // Corners first, so they win over the edges and the inside.
        if (near(x, y, l, t, slop)) return HANDLE_TL;
        if (near(x, y, r, t, slop)) return HANDLE_TR;
        if (near(x, y, l, b, slop)) return HANDLE_BL;
        if (near(x, y, r, b, slop)) return HANDLE_BR;

        if (aspectMode == 0) {
            boolean withinX = x > l && x < r;
            boolean withinY = y > t && y < b;
            // Edge zone, limited to a third of the frame so a small frame can still be moved.
            float zoneX = Math.min(slop, (r - l) / 3f);
            float zoneY = Math.min(slop, (b - t) / 3f);
            if (withinY && Math.abs(x - l) <= zoneX) return HANDLE_L;
            if (withinY && Math.abs(x - r) <= zoneX) return HANDLE_R;
            if (withinX && Math.abs(y - t) <= zoneY) return HANDLE_T;
            if (withinX && Math.abs(y - b) <= zoneY) return HANDLE_B;
        }
        if (x >= l && x <= r && y >= t && y <= b) return HANDLE_MOVE;
        return HANDLE_NONE;
    }

    private boolean near(float x, float y, float px, float py, float slop) {
        float dx = x - px;
        float dy = y - py;
        return dx * dx + dy * dy <= slop * slop;
    }

    private void drag(float x, float y) {
        float imgX = CropMath.clamp((x - offsetX) / scale, 0f, imageWidth);
        float imgY = CropMath.clamp((y - offsetY) / scale, 0f, imageHeight);
        float minSide = Math.max(1f, Math.min(imageWidth, imageHeight) * MIN_SIDE_FRACTION);

        if (activeHandle == HANDLE_MOVE) {
            float dx = (x - lastX) / scale;
            float dy = (y - lastY) / scale;
            float w = crop[2] - crop[0];
            float h = crop[3] - crop[1];
            float left = CropMath.clamp(crop[0] + dx, 0f, imageWidth - w);
            float top = CropMath.clamp(crop[1] + dy, 0f, imageHeight - h);
            crop[0] = left;
            crop[1] = top;
            crop[2] = left + w;
            crop[3] = top + h;
            return;
        }

        float aspect = CropMath.aspectFor(aspectMode, imageWidth, imageHeight);
        boolean corner = activeHandle >= HANDLE_TL && activeHandle <= HANDLE_BR;
        if (aspect > 0f && corner) {
            float anchorX = (activeHandle == HANDLE_TL || activeHandle == HANDLE_BL) ? crop[2] : crop[0];
            float anchorY = (activeHandle == HANDLE_TL || activeHandle == HANDLE_TR) ? crop[3] : crop[1];
            float[] next = CropMath.dragCornerWithAspect(anchorX, anchorY, imgX, imgY, aspect,
                    imageWidth, imageHeight, minSide);
            System.arraycopy(next, 0, crop, 0, 4);
            return;
        }

        switch (activeHandle) {
            case HANDLE_TL:
                crop[0] = Math.min(imgX, crop[2] - minSide);
                crop[1] = Math.min(imgY, crop[3] - minSide);
                break;
            case HANDLE_TR:
                crop[2] = Math.max(imgX, crop[0] + minSide);
                crop[1] = Math.min(imgY, crop[3] - minSide);
                break;
            case HANDLE_BL:
                crop[0] = Math.min(imgX, crop[2] - minSide);
                crop[3] = Math.max(imgY, crop[1] + minSide);
                break;
            case HANDLE_BR:
                crop[2] = Math.max(imgX, crop[0] + minSide);
                crop[3] = Math.max(imgY, crop[1] + minSide);
                break;
            case HANDLE_L:
                crop[0] = Math.min(imgX, crop[2] - minSide);
                break;
            case HANDLE_R:
                crop[2] = Math.max(imgX, crop[0] + minSide);
                break;
            case HANDLE_T:
                crop[1] = Math.min(imgY, crop[3] - minSide);
                break;
            case HANDLE_B:
                crop[3] = Math.max(imgY, crop[1] + minSide);
                break;
            default:
                break;
        }
        // A frame pushed past the edge by the minimum size stays inside the photo.
        crop[0] = CropMath.clamp(crop[0], 0f, imageWidth - minSide);
        crop[1] = CropMath.clamp(crop[1], 0f, imageHeight - minSide);
        crop[2] = CropMath.clamp(crop[2], minSide, imageWidth);
        crop[3] = CropMath.clamp(crop[3], minSide, imageHeight);
    }
}
