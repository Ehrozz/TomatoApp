package com.android.tomatoapp.detection.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LabelPlacementTest {

    private static final float EPS = 1e-3f;

    @Test
    public void aCaptionSitsAboveItsBoxWhenThereIsRoom() {
        float[][] placed = LabelPlacement.place(
                0f, 0f, 200f, 200f,
                new float[] {40f}, new float[] {50f}, new float[] {120f}, new float[] {140f},
                new float[] {60f}, new float[] {16f}, 2f);
        assertEquals(40f, placed[0][0], EPS);
        assertEquals(50f - 16f, placed[0][1], EPS);
    }

    @Test
    public void aCaptionOnTheTopEdgeMovesInsideTheBox() {
        float[][] placed = LabelPlacement.place(
                0f, 0f, 200f, 200f,
                new float[] {10f}, new float[] {0f}, new float[] {90f}, new float[] {80f},
                new float[] {50f}, new float[] {16f}, 2f);
        assertEquals(0f, placed[0][1], EPS);
    }

    @Test
    public void captionsThatWouldCoverEachOtherAreSeparated() {
        // Same layout as a fruit scan: the whole tomato and the blossom-end spot both start
        // at the top of the photo, so their captions want the same place.
        float[][] placed = LabelPlacement.place(
                0f, 0f, 300f, 300f,
                new float[] {20f, 40f},
                new float[] {0f, 0f},
                new float[] {220f, 160f},
                new float[] {240f, 90f},
                new float[] {90f, 120f},
                new float[] {18f, 18f},
                2f);
        assertFalse(overlaps(placed[0], placed[1], 2f));
        assertInside(placed[0], 0f, 0f, 300f, 300f);
        assertInside(placed[1], 0f, 0f, 300f, 300f);
        // The first caption keeps the top edge. The second moves below its own box.
        assertEquals(0f, placed[0][1], EPS);
        assertEquals(90f, placed[1][1], EPS);
    }

    @Test
    public void captionsThatAlreadyFitStayWhereTheyAre() {
        float[][] placed = LabelPlacement.place(
                0f, 0f, 300f, 300f,
                new float[] {10f, 160f},
                new float[] {40f, 40f},
                new float[] {80f, 230f},
                new float[] {100f, 100f},
                new float[] {50f, 50f},
                new float[] {16f, 16f},
                2f);
        assertEquals(40f - 16f, placed[0][1], EPS);
        assertEquals(40f - 16f, placed[1][1], EPS);
        assertFalse(overlaps(placed[0], placed[1], 0f));
    }

    @Test
    public void aCaptionWiderThanTheBoxStaysInsideThePhoto() {
        float[][] placed = LabelPlacement.place(
                0f, 0f, 100f, 100f,
                new float[] {70f}, new float[] {40f}, new float[] {95f}, new float[] {80f},
                new float[] {60f}, new float[] {16f}, 2f);
        assertEquals(40f, placed[0][0], EPS);
        assertTrue(placed[0][2] <= 100f + EPS);
    }

    private static boolean overlaps(float[] a, float[] b, float gap) {
        return a[0] < b[2] + gap && a[2] + gap > b[0]
                && a[1] < b[3] + gap && a[3] + gap > b[1];
    }

    private static void assertInside(float[] label, float left, float top, float right, float bottom) {
        assertTrue(label[0] >= left - EPS);
        assertTrue(label[1] >= top - EPS);
        assertTrue(label[2] <= right + EPS);
        assertTrue(label[3] <= bottom + EPS);
    }
}
