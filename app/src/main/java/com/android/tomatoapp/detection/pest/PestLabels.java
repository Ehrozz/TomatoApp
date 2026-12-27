package com.android.tomatoapp.detection.pest;

import com.android.tomatoapp.detection.utils.ScanResultReader;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The one place that maps pest-model labels to DiseaseData names. To add a new worm type or
 * insect later, add one line to {@link #TITLES} (and a DiseaseData entry). No Android imports.
 *
 * <p>Current labels: aphids, flea_beetles, fruitworm, lady_beetle, melon_flies, whiteflies.
 */
public final class PestLabels {

    private static final Map<String, String> TITLES = new HashMap<>();

    static {
        TITLES.put("aphids", "Aphids");
        TITLES.put("flea beetles", "Flea Beetles");
        TITLES.put("fruitworm", "Fruit Worm (Fruit Borer)");
        TITLES.put("lady beetle", ScanResultReader.LADY_UNCONFIRMED);
        TITLES.put("melon flies", "Melon Fly");
        TITLES.put("whiteflies", "Whiteflies (Bemisia tabaci)");
    }

    private PestLabels() { }

    /** Lower case with underscores and dashes turned into spaces. */
    public static String key(String raw) {
        if (raw == null) return "";
        return raw.toLowerCase(Locale.ROOT)
                .replace('_', ' ')
                .replace('-', ' ')
                .replaceAll("\\s+", " ")
                .trim();
    }

    /** DiseaseData name and result title. Unknown labels are title cased so they still show. */
    public static String title(String raw) {
        String key = key(raw);
        String mapped = TITLES.get(key);
        return mapped != null ? mapped : titleCase(key);
    }

    /** Title without a trailing "(...)", for boxes and short lists. */
    public static String shortName(String raw) {
        String title = title(raw);
        int paren = title.indexOf(" (");
        String name = paren > 0 ? title.substring(0, paren) : title;
        return ScanResultReader.isLadyBeetle(name) ? "Lady Beetle" : name;
    }

    public static boolean isLadyBeetle(String raw) {
        return "lady beetle".equals(key(raw));
    }

    private static String titleCase(String text) {
        StringBuilder result = new StringBuilder();
        for (String word : text.split(" ")) {
            if (word.isEmpty()) continue;
            if (result.length() > 0) result.append(' ');
            result.append(Character.toUpperCase(word.charAt(0)));
            if (word.length() > 1) result.append(word.substring(1));
        }
        return result.toString();
    }
}
