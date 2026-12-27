package com.android.tomatoapp.detection.yolo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class LetterboxTest {

    private static final float EPS = 1e-4f;

    @Test
    public void landscapePhotoIsPaddedTopAndBottom() {
        Letterbox lb = Letterbox.of(1280, 960, 640);
        assertEquals(0.5f, lb.scale, 0f);
        assertEquals(640, lb.scaledWidth);
        assertEquals(480, lb.scaledHeight);
        assertEquals(0, lb.padLeft);
        // Ultralytics: round((640 - 480) / 2 - 0.1) = round(79.9) = 80.
        assertEquals(80, lb.padTop);
    }

    @Test
    public void portraitPhotoIsPaddedLeftAndRight() {
        Letterbox lb = Letterbox.of(480, 640, 640);
        assertEquals(1.0f, lb.scale, 0f);
        assertEquals(480, lb.scaledWidth);
        assertEquals(640, lb.scaledHeight);
        assertEquals(80, lb.padLeft);
        assertEquals(0, lb.padTop);
    }

    @Test
    public void oddPaddingRoundsLikeUltralytics() {
        // 1000x333 -> scale 0.64, 640x213, free space 427 -> 213.5 - 0.1 = 213.4 -> 213.
        Letterbox lb = Letterbox.of(1000, 333, 640);
        assertEquals(640, lb.scaledWidth);
        assertEquals(213, lb.scaledHeight);
        assertEquals(213, lb.padTop);
    }

    @Test
    public void smallPhotoIsScaledUp() {
        Letterbox lb = Letterbox.of(320, 320, 640);
        assertEquals(2.0f, lb.scale, 0f);
        assertEquals(640, lb.scaledWidth);
        assertEquals(0, lb.padLeft);
        assertEquals(0, lb.padTop);
    }

    @Test
    public void paddingAndScaleAreReversedForLandscape() {
        Letterbox lb = Letterbox.of(1280, 960, 640);
        // Letterbox box (100,180)-(300,380) is source (200,200)-(600,600).
        float[] box = lb.toNormalizedBox(100f, 180f, 300f, 380f);
        assertNotNull(box);
        assertEquals(200f / 1280f, box[0], EPS);
        assertEquals(200f / 960f, box[1], EPS);
        assertEquals(600f / 1280f, box[2], EPS);
        assertEquals(600f / 960f, box[3], EPS);
    }

    @Test
    public void paddingAndScaleAreReversedForPortrait() {
        Letterbox lb = Letterbox.of(480, 640, 640);
        float[] box = lb.toNormalizedBox(80f, 0f, 560f, 640f);
        assertNotNull(box);
        assertEquals(0f, box[0], EPS);
        assertEquals(0f, box[1], EPS);
        assertEquals(1f, box[2], EPS);
        assertEquals(1f, box[3], EPS);
    }

    @Test
    public void forwardThenBackwardReturnsTheSourcePoint() {
        int[][] sizes = {{1280, 960}, {960, 1280}, {4000, 3000}, {640, 640}, {300, 1000}};
        for (int[] s : sizes) {
            Letterbox lb = Letterbox.of(s[0], s[1], 640);
            float srcX = s[0] * 0.37f;
            float srcY = s[1] * 0.61f;
            float lx = srcX * lb.scale + lb.padLeft;
            float ly = srcY * lb.scale + lb.padTop;
            assertEquals(srcX, lb.toSourceX(lx), 0.01f);
            assertEquals(srcY, lb.toSourceY(ly), 0.01f);
        }
    }

    @Test
    public void boxesSlightlyOutsideThePhotoAreClipped() {
        Letterbox lb = Letterbox.of(1280, 960, 640);
        float[] box = lb.toNormalizedBox(-10f, 70f, 650f, 650f);
        assertNotNull(box);
        assertEquals(0f, box[0], 0f);
        assertEquals(0f, box[1], 0f);
        assertEquals(1f, box[2], 0f);
        assertEquals(1f, box[3], 0f);
    }

    @Test
    public void boxOnlyInThePaddingIsDropped() {
        Letterbox lb = Letterbox.of(1280, 960, 640);
        assertNull(lb.toNormalizedBox(0f, 0f, 640f, 60f));
        assertNull(lb.toNormalizedBox(0f, 570f, 640f, 640f));
    }

    @Test
    public void swappedCornersAreFixed() {
        Letterbox lb = Letterbox.of(1280, 960, 640);
        float[] a = lb.toNormalizedBox(100f, 180f, 300f, 380f);
        float[] b = lb.toNormalizedBox(300f, 380f, 100f, 180f);
        assertNotNull(b);
        for (int i = 0; i < 4; i++) assertEquals(a[i], b[i], 0f);
    }

    @Test
    public void emptyOrNanBoxesAreDropped() {
        Letterbox lb = Letterbox.of(1280, 960, 640);
        assertNull(lb.toNormalizedBox(200f, 200f, 200f, 300f));
        assertNull(lb.toNormalizedBox(Float.NaN, Float.NaN, Float.NaN, Float.NaN));
    }

    @Test(expected = IllegalArgumentException.class)
    public void zeroSizedPhotoIsRejected() {
        Letterbox.of(0, 100, 640);
    }
}
