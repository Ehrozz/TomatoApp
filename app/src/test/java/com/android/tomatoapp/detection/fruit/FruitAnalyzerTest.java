package com.android.tomatoapp.detection.fruit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.android.tomatoapp.detection.ScanReport;
import com.android.tomatoapp.detection.utils.ScanResultReader;
import com.android.tomatoapp.detection.yolo.YoloDetection;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class FruitAnalyzerTest {

    // ------------------------------------------------------------------ helpers

    private static YoloDetection det(String label, float score, float l, float t, float r, float b) {
        return new YoloDetection(0, label, score, l, t, r, b);
    }

    private static List<YoloDetection> list(YoloDetection... items) {
        return new ArrayList<>(Arrays.asList(items));
    }

    private static List<YoloDetection> none() {
        return new ArrayList<>();
    }

    // ------------------------------------------------------------------ box assignment

    @Test
    public void smallDamageInsideATomatoIsAssignedEvenWithATinyIou() {
        YoloDetection tomato = det("ripe", 0.9f, 0f, 0f, 0.5f, 0.5f);
        YoloDetection spot = det("anthracnose", 0.6f, 0.10f, 0.10f, 0.15f, 0.15f);
        // IoU would be 0.0025 / 0.25 = 1%: plain IoU matching would lose this spot.
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(list(tomato), list(spot));
        assertTrue(a.unassigned.isEmpty());
        assertEquals(1, a.tomatoes.size());
        assertEquals(1, a.tomatoes.get(0).damage.size());
        assertEquals(FruitLabels.ANTHRACNOSE, a.tomatoes.get(0).damage.get(0).key);
    }

    @Test
    public void conditionWhoseCenterIsOutsideEveryTomatoIsNotAssigned() {
        YoloDetection tomato = det("ripe", 0.9f, 0f, 0f, 0.5f, 0.5f);
        // Overlaps the tomato, but its center (0.6, 0.6) is outside.
        YoloDetection spot = det("sun scald", 0.7f, 0.4f, 0.4f, 0.8f, 0.8f);
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(list(tomato), list(spot));
        assertEquals(1, a.unassigned.size());
        assertTrue(a.tomatoes.get(0).damage.isEmpty());
    }

    @Test
    public void whenSeveralTomatoesContainTheCenterTheLargestCoverageWins() {
        // A has the higher score, but B covers more of the condition box.
        YoloDetection a = det("ripe", 0.95f, 0f, 0f, 0.55f, 0.55f);
        YoloDetection b = det("ripe", 0.60f, 0.4f, 0.4f, 1f, 1f);
        YoloDetection cond = det("cracks", 0.7f, 0.3f, 0.3f, 0.7f, 0.7f);
        FruitAnalyzer.Analysis result = FruitAnalyzer.analyze(list(a, b), list(cond));
        // Tomatoes are numbered left to right: A is #1, B is #2.
        assertEquals(0.95f, result.tomatoes.get(0).box.score, 0f);
        assertTrue(result.tomatoes.get(0).damage.isEmpty());
        assertEquals(1, result.tomatoes.get(1).damage.size());
        assertEquals(FruitLabels.CRACKS, result.tomatoes.get(1).damage.get(0).key);
    }

    @Test
    public void tomatoesAreNumberedLeftToRight() {
        YoloDetection right = det("ripe", 0.9f, 0.6f, 0.1f, 0.9f, 0.4f);
        YoloDetection left = det("unripe", 0.8f, 0.1f, 0.1f, 0.4f, 0.4f);
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(list(right, left), none());
        assertEquals("Unripe", a.tomatoes.get(0).stage);
        assertEquals(1, a.tomatoes.get(0).number);
        assertEquals("Ripe", a.tomatoes.get(1).stage);
    }

    // ------------------------------------------------------------------ one result per tomato

    @Test
    public void repeatedConditionsAreGrouped() {
        YoloDetection tomato = det("ripe", 0.9f, 0f, 0f, 1f, 1f);
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(list(tomato), list(
                det("anthracnose", 0.6f, 0.10f, 0.1f, 0.20f, 0.2f),
                det("anthracnose", 0.8f, 0.30f, 0.3f, 0.40f, 0.4f),
                det("anthracnose", 0.7f, 0.50f, 0.5f, 0.60f, 0.6f)));
        assertEquals(1, a.tomatoes.size());
        assertEquals(1, a.tomatoes.get(0).damage.size());
        FruitAnalyzer.ConditionGroup g = a.tomatoes.get(0).damage.get(0);
        assertEquals(3, g.count());
        assertEquals("Anthracnose, 3 spots", g.text());
        assertEquals(0.8f, g.best.score, 0f);
        assertEquals(0.8f, a.headline.score, 0f);
    }

    @Test
    public void wholeFruitConditionsAreNeverCountedAsSpots() {
        YoloDetection tomato = det("ripe", 0.9f, 0f, 0f, 1f, 1f);
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(list(tomato), list(
                det("blotchy ripening", 0.6f, 0f, 0f, 1f, 1f),
                det("blotchy ripening", 0.5f, 0f, 0f, 0.9f, 0.9f)));
        assertEquals("Blotchy Ripening", a.tomatoes.get(0).damage.get(0).text());
    }

    @Test
    public void anyDamageOutranksHealthy() {
        YoloDetection tomato = det("ripe", 0.9f, 0f, 0f, 1f, 1f);
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(list(tomato), list(
                det("healthy", 0.99f, 0f, 0f, 1f, 1f),
                det("sun scald", 0.52f, 0.1f, 0.1f, 0.3f, 0.3f)));
        FruitAnalyzer.Tomato t = a.tomatoes.get(0);
        assertFalse(t.isHealthy());
        assertEquals(FruitLabels.SUN_SCALD, t.top().key);
        assertEquals(FruitLabels.SUN_SCALD, a.headline.key);
        assertEquals("Sun Scald", a.report.title);
    }

    @Test
    public void healthyAloneIsHealthy() {
        YoloDetection tomato = det("ripe", 0.9f, 0f, 0f, 1f, 1f);
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(list(tomato),
                list(det("healthy", 0.8f, 0f, 0f, 1f, 1f)));
        assertTrue(a.tomatoes.get(0).isHealthy());
        assertEquals("Healthy Tomato", a.report.title);
        assertEquals("HEALTHY", a.report.conditionType);
    }

    @Test
    public void tomatoWithNoConditionDetectionIsUnconfirmedNeverHealthy() {
        YoloDetection tomato = det("ripe", 0.9f, 0f, 0f, 1f, 1f);
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(list(tomato), none());
        assertTrue(a.tomatoes.get(0).isUnconfirmed());
        assertFalse(a.tomatoes.get(0).isHealthy());
        assertEquals(FruitAnalyzer.KEY_UNCONFIRMED, a.headline.key);
        assertEquals("Ripe Tomato · Condition Unconfirmed", a.report.title);
        assertFalse(a.report.title.toLowerCase().contains("healthy"));
        assertFalse(a.report.description.toLowerCase().contains("healthy"));
    }

    @Test
    public void healthyTomatoNextToAnUnconfirmedOneHeadlinesUnconfirmed() {
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(
                list(det("ripe", 0.9f, 0f, 0f, 0.4f, 0.4f), det("ripe", 0.9f, 0.5f, 0f, 0.9f, 0.4f)),
                list(det("healthy", 0.9f, 0f, 0f, 0.4f, 0.4f)));
        assertTrue(a.tomatoes.get(0).isHealthy());
        assertTrue(a.tomatoes.get(1).isUnconfirmed());
        assertEquals(FruitAnalyzer.KEY_UNCONFIRMED, a.headline.key);
    }

    // ------------------------------------------------------------------ orphan conditions

    @Test
    public void conditionWithoutATomatoBoxIsStillReportedWithRipenessNotDetermined() {
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(none(),
                list(det("cracks", 0.7f, 0.2f, 0.2f, 0.4f, 0.4f)));
        assertEquals(1, a.unassigned.size());
        assertNotNull(a.headline);
        assertNull(a.headline.tomato);
        assertEquals("Fruit Cracking", a.report.title);
        assertEquals("", a.report.ripeness);
        assertTrue(a.report.description.contains("Ripeness: Not determined"));
        assertTrue(a.report.accepted);
    }

    @Test
    public void orphanConditionBesideATomatoIsListed() {
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(
                list(det("ripe", 0.9f, 0f, 0f, 0.3f, 0.3f)),
                list(det("worm", 0.8f, 0.7f, 0.7f, 0.8f, 0.8f)));
        assertEquals(1, a.orphanGroups.size());
        assertEquals(FruitLabels.WORM, a.headline.key);
        assertTrue(a.report.description.contains("Not inside a tomato box"));
        // The ripe tomato is still there as the other detection.
        assertTrue(a.report.topPredictions.contains("Ripe"));
    }

    @Test
    public void emptyOutputAsksForARetake() {
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(none(), none());
        assertNull(a.headline);
        assertFalse(a.report.accepted);
        assertEquals(ScanReport.STATUS_NO_DETECTION, a.report.status);
    }

    // ------------------------------------------------------------------ headline priority

    @Test
    public void priorityOrderIsTheSpecifiedOne() {
        String[] order = {
                FruitLabels.ANTHRACNOSE, FruitLabels.ROTTEN, FruitLabels.WORM,
                FruitLabels.BLOSSOM_END_ROT, FruitLabels.CRACKS, FruitLabels.SUN_SCALD,
                FruitLabels.BLOTCHY_RIPENING, FruitAnalyzer.KEY_UNCONFIRMED, FruitLabels.HEALTHY};
        for (int i = 0; i < order.length - 1; i++) {
            assertTrue(order[i] + " should outrank " + order[i + 1],
                    FruitAnalyzer.rank(order[i]) < FruitAnalyzer.rank(order[i + 1]));
        }
    }

    @Test
    public void headlineIsTheMostSeriousFindingAcrossTomatoes() {
        // Tomato 1 rotten, tomato 2 has a worm, tomato 3 has cracks.
        List<YoloDetection> tomatoes = list(
                det("rotten", 0.60f, 0.00f, 0f, 0.30f, 0.3f),
                det("ripe", 0.95f, 0.35f, 0f, 0.65f, 0.3f),
                det("ripe", 0.95f, 0.70f, 0f, 1.00f, 0.3f));
        List<YoloDetection> conditions = list(
                det("worm", 0.99f, 0.40f, 0.1f, 0.50f, 0.2f),
                det("cracks", 0.99f, 0.75f, 0.1f, 0.85f, 0.2f));
        assertEquals(FruitLabels.ROTTEN, FruitAnalyzer.analyze(tomatoes, conditions).headline.key);

        conditions.add(det("anthracnose", 0.51f, 0.75f, 0.2f, 0.80f, 0.25f));
        assertEquals(FruitLabels.ANTHRACNOSE, FruitAnalyzer.analyze(tomatoes, conditions).headline.key);

        List<YoloDetection> noRotten = list(
                det("ripe", 0.95f, 0.35f, 0f, 0.65f, 0.3f),
                det("ripe", 0.95f, 0.70f, 0f, 1.00f, 0.3f));
        List<YoloDetection> minor = list(
                det("worm", 0.60f, 0.40f, 0.1f, 0.50f, 0.2f),
                det("sun scald", 0.99f, 0.75f, 0.1f, 0.85f, 0.2f));
        assertEquals(FruitLabels.WORM, FruitAnalyzer.analyze(noRotten, minor).headline.key);
    }

    @Test
    public void sameRankTiesGoToTheHigherScore() {
        List<YoloDetection> tomatoes = list(
                det("ripe", 0.9f, 0.0f, 0f, 0.4f, 0.4f),
                det("ripe", 0.9f, 0.5f, 0f, 0.9f, 0.4f));
        List<YoloDetection> conditions = list(
                det("cracks", 0.55f, 0.1f, 0.1f, 0.2f, 0.2f),
                det("cracks", 0.85f, 0.6f, 0.1f, 0.7f, 0.2f));
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(tomatoes, conditions);
        assertEquals(0.85f, a.headline.score, 0f);
        assertEquals(2, a.headline.tomato.number);
    }

    // ------------------------------------------------------------------ rotten rules

    @Test
    public void plainRottenTomatoIsRottenFruit() {
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(
                list(det("rotten", 0.8f, 0f, 0f, 1f, 1f)), none());
        assertEquals("Rotten Fruit", a.report.title);
        assertEquals("ROTTEN", a.report.conditionType);
        assertEquals("HIGH", a.report.severity);
        assertFalse(a.report.description.contains("Condition:"));
        assertEquals(ScanResultReader.Kind.ROTTEN, ScanResultReader.kindFrom(a.report.title, a.report.description));
    }

    @Test
    public void rottenWithRotCauseNamesTheCause() {
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(
                list(det("rotten", 0.8f, 0f, 0f, 1f, 1f)),
                list(det("blossom end rot", 0.7f, 0.4f, 0.8f, 0.6f, 0.95f)));
        assertEquals("Blossom End Rot · Rotten", a.report.title);
        assertEquals("ROTTEN", a.report.conditionType);

        FruitAnalyzer.Analysis c = FruitAnalyzer.analyze(
                list(det("rotten", 0.8f, 0f, 0f, 1f, 1f)),
                list(det("cracks", 0.7f, 0.4f, 0.1f, 0.6f, 0.3f)));
        assertEquals("Fruit Cracking · Rotten", c.report.title);
    }

    @Test
    public void rottenWithAnthracnoseIsAnthracnoseRotten() {
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(
                list(det("rotten", 0.8f, 0f, 0f, 1f, 1f)),
                list(det("anthracnose", 0.6f, 0.4f, 0.4f, 0.5f, 0.5f)));
        assertEquals("Anthracnose · Rotten", a.report.title);
        assertEquals("DISEASE", a.report.conditionType);
        assertEquals("Anthracnose (Colletotrichum spp.)", a.report.lookupKey);
    }

    // ------------------------------------------------------------------ worm

    @Test
    public void wormMapsToFruitWormAndIsAPest() {
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(
                list(det("ripe", 0.9f, 0f, 0f, 1f, 1f)),
                list(det("worm", 0.7f, 0.4f, 0.4f, 0.5f, 0.5f)));
        assertEquals("Fruit Worm (Fruit Borer)", a.report.title);
        assertEquals("Fruit Worm (Fruit Borer)", a.report.lookupKey);
        assertEquals("PEST", a.report.conditionType);
        assertTrue(ScanResultReader.isPestTitle(a.report.title));
        assertEquals(ScanResultReader.Kind.PEST, ScanResultReader.kindFromTitle(a.report.title));
        assertEquals(ScanResultReader.Kind.PEST,
                ScanResultReader.kindFrom(a.report.title, a.report.description));
    }

    // ------------------------------------------------------------------ report details

    @Test
    public void headlineScoreMatchesTheConditionLineAndBoxesAreSaved() {
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(
                list(det("ripe", 0.9f, 0f, 0f, 1f, 1f)),
                list(det("blossom end rot", 0.73f, 0.4f, 0.8f, 0.6f, 0.95f)));
        assertEquals(0.73f, a.report.score, 0f);
        assertTrue(a.report.description.contains("Condition: Blossom End Rot (73.0%)"));
        assertTrue(a.report.description.contains("Ripeness: Ripe (90.0%)"));
        // Tomato box plus the damage box.
        assertEquals(2, a.report.boxes.size());
        assertEquals("#1 Ripe", a.report.boxes.get(0).label);
    }

    @Test
    public void wholeTomatoHealthyBoxIsNotDrawnTwice() {
        FruitAnalyzer.Analysis a = FruitAnalyzer.analyze(
                list(det("ripe", 0.9f, 0f, 0f, 1f, 1f)),
                list(det("healthy", 0.8f, 0f, 0f, 1f, 1f)));
        assertEquals(1, a.report.boxes.size());
    }
}
