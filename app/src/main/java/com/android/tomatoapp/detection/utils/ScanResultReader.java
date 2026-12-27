package com.android.tomatoapp.detection.utils;

import java.util.Locale;

/**
 * Reads a saved scan from its title and description.
 * History does not store the new fruit fields, so the results screen rebuilds them from these two.
 */
public final class ScanResultReader {

    public static final String LADY_UNCONFIRMED = "Lady Beetle (Species Unconfirmed)";
    public static final String LADY_BENEFICIAL = "Lady Beetle (Likely Beneficial)";
    public static final String LADY_PEST = "Lady Beetle (Likely Pest, Epilachna)";

    public enum Kind {
        DISEASE, DISORDER, HEALTHY, ROTTEN, UNCERTAIN, UNKNOWN, BENEFICIAL, PEST
    }

    private ScanResultReader() { }

    /** True when the title is any lady beetle result (plain or state-tagged). */
    public static boolean isLadyBeetle(String title) {
        return lower(title).contains("lady beetle");
    }

    /**
     * Lady beetle state from the title. Plain "Lady Beetle" and other untagged
     * lady titles count as Unconfirmed (old history).
     */
    public static String ladyState(String title) {
        if (!isLadyBeetle(title)) return null;
        String name = title == null ? "" : title.trim();
        if (LADY_BENEFICIAL.equalsIgnoreCase(name) || lower(name).contains("likely beneficial")) {
            return LADY_BENEFICIAL;
        }
        if (LADY_PEST.equalsIgnoreCase(name) || lower(name).contains("likely pest")) {
            return LADY_PEST;
        }
        return LADY_UNCONFIRMED;
    }

    public static Kind kindFromTitle(String title) {
        String name = lower(title);
        if (name.isEmpty()) return Kind.UNKNOWN;
        // Lady beetle titles first — never classify them via pest-word or disease rules.
        if (isLadyBeetle(title)) {
            String state = ladyState(title);
            if (LADY_BENEFICIAL.equals(state)) return Kind.BENEFICIAL;
            if (LADY_PEST.equals(state)) return Kind.PEST;
            return Kind.UNCERTAIN;
        }
        if (name.contains("condition unconfirmed")) return Kind.UNCERTAIN;
        if (isInfectiousDisease(title)) return Kind.DISEASE;
        if (name.contains("rotten")) return Kind.ROTTEN;
        if (name.contains("healthy")) return Kind.HEALTHY;
        if (isPestTitle(name)) return Kind.PEST;
        if (isDisorderTitle(name)) return Kind.DISORDER;
        return Kind.UNKNOWN;
    }

    /**
     * Insect and worm results from the pest model, and "worm" from the fruit-condition model.
     * Lady beetles are handled before this and never reach it.
     */
    public static boolean isPestTitle(String title) {
        String name = lower(title);
        return name.contains("aphid")
                || name.contains("flea beetle")
                || name.contains("fruit worm")
                || name.contains("fruitworm")
                || name.contains("melon fly")
                || name.contains("whitefl")
                || name.contains("leaf miner")
                || name.equals("worms");
    }

    /**
     * Rotten Fruit stays rotten even when the condition line is uncertain.
     * Every other uncertain condition line is Unconfirmed.
     */
    public static Kind kindFrom(String title, String description) {
        if (isLadyBeetle(title)) {
            return kindFromTitle(title);
        }
        if (conditionIsUncertain(description) && !lower(title).contains("rotten")) {
            return Kind.UNCERTAIN;
        }
        return kindFromTitle(title);
    }

    /** The "Condition: ..." line, or empty when an older scan has none. */
    public static String conditionLine(String description) {
        if (description == null) return "";
        String[] lines = description.split("\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (lower(trimmed).startsWith("condition:")) return trimmed;
        }
        return "";
    }

    /** Possibly, Unsure between, or the condition model did not recognize the fruit. */
    public static boolean conditionIsUncertain(String description) {
        String line = lower(conditionLine(description));
        return line.startsWith("condition: possibly")
                || line.startsWith("condition: unsure between")
                || line.startsWith("condition: unconfirmed")
                || line.contains("did not recognize");
    }

    /** Infectious diseases. Physiological disorders are not included. */
    public static boolean isInfectiousDisease(String title) {
        String name = lower(title);
        return name.contains("anthracnose")
                || name.contains("bacterial spot")
                || name.contains("early blight")
                || name.contains("late blight")
                || name.contains("septoria")
                || name.contains("leaf mold")
                || name.contains("yellow leaf curl")
                || name.contains("leaf curl virus");
    }

