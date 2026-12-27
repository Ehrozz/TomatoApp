package com.android.tomatoapp.detection.yolo;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.util.Log;

import org.tensorflow.lite.DataType;
import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.Tensor;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * One reusable runner for the YOLO26n detection models.
 *
 * <p>Contract (all four models): input {@code [1,3,640,640]} float32, NCHW, RGB, divided by 255;
 * the whole upright photo is letterboxed (aspect ratio kept, centered, gray 114 padding);
 * output {@code [1,N,6]} = x1, y1, x2, y2, score, class with no NMS and no softmax.
 *
 * <p>The interpreter is created on the first {@link #detect} call and reused until {@link #close()}.
 * Calls are synchronized, so callers should run them off the main thread.
 */
public final class YoloRunner {

    private static final String TAG = "YoloRunner";

    public static final int INPUT_SIZE = 640;
    private static final int PLANE = INPUT_SIZE * INPUT_SIZE;
    /** Rows of raw output kept in {@link Result#topRaw} for logging. */
    private static final int RAW_ROWS_LOGGED = 5;

    /**
     * Multiplier from model coordinates to letterbox pixels.
     * Confirmed on-device by logging raw output (see YoloModelSmokeTest): the models write
     * letterbox pixels (values up to 640), so this stays 1.
     */
    static final float OUTPUT_COORD_SCALE = 1f;

    private final String name;
    private final String modelAsset;
    private final String labelsAsset;
    private final float threshold;

    private Interpreter interpreter;
    private String[] labels = new String[0];
    private int outputRows;
    private ByteBuffer inputBuffer;
    private float[] planes;

    public YoloRunner(String name, String modelAsset, String labelsAsset, float threshold) {
        this.name = name;
        this.modelAsset = modelAsset;
        this.labelsAsset = labelsAsset;
        this.threshold = threshold;
    }

    public String name() {
        return name;
    }

    public float threshold() {
        return threshold;
    }

    /** Label text in file order. Empty until the model has loaded. */
    public synchronized String[] labels() {
        return labels.clone();
    }

    public synchronized boolean isLoaded() {
        return interpreter != null;
    }

    /** Loads the model and labels once. Later calls do nothing. */
    public synchronized void load(Context context) throws IOException {
        if (interpreter != null) return;
        String[] loadedLabels = readLabels(context, labelsAsset);
        Interpreter created = new Interpreter(mapModel(context, modelAsset), newOptions());
        try {
            checkShapes(created);
            outputRows = created.getOutputTensor(0).shape()[1];
            inputBuffer = ByteBuffer.allocateDirect(3 * PLANE * 4).order(ByteOrder.nativeOrder());
            planes = new float[3 * PLANE];
        } catch (RuntimeException e) {
            created.close();
            throw e;
        }
        labels = loadedLabels;
        interpreter = created;
        Log.i(TAG, name + " loaded: " + modelAsset + ", " + labels.length + " labels, "
                + outputRows + " output rows");
    }

    /**
     * Runs one detection pass on an upright photo.
     *
     * @param upright the decoded, EXIF-corrected photo. It is not modified or recycled.
     */
    public synchronized Result detect(Context context, Bitmap upright) throws IOException {
        if (upright == null) throw new IllegalArgumentException("upright == null");
        load(context);
        long start = System.nanoTime();

        Letterbox letterbox = Letterbox.of(upright.getWidth(), upright.getHeight(), INPUT_SIZE);
        fillInput(upright, letterbox);

        float[][][] output = new float[1][outputRows][6];
        interpreter.run(inputBuffer, output);

        List<YoloDetection> detections = YoloParser.parse(
                output[0], labels, threshold, letterbox, OUTPUT_COORD_SCALE);
        List<float[]> topRaw = new ArrayList<>();
        for (int i = 0; i < Math.min(RAW_ROWS_LOGGED, outputRows); i++) {
            topRaw.add(output[0][i].clone());
        }
        long millis = (System.nanoTime() - start) / 1_000_000L;
        Result result = new Result(name, upright.getWidth(), upright.getHeight(), letterbox,
                threshold, detections, topRaw, millis);
        logResult(result);
        return result;
    }

    public synchronized void close() {
        if (interpreter != null) {
            interpreter.close();
            interpreter = null;
        }
        inputBuffer = null;
        planes = null;
    }

    private void fillInput(Bitmap upright, Letterbox letterbox) {
        Bitmap scaled = upright;
        if (letterbox.scaledWidth != upright.getWidth() || letterbox.scaledHeight != upright.getHeight()) {
            scaled = Bitmap.createScaledBitmap(upright, letterbox.scaledWidth, letterbox.scaledHeight, true);
        }
        Bitmap canvasBitmap = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(canvasBitmap);
            canvas.drawColor(Color.rgb(Letterbox.PAD_VALUE, Letterbox.PAD_VALUE, Letterbox.PAD_VALUE));
            canvas.drawBitmap(scaled, letterbox.padLeft, letterbox.padTop, null);
            int[] pixels = new int[PLANE];
            canvasBitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE);
            for (int i = 0; i < PLANE; i++) {
                int pixel = pixels[i];
                planes[i] = ((pixel >> 16) & 0xFF) / 255f;
                planes[PLANE + i] = ((pixel >> 8) & 0xFF) / 255f;
                planes[2 * PLANE + i] = (pixel & 0xFF) / 255f;
            }
        } finally {
            canvasBitmap.recycle();
            if (scaled != upright) scaled.recycle();
        }
        inputBuffer.rewind();
        FloatBuffer floats = inputBuffer.asFloatBuffer();
        floats.put(planes);
        inputBuffer.rewind();
    }

    private void checkShapes(Interpreter created) {
        Tensor in = created.getInputTensor(0);
        int[] inShape = in.shape();
        if (in.dataType() != DataType.FLOAT32 || inShape.length != 4 || inShape[0] != 1
                || inShape[1] != 3 || inShape[2] != INPUT_SIZE || inShape[3] != INPUT_SIZE) {
            throw new IllegalStateException(name + " model input is " + shapeText(in)
                    + ", expected FLOAT32 [1, 3, " + INPUT_SIZE + ", " + INPUT_SIZE + "].");
        }
        Tensor out = created.getOutputTensor(0);
        int[] outShape = out.shape();
        if (out.dataType() != DataType.FLOAT32 || outShape.length != 3 || outShape[0] != 1
                || outShape[1] <= 0 || outShape[2] != 6) {
            throw new IllegalStateException(name + " model output is " + shapeText(out)
                    + ", expected FLOAT32 [1, N, 6].");
        }
    }

    private static String shapeText(Tensor tensor) {
        return tensor.dataType() + " " + java.util.Arrays.toString(tensor.shape());
    }

    private static Interpreter.Options newOptions() {
        Interpreter.Options options = new Interpreter.Options();
        options.setNumThreads(Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors())));
        return options;
    }

    private static MappedByteBuffer mapModel(Context context, String asset) throws IOException {
        try (AssetFileDescriptor descriptor = context.getAssets().openFd(asset);
             FileInputStream stream = new FileInputStream(descriptor.getFileDescriptor())) {
            FileChannel channel = stream.getChannel();
            return channel.map(FileChannel.MapMode.READ_ONLY,
                    descriptor.getStartOffset(), descriptor.getDeclaredLength());
        } catch (IOException e) {
            throw new IOException("Model file " + asset + " not found in assets", e);
        }
    }

    private static String[] readLabels(Context context, String asset) throws IOException {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(context.getAssets().open(asset), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty()) lines.add(trimmed);
            }
        } catch (IOException e) {
            throw new IOException("Label file " + asset + " not found in assets", e);
        }
        if (lines.isEmpty()) throw new IOException("No labels in " + asset);
        return lines.toArray(new String[0]);
    }

    private static void logResult(Result result) {
        Log.i(TAG, result.model + ": image " + result.imageWidth + "x" + result.imageHeight
                + ", scale " + result.letterbox.scale + ", pad " + result.letterbox.padLeft + ","
                + result.letterbox.padTop + ", " + result.detections.size()
                + " detections >= " + result.threshold + ", " + result.millis + " ms");
        for (int i = 0; i < result.topRaw.size(); i++) {
            float[] row = result.topRaw.get(i);
            Log.d(TAG, result.model + " raw row " + i + ": " + java.util.Arrays.toString(row));
        }
        for (YoloDetection d : result.detections) {
            Log.i(TAG, String.format(java.util.Locale.US,
                    "%s det class=%d %s score=%.3f raw=[%.1f %.1f %.1f %.1f] norm=[%.4f %.4f %.4f %.4f]",
                    result.model, d.classIndex, d.label, d.score,
                    d.rawX1, d.rawY1, d.rawX2, d.rawY2, d.left, d.top, d.right, d.bottom));
        }
    }

    /** Everything one detection pass produced. */
    public static final class Result {
        public final String model;
        public final int imageWidth;
        public final int imageHeight;
        public final Letterbox letterbox;
        public final float threshold;
        /** At or above the threshold, highest score first. */
        public final List<YoloDetection> detections;
        /** First raw output rows, before any threshold, for coordinate checks. */
        public final List<float[]> topRaw;
        public final long millis;

        Result(String model, int imageWidth, int imageHeight, Letterbox letterbox, float threshold,
               List<YoloDetection> detections, List<float[]> topRaw, long millis) {
            this.model = model;
            this.imageWidth = imageWidth;
            this.imageHeight = imageHeight;
            this.letterbox = letterbox;
            this.threshold = threshold;
            this.detections = detections;
            this.topRaw = topRaw;
            this.millis = millis;
        }
    }
}
