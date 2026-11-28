package com.android.tomatoapp.detection.fruit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.android.tomatoapp.common.models.DiseaseData;
import com.android.tomatoapp.detection.utils.ScanResultReader;

import org.junit.Test;

public class FruitFusionEngineTest {

    private static final String[] RIPENESS = {
            "nottomato", "overripe", "ripe", "rotten", "unripe"
    };
    private static final String[] CONDITION = {
            "anthracnose", "blossom end rot", "blotchy ripening", "cracks",
            "healthy", "nottomato", "sun scald"
    };

    @Test
    public void neitherAxisConfidentIsRejectedWithBothScores() {
        FruitFusionEngine.Result result = fuse(
                ripe("ripe", 0.40f, "unripe", 0.30f),
                cond("healthy", 0.42f, "sun scald", 0.30f));
        assertFalse(result.accepted);
        assertEquals("LOW_CONFIDENCE", result.status);
        assertEquals("NOT_ACCEPTED", result.outcome);
        assertTrue(result.rejectionReason.contains("Ripeness: Ripe (40%)"));
        assertTrue(result.rejectionReason.contains("Condition: Healthy (42%)"));
        assertTrue(result.rejectionReason.contains(
                "At least 80% on either ripeness or condition is needed."));
    }

    @Test
    public void fullResultWhenBothAxesAreConfident() {
        FruitFusionEngine.Result result = fuse(
                ripe("ripe", 0.88f, "unripe", 0.05f),
                cond("anthracnose", 0.90f, "healthy", 0.04f));
        assertTrue(result.accepted);
        assertEquals("Anthracnose (Colletotrichum spp.)", result.title);
        assertEquals("Anthracnose · Ripe", result.headline);
        assertEquals("DISEASE", result.conditionType);
        assertEquals("HIGH", result.severity);
        assertEquals("88%", result.accuracy);
        assertEquals("90%", result.conditionConfidence);
        assertEquals("", result.warnings);
        assertEquals("Possible Anthracnose (infectious)", result.notificationTitle);
        assertOrder(result, "Condition: Anthracnose (90%)", "Ripeness: Ripe (88%)");
        assertEquals("Contagious: Yes · Severity: High",
                ScanResultReader.findingTypeLine(result.title, result.description));
    }

    @Test
    public void disorderKeepsTheConditionThenTheStage() {
        FruitFusionEngine.Result result = fuse(
                ripe("unripe", 0.84f, "ripe", 0.06f),
                cond("sun scald", 0.86f, "healthy", 0.05f));
        assertTrue(result.accepted);
        assertEquals("Sun Scald", result.title);
        assertEquals("Sun Scald · Unripe", result.headline);
        assertEquals("DISORDER", result.conditionType);
        assertEquals("LOW", result.severity);
        assertEquals("Sun Scald detected (not contagious)", result.notificationTitle);
        assertOrder(result, "Condition: Sun Scald (86%)", "Ripeness: Unripe (84%)");
        assertEquals("Contagious: No · Severity: Low",
                ScanResultReader.findingTypeLine(result.title, result.description));
    }

    @Test
    public void overripeHealthyIsUnchanged() {
        FruitFusionEngine.Result result = fuse(
                ripe("overripe", 0.90f, "ripe", 0.04f),
                cond("healthy", 0.91f, "sun scald", 0.03f));
        assertTrue(result.accepted);
        assertEquals("Healthy Tomato · Overripe", result.headline);
        assertEquals("LOW", result.severity);
        assertEquals("Usable now, use soon.", result.usability);
        assertEquals("Healthy fruit. Usable now, use soon.", result.notificationMessage);
        assertEquals("Contagious: No · Severity: Low",
                ScanResultReader.findingTypeLine(result.title, result.description));
    }

    @Test
    public void closeScoresAboveEightyStillCountAsConfident() {
        FruitFusionEngine.Result result = fuse(
                ripe("ripe", 0.91f, "unripe", 0.80f),
                cond("healthy", 0.86f, "sun scald", 0.80f));
        assertTrue(result.accepted);
        assertEquals("CONFIDENT", result.conditionVerdict);
        assertEquals("Healthy Tomato · Ripe", result.headline);
        assertEquals("NONE", result.severity);
    }

