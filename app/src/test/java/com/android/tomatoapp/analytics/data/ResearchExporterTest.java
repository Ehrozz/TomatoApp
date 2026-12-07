package com.android.tomatoapp.analytics.data;

import com.android.tomatoapp.workprogram.data.WorkProgramEntity;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class ResearchExporterTest {

    @Test
    public void csvHeaderAndRowHaveTheSameColumnCount() {
        String header = ResearchExporter.csvHeader();
        String row = ResearchExporter.csvRow(sample());

        assertEquals(columns(header), columns(row));
        assertEquals("0.025", cell(header, row, "Area (ha)"));
        assertEquals("250", cell(header, row, "Area (m2)"));
        assertEquals("30000.00", cell(header, row, "Projected Income (PHP)"));
        assertEquals("9312.00", cell(header, row, "Projected Expenses (PHP)"));
        assertEquals("20688.00", cell(header, row, "Projected Net Income (PHP)"));
        assertEquals("", cell(header, row, "Net Income (PHP)"));
        assertEquals("", cell(header, row, "Last Harvest Date"));
        assertEquals("Yes", cell(header, row, "Saved to Analytics"));
        assertEquals("Planned", cell(header, row, "Expenses Basis"));
        assertEquals("9312.00", cell(header, row, "Expenses Used (PHP)"));
        assertEquals("24000.00", cell(header, row, "Yield per Hectare (kg/ha)"));
        assertEquals("1.20", cell(header, row, "Yield per Plant (kg/plant)"));
        assertEquals("68.96", cell(header, row, "Margin (%)"));
        assertEquals("222.16", cell(header, row, "ROI (%)"));
        assertEquals("186.24", cell(header, row, "Break-even Yield (kg)"));
        assertEquals("Off-season", cell(header, row, "Season"));
    }

    @Test
    public void actualNetIncomeUsesHarvestMinusLoggedExpenses() {
        WorkProgramEntity program = sample();
        program.totalYield = 100;
        program.adjustedIncome = 4000;
        String header = ResearchExporter.csvHeader();
        String row = ResearchExporter.csvRow(program, 2, 5000, 1200);

        assertEquals(columns(header), columns(row));
        assertEquals("5000.00", cell(header, row, "Harvest Income (PHP)"));
        assertEquals("3800.00", cell(header, row, "Net Income (PHP)"));
    }

    @Test
    public void latestHarvestDateUsesMostRecentPick() {
        com.android.tomatoapp.financial.data.HarvestLogEntity older =
                new com.android.tomatoapp.financial.data.HarvestLogEntity(
                        "1", "u", "p", "a", "2026-11-01", 10, 40, 400, "", 100, 100);
        com.android.tomatoapp.financial.data.HarvestLogEntity newer =
                new com.android.tomatoapp.financial.data.HarvestLogEntity(
                        "2", "u", "p", "b", "2026-12-05", 8, 50, 400, "", 200, 200);
        assertEquals("2026-12-05",
                ResearchExporter.latestHarvestDate(java.util.Arrays.asList(older, newer)));
    }

    @Test
    public void unsavedProgramLeavesFinanceCellsBlank() {
        WorkProgramEntity program = sample();
        program.projectedIncome = 0;
        String header = ResearchExporter.csvHeader();
        String row = ResearchExporter.csvRow(program);

        assertEquals(columns(header), columns(row));
        assertEquals("No", cell(header, row, "Saved to Analytics"));
        assertEquals("", cell(header, row, "Projected Income (PHP)"));
        assertEquals("", cell(header, row, "Projected Expenses (PHP)"));
        assertEquals("", cell(header, row, "Projected Net Income (PHP)"));
        assertEquals("", cell(header, row, "Expenses Used (PHP)"));
        assertEquals("", cell(header, row, "Expenses Basis"));
        assertEquals("", cell(header, row, "Margin (%)"));
        assertEquals("0.025", cell(header, row, "Area (ha)"));
    }

    private static WorkProgramEntity sample() {
        WorkProgramEntity program = new WorkProgramEntity();
        program.id = "p1";
        program.cultivarName = "Diamante";
        program.areaSize = 0.025;
        program.plantCount = 500;
        program.startingDate = "2026-03-15";
        program.projectedIncome = 30000;
        program.projectedExpenses = 9312;
        program.loggedExpenses = 0;
        program.loggedExpensesTotal = 0;
        program.estimatedYieldKg = 600;
        program.totalYield = 0;
        program.marketValue = 50;
        program.season = "off-season";
        program.seasonMonth = 3;
        program.isOffSeason = true;
        return program;
    }

    private static int columns(String line) {
        return line.split(",", -1).length;
    }

    private static String cell(String header, String row, String name) {
        String[] headers = header.split(",", -1);
        String[] cells = row.split(",", -1);
        for (int i = 0; i < headers.length; i++) {
            if (name.equals(headers[i])) return cells[i];
        }
        fail("Missing column " + name);
        return "";
    }
}
