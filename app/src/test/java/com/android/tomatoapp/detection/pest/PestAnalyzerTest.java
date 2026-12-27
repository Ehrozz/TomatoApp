package com.android.tomatoapp.detection.pest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.android.tomatoapp.common.models.DiseaseData;
import com.android.tomatoapp.detection.ScanReport;
import com.android.tomatoapp.detection.utils.ScanResultReader;
import com.android.tomatoapp.detection.yolo.YoloDetection;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class PestAnalyzerTest {

    private static YoloDetection det(String label, float score) {
        return new YoloDetection(0, label, score, 0.1f, 0.1f, 0.2f, 0.2f);
    }

    private static List<YoloDetection> list(YoloDetection... items) {
        return new ArrayList<>(Arrays.asList(items));
    }

    @Test
    public void labelsMapToDiseaseDataNames() {
        assertEquals("Aphids", PestLabels.title("aphids"));
        assertEquals("Flea Beetles", PestLabels.title("flea_beetles"));
        assertEquals("Fruit Worm (Fruit Borer)", PestLabels.title("fruitworm"));
        assertEquals(ScanResultReader.LADY_UNCONFIRMED, PestLabels.title("lady_beetle"));
        assertEquals("Melon Fly", PestLabels.title("melon_flies"));
        assertEquals("Whiteflies (Bemisia tabaci)", PestLabels.title("whiteflies"));
    }

    @Test
    public void everyMappedTitleExistsInDiseaseData() {
        String[] labels = {"aphids", "flea_beetles", "fruitworm", "lady_beetle", "melon_flies", "whiteflies"};
        for (String label : labels) {
            String title = PestLabels.title(label);
            assertNotNull(title + " is missing from DiseaseData", DiseaseData.getDiseaseInfo(title));
            // The lady beetle has its own question flow, so it is not a plain pest title.
            assertTrue(title + " is not recognised",
                    PestLabels.isLadyBeetle(label) ? ScanResultReader.isLadyBeetle(title)
                            : ScanResultReader.isPestTitle(title));
        }
    }

    @Test
    public void headlineIsTheHighestScoringDetection() {
        ScanReport r = PestAnalyzer.analyze(list(
                det("aphids", 0.60f), det("whiteflies", 0.91f), det("aphids", 0.55f)));
        assertEquals("Whiteflies (Bemisia tabaci)", r.title);
        assertEquals("PEST", r.conditionType);
        assertEquals(0.91f, r.score, 0f);
        assertEquals(3, r.boxes.size());
    }

    @Test
    public void countsAreShownAsAtLeast() {
        assertEquals("at least 3", PestAnalyzer.atLeast(3));
        ScanReport r = PestAnalyzer.analyze(list(
                det("whiteflies", 0.9f), det("whiteflies", 0.8f), det("whiteflies", 0.7f),
                det("aphids", 0.6f)));
        assertTrue(r.description.contains("Count: at least 3"));
        assertTrue(r.description.contains("Aphids, at least 1"));
    }

    @Test
    public void ladyBeetleKeepsTheUnconfirmedQuestionFlow() {
        ScanReport r = PestAnalyzer.analyze(list(det("lady_beetle", 0.8f)));
        assertEquals(ScanResultReader.LADY_UNCONFIRMED, r.title);
        assertTrue(ScanResultReader.isLadyBeetle(r.title));
        assertEquals(ScanResultReader.LADY_UNCONFIRMED, ScanResultReader.ladyState(r.title));
        assertTrue(r.description.contains("unconfirmed"));
    }

    @Test
    public void thereIsNoNotPestOutcome() {
        ScanReport r = PestAnalyzer.analyze(list(det("aphids", 0.8f)));
        assertFalse(r.description.toLowerCase().contains("not a pest"));
        assertFalse(r.title.toLowerCase().contains("not a pest"));
    }

    @Test
    public void noDetectionAsksForARetake() {
        ScanReport r = PestAnalyzer.analyze(new ArrayList<YoloDetection>());
        assertFalse(r.accepted);
        assertEquals(ScanReport.STATUS_NO_DETECTION, r.status);
    }

    @Test
    public void unknownFutureLabelStillShows() {
        assertEquals("Cutworm Larva", PestLabels.title("cutworm_larva"));
    }
}