    @Test
    public void rottenWithAnthracnose() {
        FruitFusionEngine.Result result = fuse(
                ripe("rotten", 0.91f, "ripe", 0.04f),
                cond("anthracnose", 0.86f, "healthy", 0.10f));
        assertTrue(result.accepted);
        assertEquals("Anthracnose · Rotten", result.headline);
        assertEquals("Anthracnose (Colletotrichum spp.)", result.lookupKey);
        assertEquals("DISEASE", result.conditionType);
        assertEquals("HIGH", result.severity);
        assertEquals("CONFIDENT", result.conditionVerdict);
        assertTrue(result.usability.toLowerCase().contains("sanitize"));
        assertOrder(result, "Condition: Anthracnose (86%)", "Ripeness: Rotten (91%)");
        assertEquals("Contagious: Yes · Severity: High",
                ScanResultReader.findingTypeLine(result.title, result.description));
    }

    @Test
    public void rottenWithBlossomEndRot() {
        FruitFusionEngine.Result result = fuse(
                ripe("rotten", 0.90f, "ripe", 0.04f),
                cond("blossom end rot", 0.86f, "healthy", 0.10f));
        assertTrue(result.accepted);
        assertEquals("Blossom End Rot · Rotten", result.headline);
        assertEquals("Blossom End Rot", result.lookupKey);
        assertEquals("ROTTEN", result.conditionType);
        assertEquals("HIGH", result.severity);
        assertEquals("CONFIDENT", result.conditionVerdict);
        assertOrder(result, "Condition: Blossom End Rot (86%)", "Ripeness: Rotten (90%)");
        assertEquals("Contagious: No · Severity: High",
                ScanResultReader.findingTypeLine(result.title, result.description));
    }

    @Test
    public void rottenWithCracks() {
        FruitFusionEngine.Result result = fuse(
                ripe("rotten", 0.88f, "ripe", 0.05f),
                cond("cracks", 0.84f, "healthy", 0.08f));
        assertTrue(result.accepted);
        assertEquals("Fruit Cracking · Rotten", result.headline);
        assertEquals("Fruit Cracking", result.lookupKey);
        assertEquals("CONFIDENT", result.conditionVerdict);
        assertTrue(result.description.contains("Condition: Fruit Cracking (84%)"));
        assertEquals("Contagious: No · Severity: High",
                ScanResultReader.findingTypeLine(result.title, result.description));
    }

    @Test
    public void rottenWithHealthySunScaldOrBlotchyDropsTheCondition() {
        assertSuppressedRotten(fuse(
                ripe("rotten", 0.90f, "ripe", 0.04f),
                cond("healthy", 0.85f, "sun scald", 0.05f)));
        assertSuppressedRotten(fuse(
                ripe("rotten", 0.90f, "ripe", 0.04f),
                cond("sun scald", 0.88f, "healthy", 0.05f)));
        assertSuppressedRotten(fuse(
                ripe("rotten", 0.90f, "ripe", 0.04f),
                cond("blotchy ripening", 0.87f, "healthy", 0.06f)));
    }

    @Test
    public void rottenWithUncertainOrNotTomatoConditionIsPlainRotten() {
        assertSuppressedRotten(fuse(
                ripe("rotten", 0.91f, "ripe", 0.04f),
                cond("anthracnose", 0.66f, "healthy", 0.20f)));
        assertSuppressedRotten(fuse(
                ripe("rotten", 0.91f, "ripe", 0.04f),
                cond("healthy", 0.55f, "sun scald", 0.42f)));
        assertSuppressedRotten(fuse(
                ripe("rotten", 0.90f, "ripe", 0.04f),
                cond("nottomato", 0.40f, "healthy", 0.20f)));
    }

