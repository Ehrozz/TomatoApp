package com.android.tomatoapp.detection.yolo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class YoloParserTest {

    private static final String[] LABELS = {"overripe", "ripe", "rotten", "unripe"};

    @Test
    public void keepsRowsAtOrAboveTheThresholdSortedBestFirst() {
        Letterbox lb = Letterbox.of(640, 640, 640);
        float[][] rows = {
                {0f, 0f, 100f, 100f, 0.30f, 1f},
                {100f, 100f, 200f, 200f, 0.90f, 2f},
                {200f, 200f, 300f, 300f, 0.50f, 3f},
                {300f, 300f, 400f, 400f, 0.70f, 1f},
        };
        List<YoloDetection> out = YoloParser.parse(rows, LABELS, 0.50f, lb, 1f);
        assertEquals(3, out.size());
        assertEquals("rotten", out.get(0).label);
        assertEquals("ripe", out.get(1).label);
        assertEquals("unripe", out.get(2).label);
    }

    @Test
    public void boxesAreNormalizedToThePhoto() {
        Letterbox lb = Letterbox.of(1280, 960, 640);
        float[][] rows = {{100f, 180f, 300f, 380f, 0.8f, 1f}};
        YoloDetection d = YoloParser.parse(rows, LABELS, 0.5f, lb, 1f).get(0);
        assertEquals(200f / 1280f, d.left, 1e-4f);
        assertEquals(200f / 960f, d.top, 1e-4f);
        assertEquals(600f / 1280f, d.right, 1e-4f);
        assertEquals(600f / 960f, d.bottom, 1e-4f);
        // Raw values are kept for the comparison log.
        assertEquals(100f, d.rawX1, 0f);
        assertEquals(380f, d.rawY2, 0f);
    }

    @Test
    public void zeroToOneModelsCanBeScaledUp() {
        Letterbox lb = Letterbox.of(640, 640, 640);
        float[][] rows = {{0.1f, 0.2f, 0.5f, 0.6f, 0.9f, 0f}};
        YoloDetection d = YoloParser.parse(rows, LABELS, 0.5f, lb, 640f).get(0);
        assertEquals(0.1f, d.left, 1e-4f);
        assertEquals(0.6f, d.bottom, 1e-4f);
    }

    @Test
    public void badRowsAreSkipped() {
        Letterbox lb = Letterbox.of(640, 640, 640);
        float[][] rows = {
                {0f, 0f, 100f, 100f, 0.9f, 9f},              // class out of range
                {0f, 0f, 100f, 100f, 0.9f, -1f},             // negative class
                {0f, 0f, 100f, 100f, Float.NaN, 1f},         // NaN score
                {50f, 50f, 50f, 90f, 0.9f, 1f},              // empty box
                {0f, 0f, 100f},                              // short row
                null,
                {0f, 0f, 100f, 100f, 0.9f, 1f},              // the only good one
        };
        List<YoloDetection> out = YoloParser.parse(rows, LABELS, 0.5f, lb, 1f);
        assertEquals(1, out.size());
        assertEquals("ripe", out.get(0).label);
    }

    @Test
    public void nullOrEmptyOutputGivesNoDetections() {
        Letterbox lb = Letterbox.of(640, 640, 640);
        assertTrue(YoloParser.parse(null, LABELS, 0.5f, lb, 1f).isEmpty());
        assertTrue(YoloParser.parse(new float[0][], LABELS, 0.5f, lb, 1f).isEmpty());
    }
}
