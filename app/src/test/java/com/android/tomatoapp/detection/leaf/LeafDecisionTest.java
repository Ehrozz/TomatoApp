package com.android.tomatoapp.detection.leaf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.android.tomatoapp.common.models.DiseaseData;
import com.android.tomatoapp.detection.DetectionThresholds;

import org.junit.Test;

public class LeafDecisionTest {

    private static final String[] LABELS = {
            "Tomato___Bacterial_spot",
            "Tomato___Early_blight",
            "Tomato___Late_blight",
            "Tomato___Tomato_Yellow_Leaf_Curl_Virus",
            "Tomato___healthy",
            "nottomato"
    };

    @Test
    public void bacterialSpotIsDisease() {
        LeafDecision.Result result = LeafDecision.decide(LABELS, peak(0, 0.91f, 1, 0.04f));
        assertTrue(result.accepted);
        assertEquals("Bacterial Spot", result.title);
        assertEquals("Bacterial Spot (Xanthomonas spp.)", result.lookupKey);
        assertEquals("DISEASE", result.conditionType);
        assertEquals("Possible Bacterial Spot (infectious)", result.notificationTitle);
        assertEquals("Bacterial Spot", result.topLabel);
        assertFalse(result.topLabel.contains("_"));
    }

    @Test
    public void healthyLeaf() {
        LeafDecision.Result result = LeafDecision.decide(LABELS, peak(4, 0.88f, 0, 0.05f));
        assertTrue(result.accepted);
        assertEquals("Healthy Tomato", result.title);
        assertEquals("Healthy Tomato", result.lookupKey);
        assertEquals("HEALTHY", result.conditionType);
        assertEquals("Healthy Tomato", result.notificationTitle);
    }

    @Test
    public void notTomatoAndNonTomatoBothReject() {
        LeafDecision.Result compact = LeafDecision.decide(LABELS, peak(5, 0.90f, 4, 0.05f));
        assertFalse(compact.accepted);
        assertEquals("NOT_TOMATO", compact.status);
        assertEquals("Not a Tomato", compact.topLabel);
        assertEquals("Healthy Tomato", compact.secondLabel);

        String[] hyphen = LABELS.clone();
        hyphen[5] = "non-tomato";
        LeafDecision.Result old = LeafDecision.decide(hyphen, peak(5, 0.86f, 4, 0.06f));
        assertFalse(old.accepted);
        assertEquals("NOT_TOMATO", old.status);
    }

    @Test
    public void acceptsAtEightyEvenWhenTheLeadIsSmall() {
        LeafDecision.Result result = LeafDecision.decide(LABELS, peak(1, 0.80f, 2, 0.79f));
        assertTrue(result.accepted);
        assertEquals("ACCEPTED", result.status);
        assertEquals("Early Blight", result.title);
        assertEquals("Early Blight (Alternaria solani)", result.lookupKey);
        assertEquals("Early Blight", result.topLabel);
    }

    @Test
    public void rejectsAtSeventyNine() {
        LeafDecision.Result result = LeafDecision.decide(LABELS, peak(1, 0.79f, 2, 0.10f));
        assertFalse(result.accepted);
        assertEquals("LOW_CONFIDENCE", result.status);
        assertEquals("Early Blight", result.topLabel);
        assertEquals("Possibly Early Blight (79%), needs at least 80% to confirm",
                result.rejectionReason);
        assertFalse(result.rejectionReason.contains("_"));
    }

    @Test
    public void wordingSwitchesAtTheMargin() {
        float top = 0.62f;
        float margin = DetectionThresholds.WORDING_MARGIN;
        LeafDecision.Result possible = LeafDecision.decide(LABELS, peak(1, top, 2, top - margin));
        assertFalse(possible.accepted);
        assertEquals("LOW_CONFIDENCE", possible.status);
        assertTrue(possible.rejectionReason.startsWith("Possibly Early Blight"));
        assertTrue(possible.rejectionReason.contains("needs at least 80% to confirm"));
        assertFalse(possible.rejectionReason.contains("Late Blight"));

        LeafDecision.Result unsure = LeafDecision.decide(LABELS, peak(1, top, 2, top - margin + 0.02f));
        assertFalse(unsure.accepted);
        assertEquals("AMBIGUOUS", unsure.status);
        assertTrue(unsure.rejectionReason.startsWith("Unsure between Early Blight"));
        assertTrue(unsure.rejectionReason.contains("Late Blight"));
        assertFalse(unsure.rejectionReason.contains("_"));
        assertFalse(unsure.rejectionReason.contains("needs at least 80%"));
    }

    @Test
    public void prettyTitlesResolveInDiseaseData() {
        assertEquals("Early Blight (Alternaria solani)", DiseaseData.findFullName("Early Blight"));
        assertEquals("Bacterial Spot (Xanthomonas spp.)", DiseaseData.findFullName("Bacterial Spot"));
        assertEquals("Late Blight (Phytophthora infestans)", DiseaseData.findFullName("Late Blight"));
        assertEquals("Tomato Yellow Leaf Curl Virus (TYLCV)",
                DiseaseData.findFullName("Tomato Yellow Leaf Curl Virus"));
        assertEquals("Healthy Tomato", DiseaseData.findFullName("Healthy Tomato"));

        LeafDecision.Result curl = LeafDecision.decide(LABELS, peak(3, 0.92f, 4, 0.03f));
        assertEquals("Tomato Yellow Leaf Curl Virus", curl.title);
        assertEquals("Tomato Yellow Leaf Curl Virus (TYLCV)", curl.lookupKey);
        assertEquals(curl.lookupKey, DiseaseData.findFullName(curl.title));
    }

    private static float[] peak(int top, float topP, int second, float secondP) {
        float[] values = new float[LABELS.length];
        values[top] = topP;
        values[second] = secondP;
        return values;
    }
}
