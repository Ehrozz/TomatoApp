package com.android.tomatoapp.detection.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;

public class ScanSummaryTest {
    @Test
    public void healthyLeafUsesTheReadableName() {
        ScanSummary summary = ScanSummary.of("Tomato___healthy", "", "96%");
        assertEquals("Healthy Tomato Leaf", summary.normalizedTitle);
        assertEquals("Healthy Tomato Leaf", summary.name);
        assertEquals(ScanResultReader.Kind.HEALTHY, summary.kind);
        assertEquals("Healthy", summary.statusLabel);
        assertEquals("Leaf", summary.scanType);
        assertEquals("96%", summary.confidence);
        assertEquals("Overall", summary.confidenceBasis);
        assertEquals("", summary.contagious);
        assertEquals("", summary.severity);
        assertFalse(summary.name.contains("_"));
    }

    @Test
    public void savedHealthyLeafIsNamedAsALeaf() {
        ScanSummary leaf = ScanSummary.of(
                "Healthy Tomato",
                "This tomato leaf shows no visible signs of disease.",
                "90%");
        assertEquals("Healthy Tomato Leaf", leaf.normalizedTitle);
        assertEquals("Leaf", leaf.scanType);

        ScanSummary fruit = ScanSummary.of(
                "Healthy Tomato",
                "Ripeness: Ripe (90%)",
                "90%");
        assertEquals("Healthy Tomato", fruit.normalizedTitle);
        assertEquals("Fruit", fruit.scanType);

        ScanSummary missed = ScanSummary.of("Not a Tomato", "", "");
        assertEquals("Not a Tomato Leaf", missed.normalizedTitle);
        assertEquals("Leaf", missed.scanType);
    }

    @Test
    public void scientificDiseaseNameIsNotRewritten() {
        ScanSummary summary = ScanSummary.of(
                "Early Blight (Alternaria solani)",
                "Condition: Early Blight (Alternaria solani) (88%)",
                "90%");
        assertEquals("Early Blight (Alternaria solani)", summary.normalizedTitle);
        assertEquals("Early Blight", summary.name);
        assertEquals(ScanResultReader.Kind.DISEASE, summary.kind);
        assertEquals("Disease", summary.statusLabel);
        assertEquals("88%", summary.confidence);
        assertEquals("Condition", summary.confidenceBasis);
        assertFalse(summary.normalizedTitle.contains("alternaria"));
    }

    @Test
    public void leafModelTitlesArePrettyPrinted() {
        ScanSummary blight = ScanSummary.of("Tomato___Early_blight", "", "91%");
        assertEquals("Early Blight", blight.name);
        assertEquals(ScanResultReader.Kind.DISEASE, blight.kind);
        assertEquals("Leaf", blight.scanType);

        ScanSummary virus = ScanSummary.of("Tomato___Tomato_Yellow_Leaf_Curl_Virus", "", "93%");
        assertEquals("Tomato Yellow Leaf Curl Virus", virus.name);
        assertEquals(ScanResultReader.Kind.DISEASE, virus.kind);
        assertFalse(virus.name.contains("_"));
    }

    @Test
    public void disorderUsesTheConditionScore() {
        ScanSummary summary = ScanSummary.of(
                "Fruit Cracking",
                "Condition: Fruit Cracking (81%)",
                "92%");
        assertEquals(ScanResultReader.Kind.DISORDER, summary.kind);
        assertEquals("Disorder", summary.statusLabel);
        assertEquals("Fruit", summary.scanType);
        assertEquals("81%", summary.confidence);
        assertEquals("Condition", summary.confidenceBasis);
        assertEquals("No", summary.contagious);
        assertEquals("Medium", summary.severity);
    }

    @Test
    public void rottenWithoutAConditionLineKeepsTheScanAccuracy() {
        ScanSummary summary = ScanSummary.of("Rotten Fruit", "", "92%");
        assertEquals(ScanResultReader.Kind.ROTTEN, summary.kind);
        assertEquals("Rotten", summary.statusLabel);
        assertEquals("Unknown", summary.contagious);
        assertEquals("High", summary.severity);
        assertEquals("92%", summary.confidence);
        assertEquals("Overall", summary.confidenceBasis);
    }

