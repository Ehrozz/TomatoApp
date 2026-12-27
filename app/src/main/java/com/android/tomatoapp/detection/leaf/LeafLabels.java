package com.android.tomatoapp.detection.leaf;

import java.util.Locale;

/**
 * Names for leaf-model classes, in one place. The runner keeps the raw label; anything a person
 * can read goes through {@link #pretty}, and DiseaseData is looked up with {@link #lookupKey}.
 *
 * <p>Current model labels: Early Blight, Healthy Tomato Leaf, Leaf Mold, Septoria Leaf Spot,
 * Yellow Leaf Curl Virus. Names from the retired MobileNetV2 model ("Tomato___Early_blight" and
 * so on) still map, so old history entries keep their names. No Android imports.
 */
public final class LeafLabels {

    private LeafLabels() { }

    /** Name shown to the user. The result never contains "___" or "_". */
    public static String pretty(String raw) {
        String key = key(raw);
        switch (key) {
            case "early blight":
                return "Early Blight";
            case "leaf mold":
                return "Leaf Mold";
            case "septoria leaf spot":
                return "Septoria Leaf Spot";
            case "yellow leaf curl virus":
                return "Tomato Yellow Leaf Curl Virus";
            case "bacterial spot":
                return "Bacterial Spot";
            case "healthy":
            case "healthy tomato leaf":
                return "Healthy Tomato Leaf";
            case "disease":
                return "Disease";
            default:
                break;
        }
        if (isNotTomato(key)) return "Not a Tomato Leaf";
        return titleCase(key);
    }

    /** DiseaseData key for this class. Null when the class has no entry of its own. */
    public static String lookupKey(String raw) {
        switch (key(raw)) {
            case "early blight":
                return "Early Blight (Alternaria solani)";
            case "leaf mold":
                return "Leaf Mold (Passalora fulva)";
            case "septoria leaf spot":
                return "Septoria Leaf Spot (Septoria lycopersici)";
            case "yellow leaf curl virus":
                return "Tomato Yellow Leaf Curl Virus (TYLCV)";
            case "bacterial spot":
                return "Bacterial Spot (Xanthomonas spp.)";
            case "healthy":
            case "healthy tomato leaf":
                return "Healthy Tomato Leaf";
            default:
                return null;
        }
    }

    public static boolean isHealthy(String raw) {
        String key = key(raw);
        return "healthy".equals(key) || "healthy tomato leaf".equals(key);
    }

    /** Lower case, separators turned into spaces, and a leading "tomato" dropped. */
    static String key(String raw) {
        if (raw == null) return "";
        String text = raw.toLowerCase(Locale.ROOT)
                .replace("___", " ")
                .replace('_', ' ')
                .replace('-', ' ')
                .replaceAll("\\s+", " ")
                .trim();
        // "Tomato___Tomato_Yellow_Leaf_Curl_Virus" has the word twice.
        while (text.startsWith("tomato ")) text = text.substring("tomato ".length());
        return text;
    }

    private static boolean isNotTomato(String key) {
        String compact = key.replace(" ", "");
        return "nottomato".equals(compact) || "nontomato".equals(compact);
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
