package com.android.tomatoapp.detection.fruit;

import com.android.tomatoapp.detection.DetectionThresholds;

import java.util.Locale;

/**
 * Rule-based fusion of the ripeness model and the fruit-condition model.
 * No Android imports, so this can be unit tested on the JVM.
 *
 * The not-tomato gate is unchanged. After that, a scan is kept when ripeness
 * or condition is at least {@link DetectionThresholds#CONFIDENCE_THRESHOLD}.
 * {@link DetectionThresholds#WORDING_MARGIN} only chooses "Unsure between" or "Possibly".
 */
public final class FruitFusionEngine {

    public static final float NOT_TOMATO_AVERAGE = DetectionThresholds.NOT_TOMATO_AVERAGE;
    public static final float CONFIDENCE_THRESHOLD = DetectionThresholds.CONFIDENCE_THRESHOLD;
    public static final float WORDING_MARGIN = DetectionThresholds.WORDING_MARGIN;
    /**
     * Split case: ripeness says not-tomato and condition is a tomato class.
     * Kept equal to the confidence threshold so it can be raised on its own later.
     */
    public static final float SPLIT_CASE_MIN_CONDITION = 0.80f;

    private FruitFusionEngine() { }

    public static Result fuse(String[] ripenessLabels, float[] ripenessProbs,
                              String[] conditionLabels, float[] conditionProbs) {
        Axis ripe = Axis.of(ripenessLabels, ripenessProbs);
        Axis cond = Axis.of(conditionLabels, conditionProbs);
        if (ripe.error != null) return Result.failed(ripe.error);
        if (cond.error != null) return Result.failed(cond.error);

        boolean ripeNt = ripe.topIsNotTomato;
        boolean condNt = cond.topIsNotTomato;
        float averageNt = (ripe.notTomatoProbability + cond.notTomatoProbability) / 2f;

        // Both models reject the subject, or the two not-tomato scores average to half or more.
        if ((ripeNt && condNt) || averageNt >= NOT_TOMATO_AVERAGE) {
            return Result.notTomato(ripe, cond);
        }

        boolean ripeOK = isRipenessStage(ripe) && ripe.topProbability >= CONFIDENCE_THRESHOLD;
        float condCutoff = ripe.topIsNotTomato ? SPLIT_CASE_MIN_CONDITION : CONFIDENCE_THRESHOLD;
        boolean condOK = !cond.topIsNotTomato && cond.topProbability >= condCutoff;

        if (!ripeOK && !condOK) {
            if (ripeNt != condNt) {
                return Result.retakeSingle(ripe, cond);
            }
            return rejectNeither(ripe, cond);
        }
        if (ripeOK && "rotten".equals(ripe.topKey)) {
            return acceptRotten(ripe, cond, condOK);
        }
        Verdict verdict = cond.topIsNotTomato ? verdictUnconfirmed() : verdict(cond);
        if (!ripeOK) {
            return acceptCondition(ripe, cond, verdict, false);
        }
        if (!condOK || !"CONFIDENT".equals(verdict.state)) {
            return acceptUncertain(ripe, cond, verdict);
        }
        return acceptCondition(ripe, cond, verdict, true);
    }

    /** Not-tomato is not a ripeness stage. */
    private static boolean isRipenessStage(Axis ripe) {
        return !ripe.topIsNotTomato && stageName(ripe.topKey) != null;
    }

    private static Result acceptUncertain(Axis ripe, Axis cond, Verdict verdict) {
        String stage = stageName(ripe.topKey);
        String title = stage + " Tomato · Condition Unconfirmed";
        String headline = verdict.phrase + " · " + stage;
        return Result.ok(
                title,
                "Condition Unconfirmed",
                headline,
                "UNCERTAIN",
                "Unknown",
                ripenessAdvice(ripe),
                "",
                rec("The condition could not be confirmed.",
                        "Retake a close, well-lit photo of the affected area.",
                        ripenessAdvice(ripe)),
                stage + " tomato detected",
                stage + " tomato detected. Condition could not be confirmed. Tap for details.",
                ripe,
                cond,
                verdict,
                true);
    }

