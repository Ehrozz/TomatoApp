package com.android.tomatoapp.detection.fruit;

import com.android.tomatoapp.detection.ScanBox;
import com.android.tomatoapp.detection.ScanReport;
import com.android.tomatoapp.detection.yolo.YoloDetection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Combines the ripeness detections (whole tomatoes) with the condition detections (a whole
 * tomato or only the damaged area) into one result per tomato and one headline for the scan.
 * No Android imports, so this runs in plain JVM unit tests.
 *
 * <p>Rules:
 * <ul>
 *   <li>A condition box belongs to the tomato box that contains its center. If several do, the
 *       one that covers the most of the condition box wins. Plain IoU is not used, because a
 *       small damaged area has a tiny IoU with the tomato around it.</li>
 *   <li>Repeated conditions on one tomato are grouped ("Anthracnose, 3 spots").</li>
 *   <li>Any damage outranks healthy. A tomato with no condition detection is
 *       "Condition Unconfirmed", never "Healthy".</li>
 *   <li>A condition box with no tomato is still reported, with ripeness not determined.</li>
 *   <li>Headline priority: anthracnose, rotten, worm, blossom end rot, cracks, sun scald,
 *       blotchy ripening, condition unconfirmed, healthy. Ties go to the higher score.</li>
 * </ul>
 */
public final class FruitAnalyzer {

    public static final String KEY_UNCONFIRMED = "unconfirmed";

    /** Most serious first. */
    private static final String[] PRIORITY = {
            FruitLabels.ANTHRACNOSE,
            FruitLabels.ROTTEN,
            FruitLabels.WORM,
            FruitLabels.BLOSSOM_END_ROT,
            FruitLabels.CRACKS,
            FruitLabels.SUN_SCALD,
            FruitLabels.BLOTCHY_RIPENING,
            KEY_UNCONFIRMED,
            FruitLabels.HEALTHY
    };

    private static final String ANTHRACNOSE_LOOKUP = "Anthracnose (Colletotrichum spp.)";
    private static final String WORM_LOOKUP = "Fruit Worm (Fruit Borer)";
    private static final int MAX_TOMATO_LINES = 8;
    private static final int MAX_OTHER_LINES = 12;

    private FruitAnalyzer() { }

    /** Lower is more serious. Unknown keys rank just above unconfirmed. */
    public static int rank(String key) {
        for (int i = 0; i < PRIORITY.length; i++) {
            if (PRIORITY[i].equals(key)) return i;
        }
        return PRIORITY.length - 2;
    }

    // ------------------------------------------------------------------ analysis

    /** Detections must already be above their model's threshold. */
    public static Analysis analyze(List<YoloDetection> ripeness, List<YoloDetection> condition) {
        List<YoloDetection> tomatoBoxes = new ArrayList<>(ripeness);
        Collections.sort(tomatoBoxes, new Comparator<YoloDetection>() {
            @Override
            public int compare(YoloDetection a, YoloDetection b) {
                int byX = Float.compare(a.centerX(), b.centerX());
                return byX != 0 ? byX : Float.compare(a.centerY(), b.centerY());
            }
        });
        List<Tomato> tomatoes = new ArrayList<>();
        for (int i = 0; i < tomatoBoxes.size(); i++) {
            tomatoes.add(new Tomato(i + 1, tomatoBoxes.get(i)));
        }

        List<YoloDetection> unassigned = new ArrayList<>();
        for (YoloDetection c : condition) {
            Tomato owner = ownerOf(c, tomatoes);
            if (owner == null) unassigned.add(c);
            else owner.assigned.add(c);
        }
        for (Tomato tomato : tomatoes) tomato.finish();

        List<ConditionGroup> orphanGroups = group(unassigned);
        List<Finding> orphanFindings = new ArrayList<>();
        for (ConditionGroup g : orphanGroups) {
            orphanFindings.add(new Finding(g.key, g.name, g.best, null, g));
        }
        // Any damage outranks healthy: a healthy box with no tomato only counts when
        // nothing else was found anywhere, which the headline ranking already handles.

        List<Finding> all = new ArrayList<>();
        for (Tomato tomato : tomatoes) all.addAll(tomato.findings);
        all.addAll(orphanFindings);
        Finding headline = best(all);

        Analysis analysis = new Analysis(tomatoes, unassigned, orphanGroups, headline);
        analysis.report = headline == null ? ScanReport.noDetection(NO_DETECTION_FRUIT)
                : buildReport(analysis);
        return analysis;
    }

