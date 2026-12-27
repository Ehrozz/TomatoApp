package com.android.tomatoapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tomatoapp.detection.DetectionThresholds;
import com.android.tomatoapp.detection.yolo.YoloDetection;
import com.android.tomatoapp.detection.yolo.YoloRunner;

import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Loads and runs all four YOLO26n models with the LiteRT version in build.gradle.kts, on sample
 * photos bundled as drawables, and logs the raw output rows. The logged rows are how the
 * coordinate unit (letterbox pixels vs 0-1) was confirmed. Read them with:
 * {@code adb logcat -s YoloSmoke:I YoloRunner:*}
 */
@RunWith(AndroidJUnit4.class)
public class YoloModelSmokeTest {

    private static final String TAG = "YoloSmoke";

    private static final String[] SAMPLES = {
            "disease_anthracnose", "disease_blossom_end_rot_fruit", "disease_sun_scald_fruit",
            "disease_early_blight", "disease_leaf_mold_leaf", "disease_late_blight",
            "disease_aphids", "disease_whiteflies", "disease_lady_beetle", "disease_fruit_worm",
    };

    private static YoloRunner[] runners() {
        return new YoloRunner[] {
                new YoloRunner("ripeness", "fruitripeness_model.tflite", "fruitripeness_labels.txt",
                        DetectionThresholds.RIPENESS),
                new YoloRunner("condition", "fruitcondition_model.tflite", "fruitcondition_labels.txt",
                        DetectionThresholds.CONDITION),
                new YoloRunner("leaf", "leafdisease_model.tflite", "leafdisease_labels.txt",
                        DetectionThresholds.LEAF),
                new YoloRunner("pest", "pestdetection_model.tflite", "pestdetection_labels.txt",
                        DetectionThresholds.PEST),
        };
    }

    private static Bitmap sample(Context context, String name) {
        int id = context.getResources().getIdentifier(name, "drawable", context.getPackageName());
        assertTrue("missing sample drawable " + name, id != 0);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        Bitmap bitmap = BitmapFactory.decodeResource(context.getResources(), id, options);
        assertNotNull(name, bitmap);
        return bitmap;
    }

    @Test
    public void allFourModelsLoadAndRun() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        for (YoloRunner runner : runners()) {
            try {
                runner.load(context);
                assertTrue(runner.name() + " has labels", runner.labels().length > 0);
                for (String name : SAMPLES) {
                    Bitmap bitmap = sample(context, name);
                    YoloRunner.Result result = runner.detect(context, bitmap);
                    StringBuilder line = new StringBuilder();
                    line.append(runner.name()).append(" <- ").append(name)
                            .append(" (").append(bitmap.getWidth()).append("x").append(bitmap.getHeight())
                            .append("): ").append(result.detections.size()).append(" detections, ")
                            .append(result.millis).append(" ms");
                    Log.i(TAG, line.toString());
                    for (int i = 0; i < result.topRaw.size(); i++) {
                        Log.i(TAG, runner.name() + " " + name + " raw[" + i + "] = "
                                + java.util.Arrays.toString(result.topRaw.get(i)));
                    }
                    for (YoloDetection d : result.detections) {
                        assertTrue(d.left >= 0f && d.right <= 1f && d.top >= 0f && d.bottom <= 1f);
                        assertTrue(d.right > d.left && d.bottom > d.top);
                        assertTrue(d.score >= runner.threshold());
                    }
                    assertEquals(true, result.topRaw.size() > 0);
                    bitmap.recycle();
                }
            } finally {
                runner.close();
            }
        }
    }
}
