package com.android.tomatoapp.detection.ml;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.util.Log;

import com.android.tomatoapp.detection.fruit.PixelNorm;

import org.tensorflow.lite.DataType;
import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.Tensor;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;

/**
 * Shared MobileNet input path for the fruit and leaf models.
 * Float pixels default to 0–255. The temporary sweep logs the other two modes and does not change the saved result.
 */
public final class TfliteImageModel {

    private static final String TAG = "TfliteImageModel";

    private TfliteImageModel() { }

    public static Interpreter openInterpreter(MappedByteBuffer model) {
        Interpreter.Options options = new Interpreter.Options();
        options.setNumThreads(2);
        try {
            options.setUseXNNPACK(true);
        } catch (Exception ignored) {
            // XNNPACK is not available on every device.
        }
        return new Interpreter(model, options);
    }

    public static MappedByteBuffer loadModel(Context context, String name) throws IOException {
        return loadModel(context, name, "Model file " + name);
    }

    /** described is the sentence subject, for example "Leaf model file leaf_model.tflite". */
    public static MappedByteBuffer loadModel(Context context, String name, String described) throws IOException {
        try (AssetFileDescriptor asset = context.getAssets().openFd(name);
             FileInputStream stream = new FileInputStream(asset.getFileDescriptor())) {
            FileChannel channel = stream.getChannel();
            return channel.map(FileChannel.MapMode.READ_ONLY, asset.getStartOffset(), asset.getDeclaredLength());
        } catch (IOException e) {
            String message = described + " not found in assets";
            Log.e(TAG, message, e);
            throw new IOException(message, e);
        }
    }

    public static String[] loadLabels(Context context, String name) throws IOException {
        return loadLabels(context, name, "Label file " + name);
    }