    static final String NO_DETECTION_FRUIT =
            "No tomato or fruit condition was detected. Retake the photo: fill the frame with "
                    + "the fruit, hold steady and use even daylight.";

    /** The tomato box holding the center of the condition box; ties go to the larger coverage. */
    static Tomato ownerOf(YoloDetection condition, List<Tomato> tomatoes) {
        Tomato best = null;
        float bestCoverage = -1f;
        for (Tomato tomato : tomatoes) {
            if (!tomato.box.containsCenterOf(condition)) continue;
            float coverage = tomato.box.coverageOf(condition);
            boolean better = best == null
                    || coverage > bestCoverage + 1e-6f
                    || (Math.abs(coverage - bestCoverage) <= 1e-6f && tomato.box.score > best.box.score);
            if (better) {
                best = tomato;
                bestCoverage = coverage;
            }
        }
        return best;
    }

    /** Groups detections by condition. Sorted by priority, then by best score. */
    static List<ConditionGroup> group(List<YoloDetection> detections) {
        Map<String, ConditionGroup> byKey = new LinkedHashMap<>();
        for (YoloDetection d : detections) {
            String key = FruitLabels.key(d.label);
            ConditionGroup g = byKey.get(key);
            if (g == null) {
                g = new ConditionGroup(key, FruitLabels.conditionName(d.label),
                        FruitLabels.isAreaClass(d.label));
                byKey.put(key, g);
            }
            g.add(d);
        }
        List<ConditionGroup> groups = new ArrayList<>(byKey.values());
        Collections.sort(groups, new Comparator<ConditionGroup>() {
            @Override
            public int compare(ConditionGroup a, ConditionGroup b) {
                int byRank = Integer.compare(rank(a.key), rank(b.key));
                return byRank != 0 ? byRank : Float.compare(b.best.score, a.best.score);
            }
        });
        return groups;
    }

    /** Most serious finding; ties go to the higher score, then to the earlier one. */
    static Finding best(List<Finding> findings) {
        Finding best = null;
        for (Finding f : findings) {
            if (best == null) {
                best = f;
                continue;
            }
            int byRank = Integer.compare(rank(f.key), rank(best.key));
            if (byRank < 0 || (byRank == 0 && f.score > best.score)) best = f;
        }
        return best;
    }

    // ------------------------------------------------------------------ data types

    public static final class ConditionGroup {
        public final String key;
        public final String name;
        public final boolean areaClass;
        public final List<YoloDetection> boxes = new ArrayList<>();
        public YoloDetection best;

        ConditionGroup(String key, String name, boolean areaClass) {
            this.key = key;
            this.name = name;
            this.areaClass = areaClass;
        }

        void add(YoloDetection d) {
            boxes.add(d);
            if (best == null || d.score > best.score) best = d;
        }

        public int count() {
            return boxes.size();
        }

        /** "Anthracnose, 3 spots" for damage areas, otherwise just the name. */
        public String text() {
            return areaClass && boxes.size() > 1 ? name + ", " + boxes.size() + " spots" : name;
        }
    }

    public static final class Finding {
        public final String key;
        public final String name;
        public final float score;
        /** The detection the score and the headline box come from. */
        public final YoloDetection detection;
        /** Null when the condition was found outside every tomato box. */
        public final Tomato tomato;
        /** Null for rotten and unconfirmed, which come from the ripeness box. */
        public final ConditionGroup group;

        Finding(String key, String name, YoloDetection detection, Tomato tomato, ConditionGroup group) {
            this.key = key;
            this.name = name;
            this.detection = detection;
            this.score = detection.score;
            this.tomato = tomato;
            this.group = group;
        }
    }