    private static Result acceptRotten(Axis ripe, Axis cond, boolean condOK) {
        if (condOK && "anthracnose".equals(cond.topKey)) {
            Verdict verdict = verdict(cond);
            return Result.ok(
                    "Anthracnose · Rotten",
                    "Anthracnose (Colletotrichum spp.)",
                    "Anthracnose · Rotten",
                    "DISEASE",
                    "HIGH",
                    "Remove the fruit and sanitize tools and hands. Discard it.",
                    "",
                    rec("Remove the fruit from the plant and do not leave it in the plot.",
                            "Sanitize tools and hands after handling it.",
                            "Discard the fruit. A spray will not repair rot that is already there."),
                    "Possible Anthracnose (infectious)",
                    "Rotten fruit with anthracnose. Remove it and sanitize tools and hands.",
                    ripe,
                    cond,
                    verdict,
                    true);
        }

        if (condOK && ("blossom end rot".equals(cond.topKey) || "cracks".equals(cond.topKey))) {
            String name = diseaseName(cond.topKey);
            String headline = name + " · Rotten";
            Verdict verdict = verdict(cond);
            return Result.ok(
                    headline,
                    name,
                    headline,
                    "ROTTEN",
                    "HIGH",
                    "Decay is likely following " + name
                            + ". Discard the fruit, or use it after trimming, and verify.",
                    "",
                    rec("Remove the rotten fruit.",
                            "Decay is likely following " + name + ".",
                            "Discard it, or use it after trimming, and verify the flesh yourself."),
                    "Rotten fruit",
                    "Decay is likely following " + name
                            + ". Discard it, or use it after trimming, and verify.",
                    ripe,
                    cond,
                    verdict,
                    true);
        }

        return Result.ok(
                "Rotten Fruit",
                "Rotten Fruit",
                "Rotten Fruit",
                "ROTTEN",
                "HIGH",
                "Discard the fruit, or use it after trimming only if you verify the flesh yourself.",
                "",
                rec("Remove the rotten fruit.",
                        "Discard the fruit, or use it after trimming only if you verify the flesh yourself.",
                        "Check the remaining fruit."),
                "Rotten fruit",
                "Discard the fruit, or use it after trimming only if you verify the flesh yourself.",
                ripe,
                cond,
                suppressed(),
                true);
    }

