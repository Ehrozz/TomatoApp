package com.android.tomatoapp.analytics.data;

import com.android.tomatoapp.workprogram.data.WorkProgramEntity;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FinanceSummaryTest {

    @Test
    public void sampleProgramUsesPlannedExpenses() {
        FinanceSummary summary = FinanceSummary.of(30000, 9312, 0, 0, 0.025, 500, 600, 0, 50);

        assertTrue(summary.hasProfit());
        assertEquals(30000, summary.income, 0.001);
        assertEquals(9312, summary.expensesUsed, 0.001);
        assertEquals(20688, summary.profit, 0.001);
        assertEquals(24000, summary.yieldPerHa, 0.001);
        assertEquals(15.52, summary.costPerKg, 0.001);
        assertEquals(68.96, summary.marginPct, 0.01);
        assertEquals(222.16, summary.roiPct, 0.01);
        assertEquals(186.24, summary.breakEvenYieldKg, 0.001);
        assertEquals(1.2, summary.yieldPerPlantKg, 0.001);
        assertEquals("Planned", summary.expensesBasis);
        assertEquals("Estimated", summary.yieldBasis);
        assertEquals(0, summary.budgetUsedPct, 0.001);
    }

    @Test
    public void loggedExpensesAboveThePlanReplaceThePlan() {
        FinanceSummary summary = FinanceSummary.of(30000, 9312, 10000, 0, 0.025, 500, 600, 0, 50);

        assertEquals(10000, summary.loggedToDate, 0.001);
        assertEquals(10000, summary.expensesUsed, 0.001);
        assertEquals("Logged (over plan)", summary.expensesBasis);
        assertEquals(20000, summary.profit, 0.001);
    }

    @Test
    public void unsavedProgramHasNoProfit() {
        FinanceSummary summary = FinanceSummary.of(0, 9312, 100, 0, 0.025, 500, 600, 0, 50);

        assertFalse(summary.saved);
        assertFalse(summary.hasProfit());
        assertFalse(FinanceSummary.available(summary.profit));
        assertFalse(FinanceSummary.available(summary.marginPct));
        assertFalse(FinanceSummary.available(summary.roiPct));
    }

    @Test
    public void loggedExpensesTotalIsUsedWhenTheLiveLogIsEmpty() {
        FinanceSummary summary = FinanceSummary.of(30000, 9312, 0, 12000, 0.025, 500, 600, 0, 50);

        assertEquals(12000, summary.loggedToDate, 0.001);
        assertEquals(12000, summary.expensesUsed, 0.001);
        assertEquals("Logged (over plan)", summary.expensesBasis);

        FinanceSummary belowPlan = FinanceSummary.of(30000, 9312, 0, 4000, 0.025, 500, 600, 0, 50);
        assertEquals(4000, belowPlan.loggedToDate, 0.001);
        assertEquals(9312, belowPlan.expensesUsed, 0.001);
        assertEquals("Planned", belowPlan.expensesBasis);
    }

    @Test
    public void actualHarvestReplacesTheEstimate() {
        FinanceSummary summary = FinanceSummary.of(30000, 9312, 0, 0, 0.025, 500, 600, 800, 50);

        assertEquals(800, summary.yieldUsedKg, 0.001);
        assertEquals("Actual", summary.yieldBasis);
        assertEquals(32000, summary.yieldPerHa, 0.001);
        assertEquals(9312 / 800.0, summary.costPerKg, 0.001);
    }

    @Test
    public void zeroAreaAndZeroPlantsAreUnavailable() {
        FinanceSummary summary = FinanceSummary.of(30000, 9312, 0, 0, 0, 0, 600, 0, 50);

        assertFalse(FinanceSummary.available(summary.yieldPerHa));
        assertFalse(FinanceSummary.available(summary.yieldPerPlantKg));
        assertFalse(FinanceSummary.available(summary.incomePerHa));
        assertFalse(FinanceSummary.available(summary.expensesPerHa));
        assertFalse(FinanceSummary.available(summary.profitPerHa));
    }

    @Test
    public void entityFactoryReadsTheSameFields() {
        WorkProgramEntity program = new WorkProgramEntity();
        program.projectedIncome = 30000;
        program.projectedExpenses = 9312;
        program.loggedExpenses = 0;
        program.loggedExpensesTotal = 0;
        program.areaSize = 0.025;
        program.plantCount = 500;
        program.estimatedYieldKg = 600;
        program.totalYield = 0;
        program.marketValue = 50;

        FinanceSummary summary = FinanceSummary.of(program);
        assertEquals(20688, summary.profit, 0.001);
        assertEquals(24000, summary.yieldPerHa, 0.001);
        assertEquals("Planned", summary.expensesBasis);
    }
}