    public static final class Tomato {
        public final int number;
        public final YoloDetection box;
        public final String stage;
        public final boolean rotten;
        final List<YoloDetection> assigned = new ArrayList<>();
        /** Damage groups, most serious first. Empty when the tomato has no damage detection. */
        public List<ConditionGroup> damage = new ArrayList<>();
        public YoloDetection healthyBox;
        /** Findings for this tomato, most serious first. Never empty after {@link #finish}. */
        public final List<Finding> findings = new ArrayList<>();

        Tomato(int number, YoloDetection box) {
            this.number = number;
            this.box = box;
            this.stage = FruitLabels.stageName(box.label);
            this.rotten = FruitLabels.ROTTEN.equals(FruitLabels.key(box.label));
        }

        void finish() {
            List<ConditionGroup> groups = group(assigned);
            YoloDetection healthy = null;
            for (ConditionGroup g : groups) {
                if (FruitLabels.HEALTHY.equals(g.key)) healthy = g.best;
                else damage.add(g);
            }
            healthyBox = healthy;
            if (rotten) {
                findings.add(new Finding(FruitLabels.ROTTEN, "Rotten", box, this, null));
            }
            for (ConditionGroup g : damage) {
                findings.add(new Finding(g.key, g.name, g.best, this, g));
            }
            if (findings.isEmpty()) {
                if (healthy != null) {
                    findings.add(new Finding(FruitLabels.HEALTHY, "Healthy", healthy, this, null));
                } else {
                    findings.add(new Finding(KEY_UNCONFIRMED, "Condition Unconfirmed", box, this, null));
                }
            }
            Collections.sort(findings, new Comparator<Finding>() {
                @Override
                public int compare(Finding a, Finding b) {
                    int byRank = Integer.compare(rank(a.key), rank(b.key));
                    return byRank != 0 ? byRank : Float.compare(b.score, a.score);
                }
            });
        }

        /** The most serious finding for this tomato. */
        public Finding top() {
            return findings.get(0);
        }

        /** True when only healthy was detected: no damage, not rotten. */
        public boolean isHealthy() {
            return FruitLabels.HEALTHY.equals(top().key);
        }

        public boolean isUnconfirmed() {
            return KEY_UNCONFIRMED.equals(top().key);
        }

        /** "Ripe · Anthracnose, 3 spots; Sun Scald" for the per-tomato lines. */
        String summaryText() {
            if (isUnconfirmed()) return stage + " · Condition Unconfirmed";
            if (isHealthy()) return stage + " · Healthy";
            // The stage already says "Rotten", so a rotten tomato lists only its damage.
            if (damage.isEmpty()) return stage;
            StringBuilder text = new StringBuilder(stage).append(" · ");
            for (int i = 0; i < damage.size(); i++) {
                if (i > 0) text.append("; ");
                text.append(damage.get(i).text());
            }
            return text.toString();
        }

        /** Damage group that explains a rotten tomato (blossom end rot or cracks), or null. */
        ConditionGroup rotCause() {
            for (ConditionGroup g : damage) {
                if (FruitLabels.BLOSSOM_END_ROT.equals(g.key) || FruitLabels.CRACKS.equals(g.key)) {
                    return g;
                }
            }
            return null;
        }
    }

    public static final class Analysis {
        public final List<Tomato> tomatoes;
        /** Condition detections that sit inside no tomato box. */
        public final List<YoloDetection> unassigned;
        public final List<ConditionGroup> orphanGroups;
        /** Null when nothing was detected. */
        public final Finding headline;
        public ScanReport report;

        Analysis(List<Tomato> tomatoes, List<YoloDetection> unassigned,
                 List<ConditionGroup> orphanGroups, Finding headline) {
            this.tomatoes = tomatoes;
            this.unassigned = unassigned;
            this.orphanGroups = orphanGroups;
            this.headline = headline;
        }
    }

    // ------------------------------------------------------------------ report

