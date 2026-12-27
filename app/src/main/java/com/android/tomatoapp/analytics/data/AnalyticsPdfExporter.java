package com.android.tomatoapp.analytics.data;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import com.android.tomatoapp.core.network.LocalDataManager;
import com.android.tomatoapp.workprogram.data.WorkProgramEntity;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.LineChart;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Utility class for exporting analytics data to PDF.
 */
public class AnalyticsPdfExporter {

    private static final int PAGE_WIDTH = 842; // Landscape A4
    private static final int PAGE_HEIGHT = 595;
    private static final int MARGIN = 36;
    private static final int LINE_HEIGHT = 20;
    private static final int TITLE_SIZE = 16;
    private static final int HEADER_SIZE = 14;
    private static final int TEXT_SIZE = 9;
    private static final int CELL_PAD = 6;
    private static final int ALIGN_LEFT = 0;
    private static final int ALIGN_CENTER = 1;
    private static final int ALIGN_RIGHT = 2;

    /**
     * Export the work programs the user ticked in the dialog.
     * {@code scopeLabel} is the "Selected work programs" line built by Analytics.
     * @return File name of created PDF, or null if failed
     */
    public static String exportToPdf(Context context,
                                     List<WorkProgramEntity> workPrograms,
                                     String cultivarName,
                                     String scopeLabel,
                                     boolean includeCharts,
                                     BarChart barChart,
                                     LineChart lineChart) {
        if (workPrograms == null || workPrograms.isEmpty()) {
            return null;
        }

        FinanceReport report = new FinanceReport();
        report.write(context, workPrograms,
                ExportFileHelper.cultivarLabel(workPrograms, cultivarName), scopeLabel);
        PdfDocument document = report.document;
        int pageNumber = report.pageNumber;

        // Add charts if requested
        if (includeCharts) {
            if (barChart != null) {
                addChartToPdf(document, barChart, "Projected Income vs Expenses Comparison", pageNumber + 1);
                pageNumber++;
            }
            if (lineChart != null) {
                addChartToPdf(document, lineChart, "Projected Net Income Trend", pageNumber + 1);
                pageNumber++;
            }
        }

        // Save PDF
        try {
            File pdfFile = createPdfFile(context, ExportFileHelper.cultivarLabel(workPrograms, cultivarName));
            FileOutputStream fos = new FileOutputStream(pdfFile);
            document.writeTo(fos);
            document.close();
            fos.close();
            ExportFileHelper.publishToDownloads(context, pdfFile);
            return pdfFile.getName();
        } catch (IOException e) {
            e.printStackTrace();
            document.close();
            return null;
        }
    }

    /**
     * Export disease scan records to PDF: one section per group (program or
     * "Unlinked scans") with a summary line and a table of scans.
     * Landscape A4. {@code scopeLabel} is the cultivar and season line from Analytics.
     * @return File name of created PDF, or null if failed / nothing to export
     */
    public static String exportDiseaseToPdf(Context context, List<DiseaseExportGroup> groups,
                                            String scopeLabel) {
        if (context == null || groups == null || groups.isEmpty()) {
            return null;
        }

        DiseasePdf pdf = new DiseasePdf();
        pdf.startPage();
        pdf.canvas.drawText("Disease Scan Report", DISEASE_MARGIN, pdf.y, pdf.titlePaint);
        pdf.y += 24;
        pdf.canvas.drawText(scopeLabel == null ? "" : scopeLabel, DISEASE_MARGIN, pdf.y, pdf.textPaint);
        pdf.y += 16;
        pdf.canvas.drawText("Generated: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",
                Locale.getDefault()).format(new Date()), DISEASE_MARGIN, pdf.y, pdf.textPaint);
        pdf.y += 22;