    @Test
    public void unconfirmedFruitIsNotInfected() {
        ScanSummary summary = ScanSummary.of("Ripe Tomato · Condition Unconfirmed", "", "54%");
        assertEquals(ScanResultReader.Kind.UNCERTAIN, summary.kind);
        assertEquals("Unconfirmed", summary.statusLabel);
        assertEquals("Unknown", summary.contagious);
        assertNotEquals(ScanResultReader.Kind.DISEASE, summary.kind);
    }

    @Test
    public void anthracnoseOnARottenTitleIsStillADisease() {
        ScanSummary summary = ScanSummary.of("Anthracnose · Rotten", "", "86%");
        assertEquals("Anthracnose · Rotten", summary.name);
        assertEquals(ScanResultReader.Kind.DISEASE, summary.kind);
        assertEquals("Yes", summary.contagious);
        assertEquals("Fruit", summary.scanType);
    }

    @Test
    public void ripenessLineKeepsTheConfirmedStage() {
        ScanSummary summary = ScanSummary.of(
                "Ripe Tomato",
                "Ripeness: Pink (77%)\nCondition: Healthy Tomato (90%)",
                "77%");
        assertEquals("Pink", summary.ripeness);
        assertEquals("77%", summary.ripenessConfidence);

        ScanSummary unconfirmed = ScanSummary.of(
                "Ripe Tomato",
                "Ripeness: not confirmed (40%)",
                "40%");
        assertEquals("", unconfirmed.ripeness);
        assertEquals("", unconfirmed.ripenessConfidence);

        ScanSummary unsure = ScanSummary.of(
                "Ripe Tomato",
                "Ripeness: Unsure between Pink (41%) and Turning (39%)",
                "41%");
        assertEquals("", unsure.ripeness);
    }

    @Test
    public void fruitWormIsAPestNotUnknown() {
        ScanSummary summary = ScanSummary.of(
                "Fruit Worm (Fruit Borer)",
                "Fruit Worm · Ripe\nCondition: Fruit Worm (70%)\nRipeness: Ripe (90%)",
                "70%");
        assertEquals(ScanResultReader.Kind.PEST, summary.kind);
        assertEquals("Fruit", summary.scanType);
        assertEquals("Ripe", summary.ripeness);
    }

    @Test
    public void septoriaIsAnInfectiousDisease() {
        ScanSummary summary = ScanSummary.of(
                "Septoria Leaf Spot (Septoria lycopersici)", "", "81%");
        assertEquals(ScanResultReader.Kind.DISEASE, summary.kind);
        assertEquals("Yes", summary.contagious);
        assertEquals("Leaf", summary.scanType);
    }

    @Test
    public void ripenessNotDeterminedIsNotAStage() {
        ScanSummary summary = ScanSummary.of(
                "Fruit Cracking",
                "Condition: Fruit Cracking (70%)\n"
                        + "Ripeness: Not determined (no tomato box found around this condition)",
                "70%");
        assertEquals("", summary.ripeness);
        assertEquals("", summary.ripenessConfidence);
        assertEquals("70%", summary.confidence);
        assertEquals("Fruit", summary.scanType);
    }

    @Test
    public void nullInputsStayBlank() {
        ScanSummary summary = ScanSummary.of(null, null, null);
        assertEquals("", summary.normalizedTitle);
        assertEquals("Unknown", summary.name);
        assertEquals(ScanResultReader.Kind.UNKNOWN, summary.kind);
        assertEquals("Uncertain", summary.statusLabel);
        assertEquals("Leaf", summary.scanType);
        assertEquals("", summary.confidence);
        assertEquals("Overall", summary.confidenceBasis);
        assertEquals("", summary.ripeness);
        assertEquals("", summary.ripenessConfidence);
        assertEquals("Unknown", summary.contagious);
    }
}