    private static ScanReport buildReport(Analysis analysis) {
        Finding f = analysis.headline;
        Tomato tomato = f.tomato;
        String stage = tomato == null ? "" : tomato.stage;
        boolean rotten = tomato != null && tomato.rotten;

        Advice advice = adviceFor(f, tomato, stage, rotten);

        ScanReport.Builder b = new ScanReport.Builder();
        b.title = advice.title;
        b.lookupKey = advice.lookup;
        b.headline = advice.headline;
        b.conditionType = advice.type;
        b.severity = advice.severity;
        b.usability = advice.usability;
        b.warnings = advice.warning;
        b.recommendation1 = advice.recommendations[0];
        b.recommendation2 = advice.recommendations[1];
        b.recommendation3 = advice.recommendations[2];
        b.notificationTitle = advice.notificationTitle;
        b.notificationMessage = advice.notificationMessage;
        b.score = f.score;
        b.ripeness = stage;
        b.ripenessConfidence = tomato == null ? "" : ScanReport.percent(tomato.box.score);
        b.conditionConfidence = f.group == null && !FruitLabels.HEALTHY.equals(f.key)
                ? "" : ScanReport.percent(f.score);
        b.description = describe(analysis, advice, tomato);
        b.topPredictions = otherDetections(analysis);
        b.boxes = boxes(analysis);
        return b.build();
    }

    private static String describe(Analysis analysis, Advice advice, Tomato tomato) {
        Finding f = analysis.headline;
        StringBuilder text = new StringBuilder(advice.headline);

        // Condition line: only the headline condition, so the percent on it is the headline score.
        // A plain rotten tomato has no condition line, as before.
        if (KEY_UNCONFIRMED.equals(f.key)) {
            text.append("\nCondition: Unconfirmed. No condition was detected on this tomato.");
        } else if (FruitLabels.ROTTEN.equals(f.key)) {
            ConditionGroup cause = tomato == null ? null : tomato.rotCause();
            if (cause != null) {
                text.append("\nCondition: ").append(cause.text())
                        .append(" (").append(ScanReport.percent(cause.best.score)).append(")");
            }
        } else if (FruitLabels.HEALTHY.equals(f.key)) {
            text.append("\nCondition: Healthy Tomato (").append(ScanReport.percent(f.score)).append(")");
        } else {
            String name = f.group == null ? f.name : f.group.text();
            text.append("\nCondition: ").append(name)
                    .append(" (").append(ScanReport.percent(f.score)).append(")");
        }

        if (tomato == null) {
            text.append("\nRipeness: Not determined (no tomato box found around this condition)");
        } else {
            text.append("\nRipeness: ").append(tomato.stage)
                    .append(" (").append(ScanReport.percent(tomato.box.score)).append(")");
        }

        List<Tomato> tomatoes = analysis.tomatoes;
        if (!tomatoes.isEmpty()) {
            text.append("\nTomatoes detected: ").append(tomatoes.size());
            int shown = Math.min(tomatoes.size(), MAX_TOMATO_LINES);
            for (int i = 0; i < shown; i++) {
                Tomato t = tomatoes.get(i);
                text.append("\nTomato ").append(t.number).append(": ").append(t.summaryText());
            }
            if (tomatoes.size() > shown) {
                text.append("\n+").append(tomatoes.size() - shown).append(" more tomatoes");
            }
        }
        if (!analysis.orphanGroups.isEmpty()) {
            StringBuilder names = new StringBuilder();
            for (ConditionGroup g : analysis.orphanGroups) {
                if (names.length() > 0) names.append("; ");
                names.append(g.text()).append(" (").append(ScanReport.percent(g.best.score)).append(")");
            }
            if (!tomatoes.isEmpty()) {
                text.append("\nNot inside a tomato box: ").append(names);
            }
        }
        if (!advice.usability.isEmpty()) text.append('\n').append(advice.usability);
        if (!advice.warning.isEmpty()) text.append('\n').append(advice.warning);
        return text.toString();
    }