    @Test
    public void uncertainConditionKeepsTheConfirmedStage() {
        FruitFusionEngine.Result unclear = fuse(
                ripe("ripe", 0.90f, "unripe", 0.05f),
                cond("healthy", 0.55f, "sun scald", 0.42f));
        assertTrue(unclear.accepted);
        assertEquals("UNCLEAR", unclear.conditionVerdict);
        assertEquals("Ripe Tomato · Condition Unconfirmed", unclear.title);
        assertEquals("Unsure between Healthy and Sun Scald · Ripe", unclear.headline);
        assertEquals("UNCERTAIN", unclear.conditionType);
        assertEquals("Unknown", unclear.severity);
        assertEquals("90%", unclear.accuracy);
        assertOrder(unclear,
                "Condition: Unsure between Healthy (55%) and Sun Scald (42%)",
                "Ripeness: Ripe (90%)");
        assertEquals("Contagious: Unknown · Severity: Unknown",
                ScanResultReader.findingTypeLine(unclear.title, unclear.description));

        FruitFusionEngine.Result possible = fuse(
                ripe("ripe", 0.85f, "unripe", 0.05f),
                cond("sun scald", 0.64f, "healthy", 0.10f));
        assertTrue(possible.accepted);
        assertEquals("NOT_CONFIDENT", possible.conditionVerdict);
        assertEquals("Possibly Sun Scald · Ripe", possible.headline);
        assertEquals("85%", possible.accuracy);
        assertOrder(possible,
                "Condition: Possibly Sun Scald (64%), needs at least 80% to confirm",
                "Ripeness: Ripe (85%)");
    }

    @Test
    public void conditionNotTomatoWithConfidentRipenessIsUnconfirmed() {
        FruitFusionEngine.Result result = fuse(
                ripe("ripe", 0.85f, "unripe", 0.05f),
                cond("nottomato", 0.40f, "healthy", 0.20f));
        assertTrue(result.accepted);
        assertEquals("UNCONFIRMED", result.conditionVerdict);
        assertEquals("Condition Unconfirmed · Ripe", result.headline);
        assertTrue(result.conditionLine.contains("did not recognize"));
        assertEquals("Ripe tomato detected. Condition could not be confirmed. Tap for details.",
                result.notificationMessage);
        assertOrder(result, result.conditionLine, "Ripeness: Ripe (85%)");
    }

    @Test
    public void lowRipenessWithConfidentConditionPassesOnTheCondition() {
        FruitFusionEngine.Result result = fuse(
                ripe("ripe", 0.79f, "unripe", 0.05f),
                cond("anthracnose", 0.90f, "healthy", 0.04f));
        assertTrue(result.accepted);
        assertEquals("Anthracnose", result.headline);
        assertEquals("90%", result.accuracy);
        assertEquals("79%", result.ripenessConfidence);
        assertEquals("90%", result.conditionConfidence);
        assertEquals("", result.ripeness);
        assertOrder(result,
                "Condition: Anthracnose (90%)",
                "Ripeness: Possibly Ripe (79%), needs at least 80% to confirm");
        assertFalse(result.description.toLowerCase().contains("leave the fruit"));
        assertFalse(result.description.toLowerCase().contains("harvest when"));
        assertEquals("Contagious: Yes · Severity: High",
                ScanResultReader.findingTypeLine(result.title, result.description));
    }

    @Test
    public void lowRipenessWordingUsesTheMargin() {
        FruitFusionEngine.Result result = fuse(
                ripe("ripe", 0.42f, "unripe", 0.40f),
                cond("sun scald", 0.88f, "healthy", 0.04f));
        assertTrue(result.accepted);
        assertEquals("Sun Scald", result.headline);
        assertEquals("88%", result.accuracy);
        assertTrue(result.description.contains(
                "Ripeness: Unsure between Ripe (42%) and Unripe (40%)"));
        assertFalse(result.headline.contains("Ripe"));
    }

    @Test
    public void lowConfidenceRottenDoesNotUseTheRottenRule() {
        FruitFusionEngine.Result result = fuse(
                ripe("rotten", 0.60f, "ripe", 0.10f),
                cond("anthracnose", 0.91f, "healthy", 0.04f));
        assertTrue(result.accepted);
        assertEquals("Anthracnose", result.headline);
        assertEquals("DISEASE", result.conditionType);
        assertEquals("91%", result.accuracy);
        assertFalse(result.headline.contains("Rotten"));
        assertTrue(result.description.contains(
                "Ripeness: Possibly Rotten (60%), needs at least 80% to confirm"));
        assertFalse(result.usability.toLowerCase().contains("leave"));
    }

