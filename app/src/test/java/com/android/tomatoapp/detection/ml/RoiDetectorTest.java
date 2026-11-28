package com.android.tomatoapp.detection.ml;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class RoiDetectorTest {

    @Test
    public void roiBoxUnderTenPercentOfTheImageReturnsNull() {
        int side = 100;
        float[] mask = new float[side * side];
        fill(mask, side, 10, 10, 23, 23, 1f);
        assertEquals(529, 23 * 23);
        assertTrue(529 < side * side * 0.10);
        assertTrue(529 > side * side * 0.02);

        assertNull(RoiDetector.fromConfidenceMask(mask, side, side, side, side));
    }

    @Test
    public void roiBoxOverNinetyFivePercentReturnsNull() {
        int side = 100;
        float[] mask = new float[side * side];
        fill(mask, side, 1, 1, 98, 98, 1f);

        assertNull(RoiDetector.fromConfidenceMask(mask, side, side, side, side));
    }

    @Test
    public void roiBoxBetweenTenAndNinetyFivePercentIsKept() {
        int side = 100;
        float[] mask = new float[side * side];
        fill(mask, side, 20, 30, 45, 45, 1f);
        fill(mask, side, 0, 0, 5, 5, 1f);

        RoiDetector.Roi roi = RoiDetector.fromConfidenceMask(mask, side, side, side, side);

        assertTrue(roi != null);
        assertTrue(roi.rect.left > 10);
        assertTrue(roi.rect.top > 10);
        assertTrue(roi.rect.left <= 20);
        assertTrue(roi.rect.top <= 30);
        assertTrue(roi.rect.right >= 65);
        assertTrue(roi.rect.bottom >= 75);
        assertTrue(roi.rect.right < 80);
        assertEquals(side, roi.maskWidth);
        assertEquals(side, roi.maskHeight);
    }

    private static void fill(float[] mask, int stride, int left, int top, int width, int height, float value) {
        for (int y = top; y < top + height; y++) {
            for (int x = left; x < left + width; x++) {
                mask[y * stride + x] = value;
            }
        }
    }
}