    private static Result acceptCondition(Axis ripe, Axis cond, Verdict verdict, boolean ripenessConfirmed) {
        if (!"CONFIDENT".equals(verdict.state)) {
            return acceptUncertain(ripe, cond, verdict);
        }
        String key = cond.topKey;
        if ("anthracnose".equals(key)) {
            return condition(
                    ripe, cond, verdict, ripenessConfirmed,
                    "Anthracnose (Colletotrichum spp.)",
                    "Anthracnose",
                    "DISEASE",
                    "HIGH",
                    "Remove the fruit and sanitize tools and hands. Discard fruit you will not use.",
                    ripenessConfirmed ? unripeWarning(ripe, "anthracnose") : "",
                    rec("Remove the fruit from the plant and do not leave it in the plot.",
                            "Sanitize tools and hands after handling it.",
                            "Ask your agriculture office before any spray. Existing sunken lesions will not heal."),
                    "Possible Anthracnose (infectious)",
                    "Anthracnose was detected. Remove the fruit and sanitize tools and hands.");
        }
        if ("blossom end rot".equals(key)) {
            return disorder(ripe, cond, verdict, ripenessConfirmed, "Blossom End Rot", "MEDIUM",
                    "Remove the affected fruit and keep soil moisture even for the next fruit. "
                            + "Discard badly damaged fruit, or use after trimming, and verify.",
                    rec("This is a physiological disorder.",
                            "Remove the affected fruit and keep soil moisture even.",
                            "Discard badly damaged fruit, or use after trimming, and verify."));
        }
        if ("cracks".equals(key)) {
            return disorder(ripe, cond, verdict, ripenessConfirmed, "Fruit Cracking", "MEDIUM",
                    "Harvest cracked fruit promptly. Use after trimming, or discard fruit with soft exposed flesh, and verify.",
                    rec("Harvest cracked fruit promptly.",
                            "Use after trimming, or discard fruit with soft exposed flesh, and verify.",
                            "Keep soil moisture even so later fruit is less likely to split."));
        }
        if ("sun scald".equals(key)) {
            return disorder(ripe, cond, verdict, ripenessConfirmed, "Sun Scald", "LOW",
                    "Trim the pale patch, or discard the fruit if the flesh is damaged. Verify before use.",
                    rec("Trim the pale patch, or discard the fruit if the flesh is damaged. Verify before use.",
                            "Keep leaf cover so later fruit stays shaded.",
                            "No spray will repair a scalded fruit."));
        }
        if ("blotchy ripening".equals(key)) {
            return disorder(ripe, cond, verdict, ripenessConfirmed, "Blotchy Ripening", "LOW",
                    "Use the fruit soon, or discard fruit you will not use. Verify the flesh before use.",
                    rec("Use uneven fruit soon, or discard fruit you will not use.",
                            "Verify the flesh before use.",
                            "Keep watering even. This is a physiological disorder."));
        }
        if ("healthy".equals(key)) {
            if (!ripenessConfirmed) {
                return Result.ok(
                        "Healthy Tomato",
                        "Healthy Tomato",
                        "Healthy Tomato",
                        "HEALTHY",
                        "NONE",
                        "No treatment needed. Check ripeness yourself.",
                        "",
                        rec("No treatment is needed.",
                                "Check ripeness yourself.",
                                "Keep checking the plant."),
                        "Healthy Tomato",
                        "This fruit looks healthy. Check ripeness yourself.",
                        ripe,
                        cond,
                        verdict,
                        false);
            }
            boolean overripe = "overripe".equals(ripe.topKey);
            String usability = overripe
                    ? "Usable now, use soon."
                    : "No treatment needed. Harvest when the fruit reaches the color you want.";
            String severity = overripe ? "LOW" : "NONE";
            return Result.ok(
                    "Healthy Tomato",
                    "Healthy Tomato",
                    withRipeness("Healthy Tomato", ripe, true),
                    "HEALTHY",
                    severity,
                    usability,
                    "",
                    overripe
                            ? rec("Use this fruit soon.", "It is usable now.", "Keep checking the remaining fruit.")
                            : rec("No treatment is needed.",
                                    "Harvest when the fruit reaches the color you want.",
                                    "Keep checking the plant."),
                    "Healthy Tomato",
                    overripe ? "Healthy fruit. Usable now, use soon." : "This fruit looks healthy.",
                    ripe,
                    cond,
                    verdict,
                    true);
        }
        return acceptUncertain(ripe, cond, verdict);
    }

    private static Result rejectNeither(Axis ripe, Axis cond) {
        Verdict verdict = cond.topIsNotTomato ? verdictUnconfirmed() : verdict(cond);
        String reason = "Ripeness: " + readout(ripe, true)
                + "\nCondition: " + readout(cond, false)
                + "\nAt least 80% on either ripeness or condition is needed.";
        return Result.rejected("LOW_CONFIDENCE", "Not Confident Enough", reason, "NOT_ACCEPTED",
                verdict.state, verdict.conditionLine, ripe, cond);
    }

    private static Result disorder(Axis ripe, Axis cond, Verdict verdict, boolean ripenessConfirmed,
                                   String name, String severity, String usability, String[] recommendations) {
        String warning = ripenessConfirmed && "Blotchy Ripening".equals(name)
                ? unripeWarning(ripe, "blotchy ripening") : "";
        return Result.ok(
                name,
                name,
                withRipeness(name, ripe, ripenessConfirmed),
                "DISORDER",
                severity,
                usability,
                warning,
                recommendations,
                name + " detected (not contagious)",
                name + " was detected. It is a physiological disorder.",
                ripe,
                cond,
                verdict,
                ripenessConfirmed);
    }

    private static Result condition(Axis ripe, Axis cond, Verdict verdict, boolean ripenessConfirmed,
                                    String lookup, String shortName, String type, String severity,
                                    String usability, String warning, String[] recommendations,
                                    String notificationTitle, String notificationMessage) {
        return Result.ok(
                lookup,
                lookup,
                withRipeness(shortName, ripe, ripenessConfirmed),
                type,
                severity,
                usability,
                warning,
                recommendations,
                notificationTitle,
                notificationMessage,
                ripe,
                cond,
                verdict,
                ripenessConfirmed);
    }

