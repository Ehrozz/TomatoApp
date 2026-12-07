package com.android.tomatoapp.analytics.data;

import com.android.tomatoapp.workprogram.data.WorkProgramEntity;

import java.util.Locale;

/**
 * One set of finance figures for a work program.
 * Unavailable divisions are {@link #UNAVAILABLE} (NaN). Show those blank in CSV and "n/a" in PDF.
 */
public final class FinanceSummary {

    public static final double UNAVAILABLE = Double.NaN;

    public final boolean saved;
    public final double income;
    public final double loggedToDate;
    public final double plannedExpenses;
    public final double expensesUsed;
    public final String expensesBasis;
    public final double profit;
    public final double yieldUsedKg;
    public final String yieldBasis;
    public final double yieldPerHa;
    public final double yieldPerPlantKg;
    public final double incomePerHa;
    public final double expensesPerHa;
    public final double profitPerHa;
    public final double costPerKg;
    public final double sellingPrice;
    public final double marginPct;
    public final double roiPct;
    public final double breakEvenYieldKg;
    public final double budgetUsedPct;

    private FinanceSummary(boolean saved, double income, double loggedToDate, double plannedExpenses,
                           double expensesUsed, String expensesBasis, double profit, double yieldUsedKg,
                           String yieldBasis, double yieldPerHa, double yieldPerPlantKg, double incomePerHa,
                           double expensesPerHa, double profitPerHa, double costPerKg, double sellingPrice,
                           double marginPct, double roiPct, double breakEvenYieldKg, double budgetUsedPct) {
        this.saved = saved;
        this.income = income;
        this.loggedToDate = loggedToDate;
        this.plannedExpenses = plannedExpenses;
        this.expensesUsed = expensesUsed;
        this.expensesBasis = expensesBasis;
        this.profit = profit;
        this.yieldUsedKg = yieldUsedKg;
        this.yieldBasis = yieldBasis;
        this.yieldPerHa = yieldPerHa;
        this.yieldPerPlantKg = yieldPerPlantKg;
        this.incomePerHa = incomePerHa;
        this.expensesPerHa = expensesPerHa;
        this.profitPerHa = profitPerHa;
        this.costPerKg = costPerKg;
        this.sellingPrice = sellingPrice;
        this.marginPct = marginPct;
        this.roiPct = roiPct;
        this.breakEvenYieldKg = breakEvenYieldKg;
        this.budgetUsedPct = budgetUsedPct;
    }

    public static FinanceSummary of(double projectedIncome, double plannedExpenses, double loggedExpenses,
                                    double loggedExpensesTotal, double areaSize, double plantCount,
                                    double estimatedYieldKg, double actualTotalYieldKg, double sellingPrice) {
        boolean saved = available(projectedIncome) && projectedIncome > 0;
        double income = finite(projectedIncome);
        double loggedToDate = finite(loggedExpenses > 0 ? loggedExpenses : loggedExpensesTotal);
        double planned = finite(plannedExpenses);
        double expensesUsed = Math.max(planned, loggedToDate);
        String expensesBasis = loggedToDate > planned ? "Logged (over plan)" : "Planned";

        double profit = saved ? income - expensesUsed : UNAVAILABLE;
        double yieldUsedKg = finite(actualTotalYieldKg > 0 ? actualTotalYieldKg : estimatedYieldKg);
        String yieldBasis = actualTotalYieldKg > 0 ? "Actual" : "Estimated";

        double price = finite(sellingPrice);
        return new FinanceSummary(
                saved,
                income,
                loggedToDate,
                planned,
                expensesUsed,
                expensesBasis,
                profit,
                yieldUsedKg,
                yieldBasis,
                divide(yieldUsedKg, areaSize),
                divide(yieldUsedKg, plantCount),
                divide(income, areaSize),
                divide(expensesUsed, areaSize),
                saved ? divide(profit, areaSize) : UNAVAILABLE,
                divide(expensesUsed, yieldUsedKg),
                price,
                saved ? percent(profit, income) : UNAVAILABLE,
                saved ? percent(profit, expensesUsed) : UNAVAILABLE,
                divide(expensesUsed, price),
                planned > 0 ? percent(loggedToDate, planned) : UNAVAILABLE);
    }

    public static FinanceSummary of(WorkProgramEntity program) {
        if (program == null) {
            return of(0, 0, 0, 0, 0, 0, 0, 0, 0);
        }
        // Prefer adjusted (realized harvest) income when actual yield has been recorded.
        double income = program.totalYield > 0 && program.adjustedIncome > 0
                ? program.adjustedIncome
                : program.projectedIncome;
        double plannedExpenses = program.totalYield > 0 && program.adjustedExpenses > 0
                ? program.adjustedExpenses
                : program.projectedExpenses;
        return of(income, plannedExpenses, program.loggedExpenses,
                program.loggedExpensesTotal, program.areaSize, program.plantCount,
                program.estimatedYieldKg, program.totalYield, program.marketValue);
    }

    public boolean hasProfit() {
        return saved;
    }

    public static boolean available(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }

    /** "On-season", "Off-season", or "Unknown". */
    public static String seasonName(WorkProgramEntity program) {
        if (program == null) return "Unknown";
        String season = program.season == null ? "" : program.season.trim().toLowerCase(Locale.US);
        if ("on-season".equals(season) || "on season".equals(season)) return "On-season";
        if ("off-season".equals(season) || "off season".equals(season)) return "Off-season";
        if (program.isOffSeason) return "Off-season";
        return "Unknown";
    }

    /** First 10 characters when they are yyyy-MM-dd, otherwise empty. */
    public static String isoDay(String value) {
        if (value == null) return "";
        String text = value.trim();
        if (text.length() < 10 || text.charAt(4) != '-' || text.charAt(7) != '-') return "";
        for (int i = 0; i < 10; i++) {
            if (i == 4 || i == 7) continue;
            char c = text.charAt(i);
            if (c < '0' || c > '9') return "";
        }
        return text.substring(0, 10);
    }

    private static double finite(double value) {
        return available(value) ? value : 0;
    }

    private static double divide(double numerator, double denominator) {
        if (!available(numerator) || !available(denominator) || denominator <= 0) return UNAVAILABLE;
        double result = numerator / denominator;
        return available(result) ? result : UNAVAILABLE;
    }

    private static double percent(double part, double whole) {
        double ratio = divide(part, whole);
        return available(ratio) ? ratio * 100.0 : UNAVAILABLE;
    }
}
