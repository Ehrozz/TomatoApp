package com.android.tomatoapp.detection.ml;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * A 4:3 photo must become a square without turning a circle into an ellipse.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class ImagePrepTest {

    @Test
    public void fourByThreeKeepsACircleRound() {
        Bitmap source = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888);
        fill(source, Color.BLACK);
        fillCircle(source, 199.5f, 149.5f, 40f, Color.RED);

        Bitmap square = ImagePrep.squareCrop(source, null, 0f);
        assertEquals(square.getWidth(), square.getHeight());
        assertEquals(300, square.getWidth());
        assertEquals(400, source.getWidth());
        assertEquals(300, source.getHeight());

        Bitmap model = ImagePrep.toModelSize(square, 224, 224);
        assertEquals(224, model.getWidth());
        assertEquals(224, model.getHeight());

        int[] box = colorBounds(model, Color.RED);
        if (box[2] < 0) {
            fail("no red pixels after scale; model center="
                    + Integer.toHexString(model.getPixel(112, 112))
                    + " square center=" + Integer.toHexString(square.getPixel(150, 150)));
        }
        int width = box[2] - box[0] + 1;
        int height = box[3] - box[1] + 1;
        if (width <= 10 || height <= 10) {
            fail("circle bounds too small: " + width + "x" + height);
        }
        assertEquals(height, width);
        assertEquals(1.0, width / (double) height, 0.0);
    }

    @Test
    public void letterboxDoesNotStretchTheCircle() {
        Bitmap source = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888);
        fill(source, Color.BLACK);
        fillCircle(source, 200f, 150f, 40f, Color.RED);

        Bitmap square = ImagePrep.squareCrop(source, new Rect(60, 10, 340, 290), 0.2f);
        assertEquals(square.getWidth(), square.getHeight());
        assertTrue(square.getWidth() > 300);

        int[] box = colorBounds(square, Color.RED);
        int width = box[2] - box[0] + 1;
        int height = box[3] - box[1] + 1;
        assertEquals(1.0, width / (double) height, 0.0);
    }

    private static void fill(Bitmap bitmap, int color) {
        int[] pixels = new int[bitmap.getWidth() * bitmap.getHeight()];
        for (int i = 0; i < pixels.length; i++) pixels[i] = color;
        bitmap.setPixels(pixels, 0, bitmap.getWidth(), 0, 0, bitmap.getWidth(), bitmap.getHeight());
    }

    private static void fillCircle(Bitmap bitmap, float cx, float cy, float radius, int color) {
        float r2 = radius * radius;
        for (int y = 0; y < bitmap.getHeight(); y++) {
            for (int x = 0; x < bitmap.getWidth(); x++) {
                float dx = (x + 0.5f) - cx;
                float dy = (y + 0.5f) - cy;
                if (dx * dx + dy * dy <= r2) bitmap.setPixel(x, y, color);
            }
        }
    }

    /** Inclusive bounds of pixels whose red channel dominates. */
    private static int[] colorBounds(Bitmap bitmap, int color) {
        int left = bitmap.getWidth();
        int top = bitmap.getHeight();
        int right = -1;
        int bottom = -1;
        int target = Color.red(color);
        for (int y = 0; y < bitmap.getHeight(); y++) {
            for (int x = 0; x < bitmap.getWidth(); x++) {
                int pixel = bitmap.getPixel(x, y);
                if (Color.red(pixel) < target - 30 || Color.green(pixel) > 40) continue;
                if (x < left) left = x;
                if (y < top) top = y;
                if (x > right) right = x;
                if (y > bottom) bottom = y;
            }
        }
        return new int[] { left, top, right, bottom };
    }
}