    /** Every detection except the headline one, best score first. */
    private static String otherDetections(Analysis analysis) {
        final class Line {
            final float score;
            final String text;

            Line(float score, String text) {
                this.score = score;
                this.text = text;
            }
        }
        List<Line> lines = new ArrayList<>();
        YoloDetection headlineBox = analysis.headline.detection;
        for (Tomato t : analysis.tomatoes) {
            if (t.box != headlineBox) {
                lines.add(new Line(t.box.score, "Tomato " + t.number + " ripeness: " + t.stage
                        + " (" + ScanReport.percent(t.box.score) + ")"));
            }
            for (YoloDetection c : t.assigned) {
                if (c == headlineBox) continue;
                lines.add(new Line(c.score, "Tomato " + t.number + " condition: "
                        + FruitLabels.conditionName(c.label) + " (" + ScanReport.percent(c.score) + ")"));
            }
        }
        for (YoloDetection c : analysis.unassigned) {
            if (c == headlineBox) continue;
            lines.add(new Line(c.score, "Condition, no tomato box: "
                    + FruitLabels.conditionName(c.label) + " (" + ScanReport.percent(c.score) + ")"));
        }
        Collections.sort(lines, new Comparator<Line>() {
            @Override
            public int compare(Line a, Line b) {
                return Float.compare(b.score, a.score);
            }
        });
        StringBuilder text = new StringBuilder();
        int shown = Math.min(lines.size(), MAX_OTHER_LINES);
        for (int i = 0; i < shown; i++) {
            if (i > 0) text.append('\n');
            text.append(lines.get(i).text);
        }
        if (lines.size() > shown) text.append("\n+").append(lines.size() - shown).append(" more");
        return text.toString();
    }

    private static List<ScanBox> boxes(Analysis analysis) {
        List<ScanBox> boxes = new ArrayList<>();
        for (Tomato t : analysis.tomatoes) {
            int tone;
            Finding top = t.top();
            if (t.rotten || FruitLabels.ANTHRACNOSE.equals(top.key)) tone = ScanBox.TONE_ALERT;
            else if (t.isHealthy()) tone = ScanBox.TONE_OK;
            else if (t.isUnconfirmed()) tone = ScanBox.TONE_INFO;
            else tone = ScanBox.TONE_WARN;
            boxes.add(box("#" + t.number + " " + t.stage, t.box, tone));
            for (YoloDetection c : t.assigned) {
                // A healthy box is the whole tomato, so the tomato box already carries it.
                if (FruitLabels.HEALTHY.equals(FruitLabels.key(c.label))) continue;
                boxes.add(conditionBox(c));
            }
        }
        for (YoloDetection c : analysis.unassigned) boxes.add(conditionBox(c));
        return boxes;
    }

    private static ScanBox conditionBox(YoloDetection c) {
        String key = FruitLabels.key(c.label);
        int tone = FruitLabels.HEALTHY.equals(key) ? ScanBox.TONE_OK
                : FruitLabels.ANTHRACNOSE.equals(key) ? ScanBox.TONE_ALERT : ScanBox.TONE_WARN;
        return box(FruitLabels.conditionName(c.label), c, tone);
    }

    private static ScanBox box(String label, YoloDetection d, int tone) {
        return new ScanBox(label, d.score, tone, d.left, d.top, d.right, d.bottom);
    }

    // ------------------------------------------------------------------ advice text

    private static final class Advice {
        String title;
        String lookup;
        String headline;
        String type;
        String severity;
        String usability;
        String warning = "";
        String[] recommendations;
        String notificationTitle;
        String notificationMessage;
    }

