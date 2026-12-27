package com.android.tomatoapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.view.View;

import androidx.core.content.FileProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tomatoapp.detection.ui.PrepareImageActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/** Drives the crop screen end to end: load, ratio, rotate, confirm, and the file it writes. */
@RunWith(AndroidJUnit4.class)
public class PrepareImageActivityTest {

    private final Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();

    private Uri makePhoto(String name, int width, int height) throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.rgb(200, 40, 40));
        Paint paint = new Paint();
        paint.setColor(Color.rgb(40, 160, 60));
        canvas.drawRect(0, 0, width / 2f, height / 2f, paint);
        File file = new File(target.getExternalFilesDir(null), name);
        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out);
        }
        bitmap.recycle();
        return FileProvider.getUriForFile(target, target.getPackageName() + ".provider", file);
    }

    private Intent launchIntent(Uri uri) {
        Intent intent = new Intent(target, PrepareImageActivity.class);
        intent.putExtra(PrepareImageActivity.EXTRA_IMAGE_URI, uri.toString());
        intent.putExtra(PrepareImageActivity.EXTRA_SCAN_TYPE, "FRUITS");
        return intent;
    }

    private void waitUntilReady(ActivityScenario<PrepareImageActivity> scenario) throws Exception {
        for (int i = 0; i < 100; i++) {
            AtomicBoolean ready = new AtomicBoolean();
            scenario.onActivity(a -> ready.set(a.findViewById(R.id.btnConfirmScan).isEnabled()));
            if (ready.get()) return;
            Thread.sleep(100);
        }
        throw new AssertionError("Crop screen never became ready");
    }

    private void click(ActivityScenario<PrepareImageActivity> scenario, int id) {
        scenario.onActivity(a -> {
            View view = a.findViewById(id);
            assertNotNull(view);
            view.performClick();
        });
    }

    private int[] sizeOf(Uri uri) throws Exception {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream in = target.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, options);
        }
        return new int[] {options.outWidth, options.outHeight};
    }

    @Test
    public void squareCropWritesASquareJpeg() throws Exception {
        Uri photo = makePhoto("prep_test_square.jpg", 1600, 1200);
        try (ActivityScenario<PrepareImageActivity> scenario =
                     ActivityScenario.launchActivityForResult(launchIntent(photo))) {
            waitUntilReady(scenario);
            click(scenario, R.id.chipSquare);
            click(scenario, R.id.btnConfirmScan);

            assertEquals(Activity.RESULT_OK, scenario.getResult().getResultCode());
            Intent data = scenario.getResult().getResultData();
            assertTrue(data.getBooleanExtra(PrepareImageActivity.EXTRA_RESULT_CROPPED, false));
            Uri result = Uri.parse(data.getStringExtra(PrepareImageActivity.EXTRA_RESULT_URI));
            int[] size = sizeOf(result);
            assertEquals(1200, size[0]);
            assertEquals(1200, size[1]);
        }
    }

    @Test
    public void rotatingSwapsTheSidesOfTheSavedPhoto() throws Exception {
        Uri photo = makePhoto("prep_test_rotate.jpg", 1600, 1200);
        try (ActivityScenario<PrepareImageActivity> scenario =
                     ActivityScenario.launchActivityForResult(launchIntent(photo))) {
            waitUntilReady(scenario);
            click(scenario, R.id.btnRotate);
            click(scenario, R.id.btnConfirmScan);

            assertEquals(Activity.RESULT_OK, scenario.getResult().getResultCode());
            Intent data = scenario.getResult().getResultData();
            assertTrue(data.getBooleanExtra(PrepareImageActivity.EXTRA_RESULT_CROPPED, false));
            int[] size = sizeOf(Uri.parse(data.getStringExtra(PrepareImageActivity.EXTRA_RESULT_URI)));
            assertEquals(1200, size[0]);
            assertEquals(1600, size[1]);
        }
    }

    @Test
    public void untouchedPhotoIsReturnedWithoutReencoding() throws Exception {
        Uri photo = makePhoto("prep_test_same.jpg", 1600, 1200);
        try (ActivityScenario<PrepareImageActivity> scenario =
                     ActivityScenario.launchActivityForResult(launchIntent(photo))) {
            waitUntilReady(scenario);
            click(scenario, R.id.btnConfirmScan);

            assertEquals(Activity.RESULT_OK, scenario.getResult().getResultCode());
            Intent data = scenario.getResult().getResultData();
            assertFalse(data.getBooleanExtra(PrepareImageActivity.EXTRA_RESULT_CROPPED, true));
            assertEquals(photo.toString(), data.getStringExtra(PrepareImageActivity.EXTRA_RESULT_URI));
        }
    }

    @Test
    public void useOriginalAndCloseBehaveAsSpecified() throws Exception {
        Uri photo = makePhoto("prep_test_original.jpg", 1000, 800);
        try (ActivityScenario<PrepareImageActivity> scenario =
                     ActivityScenario.launchActivityForResult(launchIntent(photo))) {
            waitUntilReady(scenario);
            click(scenario, R.id.btnRotate);
            click(scenario, R.id.btnUseOriginal);
            Intent data = scenario.getResult().getResultData();
            assertEquals(Activity.RESULT_OK, scenario.getResult().getResultCode());
            assertFalse(data.getBooleanExtra(PrepareImageActivity.EXTRA_RESULT_CROPPED, true));
            assertEquals(photo.toString(), data.getStringExtra(PrepareImageActivity.EXTRA_RESULT_URI));
        }
        try (ActivityScenario<PrepareImageActivity> scenario =
                     ActivityScenario.launchActivityForResult(launchIntent(photo))) {
            waitUntilReady(scenario);
            click(scenario, R.id.btnPrepareClose);
            assertEquals(Activity.RESULT_CANCELED, scenario.getResult().getResultCode());
        }
    }
}
