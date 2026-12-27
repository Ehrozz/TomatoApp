package com.android.tomatoapp.detection;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class ScanBoxTest {

    @Test
    public void encodeThenDecodeKeepsEveryBox() {
        List<ScanBox> boxes = new ArrayList<>();
        boxes.add(new ScanBox("#1 Ripe", 0.912f, ScanBox.TONE_OK, 0.1f, 0.2f, 0.5f, 0.6f));
        boxes.add(new ScanBox("Anthracnose", 0.55f, ScanBox.TONE_ALERT, 0.12f, 0.22f, 0.2f, 0.3f));

        List<ScanBox> back = ScanBox.decode(ScanBox.encode(boxes));
        assertEquals(2, back.size());
        assertEquals("#1 Ripe", back.get(0).label);
        assertEquals(0.912f, back.get(0).score, 1e-3f);
        assertEquals(ScanBox.TONE_OK, back.get(0).tone);
        assertEquals(0.5f, back.get(0).right, 1e-4f);
        assertEquals("Anthracnose", back.get(1).label);
        assertEquals(ScanBox.TONE_ALERT, back.get(1).tone);
        assertEquals(0.3f, back.get(1).bottom, 1e-4f);
    }

    @Test
    public void emptyAndOldEntriesDecodeToNoBoxes() {
        assertTrue(ScanBox.decode(null).isEmpty());
        assertTrue(ScanBox.decode("").isEmpty());
        assertTrue(ScanBox.encode(null).isEmpty());
        assertTrue(ScanBox.encode(new ArrayList<ScanBox>()).isEmpty());
        // Unknown format: ignored instead of failing.
        assertTrue(ScanBox.decode("something else\nRipe|0.9|1|0.1|0.1|0.5|0.5").isEmpty());
    }

    @Test
    public void damagedLinesAreSkippedAndGoodOnesKept() {
        String text = "boxes1\n"
                + "Ripe|0.9000|1|0.10000|0.10000|0.50000|0.50000\n"
                + "only|three|parts\n"
                + "Bad|abc|1|0.1|0.1|0.5|0.5\n"
                + "Flipped|0.9|1|0.5|0.5|0.1|0.1\n"
                + "Unripe|0.8000|0|0.60000|0.60000|0.90000|0.90000";
        List<ScanBox> boxes = ScanBox.decode(text);
        assertEquals(2, boxes.size());
        assertEquals("Ripe", boxes.get(0).label);
        assertEquals("Unripe", boxes.get(1).label);
    }

    @Test
    public void separatorsInLabelsCannotBreakTheFormat() {
        List<ScanBox> boxes = new ArrayList<>();
        boxes.add(new ScanBox("a|b\nc", 0.7f, ScanBox.TONE_WARN, 0.1f, 0.1f, 0.4f, 0.4f));
        List<ScanBox> back = ScanBox.decode(ScanBox.encode(boxes));
        assertEquals(1, back.size());
        assertEquals("a/b c", back.get(0).label);
    }

    @Test
    public void captionShowsTheScoreAsAWholePercent() {
        assertEquals("Ripe 76%", new ScanBox("Ripe", 0.764f, 0, 0f, 0f, 1f, 1f).caption());
    }
}
