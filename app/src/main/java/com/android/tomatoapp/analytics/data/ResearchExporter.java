package com.android.tomatoapp.analytics.data;

import android.content.Context;

import com.android.tomatoapp.common.utils.PhaseHelper;
import com.android.tomatoapp.core.database.AppDatabase;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.android.tomatoapp.weather.data.WeatherData;
import com.android.tomatoapp.weather.data.WeatherDataDao;
import com.android.tomatoapp.workprogram.data.WorkProgramEntity;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Exports research data to CSV format for analysis.
 * Includes all variables needed for proving off-season tomato planting viability.
 */
public class ResearchExporter {
    
    private static final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
    private static final SimpleDateFormat exportSdf = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault());
    
    /**
     * Export all work programs to CSV with research variables.
     * @param context Application context
     * @param programs List of work programs to export
     * @param includeWeather Whether to include weather data (requires additional queries)
     * @return File name of created CSV, or null if failed
     */
    public static String exportToCsv(Context context, List<WorkProgramEntity> programs, boolean includeWeather) {
        if (context == null || programs == null || programs.isEmpty()) {
            return null;
        }
        
        try {
             String fileName = "Analytics Report for "
            + ExportFileHelper.safeFileName(ExportFileHelper.cultivarLabel(programs, null)) + ".csv";
            
            File csvFile = ExportFileHelper.createExportFile(context, fileName);
            FileWriter writer = new FileWriter(csvFile);

            writer.append(csvHeader()).append('\n');
            FirebaseUser exportUser = FirebaseAuth.getInstance().getCurrentUser();
            String exportUid = exportUser != null ? exportUser.getUid() : null;
            LocalDataManager ldm = LocalDataManager.getInstance(context);
            for (WorkProgramEntity program : programs) {
                if (program == null) continue;
                int picks = 0;
                double harvestIncome = 0;
                double loggedExpenses = 0;
                String lastHarvest = "";
                if (exportUid != null && program.id != null) {
                    List<com.android.tomatoapp.financial.data.HarvestLogEntity> logs =
                            ldm.getHarvestLogsFromLocal(exportUid, program.id);
                    picks = logs != null ? logs.size() : 0;
                    harvestIncome = ldm.sumLocalHarvestIncome(exportUid, program.id);
                    loggedExpenses = ldm.sumLocalDailyExpenses(exportUid, program.id);
                    lastHarvest = latestHarvestDate(logs);
                }
                writer.append(csvRow(program, picks, harvestIncome, loggedExpenses, lastHarvest))
                        .append('\n');
            }
            
            writer.flush();
            writer.close();
            ExportFileHelper.publishToDownloads(context, csvFile);
            
            return csvFile.getName();
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
    }
    
    /**
     * Export with weather data included.
     * This requires additional database queries.
     */
    public static String exportToCsvWithWeather(Context context, List<WorkProgramEntity> programs) {
        if (context == null || programs == null || programs.isEmpty()) {
            return null;
        }
        
        AppDatabase db = AppDatabase.getInstance(context);
        WeatherDataDao weatherDao = db.weatherDataDao();
        
        try {
            String timestamp = exportSdf.format(new Date());
            String fileName = "Tomato_Research_Data_With_Weather_" + timestamp + ".csv";
            
            File csvFile = ExportFileHelper.createExportFile(context, fileName);
            FileWriter writer = new FileWriter(csvFile);
            
            // Write CSV header with weather columns
            writer.append("Program ID,Cultivar,Planting Date,Harvest Date,Area (hectare),Season,Season Month,Is Off-Season,");
            writer.append("Projected Income (PHP),Projected Expenses (PHP),Projected Net Income (PHP),");
            writer.append("Plants Planted,Estimated Yield (kg),Estimated Yield (kg/hectare),Estimated Harvest Date,");
            writer.append("Actual Yield (kg/hectare),Total Yield (kg),Harvest Picks (count),Harvest Income (PHP),Net Income (PHP),Completion Rate (%),");
            writer.append("Avg Temperature (°C),Avg Min Temp (°C),Avg Max Temp (°C),");
            writer.append("Total Precipitation (mm),Avg Humidity (%),");
            writer.append("Min Temperature (°C),Max Temperature (°C),Max Daily Precipitation (mm),");
            writer.append("Days Tracked\n");

            FirebaseUser exportUser = FirebaseAuth.getInstance().getCurrentUser();
            String exportUid = exportUser != null ? exportUser.getUid() : null;
            LocalDataManager ldm = LocalDataManager.getInstance(context);
            
            // Write data rows
            for (WorkProgramEntity program : programs) {
                WeatherData weather = weatherDao.getByProgramId(program.id);
                int harvestPicks = (exportUid != null && program.id != null)
                        ? ldm.getHarvestLogsFromLocal(exportUid, program.id).size() : 0;
                double harvestIncome = (exportUid != null && program.id != null)
                        ? ldm.sumLocalHarvestIncome(exportUid, program.id) : 0;
                double loggedExpenses = (exportUid != null && program.id != null)
                        ? ldm.sumLocalDailyExpenses(exportUid, program.id) : 0;
                if (loggedExpenses <= 0) {
                    loggedExpenses = Math.max(program.loggedExpensesTotal, program.loggedExpenses);
                }
                
                writer.append(escapeCsv(program.id)).append(",");
                writer.append(escapeCsv(program.cultivarName)).append(",");
                writer.append(escapeCsv(program.startingDate)).append(",");
                writer.append(escapeCsv(program.harvestDate)).append(",");
                writer.append(String.format(Locale.getDefault(), "%.2f", program.areaSize)).append(",");
                writer.append(escapeCsv(program.season != null ? program.season : "")).append(",");
                writer.append(String.valueOf(program.seasonMonth)).append(",");
                writer.append(program.isOffSeason ? "Yes" : "No").append(",");
                writer.append(String.format(Locale.getDefault(), "%.2f", program.projectedIncome)).append(",");
                writer.append(String.format(Locale.getDefault(), "%.2f", program.projectedExpenses)).append(",");
                double netProfit = program.projectedIncome - program.projectedExpenses;
                writer.append(String.format(Locale.getDefault(), "%.2f", netProfit)).append(",");
                writer.append(String.valueOf(program.plantCount)).append(",");
                writer.append(String.format(Locale.getDefault(), "%.2f", program.estimatedYieldKg)).append(",");
                writer.append(String.format(Locale.getDefault(), "%.2f", program.estimatedYieldPerHa)).append(",");
                writer.append(escapeCsv(program.estimatedHarvestDate)).append(",");
                writer.append(String.format(Locale.getDefault(), "%.2f", program.actualYield)).append(",");
                writer.append(String.format(Locale.getDefault(), "%.2f", program.totalYield)).append(",");
                writer.append(String.valueOf(harvestPicks)).append(",");
                writer.append(String.format(Locale.getDefault(), "%.2f", harvestIncome)).append(",");
                double weatherActualNet = actualNetIncome(
                        program, harvestPicks, harvestIncome, loggedExpenses);
                writer.append(FinanceSummary.available(weatherActualNet)
                        ? String.format(Locale.getDefault(), "%.2f", weatherActualNet) : "").append(",");
                writer.append(String.format(Locale.getDefault(), "%.2f", program.completionRate)).append(",");
                
                if (weather != null) {
                    writer.append(String.format(Locale.getDefault(), "%.2f", weather.avgTemperature)).append(",");
                    writer.append(String.format(Locale.getDefault(), "%.2f", weather.avgMinTemperature)).append(",");
                    writer.append(String.format(Locale.getDefault(), "%.2f", weather.avgMaxTemperature)).append(",");
                    writer.append(String.format(Locale.getDefault(), "%.2f", weather.totalPrecipitation)).append(",");
                    writer.append(String.format(Locale.getDefault(), "%.2f", weather.avgHumidity)).append(",");
                    writer.append(String.format(Locale.getDefault(), "%.2f", weather.minTemperature)).append(",");
                    writer.append(String.format(Locale.getDefault(), "%.2f", weather.maxTemperature)).append(",");
                    writer.append(String.format(Locale.getDefault(), "%.2f", weather.maxDailyPrecipitation)).append(",");
                    writer.append(String.valueOf(weather.daysTracked)).append("\n");
                } else {
                    writer.append(",,,,,,,,\n");
                }
            }
            
            writer.flush();
            writer.close();
            ExportFileHelper.publishToDownloads(context, csvFile);
            
            return csvFile.getName();
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
    }

    /**
     * Export disease scan records (one row per scan) to CSV.
     * @return File name of created CSV, or null if failed / nothing to export
     */
    public static String exportDiseaseToCsv(Context context, List<DiseaseExportGroup> groups) {
        if (context == null || groups == null || groups.isEmpty()) {
            return null;
        }
        try {
            String fileName = "analytics_disease_reports.csv";
            File csvFile = ExportFileHelper.createExportFile(context, fileName);
            FileWriter writer = new FileWriter(csvFile);
            writer.append("Program ID,Program/Cultivar,Start Date,Area (ha),Area (m2),");
            writer.append("Scan Date (ISO yyyy-MM-dd),Phase,Phase Name,Scan Type,Result,Status,Ripeness,");
            writer.append("Ripeness Confidence (%),Contagious,Severity,Confidence (%),Confidence Basis,");
            writer.append("Low-Confidence Warning\n");
            for (DiseaseExportGroup g : groups) {
                for (DiseaseExportGroup.Row r : g.rows) {
                    writer.append(escapeCsv(g.programId)).append(",");
                    writer.append(escapeCsv(g.title)).append(",");
                    writer.append(escapeCsv(g.startDate)).append(",");
                    writer.append(AreaFormat.hectares(g.area)).append(",");
                    writer.append(String.format(Locale.US, "%d", AreaFormat.squareMetres(g.area))).append(",");
                    writer.append(escapeCsv(r.isoDate)).append(",");
                    writer.append(String.valueOf(r.phase)).append(",");
                    writer.append(escapeCsv(phaseName(r.phase))).append(",");
                    writer.append(escapeCsv(r.scanType)).append(",");
                    writer.append(escapeCsv(r.disease)).append(",");
                    writer.append(escapeCsv(r.status)).append(",");
                    writer.append(escapeCsv(r.ripeness)).append(",");
                    writer.append(plainNumber(r.ripenessConfidence)).append(",");
                    writer.append(escapeCsv(r.contagious)).append(",");
                    writer.append(escapeCsv(r.severity)).append(",");
                    writer.append(plainNumber(r.confidence)).append(",");
                    writer.append(escapeCsv(r.confidenceBasis)).append(",");
                    writer.append(r.lowConfidenceWarning ? "Yes" : "No").append("\n");
                }
            }
            writer.flush();
            writer.close();
            ExportFileHelper.publishToDownloads(context, csvFile);
            return csvFile.getName();
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
    }

    static String csvHeader() {
        return join(false, new WorkProgramEntity());
    }

    static String csvRow(WorkProgramEntity program) {
        return csvRow(program, 0, 0, 0, "");
    }

    static String csvRow(WorkProgramEntity program, int harvestPicks, double harvestIncome) {
        return csvRow(program, harvestPicks, harvestIncome, 0, "");
    }

    static String csvRow(WorkProgramEntity program, int harvestPicks, double harvestIncome,
                         double loggedExpenses) {
        return csvRow(program, harvestPicks, harvestIncome, loggedExpenses, "");
    }

    static String csvRow(WorkProgramEntity program, int harvestPicks, double harvestIncome,
                         double loggedExpenses, String lastHarvestDate) {
        return join(true, program == null ? new WorkProgramEntity() : program,
                harvestPicks, harvestIncome, loggedExpenses, lastHarvestDate);
    }

    private static String join(boolean values, WorkProgramEntity program) {
        return join(values, program, 0, 0, 0, "");
    }

    private static String join(boolean values, WorkProgramEntity program,
                               int harvestPicks, double harvestIncome, double loggedExpenses,
                               String lastHarvestDate) {
        String[] cells = values
                ? csvCells(program, harvestPicks, harvestIncome, loggedExpenses, lastHarvestDate)
                : csvHeaders();
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) line.append(',');
            line.append(escapeCsv(cells[i]));
        }
        return line.toString();
    }

    private static String[] csvHeaders() {
        return new String[] {
                "Program ID", "Cultivar / Variety", "Area (ha)", "Area (m2)", "Plants Planted (count)",
                "Start Date", "Projected Income (PHP)", "Projected Expenses (PHP)",
                "Projected Net Income (PHP)", "Saved to Analytics", "Expenses Basis",
                "Expenses Used (PHP)", "Logged Expenses to Date (PHP)", "Budget Used (%)",
                "Season", "Planting Month (1-12)",
                "Is Off-Season", "Estimated Harvest Date", "Harvest Date (actual)",
                "Avg Fruits per Plant (fruits/plant)", "Avg Fruit Weight (g/fruit)", "Expected Loss (%)",
                "Selling Price (PHP/kg)", "Estimated Yield (kg)", "Actual Yield (kg)", "Actual Yield (kg/ha)",
                "Harvest Picks (count)", "Harvest Income (PHP)", "Net Income (PHP)",
                "Last Harvest Date",
                "Yield Used (kg)", "Yield Basis", "Yield per Hectare (kg/ha)", "Yield per Plant (kg/plant)",
                "Income per Hectare (PHP/ha)", "Expenses per Hectare (PHP/ha)", "Profit per Hectare (PHP/ha)",
                "Margin (%)", "ROI (%)", "Break-even Yield (kg)",
                "Phase 1 Budget (PHP)", "Phase 2 Budget (PHP)", "Phase 3 Budget (PHP)",
                "Phase 4 Budget (PHP)", "Phase 5 Budget (PHP)", "Completion Rate (%)",
                "Total Tasks", "Completed Tasks", "Missed Tasks", "Skipped Tasks",
                "Phase 1 Completion (%)", "Phase 2 Completion (%)", "Phase 3 Completion (%)",
                "Phase 4 Completion (%)", "Phase 5 Completion (%)"
        };
    }

    private static String[] csvCells(WorkProgramEntity program,
                                     int harvestPicks,
                                     double harvestIncome,
                                     double loggedExpenses,
                                     String lastHarvestDate) {
        FinanceSummary finance = FinanceSummary.of(program);
        boolean saved = finance.saved;
        String season = FinanceSummary.seasonName(program);
        String offSeason = "Off-season".equals(season) ? "Yes" : "On-season".equals(season) ? "No" : "";
        int month = program.seasonMonth;
        double logged = loggedExpenses > 0
                ? loggedExpenses
                : Math.max(finance.loggedToDate, Math.max(program.loggedExpensesTotal, program.loggedExpenses));
        String lastPick = FinanceSummary.isoDay(lastHarvestDate);
        if (lastPick.isEmpty() && harvestPicks > 0) {
            lastPick = FinanceSummary.isoDay(program.harvestDate);
        }
        return new String[] {
                text(program.id),
                text(program.cultivarName),
                AreaFormat.hectares(program.areaSize),
                String.format(Locale.US, "%d", AreaFormat.squareMetres(program.areaSize)),
                String.valueOf(program.plantCount),
                FinanceSummary.isoDay(program.startingDate),
                financeNumber(program.projectedIncome, saved),
                financeNumber(program.projectedExpenses, saved),
                financeNumber(program.projectedIncome - program.projectedExpenses, saved),
                saved ? "Yes" : "No",
                saved ? finance.expensesBasis : "",
                financeNumber(finance.expensesUsed, saved),
                financeNumber(finance.loggedToDate, saved),
                financeNumber(finance.budgetUsedPct, saved),
                season,
                month >= 1 && month <= 12 ? String.valueOf(month) : "",
                offSeason,
                FinanceSummary.isoDay(program.estimatedHarvestDate),
                FinanceSummary.isoDay(program.harvestDate),
                number(program.afp),
                number(program.awf),
                number(program.financeLossPct),
                number(program.marketValue),
                positive(program.estimatedYieldKg),
                positive(program.totalYield),
                actualYieldPerHa(program),
                String.valueOf(harvestPicks),
                number(harvestIncome),
                actualNetCell(program, harvestPicks, harvestIncome, logged),
                lastPick,
                financeNumber(finance.yieldUsedKg, saved),
                saved ? finance.yieldBasis : "",
                financeNumber(finance.yieldPerHa, saved),
                financeNumber(finance.yieldPerPlantKg, saved),
                financeNumber(finance.incomePerHa, saved),
                financeNumber(finance.expensesPerHa, saved),
                financeNumber(finance.profitPerHa, saved),
                financeNumber(finance.marginPct, saved),
                financeNumber(finance.roiPct, saved),
                financeNumber(finance.breakEvenYieldKg, saved),
                number(program.phaseBudget1),
                number(program.phaseBudget2),
                number(program.phaseBudget3),
                number(program.phaseBudget4),
                number(program.phaseBudget5),
                number(program.completionRate),
                String.valueOf(program.totalTasks),
                String.valueOf(program.completedTasks),
                String.valueOf(program.missedTasks),
                String.valueOf(program.skippedTasks),
                number(program.phase1Completion),
                number(program.phase2Completion),
                number(program.phase3Completion),
                number(program.phase4Completion),
                number(program.phase5Completion)
        };
    }

    /** Latest pick calendar date from harvest logs (yyyy-MM-dd). */
    static String latestHarvestDate(List<com.android.tomatoapp.financial.data.HarvestLogEntity> logs) {
        if (logs == null || logs.isEmpty()) return "";
        String bestDate = "";
        long bestTs = -1L;
        for (com.android.tomatoapp.financial.data.HarvestLogEntity log : logs) {
            if (log == null) continue;
            String d = FinanceSummary.isoDay(log.harvestDate);
            if (d.isEmpty()) continue;
            if (bestDate.isEmpty()
                    || d.compareTo(bestDate) > 0
                    || (d.equals(bestDate) && log.timestamp > bestTs)) {
                bestDate = d;
                bestTs = log.timestamp;
            }
        }
        return bestDate;
    }

    /** Harvest income − logged expenses when picks exist; else adjusted figures if saved. */
    private static String actualNetCell(WorkProgramEntity program,
                                        int harvestPicks,
                                        double harvestIncome,
                                        double loggedExpenses) {
        double net = actualNetIncome(program, harvestPicks, harvestIncome, loggedExpenses);
        if (!FinanceSummary.available(net)) return "";
        return number(net);
    }

    static double actualNetIncome(WorkProgramEntity program,
                                  int harvestPicks,
                                  double harvestIncome,
                                  double loggedExpenses) {
        if (program == null) return FinanceSummary.UNAVAILABLE;
        double logged = loggedExpenses > 0
                ? loggedExpenses
                : Math.max(program.loggedExpensesTotal, program.loggedExpenses);
        if (harvestPicks > 0 || harvestIncome > 0 || program.totalYield > 0) {
            double income = harvestIncome > 0
                    ? harvestIncome
                    : (program.adjustedIncome > 0 ? program.adjustedIncome : 0);
            return income - logged;
        }
        if (program.adjustedIncome > 0) {
            double expenses = program.adjustedExpenses > 0 ? program.adjustedExpenses : logged;
            return program.adjustedIncome - expenses;
        }
        return FinanceSummary.UNAVAILABLE;
    }

    private static String actualYieldPerHa(WorkProgramEntity program) {
        if (program.totalYield > 0 && program.areaSize > 0) {
            return number(program.totalYield / program.areaSize);
        }
        return positive(program.actualYield);
    }

    /** Finance results stay blank until the program is saved, and blank when the division is undefined. */
    private static String financeNumber(double value, boolean saved) {
        if (!saved) return "";
        return number(value);
    }

    private static String number(double value) {
        if (!FinanceSummary.available(value)) return "";
        return String.format(Locale.US, "%.2f", value);
    }

    private static String positive(double value) {
        if (!FinanceSummary.available(value) || value <= 0) return "";
        return String.format(Locale.US, "%.2f", value);
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static String phaseName(int phase) {
        return phase == 0 ? "Not set" : PhaseHelper.getPhaseDescription(phase);
    }

    /** Percent text such as "81%" written as a Locale.US number with the sign removed. */
    private static String plainNumber(String value) {
        if (value == null) return "";
        String cleaned = value.replace("%", "").trim();
        if (cleaned.isEmpty()) return "";
        try {
            double number = Double.parseDouble(cleaned);
            if (Double.isNaN(number) || Double.isInfinite(number)) return "";
            if (Math.abs(number - Math.rint(number)) < 1e-9) {
                return String.format(Locale.US, "%.0f", number);
            }
            String formatted = String.format(Locale.US, "%.4f", number);
            int end = formatted.length();
            while (end > 0 && formatted.charAt(end - 1) == '0') end--;
            if (end > 0 && formatted.charAt(end - 1) == '.') end--;
            return formatted.substring(0, end);
        } catch (NumberFormatException e) {
            return cleaned;
        }
    }

    private static String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        // Escape quotes and wrap in quotes if contains comma, quote, or newline
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}