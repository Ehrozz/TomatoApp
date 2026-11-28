package com.android.tomatoapp.detection.ml;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class RoiPipelineTest {

    @Test
    public void prepareReturnsASquare() {
        Bitmap source = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888);
        source.eraseColor(Color.GREEN);
        Rect roi = new Rect(100, 50, 200, 150);
        RoiPipeline pipeline = new RoiPipeline(bitmap ->
                new RoiDetector.Roi(roi, new float[] {1f}, 1, 1));

        RoiPipeline.RoiInput input = pipeline.prepare(source);

        assertEquals(input.bitmap.getWidth(), input.bitmap.getHeight());
        assertEquals(120, input.bitmap.getWidth());
        assertTrue(input.cropUsed);
        assertFalse(input.blurred);
        assertTrue(input.moveCloser);
    }

    @Test
    public void fallsBackToCenterSquareWhenDetectorReturnsNull() {
        Bitmap source = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) {
                source.setPixel(x, y, Color.rgb(x % 256, y % 256, (x + y) % 256));
            }
        }
        RoiPipeline pipeline = new RoiPipeline(bitmap -> null);
        RoiPipeline.RoiInput input = pipeline.prepare(source);
        Bitmap expected = ImagePrep.squareCrop(source, null, 0f);

        assertEquals(expected.getWidth(), input.bitmap.getWidth());
        assertEquals(expected.getHeight(), input.bitmap.getHeight());
        assertEquals(input.bitmap.getWidth(), input.bitmap.getHeight());
        for (int y = 0; y < expected.getHeight(); y += 7) {
            for (int x = 0; x < expected.getWidth(); x += 7) {
                assertEquals(expected.getPixel(x, y), input.bitmap.getPixel(x, y));
            }
        }
        assertFalse(input.cropUsed);
        assertFalse(input.blurred);
        assertFalse(input.moveCloser);
        assertEquals(null, input.roiRect);
    }

    @Test
    public void blurLeavesPixelsWhereMaskIsAtLeastHalfUnchanged() {
        int side = 80;
        Bitmap crop = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        int[] original = new int[side * side];
        for (int y = 0; y < side; y++) {
            for (int x = 0; x < side; x++) {
                original[y * side + x] = Color.rgb((x * 3) % 256, (y * 5) % 256, (x + y * 2) % 256);
            }
        }
        crop.setPixels(original, 0, side, 0, 0, side, side);
        float[] mask = new float[side * side];
        for (int y = 16; y < 48; y++) {
            for (int x = 16; x < 48; x++) {
                mask[y * side + x] = 1f;
            }
        }

        Bitmap blurred = RoiPipeline.applyRoiBlur(crop, mask, side, side);

        for (int i = 0; i < mask.length; i++) {
            if (mask[i] < 0.5f) continue;
            int x = i % side;
            int y = i / side;
            assertEquals(original[i], blurred.getPixel(x, y));
        }
        boolean backgroundChanged = false;
        for (int i = 0; i < mask.length; i++) {
            if (mask[i] >= 0.5f) continue;
            int x = i % side;
            int y = i / side;
            if (blurred.getPixel(x, y) != original[i]) {
                backgroundChanged = true;
                break;
            }
        }
        assertTrue(backgroundChanged);
    }
}