    private static Advice adviceFor(Finding f, Tomato tomato, String stage, boolean rotten) {
        Advice a = new Advice();
        switch (f.key) {
            case FruitLabels.ANTHRACNOSE:
                if (rotten) {
                    a.title = "Anthracnose · Rotten";
                    a.lookup = ANTHRACNOSE_LOOKUP;
                    a.headline = a.title;
                    a.type = "DISEASE";
                    a.severity = "HIGH";
                    a.usability = "Remove the fruit and sanitize tools and hands. Discard it.";
                    a.recommendations = rec("Remove the fruit from the plant and do not leave it in the plot.",
                            "Sanitize tools and hands after handling it.",
                            "Discard the fruit. A spray will not repair rot that is already there.");
                    a.notificationTitle = "Possible Anthracnose (infectious)";
                    a.notificationMessage = "Rotten fruit with anthracnose. Remove it and sanitize tools and hands.";
                } else {
                    a.title = ANTHRACNOSE_LOOKUP;
                    a.lookup = ANTHRACNOSE_LOOKUP;
                    a.headline = withStage("Anthracnose", stage);
                    a.type = "DISEASE";
                    a.severity = "HIGH";
                    a.usability = "Remove the fruit and sanitize tools and hands. Discard fruit you will not use.";
                    a.warning = unripeWarning(stage, "anthracnose");
                    a.recommendations = rec("Remove the fruit from the plant and do not leave it in the plot.",
                            "Sanitize tools and hands after handling it.",
                            "Ask your agriculture office before any spray. Existing sunken lesions will not heal.");
                    a.notificationTitle = "Possible Anthracnose (infectious)";
                    a.notificationMessage = "Anthracnose was detected. Remove the fruit and sanitize tools and hands.";
                }
                break;
            case FruitLabels.ROTTEN:
                rottenAdvice(a, tomato);
                break;
            case FruitLabels.WORM:
                a.title = WORM_LOOKUP;
                a.lookup = WORM_LOOKUP;
                a.headline = withStage("Fruit Worm", stage);
                a.type = "PEST";
                a.severity = "MEDIUM";
                a.usability = "Check the fruit for entry holes. Remove damaged fruit and scout the plants.";
                a.recommendations = rec("Remove and dispose of fruit with entry holes or frass.",
                        "Check the nearby fruit and plants for more caterpillars.",
                        "Ask your agriculture office about control options.");
                a.notificationTitle = "Fruit worm damage detected";
                a.notificationMessage = "Fruit worm damage was detected. Check the fruit and nearby plants.";
                break;
            case FruitLabels.BLOSSOM_END_ROT:
                disorder(a, "Blossom End Rot", stage, "MEDIUM",
                        "Remove the affected fruit and keep soil moisture even for the next fruit. "
                                + "Discard badly damaged fruit, or use after trimming, and verify.",
                        rec("This is a physiological disorder.",
                                "Remove the affected fruit and keep soil moisture even.",
                                "Discard badly damaged fruit, or use after trimming, and verify."));
                break;
            case FruitLabels.CRACKS:
                disorder(a, "Fruit Cracking", stage, "MEDIUM",
                        "Harvest cracked fruit promptly. Use after trimming, or discard fruit with soft exposed flesh, and verify.",
                        rec("Harvest cracked fruit promptly.",
                                "Use after trimming, or discard fruit with soft exposed flesh, and verify.",
                                "Keep soil moisture even so later fruit is less likely to split."));
                break;
            case FruitLabels.SUN_SCALD:
                disorder(a, "Sun Scald", stage, "LOW",
                        "Trim the pale patch, or discard the fruit if the flesh is damaged. Verify before use.",
                        rec("Trim the pale patch, or discard the fruit if the flesh is damaged. Verify before use.",
                                "Keep leaf cover so later fruit stays shaded.",
                                "No spray will repair a scalded fruit."));
                break;
            case FruitLabels.BLOTCHY_RIPENING:
                disorder(a, "Blotchy Ripening", stage, "LOW",
                        "Use the fruit soon, or discard fruit you will not use. Verify the flesh before use.",
                        rec("Use uneven fruit soon, or discard fruit you will not use.",
                                "Verify the flesh before use.",
                                "Keep watering even. This is a physiological disorder."));
                a.warning = unripeWarning(stage, "blotchy ripening");
                break;
            case KEY_UNCONFIRMED:
                a.title = stage + " Tomato · Condition Unconfirmed";
                a.lookup = "Condition Unconfirmed";
                a.headline = "Condition Unconfirmed · " + stage;
                a.type = "UNCERTAIN";
                a.severity = "Unknown";
                a.usability = ripenessAdvice(tomato);
                a.recommendations = rec("The condition could not be confirmed.",
                        "Retake a close, well-lit photo of the affected area.",
                        ripenessAdvice(tomato));
                a.notificationTitle = stage + " tomato detected";
                a.notificationMessage = stage + " tomato detected. Condition could not be confirmed. Tap for details.";
                break;
            case FruitLabels.HEALTHY:
                healthyAdvice(a, stage, tomato != null);
                break;
            default:
                disorder(a, f.name, stage, "LOW",
                        "Check the fruit yourself before use.",
                        rec("Check the fruit yourself before use.",
                                "Retake a close, well-lit photo if you are unsure.",
                                "Ask your agriculture office if it spreads."));
                break;
        }
        return a;
    }