    private static String unripeWarning(Axis ripe, String conditionKey) {
        if (!"unripe".equals(ripe.topKey) || ripe.topProbability < CONFIDENCE_THRESHOLD) {
            return "";
        }
        if ("anthracnose".equals(conditionKey)) {
            return "Atypical combination: unripe fruit with anthracnose. Verify the fruit in person.";
        }
        if ("blotchy ripening".equals(conditionKey)) {
            return "Atypical combination: unripe fruit with blotchy ripening. Verify the fruit in person.";
        }
        return "";
    }

    private static Disorder strongestDisorder(Axis cond) {
        Disorder best = null;
        best = prefer(best, cond, "blossom end rot", "Blossom End Rot");
        best = prefer(best, cond, "cracks", "Fruit Cracking");
        best = prefer(best, cond, "sun scald", "Sun Scald");
        best = prefer(best, cond, "blotchy ripening", "Blotchy Ripening");
        return best;
    }

    private static Disorder prefer(Disorder best, Axis cond, String key, String displayName) {
        float p = cond.probability(key);
        if (best == null || p > best.probability) {
            return new Disorder(displayName, p);
        }
        return best;
    }

    private static String withRipeness(String conditionText, Axis ripe, boolean ripenessConfirmed) {
        if (!ripenessConfirmed) return conditionText;
        String stage = stageName(ripe.topKey);
        if (stage == null || ripe.topIsNotTomato) return conditionText;
        return conditionText + " · " + stage;
    }

    private static String stageName(String key) {
        if ("ripe".equals(key)) return "Ripe";
        if ("unripe".equals(key)) return "Unripe";
        if ("overripe".equals(key)) return "Overripe";
        if ("rotten".equals(key)) return "Rotten";
        return null;
    }

    private static String ripenessAdvice(Axis ripe) {
        if ("unripe".equals(ripe.topKey)) return "Leave the fruit on the plant until it colors.";
        if ("overripe".equals(ripe.topKey)) return "Use the fruit soon if the flesh is sound, and verify.";
        if ("rotten".equals(ripe.topKey)) return "Discard the fruit, or use it after trimming only if you verify the flesh yourself.";
        return "Harvest when you are ready to use the fruit.";
    }

    /** DiseaseData key for a confident disorder. Cracks is "Fruit Cracking". */
    private static String diseaseName(String key) {
        if ("cracks".equals(key)) return "Fruit Cracking";
        if ("blossom end rot".equals(key)) return "Blossom End Rot";
        if ("blotchy ripening".equals(key)) return "Blotchy Ripening";
        if ("sun scald".equals(key)) return "Sun Scald";
        if ("anthracnose".equals(key)) return "Anthracnose";
        return friendly(key);
    }

    /** Short name used in "Possibly" and "Unsure between". Healthy stays "Healthy", not the title. */
    private static String friendly(String key) {
        if ("anthracnose".equals(key)) return "Anthracnose";
        if ("blossom end rot".equals(key)) return "Blossom End Rot";
        if ("blotchy ripening".equals(key)) return "Blotchy Ripening";
        if ("cracks".equals(key)) return "Cracks";
        if ("sun scald".equals(key)) return "Sun Scald";
        if ("healthy".equals(key)) return "Healthy";
        if ("nottomato".equals(key)) return "Not a Tomato";
        String stage = stageName(key);
        if (stage != null) return stage;
        return key == null ? "" : key;
    }

    private static String readout(Axis axis, boolean ripeness) {
        String name = ripeness ? ripenessReadout(axis) : friendly(axis.topKey);
        return name + " (" + percent(axis.topProbability) + ")";
    }

    private static String ripenessReadout(Axis axis) {
        String stage = stageName(axis.topKey);
        if (stage != null && !axis.topIsNotTomato) return stage;
        return shownLabel(axis.topLabel);
    }