    @Test
    public void healthyWithUnconfirmedRipenessHasNoHarvestAdvice() {
        FruitFusionEngine.Result result = fuse(
                ripe("unripe", 0.55f, "ripe", 0.20f),
                cond("healthy", 0.90f, "sun scald", 0.04f));
        assertTrue(result.accepted);
        assertEquals("Healthy Tomato", result.headline);
        assertEquals("NONE", result.severity);
        assertEquals("No treatment needed. Check ripeness yourself.", result.usability);
        assertEquals("90%", result.accuracy);
        assertFalse(result.description.contains("Leave the fruit"));
        assertFalse(result.description.contains("Harvest when"));
        assertFalse(result.notificationMessage.toLowerCase().contains("use soon"));
        assertTrue(result.description.contains(
                "Ripeness: Possibly Unripe (55%), needs at least 80% to confirm"));
    }

    @Test
    public void splitCaseAcceptsAConfidentCondition() {
        FruitFusionEngine.Result result = fuse(
                ripe("nottomato", 0.70f, "ripe", 0.20f),
                cond("anthracnose", 0.91f, "healthy", 0.04f));
        assertTrue(result.accepted);
        assertEquals("Anthracnose", result.headline);
        assertEquals("91%", result.accuracy);
        assertEquals("70%", result.ripenessConfidence);
        assertEquals("91%", result.conditionConfidence);
        assertOrder(result,
                "Condition: Anthracnose (91%)",
                "Ripeness: not confirmed (70%)");
        assertFalse(result.headline.contains("Rotten"));
        assertFalse(result.description.toLowerCase().contains("leave the fruit"));
    }

    @Test
    public void splitCaseBelowTheConditionConstantIsARetake() {
        FruitFusionEngine.Result result = fuse(
                ripe("nottomato", 0.40f, "ripe", 0.20f),
                cond("anthracnose", 0.79f, "healthy", 0.10f));
        assertFalse(result.accepted);
        assertEquals("RETAKE", result.status);
        assertTrue(result.rejectionReason.contains("80%"));
        assertTrue(result.rejectionReason.contains("Anthracnose"));
    }

    @Test
    public void oneModelNotTomatoAndTheOtherUnsureIsARetake() {
        FruitFusionEngine.Result tooWeak = fuse(
                ripe("ripe", 0.60f, "unripe", 0.25f),
                cond("nottomato", 0.40f, "healthy", 0.20f));
        assertFalse(tooWeak.accepted);
        assertEquals("RETAKE", tooWeak.status);
        assertTrue(tooWeak.rejectionReason.contains("80%"));
        assertTrue(tooWeak.conditionLine.toLowerCase().contains("did not recognize"));
    }

    @Test
    public void bothNotTomatoStillRejects() {
        FruitFusionEngine.Result both = fuse(
                ripe("nottomato", 0.90f, "ripe", 0.05f),
                cond("nottomato", 0.88f, "healthy", 0.06f));
        assertFalse(both.accepted);
        assertEquals("NOT_TOMATO", both.status);

        FruitFusionEngine.Result average = fuse(
                ripe("ripe", 0.60f, "nottomato", 0.55f),
                cond("healthy", 0.60f, "nottomato", 0.55f));
        assertFalse(average.accepted);
        assertEquals("NOT_TOMATO", average.status);
    }

    @Test
    public void unripeAnthracnoseWarningStaysWhenBothAreConfident() {
        FruitFusionEngine.Result result = fuse(
                ripe("unripe", 0.90f, "ripe", 0.04f),
                cond("anthracnose", 0.82f, "healthy", 0.08f));
        assertTrue(result.accepted);
        assertEquals("Anthracnose · Unripe", result.headline);
        assertTrue(result.warnings.toLowerCase().contains("atypical"));
        assertTrue(result.description.contains(result.warnings));
    }

    @Test
    public void rottenFruitCopyDoesNotBlameTheModels() {
        String description = DiseaseData.getDiseaseInfo("Rotten Fruit").getDescription().toLowerCase();
        String cause = DiseaseData.getDiseaseInfo("Rotten Fruit").getCause().toLowerCase();
        assertTrue(description.contains("rotten"));
        assertTrue(description.contains("discard"));
        assertFalse(description.contains("disagree"));
        assertFalse(description.contains("not identified"));
        assertFalse(cause.contains("disagree"));
        assertFalse(cause.contains("not identified"));
    }