        int programsWithoutScans = 0;
        for (DiseaseExportGroup g : groups) {
            if (g == null) continue;
            if (g.rows.isEmpty()) {
                if (!isUnlinked(g)) programsWithoutScans++;
                continue;
            }

            boolean showRipeness = hasRipeness(g);
            pdf.tableOpen = false;
            pdf.configureColumns(showRipeness);
            pdf.ensure(88);
            pdf.canvas.drawText(g.title != null ? g.title : "N/A", DISEASE_MARGIN, pdf.y, pdf.headerPaint);
            pdf.y += 18;
            if (!isUnlinked(g)) {
                String start = g.startDate != null ? g.startDate : "N/A";
                String isoStart = FinanceSummary.isoDay(start);
                pdf.canvas.drawText("Start: " + (isoStart.isEmpty() ? start : isoStart)
                        + " | Area: " + AreaFormat.label(g.area), DISEASE_MARGIN, pdf.y, pdf.textPaint);
                pdf.y += 16;
            }
            pdf.drawWrapped(g.summaryLine(true), pdf.textPaint, DISEASE_PAGE_WIDTH - 2 * DISEASE_MARGIN);
            pdf.y += 8;

            pdf.ensure(30);
            pdf.drawTableHeader();
            for (DiseaseExportGroup.Row r : g.rows) {
                pdf.ensure(16);
                pdf.drawCells(diseaseCells(r, showRipeness));
                pdf.y += 14;
            }
            pdf.y += 16;
        }

        pdf.tableOpen = false;
        if (programsWithoutScans > 0) {
            pdf.ensure(22);
            pdf.canvas.drawText("No scans yet for " + programsWithoutScans + " work program(s).",
                    DISEASE_MARGIN, pdf.y, pdf.textPaint);
            pdf.y += 22;
        }
        pdf.drawReadingBox();
        pdf.document.finishPage(pdf.page);

