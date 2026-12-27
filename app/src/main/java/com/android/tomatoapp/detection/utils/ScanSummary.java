package com.android.tomatoapp.detection.utils;

import com.android.tomatoapp.detection.leaf.LeafLabels;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One saved scan, read the same way Detection History classifies it.
 * Built from the title, description, and accuracy already stored on the entry.
 */
public final class ScanSummary {

    private static final Pattern CONDITION_PERCENT = Pattern.compile("\\((\\d+(?:\\.\\d+)?)%\\)");
    private static final Pattern FINDING = Pattern.compile(
            "(?i)contagious:\\s*(.+?)\\s*[^A-Za-z0-9]+\\s*severity:\\s*(.+)");

    public final String normalizedTitle;
    public final ScanResultReader.Kind kind;
    public final String scanType;
    public final String statusLabel;
    public final String name;
    public final String confidence;
    public final String confidenceBasis;
    public final String ripeness;
    public final String ripenessConfidence;
    public final String contagious;
    public final String severity;

    private ScanSummary(String normalizedTitle, ScanResultReader.Kind kind, String scanType,
                        String statusLabel, String name, String confidence, String confidenceBasis,
                        String ripeness, String ripenessConfidence, String contagious, String severity) {
        this.normalizedTitle = normalizedTitle;
        this.kind = kind;
        this.scanType = scanType;
        this.statusLabel = statusLabel;
        this.name = name;
        this.confidence = confidence;
        this.confidenceBasis = confidenceBasis;
        this.ripeness = ripeness;
        this.ripenessConfidence = ripenessConfidence;
        this.contagious = contagious;
        this.severity = severity;
    }

    public static ScanSummary of(String title, String description, String accuracy) {
        String raw = title == null ? "" : title.trim();
        String normalized = raw.contains("___") ? LeafLabels.pretty(raw) : raw;
        if (!ScanResultReader.isFruitResult(normalized, description)) {
            if ("Healthy Tomato".equals(normalized)) {
                normalized = "Healthy Tomato Leaf";
            } else if ("Not a Tomato".equalsIgnoreCase(normalized)) {
                normalized = "Not a Tomato Leaf";
            }
        }
        ScanResultReader.Kind kind = ScanResultReader.kindFrom(normalized, description);

        String scanType;
        if (ScanResultReader.isFruitResult(normalized, description)) {
            scanType = "Fruit";
        } else if ("Pest".equals(ScanResultReader.scanTypeTag(normalized, description))) {
            scanType = "Pest";
        } else {
            scanType = "Leaf";
        }

        String confidence = accuracy == null ? "" : accuracy;
        String confidenceBasis = "Overall";
        if (kind == ScanResultReader.Kind.DISEASE
                || kind == ScanResultReader.Kind.DISORDER
                || kind == ScanResultReader.Kind.HEALTHY) {
            String condition = ScanResultReader.conditionLine(description);
            if (!condition.isEmpty() && !ScanResultReader.conditionIsUncertain(description)) {
                Matcher percents = CONDITION_PERCENT.matcher(condition);
                String last = null;
                while (percents.find()) last = percents.group(1);
                if (last != null) {
                    confidence = last + "%";
                    confidenceBasis = "Condition";
                }
            }
        }

        String ripeness = ripenessStage(description);
        String ripenessConfidence = ripeness.isEmpty() || accuracy == null ? "" : accuracy;

        String contagious = "";
        String severity = "";
        if (kind == ScanResultReader.Kind.HEALTHY || ScanResultReader.isLadyBeetle(normalized)) {
            // Healthy and lady beetle: no contagious or severity findings.
        } else {
            contagious = "Unknown";
            severity = "Unknown";
            Matcher finding = FINDING.matcher(ScanResultReader.findingTypeLine(normalized, description));
            if (finding.find()) {
                contagious = finding.group(1).trim();
                severity = finding.group(2).trim();
            }
            if (kind == ScanResultReader.Kind.UNCERTAIN || kind == ScanResultReader.Kind.UNKNOWN) {
                contagious = "Unknown";
            }
        }

        return new ScanSummary(
                normalized,
                kind,
                scanType,
                ScanResultReader.typeWord(kind),
                displayName(normalized),
                confidence,
                confidenceBasis,
                ripeness,
                ripenessConfidence,
                contagious,
                severity);
    }

    private static String displayName(String normalized) {
        String text = normalized == null ? "" : normalized.trim();
        text = text.replaceFirst("\\s*\\([^)]*\\)\\s*$", "").trim();
        return text.isEmpty() ? "Unknown" : text;
    }

    /** Stage after "Ripeness:", stopped at " (" or " ·". Empty when the line is not a confirmed stage. */
    private static String ripenessStage(String description) {
        String line = ScanResultReader.ripenessLine(description);
        if (line.isEmpty()) return "";
        String lower = line.toLowerCase(Locale.ROOT);
        if (lower.contains("not confirmed") || lower.contains("possibly") || lower.contains("unsure")
                || lower.contains("not determined")) {
            return "";
        }
        int marker = lower.indexOf("ripeness:");
        String rest = line.substring(marker + "ripeness:".length()).trim();
        int cut = rest.length();
        int paren = rest.indexOf(" (");
        int dot = rest.indexOf(" ·");
        if (paren >= 0) cut = Math.min(cut, paren);
        if (dot >= 0) cut = Math.min(cut, dot);
        return rest.substring(0, cut).trim();
    }
}