    @Test
    public void olderSavedScanStillReadsBothLines() {
        String old = "Ripe · Anthracnose\nRipeness: Ripe (88%)\nCondition: Anthracnose (90%)";
        assertEquals("Ripe · Anthracnose",
                ScanResultReader.headlineFrom("", old, "Anthracnose (Colletotrichum spp.)"));
        assertEquals("Condition: Anthracnose (90%)", ScanResultReader.conditionLine(old));
        assertEquals("Ripeness: Ripe (88%)", ScanResultReader.ripenessLine(old));
        assertTrue(ScanResultReader.ripenessLine(old).startsWith("Ripeness:"));
        assertTrue(ScanResultReader.conditionLine(old).startsWith("Condition:"));
        assertEquals("Contagious: Yes · Severity: High",
                ScanResultReader.findingTypeLine("Anthracnose (Colletotrichum spp.)", old));

        String oldUnsure = "Ripe Tomato · Condition Unconfirmed\n"
                + "Ripeness: Ripe (90%)\n"
                + "Condition: Unsure between Healthy (55%) and Sun Scald (42%)";
        assertEquals("Contagious: Unknown · Severity: Unknown",
                ScanResultReader.findingTypeLine("Ripe Tomato · Condition Unconfirmed", oldUnsure));
    }

    private static void assertSuppressedRotten(FruitFusionEngine.Result result) {
        assertTrue(result.accepted);
        assertEquals("Rotten Fruit", result.title);
        assertEquals("Rotten Fruit", result.headline);
        assertEquals("Rotten Fruit", result.lookupKey);
        assertEquals("ROTTEN", result.conditionType);
        assertEquals("HIGH", result.severity);
        assertEquals("SUPPRESSED", result.conditionVerdict);
        assertEquals("", result.conditionLine);
        assertEquals("", result.warnings);
        assertFalse(result.description.contains("Condition:"));
        assertTrue(result.description.contains("Ripeness: Rotten"));
        assertFalse(result.description.toLowerCase().contains("not identified"));
        assertFalse(result.description.toLowerCase().contains("possibly"));
        assertFalse(result.description.toLowerCase().contains("unsure"));
        assertFalse(result.headline.toLowerCase().contains("healthy"));
        assertFalse(result.headline.toLowerCase().contains("scald"));
        assertFalse(result.headline.toLowerCase().contains("blotchy"));
        assertFalse(result.notificationMessage.toLowerCase().contains("not identified"));
        assertFalse(result.recommendation2.toLowerCase().contains("not identified"));
        assertEquals("Contagious: Unknown · Severity: High",
                ScanResultReader.findingTypeLine(result.title, result.description));
        assertFalse(ScanResultReader.findingTypeLine(result.title, result.description).contains("\n"));
    }

    private static void assertOrder(FruitFusionEngine.Result result, String conditionLine, String ripenessLine) {
        assertTrue(result.description.startsWith(result.headline + "\n"));
        int conditionAt = result.description.indexOf(conditionLine);
        int ripenessAt = result.description.indexOf(ripenessLine);
        assertTrue(conditionAt > 0);
        assertTrue(ripenessAt > conditionAt);
        assertTrue(conditionLine.startsWith("Condition:"));
        assertTrue(ripenessLine.startsWith("Ripeness:"));
    }

    private static FruitFusionEngine.Result fuse(float[] ripeness, float[] condition) {
        return FruitFusionEngine.fuse(RIPENESS, ripeness, CONDITION, condition);
    }

    private static float[] ripe(String top, float topP, String second, float secondP) {
        return scores(RIPENESS, top, topP, second, secondP);
    }

    private static float[] cond(String top, float topP, String second, float secondP) {
        return scores(CONDITION, top, topP, second, secondP);
    }

    private static float[] scores(String[] labels, String top, float topP, String second, float secondP) {
        float[] values = new float[labels.length];
        for (int i = 0; i < labels.length; i++) {
            if (labels[i].equals(top)) values[i] = topP;
            else if (labels[i].equals(second)) values[i] = secondP;
        }
        return values;
    }
}
