package com.android.tomatoapp.detection;

/**
 * Switches for the in-memory ROI used as fruit and leaf model input.
 * The saved photo is never rewritten.
 *
 * <p>Combinations to compare:
 * <ul>
 *   <li>ROI crop off, blur off: {@link #ROI_CROP_ENABLED} = false, {@link #ROI_BLUR_ENABLED} = false</li>
 *   <li>ROI crop on, blur off: {@link #ROI_CROP_ENABLED} = true, {@link #ROI_BLUR_ENABLED} = false</li>
 *   <li>ROI crop on, blur on: both true, only after crop-only results look right</li>
 * </ul>
 */
public final class DetectionConfig {

    /** Square-crop to the ROI before the model sees the photo. */
    public static final boolean ROI_CROP_ENABLED = true;

    /** Blur the area outside the subject on the crop. Leave false until crop-only is compared. */
    public static final boolean ROI_BLUR_ENABLED = false;

    /** Extra margin around the ROI, as a fraction of its longer side. Passed to {@code ImagePrep.squareCrop}. */
    public static final float ROI_PADDING = 0.20f;

    /** Blur radius as a fraction of the crop side. */
    public static final float ROI_BLUR_RADIUS_FRACTION = 0.02f;

    /** Grows the subject mask so lesions on the edge stay sharp. */
    public static final float ROI_MASK_DILATE_FRACTION = 0.03f;

    /** Soft edge between the sharp subject and the blurred area, as a fraction of the crop side. */
    public static final float ROI_MASK_FEATHER_FRACTION = 0.02f;

    /** How long ROI segmentation may block the detection thread. */
    public static final long ROI_SEGMENTATION_TIMEOUT_MS = 2000L;

    /** Longest side of the bitmap sent to segmentation. The box is mapped back to full resolution. */
    public static final int ROI_SEGMENTATION_MAX_SIDE = 512;

    private DetectionConfig() { }
}
