package com.android.tomatoapp.notifications;

import android.content.Context;
import android.content.Intent;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.tomatoapp.common.utils.AppClock;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.android.tomatoapp.core.ui.MainActivity;
import com.android.tomatoapp.detection.data.DetectionHistoryManager;
import com.android.tomatoapp.detection.ui.DetectionResults;
import com.android.tomatoapp.financial.ui.DailyExpensesActivity;
import com.android.tomatoapp.monitoring.ui.PlantMonitoringActivity;
import com.android.tomatoapp.task.ui.DailyTask;
import com.android.tomatoapp.workprogram.data.WorkProgramEntity;
import com.android.tomatoapp.workprogram.ui.WorkProgramSelection;
import com.android.tomatoapp.workprogram.ui.Workprogram;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.json.JSONObject;

import java.util.List;
import java.util.Map;

/**
 * Builds intents and in-app payloads so notification taps open real screens
 * with the extras those activities expect.
 */
public final class NotificationNavigation {

    public static final String TYPE_DETECTION = "detection";
    public static final String TYPE_WORK_PROGRAM = "work_program";
    public static final String TYPE_EXPENSE = "expense";
    public static final String TYPE_MONITORING = "monitoring";
    public static final String TYPE_GENERAL = "general";

    private NotificationNavigation() {
    }