        try {
            File pdfFile = ExportFileHelper.createExportFile(context, "analytics_disease_reports.pdf");
            FileOutputStream fos = new FileOutputStream(pdfFile);
            pdf.document.writeTo(fos);
            pdf.document.close();
            fos.close();
            ExportFileHelper.publishToDownloads(context, pdfFile);
            return pdfFile.getName();
        } catch (IOException e) {
            e.printStackTrace();
            pdf.document.close();
            return null;
        }
    }

    private static String confidenceNumber(String confidence) {
        if (confidence == null) return "\u2013";
        String raw = confidence.replace("%", "").trim();
        if (raw.isEmpty()) return "\u2013";
        try {
            return String.format(Locale.US, "%.1f", Double.parseDouble(raw));
        } catch (NumberFormatException ignored) {
            return "\u2013";
        }
    }

    private static boolean isUnlinked(DiseaseExportGroup group) {
        return "Unlinked scans".equals(group.title);
    }

    private static boolean hasRipeness(DiseaseExportGroup group) {
        for (DiseaseExportGroup.Row row : group.rows) {
            if (row.ripeness != null && !row.ripeness.trim().isEmpty()) return true;
        }
        return false;
    }

    private static String[] diseaseCells(DiseaseExportGroup.Row row, boolean showRipeness) {
        String confidence = confidenceNumber(row.confidence);
        // Healthy scans leave contagious/severity blank.
        String contagious = blankIfMissing(row.contagious);
        String severity = blankIfMissing(row.severity);
        if (showRipeness) {
            return new String[] {
                    row.isoDate,
                    String.valueOf(row.phase),
                    row.scanType,
                    row.disease,
                    row.status,
                    row.ripeness,
                    contagious,
                    severity,
                    confidence
            };
        }
        return new String[] {
                row.isoDate,
                String.valueOf(row.phase),
                row.scanType,
                row.disease,
                row.status,
                contagious,
                severity,
                confidence
        };
    }

    private static String blankIfMissing(String value) {
        return value == null ? "" : value;
    }

    private static final int DISEASE_PAGE_WIDTH = 842;
    private static final int DISEASE_PAGE_HEIGHT = 595;
    private static final int DISEASE_MARGIN = 36;
    private static final String READING_BOX =
            "How to read this report. Status: Healthy = no problem found (contagious and severity "
                    + "are left blank). Disease = infectious disease (contagious). Disorder = "
                    + "non-contagious physiological problem (Fruit Cracking, Blossom End Rot, Sun Scald). "
                    + "Pest = an insect was detected. Beneficial = a lady beetle confirmed as "
                    + "beneficial. Rotten = fruit decay. Unconfirmed / Uncertain = the model could not confirm "
                    + "the condition. Confidence (%): Condition = the condition model's score for that "
                    + "finding; Overall = the score saved with the scan. Ripeness is reported separately. "
                    + "Infected counts Disease only.";

    private static final class DiseasePdf {
        final PdfDocument document = new PdfDocument();
        final TextPaint titlePaint = paint(18, true);
        final TextPaint headerPaint = paint(14, true);
        final TextPaint textPaint = paint(10, false);
        final TextPaint tablePaint = paint(9, false);
        final TextPaint tableHeaderPaint = paint(9, true);
        final Paint headerBg = new Paint();
        final Paint boxFill = new Paint();
        final Paint boxStroke = new Paint();
        String[] headers = {
                "Date", "Phase", "Scan type", "Result", "Status",
                "Ripeness", "Contagious", "Severity", "Conf (%)"
        };
        float[] widths = {70, 44, 60, 190, 78, 80, 70, 60, 58};
        int[] align = {
                ALIGN_LEFT, ALIGN_CENTER, ALIGN_LEFT, ALIGN_LEFT, ALIGN_LEFT,
                ALIGN_LEFT, ALIGN_LEFT, ALIGN_LEFT, ALIGN_RIGHT
        };
        PdfDocument.Page page;
        Canvas canvas;
        int pageNumber;
        int y;
        boolean tableOpen;

        DiseasePdf() {
            headerBg.setColor(0xFFE0E0E0);
            boxFill.setColor(0xFFF7F4EF);
            boxStroke.setStyle(Paint.Style.STROKE);
            boxStroke.setStrokeWidth(1f);
            boxStroke.setColor(0xFF9CA3AF);
        }

        void startPage() {
            pageNumber++;
            page = document.startPage(new PdfDocument.PageInfo.Builder(
                    DISEASE_PAGE_WIDTH, DISEASE_PAGE_HEIGHT, pageNumber).create());
            canvas = page.getCanvas();
            y = DISEASE_MARGIN + 14;
            tableOpen = false;
        }

        void newPage() {
            document.finishPage(page);
            startPage();
        }

        void ensure(int needed) {
            if (y + needed <= DISEASE_PAGE_HEIGHT - DISEASE_MARGIN) return;
            boolean resumeTable = tableOpen;
            newPage();
            if (resumeTable) drawTableHeader();
        }

        void configureColumns(boolean showRipeness) {
            if (showRipeness) {
                headers = new String[] {
                        "Date", "Phase", "Scan type", "Result", "Status",
                        "Ripeness", "Contagious", "Severity", "Conf (%)"
                };
                widths = new float[] {70, 44, 60, 190, 78, 80, 70, 60, 58};
                align = new int[] {
                        ALIGN_LEFT, ALIGN_CENTER, ALIGN_LEFT, ALIGN_LEFT, ALIGN_LEFT,
                        ALIGN_LEFT, ALIGN_LEFT, ALIGN_LEFT, ALIGN_RIGHT
                };
            } else {
                headers = new String[] {
                        "Date", "Phase", "Scan type", "Result", "Status",
                        "Contagious", "Severity", "Conf (%)"
                };
                widths = new float[] {70, 44, 60, 270, 78, 70, 60, 58};
                align = new int[] {
                        ALIGN_LEFT, ALIGN_CENTER, ALIGN_LEFT, ALIGN_LEFT, ALIGN_LEFT,
                        ALIGN_LEFT, ALIGN_LEFT, ALIGN_RIGHT
                };
            }
        }

        void drawTableHeader() {
            float bandTop = y;
            float bandBottom = bandTop + 16;
            canvas.drawRect(DISEASE_MARGIN, bandTop, DISEASE_PAGE_WIDTH - DISEASE_MARGIN, bandBottom, headerBg);
            float baseline = bandBottom - 4;
            float x = DISEASE_MARGIN;
            for (int i = 0; i < headers.length; i++) {
                String shown = fit(headers[i], widths[i] - 2 * CELL_PAD, tableHeaderPaint);
                float textWidth = tableHeaderPaint.measureText(shown);
                canvas.drawText(shown, textLeft(x, widths[i], textWidth, align[i]), baseline, tableHeaderPaint);
                x += widths[i];
            }
            y = (int) bandBottom + 4;
            tableOpen = true;
        }

        void drawCells(String[] values) {
            float x = DISEASE_MARGIN;
            float baseline = y + 11;
            for (int i = 0; i < values.length && i < widths.length; i++) {
                String shown = fit(values[i], widths[i] - 2 * CELL_PAD, tablePaint);
                float textWidth = tablePaint.measureText(shown);
                canvas.drawText(shown, textLeft(x, widths[i], textWidth, align[i]), baseline, tablePaint);
                x += widths[i];
            }
        }

        float textLeft(float x, float columnWidth, float textWidth, int alignment) {
            if (alignment == ALIGN_RIGHT) return x + columnWidth - CELL_PAD - textWidth;
            if (alignment == ALIGN_CENTER) return x + (columnWidth - textWidth) / 2f;
            return x + CELL_PAD;
        }

        void drawWrapped(String text, TextPaint paint, int width) {
            if (text == null) text = "";
            StaticLayout layout = StaticLayout.Builder.obtain(text, 0, text.length(), paint, width)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .build();
            int top = y + 2;
            if (top + layout.getHeight() > DISEASE_PAGE_HEIGHT - DISEASE_MARGIN) {
                newPage();
                top = y;
            }
            canvas.save();
            canvas.translate(DISEASE_MARGIN, top);
            layout.draw(canvas);
            canvas.restore();
            y = top + layout.getHeight() + 12;
        }

        void drawReadingBox() {
            int width = DISEASE_PAGE_WIDTH - 2 * DISEASE_MARGIN - 16;
            TextPaint paint = paint(9, false);
            StaticLayout layout = StaticLayout.Builder.obtain(
                    READING_BOX, 0, READING_BOX.length(), paint, width)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .build();
            int boxHeight = layout.getHeight() + 16;
            int top = y + 6;
            if (top + boxHeight > DISEASE_PAGE_HEIGHT - DISEASE_MARGIN) {
                newPage();
                top = y;
            }
            float left = DISEASE_MARGIN;
            float right = DISEASE_PAGE_WIDTH - DISEASE_MARGIN;
            float bottom = top + boxHeight;
            canvas.drawRect(left, top, right, bottom, boxFill);
            canvas.drawRect(left, top, right, bottom, boxStroke);
            canvas.save();
            canvas.translate(DISEASE_MARGIN + 8, top + 8);
            layout.draw(canvas);
            canvas.restore();
            y = (int) bottom + 8;
        }

        String fit(String text, float width, TextPaint paint) {
            if (text == null) return "";
            if (paint.measureText(text) <= width) return text;
            String ellipsis = "...";
            int end = text.length();
            while (end > 0 && paint.measureText(text.substring(0, end) + ellipsis) > width) {
                end--;
            }
            return (end == 0 ? "" : text.substring(0, end)) + ellipsis;
        }
    }

    private static TextPaint paint(int size, boolean bold) {
        TextPaint paint = new TextPaint();
        paint.setTextSize(size);
        paint.setFakeBoldText(bold);
        paint.setAntiAlias(true);
        return paint;
    }

    private static final class FinanceReport {
        final PdfDocument document = new PdfDocument();
        final TextPaint titlePaint = paint(16, true);
        final TextPaint sectionPaint = paint(11, true);
        final TextPaint textPaint = paint(TEXT_SIZE, false);
        final TextPaint boldPaint = paint(TEXT_SIZE, true);
        final TextPaint headerPaint = paint(TEXT_SIZE, true);
        final Paint headerBg = new Paint();
        final Paint rowLine = new Paint();
        PdfDocument.Page page;
        Canvas canvas;
        int pageNumber;
        int y;
        boolean headersActive;
        String[] headers = new String[0];
        float[] widths = new float[0];
        int[] align = new int[0];

        FinanceReport() {
            headerBg.setColor(0xFFE0E0E0);
            rowLine.setColor(0xFFE5E7EB);
            rowLine.setStrokeWidth(0.6f);
            startPage();
        }

        void write(Context context, List<WorkProgramEntity> programs,
                   String cultivarLabel, String scopeLabel) {
            int total = 0;
            int saved = 0;
            for (WorkProgramEntity program : programs) {
                if (program == null) continue;
                total++;
                if (FinanceSummary.of(program).saved) saved++;
            }

            line(fit("Analytics Report - " + (cultivarLabel == null || cultivarLabel.trim().isEmpty()
                    ? "All Cultivars" : cultivarLabel.trim()), PAGE_WIDTH - 2 * MARGIN, titlePaint), titlePaint);
            if (scopeLabel != null && !scopeLabel.trim().isEmpty()) wrapped(scopeLabel.trim());
            line("Generated: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()), textPaint);
            line("Work programs: " + total + " (" + saved + " saved, " + (total - saved) + " not saved)", textPaint);

            section("Summary");
            beginTable(
                    new String[] {"Cultivar / Variety", "Area (ha / m²)", "No. of Plants Planted",
                            "Start Date", "Projected Income (₱)", "Projected Expenses (₱)",
                            "Projected Net Income (₱)"},
                    new float[] {130, 120, 80, 85, 100, 100, 110},
                    new int[] {ALIGN_LEFT, ALIGN_LEFT, ALIGN_RIGHT, ALIGN_LEFT,
                            ALIGN_RIGHT, ALIGN_RIGHT, ALIGN_RIGHT});
            double areaTotal = 0;
            long plantTotal = 0;
            double incomeTotal = 0;
            double expenseTotal = 0;
            double profitTotal = 0;
            for (WorkProgramEntity program : programs) {
                if (program == null) continue;
                FinanceSummary finance = FinanceSummary.of(program);
                areaTotal += program.areaSize;
                plantTotal += program.plantCount;
                String incomeCell;
                String expenseCell;
                String profitCell;
                if (finance.hasProfit()) {
                    double projectedNet = program.projectedIncome - program.projectedExpenses;
                    incomeTotal += program.projectedIncome;
                    expenseTotal += program.projectedExpenses;
                    profitTotal += projectedNet;
                    incomeCell = peso(program.projectedIncome);
                    expenseCell = peso(program.projectedExpenses);
                    profitCell = peso(projectedNet);
                } else {
                    incomeCell = "Not saved";
                    expenseCell = "Not saved";
                    profitCell = "Not saved";
                }
                row(new String[] {
                        cultivar(program),
                        AreaFormat.label(program.areaSize),
                        String.format(Locale.US, "%,d", program.plantCount),
                        day(program.startingDate),
                        incomeCell, expenseCell, profitCell
                }, textPaint);
            }
            row(new String[] {
                    "Total",
                    AreaFormat.label(areaTotal),
                    String.format(Locale.US, "%,d", plantTotal),
                    "",
                    peso(incomeTotal), peso(expenseTotal), peso(profitTotal)
            }, boldPaint);
            wrapped("Projected Income and Projected Expenses come from the Finance Calculator save. "
                    + "Projected Net Income = Projected Income - Projected Expenses (same as Finance). "
                    + "Money totals count saved programs only (" + saved + " of " + total + ").");

            section("Production and Financial Inputs");
            beginTable(
                    new String[] {"Work Program (Cultivar)", "Season", "Plants Planted",
                            "Fruits per Plant (fruits/plant)", "Fruit Weight (g/fruit)",
                            "Expected Loss (%)", "Selling Price (₱/kg)"},
                    new float[] {190, 75, 85, 110, 100, 90, 100},
                    new int[] {ALIGN_LEFT, ALIGN_LEFT, ALIGN_RIGHT, ALIGN_RIGHT,
                            ALIGN_RIGHT, ALIGN_RIGHT, ALIGN_RIGHT});
            for (WorkProgramEntity program : programs) {
                if (program == null) continue;
                row(new String[] {
                        programLabel(program),
                        FinanceSummary.seasonName(program),
                        String.format(Locale.US, "%,d", program.plantCount),
                        amount(program.afp),
                        amount(program.awf),
                        amount(program.financeLossPct),
                        FinanceSummary.available(program.marketValue) ? peso(program.marketValue) : "n/a"
                }, textPaint);
            }

            section("Projected Production and Financial Results");
            beginTable(
                    new String[] {"Work Program (Cultivar)", "Estimated Yield (kg)",
                            "Projected Income (₱)", "Projected Expenses (₱)",
                            "Projected Net Income (₱)", "Estimated Harvest Date"},
                    new float[] {180, 100, 110, 110, 120, 110},
                    new int[] {ALIGN_LEFT, ALIGN_RIGHT, ALIGN_RIGHT, ALIGN_RIGHT, ALIGN_RIGHT, ALIGN_LEFT});
            for (WorkProgramEntity program : programs) {
                if (program == null) continue;
                FinanceSummary finance = FinanceSummary.of(program);
                String incomeCell;
                String expenseCell;
                String profitCell;
                if (finance.hasProfit()) {
                    incomeCell = peso(program.projectedIncome);
                    expenseCell = peso(program.projectedExpenses);
                    profitCell = peso(program.projectedIncome - program.projectedExpenses);
                } else {
                    incomeCell = "Not saved";
                    expenseCell = "Not saved";
                    profitCell = "Not saved";
                }
                row(new String[] {
                        programLabel(program),
                        program.estimatedYieldKg > 0
                                ? String.format(Locale.US, "%,.2f", program.estimatedYieldKg) : "n/a",
                        incomeCell,
                        expenseCell,
                        profitCell,
                        day(program.estimatedHarvestDate)
                }, textPaint);
            }
            wrapped("Estimated yield (kg) = plants × fruits per plant × fruit weight (g) ÷ 1000 "
                    + "× (1 - expected loss (%) ÷ 100).");

            section("Actual Production and Financial Results");
            beginTable(
                    new String[] {"Work Program (Cultivar)", "Picks", "Actual Yield (kg)",
                            "Harvest Income (₱)", "Net Income (₱)", "Yield per Hectare (kg/ha)",
                            "Last Harvest Date"},
                    new float[] {160, 45, 90, 100, 100, 110, 95},
                    new int[] {ALIGN_LEFT, ALIGN_RIGHT, ALIGN_RIGHT, ALIGN_RIGHT,
                            ALIGN_RIGHT, ALIGN_RIGHT, ALIGN_LEFT});
            FirebaseUser pdfUser = FirebaseAuth.getInstance().getCurrentUser();
            String pdfUid = pdfUser != null ? pdfUser.getUid() : null;
            LocalDataManager ldm = context != null
                    ? LocalDataManager.getInstance(context) : null;
            for (WorkProgramEntity program : programs) {
                if (program == null) continue;
                int picks = 0;
                double harvestIncome = 0;
                double loggedExpenses = 0;
                String lastHarvest = "";
                if (ldm != null && pdfUid != null && program.id != null) {
                    java.util.List<com.android.tomatoapp.financial.data.HarvestLogEntity> logs =
                            ldm.getHarvestLogsFromLocal(pdfUid, program.id);
                    picks = logs != null ? logs.size() : 0;
                    harvestIncome = ldm.sumLocalHarvestIncome(pdfUid, program.id);
                    loggedExpenses = ldm.sumLocalDailyExpenses(pdfUid, program.id);
                    lastHarvest = ResearchExporter.latestHarvestDate(logs);
                }
                if (lastHarvest.isEmpty()) lastHarvest = program.harvestDate;
                double actualNet = ResearchExporter.actualNetIncome(
                        program, picks, harvestIncome, loggedExpenses);
                row(new String[] {
                        programLabel(program),
                        String.format(Locale.US, "%,d", picks),
                        program.totalYield > 0
                                ? String.format(Locale.US, "%,.2f", program.totalYield) : "n/a",
                        harvestIncome > 0 ? peso(harvestIncome) : "n/a",
                        FinanceSummary.available(actualNet) ? peso(actualNet) : "n/a",
                        actualYieldPerHa(program),
                        day(lastHarvest)
                }, textPaint);
            }
            wrapped("Harvest Income is the sum of recorded picks (kg × ₱/kg). "
                    + "Net Income = Harvest Income − logged expenses. "
                    + "Yield per Hectare uses actual yield ÷ planted area. "
                    + "Last Harvest Date is the most recent recorded pick date.");

            document.finishPage(page);
        }

        void startPage() {
            pageNumber++;
            page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
            canvas = page.getCanvas();
            y = MARGIN;
        }

        void newPage() {
            document.finishPage(page);
            startPage();
            if (headersActive) drawHeader();
        }

        void line(String text, TextPaint paint) {
            headersActive = false;
            if (y + paint.getTextSize() + 8 > PAGE_HEIGHT - MARGIN) newPage();
            canvas.drawText(text == null ? "" : text, MARGIN, y + paint.getTextSize(), paint);
            y += (int) paint.getTextSize() + 6;
        }

        void section(String title) {
            headersActive = false;
            y += 6;
            if (y + 56 > PAGE_HEIGHT - MARGIN) newPage();
            canvas.drawText(title, MARGIN, y + sectionPaint.getTextSize(), sectionPaint);
            y += (int) sectionPaint.getTextSize() + 8;
        }

        void wrapped(String text) {
            headersActive = false;
            if (text == null) text = "";
            int width = PAGE_WIDTH - 2 * MARGIN;
            StaticLayout layout = StaticLayout.Builder.obtain(text, 0, text.length(), textPaint, width)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setIncludePad(false)
                    .build();
            if (y + layout.getHeight() > PAGE_HEIGHT - MARGIN) newPage();
            canvas.save();
            canvas.translate(MARGIN, y);
            layout.draw(canvas);
            canvas.restore();
            y += layout.getHeight() + 8;
        }

        void beginTable(String[] headers, float[] widths, int[] align) {
            this.headers = headers;
            this.widths = widths;
            this.align = align;
            headersActive = false;
            if (y + 72 > PAGE_HEIGHT - MARGIN) newPage();
            headersActive = true;
            drawHeader();
        }

        void drawHeader() {
            int maxHeight = (int) headerPaint.getTextSize();
            StaticLayout[] layouts = new StaticLayout[headers.length];
            for (int i = 0; i < headers.length; i++) {
                int width = Math.max(1, (int) widths[i] - 2 * CELL_PAD);
                Layout.Alignment alignment = Layout.Alignment.ALIGN_NORMAL;
                if (align[i] == ALIGN_RIGHT) alignment = Layout.Alignment.ALIGN_OPPOSITE;
                else if (align[i] == ALIGN_CENTER) alignment = Layout.Alignment.ALIGN_CENTER;
                layouts[i] = StaticLayout.Builder.obtain(headers[i], 0, headers[i].length(), headerPaint, width)
                        .setAlignment(alignment)
                        .setIncludePad(false)
                        .build();
                maxHeight = Math.max(maxHeight, layouts[i].getHeight());
            }
            int top = y;
            int bottom = top + maxHeight + 8;
            canvas.drawRect(MARGIN, top, PAGE_WIDTH - MARGIN, bottom, headerBg);
            float x = MARGIN;
            for (int i = 0; i < layouts.length; i++) {
                canvas.save();
                canvas.translate(x + CELL_PAD, bottom - 4 - layouts[i].getHeight());
                layouts[i].draw(canvas);
                canvas.restore();
                x += widths[i];
            }
            y = bottom + 3;
        }

        void row(String[] values, TextPaint paint) {
            if (y + textPaint.getTextSize() + 10 > PAGE_HEIGHT - MARGIN) newPage();
            float x = MARGIN;
            float baseline = y + textPaint.getTextSize();
            for (int i = 0; i < values.length && i < widths.length; i++) {
                String text = values[i] == null ? "" : values[i];
                String shown = fit(text, widths[i] - 2 * CELL_PAD, paint);
                float textWidth = paint.measureText(shown);
                float left = x + CELL_PAD;
                if (align[i] == ALIGN_RIGHT) left = x + widths[i] - CELL_PAD - textWidth;
                else if (align[i] == ALIGN_CENTER) left = x + (widths[i] - textWidth) / 2f;
                canvas.drawText(shown, left, baseline, paint);
                x += widths[i];
            }
            y = (int) baseline + 6;
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, rowLine);
            y += 3;
        }

        String cultivar(WorkProgramEntity program) {
            if (program.cultivarName == null || program.cultivarName.trim().isEmpty()) return "Work program";
            return program.cultivarName.trim();
        }

        String programLabel(WorkProgramEntity program) {
            return cultivar(program) + " - started " + day(program.startingDate);
        }

        String day(String value) {
            String iso = FinanceSummary.isoDay(value);
            return iso.isEmpty() ? "n/a" : iso;
        }

        /** Actual yield intensity for the Actual Results table. */
        String actualYieldPerHa(WorkProgramEntity program) {
            if (program.totalYield > 0 && program.areaSize > 0) {
                return String.format(Locale.US, "%,.2f", program.totalYield / program.areaSize);
            }
            if (program.actualYield > 0) {
                return String.format(Locale.US, "%,.2f", program.actualYield);
            }
            return "n/a";
        }

        String fit(String text, float width, TextPaint paint) {
            if (text == null) return "";
            if (paint.measureText(text) <= width) return text;
            String ellipsis = "...";
            int end = text.length();
            while (end > 0 && paint.measureText(text.substring(0, end) + ellipsis) > width) end--;
            return (end == 0 ? "" : text.substring(0, end)) + ellipsis;
        }

        String peso(double value) {
            return String.format(Locale.US, "₱%,.2f", value);
        }

        String amount(double value) {
            return FinanceSummary.available(value) ? String.format(Locale.US, "%,.2f", value) : "n/a";
        }
    }

    private static void addChartToPdf(PdfDocument document, Object chart, String title, int pageNumber) {
        Bitmap chartBitmap = null;
        try {
            if (chart instanceof BarChart) {
                BarChart barChart = (BarChart) chart;
                // Ensure chart is drawn before capturing
                barChart.setDrawingCacheEnabled(true);
                barChart.buildDrawingCache();
                chartBitmap = barChart.getChartBitmap();
            } else if (chart instanceof LineChart) {
                LineChart lineChart = (LineChart) chart;
                lineChart.setDrawingCacheEnabled(true);
                lineChart.buildDrawingCache();
                chartBitmap = lineChart.getChartBitmap();
            }
        } catch (Exception e) {
            e.printStackTrace();
            return;
        }

        if (chartBitmap == null || chartBitmap.getWidth() == 0 || chartBitmap.getHeight() == 0) {
            return;
        }

        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create();
        PdfDocument.Page page = document.startPage(pageInfo);
        Canvas canvas = page.getCanvas();

        TextPaint titlePaint = new TextPaint();
        titlePaint.setTextSize(HEADER_SIZE);
        titlePaint.setFakeBoldText(true);
        titlePaint.setAntiAlias(true);

        int yPos = MARGIN;
        canvas.drawText(title, MARGIN, yPos, titlePaint);
        yPos += LINE_HEIGHT * 2;

        // Scale chart to fit page width
        float scale = (float) (PAGE_WIDTH - 2 * MARGIN) / chartBitmap.getWidth();
        float scaledHeight = chartBitmap.getHeight() * scale;

        if (yPos + scaledHeight > PAGE_HEIGHT - MARGIN) {
            scaledHeight = PAGE_HEIGHT - MARGIN - yPos;
            scale = scaledHeight / chartBitmap.getHeight();
        }

        canvas.save();
        canvas.translate(MARGIN, yPos);
        canvas.scale(scale, scale);
        canvas.drawBitmap(chartBitmap, 0, 0, null);
        canvas.restore();

        document.finishPage(page);
    }

    private static File createPdfFile(Context context, String cultivarLabel) {
        String fileName = "Analytics Report for " + ExportFileHelper.safeFileName(cultivarLabel) + ".pdf";
        try {
            return ExportFileHelper.createExportFile(context, fileName);
        } catch (IOException e) {
            throw new IllegalStateException("Unable to create export file", e);
        }
    }
}