    /** described is the sentence subject, for example "Leaf label file leaf_labels.txt". */
    public static String[] loadLabels(Context context, String name, String described) throws IOException {
        InputStream opened;
        try {
            opened = openLabelStream(context, name);
        } catch (IOException e) {
            String message = described + " not found in assets";
            Log.e(TAG, message, e);
            throw new IOException(message, e);
        }
        ArrayList<String> labels = new ArrayList<>();
        try (InputStream stream = opened;
             BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                labels.add(line.replaceFirst("^\\d+[\\s:.\\-]+", "").trim());
            }
        }
        if (labels.isEmpty()) {
            throw new IOException("No labels in " + name);
        }
        return labels.toArray(new String[0]);
    }

    /** Tries name, then name.txt, so a doubled extension still loads. */
    private static InputStream openLabelStream(Context context, String name) throws IOException {
        try {
            return context.getAssets().open(name);
        } catch (IOException first) {
            return context.getAssets().open(name + ".txt");
        }
    }

    public static int outputClasses(Interpreter interpreter) {
        int[] shape = interpreter.getOutputTensor(0).shape();
        return shape.length == 0 ? 0 : shape[shape.length - 1];
    }

    public static void checkOutput(Interpreter interpreter, String[] labels, String name) {
        int classes = outputClasses(interpreter);
        if (classes != labels.length) {
            String message = name + " output size " + classes
                    + " does not match " + labels.length + " labels.";
            Log.e(TAG, message);
            throw new IllegalStateException(message);
        }
    }

    /**
     * TEMPORARY. Logs the top 3 labels for every normalization mode.
     * Callers still save the result from their configured mode.
     */
    public static void logNormSweep(String tag, String modelName, Interpreter interpreter,
                                    Prepared image, String[] labels) {
        for (PixelNorm mode : PixelNorm.values()) {
            try {
                float[] probs = inferAveraged(interpreter, image, mode);
                Log.i(tag, "TEMPORARY norm sweep " + modelName + " " + mode.name()
                        + " dtype=" + interpreter.getInputTensor(0).dataType()
                        + " top3=" + formatTop3("", labels, probs).replace('\n', ' '));
            } catch (Exception e) {
                Log.w(tag, "TEMPORARY norm sweep failed for " + modelName + " " + mode, e);
            }
        }
    }

    public static float[] inferAveraged(Interpreter interpreter, Prepared image, PixelNorm norm) {
        float[] straight = infer(interpreter, image.pixels, image.width, image.height, norm);
        float[] flipped = infer(interpreter, image.flippedPixels, image.width, image.height, norm);
        float[] averaged = new float[straight.length];
        for (int i = 0; i < straight.length; i++) {
            averaged[i] = (straight[i] + flipped[i]) / 2f;
        }
        return averaged;
    }

    public static Prepared prepare(Interpreter interpreter, Bitmap bitmap) {
        int[] shape = interpreter.getInputTensor(0).shape();
        int height = shape.length >= 3 ? shape[1] : 224;
        int width = shape.length >= 3 ? shape[2] : 224;
        Bitmap square = ImagePrep.squareCrop(bitmap, null, 0f);
        Bitmap sized = ImagePrep.toModelSize(square, width, height);
        if (square != bitmap && square != sized && !square.isRecycled()) {
            square.recycle();
        }
        boolean recycle = sized != bitmap;
        int[] pixels = new int[width * height];
        sized.getPixels(pixels, 0, width, 0, 0, width, height);
        Matrix matrix = new Matrix();
        matrix.setScale(-1f, 1f);
        Bitmap flipped = Bitmap.createBitmap(sized, 0, 0, width, height, matrix, true);
        int[] flippedPixels = new int[width * height];
        flipped.getPixels(flippedPixels, 0, width, 0, 0, width, height);
        flipped.recycle();
        return new Prepared(pixels, flippedPixels, width, height, recycle ? sized : null);
    }

    public static String formatTop3(String heading, String[] labels, float[] probs) {
        int[] order = order(probs);
        StringBuilder text = new StringBuilder();
        if (heading != null && heading.length() > 0) text.append(heading).append('\n');
        int shown = Math.min(3, order.length);
        for (int i = 0; i < shown; i++) {
            if (i > 0) text.append('\n');
            int index = order[i];
            text.append(i + 1).append(". ").append(labels[index].trim())
                    .append(" (").append(String.format(Locale.US, "%.1f%%", probs[index] * 100f)).append(')');
        }
        return text.toString();
    }

    public static String distribution(String[] labels, float[] probs) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < labels.length; i++) {
            if (i > 0) text.append(';');
            text.append(labels[i].trim()).append('=')
                    .append(String.format(Locale.US, "%.4f", probs[i]));
        }
        return text.toString();
    }

    public static String topLine(String[] labels, float[] probs, int rank) {
        int[] ranked = order(probs);
        if (rank >= ranked.length) return "";
        return labels[ranked[rank]].trim();
    }

    public static String topProb(float[] probs, int rank) {
        int[] ranked = order(probs);
        if (rank >= ranked.length) return "";
        return String.format(Locale.US, "%.4f", probs[ranked[rank]]);
    }

    private static float[] infer(Interpreter interpreter, int[] pixels, int width, int height, PixelNorm norm) {
        Tensor inputTensor = interpreter.getInputTensor(0);
        Tensor outputTensor = interpreter.getOutputTensor(0);
        ByteBuffer input = ByteBuffer.allocateDirect(inputTensor.numBytes()).order(ByteOrder.nativeOrder());
        writePixels(input, pixels, width, height, inputTensor, norm);
        input.rewind();

        int classes = outputClasses(interpreter);
        DataType outType = outputTensor.dataType();
        float[] values;
        if (outType == DataType.FLOAT32) {
            float[][] output = new float[1][classes];
            interpreter.run(input, output);
            values = output[0];
        } else if (outType == DataType.UINT8 || outType == DataType.INT8) {
            byte[][] output = new byte[1][classes];
            interpreter.run(input, output);
            values = dequantize(output[0], outputTensor, outType == DataType.INT8);
        } else {
            throw new IllegalStateException("Unsupported output type " + outType);
        }
        return maybeSoftmax(values);
    }

    private static void writePixels(ByteBuffer input, int[] pixels, int width, int height,
                                    Tensor tensor, PixelNorm norm) {
        DataType type = tensor.dataType();
        float scale = tensor.quantizationParams().getScale();
        int zeroPoint = tensor.quantizationParams().getZeroPoint();
        int count = width * height;
        if (type == DataType.FLOAT32) {
            for (int i = 0; i < count; i++) {
                int pixel = pixels[i];
                input.putFloat(normalize((pixel >> 16) & 0xFF, norm));
                input.putFloat(normalize((pixel >> 8) & 0xFF, norm));
                input.putFloat(normalize(pixel & 0xFF, norm));
            }
            return;
        }
        if (type != DataType.UINT8 && type != DataType.INT8) {
            throw new IllegalStateException("Unsupported input type " + type);
        }
        boolean signed = type == DataType.INT8;
        for (int i = 0; i < count; i++) {
            int pixel = pixels[i];
            input.put(quantize((pixel >> 16) & 0xFF, norm, scale, zeroPoint, signed));
            input.put(quantize((pixel >> 8) & 0xFF, norm, scale, zeroPoint, signed));
            input.put(quantize(pixel & 0xFF, norm, scale, zeroPoint, signed));
        }
    }

    static float normalize(int channel, PixelNorm norm) {
        if (norm == PixelNorm.ZERO_ONE) return channel / 255f;
        if (norm == PixelNorm.MINUS_ONE_ONE) return (channel / 127.5f) - 1f;
        return channel;
    }

    private static byte quantize(int channel, PixelNorm norm, float scale, int zeroPoint, boolean signed) {
        int quantized;
        if (norm == PixelNorm.RAW_255 || scale == 0f) {
            quantized = channel;
        } else {
            float real = normalize(channel, norm);
            quantized = Math.round(real / scale) + zeroPoint;
        }
        if (signed) {
            quantized -= 128;
            quantized = Math.max(-128, Math.min(127, quantized));
        } else {
            quantized = Math.max(0, Math.min(255, quantized));
        }
        return (byte) quantized;
    }

    private static float[] dequantize(byte[] raw, Tensor tensor, boolean signed) {
        float scale = tensor.quantizationParams().getScale();
        int zeroPoint = tensor.quantizationParams().getZeroPoint();
        float[] values = new float[raw.length];
        for (int i = 0; i < raw.length; i++) {
            int q = signed ? raw[i] : (raw[i] & 0xFF);
            values[i] = scale == 0f ? q : (q - zeroPoint) * scale;
        }
        return values;
    }

    static float[] maybeSoftmax(float[] values) {
        float sum = 0f;
        float max = Float.NEGATIVE_INFINITY;
        float min = Float.POSITIVE_INFINITY;
        for (float value : values) {
            sum += value;
            max = Math.max(max, value);
            min = Math.min(min, value);
        }
        if (min >= 0f && max <= 1f && Math.abs(sum - 1f) < 0.01f) {
            return values.clone();
        }
        float[] probabilities = new float[values.length];
        float maxLogit = max;
        float expSum = 0f;
        for (int i = 0; i < values.length; i++) {
            probabilities[i] = (float) Math.exp(values[i] - maxLogit);
            expSum += probabilities[i];
        }
        if (expSum > 0f) {
            for (int i = 0; i < probabilities.length; i++) probabilities[i] /= expSum;
        }
        return probabilities;
    }

    private static int[] order(float[] probs) {
        int[] indices = new int[probs.length];
        for (int i = 0; i < indices.length; i++) indices[i] = i;
        for (int i = 0; i < indices.length; i++) {
            int best = i;
            for (int j = i + 1; j < indices.length; j++) {
                if (probs[indices[j]] > probs[indices[best]]) best = j;
            }
            int swap = indices[i];
            indices[i] = indices[best];
            indices[best] = swap;
        }
        return indices;
    }

    public static final class Prepared {
        public final int[] pixels;
        public final int[] flippedPixels;
        public final int width;
        public final int height;
        final Bitmap owned;

        Prepared(int[] pixels, int[] flippedPixels, int width, int height, Bitmap owned) {
            this.pixels = pixels;
            this.flippedPixels = flippedPixels;
            this.width = width;
            this.height = height;
            this.owned = owned;
        }

        public void recycle() {
            if (owned != null && !owned.isRecycled()) owned.recycle();
        }
    }
}