    public static boolean hasRipenessLine(String description) {
        return lower(description).contains("ripeness:");
    }

    /** First "Ripeness: ..." line, or empty when the description has none. */
    public static String ripenessLine(String description) {
        if (description == null) return "";
        String[] lines = description.split("\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (lower(trimmed).startsWith("ripeness:")) return trimmed;
        }
        return "";
    }

    public static String headlineFrom(String headlineExtra, String description, String title) {
        if (headlineExtra != null && !headlineExtra.trim().isEmpty()) return headlineExtra.trim();
        if (hasRipenessLine(description) && description != null) {
            String first = description.trim();
            int breakAt = first.indexOf('\n');
            if (breakAt > 0) first = first.substring(0, breakAt).trim();
            if (!first.isEmpty()) return first;
        }
        return title == null ? "" : title;
    }

    /**
     * Fruit scans are the ones that carry a ripeness line, or a fruit-only title.
     * "Fruit Cracking" is a condition, not a ripeness tag.
     */
    public static boolean isFruitResult(String title, String description) {
        if (hasRipenessLine(description)) return true;
        String name = lower(title);
        return name.contains("anthracnose")
                || name.contains("rotten")
                || isDisorderTitle(name);
    }

    /** History chip text: Fruit, Pest, or Disease. Never "Ripeness" for a cracked fruit. */
    public static String scanTypeTag(String title, String description) {
        if (hasRipenessLine(description)) return "Fruit";
        String name = lower(title);
        if (name.contains("pest") || name.contains("mite") || name.contains("whitefl")
                || name.contains("aphid") || name.contains("flea") || name.contains("miner")
                || name.contains("melon fly") || name.contains("lady beetle")
                || name.contains("worm") || name.contains("fly")) {
            return "Pest";
        }
        return "Disease";
    }

    public static String typeWord(Kind kind) {
        switch (kind) {
            case DISEASE: return "Disease";
            case DISORDER: return "Disorder";
            case HEALTHY: return "Healthy";
            case ROTTEN: return "Rotten";
            case UNCERTAIN: return "Unconfirmed";
            case BENEFICIAL: return "Beneficial";
            case PEST: return "Pest";
            default: return "Uncertain";
        }
    }

    public static String severityLabel(String title, String description) {
        if (isLadyBeetle(title)) return "";
        Kind kind = kindFromTitle(title);
        if (kind == Kind.HEALTHY) return "";
        if (kind == Kind.DISEASE || kind == Kind.ROTTEN) return "High";
        if (kind == Kind.DISORDER) {
            String name = lower(title);
            if (name.contains("blossom") || name.contains("crack")) return "Medium";
            return "Low";
        }
        return "Unknown";
    }

    /**
     * One line, with no leading type word.
     * Healthy fruit/leaf scans omit contagious and severity.
     * Lady beetle results also omit contagious and severity.
     * An uncertain condition is Unknown / Unknown. Rotten with no condition line is Unknown / High.
     */
    public static String findingTypeLine(String title, String description) {
        if (isLadyBeetle(title)) {
            return "";
        }
        Kind kind = kindFrom(title, description);
        if (kind == Kind.HEALTHY) {
            return "";
        }
        if (conditionIsUncertain(description)) {
            return "Contagious: Unknown · Severity: Unknown";
        }
        if (rottenWithoutCondition(title, description)) {
            return "Contagious: Unknown · Severity: High";
        }
        String contagious = kind == Kind.DISEASE ? "Yes" : "No";
        return "Contagious: " + contagious + " · Severity: " + severityLabel(title, description);
    }

    /** Plain rotten fruit: the title says rotten and the description has no condition line. */
    private static boolean rottenWithoutCondition(String title, String description) {
        if (!conditionLine(description).isEmpty()) return false;
        String name = lower(title);
        if (!name.contains("rotten")) return false;
        return !isInfectiousDisease(title) && !isDisorderTitle(name);
    }

    private static boolean isDisorderTitle(String lowerTitle) {
        return lowerTitle.contains("blossom end rot")
                || lowerTitle.contains("blotchy ripening")
                || lowerTitle.contains("fruit cracking")
                || lowerTitle.contains("sun scald")
                || lowerTitle.contains("cracking");
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