    @Nullable
    public static WorkProgramEntity resolvePreferredProgram(@NonNull Context context) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return null;
        try {
            List<WorkProgramEntity> programs =
                    LocalDataManager.getInstance(context).getWorkProgramsFromLocal(user.getUid());
            if (programs == null || programs.isEmpty()) return null;
            WorkProgramEntity best = programs.get(0);
            for (WorkProgramEntity program : programs) {
                if (program == null || program.id == null) continue;
                if (best == null || program.lastUpdated > best.lastUpdated) {
                    best = program;
                }
            }
            return best;
        } catch (Exception e) {
            return null;
        }
    }

    @NonNull
    public static Intent forDailyTasks(@NonNull Context context, @Nullable WorkProgramEntity program) {
        if (program == null) {
            return new Intent(context, WorkProgramSelection.class);
        }
        Intent intent = new Intent(context, DailyTask.class);
        putProgramExtras(intent, program, AppClock.today(context).toString());
        return intent;
    }

    @NonNull
    public static Intent forWorkProgram(@NonNull Context context, @Nullable WorkProgramEntity program) {
        if (program == null) {
            return new Intent(context, WorkProgramSelection.class);
        }
        Intent intent = new Intent(context, Workprogram.class);
        intent.putExtra("programId", program.id);
        intent.putExtra("cultivar", program.cultivarName);
        intent.putExtra("startDate", program.startingDate);
        return intent;
    }

    @NonNull
    public static Intent forExpenses(@NonNull Context context, @Nullable WorkProgramEntity program) {
        if (program == null) {
            return new Intent(context, WorkProgramSelection.class);
        }
        Intent intent = new Intent(context, DailyExpensesActivity.class);
        putProgramExtras(intent, program, AppClock.today(context).toString());
        return intent;
    }

    @NonNull
    public static Intent forMonitoring(@NonNull Context context,
                                       @Nullable String programId,
                                       @Nullable String cultivar,
                                       int phase) {
        WorkProgramEntity program = null;
        if (!TextUtils.isEmpty(programId)) {
            try {
                program = LocalDataManager.getInstance(context).getWorkProgramById(programId);
            } catch (Exception ignored) {
            }
        }
        if (program == null) program = resolvePreferredProgram(context);
        if (program == null) {
            return new Intent(context, WorkProgramSelection.class);
        }
        Intent intent = new Intent(context, PlantMonitoringActivity.class);
        intent.putExtra(PlantMonitoringActivity.EXTRA_PROGRAM_ID, program.id);
        intent.putExtra(PlantMonitoringActivity.EXTRA_CULTIVAR,
                !TextUtils.isEmpty(cultivar) ? cultivar : program.cultivarName);
        intent.putExtra(PlantMonitoringActivity.EXTRA_PHASE, phase > 0 ? phase : 1);
        return intent;
    }

    @NonNull
    public static Intent forDetection(@NonNull Context context,
                                      @Nullable String imageUri,
                                      @Nullable Map<String, String> detectionResults,
                                      @Nullable String cultivar,
                                      int phase) {
        Intent intent = new Intent(context, DetectionResults.class);
        if (!TextUtils.isEmpty(imageUri)) {
            intent.putExtra("imageUri", imageUri);
        }
        if (detectionResults != null) {
            for (Map.Entry<String, String> entry : detectionResults.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    intent.putExtra(entry.getKey(), entry.getValue());
                }
            }
        }
        if (!TextUtils.isEmpty(cultivar)) {
            intent.putExtra("detectionCultivar", cultivar);
        }
        if (phase > 0) {
            intent.putExtra("detectionPhase", phase);
        }
        hydrateDetectionFromHistory(context, intent);
        return intent;
    }

    /** Fills missing DetectionResults extras from local history by imageUri. */
    public static void hydrateDetectionFromHistory(@NonNull Context context, @NonNull Intent intent) {
        String imageUri = intent.getStringExtra("imageUri");
        if (TextUtils.isEmpty(imageUri)) return;
        try {
            for (JSONObject entry : DetectionHistoryManager.getHistory(context)) {
                if (!imageUri.equals(entry.optString("imageUri", null))) continue;
                putIfMissing(intent, "title", entry.optString("disease", null));
                putIfMissing(intent, "accuracy", entry.optString("accuracy", null));
                putIfMissing(intent, "description", entry.optString("description", null));
                putIfMissing(intent, "symptoms", entry.optString("symptoms", null));
                putIfMissing(intent, "cause", entry.optString("cause", null));
                putIfMissing(intent, "cure", entry.optString("cure", null));
                putIfMissing(intent, "prevention", entry.optString("prevention", null));
                putIfMissing(intent, "pestTitle", entry.optString("pestTitle", null));
                putIfMissing(intent, "pestDescription", entry.optString("pestDescription", null));
                putIfMissing(intent, "topPredictions", entry.optString("topPredictions", null));
                putIfMissing(intent, "confidenceWarning", entry.optString("confidenceWarning", null));
                putIfMissing(intent, "boxes", entry.optString("boxes", null));
                if (TextUtils.isEmpty(intent.getStringExtra("detectionCultivar"))) {
                    putIfMissing(intent, "detectionCultivar", entry.optString("cultivar", null));
                }
                if (intent.getIntExtra("detectionPhase", 0) <= 0) {
                    int phase = entry.optInt("phase", 0);
                    if (phase > 0) intent.putExtra("detectionPhase", phase);
                }
                break;
            }
        } catch (Exception ignored) {
        }
    }

    public static void putProgramExtras(@NonNull Intent intent,
                                        @NonNull WorkProgramEntity program,
                                        @Nullable String dateYmd) {
        intent.putExtra("programId", program.id);
        intent.putExtra("cultivar", program.cultivarName);
        intent.putExtra("programStartDate", program.startingDate);
        intent.putExtra("startDate", program.startingDate);
        intent.putExtra("date", dateYmd != null ? dateYmd : program.startingDate);
        intent.putExtra("seedsConfirmedDate", program.seedsConfirmedDate);
        intent.putExtra("sowingDate", program.sowingDate);
        intent.putExtra("transplantDate", program.transplantDate);
        intent.putExtra("stopDate", program.stopDate);
        intent.putExtra("phase3Date", program.phase3Date);
        intent.putExtra("phase4Date", program.phase4Date);
        intent.putExtra("phase5Date", program.phase5Date);
        intent.putExtra("placementDate", program.placementDate);
        intent.putExtra("intakeStartPhase", program.intakeStartPhase);
        intent.putExtra("farmAreaHectares", program.areaSize > 0 ? program.areaSize : 1.0);
    }

    @NonNull
    public static JSONObject detectionExtraData(@Nullable String imageUri,
                                                @Nullable String programId,
                                                @Nullable String diseaseName,
                                                @Nullable String cultivar,
                                                int phase,
                                                @Nullable Map<String, String> results) {
        JSONObject json = new JSONObject();
        try {
            if (!TextUtils.isEmpty(imageUri)) json.put("imageUri", imageUri);
            if (!TextUtils.isEmpty(programId)) json.put("programId", programId);
            if (!TextUtils.isEmpty(diseaseName)) {
                json.put("title", diseaseName);
                json.put("disease", diseaseName);
            }
            if (!TextUtils.isEmpty(cultivar)) json.put("detectionCultivar", cultivar);
            if (phase > 0) json.put("detectionPhase", String.valueOf(phase));
            if (results != null) {
                copyResult(json, results, "accuracy");
                copyResult(json, results, "description");
                copyResult(json, results, "symptoms");
                copyResult(json, results, "cause");
                copyResult(json, results, "cure");
                copyResult(json, results, "prevention");
                copyResult(json, results, "topPredictions");
                copyResult(json, results, "confidenceWarning");
                copyResult(json, results, "headline");
            }
        } catch (Exception ignored) {
        }
        return json;
    }

    @NonNull
    public static JSONObject programExtraData(@Nullable WorkProgramEntity program,
                                              @Nullable String dateYmd) {
        JSONObject json = new JSONObject();
        if (program == null) return json;
        try {
            json.put("programId", nullToEmpty(program.id));
            json.put("cultivar", nullToEmpty(program.cultivarName));
            json.put("programStartDate", nullToEmpty(program.startingDate));
            json.put("startDate", nullToEmpty(program.startingDate));
            json.put("date", dateYmd != null ? dateYmd : nullToEmpty(program.startingDate));
            json.put("seedsConfirmedDate", nullToEmpty(program.seedsConfirmedDate));
            json.put("sowingDate", nullToEmpty(program.sowingDate));
            json.put("transplantDate", nullToEmpty(program.transplantDate));
            json.put("stopDate", nullToEmpty(program.stopDate));
            json.put("phase3Date", nullToEmpty(program.phase3Date));
            json.put("phase4Date", nullToEmpty(program.phase4Date));
            json.put("phase5Date", nullToEmpty(program.phase5Date));
            json.put("placementDate", nullToEmpty(program.placementDate));
            json.put("intakeStartPhase", String.valueOf(program.intakeStartPhase));
            json.put("farmAreaHectares", String.valueOf(program.areaSize > 0 ? program.areaSize : 1.0));
        } catch (Exception ignored) {
        }
        return json;
    }

    @NonNull
    public static Intent resolveFromNotification(@NonNull Context context,
                                                 @Nullable String type,
                                                 @Nullable String targetActivity,
                                                 @Nullable JSONObject extras) {
        String imageUri = extras != null ? extras.optString("imageUri", null) : null;
        String programId = extras != null ? extras.optString("programId", null) : null;
        String cultivar = extras != null
                ? firstNonEmpty(extras.optString("cultivar", null),
                extras.optString("detectionCultivar", null))
                : null;
        int phase = extras != null ? extras.optInt("detectionPhase",
                parseIntSafe(extras.optString("detectionPhase", "0"),
                        extras.optInt("phase", 0))) : 0;

        if (TYPE_DETECTION.equals(type)
                || endsWith(targetActivity, "DetectionResults")) {
            Intent intent = new Intent(context, DetectionResults.class);
            if (extras != null) {
                putAllStringExtras(intent, extras);
            }
            if (!TextUtils.isEmpty(imageUri)) intent.putExtra("imageUri", imageUri);
            if (!TextUtils.isEmpty(cultivar)) intent.putExtra("detectionCultivar", cultivar);
            if (phase > 0) intent.putExtra("detectionPhase", phase);
            hydrateDetectionFromHistory(context, intent);
            return intent;
        }

        if (TYPE_EXPENSE.equals(type)
                || endsWith(targetActivity, "DailyExpensesActivity")) {
            WorkProgramEntity program = loadProgram(context, programId);
            return forExpenses(context, program != null ? program : resolvePreferredProgram(context));
        }

        if (TYPE_MONITORING.equals(type)
                || endsWith(targetActivity, "PlantMonitoringActivity")) {
            return forMonitoring(context, programId, cultivar, phase > 0 ? phase : 1);
        }

        if (TYPE_WORK_PROGRAM.equals(type)
                || endsWith(targetActivity, "DailyTask")) {
            WorkProgramEntity program = loadProgram(context, programId);
            if (program == null) program = resolvePreferredProgram(context);
            Intent intent = forDailyTasks(context, program);
            if (extras != null && intent.getComponent() != null
                    && DailyTask.class.getName().equals(intent.getComponent().getClassName())) {
                String date = extras.optString("date", null);
                if (!TextUtils.isEmpty(date)) intent.putExtra("date", date);
            }
            return intent;
        }

        if (endsWith(targetActivity, "Workprogram")) {
            WorkProgramEntity program = loadProgram(context, programId);
            return forWorkProgram(context, program != null ? program : resolvePreferredProgram(context));
        }

        if (endsWith(targetActivity, "WorkProgramSelection")) {
            return new Intent(context, WorkProgramSelection.class);
        }

        if (!TextUtils.isEmpty(targetActivity)) {
            try {
                Intent intent = new Intent(context, Class.forName(targetActivity));
                if (extras != null) putAllStringExtras(intent, extras);
                return intent;
            } catch (ClassNotFoundException ignored) {
            }
        }
        return new Intent(context, MainActivity.class);
    }

    @Nullable
    private static WorkProgramEntity loadProgram(@NonNull Context context, @Nullable String programId) {
        if (TextUtils.isEmpty(programId)) return null;
        try {
            return LocalDataManager.getInstance(context).getWorkProgramById(programId);
        } catch (Exception e) {
            return null;
        }
    }

    private static void putAllStringExtras(@NonNull Intent intent, @NonNull JSONObject extras) {
        java.util.Iterator<String> keys = extras.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = extras.opt(key);
            if (value == null || JSONObject.NULL.equals(value)) continue;
            if ("detectionPhase".equals(key) || "phase".equals(key) || "intakeStartPhase".equals(key)) {
                intent.putExtra(key, parseIntSafe(String.valueOf(value), 0));
            } else if ("farmAreaHectares".equals(key)) {
                try {
                    intent.putExtra(key, Double.parseDouble(String.valueOf(value)));
                } catch (Exception e) {
                    intent.putExtra(key, String.valueOf(value));
                }
            } else {
                intent.putExtra(key, String.valueOf(value));
            }
        }
    }

    private static void putIfMissing(@NonNull Intent intent, String key, @Nullable String value) {
        if (TextUtils.isEmpty(value)) return;
        if (TextUtils.isEmpty(intent.getStringExtra(key))) {
            intent.putExtra(key, value);
        }
    }

    private static void copyResult(@NonNull JSONObject json,
                                   @NonNull Map<String, String> results,
                                   @NonNull String key) throws Exception {
        String value = results.get(key);
        if (!TextUtils.isEmpty(value)) json.put(key, value);
    }

    private static boolean endsWith(@Nullable String full, @NonNull String simple) {
        return full != null && (full.equals(simple) || full.endsWith("." + simple));
    }

    private static String nullToEmpty(@Nullable String value) {
        return value == null ? "" : value;
    }

    private static String firstNonEmpty(@Nullable String a, @Nullable String b) {
        if (!TextUtils.isEmpty(a)) return a;
        return b;
    }

    private static int parseIntSafe(@Nullable String raw, int fallback) {
        if (TextUtils.isEmpty(raw)) return fallback;
        try {
            return Integer.parseInt(raw.trim());
        } catch (Exception e) {
            return fallback;
        }
    }
}
