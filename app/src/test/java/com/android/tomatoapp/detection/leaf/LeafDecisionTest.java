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
            "Tomato___Leaf_Mold",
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
        assertEquals("Healthy Tomato Leaf", result.title);
        assertEquals("Healthy Tomato Leaf", result.lookupKey);
        assertEquals("HEALTHY", result.conditionType);
        assertEquals("Healthy Tomato Leaf", result.notificationTitle);
        assertEquals("This tomato leaf looks healthy.", result.notificationMessage);
    }

    @Test
    public void notTomatoAndNonTomatoBothReject() {
        LeafDecision.Result compact = LeafDecision.decide(LABELS, peak(5, 0.90f, 4, 0.05f));
        assertFalse(compact.accepted);
        assertEquals("NOT_TOMATO", compact.status);
        assertEquals("Not a Tomato Leaf", compact.statusTitle);
        assertEquals("Not a Tomato Leaf", compact.topLabel);
        assertEquals("Healthy Tomato Leaf", compact.secondLabel);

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
    public void passesAtSeventyNineWithAWarning() {
        LeafDecision.Result result = LeafDecision.decide(LABELS, peak(0, 0.79f, 3, 0.10f));
        assertTrue(result.accepted);
        assertEquals("LOW_CONFIDENCE", result.status);
        assertEquals("Not Confident Enough", result.statusTitle);
        assertEquals("Bacterial Spot", result.title);
        assertEquals("Bacterial Spot (Xanthomonas spp.)", result.lookupKey);
        assertEquals("Bacterial Spot (79%) did not reach 80%. The model is not confident enough.",
                result.rejectionReason);
        assertTrue(result.notificationMessage.contains("79%"));
        assertFalse(result.rejectionReason.contains("_"));
    }

    @Test
    public void wordingSwitchesAtTheMargin() {
        float top = 0.62f;
        float margin = DetectionThresholds.WORDING_MARGIN;
        LeafDecision.Result possible = LeafDecision.decide(LABELS, peak(0, top, 3, top - margin));
        assertTrue(possible.accepted);
        assertEquals("LOW_CONFIDENCE", possible.status);
        assertEquals("Not Confident Enough", possible.statusTitle);
        assertTrue(possible.rejectionReason.startsWith("Bacterial Spot ("));
        assertTrue(possible.rejectionReason.contains("did not reach 80%"));
        assertTrue(possible.rejectionReason.contains("not confident enough"));
        assertFalse(possible.rejectionReason.contains("Tomato Yellow Leaf Curl Virus"));

        LeafDecision.Result unsure = LeafDecision.decide(LABELS, peak(0, top, 3, top - margin + 0.02f));
        assertFalse(unsure.accepted);
        assertEquals("AMBIGUOUS", unsure.status);
        assertEquals("Result Unclear", unsure.statusTitle);
        assertTrue(unsure.rejectionReason.startsWith("Unsure: Bacterial Spot ("));
        assertTrue(unsure.rejectionReason.contains("Tomato Yellow Leaf Curl Virus ("));
        assertFalse(unsure.rejectionReason.contains("_"));
        assertFalse(unsure.rejectionReason.contains("did not reach 80%"));
    }

    @Test
    public void leafMoldIsDisease() {
        LeafDecision.Result result = LeafDecision.decide(LABELS, peak(2, 0.90f, 1, 0.05f));
        assertTrue(result.accepted);
        assertEquals("Leaf Mold", result.title);
        assertEquals("Leaf Mold (Passalora fulva)", result.lookupKey);
        assertEquals("DISEASE", result.conditionType);
        assertEquals("Possible Leaf Mold (infectious)", result.notificationTitle);
    }

    @Test
    public void earlyBlightAndLeafMoldCloseCallIsUnclear() {
        LeafDecision.Result result = LeafDecision.decide(LABELS, peak(1, 0.55f, 2, 0.45f));
        assertFalse(result.accepted);
        assertEquals("AMBIGUOUS", result.status);
        assertEquals("Early Blight", result.topLabel);
        assertEquals("Leaf Mold", result.secondLabel);
        assertEquals("Unsure: Early Blight (55%) or Leaf Mold (45%).", result.rejectionReason);
    }

    @Test
    public void prettyTitlesResolveInDiseaseData() {
        assertEquals("Early Blight (Alternaria solani)", DiseaseData.findFullName("Early Blight"));
        assertEquals("Bacterial Spot (Xanthomonas spp.)", DiseaseData.findFullName("Bacterial Spot"));
        assertEquals("Late Blight (Phytophthora infestans)", DiseaseData.findFullName("Late Blight"));
        assertEquals("Leaf Mold (Passalora fulva)", DiseaseData.findFullName("Leaf Mold"));
        assertEquals("Tomato Yellow Leaf Curl Virus (TYLCV)",
                DiseaseData.findFullName("Tomato Yellow Leaf Curl Virus"));
        assertEquals("Healthy Tomato", DiseaseData.findFullName("Healthy Tomato"));

        LeafDecision.Result mold = LeafDecision.decide(LABELS, peak(2, 0.90f, 1, 0.04f));
        assertEquals("Leaf Mold", mold.title);
        assertEquals(mold.lookupKey, DiseaseData.findFullName(mold.title));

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