    /**
     * Wording for a score under 80%. The margin never decides acceptance.
     * Lead under {@link #WORDING_MARGIN} is "Unsure between"; otherwise "Possibly".
     */
    private static String uncertainBody(String first, float firstP, String second, float secondP) {
        float lead = firstP - secondP;
        if (lead < WORDING_MARGIN) {
            return "Unsure between " + first + " (" + percent(firstP) + ") and "
                    + second + " (" + percent(secondP) + ")";
        }
        return "Possibly " + first + " (" + percent(firstP) + "), needs at least 80% to confirm";
    }

    private static String shortUncertain(String first, String second, float lead) {
        if (lead < WORDING_MARGIN) {
            return "Unsure between " + first + " and " + second;
        }
        return "Possibly " + first;
    }

    private static Verdict verdict(Axis cond) {
        String first = friendly(cond.topKey);
        String second = friendly(canonical(cond.secondLabel));
        float lead = cond.topProbability - cond.secondProbability;
        if (cond.topProbability >= CONFIDENCE_THRESHOLD) {
            String name = "healthy".equals(cond.topKey) ? "Healthy Tomato" : diseaseName(cond.topKey);
            return new Verdict("CONFIDENT", name,
                    "Condition: " + name + " (" + percent(cond.topProbability) + ")");
        }
        String state = lead < WORDING_MARGIN ? "UNCLEAR" : "NOT_CONFIDENT";
        return new Verdict(state, shortUncertain(first, second, lead),
                "Condition: " + uncertainBody(first, cond.topProbability, second, cond.secondProbability));
    }

    private static Verdict verdictUnconfirmed() {
        return new Verdict("UNCONFIRMED", "Condition Unconfirmed",
                "Condition: Unconfirmed. The condition model did not recognize the fruit.");
    }

    private static Verdict suppressed() {
        return new Verdict("SUPPRESSED", "", "");
    }

    private static String confirmedRipenessLine(Axis ripe) {
        String stage = stageName(ripe.topKey);
        if (stage == null || ripe.topIsNotTomato) {
            return "Ripeness: not confirmed (" + percent(ripe.topProbability) + ")";
        }
        return "Ripeness: " + stage + " (" + percent(ripe.topProbability) + ")";
    }

    private static String unconfirmedRipenessLine(Axis ripe) {
        if (ripe.topIsNotTomato || stageName(ripe.topKey) == null) {
            return "Ripeness: not confirmed (" + percent(ripe.topProbability) + ")";
        }
        String first = stageName(ripe.topKey);
        String second = friendly(canonical(ripe.secondLabel));
        return "Ripeness: " + uncertainBody(first, ripe.topProbability, second, ripe.secondProbability);
    }

    private static final class Verdict {
        final String state;
        final String phrase;
        final String conditionLine;

        Verdict(String state, String phrase, String conditionLine) {
            this.state = state;
            this.phrase = phrase;
            this.conditionLine = conditionLine;
        }
    }

    private static String percent(float probability) {
        return String.format(Locale.US, "%.0f%%", probability * 100f);
    }

    private static String[] rec(String a, String b, String c) {
        return new String[] { a, b, c };
    }

    /** One model's labels and probabilities. */
    static final class Axis {
        final String error;
        final String topLabel;
        final String topKey;
        final String secondLabel;
        final float topProbability;
        final float secondProbability;
        final boolean topIsNotTomato;
        final float notTomatoProbability;
        private final String[] keys;
        private final float[] probabilities;

        private Axis(String error) {
            this.error = error;
            this.topLabel = "";
            this.topKey = "";
            this.secondLabel = "";
            this.topProbability = 0f;
            this.secondProbability = 0f;
            this.topIsNotTomato = false;
            this.notTomatoProbability = 0f;
            this.keys = new String[0];
            this.probabilities = new float[0];
        }

