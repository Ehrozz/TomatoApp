package com.android.tomatoapp.detection.leaf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.android.tomatoapp.common.models.DiseaseData;
import com.android.tomatoapp.detection.ScanReport;
import com.android.tomatoapp.detection.utils.ScanResultReader;
import com.android.tomatoapp.detection.yolo.YoloDetection;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class LeafAnalyzerTest {

    private static YoloDetection det(String label, float score) {
        return new YoloDetection(0, label, score, 0.1f, 0.1f, 0.6f, 0.6f);
    }

    private static List<YoloDetection> list(YoloDetection... items) {
        return new ArrayList<>(Arrays.asList(items));
    }

    @Test
    public void anyDiseaseOutranksHealthyEvenWithALowerScore() {
        ScanReport r = LeafAnalyzer.analyze(list(
                det("Healthy Tomato Leaf", 0.95f),
                det("Leaf Mold", 0.42f)));
        assertEquals("Leaf Mold", r.title);
        assertEquals("DISEASE", r.conditionType);
        assertEquals(0.42f, r.score, 0f);
    }

    @Test
    public void headlineIsTheHighestScoringDisease() {
        List<YoloDetection> d = list(
                det("Early Blight", 0.55f),
                det("Septoria Leaf Spot", 0.81f),
                det("Healthy Tomato Leaf", 0.99f));
        assertEquals("Septoria Leaf Spot", LeafAnalyzer.headlineOf(d).label);
        ScanReport r = LeafAnalyzer.analyze(d);
        assertEquals("Septoria Leaf Spot (Septoria lycopersici)", r.lookupKey);
        assertEquals(3, r.boxes.size());
    }

    @Test
    public void healthyOnlyIsHealthy() {
        ScanReport r = LeafAnalyzer.analyze(list(det("Healthy Tomato Leaf", 0.8f)));
        assertEquals("Healthy Tomato Leaf", r.title);
        assertEquals("HEALTHY", r.conditionType);
    }

    @Test
    public void noDetectionAsksForARetake() {
        ScanReport r = LeafAnalyzer.analyze(new ArrayList<YoloDetection>());
        assertFalse(r.accepted);
        assertEquals(ScanReport.STATUS_NO_DETECTION, r.status);
        assertNull(LeafAnalyzer.headlineOf(new ArrayList<YoloDetection>()));
    }

    @Test
    public void textNeverClaimsToLocateSpots() {
        ScanReport r = LeafAnalyzer.analyze(list(det("Early Blight", 0.8f)));
        assertTrue(r.description.contains("outline whole leaves"));
    }

    @Test
    public void yellowLeafCurlVirusUsesTheExistingTylcvEntry() {
        assertEquals("Tomato Yellow Leaf Curl Virus (TYLCV)",
                LeafLabels.lookupKey("Yellow Leaf Curl Virus"));
        assertEquals("Tomato Yellow Leaf Curl Virus", LeafLabels.pretty("Yellow Leaf Curl Virus"));
    }

    @Test
    public void everyModelLabelHasADiseaseDataEntry() {
        String[] labels = {"Early Blight", "Healthy Tomato Leaf", "Leaf Mold",
                "Septoria Leaf Spot", "Yellow Leaf Curl Virus"};
        for (String label : labels) {
            String key = LeafLabels.lookupKey(label);
            assertNotNull(label + " has no lookup key", key);
            assertNotNull(key + " is missing from DiseaseData", DiseaseData.getDiseaseInfo(key));
        }
    }

    @Test
    public void septoriaIsInfectious() {
        assertTrue(ScanResultReader.isInfectiousDisease("Septoria Leaf Spot (Septoria lycopersici)"));
        assertTrue(ScanResultReader.isInfectiousDisease("Septoria Leaf Spot"));
    }

    @Test
    public void oldModelNamesStillReadNicely() {
        assertEquals("Healthy Tomato Leaf", LeafLabels.pretty("Tomato___healthy"));
        assertEquals("Early Blight", LeafLabels.pretty("Tomato___Early_blight"));
        assertEquals("Tomato Yellow Leaf Curl Virus",
                LeafLabels.pretty("Tomato___Tomato_Yellow_Leaf_Curl_Virus"));
        assertFalse(LeafLabels.pretty("Tomato___Leaf_Mold").contains("_"));
    }
}
