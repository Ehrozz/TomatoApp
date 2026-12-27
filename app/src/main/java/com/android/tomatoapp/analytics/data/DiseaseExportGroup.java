package com.android.tomatoapp.analytics.data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DiseaseExportGroup {
    public static class Row {
        public final String isoDate;
        public final String displayDate;
        public final int phase;
        public final String scanType;
        public final String disease;
        public final String status;
        public final String ripeness;
        public final String ripenessConfidence;
        public final String contagious;
        public final String severity;
        public final String confidence;
        public final String confidenceBasis;
        public final boolean lowConfidenceWarning;

        public Row(String isoDate, String displayDate, int phase, String scanType, String disease,
                   String status, String ripeness, String ripenessConfidence, String contagious,
                   String severity, String confidence, String confidenceBasis,
                   boolean lowConfidenceWarning) {
            this.isoDate = isoDate;
            this.displayDate = displayDate;
            this.phase = phase;
            this.scanType = scanType;
            this.disease = disease;
            this.status = status;
            this.ripeness = ripeness;
            this.ripenessConfidence = ripenessConfidence;
            this.contagious = contagious;
            this.severity = severity;
            this.confidence = confidence;
            this.confidenceBasis = confidenceBasis;
            this.lowConfidenceWarning = lowConfidenceWarning;
        }
    }

    public final String programId;
    public final String title;
    public final String startDate;
    public final double area;
    public final List<Row> rows = new ArrayList<>();

    public DiseaseExportGroup(String programId, String title, String startDate, double area) {
        this.programId = programId == null ? "" : programId;
        this.title = title;
        this.startDate = startDate;
        this.area = area;
    }

    public int healthyCount() {
        return countByStatus("Healthy");
    }

    public int countByStatus(String status) {
        int n = 0;
        for (Row r : rows) if (status != null && status.equals(r.status)) n++;
        return n;
    }

    public double avgConfidence() {
        double sum = 0;
        int n = 0;
        for (Row r : rows) {
            if (r.confidence == null) continue;
            try {
                sum += Double.parseDouble(r.confidence.replace("%", "").trim());
                n++;
            } catch (Exception ignored) { }
        }
        return n == 0 ? 0 : sum / n;
    }

    /** Most frequent disease, disorder, pest, or rotten result. "none" when there is no issue. */
    public String topIssue() {
        String name = topIssueName();
        return name == null ? "none" : name;
    }

    /** Newest scan date in yyyy-MM-dd, or empty when no row has one. */
    public String lastScanIso() {
        String best = "";
        for (Row r : rows) {
            String iso = r.isoDate == null ? "" : r.isoDate;
            if (iso.compareTo(best) > 0) best = iso;
        }
        return best;
    }

    /**
     * Same line the disease card shows:
     * scans by status (zero parts omitted), average confidence, top issue, last scan.
     */
    public String summaryLine() {
        return summaryLine(false);
    }

    /**
     * Same counts as {@link #summaryLine()}. {@code isoDates} prints Last scan as yyyy-MM-dd.
     */
    public String summaryLine(boolean isoDates) {
        if (rows.isEmpty()) return "No scans yet";
        StringBuilder parts = new StringBuilder();
        appendCount(parts, countByStatus("Healthy"), "healthy");
        appendCount(parts, countByStatus("Disease"), "infected");
        appendCount(parts, countByStatus("Disorder"), "disorder");
        appendCount(parts, countByStatus("Pest"), "pest");
        appendCount(parts, countByStatus("Rotten"), "rotten");
        appendCount(parts, countByStatus("Beneficial"), "beneficial");
        appendCount(parts, countByStatus("Unconfirmed"), "unconfirmed");
        appendCount(parts, countByStatus("Uncertain"), "uncertain");
        String counts = parts.length() == 0 ? "" : " (" + parts + ")";
        String issue = topIssue();
        String issueText = "none".equals(issue) ? "none" : issue + " (" + topIssueCount() + ")";
        String last = isoDates ? lastScanIso() : lastScanDisplay();
        if (last.isEmpty()) last = "N/A";
        return String.format(Locale.US,
                "Scans: %d%s · Avg confidence: %.0f%% · Top issue: %s · Last scan: %s",
                rows.size(), counts, avgConfidence(), issueText, last);
    }

    private String topIssueName() {
        Map<String, Integer> counts = issueCounts();
        String top = null;
        int best = 0;
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (entry.getValue() > best) {
                best = entry.getValue();
                top = entry.getKey();
            }
        }
        return top;
    }

    private int topIssueCount() {
        String name = topIssueName();
        if (name == null) return 0;
        Integer count = issueCounts().get(name);
        return count == null ? 0 : count;
    }

    private Map<String, Integer> issueCounts() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Row r : rows) {
            if (!"Disease".equals(r.status) && !"Disorder".equals(r.status)
                    && !"Rotten".equals(r.status) && !"Pest".equals(r.status)) {
                continue;
            }
            String name = r.disease == null || r.disease.trim().isEmpty() ? "Unknown" : r.disease;
            counts.put(name, counts.containsKey(name) ? counts.get(name) + 1 : 1);
        }
        return counts;
    }

    private String lastScanDisplay() {
        String bestIso = lastScanIso();
        for (Row r : rows) {
            if (bestIso.equals(r.isoDate == null ? "" : r.isoDate)) {
                if (r.displayDate != null && !r.displayDate.isEmpty()) return r.displayDate;
                return bestIso;
            }
        }
        return "";
    }

    private static void appendCount(StringBuilder parts, int count, String label) {
        if (count == 0) return;
        if (parts.length() > 0) parts.append(", ");
        parts.append(count).append(' ').append(label);
    }
}