        private Axis(String[] labels, float[] probabilities) {
            this.error = null;
            this.keys = new String[labels.length];
            this.probabilities = probabilities.clone();
            int first = 0;
            int second = probabilities.length > 1 ? 1 : 0;
            float notTomato = 0f;
            for (int i = 0; i < labels.length; i++) {
                keys[i] = canonical(labels[i]);
                if ("nottomato".equals(keys[i])) notTomato += probabilities[i];
                if (probabilities[i] > probabilities[first]) {
                    second = first;
                    first = i;
                } else if (i != first && probabilities[i] > probabilities[second]) {
                    second = i;
                }
            }
            this.topLabel = labels[first] == null ? "" : labels[first];
            this.topKey = keys[first];
            this.secondLabel = labels[second] == null ? "" : labels[second];
            this.topProbability = probabilities[first];
            this.secondProbability = probabilities[second];
            this.topIsNotTomato = "nottomato".equals(topKey);
            this.notTomatoProbability = notTomato;
        }

        static Axis of(String[] labels, float[] probabilities) {
            if (labels == null || probabilities == null || labels.length == 0
                    || labels.length != probabilities.length) {
                return new Axis("Model output size does not match the loaded labels.");
            }
            return new Axis(labels, probabilities);
        }

        /** Confidence only. The wording margin is not an acceptance check. */
        boolean passes(float minConfidence) {
            return !topIsNotTomato && topProbability >= minConfidence;
        }

        float probability(String key) {
            for (int i = 0; i < keys.length; i++) {
                if (key.equals(keys[i])) return probabilities[i];
            }
            return 0f;
        }
    }

    /** Raw class text stays in the model. This is only for sentences the user can read. */
    private static String shownLabel(String raw) {
        if ("nottomato".equals(canonical(raw))) return "Not a Tomato";
        String stage = stageName(canonical(raw));
        if (stage != null) return stage;
        return raw == null ? "" : raw;
    }

    static String canonical(String raw) {
        if (raw == null) return "";
        String spaced = raw.toLowerCase(Locale.ROOT)
                .replace('_', ' ')
                .replace('-', ' ')
                .replaceAll("\\s+", " ")
                .trim();
        String compact = spaced.replace(" ", "");
        // "nottomato", "non-tomato", and "non tomato" are the same rejection class.
        if ("nottomato".equals(compact) || "nontomato".equals(compact)) return "nottomato";
        return spaced;
    }

    private static final class Disorder {
        final String displayName;
        final String lookupKey;
        final float probability;

        Disorder(String displayName, float probability) {
            this.displayName = displayName;
            this.lookupKey = displayName;
            this.probability = probability;
        }
    }

    public static final class Result {
        public final boolean accepted;
        public final String status;
        public final String statusTitle;
        public final String rejectionReason;
        public final String title;
        public final String lookupKey;
        public final String headline;
        public final String conditionType;
        public final String severity;
        public final String usability;
        public final String warnings;
        public final String recommendation1;
        public final String recommendation2;
        public final String recommendation3;
        public final String notificationTitle;
        public final String notificationMessage;
        public final String ripeness;
        public final String ripenessConfidence;
        public final String conditionConfidence;
        public final String accuracy;
        /** Headline, condition line, ripeness line, usability, and warnings. The caller appends the disclaimer. */
        public final String description;
        public final String outcome;
        /** CONFIDENT, NOT_CONFIDENT, UNCLEAR, UNCONFIRMED, or SUPPRESSED. */
        public final String conditionVerdict;
        /** "Condition: ..." line stored in the description so history can rebuild the verdict. */
        public final String conditionLine;

        private Result(boolean accepted, String status, String statusTitle, String rejectionReason,
                       String title, String lookupKey, String headline, String conditionType,
                       String severity, String usability, String warnings,
                       String recommendation1, String recommendation2, String recommendation3,
                       String notificationTitle, String notificationMessage,
                       String ripeness, String ripenessConfidence, String conditionConfidence,
                       String accuracy, String description, String outcome,
                       String conditionVerdict, String conditionLine) {
            this.accepted = accepted;
            this.status = status;
            this.statusTitle = statusTitle;
            this.rejectionReason = rejectionReason;
            this.title = title;
            this.lookupKey = lookupKey;
            this.headline = headline;
            this.conditionType = conditionType;
            this.severity = severity;
            this.usability = usability;
            this.warnings = warnings;
            this.recommendation1 = recommendation1;
            this.recommendation2 = recommendation2;
            this.recommendation3 = recommendation3;
            this.notificationTitle = notificationTitle;
            this.notificationMessage = notificationMessage;
            this.ripeness = ripeness;
            this.ripenessConfidence = ripenessConfidence;
            this.conditionConfidence = conditionConfidence == null ? "" : conditionConfidence;
            this.accuracy = accuracy;
            this.description = description;
            this.outcome = outcome;
            this.conditionVerdict = conditionVerdict == null ? "" : conditionVerdict;
            this.conditionLine = conditionLine == null ? "" : conditionLine;
        }

