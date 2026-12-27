package com.android.tomatoapp.detection.fruit;

import java.util.Locale;

/**
 * Names for the ripeness and fruit-condition models. The label files are read in file order
 * by the runner. This class only turns a label into a key and into text the user can read.
 * No Android imports.
 */
public final class FruitLabels {

    public static final String ANTHRACNOSE = "anthracnose";
    public static final String BLOSSOM_END_ROT = "blossom end rot";
    public static final String BLOTCHY_RIPENING = "blotchy ripening";
    public static final String CRACKS = "cracks";
    public static final String HEALTHY = "healthy";
    public static final String SUN_SCALD = "sun scald";
    public static final String WORM = "worm";

    public static final String ROTTEN = "rotten";
    public static final String UNRIPE = "unripe";
    public static final String OVERRIPE = "overripe";

    private FruitLabels() { }

    /** Lower case, with underscores, dashes and repeated spaces turned into single spaces. */
    public static String key(String raw) {
        if (raw == null) return "";
        return raw.toLowerCase(Locale.ROOT)
                .replace('_', ' ')
                .replace('-', ' ')
                .replaceAll("\\s+", " ")
                .trim();
    }

    /** "Ripe", "Unripe", "Overripe" or "Rotten". Unknown labels are title cased. */
    public static String stageName(String raw) {
        String key = key(raw);
        switch (key) {
            case "ripe": return "Ripe";
            case UNRIPE: return "Unripe";
            case OVERRIPE: return "Overripe";
            case ROTTEN: return "Rotten";
            default: return titleCase(key);
        }
    }

    /** Short name shown in lists and on boxes. Cracks is "Fruit Cracking". */
    public static String conditionName(String raw) {
        String key = key(raw);
        switch (key) {
            case ANTHRACNOSE: return "Anthracnose";
            case BLOSSOM_END_ROT: return "Blossom End Rot";
            case BLOTCHY_RIPENING: return "Blotchy Ripening";
            case CRACKS: return "Fruit Cracking";
            case HEALTHY: return "Healthy";
            case SUN_SCALD: return "Sun Scald";
            case WORM: return "Fruit Worm";
            default: return titleCase(key);
        }
    }

    /**
     * True for conditions that mark a damaged area, so several boxes on one tomato are shown as
     * "N spots". Healthy and blotchy ripening describe the whole tomato.
     */
    public static boolean isAreaClass(String raw) {
        switch (key(raw)) {
            case ANTHRACNOSE:
            case BLOSSOM_END_ROT:
            case CRACKS:
            case SUN_SCALD:
            case WORM:
                return true;
            default:
                return false;
        }
    }

    private static String titleCase(String text) {
        if (text.isEmpty()) return text;
        StringBuilder out = new StringBuilder();
        for (String word : text.split(" ")) {
            if (word.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }
}
