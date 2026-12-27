package com.android.tomatoapp.detection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One labeled box to draw on the results photo. Coordinates are normalized to the upright photo
 * (0..1), so they line up at any display size. No Android imports.
 *
 * <p>Boxes are saved with history as plain text (one box per line) by {@link #encode} and read
 * back by {@link #decode}. Anything that cannot be read is skipped, so a damaged or older entry
 * simply shows fewer boxes instead of failing to open.
 */
public final class ScanBox {

    /** Neutral information, for example a ripeness stage. */
    public static final int TONE_INFO = 0;
    public static final int TONE_OK = 1;
    public static final int TONE_WARN = 2;
    public static final int TONE_ALERT = 3;

    private static final String VERSION_LINE = "boxes1";

    public final String label;
    /** Detection score, 0..1. Not a calibrated probability. */
    public final float score;
    public final int tone;
    public final float left;
    public final float top;
    public final float right;
    public final float bottom;

    public ScanBox(String label, float score, int tone,
                   float left, float top, float right, float bottom) {
        this.label = label == null ? "" : label;
        this.score = score;
        this.tone = tone;
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    /** Text drawn on the box, for example {@code "Ripe 76%"}. */
    public String caption() {
        return label + " " + Math.round(score * 100f) + "%";
    }

    public static String encode(List<ScanBox> boxes) {
        if (boxes == null || boxes.isEmpty()) return "";
        StringBuilder text = new StringBuilder(VERSION_LINE);
        for (ScanBox box : boxes) {
            text.append('\n')
                    .append(clean(box.label)).append('|')
                    .append(String.format(Locale.US, "%.4f|%d|%.5f|%.5f|%.5f|%.5f",
                            box.score, box.tone, box.left, box.top, box.right, box.bottom));
        }
        return text.toString();
    }

    public static List<ScanBox> decode(String text) {
        List<ScanBox> boxes = new ArrayList<>();
        if (text == null || text.isEmpty()) return boxes;
        String[] lines = text.split("\n");
        if (lines.length == 0 || !VERSION_LINE.equals(lines[0].trim())) return boxes;
        for (int i = 1; i < lines.length; i++) {
            String[] part = lines[i].split("\\|");
            if (part.length != 7) continue;
            try {
                float l = Float.parseFloat(part[3]);
                float t = Float.parseFloat(part[4]);
                float r = Float.parseFloat(part[5]);
                float b = Float.parseFloat(part[6]);
                if (!(r > l) || !(b > t)) continue;
                boxes.add(new ScanBox(part[0], Float.parseFloat(part[1]),
                        Integer.parseInt(part[2]), l, t, r, b));
            } catch (NumberFormatException ignored) {
                // Skip a damaged line.
            }
        }
        return boxes;
    }

    private static String clean(String label) {
        return label.replace('|', '/').replace('\n', ' ').replace('\r', ' ');
    }
}