    private static void rottenAdvice(Advice a, Tomato tomato) {
        ConditionGroup cause = tomato == null ? null : tomato.rotCause();
        a.type = "ROTTEN";
        a.severity = "HIGH";
        a.notificationTitle = "Rotten fruit";
        if (cause != null) {
            a.title = cause.name + " · Rotten";
            a.lookup = cause.name;
            a.headline = a.title;
            a.usability = "Decay is likely following " + cause.name
                    + ". Discard the fruit, or use it after trimming, and verify.";
            a.recommendations = rec("Remove the rotten fruit.",
                    "Decay is likely following " + cause.name + ".",
                    "Discard it, or use it after trimming, and verify the flesh yourself.");
            a.notificationMessage = a.usability;
        } else {
            a.title = "Rotten Fruit";
            a.lookup = "Rotten Fruit";
            a.headline = "Rotten Fruit";
            a.usability = "Discard the fruit, or use it after trimming only if you verify the flesh yourself.";
            a.recommendations = rec("Remove the rotten fruit.", a.usability, "Check the remaining fruit.");
            a.notificationMessage = a.usability;
        }
    }

    private static void disorder(Advice a, String name, String stage, String severity,
                                 String usability, String[] recommendations) {
        a.title = name;
        a.lookup = name;
        a.headline = withStage(name, stage);
        a.type = "DISORDER";
        a.severity = severity;
        a.usability = usability;
        a.recommendations = recommendations;
        a.notificationTitle = name + " detected (not contagious)";
        a.notificationMessage = name + " was detected. It is a physiological disorder.";
    }

    private static void healthyAdvice(Advice a, String stage, boolean hasTomato) {
        a.title = "Healthy Tomato";
        a.lookup = "Healthy Tomato";
        a.type = "HEALTHY";
        a.notificationTitle = "Healthy Tomato";
        if (!hasTomato) {
            a.headline = "Healthy Tomato";
            a.severity = "NONE";
            a.usability = "No treatment needed. Check ripeness yourself.";
            a.recommendations = rec("No treatment is needed.", "Check ripeness yourself.",
                    "Keep checking the plant.");
            a.notificationMessage = "This fruit looks healthy. Check ripeness yourself.";
            return;
        }
        boolean overripe = FruitLabels.OVERRIPE.equals(FruitLabels.key(stage));
        a.headline = withStage("Healthy Tomato", stage);
        a.severity = overripe ? "LOW" : "NONE";
        a.usability = overripe ? "Usable now, use soon."
                : "No treatment needed. Harvest when the fruit reaches the color you want.";
        a.recommendations = overripe
                ? rec("Use this fruit soon.", "It is usable now.", "Keep checking the remaining fruit.")
                : rec("No treatment is needed.", "Harvest when the fruit reaches the color you want.",
                        "Keep checking the plant.");
        a.notificationMessage = overripe ? "Healthy fruit. Usable now, use soon." : "This fruit looks healthy.";
    }

    private static String withStage(String conditionText, String stage) {
        return stage == null || stage.isEmpty() ? conditionText : conditionText + " · " + stage;
    }

    private static String unripeWarning(String stage, String condition) {
        if (!FruitLabels.UNRIPE.equals(FruitLabels.key(stage))) return "";
        return "Atypical combination: unripe fruit with " + condition + ". Verify the fruit in person.";
    }

    private static String ripenessAdvice(Tomato tomato) {
        String key = tomato == null ? "" : FruitLabels.key(tomato.stage);
        if (FruitLabels.UNRIPE.equals(key)) return "Leave the fruit on the plant until it colors.";
        if (FruitLabels.OVERRIPE.equals(key)) return "Use the fruit soon if the flesh is sound, and verify.";
        if (FruitLabels.ROTTEN.equals(key)) {
            return "Discard the fruit, or use it after trimming only if you verify the flesh yourself.";
        }
        return "Harvest when you are ready to use the fruit.";
    }

    private static String[] rec(String a, String b, String c) {
        return new String[] { a, b, c };
    }
}
