package com.android.tomatoapp.detection.data;

import android.text.TextUtils;

import com.android.tomatoapp.common.models.DiseaseData;
import com.android.tomatoapp.detection.DetectionThresholds;
import com.android.tomatoapp.detection.utils.ScanResultReader;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Builds Daily Task follow-ups from a linked scan result.
 * Callers should ask the user before saving; below
 * {@link #MIN_TASK_CONFIDENCE_PERCENT}% detection score should confirm again.
 */
public final class DetectionActionGenerator {

    /**
     * A detection score at or above this can add tasks after a single Yes; below it needs an
     * extra "are you sure?". The value lives in {@link DetectionThresholds}.
     */
    public static final float MIN_TASK_CONFIDENCE_PERCENT = DetectionThresholds.TASK_SURE_BELOW_PERCENT;

    private DetectionActionGenerator() {}

    /** Parses values like {@code "91.2%"} or {@code "91"}. Missing/invalid → 0. */
    public static float parseConfidencePercent(String accuracy) {
        if (TextUtils.isEmpty(accuracy)) return 0f;
        try {
            return Float.parseFloat(accuracy.replace("%", "").trim());
        } catch (NumberFormatException e) {
            return 0f;
        }
    }

    public static boolean isHighConfidence(String accuracy) {
        return parseConfidencePercent(accuracy) >= MIN_TASK_CONFIDENCE_PERCENT;
    }

    public static List<DetectionActionEntity> build(String userId,
                                                    String programId,
                                                    String detectionId,
                                                    String diseaseTitle,
                                                    String recommendation1,
                                                    String recommendation2,
                                                    String recommendation3,
                                                    String cure,
                                                    String prevention,
                                                    String scanDateYmd) {
        List<DetectionActionEntity> out = new ArrayList<>();
        if (TextUtils.isEmpty(userId) || TextUtils.isEmpty(programId) || TextUtils.isEmpty(scanDateYmd)) {
            return out;
        }
        if (isNonActionableTitle(diseaseTitle)) {
            return out;
        }

        // Lady beetle: only Likely Pest creates follow-ups. Unconfirmed / Beneficial = none.
        if (ScanResultReader.isLadyBeetle(diseaseTitle)) {
            String state = ScanResultReader.ladyState(diseaseTitle);
            if (!ScanResultReader.LADY_PEST.equals(state)) {
                return out;
            }
            return buildLadyPestActions(userId, programId, detectionId, diseaseTitle,
                    cure, prevention, scanDateYmd);
        }

        String label = TextUtils.isEmpty(diseaseTitle) ? "Scan finding" : diseaseTitle.trim();
        String detectionKey = sanitizeDetectionId(detectionId);
        long now = System.currentTimeMillis();
        boolean healthy = isHealthy(label);
        boolean physiological = isPhysiological(label);

        // Healthy scans: no treatment / cultural / recheck follow-ups in Daily Tasks.
        if (healthy) {
            return out;
        }

        List<String> steps = new ArrayList<>();
        addStep(steps, recommendation1);
        addStep(steps, recommendation2);
        addStep(steps, recommendation3);
        if (steps.isEmpty()) {
            steps.addAll(stepsFromText(cure, 3));
        }
        if (steps.size() < 2) {
            for (String preventionStep : stepsFromText(prevention, 3)) {
                if (steps.size() >= 3) break;
                addStep(steps, preventionStep);
            }
        }
        // Ensure at least one named pesticide/fungicide line reaches Daily Tasks when present.
        if (!physiological) {
            mergeChemicalProductSteps(steps, cure, 3);
        }
        if (steps.isEmpty()) {
            if (physiological) {
                steps.add("Apply cultural corrections for this disorder and recheck fruit/plant condition.");
            } else {
                steps.add("Review treatment guidance and apply an appropriate response for " + label + ".");
            }
        }

        int recheckDays = recheckIntervalDays(label, false, physiological);
        String howToBlock = extractHowToBlock(cure);
        String preventionSummary = firstLines(prevention, 3);

        int order = 0;
        for (String step : steps) {
            if (order >= 3) break;
            String kind = physiological ? "cultural" : "treatment";
            String title = buildActionTitle(label, step, kind, order);
            String details = buildActionDetails(
                    label, kind, step, howToBlock, preventionSummary, recheckDays, scanDateYmd);
            out.add(new DetectionActionEntity(
                    UUID.randomUUID().toString(),
                    userId,
                    programId,
                    detectionKey,
                    label,
                    title,
                    details,
                    scanDateYmd,
                    "pending",
                    kind,
                    order++,
                    now,
                    now
            ));
        }

        // Recheck is created now but hidden (empty dueDate) until treatment/cultural
        // actions are completed; LocalDataManager then sets dueDate = completeDay + interval.
        String recheckTitle = "Rescan after treatment: " + label;
        String recheckDetails = buildRecheckDetails(label, false, recheckDays, null, scanDateYmd);
        out.add(new DetectionActionEntity(
                UUID.randomUUID().toString(),
                userId,
                programId,
                detectionKey,
                label,
                recheckTitle,
                recheckDetails,
                "", // not due yet — scheduled after treatment completion
                "awaiting_treatment",
                "recheck",
                order,
                now,
                now
        ));
        return out;
    }

    /** Hand-picking / monitoring cultural steps + normal recheck for Likely Pest Epilachna. */
    private static List<DetectionActionEntity> buildLadyPestActions(String userId,
                                                                    String programId,
                                                                    String detectionId,
                                                                    String diseaseTitle,
                                                                    String cure,
                                                                    String prevention,
                                                                    String scanDateYmd) {
        List<DetectionActionEntity> out = new ArrayList<>();
        String label = TextUtils.isEmpty(diseaseTitle) ? ScanResultReader.LADY_PEST : diseaseTitle.trim();
        String detectionKey = sanitizeDetectionId(detectionId);
        long now = System.currentTimeMillis();

        List<String> steps = stepsFromText(cure, 3);
        if (steps.isEmpty()) {
            steps.add("Hand-pick adults, larvae and egg clusters early in the morning.");
            steps.add("Monitor the same plants for new chewing damage over the next few days.");
        }

        int recheckDays = recheckIntervalDays(label, false, true);
        String howToBlock = extractHowToBlock(cure);
        String preventionSummary = firstLines(prevention, 3);

        int order = 0;
        for (String step : steps) {
            if (order >= 3) break;
            String kind = "cultural";
            String title = buildActionTitle(label, step, kind, order);
            String details = buildActionDetails(
                    label, kind, step, howToBlock, preventionSummary, recheckDays, scanDateYmd);
            out.add(new DetectionActionEntity(
                    UUID.randomUUID().toString(),
                    userId,
                    programId,
                    detectionKey,
                    label,
                    title,
                    details,
                    scanDateYmd,
                    "pending",
                    kind,
                    order++,
                    now,
                    now
            ));
        }

        String recheckTitle = "Rescan after treatment: " + label;
        String recheckDetails = buildRecheckDetails(label, false, recheckDays, null, scanDateYmd);
        out.add(new DetectionActionEntity(
                UUID.randomUUID().toString(),
                userId,
                programId,
                detectionKey,
                label,
                recheckTitle,
                recheckDetails,
                "",
                "awaiting_treatment",
                "recheck",
                order,
                now,
                now
        ));
        return out;
    }

    /** Days after treatment completion before the follow-up scan is due (clamped 3–7). */
    public static int intervalForDiseaseLabel(String label) {
        boolean healthy = isHealthy(label != null ? label : "");
        boolean physiological = isPhysiological(label != null ? label : "");
        // Lady beetle pest follow-ups use the cultural interval band.
        if (ScanResultReader.isLadyBeetle(label)
                && ScanResultReader.LADY_PEST.equals(ScanResultReader.ladyState(label))) {
            physiological = true;
        }
        return recheckIntervalDays(label != null ? label : "", healthy, physiological);
    }

    public static String datePlusDays(String ymd, int days) {
        return plusDays(ymd, days);
    }

    public static String rebuildRecheckDetails(String label,
                                              String scanDateYmd,
                                              String recheckDateYmd,
                                              int recheckDays) {
        boolean healthy = isHealthy(label != null ? label : "");
        return buildRecheckDetails(
                label != null ? label : "Scan finding",
                healthy,
                recheckDays,
                recheckDateYmd,
                scanDateYmd);
    }

    /** Same sanitization used when actions are stored — needed for delete/lookup by detectionId. */
    public static String toDetectionKey(String detectionId) {
        return sanitizeDetectionId(detectionId);
    }

    /** Convenience builder that pulls fields from the CameraInterface result map. */
    public static List<DetectionActionEntity> buildFromDetectionResults(String userId,
                                                                        String programId,
                                                                        String detectionId,
                                                                        Map<String, String> results,
                                                                        String scanDateYmd) {
        if (results == null) return new ArrayList<>();
        String r1 = results.get("recommendation1");
        String r2 = results.get("recommendation2");
        String r3 = results.get("recommendation3");
        String cure = results.get("cure");
        String prevention = results.get("prevention");
        // Leaf/pest paths often omit recommendation1..3 — synthesize from cure/prevention.
        if (TextUtils.isEmpty(r1) && TextUtils.isEmpty(r2) && TextUtils.isEmpty(r3)) {
            List<String> synthesized = stepsFromText(cure, 3);
            if (synthesized.isEmpty()) {
                synthesized = stepsFromText(prevention, 3);
            }
            if (synthesized.size() > 0) r1 = synthesized.get(0);
            if (synthesized.size() > 1) r2 = synthesized.get(1);
            if (synthesized.size() > 2) r3 = synthesized.get(2);
        }
        return build(
                userId,
                programId,
                detectionId,
                results.get("title"),
                r1,
                r2,
                r3,
                cure,
                prevention,
                scanDateYmd
        );
    }

    private static String buildActionTitle(String label, String step, String kind, int order) {
        String prefix = "cultural".equals(kind) ? "Care" : "Treat";
        // Keep list titles short so Daily Task cards stay even height; full step text is in details.
        if (order == 0) {
            return prefix + ": " + shorten(label, 40);
        }
        return prefix + " step " + (order + 1);
    }

    private static String buildActionDetails(String label,
                                             String kind,
                                             String step,
                                             String howTo,
                                             String prevention,
                                             int recheckDays,
                                             String scanDate) {
        StringBuilder sb = new StringBuilder();
        sb.append("Detected: ").append(label).append('\n');
        sb.append("Scan date: ").append(scanDate != null ? scanDate : "—").append('\n');
        sb.append("Type: ").append("cultural".equals(kind) ? "Cultural / preventive action" : "Treatment action").append('\n');
        sb.append('\n');
        sb.append("What to do:\n").append(step).append('\n');
        if (!TextUtils.isEmpty(howTo)) {
            sb.append('\n').append("How to apply / field steps:\n").append(howTo).append('\n');
        }
        if (!TextUtils.isEmpty(prevention)) {
            sb.append('\n').append("Prevention / cultural tips:\n").append(prevention).append('\n');
        }
        sb.append('\n').append("Follow-up scan: after you complete treatment/care tasks, a recheck task will appear about ")
                .append(recheckDays)
                .append(" days later (within 3–7 days). Confirm chemical timing on the product label.\n");
        sb.append('\n').append(DiseaseData.TREATMENT_DISCLAIMER);
        return sb.toString().trim();
    }

    private static String buildRecheckDetails(String label,
                                              boolean healthy,
                                              int recheckDays,
                                              String recheckDate,
                                              String scanDate) {
        StringBuilder sb = new StringBuilder();
        sb.append("Detected: ").append(label).append('\n');
        sb.append("Original scan date: ").append(scanDate != null ? scanDate : "—").append('\n');
        if (!TextUtils.isEmpty(recheckDate)) {
            sb.append("Recheck due: ").append(recheckDate)
                    .append(" (~").append(recheckDays).append(" days after treatment completed).\n\n");
        } else {
            sb.append("Recheck timing: about ").append(recheckDays)
                    .append(" days after treatment/care tasks are completed (3–7 day window).\n\n");
        }
        if (healthy) {
            sb.append("What to do:\n");
            sb.append("1) Inspect the same plants or bed again.\n");
            sb.append("2) Capture a new scan if leaves/fruit look different.\n");
            sb.append("3) Continue routine monitoring if still healthy.\n");
        } else {
            sb.append("What to do:\n");
            sb.append("1) Confirm treatment or cultural steps from the earlier scan tasks were done.\n");
            sb.append("2) Scan the same area again to check progress.\n");
            sb.append("3) If symptoms persist or worsen, consult your municipal agriculturist / DA office.\n");
            sb.append("\nInterval is a decision-support default; for chemicals, follow the product label PHI and spray interval.\n");
        }
        sb.append('\n').append(DiseaseData.TREATMENT_DISCLAIMER);
        return sb.toString().trim();
    }

    private static String extractHowToBlock(String cure) {
        if (TextUtils.isEmpty(cure)) return "";
        String[] lines = cure.split("[\\n\\r]+");
        StringBuilder block = new StringBuilder();
        boolean inHowTo = false;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            String lower = line.toLowerCase(Locale.US);
            if (lower.startsWith("how to apply") || lower.startsWith("what to do")) {
                inHowTo = true;
                continue;
            }
            if (inHowTo && (lower.startsWith("chemical options") || lower.startsWith("organic"))) {
                break;
            }
            if (inHowTo) {
                String cleaned = cleanStep(line);
                if (cleaned.length() >= 8) {
                    if (block.length() > 0) block.append('\n');
                    block.append("• ").append(cleaned);
                }
            }
        }
        if (block.length() > 0) return block.toString();
        // Fallback: numbered / bullet lines from cure that look instructional.
        for (String raw : lines) {
            String line = raw.trim();
            if (line.matches("^\\d+[).\\-:].*") || line.startsWith("•") || line.startsWith("-")) {
                String cleaned = cleanStep(line);
                if (cleaned.length() < 12) continue;
                String lower = cleaned.toLowerCase(Locale.US);
                if (lower.startsWith("chemical options")) continue;
                if (block.length() > 0) block.append('\n');
                block.append("• ").append(cleaned);
                if (block.length() > 400) break;
            }
        }
        return block.toString();
    }

    private static String firstLines(String text, int max) {
        if (TextUtils.isEmpty(text)) return "";
        List<String> lines = stepsFromText(text, max);
        if (lines.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            if (sb.length() > 0) sb.append('\n');
            sb.append("• ").append(line);
        }
        return sb.toString();
    }

    private static String sanitizeDetectionId(String detectionId) {
        if (TextUtils.isEmpty(detectionId)) {
            return UUID.randomUUID().toString();
        }
        String compact = detectionId.replaceAll("[^A-Za-z0-9_-]", "_");
        if (compact.length() > 120) {
            compact = compact.substring(compact.length() - 120);
        }
        return compact;
    }

    private static boolean isNonActionableTitle(String title) {
        if (title == null) return true;
        // LADY_PEST must still generate cultural follow-ups.
        if (ScanResultReader.isLadyBeetle(title)
                && ScanResultReader.LADY_PEST.equals(ScanResultReader.ladyState(title))) {
            return false;
        }
        String t = title.toLowerCase(Locale.US);
        return t.contains("image error")
                || t.contains("model error")
                || t.contains("model loading")
                || t.contains("model configuration")
                || t.contains("inference error")
                || t.contains("scan failed")
                || t.contains("failed")
                || t.contains("not a tomato")
                || t.contains("poor image")
                || t.contains("condition unconfirmed");
    }

    private static boolean isHealthy(String label) {
        String t = label.toLowerCase(Locale.US);
        return t.contains("healthy");
    }

    private static boolean isPhysiological(String label) {
        String t = label.toLowerCase(Locale.US);
        return t.contains("blossom end rot")
                || t.contains("sun scald")
                || t.contains("crack")
                || t.contains("blotchy");
    }

    private static int recheckIntervalDays(String label, boolean healthy, boolean physiological) {
        int days;
        if (healthy || physiological) {
            days = 7;
        } else {
            String t = label.toLowerCase(Locale.US);
            if (t.contains("worm") || t.contains("caterpillar") || t.contains("borer")
                    || t.contains("aphid") || t.contains("whitefl") || t.contains("flea")
                    || t.contains("miner") || t.contains("melon")) {
                days = 5;
            } else if (t.contains("late blight") || t.contains("early blight")
                    || t.contains("septoria")
                    || t.contains("leaf mold") || t.contains("anthracnose")
                    || t.contains("bacterial")) {
                days = 7;
            } else if (t.contains("virus") || t.contains("curl")) {
                days = 7;
            } else {
                days = 7;
            }
        }
        // Hard band requested for follow-up after treatment: 3–7 days.
        if (days < 3) days = 3;
        if (days > 7) days = 7;
        return days;
    }

    private static void addStep(List<String> steps, String raw) {
        if (TextUtils.isEmpty(raw)) return;
        String cleaned = cleanStep(raw);
        if (cleaned.isEmpty()) return;
        for (String existing : steps) {
            if (existing.equalsIgnoreCase(cleaned)) return;
        }
        steps.add(cleaned);
    }

    private static List<String> stepsFromText(String text, int max) {
        List<String> steps = new ArrayList<>();
        if (TextUtils.isEmpty(text)) return steps;
        String[] parts = text.split("[\\n\\r]+");
        for (String part : parts) {
            if (steps.size() >= max) break;
            String line = cleanStep(part);
            if (line.isEmpty()) continue;
            String lower = line.toLowerCase(Locale.US);
            if (lower.startsWith("chemical options")) continue;
            if (lower.startsWith("how to apply")) continue;
            if (lower.equals("what to do:") || lower.equals("what to do")) continue;
            if (lower.startsWith("organic options")) continue;
            if (lower.startsWith("this is general guidance")) continue;
            if (line.length() < 12) continue;
            addStep(steps, line);
        }
        if (steps.isEmpty()) {
            String[] sentences = text.split("(?<=\\.)\\s+");
            for (String sentence : sentences) {
                if (steps.size() >= max) break;
                String line = cleanStep(sentence);
                if (line.length() < 20) continue;
                String lower = line.toLowerCase(Locale.US);
                if (lower.startsWith("chemical options") || lower.startsWith("how to apply")) continue;
                addStep(steps, line);
            }
        }
        return steps;
    }

    /**
     * Pulls named product lines (Amistar, Ridomil, Proclaim, etc.) from cure text into
     * the Daily Task step list so linked work-program tasks recommend applicable pesticides.
     */
    private static void mergeChemicalProductSteps(List<String> steps, String cure, int max) {
        if (steps == null || TextUtils.isEmpty(cure) || max <= 0) return;
        boolean alreadyHasProduct = false;
        for (String existing : steps) {
            if (looksLikeChemicalProductStep(existing)) {
                alreadyHasProduct = true;
                break;
            }
        }
        if (alreadyHasProduct) return;

        List<String> chemicals = extractChemicalProductSteps(cure, 2);
        for (String chemical : chemicals) {
            if (steps.size() >= max) {
                // Replace the last non-product step so a product recommendation still appears.
                for (int i = steps.size() - 1; i >= 0; i--) {
                    if (!looksLikeChemicalProductStep(steps.get(i))) {
                        steps.set(i, chemical);
                        return;
                    }
                }
                return;
            }
            addStep(steps, chemical);
        }
    }

    private static List<String> extractChemicalProductSteps(String text, int max) {
        List<String> out = new ArrayList<>();
        if (TextUtils.isEmpty(text) || max <= 0) return out;
        String[] parts = text.split("[\\n\\r]+");
        boolean inChemicalBlock = false;
        for (String part : parts) {
            if (out.size() >= max) break;
            String raw = part == null ? "" : part.trim();
            if (raw.isEmpty()) continue;
            String lower = raw.toLowerCase(Locale.US);
            if (lower.startsWith("chemical options")) {
                inChemicalBlock = true;
                continue;
            }
            if (inChemicalBlock && (lower.startsWith("how to apply") || lower.startsWith("what to do")
                    || lower.startsWith("organic") || lower.startsWith("important"))) {
                inChemicalBlock = false;
            }
            String cleaned = cleanStep(raw);
            if (cleaned.length() < 12) continue;
            if (inChemicalBlock || looksLikeChemicalProductStep(cleaned)) {
                // Skip "do not use X" negatives as primary task titles.
                String cleanedLower = cleaned.toLowerCase(Locale.US);
                if (cleanedLower.startsWith("do not ") || cleanedLower.startsWith("never ")) continue;
                addStep(out, cleaned);
            }
        }
        return out;
    }

    private static boolean looksLikeChemicalProductStep(String step) {
        if (TextUtils.isEmpty(step)) return false;
        String t = step.toLowerCase(Locale.US);
        return t.contains("amistar")
                || t.contains("score 250")
                || t.contains("ridomil")
                || t.contains("proclaim")
                || t.contains("match 050")
                || t.contains("agrimek")
                || t.contains("chlorothalonil")
                || t.contains("mancozeb")
                || t.contains("copper hydroxide")
                || t.contains("copper oxychloride")
                || t.contains("imidacloprid")
                || t.contains("thiamethoxam")
                || t.contains("emamectin")
                || t.contains("lufenuron")
                || t.contains("abamectin")
                || t.contains("azoxystrobin")
                || t.contains("difenoconazole")
                || t.contains("metalaxyl");
    }

    private static String cleanStep(String raw) {
        if (raw == null) return "";
        String line = raw.trim();
        if (line.isEmpty()) return "";
        if (line.matches("^\\d+[).\\-:].*")) {
            line = line.replaceFirst("^\\d+[).\\-:]+\\s*", "");
        }
        if (line.startsWith("•") || line.startsWith("-") || line.startsWith("*")) {
            line = line.substring(1).trim();
        }
        return line.trim();
    }

    private static String shorten(String text, int max) {
        if (text == null) return "";
        String t = text.trim();
        if (t.length() <= max) return t;
        return t.substring(0, Math.max(0, max - 1)).trim() + "…";
    }

    private static String plusDays(String ymd, int days) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            Date base = sdf.parse(ymd);
            if (base == null) return null;
            long ms = base.getTime() + days * 24L * 60L * 60L * 1000L;
            return sdf.format(new Date(ms));
        } catch (Exception e) {
            return null;
        }
    }
}