        static Result failed(String reason) {
            return rejected("FAILED", "Scan Failed", reason, "FAILED", "", "", null, null);
        }

        static Result notTomato(Axis ripe, Axis cond) {
            return rejected("NOT_TOMATO", "Not a Tomato",
                    "No tomato fruit detected. Please frame a single tomato fruit.",
                    "NOT_TOMATO", "", "", ripe, cond);
        }

        static Result retakeSingle(Axis ripe, Axis cond) {
            Axis weak = ripe.topIsNotTomato ? cond : ripe;
            String reason = "Only one model sees a tomato ("
                    + friendly(weak.topKey) + " " + percent(weak.topProbability)
                    + "). At least 80% on a tomato class is needed to continue."
                    + ripenessNote(ripe);
            Verdict verdict = cond.topIsNotTomato ? verdictUnconfirmed() : verdict(cond);
            return rejected("RETAKE", "Retake Photo", reason, "RETAKE",
                    verdict.state, verdict.conditionLine, ripe, cond);
        }

        static Result ok(String title, String lookupKey, String headline, String conditionType,
                         String severity, String usability, String warnings, String[] recommendations,
                         String notificationTitle, String notificationMessage,
                         Axis ripe, Axis cond, Verdict verdict, boolean ripenessConfirmed) {
            String stage = stageName(ripe.topKey);
            String ripeness = ripenessConfirmed && stage != null && !ripe.topIsNotTomato ? stage : "";
            String ripenessConfidence = percent(ripe.topProbability);
            String conditionConfidence = percent(cond.topProbability);
            String accuracy = ripenessConfirmed ? ripenessConfidence : conditionConfidence;
            String ripenessLine = ripenessConfirmed
                    ? confirmedRipenessLine(ripe) : unconfirmedRipenessLine(ripe);
            StringBuilder description = new StringBuilder();
            description.append(headline);
            if (verdict.conditionLine != null && verdict.conditionLine.length() > 0) {
                description.append('\n').append(verdict.conditionLine);
            }
            description.append('\n').append(ripenessLine);
            if (usability != null && usability.length() > 0) {
                description.append('\n').append(usability);
            }
            if (warnings != null && warnings.length() > 0) {
                description.append('\n').append(warnings);
            }
            return new Result(true, "ACCEPTED", "Result Confirmed", "",
                    title, lookupKey, headline, conditionType, severity, usability,
                    warnings == null ? "" : warnings,
                    recommendations[0], recommendations[1], recommendations[2],
                    notificationTitle, notificationMessage,
                    ripeness, ripenessConfidence, conditionConfidence, accuracy,
                    description.toString(), "ACCEPTED",
                    verdict.state, verdict.conditionLine);
        }

        private static Result rejected(String status, String statusTitle, String reason, String outcome,
                                       String conditionVerdict, String conditionLine,
                                       Axis ripe, Axis cond) {
            String ripenessConfidence = ripe == null ? "" : percent(ripe.topProbability);
            String conditionConfidence = cond == null ? "" : percent(cond.topProbability);
            return new Result(false, status, statusTitle, reason,
                    "", "", "", "", "", "", "",
                    "", "", "", "", "",
                    "", ripenessConfidence, conditionConfidence, "",
                    "", outcome, conditionVerdict, conditionLine);
        }

        private static String ripenessNote(Axis ripe) {
            return " Ripeness result: " + ripenessPhrase(ripe) + ".";
        }

        private static String ripenessPhrase(Axis ripe) {
            String stage = stageName(ripe.topKey);
            if (stage == null || ripe.topIsNotTomato) {
                return shownLabel(ripe.topLabel) + " (" + percent(ripe.topProbability) + ")";
            }
            return stage + " (" + percent(ripe.topProbability) + ")";
        }
    }
}
