package com.android.tomatoapp.common.ui.tutorial;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

/**
 * Dim overlay with a rounded cutout around the highlighted view.
 */
public class SpotlightMaskView extends View {

    private final Paint dimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint clearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF hole = new RectF();
    private float cornerRadiusPx;
    private boolean hasHole;

    public SpotlightMaskView(Context context) {
        super(context);
        init();
    }

    public SpotlightMaskView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public SpotlightMaskView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setLayerType(LAYER_TYPE_HARDWARE, null);
        dimPaint.setColor(0xCC1A1A1A);
        clearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        cornerRadiusPx = getResources().getDisplayMetrics().density * 16f;
    }

    public void clearHole() {
        hasHole = false;
        invalidate();
    }

    public void setHole(RectF rect, float cornerRadiusDp) {
        if (rect == null) {
            clearHole();
            return;
        }
        hole.set(rect);
        cornerRadiusPx = cornerRadiusDp * getResources().getDisplayMetrics().density;
        hasHole = true;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int checkpoint = canvas.saveLayer(0, 0, getWidth(), getHeight(), null);
        canvas.drawRect(0, 0, getWidth(), getHeight(), dimPaint);
        if (hasHole) {
            canvas.drawRoundRect(hole, cornerRadiusPx, cornerRadiusPx, clearPaint);
        }
        canvas.restoreToCount(checkpoint);
    }
}
