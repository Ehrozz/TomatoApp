package com.android.tomatoapp.analytics.data;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class DiseaseExportGroupTest {
    @Test
    public void countsStatusAndPicksTheTopIssue() {
        DiseaseExportGroup group = new DiseaseExportGroup("p1", "Roma", "2026-01-01", 0.025);
        group.rows.add(row("2026-11-01", "Nov 1", "Healthy", "Healthy Tomato", "80%"));
        group.rows.add(row("2026-11-03", "Nov 3", "Disease", "Early Blight", "90%"));
        group.rows.add(row("2026-11-02", "Nov 2", "Disease", "Early Blight", "70%"));
        group.rows.add(row("2026-11-02", "Nov 2", "Disorder", "Fruit Cracking", "81%"));
        group.rows.add(row("2026-10-01", "Oct 1", "Rotten", "Rotten Fruit", "60%"));
        group.rows.add(row("2026-10-02", "Oct 2", "Unconfirmed", "Ripe Tomato", "54%"));
        group.rows.add(row("2026-10-03", "Oct 3", "Uncertain", "Unknown", "40%"));

        assertEquals(1, group.healthyCount());
        assertEquals(2, group.countByStatus("Disease"));
        assertEquals(1, group.countByStatus("Disorder"));
        assertEquals(1, group.countByStatus("Rotten"));
        assertEquals(1, group.countByStatus("Unconfirmed"));
        assertEquals(1, group.countByStatus("Uncertain"));
        assertEquals(0, group.countByStatus("Infected"));
        assertEquals("Early Blight", group.topIssue());
        assertEquals("2026-11-03", group.lastScanIso());
        assertEquals(475.0 / 7.0, group.avgConfidence(), 0.001);

        String summary = group.summaryLine();
        assertTrue(summary.contains("Scans: 7 (1 healthy, 2 infected, 1 disorder, 1 rotten, 1 unconfirmed, 1 uncertain)"));
        assertTrue(summary.contains("Top issue: Early Blight (2)"));
        assertTrue(summary.contains("Last scan: Nov 3"));
        assertFalseContainsZero(summary);
    }

    @Test
    public void pestScansAreCountedAndCanBeTheTopIssue() {
        DiseaseExportGroup group = new DiseaseExportGroup("p1", "Roma", "2026-01-01", 0.025);
        group.rows.add(row("2026-11-01", "Nov 1", "Healthy", "Healthy Tomato", "80%"));
        group.rows.add(row("2026-11-02", "Nov 2", "Pest", "Whiteflies", "90%"));
        group.rows.add(row("2026-11-03", "Nov 3", "Pest", "Whiteflies", "85%"));
        group.rows.add(row("2026-11-04", "Nov 4", "Disease", "Early Blight", "70%"));
        group.rows.add(row("2026-11-05", "Nov 5", "Beneficial", "Lady Beetle (Likely Beneficial)", "88%"));

        assertEquals(2, group.countByStatus("Pest"));
        assertEquals(1, group.countByStatus("Beneficial"));
        assertEquals("Whiteflies", group.topIssue());
        String summary = group.summaryLine();
        assertTrue(summary.contains("Scans: 5 (1 healthy, 1 infected, 2 pest, 1 beneficial)"));
        assertTrue(summary.contains("Top issue: Whiteflies (2)"));
    }

    @Test
    public void beneficialAloneIsNotAnIssue() {
        DiseaseExportGroup group = new DiseaseExportGroup("p1", "Roma", "2026-01-01", 0.025);
        group.rows.add(row("2026-11-05", "Nov 5", "Beneficial", "Lady Beetle (Likely Beneficial)", "88%"));
        assertEquals("none", group.topIssue());
    }

    @Test
    public void noIssueWhenEveryScanIsHealthyOrUnconfirmed() {
        DiseaseExportGroup group = new DiseaseExportGroup("", "Unlinked scans", "N/A", 0);
        group.rows.add(row("2026-11-01", "Nov 1", "Healthy", "Healthy Tomato", "99%"));
        group.rows.add(row("2026-11-04", "Nov 4", "Uncertain", "Unknown", "33%"));
        assertEquals("none", group.topIssue());
        assertEquals("2026-11-04", group.lastScanIso());
        assertEquals(1, group.countByStatus("Healthy"));
        assertEquals(1, group.countByStatus("Uncertain"));
        assertTrue(group.summaryLine().contains("Top issue: none"));
        assertEquals("No scans yet", new DiseaseExportGroup("x", "Empty", "N/A", 1).summaryLine());
    }

    private static void assertFalseContainsZero(String summary) {
        assertTrue(!summary.contains("0 healthy") && !summary.contains("0 infected"));
    }

    private static DiseaseExportGroup.Row row(String iso, String display, String status,
                                              String disease, String confidence) {
        return new DiseaseExportGroup.Row(
                iso, display, 3, "Leaf", disease, status, "", "", "", "",
                confidence, "Overall", false);
    }
}
