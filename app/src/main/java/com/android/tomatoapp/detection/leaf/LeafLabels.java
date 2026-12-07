package com.android.tomatoapp.detection.leaf;

import java.util.Locale;

/**
 * Names for leaf-model classes. Callers that load the model or compare scores
 * keep the raw label; anything a person can read goes through this mapping.
 */
public final class LeafLabels {

    private LeafLabels() { }

    /** Name shown to the user. The result never contains "___" or "_". */
    public static String pretty(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        switch (trimmed) {
            case "Tomato___Bacterial_spot":
                return "Bacterial Spot";
            case "Tomato___Early_blight":
                return "Early Blight";
            case "Tomato___Leaf_Mold":
                return "Leaf Mold";
            case "Tomato___Tomato_Yellow_Leaf_Curl_Virus":
                return "Tomato Yellow Leaf Curl Virus";
            case "Tomato___healthy":
            case "healthy":
                return "Healthy Tomato Leaf";
            case "disease":
                return "Disease";
            default:
                break;
        }
        if (isNotTomato(trimmed)) return "Not a Tomato Leaf";
        return fallback(trimmed);
    }

    /**
     * DiseaseData key for this class, matching the previous LeafDecision names.
     * Null when the class is not a disease entry (including not-a-tomato and gate "disease").
     */
    public static String lookupKey(String raw) {
        if (raw == null) return null;
        switch (raw.trim()) {
            case "Tomato___Bacterial_spot":
                return "Bacterial Spot (Xanthomonas spp.)";
            case "Tomato___Early_blight":
                return "Early Blight (Alternaria solani)";
            case "Tomato___Leaf_Mold":
                return "Leaf Mold (Passalora fulva)";
            case "Tomato___Tomato_Yellow_Leaf_Curl_Virus":
                return "Tomato Yellow Leaf Curl Virus (TYLCV)";
            case "Tomato___healthy":
            case "healthy":
                return "Healthy Tomato Leaf";
            case "disease":
                return null;
            default:
                return null;
        }
    }

    private static boolean isNotTomato(String raw) {
        String compact = raw.toLowerCase(Locale.ROOT)
                .replace("_", "")
                .replace("-", "")
                .replace(" ", "");
        return "nottomato".equals(compact) || "nontomato".equals(compact);
    }

    private static String fallback(String raw) {
        String text = raw.startsWith("Tomato___") ? raw.substring("Tomato___".length()) : raw;
        text = text.replace("___", " ").replace("_", " ").trim();
        String[] words = text.split("\\s+");
        StringBuilder result = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) continue;
            if (result.length() > 0) result.append(' ');
            result.append(Character.toUpperCase(word.charAt(0)));
            if (word.length() > 1) {
                result.append(word.substring(1).toLowerCase(Locale.ROOT));
            }
        }
        return result.toString();
    }
}
