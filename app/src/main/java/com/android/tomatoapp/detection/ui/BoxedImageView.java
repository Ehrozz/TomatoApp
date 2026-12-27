package com.android.tomatoapp.detection.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.util.TypedValue;

import androidx.appcompat.widget.AppCompatImageView;

import com.android.tomatoapp.detection.ScanBox;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * An ImageView that draws detection boxes over the photo.
 *
 * <p>Boxes are normalized (0..1) to the upright photo. They are mapped through the same
 * fit-center scale and offset the photo is drawn with, so they stay on the right spot at any
 * view size. The image must be the upright (EXIF-corrected) photo; this view always draws it
 * fit-center, whatever scale type is set in XML.
 *
 * <p>Captions are placed after every outline is drawn. A caption that would cover another one
 * moves, so two detections on the same fruit stay readable.
 */
public class BoxedImageView extends AppCompatImageView {

    private static final int COLOR_INFO = 0xFF1E88E5;
    private static final int COLOR_OK = 0xFF2E9E4F;
    private static final int COLOR_WARN = 0xFFF28C1E;
    private static final int COLOR_ALERT = 0xFFD93025;

    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelBackground = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float labelPadding;
    private final float labelGap;
    private List<ScanBox> boxes = Collections.emptyList();

    public BoxedImageView(Context context) {
        this(context, null);
    }

    public BoxedImageView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public BoxedImageView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setScaleType(ScaleType.FIT_CENTER);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(2f));
        labelBackground.setStyle(Paint.Style.FILL);
        labelText.setColor(0xFFFFFFFF);
        labelText.setTextSize(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 11f, getResources().getDisplayMetrics()));
        labelText.setFakeBoldText(true);
        labelPadding = dp(3f);
        labelGap = dp(2f);
    }

    /** Boxes to draw, normalized to the upright photo. Null or empty clears them. */
    public void setBoxes(List<ScanBox> newBoxes) {
        boxes = newBoxes == null ? Collections.<ScanBox>emptyList() : new ArrayList<>(newBoxes);
        invalidate();
    }

    @Override
    public void setScaleType(ScaleType scaleType) {
        // Box mapping assumes fit-center.
        super.setScaleType(ScaleType.FIT_CENTER);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        Drawable drawable = getDrawable();
        if (boxes.isEmpty() || drawable == null) return;
        int dw = drawable.getIntrinsicWidth();
        int dh = drawable.getIntrinsicHeight();
        if (dw <= 0 || dh <= 0) return;

        float contentW = getWidth() - getPaddingLeft() - getPaddingRight();
        float contentH = getHeight() - getPaddingTop() - getPaddingBottom();
        if (contentW <= 0f || contentH <= 0f) return;
        float scale = Math.min(contentW / dw, contentH / dh);
        float shownW = dw * scale;
        float shownH = dh * scale;
        float originX = getPaddingLeft() + (contentW - shownW) / 2f;
        float originY = getPaddingTop() + (contentH - shownH) / 2f;
        float photoRight = originX + shownW;
        float photoBottom = originY + shownH;

        canvas.save();
        canvas.clipRect(originX, originY, photoRight, photoBottom);
        Paint.FontMetrics metrics = labelText.getFontMetrics();
        float textHeight = metrics.descent - metrics.ascent;
        float labelHeight = textHeight + labelPadding;

        int count = boxes.size();
        float[] boxLeft = new float[count];
        float[] boxTop = new float[count];
        float[] boxRight = new float[count];
        float[] boxBottom = new float[count];
        float[] labelWidth = new float[count];
        float[] heights = new float[count];
        String[] captions = new String[count];

        // Outlines first, so a later box cannot cover an earlier caption.
        for (int i = 0; i < count; i++) {
            ScanBox box = boxes.get(i);
            boxLeft[i] = originX + box.left * shownW;
            boxTop[i] = originY + box.top * shownH;
            boxRight[i] = originX + box.right * shownW;
            boxBottom[i] = originY + box.bottom * shownH;
            rect.set(boxLeft[i], boxTop[i], boxRight[i], boxBottom[i]);
            stroke.setColor(colorFor(box.tone));
            canvas.drawRect(rect, stroke);

            captions[i] = box.caption();
            labelWidth[i] = labelText.measureText(captions[i]) + 2 * labelPadding;
            heights[i] = labelHeight;
        }

        float[][] labels = LabelPlacement.place(
                originX, originY, photoRight, photoBottom,
                boxLeft, boxTop, boxRight, boxBottom,
                labelWidth, heights, labelGap);
        for (int i = 0; i < count; i++) {
            float[] label = labels[i];
            labelBackground.setColor(colorFor(boxes.get(i).tone));
            canvas.drawRect(label[0], label[1], label[2], label[3], labelBackground);
            canvas.drawText(captions[i], label[0] + labelPadding,
                    label[1] + labelPadding / 2f - metrics.ascent, labelText);
        }
        canvas.restore();
    }

    private static int colorFor(int tone) {
        switch (tone) {
            case ScanBox.TONE_OK:
                return COLOR_OK;
            case ScanBox.TONE_WARN:
                return COLOR_WARN;
            case ScanBox.TONE_ALERT:
                return COLOR_ALERT;
            case ScanBox.TONE_INFO:
            default:
                return COLOR_INFO;
        }
    }

    private float dp(float value) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }
}
