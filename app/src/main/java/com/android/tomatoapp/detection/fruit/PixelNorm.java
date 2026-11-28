package com.android.tomatoapp.detection.fruit;

/**
 * How a float model reads RGB pixels.
 * RAW_255 is the current fruit/leaf behavior (0–255 floats).
 */
public enum PixelNorm {
    RAW_255,
    ZERO_ONE,
    MINUS_ONE_ONE
}
