package com.android.tomatoapp.detection.ui;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CropMathTest {

    private static final float EPS = 1e-4f;

    // ------------------------------------------------------------------ rotation

    @Test
    public void rotatingTheFullFrameKeepsItFull() {
        assertArrayEquals(new float[] {0f, 0f, 1f, 1f},
                CropMath.rotateClockwise(new float[] {0f, 0f, 1f, 1f}), EPS);
    }

    @Test
    public void rotatingClockwiseMovesTheTopLeftToTheTopRight() {
        // A box in the top-left corner of the photo ends up in the top-right after a clockwise turn.
        float[] rotated = CropMath.rotateClockwise(new float[] {0f, 0f, 0.25f, 0.5f});
        assertArrayEquals(new float[] {0.5f, 0f, 1f, 0.25f}, rotated, EPS);
    }

    @Test
    public void fourQuarterTurnsReturnTheSameFrame() {
        float[] frame = {0.1f, 0.2f, 0.6f, 0.9f};
        float[] turned = frame;
        for (int i = 0; i < 4; i++) turned = CropMath.rotateClockwise(turned);
        assertArrayEquals(frame, turned, EPS);
    }

    // ------------------------------------------------------------------ sizes and boxes

    @Test
    public void fullImageDetectionUsesATolerance() {
        assertTrue(CropMath.isFullImage(new float[] {0f, 0f, 1f, 1f}, 0.004f));
        assertTrue(CropMath.isFullImage(new float[] {0.002f, 0f, 0.999f, 1f}, 0.004f));
        assertFalse(CropMath.isFullImage(new float[] {0.05f, 0f, 1f, 1f}, 0.004f));
        assertFalse(CropMath.isFullImage(new float[] {0f, 0f, 1f, 0.9f}, 0.004f));
    }

    @Test
    public void sizeAndBoxMatchThePhoto() {
        float[] crop = {0.25f, 0.5f, 0.75f, 1f};
        assertArrayEquals(new int[] {2000, 1500}, CropMath.sizePx(crop, 4000, 3000));
        assertArrayEquals(new int[] {1000, 1500, 2000, 1500}, CropMath.boxPx(crop, 4000, 3000));
    }

    @Test
    public void boxIsAlwaysInsideThePhotoAndAtLeastOnePixel() {
        int[] box = CropMath.boxPx(new float[] {0.9999f, 0.9999f, 1f, 1f}, 100, 100);
        assertTrue(box[0] >= 0 && box[0] < 100);
        assertTrue(box[1] >= 0 && box[1] < 100);
        assertTrue(box[2] >= 1 && box[0] + box[2] <= 100);
        assertTrue(box[3] >= 1 && box[1] + box[3] <= 100);
    }

    @Test
    public void goodDetailNeedsSixHundredFortyPixelsOnTheLongSide() {
        assertTrue(CropMath.hasGoodDetail(640, 200));
        assertTrue(CropMath.hasGoodDetail(100, 900));
        assertFalse(CropMath.hasGoodDetail(639, 639));
    }

    // ------------------------------------------------------------------ ratios

    @Test
    public void ratioModes() {
        assertEquals(0f, CropMath.aspectFor(0, 4000, 3000), 0f);
        assertEquals(1f, CropMath.aspectFor(1, 4000, 3000), 0f);
        assertEquals(4f / 3f, CropMath.aspectFor(2, 4000, 3000), EPS);
        // A portrait photo gets 3:4.
        assertEquals(3f / 4f, CropMath.aspectFor(2, 3000, 4000), EPS);
    }

    @Test
    public void squareFitsInsideTheFullPhotoAndIsCentered() {
        float[] fitted = CropMath.fitAspect(new float[] {0f, 0f, 400f, 300f}, 1f, 400f, 300f);
        assertArrayEquals(new float[] {50f, 0f, 350f, 300f}, fitted, EPS);
    }

    @Test
    public void fittingKeepsTheFrameInsideTheCurrentFrame() {
        float[] fitted = CropMath.fitAspect(new float[] {100f, 100f, 200f, 300f}, 4f / 3f, 400f, 400f);
        assertEquals(4f / 3f, (fitted[2] - fitted[0]) / (fitted[3] - fitted[1]), EPS);
        assertTrue(fitted[0] >= 100f - EPS && fitted[2] <= 200f + EPS);
        assertTrue(fitted[1] >= 100f - EPS && fitted[3] <= 300f + EPS);
    }

    @Test
    public void freeModeLeavesTheFrameAlone() {
        float[] frame = {10f, 20f, 110f, 220f};
        assertArrayEquals(frame, CropMath.fitAspect(frame, 0f, 400f, 400f), 0f);
    }

    @Test
    public void draggingACornerKeepsTheRatioAndTheOppositeCorner() {
        // Anchor at the top-left, pull the bottom-right corner to (200, 150) with a 4:3 lock.
        float[] r = CropMath.dragCornerWithAspect(0f, 0f, 200f, 150f, 4f / 3f, 800f, 600f, 20f);
        assertEquals(0f, r[0], EPS);
        assertEquals(0f, r[1], EPS);
        assertEquals(200f, r[2], EPS);
        assertEquals(150f, r[3], EPS);
    }

    @Test
    public void draggingACornerPastTheEdgeStopsAtTheEdge() {
        float[] r = CropMath.dragCornerWithAspect(100f, 100f, 5000f, 5000f, 1f, 400f, 300f, 20f);
        assertTrue(r[2] <= 400f + EPS && r[3] <= 300f + EPS);
        assertEquals(1f, (r[2] - r[0]) / (r[3] - r[1]), EPS);
        // Room below the anchor is 200, so the square is 200 wide.
        assertEquals(200f, r[2] - r[0], EPS);
    }

    @Test
    public void draggingACornerKeepsTheMinimumSize() {
        float[] r = CropMath.dragCornerWithAspect(100f, 100f, 101f, 101f, 1f, 400f, 400f, 40f);
        assertTrue(r[2] - r[0] >= 40f - EPS);
        assertTrue(r[3] - r[1] >= 40f - EPS);
    }

    @Test
    public void draggingTheTopLeftCornerAnchorsTheBottomRight() {
        float[] r = CropMath.dragCornerWithAspect(300f, 300f, 100f, 150f, 1f, 400f, 400f, 20f);
        assertEquals(300f, r[2], EPS);
        assertEquals(300f, r[3], EPS);
        assertEquals(r[2] - r[0], r[3] - r[1], EPS);
        assertTrue(r[0] >= 0f && r[1] >= 0f);
    }
}
